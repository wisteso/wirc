package com.wisteso.wirc.model;

/** What sort of line it is; decides how it's drawn. */
public enum LineKind {
    /** Client status, e.g. "Connecting to …", joins and parts. */
    INFO,
    /** Something went wrong. */
    WARNING,
    /** Server replies such as the MOTD. */
    SERVER,
    /** A NOTICE. */
    NOTICE,
    /** A chat message (PRIVMSG). */
    MESSAGE,
    /** Something the user sent. */
    OUTGOING
}
