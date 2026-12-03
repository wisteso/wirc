package com.wisteso.wirc.model;

/** What sort of line it is; decides how it's drawn. */
public enum LineKind {
    /** A chat message (PRIVMSG). */
    MESSAGE,
    /** A /me action. */
    ACTION,
    /** A NOTICE. */
    NOTICE,
    /** Client status and channel events: "Connecting…", joins, parts, topic changes. */
    INFO,
    /** Something went wrong. */
    WARNING,
    /** Server replies such as the MOTD. */
    SERVER,
    /** A raw line the user sent with /raw. */
    OUTGOING
}
