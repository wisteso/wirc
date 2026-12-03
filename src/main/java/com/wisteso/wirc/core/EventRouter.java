package com.wisteso.wirc.core;

import com.wisteso.wirc.irc.protocol.CaseMapping;
import com.wisteso.wirc.irc.protocol.Ctcp;
import com.wisteso.wirc.irc.protocol.Formatting;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.protocol.ModeChange;
import com.wisteso.wirc.irc.protocol.PrefixModes;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionConfig;
import com.wisteso.wirc.irc.session.SessionEvent;
import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.model.Member;
import com.wisteso.wirc.model.Network;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Keeps a {@link Network}'s buffers up to date from its session's events: puts each message in the
 * right buffer, tracks who's in which channel, answers CTCP requests and rejoins channels after a
 * reconnect. Runs on the UI thread.
 */
public final class EventRouter {

    private static final Duration CTCP_REPLY_INTERVAL = Duration.ofSeconds(2);
    /** The typing spec: "active" is stale if not repeated within 6 seconds. */
    static final Duration TYPING_LAPSE = Duration.ofSeconds(6);
    private static final int MAX_JOIN_LINE = 400;

    private Network network;
    private Instant lastCtcpReply = Instant.EPOCH;

    private EventRouter() {
    }

    /** Creates a network whose session reports to a new router, on the given (UI) executor. */
    public static Network newNetwork(String customName, SessionConfig config, Executor uiExecutor) {
        return create(customName, config, uiExecutor).network;
    }

    static EventRouter create(String customName, SessionConfig config, Executor uiExecutor) {
        EventRouter router = new EventRouter();
        IrcSession session = new IrcSession(config, uiExecutor, router::handle);
        router.network = new Network(customName, session, uiExecutor);
        return router;
    }

    Network network() {
        return network;
    }

    void handle(SessionEvent event) {
        switch (event) {
            case SessionEvent.Info e -> status().add(Line.system(LineKind.INFO, e.text()));
            case SessionEvent.Warning e -> status().add(Line.system(LineKind.WARNING, e.text()));
            case SessionEvent.StateChanged e -> {
                if (e.state() == SessionState.DISCONNECTED || e.state() == SessionState.WAITING_TO_RECONNECT) {
                    onConnectionLost();
                }
                network.changed();
            }
            case SessionEvent.Registered e -> {
                rejoinChannels();
                network.changed();
            }
            case SessionEvent.NickChanged e -> network.changed();
            case SessionEvent.Sent e -> onSent(e.message());
            case SessionEvent.Received e -> onReceived(e.message());
        }
    }

    // ---- connection ----

    private void onConnectionLost() {
        for (Channel channel : network.channels()) {
            if (channel.isJoined()) {
                channel.setJoined(false);
                channel.setWantsRejoin(true);
                channel.clearMembers();
                channel.add(Line.system(LineKind.WARNING, "Disconnected."));
            }
        }
    }

    private void rejoinChannels() {
        List<String> names = new ArrayList<>();
        for (Channel channel : network.channels()) {
            if (channel.wantsRejoin() || (channel.isPinned() && !channel.isJoined())) {
                channel.setWantsRejoin(false);
                names.add(channel.name());
            }
        }
        StringBuilder batch = new StringBuilder();
        for (String name : names) {
            if (!batch.isEmpty() && batch.length() + 1 + name.length() > MAX_JOIN_LINE) {
                session().sendQuietly(IrcMessage.of("JOIN", batch.toString()));
                batch.setLength(0);
            }
            batch.append(batch.isEmpty() ? "" : ",").append(name);
        }
        if (!batch.isEmpty()) {
            session().sendQuietly(IrcMessage.of("JOIN", batch.toString()));
        }
    }

    // ---- what the user sent ----

    private void onSent(IrcMessage m) {
        boolean notice = m.command().equals("NOTICE");
        if (!(notice || m.command().equals("PRIVMSG")) || session().hasCap("echo-message")) {
            return; // with echo-message the server sends our messages back, and they're shown then
        }
        String target = stripStatusPrefix(m.param(0));
        String text = m.param(1);
        Ctcp ctcp = Ctcp.parse(text);
        if (ctcp != null && !ctcp.command().equals("ACTION")) {
            return;
        }
        LineKind kind = ctcp != null ? LineKind.ACTION : notice ? LineKind.NOTICE : LineKind.MESSAGE;
        Buffer buffer = outgoingBuffer(target, notice);
        String body = ctcp != null ? ctcp.args() : ServicesPasswords.mask(target, text);
        buffer.add(Line.chat(Instant.now(), kind, session().nick(), body, false, true));
    }

