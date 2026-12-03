package com.wisteso.wirc.ui.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NickColorsTest {

    @Test
    void sameNickSameColour() {
        assertEquals(NickColors.forNick("kestrel"), NickColors.forNick("Kestrel"));
        assertEquals(NickColors.forNick("kestrel"), NickColors.forNick("kestrel__"));
        assertEquals(NickColors.forNick("[away]"), NickColors.forNick("{AWAY}"));
        assertNotEquals(NickColors.forNick("kestrel"), NickColors.forNick("kestre1"));
        assertEquals("_", NickColors.key("___")); // never empty
    }

    /** Pinned values: the colours must not change between versions without us meaning to. */
    @Test
    void coloursAreStable() {
        assertEquals(NickColors.hash("kestrel"), NickColors.hash("kestrel"));
        assertEquals(216233720, NickColors.hash("wisteso"));
    }

    @Test
    void everyColourIsReadableOnTheChatBackground() {
        Color background = new Color(0x26282e);
        Set<Integer> hueSectors = new HashSet<>();
        Set<Long> brightness = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            Color c = NickColors.forNick("user" + i);
            double contrast = contrast(c, background);
            assertTrue(contrast >= 4.5, "user" + i + " contrast " + contrast);
            float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            hueSectors.add((int) (hsb[0] * 12) % 12);
            brightness.add(Math.round(contrast));
        }
        assertEquals(12, hueSectors.size(), "every part of the colour wheel gets used");
        assertTrue(brightness.size() >= 3, "lightness varies too: " + brightness);
    }

    private static double contrast(Color a, Color b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
    }

    private static double linear(int channel) {
        double v = channel / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
