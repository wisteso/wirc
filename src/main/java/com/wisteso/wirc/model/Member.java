package com.wisteso.wirc.model;

import com.wisteso.wirc.irc.protocol.PrefixModes;

/** Someone in a channel. Only used on the UI thread. */
public final class Member {

    private String nick;
    /** Prefix symbols such as "@+", highest rank first. */
    private String prefixes;
    private boolean away;

    public Member(String nick, String prefixes) {
        this.nick = nick;
        this.prefixes = prefixes;
    }

    /** Parses a NAMES entry like "@+kestrel" (several prefixes with multi-prefix). */
    public static Member fromNames(String entry, PrefixModes prefixModes) {
        int i = 0;
        while (i < entry.length() && prefixModes.isSymbol(entry.charAt(i))) {
            i++;
        }
        String nick = entry.substring(i);
        int bang = nick.indexOf('!'); // userhost-in-names
        if (bang > 0) {
            nick = nick.substring(0, bang);
        }
        return new Member(nick, order(entry.substring(0, i), prefixModes));
    }

    public String nick() {
        return nick;
    }

    void setNick(String nick) {
        this.nick = nick;
    }

    public String prefixes() {
        return prefixes;
    }

    /** The highest prefix symbol, or 0 for none. */
    public char highestPrefix() {
        return prefixes.isEmpty() ? 0 : prefixes.charAt(0);
    }

    public void addPrefix(char symbol, PrefixModes prefixModes) {
        if (prefixes.indexOf(symbol) < 0) {
            prefixes = order(prefixes + symbol, prefixModes);
        }
    }

    public void removePrefix(char symbol) {
        prefixes = prefixes.replace(String.valueOf(symbol), "");
    }

    public boolean isAway() {
        return away;
    }

    public void setAway(boolean away) {
        this.away = away;
    }

    private static String order(String symbols, PrefixModes prefixModes) {
        StringBuilder sb = new StringBuilder(symbols.length());
        for (char c : prefixModes.symbols().toCharArray()) {
            if (symbols.indexOf(c) >= 0) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
