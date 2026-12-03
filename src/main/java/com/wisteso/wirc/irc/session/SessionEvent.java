package com.wisteso.wirc.irc.session;

import com.wisteso.wirc.irc.protocol.IrcMessage;

/** What an {@link IrcSession} reports to the rest of the app. */
public sealed interface SessionEvent {

    record StateChanged(SessionState state) implements SessionEvent {
    }

    /** Registration finished; we're on the network as {@code nick}. */
    record Registered(String nick) implements SessionEvent {
    }

    /** Our own nick changed. */
    record NickChanged(String oldNick, String newNick) implements SessionEvent {
    }

    /** Something the client itself wants to tell the user, e.g. "Connecting to …". */
    record Info(String text) implements SessionEvent {
    }

    /** Like {@link Info}, but something went wrong. */
    record Warning(String text) implements SessionEvent {
    }

    /** A message from the server worth showing. Protocol housekeeping (PING, CAP, AUTHENTICATE) isn't reported. */
    record Received(IrcMessage message) implements SessionEvent {
    }

    /** A message the user sent through {@link IrcSession#send}. */
    record Sent(IrcMessage message) implements SessionEvent {
    }
}
