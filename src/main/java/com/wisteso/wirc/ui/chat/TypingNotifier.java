package com.wisteso.wirc.ui.chat;

import com.wisteso.wirc.model.Buffer;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Decides when to tell others we're typing, following the IRCv3 typing spec
 * (https://ircv3.net/specs/client-tags/typing): "active" when typing starts and again every few
 * seconds while it goes on, "paused" after a pause, "done" when the text is cleared or we switch
 * away. Sending the message needs nothing: the message itself ends the typing. Commands ("/join …")
 * don't count as typing, and neither does anything in Status.
 */
final class TypingNotifier {

    enum State {
        ACTIVE, PAUSED, DONE;

        /** The tag value: "active", "paused" or "done". */
        String value() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Where notifications go; it decides whether they're actually sent. */
    interface Sink {
        void send(Buffer buffer, State state);
    }

    /** The spec asks for "active" at most every 3 seconds. */
    static final Duration RESEND = Duration.ofSeconds(3);
    /** No keys for this long means "paused". */
    static final Duration PAUSE_AFTER = Duration.ofSeconds(5);

    private final Sink sink;
    private Buffer buffer;
    private State sent = State.DONE;
    private Instant lastSentActive = Instant.MIN;
    private Instant lastKey = Instant.MIN;

    TypingNotifier(Sink sink) {
        this.sink = sink;
    }

    /** The buffer the input box now types into. */
    void setBuffer(Buffer newBuffer) {
        if (newBuffer == buffer) {
            return;
        }
        send(State.DONE);
        buffer = newBuffer;
    }

    /** The input box's text changed (typing, deleting, pasting). */
    void textChanged(String text, Instant now) {
        boolean typing = !text.isBlank() && !(text.startsWith("/") && !text.startsWith("//"));
        if (!typing) {
            send(State.DONE);
            return;
        }
        lastKey = now;
        if (sent != State.ACTIVE || !now.isBefore(lastSentActive.plus(RESEND))) {
            if (send(State.ACTIVE)) {
                lastSentActive = now;
            }
        }
    }

    /** The text was sent as a message: others see that, so no "done" is needed. */
    void submitted() {
        sent = State.DONE;
    }

    /** Called every second or so: turns a long enough pause into "paused". */
    void tick(Instant now) {
        if (sent == State.ACTIVE && !now.isBefore(lastKey.plus(PAUSE_AFTER))) {
            send(State.PAUSED);
        }
    }

    /** Sends {@code state} unless it's already what others know; false if nothing was sent. */
    private boolean send(State state) {
        if (state == State.DONE && sent == State.DONE) {
            return false;
        }
        if (state != State.ACTIVE && state == sent) {
            return false;
        }
        if (buffer == null || buffer.kind() == Buffer.Kind.STATUS) {
            sent = State.DONE;
            return false;
        }
        sink.send(buffer, state);
        sent = state;
        return true;
    }
}
