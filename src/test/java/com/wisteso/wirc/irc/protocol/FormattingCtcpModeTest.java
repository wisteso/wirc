package com.wisteso.wirc.irc.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class FormattingCtcpModeTest {

    @Test
    void stripsFormattingCodes() {
        assertEquals("plain", Formatting.strip("plain"));
        assertEquals("bold and italic", Formatting.strip("\u0002bold\u0002 and \u001Ditalic\u000F"));
        assertEquals("red on blue", Formatting.strip("\u00034,12red\u0003 on blue"));
        assertEquals(" apples", Formatting.strip("\u00035 apples")); // \x035 is colour 5
        assertEquals("5 apples", Formatting.strip("\u0003\u00025 apples")); // colour reset, then bold
        assertEquals(",keeps comma", Formatting.strip("\u00033,keeps comma"));
        assertEquals("hex", Formatting.strip("\u0004FF0000,00FF00hex"));
    }

    @Test
    void parsesCtcp() {
        assertEquals(new Ctcp("ACTION", "waves"), Ctcp.parse("\u0001ACTION waves\u0001"));
        assertEquals(new Ctcp("VERSION", ""), Ctcp.parse("\u0001version\u0001"));
        assertEquals(new Ctcp("PING", "123"), Ctcp.parse("\u0001PING 123")); // missing closing delimiter
        assertNull(Ctcp.parse("hello"));
        assertNull(Ctcp.parse("\u0001"));
        assertEquals("\u0001ACTION dances\u0001", Ctcp.action("dances"));
    }

    @Test
    void parsesModeChanges() {
        ISupport isupport = new ISupport();
        isupport.update(IrcMessage.parse(":s 005 me CHANMODES=beI,k,l,imnst PREFIX=(ov)@+ :are supported"));
        List<ModeChange> changes = ModeChange.parse(List.of("+ov-k+l-l+b", "alice", "bob", "secret", "10", "*!*@bad"), isupport);
        assertEquals(List.of(
                new ModeChange(true, 'o', "alice"),
                new ModeChange(true, 'v', "bob"),
                new ModeChange(false, 'k', "secret"),
                new ModeChange(true, 'l', "10"),
                new ModeChange(false, 'l', null),
                new ModeChange(true, 'b', "*!*@bad")), changes);
    }
}
