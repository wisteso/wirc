package com.wisteso.wirc.irc.protocol;

/**
 * mIRC-style formatting control codes (bold, colours, …). Milestone 5 renders them; for now they're
 * stripped so they don't show up as stray characters.
 */
public final class Formatting {

    public static final char BOLD = '\u0002';
    public static final char COLOR = '\u0003';
    public static final char HEX_COLOR = '\u0004';
    public static final char RESET = '\u000F';
    public static final char MONOSPACE = '\u0011';
    public static final char REVERSE = '\u0016';
    public static final char ITALIC = '\u001D';
    public static final char STRIKETHROUGH = '\u001E';
    public static final char UNDERLINE = '\u001F';

    private Formatting() {
    }

    /** The text without any formatting codes. */
    public static String strip(String text) {
        if (!hasCodes(text)) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i++);
            switch (c) {
                case BOLD, RESET, MONOSPACE, REVERSE, ITALIC, STRIKETHROUGH, UNDERLINE -> {
                    // dropped
                }
                case COLOR -> i = skipColor(text, i);
                case HEX_COLOR -> i = skipHexColor(text, i);
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean hasCodes(String text) {
        for (int i = 0; i < text.length(); i++) {
            switch (text.charAt(i)) {
                case BOLD, COLOR, HEX_COLOR, RESET, MONOSPACE, REVERSE, ITALIC, STRIKETHROUGH, UNDERLINE -> {
                    return true;
                }
                default -> {
                }
            }
        }
        return false;
    }

    /** Skips "N", "NN", "N,N", "NN,NN" after a colour code. */
    private static int skipColor(String s, int i) {
        int digits = countDigits(s, i, 2, false);
        i += digits;
        if (digits > 0 && i + 1 < s.length() && s.charAt(i) == ',' && Character.isDigit(s.charAt(i + 1))) {
            i += 1 + countDigits(s, i + 1, 2, false);
        }
        return i;
    }

    /** Skips "RRGGBB" and "RRGGBB,RRGGBB" after a hex colour code. */
    private static int skipHexColor(String s, int i) {
        if (countDigits(s, i, 6, true) == 6) {
            i += 6;
            if (i < s.length() && s.charAt(i) == ',' && countDigits(s, i + 1, 6, true) == 6) {
                i += 7;
            }
        }
        return i;
    }

    private static int countDigits(String s, int from, int max, boolean hex) {
        int n = 0;
        while (n < max && from + n < s.length()) {
            char c = s.charAt(from + n);
            boolean ok = hex ? Character.digit(c, 16) >= 0 : c >= '0' && c <= '9';
            if (!ok) {
                break;
            }
            n++;
        }
        return n;
    }
}
