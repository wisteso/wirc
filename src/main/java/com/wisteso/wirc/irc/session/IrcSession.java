package com.wisteso.wirc.irc.session;

import com.wisteso.wirc.irc.net.FloodControl;
import com.wisteso.wirc.irc.net.IrcConnection;
import com.wisteso.wirc.irc.protocol.ISupport;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.protocol.Numerics;
import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import javax.net.ssl.SSLHandshakeException;

/**
 * One connection to one network, from the IRC point of view: connects, registers (CAP negotiation,
 * SASL, NICK/USER), answers PINGs, tracks our nick and the server's ISUPPORT, and reconnects with
 * back-off when the connection drops.
 * <p>
 * Logging in to the user's account: SASL PLAIN during registration when the server offers it, and/or
 * {@code PRIVMSG NickServ :IDENTIFY account password} right after registration, as
 * {@link AccountLogin.Method} says.
 * <p>
 * Everything it has to say is reported as {@link SessionEvent}s, delivered through the executor given
 * to the constructor (the UI passes {@code SwingUtilities::invokeLater}). Internally, all state
 * changes happen while holding this object's lock.
 */
public final class IrcSession {

    /** Capabilities we ask for when the server offers them, in request order. */
    static final List<String> WANTED_CAPS = List.of(
            "server-time", "message-tags", "multi-prefix", "away-notify", "account-notify",
            "extended-join", "chghost", "echo-message", "batch", "cap-notify", "sasl");

    private static final List<Duration> RECONNECT_DELAYS = List.of(
            Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(30),
            Duration.ofMinutes(1), Duration.ofMinutes(2), Duration.ofMinutes(5));

    private static final int MAX_NICK_ATTEMPTS = 8;

    private volatile SessionConfig config;
    private final Executor eventExecutor;
    private final Consumer<SessionEvent> listener;

    private final Map<String, String> availableCaps = new LinkedHashMap<>();
    private final Set<String> enabledCaps = ConcurrentHashMap.newKeySet();
    private volatile ISupport isupport = new ISupport();
    private volatile SessionState state = SessionState.DISCONNECTED;
    private volatile String nick;

    private IrcConnection connection;
    /** Bumped for every new connection attempt, so callbacks from an old connection are ignored. */
    private int generation;
    private boolean userDisconnect;
    private boolean capNegotiating;
    private boolean saslInProgress;
    private boolean loggedIn;
    /** Our automatic IDENTIFY, echoed back by servers with echo-message; it's dropped instead of shown. */
    private boolean identifyEchoPending;
    private int nickAttempts;
    private int reconnectAttempts;
    private Thread reconnectTimer;

    public IrcSession(SessionConfig config, Executor eventExecutor, Consumer<SessionEvent> listener) {
        this.config = config;
        this.eventExecutor = eventExecutor;
        this.listener = listener;
        this.nick = config.nick();
    }

    public SessionConfig config() {
        return config;
    }

    /** Replaces the settings; they're used from the next connection on. */
    public synchronized void setConfig(SessionConfig newConfig) {
        this.config = newConfig;
        if (!state.isActive()) {
            nick = newConfig.nick();
        }
    }

    public SessionState state() {
        return state;
    }

    /** Our current nick (the configured one until the server tells us otherwise). */
    public String nick() {
        return nick;
    }

    public ISupport isupport() {
        return isupport;
    }

    public boolean hasCap(String cap) {
        return enabledCaps.contains(cap);
    }

    // ---- public actions ----

    /** Connects, unless already connected or connecting. Cancels a pending reconnect and connects now. */
    public synchronized void connect() {
        if (state.isActive()) {
            return;
        }
        cancelReconnect();
        userDisconnect = false;
        reconnectAttempts = 0;
        startConnection();
    }

    /** Leaves the network with a QUIT message (or just stops connecting) and doesn't reconnect. */
    public synchronized void disconnect(String quitMessage) {
        userDisconnect = true;
        cancelReconnect();
        IrcConnection c = connection;
        if (c == null) {
            generation++;
            setState(SessionState.DISCONNECTED);
            return;
        }
        if (state == SessionState.REGISTERING || state == SessionState.CONNECTED) {
            c.quit(IrcMessage.of("QUIT", quitMessage).toLine());
        } else {
            c.close();
        }
        // handleClosed() / onConnectFailed() finish the job.
    }

    /**
     * Sends a message typed or triggered by the user and reports it as {@link SessionEvent.Sent}.
     *
     * @return false (and a warning event) if not connected
     */
    public synchronized boolean send(IrcMessage message) {
        if (connection == null || !(state == SessionState.REGISTERING || state == SessionState.CONNECTED)) {
            emit(new SessionEvent.Warning("Not connected."));
            return false;
        }
        connection.send(message.toLine());
        emit(new SessionEvent.Sent(message));
        return true;
    }

