package com.wisteso.wirc.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class NetworkIconsTest {

    @Test
    void matchesServersOfKnownNetworks() {
        assertEquals(Optional.of("libera"), NetworkIcons.iconFor("irc.libera.chat"));
        assertEquals(Optional.of("libera"), NetworkIcons.iconFor(" IRC.Libera.Chat. "));
        assertEquals(Optional.of("libera"), NetworkIcons.iconFor("libera.chat"));
        assertEquals(Optional.of("undernet"), NetworkIcons.iconFor("chicago.il.us.undernet.org"));
        assertEquals(Optional.of("freenode"), NetworkIcons.iconFor("chat.freenode.net"));
        assertEquals(Optional.of("hybridirc"), NetworkIcons.iconFor("irc.hybridirc.com"));
        assertEquals(Optional.of("skychatz"), NetworkIcons.iconFor("irc.skychatz.org"));
        assertEquals(Optional.of("chatlife"), NetworkIcons.iconFor("irc.chatlife.net"));
    }

    @Test
    void lookalikeHostsDontMatch() {
        assertEquals(Optional.empty(), NetworkIcons.iconFor("notlibera.chat"));
        assertEquals(Optional.empty(), NetworkIcons.iconFor("irc.libera.chat.example.com"));
        assertEquals(Optional.empty(), NetworkIcons.iconFor("irc.oftc.net"));
        assertEquals(Optional.empty(), NetworkIcons.iconFor(null));
    }

    @Test
    void everyIconIsA96PixelSquare() {
        for (String icon : List.of("libera", "freenode", "undernet", "hybridirc", "skychatz", "chatlife")) {
            BufferedImage image = NetworkIcons.image(icon);
            assertEquals(96, image.getWidth(), icon);
            assertEquals(96, image.getHeight(), icon);
        }
    }

    @Test
    void nodeIsPaintedAtScreenResolutionInsideItsCircle() {
        BufferedImage canvas = new BufferedImage(120, 120, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        g.scale(1.5, 1.5); // 150% display scaling: the 48 px node covers 72 device pixels
        NetworkIcons.paintNode(g, "skychatz", 4, 4, 48, 48, Color.DARK_GRAY, 1f);
        g.dispose();

        assertEquals(0, canvas.getRGB(7, 7) >>> 24, "corner outside the circle stays clear");
        assertTrue((canvas.getRGB(6 + 36, 6 + 36) >>> 24) == 255, "centre is filled");
        assertEquals(0, canvas.getRGB(6 + 73, 6 + 36) >>> 24, "nothing past the node's right edge");
        assertTrue((canvas.getRGB(6 + 71, 6 + 36) >>> 24) > 0, "node reaches its right edge");
    }
}
