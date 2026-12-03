package com.wisteso.wirc.model;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The scrollback of one window: Status, a channel or a direct message. Only used on the UI thread.
 */
public final class Buffer {

    public enum Kind { STATUS, CHANNEL, QUERY }

    static final int MAX_LINES = 5_000;

    private final Kind kind;
    private final String name;
    private final List<Line> lines = new ArrayList<>();
    private final List<Consumer<Line>> listeners = new CopyOnWriteArrayList<>();

    public Buffer(Kind kind, String name) {
        this.kind = kind;
        this.name = name;
    }

    public Kind kind() {
        return kind;
    }

    public String name() {
        return name;
    }

    public void add(Line line) {
        lines.add(line);
        if (lines.size() > MAX_LINES) {
            lines.subList(0, lines.size() - MAX_LINES).clear();
        }
        for (Consumer<Line> listener : listeners) {
            listener.accept(line);
        }
    }

    /** A snapshot of the lines, oldest first. */
    public List<Line> lines() {
        return List.copyOf(lines);
    }

    /** Calls {@code listener} for every line added from now on. */
    public void addListener(Consumer<Line> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<Line> listener) {
        listeners.remove(listener);
    }
}