    /** Sends a message the client generates by itself (CTCP replies, rejoins) without reporting it as Sent. */
    public synchronized void sendQuietly(IrcMessage message) {
        if (connection != null && state == SessionState.CONNECTED) {
            connection.send(message.toLine());
        }
    }

    // ---- connection lifecycle ----

    private void startConnection() {
        int gen = ++generation;
        resetRegistration();
        setState(SessionState.CONNECTING);
        emit(new SessionEvent.Info("Connecting to " + config.server().describe() + "…"));

        IrcConnection conn = new IrcConnection(config.server(), FloodControl.standard(), new IrcConnection.Listener() {
            @Override
            public void onLine(String line) {
                handleLine(gen, line);
            }

            @Override
            public void onClosed(Exception error) {
                handleClosed(gen, error);
            }
        });
        connection = conn;
        Thread.ofVirtual().name("irc-connect " + config.server().host()).start(() -> {
            try {
                conn.open();
                onOpened(gen);
            } catch (IOException e) {
                onConnectFailed(gen, e);
            }
        });
    }

    private void resetRegistration() {
        availableCaps.clear();
        enabledCaps.clear();
        isupport = new ISupport();
        nick = config.nick();
        capNegotiating = false;
        saslInProgress = false;
        loggedIn = false;
        identifyEchoPending = false;
        nickAttempts = 0;
    }

    private synchronized void onOpened(int gen) {
        if (gen != generation) {
            return;
        }
        setState(SessionState.REGISTERING);
        emit(new SessionEvent.Info("Connected. Logging in…"));
        sendInternal(IrcMessage.of("CAP", "LS", "302"));
        if (config.serverPassword() != null) {
            sendInternal(IrcMessage.of("PASS", config.serverPassword()));
        }
        sendInternal(IrcMessage.of("NICK", config.nick()));
        sendInternal(IrcMessage.of("USER", config.username(), "0", "*", config.realName()));
    }

    private synchronized void onConnectFailed(int gen, IOException error) {
        if (gen != generation) {
            return;
        }
        connection = null;
        if (userDisconnect) {
            emit(new SessionEvent.Info("Disconnected."));
            setState(SessionState.DISCONNECTED);
            return;
        }
        emit(new SessionEvent.Warning("Couldn't connect to " + config.server().describe() + ": " + describe(error)));
        if (error instanceof SSLHandshakeException) {
            emit(new SessionEvent.Warning("The secure (TLS) connection failed. If this server uses a self-signed"
                    + " certificate, turn on \"Accept invalid certificates\" for it. Not reconnecting."));
            setState(SessionState.DISCONNECTED);
            return;
        }
        scheduleReconnect();
    }

    private synchronized void handleClosed(int gen, Exception error) {
        if (gen != generation) {
            return;
        }
        connection = null;
        if (error == null || userDisconnect) {
            emit(new SessionEvent.Info("Disconnected."));
        } else {
            emit(new SessionEvent.Warning("Disconnected: " + describe(error)));
        }
        if (userDisconnect) {
            setState(SessionState.DISCONNECTED);
        } else {
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        Duration delay = RECONNECT_DELAYS.get(Math.min(reconnectAttempts, RECONNECT_DELAYS.size() - 1));
        reconnectAttempts++;
        int gen = ++generation;
        setState(SessionState.WAITING_TO_RECONNECT);
        emit(new SessionEvent.Info("Reconnecting in " + delay.toSeconds() + " seconds…"));
        reconnectTimer = Thread.ofVirtual().name("irc-reconnect " + config.server().host()).start(() -> {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                return;
            }
            synchronized (this) {
                if (gen == generation && !userDisconnect) {
                    reconnectTimer = null;
                    startConnection();
                }
            }
        });
    }

    private void cancelReconnect() {
        if (reconnectTimer != null) {
            reconnectTimer.interrupt();
            reconnectTimer = null;
        }
    }

    // ---- incoming lines ----

    private synchronized void handleLine(int gen, String line) {
        if (gen != generation) {
            return;
        }
        IrcMessage message;
        try {
            message = IrcMessage.parse(line);
        } catch (IllegalArgumentException e) {
            emit(new SessionEvent.Warning("Ignored a malformed line from the server: " + line));
            return;
        }
        if (handle(message)) {
            emit(new SessionEvent.Received(message));
        }
    }

