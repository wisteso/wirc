package com.wisteso.wirc.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.wisteso.wirc.irc.protocol.IrcMessage;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StatusFormatterTest {

    private static Line format(String line) {
        return StatusFormatter.format(IrcMessage.parse(line));
    }

    @Test
    void numericsDropOurNick() {
        Line line = format(":srv 001 wirc :Welcome to the network");
        assertEquals("Welcome to the network", line.text());
        assertEquals(LineKind.SERVER, line.kind());
    }

    @Test
    void motdLinesLoseTheirDash() {
        assertEquals("Be nice", format(":srv 372 wirc :- Be nice").text());
    }

    @Test
    void errorNumericsAreWarnings() {
        assertEquals(LineKind.WARNING, format(":srv 403 wirc #nope :No such channel").kind());
    }

    @Test
    void noticesShowTheSender() {
        Line line = format(":NickServ!s@services NOTICE wirc :This nickname is registered");
        assertEquals("-NickServ- This nickname is registered", line.text());
        assertEquals(LineKind.NOTICE, line.kind());
    }

    @Test
    void actionsAndMessages() {
        assertEquals("[#a] * kestrel waves", format(":kestrel!u@h PRIVMSG #a :\u0001ACTION waves\u0001").text());
        assertEquals("[#a] <kestrel> hi", format(":kestrel!u@h PRIVMSG #a :hi").text());
        assertEquals("kestrel sent a CTCP VERSION request", format(":kestrel!u@h PRIVMSG wirc :\u0001VERSION\u0001").text());
    }

    @Test
    void usesServerTime() {
        Line line = format("@time=2026-12-02T14:02:00Z :a!b@c JOIN #wirc");
        assertEquals(Instant.parse("2026-12-02T14:02:00Z"), line.time());
        assertEquals("a joined #wirc", line.text());
    }
}
