package com.wisteso.wirc.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.protocol.PrefixModes;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionConfig;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NetworkTest {

    private static Network network(String name) {
        SessionConfig config = SessionConfig.simple(ServerAddress.tls("irc.libera.chat"), "wirc");
        return new Network(name, new IrcSession(config, Runnable::run, e -> { }), Runnable::run);
    }

    @Test
    void nameFromHostSkipsCommonPrefixes() {
        assertEquals("Libera", Network.nameFromHost("irc.libera.chat"));
        assertEquals("Oftc", Network.nameFromHost("irc.oftc.net"));
        assertEquals("Example", Network.nameFromHost("example.org"));
        assertEquals("Localhost", Network.nameFromHost("localhost"));
    }

    @Test
    void customNameWinsAndBlankMeansAutomatic() {
        assertEquals("Home", network(" Home ").name());
        assertEquals("Libera", network("  ").name());
    }

    @Test
    void buffersAreFoundCaseInsensitively() {
        Network network = network(null);
        Channel channel = network.channelOrCreate("#Java");
        assertEquals(channel, network.channel("#java"));
        Buffer query = network.queryOrCreate("Kestrel");
        assertEquals(query, network.find("kestrel"));
        network.remove(query);
        assertFalse(network.contains(query));
    }

    @Test
    void unreadAndMentionsAreCountedUntilActive() {
        AtomicInteger changes = new AtomicInteger();
        Buffer buffer = new Buffer(Buffer.Kind.CHANNEL, "#c", changes::incrementAndGet);
        buffer.add(Line.system(LineKind.INFO, "x joined."));
        assertFalse(buffer.isUnread()); // joins don't count

        buffer.add(Line.chat(Instant.now(), LineKind.MESSAGE, "x", "hi", false, false));
        buffer.add(Line.chat(Instant.now(), LineKind.MESSAGE, "x", "wirc: hi", true, false));
        assertTrue(buffer.isUnread());
        assertEquals(1, buffer.mentions());

        buffer.setActive(true);
        assertFalse(buffer.isUnread());
        assertEquals(0, buffer.mentions());
        buffer.add(Line.chat(Instant.now(), LineKind.MESSAGE, "x", "wirc!", true, false));
        assertEquals(0, buffer.mentions()); // the user is looking at it
        assertTrue(changes.get() > 0);
    }

    @Test
    void membersFromNames() {
        PrefixModes prefixes = PrefixModes.parse("(qov)~@+");
        Member member = Member.fromNames("@+kestrel!u@h", prefixes);
        assertEquals("kestrel", member.nick());
        assertEquals("@+", member.prefixes());
        member.addPrefix('~', prefixes);
        assertEquals("~@+", member.prefixes());
        assertEquals('~', member.highestPrefix());
        member.removePrefix('@');
        assertEquals("~+", member.prefixes());
    }
}
