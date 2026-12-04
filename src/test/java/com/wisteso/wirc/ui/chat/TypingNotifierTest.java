package com.wisteso.wirc.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.wisteso.wirc.model.Buffer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TypingNotifierTest {

    private final List<String> sent = new ArrayList<>();
    private final TypingNotifier notifier = new TypingNotifier((buffer, state) -> sent.add(buffer.name() + " " + state.value()));
    private final Buffer java = new Buffer(Buffer.Kind.CHANNEL, "#java", () -> { });
    private final Buffer kestrel = new Buffer(Buffer.Kind.QUERY, "kestrel", () -> { });
    private final Instant t0 = Instant.parse("2026-12-03T12:00:00Z");

    private Instant at(double seconds) {
        return t0.plusMillis((long) (seconds * 1000));
    }

    @Test
    void activeAtMostEveryThreeSecondsThenPaused() {
        notifier.setBuffer(java);
        notifier.textChanged("h", at(0));
        notifier.textChanged("he", at(1));
        notifier.textChanged("hel", at(2.9));
        notifier.textChanged("hell", at(3));
        notifier.tick(at(7.9));
        notifier.tick(at(8));
        notifier.tick(at(9));
        notifier.textChanged("hello", at(10));
        assertEquals(List.of("#java active", "#java active", "#java paused", "#java active"), sent);
    }

    @Test
    void sendingClearingAndSwitchingAway() {
        notifier.setBuffer(java);
        notifier.textChanged("hi", at(0));
        notifier.submitted();
        notifier.textChanged("", at(0.1)); // the box is emptied after sending: no "done"
        notifier.textChanged("oops", at(1));
        notifier.textChanged("", at(2)); // deleted by hand
        notifier.textChanged("more", at(3));
        notifier.setBuffer(kestrel);
        notifier.textChanged("more!", at(4));
        assertEquals(List.of("#java active", "#java active", "#java done", "#java active", "#java done",
                "kestrel active"), sent);
    }

    @Test
    void commandsAndStatusDontCount() {
        notifier.setBuffer(java);
        notifier.textChanged("/join #wirc", at(0));
        notifier.textChanged("//not a command", at(1));
        notifier.textChanged("/", at(2));
        notifier.setBuffer(new Buffer(Buffer.Kind.STATUS, "Status", () -> { }));
        notifier.textChanged("hello", at(3));
        assertEquals(List.of("#java active", "#java done"), sent);
    }
}
