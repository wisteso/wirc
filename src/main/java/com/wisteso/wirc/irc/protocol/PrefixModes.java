package com.wisteso.wirc.irc.protocol;

/**
 * Channel membership prefixes from the ISUPPORT {@code PREFIX} token, e.g. {@code (qaohv)~&@%+}.
 * Both strings are ordered from the highest rank to the lowest.
 *
 * @param modes   the channel modes, e.g. "ov"
 * @param symbols the matching nick prefixes, e.g. "@+"
 */
public record PrefixModes(String modes, String symbols) {

    /** What servers assume when they don't send PREFIX. */
    public static final PrefixModes DEFAULT = new PrefixModes("ov", "@+");

    public PrefixModes {
        if (modes.length() != symbols.length()) {
            throw new IllegalArgumentException("PREFIX modes and symbols differ in length");
        }
    }

    /** Parses a PREFIX value; null or malformed values give {@link #DEFAULT}, "" means no prefixes. */
    public static PrefixModes parse(String value) {
        if (value == null) {
            return DEFAULT;
        }
        if (value.isEmpty()) {
            return new PrefixModes("", "");
        }
        int close = value.indexOf(')');
        if (value.charAt(0) != '(' || close < 0) {
            return DEFAULT;
        }
        String modes = value.substring(1, close);
        String symbols = value.substring(close + 1);
        return modes.length() == symbols.length() ? new PrefixModes(modes, symbols) : DEFAULT;
    }

    public boolean isSymbol(char c) {
        return symbols.indexOf(c) >= 0;
    }

    /** 0 for the highest rank, 1 for the next, …; -1 if {@code symbol} isn't a prefix. */
    public int rankOfSymbol(char symbol) {
        return symbols.indexOf(symbol);
    }

    /** The prefix symbol for a channel mode (e.g. 'o' gives '@'), or 0 if the mode isn't a prefix mode. */
    public char symbolForMode(char mode) {
        int i = modes.indexOf(mode);
        return i < 0 ? 0 : symbols.charAt(i);
    }
}