    /** Reacts to a message; returns whether it's worth showing to the user. */
    private boolean handle(IrcMessage msg) {
        return switch (msg.command()) {
            case "PING" -> {
                connection.sendFirst(new IrcMessage(Map.of(), null, "PONG", msg.params()).toLine());
                yield false;
            }
            case "PONG" -> false;
            case "CAP" -> {
                handleCap(msg);
                yield false;
            }
            case "AUTHENTICATE" -> {
                handleAuthenticate(msg);
                yield false;
            }
            case "NICK" -> {
                if (isupport.caseMapping().equalsIgnoreCase(msg.sourceName(), nick)) {
                    String old = nick;
                    nick = msg.param(0);
                    emit(new SessionEvent.NickChanged(old, nick));
                }
                yield true;
            }
            case Numerics.RPL_WELCOME -> {
                nick = msg.param(0);
                capNegotiating = false;
                reconnectAttempts = 0;
                setState(SessionState.CONNECTED);
                emit(new SessionEvent.Registered(nick));
                identifyWithNickServ();
                yield true;
            }
            case "PRIVMSG" -> !isIdentifyEcho(msg);
            case Numerics.RPL_ISUPPORT -> {
                isupport.update(msg);
                yield true;
            }
            case Numerics.ERR_NICKNAMEINUSE, Numerics.ERR_ERRONEUSNICKNAME,
                 Numerics.ERR_NICKCOLLISION, Numerics.ERR_UNAVAILRESOURCE -> onNickRejected(msg);
            case Numerics.RPL_SASLSUCCESS -> {
                loggedIn = true;
                if (config.login() != null) {
                    emit(new SessionEvent.Info("Logged in to account " + config.login().account() + " (SASL)."));
                }
                capEnd();
                yield false;
            }
            case Numerics.ERR_SASLFAIL, Numerics.ERR_SASLTOOLONG, Numerics.ERR_NICKLOCKED -> {
                boolean fallback = config.login() != null && config.login().method().triesNickServ();
                emit(new SessionEvent.Warning("SASL login failed: " + msg.lastParam()
                        + (fallback ? ". Will try NickServ once connected." : ". Continuing without logging in.")));
                capEnd();
                yield false;
            }
            case Numerics.ERR_SASLABORTED, Numerics.ERR_SASLALREADY -> {
                capEnd();
                yield false;
            }
            case Numerics.RPL_SASLMECHS -> false;
            default -> true;
        };
    }

    private boolean onNickRejected(IrcMessage msg) {
        if (state == SessionState.CONNECTED) {
            return true; // a /nick that didn't work: just show the error
        }
        String rejected = msg.param(1);
        if (++nickAttempts > MAX_NICK_ATTEMPTS) {
            emit(new SessionEvent.Warning("Couldn't find a nickname the server accepts. Giving up."));
            userDisconnect = true;
            connection.quit("QUIT");
            return true;
        }
        String next = alternativeNick(config.nick(), nickAttempts);
        emit(new SessionEvent.Info("Nickname " + rejected + " is unavailable, trying " + next + "."));
        nick = next;
        sendInternal(IrcMessage.of("NICK", next));
        return false;
    }

    /** nick_, nick__, then nick + three random digits. */
    static String alternativeNick(String base, int attempt) {
        if (attempt <= 2) {
            return base + "_".repeat(attempt);
        }
        return base + ThreadLocalRandom.current().nextInt(100, 1000);
    }

    // ---- capability negotiation (https://ircv3.net/specs/extensions/capability-negotiation) ----

    private void handleCap(IrcMessage msg) {
        // CAP <target> <subcommand> [*] :<capabilities>
        String subcommand = msg.param(1).toUpperCase(Locale.ROOT);
        boolean more = msg.paramCount() >= 4 && "*".equals(msg.param(2));
        String caps = msg.lastParam();
        switch (subcommand) {
            case "LS" -> {
                if (state != SessionState.REGISTERING) {
                    return;
                }
                capNegotiating = true;
                parseCaps(caps).forEach(availableCaps::put);
                if (!more) {
                    requestCaps();
                }
            }
            case "ACK" -> {
                for (String cap : caps.split(" ")) {
                    if (cap.startsWith("-")) {
                        enabledCaps.remove(cap.substring(1));
                    } else if (!cap.isEmpty()) {
                        enabledCaps.add(stripModifiers(cap));
                    }
                }
                if (capNegotiating) {
                    emit(new SessionEvent.Info("Server features enabled: " + String.join(", ", caps.split(" ")) + "."));
                    if (enabledCaps.contains("sasl") && canUseSaslPlain() && !saslInProgress) {
                        saslInProgress = true;
                        sendInternal(IrcMessage.of("AUTHENTICATE", "PLAIN"));
                    } else {
                        capEnd();
                    }
                }
            }
            case "NAK" -> {
                emit(new SessionEvent.Warning("The server refused these features: " + caps + "."));
                capEnd();
            }
            case "NEW" -> {
                parseCaps(caps).forEach(availableCaps::put);
                List<String> wanted = parseCaps(caps).keySet().stream()
                        .filter(WANTED_CAPS::contains)
                        .filter(cap -> !cap.equals("sasl"))
                        .toList();
                if (!wanted.isEmpty()) {
                    sendInternal(IrcMessage.of("CAP", "REQ", String.join(" ", wanted)));
                }
            }
            case "DEL" -> {
                for (String cap : parseCaps(caps).keySet()) {
                    availableCaps.remove(cap);
                    enabledCaps.remove(cap);
                }
            }
            default -> {
                // LIST and unknown subcommands: nothing to do
            }
        }
    }

