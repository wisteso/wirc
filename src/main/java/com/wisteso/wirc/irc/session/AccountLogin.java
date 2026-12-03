package com.wisteso.wirc.irc.session;

import java.util.Objects;

/**
 * The account to log in to with NickServ-style services. {@link #toString()} hides the password.
 *
 * @param account the registered account name (usually the main nick)
 * @param method  how to log in
 */
public record AccountLogin(String account, String password, Method method) {

    /** How to log in. */
    public enum Method {
        /** SASL when the server offers it, otherwise (or if SASL fails) IDENTIFY with NickServ. */
        AUTO,
        /** SASL only: logged in before registration completes, so no "nick is registered" notices. */
        SASL,
        /** Only a {@code /msg NickServ IDENTIFY} once connected. */
        NICKSERV;

        boolean triesSasl() {
            return this != NICKSERV;
        }

        boolean triesNickServ() {
            return this != SASL;
        }
    }

    public AccountLogin {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(password, "password");
        Objects.requireNonNull(method, "method");
    }

    @Override
    public String toString() {
        return "AccountLogin[account=" + account + ", password=***, method=" + method + "]";
    }
}
