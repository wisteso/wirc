package com.wisteso.wirc.command;

import java.util.Locale;

/**
 * A slash command typed into the input field, split into its name and the rest.
 * {@code "/join #java"} becomes name "join", args "#java".
 */
public record CommandLine(String name, String args) {

    /** True for "/cmd …"; false for normal text and for "//text", which sends "/text" literally. */
    public static boolean isCommand(String input) {
        return input.length() > 1 && input.charAt(0) == '/' && input.charAt(1) != '/'
                && !Character.isWhitespace(input.charAt(1));
    }

    /** Parses input for which {@link #isCommand} is true. */
    public static CommandLine parse(String input) {
        if (!isCommand(input)) {
            throw new IllegalArgumentException("Not a command: " + input);
        }
        String body = input.substring(1);
        int space = indexOfWhitespace(body);
        if (space < 0) {
            return new CommandLine(body.toLowerCase(Locale.ROOT), "");
        }
        return new CommandLine(body.substring(0, space).toLowerCase(Locale.ROOT), body.substring(space + 1).stripLeading());
    }

    private static int indexOfWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
