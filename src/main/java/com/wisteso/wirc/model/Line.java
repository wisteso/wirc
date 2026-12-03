package com.wisteso.wirc.model;

import java.time.Instant;

/**
 * One line in a buffer.
 *
 * @param time      when it happened (the server's time when it tells us)
 * @param nick      who said it, for chat lines; null for client and server status lines
 * @param text      the text, still containing any mIRC formatting codes
 * @param highlight it mentions the user's nick
 * @param self      the user sent it
 */
public record Line(Instant time, LineKind kind, String nick, String text, boolean highlight, boolean self) {

    /** A status line without a sender ("Connecting…", "kestrel joined", the MOTD, …). */
    public static Line system(LineKind kind, String text) {
        return new Line(Instant.now(), kind, null, text, false, false);
    }

    public static Line system(Instant time, LineKind kind, String text) {
        return new Line(time, kind, null, text, false, false);
    }

    /** Something somebody said: a message, action or notice. */
    public static Line chat(Instant time, LineKind kind, String nick, String text, boolean highlight, boolean self) {
        return new Line(time, kind, nick, text, highlight, self);
    }

    /** True for things people say (as opposed to joins, server replies, …). */
    public boolean isChat() {
        return kind == LineKind.MESSAGE || kind == LineKind.ACTION || kind == LineKind.NOTICE;
    }
}
