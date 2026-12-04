package com.wisteso.wirc.config;

/**
 * General preferences, kept in {@code settings.json}. Networks have their own file.
 *
 * @param window where the window was last, or null to centre it at the default size
 */
public record Settings(Chat chat, Typing typing, Logging logging, WindowBounds window) {

    /**
     * @param clock24h           "14:05" rather than "2:05 PM"
     * @param timeOnEveryMessage show the time beside every message, not only on hover and in headers
     */
    public record Chat(boolean clock24h, boolean timeOnEveryMessage) {
    }

    /**
     * @param showOthers "kestrel is typing…" under the input box
     * @param sendMine   let others see when you're typing (on servers that support it)
     */
    public record Typing(boolean showOthers, boolean sendMine) {
    }

    /**
     * @param enabled      write channels and direct messages to {@code logs/}
     * @param backlogLines how many logged messages to show when a channel or direct message opens
     */
    public record Logging(boolean enabled, int backlogLines) {
        public static final int MAX_BACKLOG = 1_000;

        public Logging {
            backlogLines = Math.clamp(backlogLines, 0, MAX_BACKLOG);
        }
    }

    public record WindowBounds(int x, int y, int width, int height, boolean maximized) {
    }

    public static Settings defaults() {
        return new Settings(new Chat(true, false), new Typing(true, true), new Logging(true, 100), null);
    }

    public Settings withChat(Chat chat) {
        return new Settings(chat, typing, logging, window);
    }

    public Settings withTyping(Typing typing) {
        return new Settings(chat, typing, logging, window);
    }

    public Settings withLogging(Logging logging) {
        return new Settings(chat, typing, logging, window);
    }

    public Settings withWindow(WindowBounds window) {
        return new Settings(chat, typing, logging, window);
    }
}
