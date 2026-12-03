package com.wisteso.wirc.irc.session;

import com.wisteso.wirc.irc.net.ServerAddress;
import java.util.Objects;

/**
 * Everything needed to connect and log in to one network.
 *
 * @param username       the ident/user name; blank means "same as the nick"
 * @param realName       shown in WHOIS; blank means "same as the nick"
 * @param serverPassword the server (PASS) password, or null
 * @param sasl           SASL login, or null to skip SASL
 */
public record SessionConfig(ServerAddress server, String nick, String username, String realName,
                            String serverPassword, SaslCredentials sasl) {

    public SessionConfig {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(nick, "nick");
        nick = nick.strip();
        if (nick.isEmpty()) {
            throw new IllegalArgumentException("Nickname is empty");
        }
        username = isBlank(username) ? nick : username.strip();
        realName = isBlank(realName) ? nick : realName.strip();
        serverPassword = isBlank(serverPassword) ? null : serverPassword;
    }

    public static SessionConfig simple(ServerAddress server, String nick) {
        return new SessionConfig(server, nick, null, null, null, null);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    @Override
    public String toString() {
        return "SessionConfig[server=" + server.describe() + ", nick=" + nick + ", username=" + username
                + ", realName=" + realName + ", serverPassword=" + (serverPassword == null ? "none" : "***")
                + ", sasl=" + sasl + "]";
    }
}
