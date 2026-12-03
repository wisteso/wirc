package com.wisteso.wirc.irc.session;

import java.util.Objects;

/** Account name and password for SASL PLAIN login. {@link #toString()} hides the password. */
public record SaslCredentials(String account, String password) {

    public SaslCredentials {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(password, "password");
    }

    @Override
    public String toString() {
        return "SaslCredentials[account=" + account + ", password=***]";
    }
}
