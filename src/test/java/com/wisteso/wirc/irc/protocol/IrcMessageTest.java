package com.wisteso.wirc.irc.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IrcMessageTest {

    @Test
    void parsesCommandOnly() {
        IrcMessage m = IrcMessage.parse("PING");
        assertEquals("PING", m.command());
        assertEquals(List.of(), m.params());
        assertNull(m.source());
        assertEquals(Map.of(), m.tags());
    }

    @Test
    void parsesSourceParamsAndTrailing() {
        IrcMessage m = IrcMessage.parse(":nick!user@host.example PRIVMSG #java :hello there world\r\n");
        assertEquals("nick", m.source().nick());
        assertEquals("user", m.source().user());
        assertEquals("host.example", m.source().host());
        assertEquals("PRIVMSG", m.command());
        assertEquals(List.of("#java", "hello there world"), m.params());
        assertEquals("hello there world", m.lastParam());
    }

    @Test
    void parsesServerSourceAndNumeric() {
        IrcMessage m = IrcMessage.parse(":irc.example.net 001 wirc :Welcome to the network");
        assertTrue(m.isNumeric());
        assertTrue(m.source().isServer());
        assertEquals("irc.example.net", m.sourceName());
        assertEquals("wirc", m.param(0));
    }

    @Test
    void emptyTrailingParamIsKept() {
        IrcMessage m = IrcMessage.parse(":a!b@c TOPIC #chan :");
        assertEquals(List.of("#chan", ""), m.params());
        assertEquals(":a!b@c TOPIC #chan :", m.toLine());
    }

    @Test
    void trailingParamMayContainColons() {
        IrcMessage m = IrcMessage.parse("PRIVMSG #a ::) see http://x.y");
        assertEquals(":) see http://x.y", m.param(1));
    }

    @Test
    void toleratesExtraSpaces() {
        IrcMessage m = IrcMessage.parse(":srv  MODE   #chan  +o   nick");
        assertEquals("MODE", m.command());
        assertEquals(List.of("#chan", "+o", "nick"), m.params());
    }

    @Test
    void commandIsUpperCased() {
        assertEquals("PRIVMSG", IrcMessage.parse("privmsg #a b").command());
    }

    @Test
    void missingParamReturnsEmptyString() {
        IrcMessage m = IrcMessage.parse("PING");
        assertEquals("", m.param(0));
        assertEquals("", m.lastParam());
    }

    @Test
    void parsesTagsWithEscapes() {
        IrcMessage m = IrcMessage.parse(
                "@time=2026-12-02T14:02:11.123Z;msgid=abc;flag;+example/x=semi\\:colon\\sand\\\\slash :n!u@h PRIVMSG #c :hi");
        assertEquals("2026-12-02T14:02:11.123Z", m.tag("time"));
        assertEquals("abc", m.tag("msgid"));
        assertEquals("", m.tag("flag"));
        assertEquals("semi;colon and\\slash", m.tag("+example/x"));
        assertEquals(Optional.of(Instant.parse("2026-12-02T14:02:11.123Z")), m.serverTime());
    }

    @Test
    void tagValueUnescapingEdgeCases() {
        assertEquals("ab", IrcMessage.unescapeTagValue("a\\b"));
        assertEquals("a", IrcMessage.unescapeTagValue("a\\"));
        assertEquals("\r\n", IrcMessage.unescapeTagValue("\\r\\n"));
    }

    @Test
    void lastDuplicateTagWins() {
        assertEquals("2", IrcMessage.parse("@a=1;a=2 PING").tag("a"));
    }

    @Test
    void badServerTimeIsIgnored() {
        assertEquals(Optional.empty(), IrcMessage.parse("@time=yesterday PING").serverTime());
    }

    @Test
    void serializesWithTrailingOnlyWhenNeeded() {
        assertEquals("NICK wirc", IrcMessage.of("NICK", "wirc").toLine());
        assertEquals("PRIVMSG #a :hello world", IrcMessage.of("PRIVMSG", "#a", "hello world").toLine());
        assertEquals("PRIVMSG #a ::)", IrcMessage.of("PRIVMSG", "#a", ":)").toLine());
        assertEquals("USER u 0 * :Real Name", IrcMessage.of("USER", "u", "0", "*", "Real Name").toLine());
    }

    @Test
    void roundTripsTagsAndSource() {
        String line = "@a=x\\sy;b :n!u@h PRIVMSG #c :hi there";
        assertEquals(line, IrcMessage.parse(line).toLine());
    }

    @Test
    void rejectsBadMiddleParams() {
        assertThrows(IllegalArgumentException.class, () -> IrcMessage.of("PRIVMSG", "#a b", "text"));
        assertThrows(IllegalArgumentException.class, () -> IrcMessage.of("PRIVMSG", "", "text"));
        assertThrows(IllegalArgumentException.class, () -> IrcMessage.of("KICK", ":x", "nick"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"line\r\nQUIT", "a\nb", "nul\0"})
    void rejectsLineBreaksInParams(String param) {
        assertThrows(IllegalArgumentException.class, () -> IrcMessage.of("PRIVMSG", "#a", param));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", ":source.only", "@tag=1", "@tag=1 :src"})
    void rejectsLinesWithoutCommand(String line) {
        assertThrows(IllegalArgumentException.class, () -> IrcMessage.parse(line));
    }

    @Test
    void sourceWithoutUserOrHost() {
        Source s = Source.parse("nick@host");
        assertEquals("nick", s.nick());
        assertNull(s.user());
        assertEquals("host", s.host());
    }
}
