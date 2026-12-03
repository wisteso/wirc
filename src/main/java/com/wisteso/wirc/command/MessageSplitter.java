package com.wisteso.wirc.command;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Splits long chat messages so each fits in one IRC line. Servers cut lines at 512 bytes including the
 * prefix they add ({@code :nick!user@host}), so we stay well under that, breaking at spaces where possible.
 */
final class MessageSplitter {

    /** Room for the source prefix the server prepends: nick, a user name and a long host name. */
    private static final int MAX_USER_LENGTH = 10;
    private static final int MAX_HOST_LENGTH = 64;
    private static final int MIN_TEXT_BYTES = 60;

    private MessageSplitter() {
    }

    /** How many bytes of text fit in "COMMAND target :text" sent by {@code nick}. */
    static int maxTextBytes(String command, String target, String nick, int extraOverhead) {
        int prefix = 1 + nick.length() + 1 + MAX_USER_LENGTH + 1 + MAX_HOST_LENGTH + 1;
        int line = command.length() + 1 + utf8Length(target) + 2;
        return Math.max(MIN_TEXT_BYTES, 512 - 2 - prefix - line - extraOverhead);
    }

    static List<String> split(String text, int maxBytes) {
        List<String> parts = new ArrayList<>();
        String rest = text;
        while (utf8Length(rest) > maxBytes) {
            int cut = fittingChars(rest, maxBytes);
            int space = rest.lastIndexOf(' ', cut);
            if (space > cut / 2) {
                parts.add(rest.substring(0, space));
                rest = rest.substring(space + 1);
            } else {
                parts.add(rest.substring(0, cut));
                rest = rest.substring(cut);
            }
        }
        if (!rest.isEmpty() || parts.isEmpty()) {
            parts.add(rest);
        }
        return parts;
    }

    /** The number of chars from the start of {@code s} that fit in {@code maxBytes}, never splitting a code point. */
    private static int fittingChars(String s, int maxBytes) {
        int bytes = 0;
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            int size = cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
            if (bytes + size > maxBytes) {
                break;
            }
            bytes += size;
            i += Character.charCount(cp);
        }
        return Math.max(i, 1);
    }

    static int utf8Length(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }
}
