package com.wisteso.wirc.ui.theme;

import com.wisteso.wirc.irc.protocol.CaseMapping;
import java.awt.Color;

/**
 * Gives every nick a colour worked out from the nick alone, so a person has the same colour in every
 * channel, every session and on every computer running wIRC.
 *
 * <p>The nick is hashed; the hash picks a hue (any of 360°) and one of three lightness levels. Colours
 * are made in OKLCH, a colour space where equal lightness looks equally bright, so no hue ends up
 * hard to read on the dark background (plain HSL makes blues dim and yellows glaring).
 */
public final class NickColors {

    private static final double[] LIGHTNESS = {0.72, 0.80, 0.88};
    private static final double CHROMA = 0.12;

    private NickColors() {
    }

    public static Color forNick(String nick) {
        int hash = hash(key(nick));
        double hue = (hash >>> 16) / 65536.0 * 360.0;                 // top 16 bits
        double lightness = LIGHTNESS[Integer.remainderUnsigned(hash & 0xFFFF, LIGHTNESS.length)];
        return oklch(lightness, CHROMA, hue);
    }

    /**
     * What the colour is based on: case doesn't matter (IRC's rules, so {@code [} and {@code {} match),
     * and trailing underscores are ignored, so "kestrel_" after a reconnect keeps kestrel's colour.
     */
    static String key(String nick) {
        String key = CaseMapping.RFC1459.toLower(nick);
        int end = key.length();
        while (end > 1 && key.charAt(end - 1) == '_') {
            end--;
        }
        return key.substring(0, end);
    }

    /** FNV-1a, then a final mix so that nicks differing by one letter get very different hashes. */
    static int hash(String s) {
        int h = 0x811C9DC5;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x01000193;
        }
        h ^= h >>> 16;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        h *= 0xC2B2AE35;
        h ^= h >>> 16;
        return h;
    }

    /** OKLCH to sRGB. Lowers the chroma (saturation) when a colour can't be shown as asked. */
    static Color oklch(double lightness, double chroma, double hueDegrees) {
        double h = Math.toRadians(hueDegrees);
        for (double c = chroma; c > 0; c -= 0.005) {
            double[] rgb = oklabToLinearSrgb(lightness, c * Math.cos(h), c * Math.sin(h));
            if (inGamut(rgb)) {
                return toColor(rgb);
            }
        }
        return toColor(oklabToLinearSrgb(lightness, 0, 0));
    }

    private static double[] oklabToLinearSrgb(double l, double a, double b) {
        double l1 = cube(l + 0.3963377774 * a + 0.2158037573 * b);
        double m1 = cube(l - 0.1055613458 * a - 0.0638541728 * b);
        double s1 = cube(l - 0.0894841775 * a - 1.2914855480 * b);
        return new double[] {
            4.0767416621 * l1 - 3.3077115913 * m1 + 0.2309699292 * s1,
            -1.2684380046 * l1 + 2.6097574011 * m1 - 0.3413193965 * s1,
            -0.0041960863 * l1 - 0.7034186147 * m1 + 1.7076147010 * s1,
        };
    }

    private static double cube(double x) {
        return x * x * x;
    }

    private static boolean inGamut(double[] rgb) {
        for (double v : rgb) {
            if (v < -1e-4 || v > 1 + 1e-4) {
                return false;
            }
        }
        return true;
    }

    private static Color toColor(double[] linear) {
        return new Color(channel(linear[0]), channel(linear[1]), channel(linear[2]));
    }

    private static int channel(double linear) {
        double v = Math.clamp(linear, 0.0, 1.0);
        double srgb = v <= 0.0031308 ? 12.92 * v : 1.055 * Math.pow(v, 1 / 2.4) - 0.055;
        return (int) Math.round(srgb * 255);
    }
}
