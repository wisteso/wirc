package com.wisteso.wirc.irc.session;

public enum SessionState {

    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting…"),
    /** Connected; sending NICK/USER, negotiating capabilities and logging in. */
    REGISTERING("Logging in…"),
    CONNECTED("Connected"),
    WAITING_TO_RECONNECT("Waiting to reconnect");

    private final String label;

    SessionState(String label) {
        this.label = label;
    }

    /** Short text for the UI, e.g. "Connecting…". */
    public String label() {
        return label;
    }

    /** True while a connection exists or is being set up. */
    public boolean isActive() {
        return this == CONNECTING || this == REGISTERING || this == CONNECTED;
    }
}
