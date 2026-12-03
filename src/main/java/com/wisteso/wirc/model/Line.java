package com.wisteso.wirc.model;

import java.time.Instant;

/**
 * One line in a buffer. Milestone 3 adds the sender and message parts needed for Discord-style grouping.
 *
 * @param time when it happened (the server's time when it tells us)
 */
public record Line(Instant time, LineKind kind, String text) {

    public static Line of(LineKind kind, String text) {
        return new Line(Instant.now(), kind, text);
    }
}
