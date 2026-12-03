package com.wisteso.wirc.irc.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class NetTest {

    @Test
    void floodControlAllowsBurstThenPaces() {
        AtomicLong now = new AtomicLong();
        long second = Duration.ofSeconds(1).toNanos();
        FloodControl flood = new FloodControl(3, Duration.ofSeconds(1), now::get);

        assertEquals(0, flood.reserve());
        assertEquals(0, flood.reserve());
        assertEquals(0, flood.reserve());
        assertEquals(second, flood.reserve());      // 4th line: wait one interval

        now.addAndGet(second);                      // the 4th line goes out now
        assertEquals(second, flood.reserve());      // 5th: one more interval

        now.addAndGet(10 * second);                 // long pause refills, but only up to the burst size
        assertEquals(0, flood.reserve());
        assertEquals(0, flood.reserve());
        assertEquals(0, flood.reserve());
        assertEquals(second, flood.reserve());
    }

    @Test
    void decodesUtf8AndFallsBackForOtherBytes() {
        LineDecoder decoder = new LineDecoder();
        byte[] utf8 = "héllo ☕".getBytes(StandardCharsets.UTF_8);
        assertEquals("héllo ☕", decoder.decode(utf8, utf8.length));

        byte[] cp1252 = {'c', 'a', 'f', (byte) 0xE9, ' ', (byte) 0x80};
        assertEquals("café €", decoder.decode(cp1252, cp1252.length));
    }

    @Test
    void rejectsLineBreaksInOutgoingLines() {
        assertThrows(IllegalArgumentException.class, () -> IrcConnection.checkLine("PRIVMSG #a :x\r\nQUIT"));
        assertEquals("PRIVMSG #a :x", IrcConnection.checkLine("PRIVMSG #a :x"));
    }

    @Test
    void serverAddressValidation() {
        assertThrows(IllegalArgumentException.class, () -> new ServerAddress(" ", 6697, true, false));
        assertThrows(IllegalArgumentException.class, () -> new ServerAddress("irc.example", 0, true, false));
        assertEquals("irc.example:6697 (TLS)", ServerAddress.tls(" irc.example ").describe());
    }
}
