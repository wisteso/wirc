package com.wisteso.wirc.irc.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IrcSessionTest {

    /** Events not yet consumed by {@link #awaitState}. */
    private final BlockingQueue<SessionEvent> pending = new LinkedBlockingQueue<>();
    /** Every event, for assertions. */
    private final List<SessionEvent> events = new CopyOnWriteArrayList<>();
    private FakeIrcServer server;
    private IrcSession session;

    @BeforeEach
    void startServer() throws Exception {
        server = new FakeIrcServer();
    }

    @AfterEach
    void stop() throws Exception {
        if (session != null) {
            session.disconnect("bye");
        }
        server.close();
    }

    private static AccountLogin login(String password, AccountLogin.Method method) {
        return new AccountLogin("wisteso", password, method);
    }

    private IrcSession newSession(AccountLogin login) {
        ServerAddress address = new ServerAddress(server.host(), server.port(), false, false);
        SessionConfig config = new SessionConfig(address, "wirc", null, "Real Name", null, login);
        session = new IrcSession(config, Runnable::run, event -> {
            events.add(event);
            pending.add(event);
        });
        return session;
    }

    private void connectAndExpectRegistration() throws Exception {
        session.connect();
        server.accept();
        server.expect("CAP LS 302");
        server.expect("NICK wirc");
        server.expect("USER wirc 0 * :Real Name");
    }

    private void awaitState(SessionState state) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            SessionEvent event = pending.poll(100, TimeUnit.MILLISECONDS);
            if (event instanceof SessionEvent.StateChanged(SessionState s) && s == state) {
                return;
            }
        }
        fail("Timed out waiting for state " + state + "; session is " + session.state());
    }

    /** PING round trip: once the PONG arrives, everything sent before it has been handled. */
    private void sync() throws Exception {
        server.send("PING :sync");
        server.expect("PONG sync");
    }

    @Test
    void registersWithCapsAndSasl() throws Exception {
        newSession(login("hunter2", AccountLogin.Method.AUTO));
        connectAndExpectRegistration();

        server.send(":srv CAP * LS * :multi-prefix sasl=PLAIN,EXTERNAL");
        server.send(":srv CAP * LS :server-time unknown-cap");
        server.expect("CAP REQ :server-time multi-prefix sasl");
        server.send(":srv CAP wirc ACK :server-time multi-prefix sasl");
        server.expect("AUTHENTICATE PLAIN");
        server.send("AUTHENTICATE +");
        String payload = Base64.getEncoder().encodeToString("wisteso\0wisteso\0hunter2".getBytes(StandardCharsets.UTF_8));
        server.expect("AUTHENTICATE " + payload);
        server.send(":srv 900 wirc wirc!u@h wisteso :You are now logged in as wisteso");
        server.send(":srv 903 wirc :SASL authentication successful");
        server.expect("CAP END");
        server.send(":srv 001 wirc :Welcome to the test network");
        server.send(":srv 005 wirc NETWORK=TestNet CASEMAPPING=ascii :are supported by this server");

        awaitState(SessionState.CONNECTED);
        sync(); // no IDENTIFY to NickServ before the PONG: SASL already logged us in
        assertEquals("wirc", session.nick());
        assertTrue(session.hasCap("server-time"));
        assertTrue(session.hasCap("sasl"));
        assertFalse(session.hasCap("unknown-cap"));
        assertEquals("TestNet", session.isupport().network());
    }

    @Test
    void endsCapNegotiationWhenNothingIsWanted() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv CAP * LS :something-else sasl");
        server.expect("CAP END");
    }

    @Test
    void saslFailureContinuesWithoutLogin() throws Exception {
        newSession(login("wrong", AccountLogin.Method.SASL));
        connectAndExpectRegistration();
        server.send(":srv CAP * LS :sasl");
        server.expect("CAP REQ sasl");
        server.send(":srv CAP wirc ACK :sasl");
        server.expect("AUTHENTICATE PLAIN");
        server.send("AUTHENTICATE +");
        server.readLine(); // the credentials
        server.send(":srv 904 wirc :SASL authentication failed");
        server.expect("CAP END");
        assertTrue(events.stream().anyMatch(e -> e instanceof SessionEvent.Warning w && w.text().contains("SASL")));
        server.send(":srv 001 wirc :Welcome");
        awaitState(SessionState.CONNECTED);
        sync(); // SASL only: no NickServ attempt
    }

    @Test
    void identifiesWithNickServWhenTheServerHasNoSasl() throws Exception {
        newSession(login("hunter2", AccountLogin.Method.AUTO));
        connectAndExpectRegistration();
        server.send(":srv CAP * LS :echo-message");
        server.expect("CAP REQ echo-message");
        server.send(":srv CAP wirc ACK :echo-message");
        server.expect("CAP END");
        server.send(":srv 001 wirc :Welcome");
        server.expect("PRIVMSG NickServ :IDENTIFY wisteso hunter2");

        // The server echoes it back (echo-message): that echo must not be shown anywhere.
        server.send(":wirc!u@h PRIVMSG NickServ :IDENTIFY wisteso hunter2");
        server.send(":NickServ!s@services NOTICE wirc :You are now identified for wisteso.");
        sync();
        List<String> received = events.stream()
                .filter(e -> e instanceof SessionEvent.Received)
                .map(e -> ((SessionEvent.Received) e).message().command())
                .toList();
        assertEquals(List.of("001", "NOTICE"), received);
    }

    @Test
    void fallsBackToNickServWhenSaslFails() throws Exception {
        newSession(login("hunter2", AccountLogin.Method.AUTO));
        connectAndExpectRegistration();
        server.send(":srv CAP * LS :sasl");
        server.expect("CAP REQ sasl");
        server.send(":srv CAP wirc ACK :sasl");
        server.expect("AUTHENTICATE PLAIN");
        server.send(":srv 904 wirc :SASL authentication failed");
        server.expect("CAP END");
        server.send(":srv 001 wirc :Welcome");
        server.expect("PRIVMSG NickServ :IDENTIFY wisteso hunter2");
    }

    @Test
    void nickServOnlySkipsSasl() throws Exception {
        newSession(login("hunter2", AccountLogin.Method.NICKSERV));
        connectAndExpectRegistration();
        server.send(":srv CAP * LS :sasl");
        server.expect("CAP END");
        server.send(":srv 001 wirc :Welcome");
        server.expect("PRIVMSG NickServ :IDENTIFY wisteso hunter2");
    }

    @Test
    void triesAnotherNickWhenTaken() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv 433 * wirc :Nickname is already in use");
        server.expect("NICK wirc_");
        server.send(":srv 433 * wirc_ :Nickname is already in use");
        server.expect("NICK wirc__");
        server.send(":srv 001 wirc__ :Welcome");
        awaitState(SessionState.CONNECTED);
        assertEquals("wirc__", session.nick());
    }

    @Test
    void tracksOwnNickChanges() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv 001 wirc :Welcome");
        awaitState(SessionState.CONNECTED);
        server.send(":WIRC!u@h NICK :wisteso");
        sync();
        assertEquals("wisteso", session.nick());
    }

    @Test
    void sendsUserMessagesAndReportsThem() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv 001 wirc :Welcome");
        awaitState(SessionState.CONNECTED);
        assertTrue(session.send(IrcMessage.of("JOIN", "#wirc")));
        server.expect("JOIN #wirc");
        assertTrue(events.stream().anyMatch(e -> e instanceof SessionEvent.Sent s && s.message().command().equals("JOIN")));
    }

    @Test
    void housekeepingIsNotReported() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv 001 wirc :Welcome");
        awaitState(SessionState.CONNECTED);
        sync();
        server.send(":srv NOTICE wirc :hello");
        sync();
        List<String> received = events.stream()
                .filter(e -> e instanceof SessionEvent.Received)
                .map(e -> ((SessionEvent.Received) e).message().command())
                .toList();
        assertEquals(List.of("001", "NOTICE"), received);
    }

    @Test
    void disconnectSendsQuit() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv 001 wirc :Welcome");
        awaitState(SessionState.CONNECTED);
        session.disconnect("see you");
        server.expect("QUIT :see you");
        server.dropClient();
        awaitState(SessionState.DISCONNECTED);
    }

    @Test
    void reconnectsWhenTheServerDropsUs() throws Exception {
        newSession(null);
        connectAndExpectRegistration();
        server.send(":srv 001 wirc :Welcome");
        awaitState(SessionState.CONNECTED);
        server.dropClient();
        awaitState(SessionState.WAITING_TO_RECONNECT);
        assertTrue(events.stream().anyMatch(e -> e instanceof SessionEvent.Warning w && w.text().startsWith("Disconnected")));
    }

    @Test
    void sendWhileDisconnectedWarns() {
        newSession(null);
        assertFalse(session.send(IrcMessage.of("JOIN", "#x")));
        assertTrue(events.stream().anyMatch(e -> e instanceof SessionEvent.Warning));
    }

    @Test
    void helpers() {
        assertEquals("nick_", IrcSession.alternativeNick("nick", 1));
        assertEquals("nick__", IrcSession.alternativeNick("nick", 2));
        assertTrue(IrcSession.alternativeNick("nick", 3).matches("nick\\d{3}"));
        assertEquals(Map.of("a", "", "b", "1,2", "c", ""), IrcSession.parseCaps("a b=1,2 ~c"));
    }

    @Test
    void saslPayloadIsChunked() {
        String longPassword = "x".repeat(600);
        List<String> lines = SaslPlain.responseLines("acct", longPassword);
        assertEquals(400, lines.getFirst().length());
        assertTrue(lines.getLast().length() < 400);

        // Exactly 300 bytes of payload encode to exactly 400 base64 chars, so a "+" must follow.
        String exact = "y".repeat(300 - "a\0a\0".length());
        assertEquals(List.of("+"), SaslPlain.responseLines("a", exact).subList(1, 2));
    }

    @Test
    void configHidesPasswords() {
        SessionConfig config = new SessionConfig(ServerAddress.tls("irc.example"), "n", null, null, "pw1",
                new AccountLogin("acct", "pw2", AccountLogin.Method.AUTO));
        assertFalse(config.toString().contains("pw1"));
        assertFalse(config.toString().contains("pw2"));
    }
}
