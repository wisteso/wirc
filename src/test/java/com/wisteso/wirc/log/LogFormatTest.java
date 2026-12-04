package com.wisteso.wirc.log;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LogFormatTest {

    private static final ZoneId ZONE = ZoneOffset.ofHours(-5);
    private static final Instant T = Instant.parse("2026-12-02T19:02:11.734Z"); // 14:02:11 local

    @Test
    void formatsEachKind() {
        assertEquals("[2026-12-02T14:02:11] <kestrel> hello there",
                LogFormat.format(Line.chat(T, LineKind.MESSAGE, "kestrel", "hello there", false, false), ZONE));
        assertEquals("[2026-12-02T14:02:11] * kestrel waves",
                LogFormat.format(Line.chat(T, LineKind.ACTION, "kestrel", "waves", false, false), ZONE));
        assertEquals("[2026-12-02T14:02:11] -ChanServ- welcome",
                LogFormat.format(Line.chat(T, LineKind.NOTICE, "ChanServ", "welcome", false, false), ZONE));
        assertEquals("[2026-12-02T14:02:11] *** fen joined.",
                LogFormat.format(Line.system(T, LineKind.INFO, "fen joined."), ZONE));
    }

    @Test
    void readsBackWhatItWrote() {
        Instant second = Instant.parse("2026-12-02T19:02:11Z");
        for (Line line : new Line[] {
                Line.chat(second, LineKind.MESSAGE, "kestrel", "a <b> c -d- * e", false, false),
                Line.chat(second, LineKind.ACTION, "kestrel", "waves at everyone", false, false),
                Line.chat(second, LineKind.NOTICE, "Chan-Serv", "x - y", false, false),
                Line.chat(second, LineKind.MESSAGE, "me", "", false, true),
                Line.system(second, LineKind.INFO, "fen joined.")}) {
            assertEquals(line, LogFormat.parse(LogFormat.format(line, ZONE), ZONE, "Me"));
        }
    }

    @Test
    void ignoresLinesItDidntWrite() {
        assertNull(LogFormat.parse("", ZONE, "me"));
        assertNull(LogFormat.parse("hello", ZONE, "me"));
        assertNull(LogFormat.parse("[2026-13-45T99:00:00] <a> b", ZONE, "me"));
        assertNull(LogFormat.parse("[2026-12-02T14:02:11] something else", ZONE, "me"));
        assertNull(LogFormat.parse("[2026-12-02T14:02:11] <> empty nick", ZONE, "me"));
    }

    @Test
    void namesAreSafeFileNames() {
        assertEquals("#java", LogFormat.safeName("#java"));
        assertEquals("##chat", LogFormat.safeName("##chat"));
        assertEquals("irc.libera.chat", LogFormat.safeName("irc.libera.chat"));
        assertEquals("a_b_c_d", LogFormat.safeName("a/b\\c:d"));
        assertEquals("__hidden", LogFormat.safeName("..hidden"));
        assertEquals("dots_", LogFormat.safeName("dots."));
        assertEquals("_con", LogFormat.safeName("con"));
        assertEquals("_NUL.txt", LogFormat.safeName("NUL.txt"));
        assertEquals("_", LogFormat.safeName(""));
        assertFalse(LogFormat.safeName("tab\there").contains("\t"));
    }

    @Test
    void foldersIgnoreCase() {
        Path logs = Path.of("logs");
        assertEquals(logs.resolve("Libera").resolve("#java"), LogFormat.folder(logs, "Libera", "#Java"));
        assertTrue(LogFormat.file(logs, java.time.LocalDate.of(2026, 12, 2)).endsWith("2026-12-02.log"));
    }
}