    private void requestCaps() {
        List<String> request = new ArrayList<>();
        for (String cap : WANTED_CAPS) {
            if (availableCaps.containsKey(cap) && !enabledCaps.contains(cap)
                    && (!cap.equals("sasl") || canUseSaslPlain())) {
                request.add(cap);
            }
        }
        AccountLogin login = config.login();
        if (login != null && login.method() == AccountLogin.Method.SASL && !canUseSaslPlain()) {
            emit(new SessionEvent.Warning("This server doesn't support SASL login. Continuing without logging in."));
        }
        if (request.isEmpty()) {
            capEnd();
        } else {
            sendInternal(IrcMessage.of("CAP", "REQ", String.join(" ", request)));
        }
    }

    private boolean canUseSaslPlain() {
        if (config.login() == null || !config.login().method().triesSasl() || !availableCaps.containsKey("sasl")) {
            return false;
        }
        String mechanisms = availableCaps.get("sasl");
        return mechanisms == null || mechanisms.isEmpty()
                || Arrays.stream(mechanisms.split(",")).anyMatch("PLAIN"::equalsIgnoreCase);
    }

    private void handleAuthenticate(IrcMessage msg) {
        if (saslInProgress && "+".equals(msg.param(0))) {
            AccountLogin login = config.login();
            for (String chunk : SaslPlain.responseLines(login.account(), login.password())) {
                sendInternal(IrcMessage.of("AUTHENTICATE", chunk));
            }
        }
    }

    // ---- NickServ ----

    /** Right after registration, unless SASL already logged us in. */
    private void identifyWithNickServ() {
        AccountLogin login = config.login();
        if (login == null || loggedIn || !login.method().triesNickServ()) {
            return;
        }
        emit(new SessionEvent.Info("Identifying to NickServ as " + login.account() + "…"));
        identifyEchoPending = enabledCaps.contains("echo-message");
        connection.send(IrcMessage.of("PRIVMSG", "NickServ", "IDENTIFY " + login.account() + " " + login.password()).toLine());
    }

    private boolean isIdentifyEcho(IrcMessage msg) {
        if (identifyEchoPending && isupport.caseMapping().equalsIgnoreCase(msg.sourceName(), nick)
                && msg.param(0).equalsIgnoreCase("NickServ") && msg.param(1).regionMatches(true, 0, "IDENTIFY ", 0, 9)) {
            identifyEchoPending = false;
            return true;
        }
        return false;
    }

    private void capEnd() {
        if (capNegotiating) {
            capNegotiating = false;
            saslInProgress = false;
            sendInternal(IrcMessage.of("CAP", "END"));
        }
    }

    /** "a b=1 c" becomes {a="", b="1", c=""}. */
    static Map<String, String> parseCaps(String list) {
        Map<String, String> caps = new LinkedHashMap<>();
        for (String token : list.split(" ")) {
            if (token.isEmpty()) {
                continue;
            }
            int eq = token.indexOf('=');
            String name = stripModifiers(eq < 0 ? token : token.substring(0, eq));
            caps.put(name, eq < 0 ? "" : token.substring(eq + 1));
        }
        return caps;
    }

    /** Old servers prefix capabilities with modifiers like '~' or '='. */
    private static String stripModifiers(String cap) {
        int i = 0;
        while (i < cap.length() && "~=".indexOf(cap.charAt(i)) >= 0) {
            i++;
        }
        return cap.substring(i);
    }

    // ---- helpers ----

    /** Sends a line the session itself needs (not shown to the user). Registration traffic isn't paced. */
    private void sendInternal(IrcMessage message) {
        if (connection == null) {
            return;
        }
        if (state == SessionState.REGISTERING) {
            connection.sendUnthrottled(message.toLine());
        } else {
            connection.send(message.toLine());
        }
    }

    private void setState(SessionState newState) {
        if (state != newState) {
            state = newState;
            emit(new SessionEvent.StateChanged(newState));
        }
    }

    private void emit(SessionEvent event) {
        eventExecutor.execute(() -> listener.accept(event));
    }

    private static String describe(Exception e) {
        return switch (e) {
            case UnknownHostException u -> "unknown host " + u.getMessage();
            case ConnectException c -> c.getMessage() == null ? "connection refused" : c.getMessage().toLowerCase(Locale.ROOT);
            case SocketTimeoutException t -> t.getMessage() == null ? "timed out" : t.getMessage();
            case EOFException eof -> eof.getMessage();
            default -> e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        };
    }
}
