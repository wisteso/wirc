package com.wisteso.wirc.ui.chat;

import com.wisteso.wirc.irc.protocol.Formatting;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import java.awt.font.TextLayout;
import java.time.LocalDate;
import java.util.List;

/**
 * One row of a {@link MessageView}: a day divider, a chat line (possibly starting a group with the
 * nick and time above it) or a status line. Holds the text as displayed and, once laid out, the wrapped
 * text layouts and position.
 */
final class MessageRow {

    enum Type { DAY, CHAT, SYSTEM }

    final Type type;
    /** The line shown; null for day dividers. */
    final Line line;
    /** The day, for day dividers. */
    final LocalDate day;
    /** Chat rows that start a group show the nick and time above the text. */
    final boolean groupStart;
    /** The text as displayed: formatting codes removed; actions start with the nick. */
    final String text;
    /** For actions, how many chars at the start of {@link #text} are the nick. */
    final int nickLength;
    final List<UrlFinder.Link> links;

    // Layout, filled in by MessageView.
    List<TextLayout> layouts = List.of();
    int[] starts = new int[0];
    int y;
    int height;
    int gapAbove;
    int headerHeight;

    private MessageRow(Type type, Line line, LocalDate day, boolean groupStart, String text, int nickLength) {
        this.type = type;
        this.line = line;
        this.day = day;
        this.groupStart = groupStart;
        this.text = text;
        this.nickLength = nickLength;
        this.links = text.isEmpty() ? List.of() : UrlFinder.find(text);
    }

    static MessageRow day(LocalDate day) {
        return new MessageRow(Type.DAY, null, day, false, "", 0);
    }

    static MessageRow of(Line line, boolean groupStart) {
        String body = Formatting.strip(line.text());
        if (line.kind() == LineKind.ACTION) {
            return new MessageRow(Type.CHAT, line, null, true, line.nick() + " " + body, line.nick().length());
        }
        return new MessageRow(line.isChat() ? Type.CHAT : Type.SYSTEM, line, null, groupStart, body, 0);
    }

    /** True for rows that show a nick-and-time header. */
    boolean hasHeader() {
        return type == Type.CHAT && groupStart && line.kind() != LineKind.ACTION;
    }

    /** Top of the first line of text. */
    int textTop(int rowPadding) {
        return y + gapAbove + rowPadding + headerHeight;
    }

    UrlFinder.Link linkAt(int index) {
        for (UrlFinder.Link link : links) {
            if (index >= link.start() && index < link.end()) {
                return link;
            }
        }
        return null;
    }
}
