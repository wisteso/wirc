package com.wisteso.wirc.irc.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ISupportTest {

    @Test
    void defaultsBeforeAnything() {
        ISupport isupport = new ISupport();
        assertNull(isupport.network());
        assertEquals(CaseMapping.RFC1459, isupport.caseMapping());
        assertEquals(PrefixModes.DEFAULT, isupport.prefix());
        assertTrue(isupport.isChannel("#java"));
        assertFalse(isupport.isChannel("nick"));
    }

    @Test
    void readsTokensFrom005() {
        ISupport isupport = new ISupport();
        isupport.update(IrcMessage.parse(":srv 005 wirc NETWORK=Libera.Chat CASEMAPPING=ascii "
                + "PREFIX=(qaohv)~&@%+ CHANTYPES=# EXCEPTS :are supported by this server"));
        assertEquals("Libera.Chat", isupport.network());
        assertEquals(CaseMapping.ASCII, isupport.caseMapping());
        assertEquals("qaohv", isupport.prefix().modes());
        assertEquals("~&@%+", isupport.prefix().symbols());
        assertFalse(isupport.isChannel("&local"));
        assertTrue(isupport.has("excepts"));
        assertEquals("", isupport.get("EXCEPTS"));
    }

    @Test
    void negatedTokenRemovesIt() {
        ISupport isupport = new ISupport();
        isupport.update(IrcMessage.parse(":srv 005 wirc NETWORK=Test :are supported"));
        isupport.update(IrcMessage.parse(":srv 005 wirc -NETWORK :are supported"));
        assertNull(isupport.network());
    }

    @Test
    void unescapesHexEscapes() {
        assertEquals("My Net", ISupport.unescape("My\\x20Net"));
        assertEquals("a=b", ISupport.unescape("a\\x3Db"));
        assertEquals("bad\\xZZ", ISupport.unescape("bad\\xZZ"));
        assertEquals("end\\x2", ISupport.unescape("end\\x2"));
    }

    @Test
    void prefixModes() {
        PrefixModes p = PrefixModes.parse("(ov)@+");
        assertEquals(0, p.rankOfSymbol('@'));
        assertEquals(1, p.rankOfSymbol('+'));
        assertEquals(-1, p.rankOfSymbol('%'));
        assertEquals('@', p.symbolForMode('o'));
        assertEquals(0, p.symbolForMode('b'));
        assertEquals(PrefixModes.DEFAULT, PrefixModes.parse("(ov)@"));
        assertEquals("", PrefixModes.parse("").modes());
    }

    @Test
    void caseMappings() {
        assertEquals("nick{a}|~", CaseMapping.RFC1459.toLower("NICK[A]\\^"));
        assertEquals("nick{a}|^", CaseMapping.STRICT_RFC1459.toLower("NICK[A]\\^"));
        assertEquals("nick[a]\\^", CaseMapping.ASCII.toLower("NICK[A]\\^"));
        assertTrue(CaseMapping.RFC1459.equalsIgnoreCase("Wis[te]so", "wis{TE}SO"));
        assertFalse(CaseMapping.ASCII.equalsIgnoreCase("a[", "a{"));
        assertEquals(CaseMapping.ASCII, CaseMapping.fromToken("rfc7613"));
        assertEquals(CaseMapping.RFC1459, CaseMapping.fromToken(null));
    }
}
