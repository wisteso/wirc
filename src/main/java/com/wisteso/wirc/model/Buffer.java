package com.wisteso.wirc.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The scrollback of one window: Status, a channel or a direct message, plus its unread state.
 * Only used on the UI thread.
 */
public class Buffer {

    public enum Kind { STATUS, CHANNEL, QUERY }

    static final int MAX_LINES = 5_000;

    private final Kind kind;
    private final Runnable onChange;
    private final List<Line> lines = new ArrayList<>();
    private final List<Consumer<Line>> listeners = new CopyOnWriteArrayList<>();
    private String name;
    private boolean active;
    private boolean unread;
    private int mentions;
    /** Who's typing, by lowercased nick, in the order they started; each entry lapses at its time. */
    private final Map<String, Typing> typing = new LinkedHashMap<>();

    private record Typing(String nick, Instant until) {
    }

    /**
     * @param onChange called when the name, unread state or (for channels) members or topic change
     */
    public Buffer(Kind kind, String name, Runnable onChange) {
        this.kind = kind;
        this.name = name;
        this.onChange = onChange;
    }

    public Kind kind() {
        return kind;
    }

    public String name() {
        return name;
    }

    /** Used when the other side of a direct message changes nick. */
    public void rename(String newName) {
        this.name = newName;
        changed();
    }

    public void add(Line line) {
        lines.add(line);
        if (lines.size() > MAX_LINES) {
            lines.subList(0, lines.size() - MAX_LINES).clear();
        }
        if (!active && line.isChat() && !line.self()) {
            boolean mention = line.highlight() || kind == Kind.QUERY;
            if (!unread || mention) {
                unread = true;
                if (mention) {
                    mentions++;
                }
                changed();
            }
        }
        for (Consumer<Line> listener : listeners) {
            listener.accept(line);
        }
    }

    /**
     * Puts earlier lines (from the chat log) before the ones already here. They don't count as unread
     * and listeners aren't told, so they're not logged again.
     */
    public void addBacklog(List<Line> earlier) {
        lines.addAll(0, earlier);
        if (lines.size() > MAX_LINES) {
            lines.subList(0, lines.size() - MAX_LINES).clear();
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

    /** The buffer the user is looking at doesn't collect unread messages. Activating it marks it read. */
    public void setActive(boolean active) {
        this.active = active;
        if (active && (unread || mentions > 0)) {
            unread = false;
            mentions = 0;
            changed();
        }
    }

    /** New messages since the user last looked. */
    public boolean isUnread() {
        return unread;
    }

    /** Mentions of the user's nick (or, in direct messages, any message) since the user last looked. */
    public int mentions() {
        return mentions;
    }

    // ---- typing ----

    /**
     * Records that {@code nick} is typing here until {@code until}, or has stopped (null). Doesn't
     * notify change listeners: the chat panel polls {@link #typingNicks}, so typing never rebuilds
     * the sidebar.
     */
    public void setTyping(String nick, Instant until) {
        String key = nick.toLowerCase(Locale.ROOT);
        if (until == null) {
            typing.remove(key);
        } else if (!typing.containsKey(key)) {
            typing.put(key, new Typing(nick, until));
        } else {
            typing.replace(key, new Typing(nick, until)); // keeps their place in the order
        }
    }

    /** Nicks typing at {@code now}, in the order they started. Forgets the ones that lapsed. */
    public List<String> typingNicks(Instant now) {
        typing.values().removeIf(t -> !t.until().isAfter(now));
        return typing.values().stream().map(Typing::nick).toList();
    }

    protected void changed() {
        onChange.run();
    }
}
