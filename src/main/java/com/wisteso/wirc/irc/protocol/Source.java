package com.wisteso.wirc.irc.protocol;

/**
 * The source (prefix) of a message: {@code nick!user@host} for users, or just a server name.
 *
 * @param raw  the source exactly as received
 * @param nick the nick, or the server name for server messages
 * @param user the user (ident) part, or null
 * @param host the host part, or null
 */
public record Source(String raw, String nick, String user, String host) {

    public static Source parse(String raw) {
        int at = raw.indexOf('@');
        String head = at >= 0 ? raw.substring(0, at) : raw;
        String host = at >= 0 ? raw.substring(at + 1) : null;
        int bang = head.indexOf('!');
        String nick = bang >= 0 ? head.substring(0, bang) : head;
        String user = bang >= 0 ? head.substring(bang + 1) : null;
        return new Source(raw, nick, user, host);
    }

    /** True if this looks like a server rather than a user (no user/host and a dot in the name). */
    public boolean isServer() {
        return user == null && host == null && nick.indexOf('.') >= 0;
    }
}
