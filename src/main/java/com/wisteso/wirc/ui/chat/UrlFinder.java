package com.wisteso.wirc.ui.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds web links in message text. */
final class UrlFinder {

    /** A link at [start, end) of the text. */
    record Link(int start, int end, String url) {
    }

    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>\"]+");
    private static final String TRAILING = ".,;:!?'\")]}>";

    private UrlFinder() {
    }

    static List<Link> find(String text) {
        List<Link> links = new ArrayList<>();
        Matcher m = URL.matcher(text);
        while (m.find()) {
            int end = trimTrailing(text, m.start(), m.end());
            if (end > m.start() + 4) {
                links.add(new Link(m.start(), end, text.substring(m.start(), end)));
            }
        }
        return links;
    }

    /** "www.example.com" needs a scheme before a browser will open it. */
    static String href(String url) {
        return url.regionMatches(true, 0, "www.", 0, 4) ? "http://" + url : url;
    }

    /** Drops punctuation that ends the sentence rather than the link, keeping a ")" that closes a "(" in the link. */
    private static int trimTrailing(String text, int start, int end) {
        while (end > start && TRAILING.indexOf(text.charAt(end - 1)) >= 0) {
            char c = text.charAt(end - 1);
            if (c == ')' && count(text, start, end, '(') >= count(text, start, end, ')')) {
                break;
            }
            end--;
        }
        return end;
    }

    private static int count(String text, int start, int end, char c) {
        int n = 0;
        for (int i = start; i < end; i++) {
            if (text.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }
}
