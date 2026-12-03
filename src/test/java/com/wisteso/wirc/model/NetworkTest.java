package com.wisteso.wirc.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.session.SessionConfig;
import org.junit.jupiter.api.Test;

class NetworkTest {

    @Test
    void nameFromHostSkipsCommonPrefixes() {
        assertEquals("Libera", Network.nameFromHost("irc.libera.chat"));
        assertEquals("Oftc", Network.nameFromHost("irc.oftc.net"));
        assertEquals("Example", Network.nameFromHost("example.org"));
        assertEquals("Localhost", Network.nameFromHost("localhost"));
    }

    @Test
    void customNameWinsAndBlankMeansAutomatic() {
        SessionConfig config = SessionConfig.simple(ServerAddress.tls("irc.libera.chat"), "wirc");
        assertEquals("Home", new Network(" Home ", config, Runnable::run).name());
        assertEquals("Libera", new Network("  ", config, Runnable::run).name());
    }
}
