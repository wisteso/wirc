package com.wisteso.wirc.irc.net;

import java.util.Objects;

/**
 * Where to connect.
 *
 * @param acceptInvalidCertificates skip TLS certificate and host name checks (for self-signed servers)
 */
public record ServerAddress(String host, int port, boolean tls, boolean acceptInvalidCertificates) {

    public static final int DEFAULT_TLS_PORT = 6697;
    public static final int DEFAULT_PLAIN_PORT = 6667;

    public ServerAddress {
        Objects.requireNonNull(host, "host");
        host = host.strip();
        if (host.isEmpty()) {
            throw new IllegalArgumentException("Server host is empty");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535, not " + port);
        }
    }

    public static ServerAddress tls(String host) {
        return new ServerAddress(host, DEFAULT_TLS_PORT, true, false);
    }

    /** e.g. "irc.libera.chat:6697 (TLS)". */
    public String describe() {
        return host + ":" + port + (tls ? " (TLS)" : "");
    }
}
