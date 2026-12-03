package com.wisteso.wirc.ui.theme;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;

/**
 * Logos for well-known networks, picked by server host name ("irc.libera.chat" gets Libera.Chat's).
 * The images are 96 px squares made from art/servers by tools/MakeNetworkIcons.java, so they stay
 * sharp on a 48 px node up to 200% scaling.
 */
public final class NetworkIcons {

    /** A network whose servers all live under {@code domain}. */
    private record Known(String domain, String file) {
    }

    private static final List<Known> KNOWN = List.of(
            new Known("libera.chat", "libera"),
            new Known("freenode.net", "freenode"),
            new Known("undernet.org", "undernet"),
            new Known("hybridirc.com", "hybridirc"),
            new Known("skychatz.org", "skychatz"),
            new Known("chatlife.net", "chatlife"));

    /** A finished node at one size, shape and look, in device pixels. */
    private record NodeKey(String icon, int size, int arc, int background, float alpha) {
    }

    private static final Map<String, BufferedImage> ICONS = new HashMap<>();
    private static final Map<NodeKey, BufferedImage> NODES = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<NodeKey, BufferedImage> eldest) {
            return size() > 64;
        }
    };

    private NetworkIcons() {
    }

    /** The icon name for a server host, if it belongs to a network we have a logo for. */
    public static Optional<String> iconFor(String host) {
        if (host == null) {
            return Optional.empty();
        }
        String h = host.strip().toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        for (Known known : KNOWN) {
            if (h.equals(known.domain()) || h.endsWith("." + known.domain())) {
                return Optional.of(known.file());
            }
        }
        return Optional.empty();
    }

    /** The 96 px icon by name, as {@link #iconFor} gives it. */
    public static BufferedImage image(String icon) {
        synchronized (ICONS) {
            return ICONS.computeIfAbsent(icon, NetworkIcons::load);
        }
    }

    private static BufferedImage load(String icon) {
        String path = "/com/wisteso/wirc/networks/" + icon + ".png";
        try (InputStream in = NetworkIcons.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No network icon " + path);
            }
            return premultiplied(ImageIO.read(in));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Paints a rail node: a rounded square (a circle when {@code arc == size}) in {@code background}
     * with the icon inside it, faded to {@code alpha}. It's drawn at the screen's own pixel size, with
     * smooth edges, rather than scaled by the graphics transform.
     */
    public static void paintNode(Graphics2D g, String icon, int x, int y, int size, int arc,
            Color background, float alpha) {
        AffineTransform t = g.getTransform();
        if (t.getShearX() != 0 || t.getShearY() != 0 || t.getScaleX() != t.getScaleY()) {
            g.drawImage(node(icon, size, arc, background, alpha), x, y, size, size, null);
            return;
        }
        double scale = t.getScaleX();
        double dx = t.getTranslateX() + x * scale;
        double dy = t.getTranslateY() + y * scale;
        int device = (int) Math.round(size * scale);
        BufferedImage node = node(icon, device, (int) Math.round(arc * scale), background, alpha);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setTransform(new AffineTransform());
            g2.drawImage(node, (int) Math.round(dx), (int) Math.round(dy), null);
        } finally {
            g2.dispose();
        }
    }

    private static BufferedImage node(String icon, int size, int arc, Color background, float alpha) {
        NodeKey key = new NodeKey(icon, size, arc, background.getRGB(), alpha);
        synchronized (NODES) {
            BufferedImage node = NODES.get(key);
            if (node == null) {
                node = renderNode(image(icon), size, arc, background, alpha);
                NODES.put(key, node);
            }
            return node;
        }
    }

    private static BufferedImage renderNode(BufferedImage icon, int size, int arc, Color background, float alpha) {
        BufferedImage node = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = node.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setColor(background);
            g.fill(new RoundRectangle2D.Double(0, 0, size, size, arc, arc));
            // SRC_ATOP keeps the node's own (smooth) outline as the edge of the icon.
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_ATOP, alpha));
            g.drawImage(scaled(icon, size), 0, 0, null);
        } finally {
            g.dispose();
        }
        return node;
    }

    /** Halves while that stays at or above {@code size}, then one bicubic step: no shimmer or jaggies. */
    static BufferedImage scaled(BufferedImage image, int size) {
        BufferedImage current = image;
        while (current.getWidth() / 2 >= size) {
            current = resize(current, current.getWidth() / 2, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        }
        return current.getWidth() == size ? current
                : resize(current, size, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private static BufferedImage resize(BufferedImage image, int size, Object interpolation) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(image, 0, 0, size, size, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static BufferedImage premultiplied(BufferedImage image) {
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = out.createGraphics();
        try {
            g.drawImage(image, 0, 0, null);
        } finally {
            g.dispose();
        }
        return out;
    }
}
