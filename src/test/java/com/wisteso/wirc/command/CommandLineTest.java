package com.wisteso.wirc.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommandLineTest {

    @Test
    void recognisesCommands() {
        assertTrue(CommandLine.isCommand("/join #java"));
        assertTrue(CommandLine.isCommand("/quit"));
        assertFalse(CommandLine.isCommand("hello"));
        assertFalse(CommandLine.isCommand("//not a command"));
        assertFalse(CommandLine.isCommand("/ spaced"));
        assertFalse(CommandLine.isCommand("/"));
    }

    @Test
    void splitsNameAndArgs() {
        assertEquals(new CommandLine("join", "#java key"), CommandLine.parse("/JOIN   #java key"));
        assertEquals(new CommandLine("quit", ""), CommandLine.parse("/quit"));
        assertEquals(new CommandLine("raw", "PRIVMSG #a :hi  there "), CommandLine.parse("/raw PRIVMSG #a :hi  there "));
    }
}
