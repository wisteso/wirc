package com.wisteso.wirc.irc.net;

import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Token bucket that keeps us under the server's flood limits: up to {@code burst} lines at once,
 * then one line per {@code interval}.
 */
public final class FloodControl {

    private final int burst;
    private final long intervalNanos;
    private final LongSupplier clock;
    private double tokens;
    private long lastRefill;

    public FloodControl(int burst, Duration interval) {
        this(burst, interval, System::nanoTime);
    }

    FloodControl(int burst, Duration interval, LongSupplier nanoClock) {
        if (burst < 1 || interval.isNegative() || interval.isZero()) {
            throw new IllegalArgumentException("burst must be >= 1 and interval > 0");
        }
        this.burst = burst;
        this.intervalNanos = interval.toNanos();
        this.clock = nanoClock;
        this.tokens = burst;
        this.lastRefill = nanoClock.getAsLong();
    }

    /** Sensible defaults for public networks: 5 lines at once, then one every 2 seconds. */
    public static FloodControl standard() {
        return new FloodControl(5, Duration.ofSeconds(2));
    }

    /**
     * Reserves the right to send one line and returns how long (in nanoseconds) the caller must wait
     * before sending it; 0 means send now.
     */
    public synchronized long reserve() {
        long now = clock.getAsLong();
        tokens = Math.min(burst, tokens + (now - lastRefill) / (double) intervalNanos);
        lastRefill = now;
        tokens -= 1;
        return tokens >= 0 ? 0 : (long) Math.ceil(-tokens * intervalNanos);
    }
}
