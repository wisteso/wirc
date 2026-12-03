package com.wisteso.wirc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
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
    void noticesKeepTheSender() {
        Line line = format(":NickServ!s@services NOTICE wirc :This nickname is registered");
        assertEquals("NickServ", line.nick());
        assertEquals("This nickname is registered", line.text());
        assertEquals(LineKind.NOTICE, line.kind());
    }

    @Test
    void usesServerTime() {
        Line line = format("@time=2026-12-02T14:02:00Z :srv 372 wirc :- hi");
        assertEquals(Instant.parse("2026-12-02T14:02:00Z"), line.time());
    }

    @Test
    void highlighter() {
        var rfc = com.wisteso.wirc.irc.protocol.CaseMapping.RFC1459;
        assertEquals(true, Highlighter.mentions("wisteso: hi", "Wisteso", rfc));
        assertEquals(true, Highlighter.mentions("hi wisteso!", "wisteso", rfc));
        assertEquals(true, Highlighter.mentions("ping [w]", "{W}", rfc));
        assertEquals(false, Highlighter.mentions("wistesobot says hi", "wisteso", rfc));
        assertEquals(false, Highlighter.mentions("_wisteso", "wisteso", rfc));
        assertEquals(true, Highlighter.mentions("x wisteso wistesob", "wisteso", rfc));
    }
}
