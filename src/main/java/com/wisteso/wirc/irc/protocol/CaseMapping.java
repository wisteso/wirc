package com.wisteso.wirc.irc.protocol;

/**
 * How a server compares nicks and channel names case-insensitively (the ISUPPORT {@code CASEMAPPING} token).
 * In the RFC 1459 mappings, {@code []\} are the upper-case forms of <code>{}|</code>.
 */
public enum CaseMapping {

    ASCII("ascii"),
    RFC1459("rfc1459"),
    STRICT_RFC1459("strict-rfc1459");

    private final String token;

    CaseMapping(String token) {
        this.token = token;
    }

    /** The mapping named by a CASEMAPPING value. Missing means rfc1459 (the old default); unknown means ascii. */
    public static CaseMapping fromToken(String value) {
        if (value == null) {
            return RFC1459;
        }
        for (CaseMapping m : values()) {
            if (m.token.equalsIgnoreCase(value)) {
                return m;
            }
        }
        return ASCII;
    }

    public String token() {
        return token;
    }

    public String toLower(String s) {
        StringBuilder sb = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            char lower = toLower(c);
            if (lower != c && sb == null) {
                sb = new StringBuilder(s.length()).append(s, 0, i);
            }
            if (sb != null) {
                sb.append(lower);
            }
        }
        return sb == null ? s : sb.toString();
    }

    public boolean equalsIgnoreCase(String a, String b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.length() == b.length() && toLower(a).equals(toLower(b));
    }

    private char toLower(char c) {
        if (c >= 'A' && c <= 'Z') {
            return (char) (c + ('a' - 'A'));
        }
        if (this == ASCII) {
            return c;
        }
        return switch (c) {
            case '[' -> '{';
            case ']' -> '}';
            case '\\' -> '|';
            case '^' -> this == RFC1459 ? '~' : '^';
            default -> c;
        };
    }
}
