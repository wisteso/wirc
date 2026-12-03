package com.wisteso.wirc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.session.SessionConfig;
import com.wisteso.wirc.irc.session.SessionEvent;
import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.model.Network;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Feeds server messages to the router and checks what lands where. Our nick is "me". */
class EventRouterTest {

    private EventRouter router;
    private Network network;

    @BeforeEach
    void setUp() {
        router = EventRouter.create(null, SessionConfig.simple(ServerAddress.tls("irc.example"), "me"), Runnable::run);
        network = router.network();
    }

    private void receive(String line) {
        router.handle(new SessionEvent.Received(IrcMessage.parse(line)));
    }

    private static Line last(Buffer buffer) {
        return buffer.lines().getLast();
    }

    private Channel joinedJava() {
        receive(":me!u@h JOIN #java");
        receive(":srv 353 me = #java :@op +voiced plain me");
        receive(":srv 366 me #java :End of /NAMES list.");
        return network.channel("#java");
    }

    @Test
    void ownJoinCreatesChannelAndNamesFillIt() {
        Channel channel = joinedJava();
        assertNotNull(channel);
        assertTrue(channel.isJoined());
        assertEquals(4, channel.memberCount());
        assertEquals("@", channel.member("op").prefixes());
        assertEquals("+", channel.member("VOICED").prefixes());
    }

    @Test
    void channelMessagesGoToTheChannelAndMentionsHighlight() {
        Channel channel = joinedJava();
        receive(":op!u@h PRIVMSG #java :hello everyone");
        assertEquals("hello everyone", last(channel).text());
        assertFalse(last(channel).highlight());
        assertTrue(channel.isUnread());
        assertEquals(0, channel.mentions());

        receive(":op!u@h PRIVMSG #java :me: are you there?");
        assertTrue(last(channel).highlight());
        assertEquals(1, channel.mentions());
    }

    @Test
    void privateMessagesOpenADirectMessage() {
        receive(":kestrel!u@h PRIVMSG me :hi there");
        Buffer query = network.query("kestrel");
        assertNotNull(query);
        assertEquals(1, query.mentions());
        assertEquals("kestrel", last(query).nick());
    }

    @Test
    void servicesNoticesGoToStatus() {
        receive(":NickServ!s@services. NOTICE me :This nickname is registered.");
        assertNull(network.query("NickServ"));
        assertEquals(LineKind.NOTICE, last(network.status()).kind());
    }

    @Test
    void actionsAreRecognised() {
        Channel channel = joinedJava();
        receive(":op!u@h PRIVMSG #java :\u0001ACTION waves\u0001");
        assertEquals(LineKind.ACTION, last(channel).kind());
        assertEquals("waves", last(channel).text());
    }

    @Test
    void joinsPartsQuitsAndNickChangesUpdateMembers() {
        Channel channel = joinedJava();
        receive(":newbie!u@h JOIN #java");
        assertTrue(channel.hasMember("newbie"));
        receive(":newbie!u@h NICK :oldtimer");
        assertFalse(channel.hasMember("newbie"));
        assertTrue(channel.hasMember("oldtimer"));
        receive(":oldtimer!u@h PART #java :bye");
        assertFalse(channel.hasMember("oldtimer"));
        receive(":plain!u@h QUIT :gone");
        assertFalse(channel.hasMember("plain"));
        assertEquals("plain quit (gone).", last(channel).text());
    }

    @Test
    void modesChangePrefixes() {
        Channel channel = joinedJava();
        receive(":op!u@h MODE #java +o-v plain voiced");
        assertEquals("@", channel.member("plain").prefixes());
        assertEquals("", channel.member("voiced").prefixes());
    }

    @Test
    void ownPartClosesTheChannelButKickKeepsIt() {
        joinedJava();
        receive(":op!u@h KICK #java me :behave");
        Channel channel = network.channel("#java");
        assertNotNull(channel);
        assertFalse(channel.isJoined());
        assertEquals(LineKind.WARNING, last(channel).kind());

        receive(":me!u@h JOIN #java");
        receive(":me!u@h PART #java");
        assertNull(network.channel("#java"));
    }

    @Test
    void pinnedChannelsStayListedAfterLeaving() {
        Channel channel = joinedJava();
        channel.setPinned(true);
        receive(":me!u@h PART #java :bye");
        assertSame(channel, network.channel("#java"));
        assertFalse(channel.isJoined());
        assertEquals(0, channel.memberCount());

        Channel unpinned = network.channelOrCreate("#other");
        receive(":me!u@h JOIN #other");
        receive(":me!u@h PART #other");
        assertNull(network.channel("#other"));
        assertFalse(network.contains(unpinned));
    }

    @Test
    void topicIsTracked() {
        Channel channel = joinedJava();
        receive(":srv 332 me #java :Java help");
        assertEquals("Java help", channel.topic());
        receive(":op!u@h TOPIC #java :New topic");
        assertEquals("New topic", channel.topic());
    }

