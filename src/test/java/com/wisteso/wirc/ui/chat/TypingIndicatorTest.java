package com.wisteso.wirc.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class TypingIndicatorTest {

    /** The sentence, with nicks in *stars* where they're drawn bold. */
    private static String sentence(String... nicks) {
        return TypingIndicator.describe(List.of(nicks)).stream()
                .map(s -> s.bold() ? "*" + s.text() + "*" : s.text())
                .collect(Collectors.joining());
    }

    @Test
    void namesUpToThreePeople() {
        assertEquals("", sentence());
        assertEquals("*kestrel* is typing…", sentence("kestrel"));
        assertEquals("*kestrel* and *fen* are typing…", sentence("kestrel", "fen"));
        assertEquals("*kestrel*, *fen* and *morrow* are typing…", sentence("kestrel", "fen", "morrow"));
        assertEquals("Several people are typing…", sentence("a", "b", "c", "d"));
    }
}
