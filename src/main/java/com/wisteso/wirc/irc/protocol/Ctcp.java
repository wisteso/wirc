package com.wisteso.wirc.irc.protocol;

import java.util.Locale;

/**
 * A CTCP request or reply: a PRIVMSG/NOTICE body wrapped in \u0001 characters, such as
 * {@code \u0001ACTION waves\u0001} (what /me sends) or {@code \u0001VERSION\u0001}.
 *
 * @param command upper-case CTCP command, e.g. "ACTION"
 * @param args    everything after the command, or ""
 */
public record Ctcp(String command, String args) {

    public static final char DELIMITER = '\u0001';

    /** The CTCP in a message body, or null if the body isn't one. */
    public static Ctcp parse(String text) {
        if (text.length() < 2 || text.charAt(0) != DELIMITER) {
            return null;
        }
        int end = text.charAt(text.length() - 1) == DELIMITER ? text.length() - 1 : text.length();
        String body = text.substring(1, end);
        int space = body.indexOf(' ');
        if (space < 0) {
            return new Ctcp(body.toUpperCase(Locale.ROOT), "");
        }
        return new Ctcp(body.substring(0, space).toUpperCase(Locale.ROOT), body.substring(space + 1));
    }

    /** The body to send for a /me. */
    public static String action(String text) {
        return new Ctcp("ACTION", text).encode();
    }

    public String encode() {
        return DELIMITER + command + (args.isEmpty() ? "" : " " + args) + DELIMITER;
    }
}