    @Test
    void disconnectMarksChannelsForRejoin() {
        Channel channel = joinedJava();
        router.handle(new SessionEvent.StateChanged(SessionState.WAITING_TO_RECONNECT));
        assertFalse(channel.isJoined());
        assertTrue(channel.wantsRejoin());
        assertEquals(0, channel.memberCount());
    }

    @Test
    void sentMessagesAreShownWithoutEchoMessage() {
        Channel channel = joinedJava();
        router.handle(new SessionEvent.Sent(IrcMessage.of("PRIVMSG", "#java", "my message")));
        assertTrue(last(channel).self());
        assertFalse(channel.isUnread());

        router.handle(new SessionEvent.Sent(IrcMessage.of("PRIVMSG", "kestrel", "psst")));
        assertEquals("psst", last(network.query("kestrel")).text());
    }

    @Test
    void ownMessagesToNickServHideThePassword() {
        receive(":me!u@h PRIVMSG NickServ :IDENTIFY me secret");
        assertEquals("IDENTIFY me " + ServicesPasswords.MASK, last(network.query("NickServ")).text());
        assertEquals("REGISTER " + ServicesPasswords.MASK + " me@example.com",
                ServicesPasswords.mask("nickserv", "REGISTER hunter2 me@example.com"));
        assertEquals("GHOST me", ServicesPasswords.mask("NickServ", "GHOST me"));
        assertEquals("GHOST me " + ServicesPasswords.MASK, ServicesPasswords.mask("NickServ", "GHOST me pw"));
        assertEquals("IDENTIFY secret", ServicesPasswords.mask("ChanServ", "IDENTIFY secret"));
        assertEquals("INFO me", ServicesPasswords.mask("NickServ", "INFO me"));
    }

    @Test
    void numericsAboutABufferGoThere() {
        Channel channel = joinedJava();
        receive(":srv 404 me #java :Cannot send to channel");
        assertEquals(LineKind.WARNING, last(channel).kind());
        receive(":srv 401 me ghost :No such nick");
        assertEquals("ghost No such nick", last(network.status()).text());
    }

    @Test
    void typingNotificationsAndBatchMarkersAreNotShown() {
        Channel channel = joinedJava();
        int statusBefore = network.status().lines().size();
        int channelBefore = channel.lines().size();
        receive("@+typing=active :plain!u@h TAGMSG #java");
        receive("@+draft/react=lol;+draft/reply=abc :plain!u@h TAGMSG #java");
        receive(":srv BATCH +x1 netsplit irc.a irc.b");
        receive(":srv BATCH -x1");
        assertEquals(statusBefore, network.status().lines().size());
        assertEquals(channelBefore, channel.lines().size());
    }

    @Test
    void typingNotificationsTrackWhoIsTyping() {
        Channel channel = joinedJava();
        receive("@+typing=active :plain!u@h TAGMSG #java");
        receive("@+draft/typing=active :op!u@h TAGMSG #java");
        receive("@+typing=active :me!u@h TAGMSG #java"); // our own, echoed
        assertEquals(List.of("plain", "op"), channel.typingNicks(Instant.now()));

        receive(":plain!u@h PRIVMSG #java :sent it");
        assertEquals(List.of("op"), channel.typingNicks(Instant.now()));
        receive("@+typing=paused :op!u@h TAGMSG #java");
        assertEquals(List.of(), channel.typingNicks(Instant.now()));

        receive("@+typing=active :op!u@h TAGMSG #java");
        assertEquals(List.of(), channel.typingNicks(Instant.now().plus(EventRouter.TYPING_LAPSE).plusSeconds(1)));

        receive("@+typing=active :voiced!u@h TAGMSG #java");
        receive(":voiced!u@h QUIT :bye");
        assertEquals(List.of(), channel.typingNicks(Instant.now()));

        receive("@+typing=active :kestrel!u@h TAGMSG me");
        assertNull(network.query("kestrel")); // typing alone doesn't open a direct message
    }

    @Test
    void userJoinRequestSelectsTheChannel() {
        network.expectJoin("#wirc");
        receive(":me!u@h JOIN #wirc");
        assertSame(network.channel("#wirc"), network.takeSelectRequest());
        assertNull(network.takeSelectRequest());
    }

    @Test
    void statusMessagePrefixGoesToTheChannel() {
        Channel channel = joinedJava();
        receive(":op!u@h PRIVMSG @#java :ops only");
        assertEquals("ops only", last(channel).text());
    }

    @Test
    void channelsAndQueriesAreSorted() {
        receive(":me!u@h JOIN #zeta");
        receive(":me!u@h JOIN #Alpha");
        receive(":b!u@h PRIVMSG me :x");
        receive(":A!u@h PRIVMSG me :x");
        assertEquals(List.of("#Alpha", "#zeta"), network.channels().stream().map(Buffer::name).toList());
        assertEquals(List.of("A", "b"), network.queries().stream().map(Buffer::name).toList());
    }
}