    private Buffer outgoingBuffer(String target, boolean notice) {
        if (network.isChannelName(target)) {
            Channel channel = network.channel(target);
            return channel != null ? channel : status();
        }
        if (notice) {
            Buffer query = network.query(target);
            return query != null ? query : status();
        }
        return network.queryOrCreate(target);
    }

    // ---- what the server sent ----

    private void onReceived(IrcMessage m) {
        switch (m.command()) {
            case "PRIVMSG", "NOTICE" -> onMessage(m);
            case "JOIN" -> onJoin(m);
            case "PART" -> onPart(m);
            case "KICK" -> onKick(m);
            case "QUIT" -> onQuit(m);
            case "NICK" -> onNick(m);
            case "TOPIC" -> onTopic(m);
            case "MODE" -> onMode(m);
            case "AWAY" -> onAway(m);
            case "CHGHOST", "ACCOUNT", "SETNAME" -> {
                // nothing shown yet
            }
            case "TAGMSG" -> onTagMsg(m);
            case "BATCH" -> {
                // the +id/-id brackets around netsplits and the like; the messages inside are handled normally
            }
            case "331" -> topicReply(m, ""); // RPL_NOTOPIC
            case "332" -> topicReply(m, m.param(2)); // RPL_TOPIC
            case "333" -> topicWhoTime(m); // RPL_TOPICWHOTIME
            case "353" -> namesReply(m); // RPL_NAMREPLY
            case "366" -> endOfNames(m); // RPL_ENDOFNAMES
            case "324", "329" -> {
                // channel modes and creation time: not shown
            }
            default -> {
                // Numerics about a channel or nick we have a buffer for go there, the rest to Status.
                Buffer buffer = m.isNumeric() && m.paramCount() > 2 ? network.find(m.param(1)) : null;
                (buffer != null ? buffer : status()).add(StatusFormatter.format(m));
            }
        }
    }

    // ---- typing (https://ircv3.net/specs/client-tags/typing) ----

    /**
     * Tags without text: typing notifications drive the "… is typing" line. Anything else (reactions,
     * for now) is ignored. Never shown in Status.
     */
    private void onTagMsg(IrcMessage m) {
        String state = m.tag("+typing");
        if (state == null) {
            state = m.tag("+draft/typing"); // the tag's name before the spec was finished
        }
        String from = m.sourceName();
        if (state == null || from.isEmpty() || isMe(from)) {
            return;
        }
        String target = stripStatusPrefix(m.param(0));
        // A typing notification never opens a direct message by itself.
        Buffer buffer = network.isChannelName(target) ? network.channel(target) : network.query(from);
        if (buffer != null) {
            // "paused" means they stopped typing for now, so it isn't shown either.
            buffer.setTyping(from, state.equals("active") ? Instant.now().plus(TYPING_LAPSE) : null);
        }
    }

    /** They left, quit or changed nick: whatever they were typing won't arrive under this name here. */
    private void stoppedTyping(String nick) {
        network.status().setTyping(nick, null);
        network.channels().forEach(channel -> channel.setTyping(nick, null));
        network.queries().forEach(query -> query.setTyping(nick, null));
    }

    private void onMessage(IrcMessage m) {
        boolean notice = m.command().equals("NOTICE");
        Instant time = time(m);
        String from = m.sourceName();
        String target = stripStatusPrefix(m.param(0));
        String text = m.param(1);
        boolean fromMe = caseMapping().equalsIgnoreCase(from, session().nick());
        boolean fromServer = m.source() == null || m.source().isServer();

        Ctcp ctcp = Ctcp.parse(text);
        if (ctcp != null && !ctcp.command().equals("ACTION")) {
            if (!fromMe) {
                onCtcp(from, ctcp, notice);
            }
            return;
        }

        Buffer buffer;
        if (network.isChannelName(target)) {
            buffer = network.channel(target);
        } else if (fromServer || target.equals("*")) {
            buffer = null;
        } else {
            String peer = fromMe ? target : from;
            // Notices (often from services like NickServ) only go to a direct message that's already open.
            buffer = notice ? network.query(peer) : network.queryOrCreate(peer);
        }
        if (buffer == null) {
            buffer = status();
        }

        LineKind kind = ctcp != null ? LineKind.ACTION : notice ? LineKind.NOTICE : LineKind.MESSAGE;
        String body = ctcp != null ? ctcp.args() : fromMe ? ServicesPasswords.mask(target, text) : text;
        buffer.setTyping(from, null); // the message they were typing has arrived
        boolean highlight = !fromMe && buffer.kind() == Buffer.Kind.CHANNEL
                && Highlighter.mentions(Formatting.strip(body), session().nick(), caseMapping());
        buffer.add(Line.chat(time, kind, fromServer && from.isEmpty() ? "server" : from, body, highlight, fromMe));
    }

