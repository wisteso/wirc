package com.wisteso.wirc.config;

import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.session.AccountLogin;
import com.wisteso.wirc.irc.session.SessionConfig;
import java.util.List;
import java.util.UUID;

/**
 * One saved network, as stored in {@code networks.json}. Fields may be missing (null) in a file edited
 * by hand; {@link #toSessionConfig()} fills in the defaults.
 *
 * @param id               stable identifier, so renaming a network doesn't lose anything tied to it
 * @param name             the name the user chose, or null to use the one the server announces
 * @param serverPassword   the server (PASS) password, or null
 * @param login            account login (SASL / NickServ), or null
 * @param connectOnStartup connect as soon as wIRC starts
 * @param channels         pinned channels: always listed, joined on connect
 */
public record NetworkSettings(String id, String name, Server server, String nick, String username, String realName,
                              String serverPassword, Login login, boolean connectOnStartup, List<String> channels) {

    /** Where the server is. */
    public record Server(String host, int port, boolean tls, boolean acceptInvalidCertificates) {
    }

    /**
     * @param account blank or null means "the nickname"
     * @param method  null means automatic
     */
    public record Login(AccountLogin.Method method, String account, String password) {
    }

    public NetworkSettings {
        id = id == null || id.isBlank() ? UUID.randomUUID().toString() : id;
        channels = channels == null ? List.of() : List.copyOf(channels);
    }

    public NetworkSettings withChannels(List<String> newChannels) {
        return new NetworkSettings(id, name, server, nick, username, realName, serverPassword, login,
                connectOnStartup, newChannels);
    }

    /** @throws IllegalArgumentException if the host, port or nick is missing or invalid */
    public SessionConfig toSessionConfig() {
        if (server == null) {
            throw new IllegalArgumentException("No server");
        }
        int port = server.port() > 0 ? server.port()
                : server.tls() ? ServerAddress.DEFAULT_TLS_PORT : ServerAddress.DEFAULT_PLAIN_PORT;
        ServerAddress address = new ServerAddress(server.host(), port, server.tls(), server.acceptInvalidCertificates());
        return new SessionConfig(address, nick == null ? "" : nick, username, realName, serverPassword, accountLogin());
    }

    private AccountLogin accountLogin() {
        if (login == null || login.password() == null || login.password().isEmpty()) {
            return null;
        }
        String account = login.account() == null || login.account().isBlank() ? nick : login.account().strip();
        AccountLogin.Method method = login.method() == null ? AccountLogin.Method.AUTO : login.method();
        return new AccountLogin(account, login.password(), method);
    }

    @Override
    public String toString() {
        return "NetworkSettings[" + id + ", " + name + ", " + (server == null ? "no server" : server.host()) + "]";
    }
}
