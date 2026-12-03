package com.wisteso.wirc.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MessageSplitterTest {

    @Test
    void shortTextIsOnePart() {
        assertEquals(List.of("hello"), MessageSplitter.split("hello", 100));
    }

    @Test
    void splitsAtSpaces() {
        assertEquals(List.of("aaaa bbbb", "cccc"), MessageSplitter.split("aaaa bbbb cccc", 10));
    }

    @Test
    void splitsLongWordsHard() {
        assertEquals(List.of("abcdefghij", "klm"), MessageSplitter.split("abcdefghijklm", 10));
    }

    @Test
    void neverSplitsInsideACharacter() {
        String text = "é".repeat(10); // 2 bytes each
        for (String part : MessageSplitter.split(text, 5)) {
            assertTrue(MessageSplitter.utf8Length(part) <= 5);
            assertEquals(2, part.length());
        }
    }

    @Test
    void budgetLeavesRoomForThePrefix() {
        int max = MessageSplitter.maxTextBytes("PRIVMSG", "#java", "wisteso", 0);
        assertTrue(max > 300 && max < 450, "got " + max);
    }
}