    private void onCtcp(String from, Ctcp ctcp, boolean isReply) {
        if (isReply) {
            status().add(Line.system(LineKind.INFO, "CTCP " + ctcp.command() + " reply from " + from
                    + (ctcp.args().isEmpty() ? "" : ": " + ctcp.args())));
            return;
        }
        status().add(Line.system(LineKind.INFO, from + " sent a CTCP " + ctcp.command() + " request."));
        String reply = switch (ctcp.command()) {
            case "VERSION" -> ClientInfo.nameWithVersion() + " - " + ClientInfo.URL;
            case "PING" -> ctcp.args();
            case "TIME" -> ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME);
            case "CLIENTINFO" -> "ACTION CLIENTINFO PING TIME VERSION";
            default -> null;
        };
        Instant now = Instant.now();
        if (reply != null && Duration.between(lastCtcpReply, now).compareTo(CTCP_REPLY_INTERVAL) >= 0) {
            lastCtcpReply = now;
            session().sendQuietly(IrcMessage.of("NOTICE", from, new Ctcp(ctcp.command(), reply).encode()));
        }
    }

    private void onJoin(IrcMessage m) {
        String name = m.param(0);
        String nick = m.sourceName();
        if (isMe(nick)) {
            Channel channel = network.channelOrCreate(name);
            channel.clearMembers();
            channel.setJoined(true);
            channel.add(Line.system(time(m), LineKind.INFO, "You joined " + channel.name() + "."));
            if (network.takeExpectedJoin(name)) {
                network.requestSelect(channel);
            }
            return;
        }
        Channel channel = network.channel(name);
        if (channel != null) {
            channel.addMember(new Member(nick, ""));
            channel.add(Line.system(time(m), LineKind.INFO, nick + " joined."));
        }
    }

    private void onPart(IrcMessage m) {
        Channel channel = network.channel(m.param(0));
        if (channel == null) {
            return;
        }
        String nick = m.sourceName();
        channel.setTyping(nick, null);
        if (isMe(nick)) {
            if (channel.isPinned()) {
                channel.setJoined(false); // pinned: it stays in the list, dimmed
                channel.clearMembers();
                channel.add(Line.system(time(m), LineKind.INFO, "You left " + channel.name() + "."));
            } else {
                network.remove(channel); // leaving a channel closes it
            }
            return;
        }
        channel.removeMember(nick);
        channel.add(Line.system(time(m), LineKind.INFO, nick + " left" + reason(m.param(1)) + "."));
    }

    private void onKick(IrcMessage m) {
        Channel channel = network.channel(m.param(0));
        if (channel == null) {
            return;
        }
        String victim = m.param(1);
        String by = m.sourceName();
        channel.setTyping(victim, null);
        if (isMe(victim)) {
            channel.setJoined(false);
            channel.clearMembers();
            channel.add(Line.system(time(m), LineKind.WARNING,
                    "You were kicked by " + by + reason(m.param(2)) + ". Use /join to go back in."));
        } else {
            channel.removeMember(victim);
            channel.add(Line.system(time(m), LineKind.INFO, victim + " was kicked by " + by + reason(m.param(2)) + "."));
        }
    }

    private void onQuit(IrcMessage m) {
        String nick = m.sourceName();
        stoppedTyping(nick);
        String text = nick + " quit" + reason(m.param(0)) + ".";
        for (Channel channel : network.channels()) {
            if (channel.removeMember(nick) != null) {
                channel.add(Line.system(time(m), LineKind.INFO, text));
            }
        }
        Buffer query = network.query(nick);
        if (query != null) {
            query.add(Line.system(time(m), LineKind.INFO, text));
        }
    }

    private void onNick(IrcMessage m) {
        String oldNick = m.sourceName();
        String newNick = m.param(0);
        stoppedTyping(oldNick);
        // The session has already updated our nick, so "was it me?" compares against the new one.
        boolean me = isMe(newNick);
        String text = me ? "You are now known as " + newNick + "." : oldNick + " is now known as " + newNick + ".";
        for (Channel channel : network.channels()) {
            if (channel.hasMember(oldNick)) {
                channel.renameMember(oldNick, newNick);
                channel.add(Line.system(time(m), LineKind.INFO, text));
            }
        }
        Buffer query = network.query(oldNick);
        if (query != null && network.query(newNick) == null) {
            query.rename(newNick);
            query.add(Line.system(time(m), LineKind.INFO, text));
        }
        if (me) {
            status().add(Line.system(time(m), LineKind.INFO, text));
        }
    }

    private void onTopic(IrcMessage m) {
        Channel channel = network.channel(m.param(0));
        if (channel != null) {
            channel.setTopic(m.param(1));
            String text = m.param(1).isEmpty()
                    ? m.sourceName() + " cleared the topic."
                    : m.sourceName() + " changed the topic to: " + m.param(1);
            channel.add(Line.system(time(m), LineKind.INFO, text));
        }
    }

    private void onMode(IrcMessage m) {
        String target = m.param(0);
        Channel channel = network.isChannelName(target) ? network.channel(target) : null;
        if (channel == null) {
            status().add(StatusFormatter.format(m));
            return;
        }
        PrefixModes prefixModes = session().isupport().prefix();
        List<String> modeParams = StatusFormatter.rest(m.params(), 1);
        for (ModeChange change : ModeChange.parse(modeParams, session().isupport())) {
            char symbol = prefixModes.symbolForMode(change.mode());
            Member member = symbol != 0 && change.argument() != null ? channel.member(change.argument()) : null;
            if (member != null) {
                if (change.adding()) {
                    member.addPrefix(symbol, prefixModes);
                } else {
                    member.removePrefix(symbol);
                }
                channel.memberChanged();
            }
        }
        channel.add(Line.system(time(m), LineKind.INFO,
                m.sourceName() + " sets mode " + String.join(" ", modeParams) + "."));
    }

    private void onAway(IrcMessage m) {
        boolean away = m.paramCount() > 0;
        for (Channel channel : network.channels()) {
            Member member = channel.member(m.sourceName());
            if (member != null && member.isAway() != away) {
                member.setAway(away);
                channel.memberChanged();
            }
        }
    }

    private void topicReply(IrcMessage m, String topic) {
        Channel channel = network.channel(m.param(1));
        if (channel == null) {
            status().add(StatusFormatter.format(m));
            return;
        }
        channel.setTopic(topic);
        if (!topic.isEmpty()) {
            channel.add(Line.system(time(m), LineKind.INFO, "Topic: " + topic));
        }
    }

    private void topicWhoTime(IrcMessage m) {
        Channel channel = network.channel(m.param(1));
        if (channel == null) {
            return;
        }
        String setter = m.param(2);
        int bang = setter.indexOf('!');
        if (bang > 0) {
            setter = setter.substring(0, bang);
        }
        String when = "";
        try {
            Instant at = Instant.ofEpochSecond(Long.parseLong(m.param(3)));
            when = " on " + DateTimeFormatter.ofPattern("MMM d, yyyy").withZone(java.time.ZoneId.systemDefault()).format(at);
        } catch (NumberFormatException ignored) {
            // no time given
        }
        channel.add(Line.system(time(m), LineKind.INFO, "Topic set by " + setter + when + "."));
    }

    private void namesReply(IrcMessage m) {
        // 353 <me> <symbol> <channel> :<names>
        Channel channel = network.channel(m.param(2));
        if (channel == null) {
            status().add(StatusFormatter.format(m));
            return;
        }
        PrefixModes prefixModes = session().isupport().prefix();
        for (String entry : m.param(3).split(" ")) {
            if (!entry.isEmpty()) {
                channel.addName(Member.fromNames(entry, prefixModes));
            }
        }
    }

    private void endOfNames(IrcMessage m) {
        Channel channel = network.channel(m.param(1));
        if (channel != null) {
            channel.endNames();
        }
    }

    // ---- helpers ----

    private boolean isMe(String nick) {
        return caseMapping().equalsIgnoreCase(nick, session().nick());
    }

    /** Messages to "@#channel" (STATUSMSG) are shown in #channel. */
    private String stripStatusPrefix(String target) {
        int i = 0;
        PrefixModes prefixModes = session().isupport().prefix();
        while (i < target.length() - 1 && prefixModes.isSymbol(target.charAt(i))) {
            i++;
        }
        String rest = target.substring(i);
        return i > 0 && network.isChannelName(rest) ? rest : target;
    }

    private static String reason(String reason) {
        return reason == null || reason.isEmpty() ? "" : " (" + reason + ")";
    }

    private static Instant time(IrcMessage m) {
        return m.serverTime().orElseGet(Instant::now);
    }

    private IrcSession session() {
        return network.session();
    }

    private CaseMapping caseMapping() {
        return session().isupport().caseMapping();
    }

    private Buffer status() {
        return network.status();
    }
}
