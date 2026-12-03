package com.wisteso.wirc.core;

import com.wisteso.wirc.irc.protocol.CaseMapping;

/** Decides whether a message mentions the user. */
public final class Highlighter {

    private Highlighter() {
    }

    /**
     * True if {@code text} contains {@code nick} as a whole word, compared the server's way.
     * "wisteso: hi" and "hi wisteso!" mention wisteso; "wistesobot" doesn't.
     */
    public static boolean mentions(String text, String nick, CaseMapping caseMapping) {
        if (nick == null || nick.isEmpty() || text.length() < nick.length()) {
            return false;
        }
        // Case folding maps one char to one char, so indices in the folded text match the original.
        String foldedText = caseMapping.toLower(text);
        String foldedNick = caseMapping.toLower(nick);
        int from = 0;
        while (true) {
            int i = foldedText.indexOf(foldedNick, from);
            if (i < 0) {
                return false;
            }
            int end = i + foldedNick.length();
            if ((i == 0 || !isNickChar(text.charAt(i - 1))) && (end == text.length() || !isNickChar(text.charAt(end)))) {
                return true;
            }
            from = i + 1;
        }
    }

    private static boolean isNickChar(char c) {
        return Character.isLetterOrDigit(c) || "[]\\`_^{|}-".indexOf(c) >= 0;
    }
}
