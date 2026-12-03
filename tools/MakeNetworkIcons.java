import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Turns the logos in art/servers into the 96 px network icons in src/main/resources/com/wisteso/wirc/networks.
 * Each logo is trimmed to its visible pixels, centred on its bounding box, and scaled so it fits inside the
 * round rail node (radius 49% of the icon) and is no wider or taller than 86% of it.
 *
 * <pre>java tools/MakeNetworkIcons.java art/servers src/main/resources/com/wisteso/wirc/networks [preview.png]</pre>
 */
public class MakeNetworkIcons {
    static final int SIZE = 96;
    static double RADIUS = 0.49, BOX = 0.86;

    public static void main(String[] a) throws Exception {
        File in = new File(a[0]), out = new File(a[1]);
        if (a.length > 3) { RADIUS = Double.parseDouble(a[3]); BOX = Double.parseDouble(a[4]); }
        out.mkdirs();
        File[] files = in.listFiles((d, n) -> n.endsWith(".png"));
        java.util.Arrays.sort(files);
        BufferedImage[] icons = new BufferedImage[files.length];
        for (int i = 0; i < files.length; i++) {
            BufferedImage src = toPre(ImageIO.read(files[i]));
            int w = src.getWidth(), h = src.getHeight();
            int minX = w, minY = h, maxX = -1, maxY = -1;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if ((src.getRGB(x, y) >>> 24) > 16) {
                minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            }
            double cx = (minX + maxX + 1) / 2.0, cy = (minY + maxY + 1) / 2.0, far = 0;
            for (int y = minY; y <= maxY; y++) for (int x = minX; x <= maxX; x++) if ((src.getRGB(x, y) >>> 24) > 16) {
                for (int c = 0; c < 4; c++) {
                    double dx = x + (c & 1) - cx, dy = y + (c >> 1) - cy;
                    far = Math.max(far, Math.hypot(dx, dy));
                }
            }
            double big = Math.max(maxX - minX + 1, maxY - minY + 1);
            double scale = Math.min(RADIUS * SIZE / far, BOX * SIZE / big);
            // Draw at 4x then halve twice, in premultiplied space so edges don't fringe.
            int k = 4;
            BufferedImage hi = new BufferedImage(SIZE * k, SIZE * k, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = hi.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            AffineTransform t = new AffineTransform();
            t.translate(SIZE * k / 2.0, SIZE * k / 2.0);
            t.scale(scale * k, scale * k);
            t.translate(-cx, -cy);
            g.drawImage(src, t, null);
            g.dispose();
            BufferedImage icon = halve(halve(hi));
            BufferedImage plain = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D pg = plain.createGraphics(); pg.drawImage(icon, 0, 0, null); pg.dispose();
            ImageIO.write(plain, "png", new File(out, files[i].getName()));
            icons[i] = plain;
            System.out.printf("%-14s scale %.3f  bbox %dx%d  radius-limited=%s%n", files[i].getName(), scale,
                    maxX - minX + 1, maxY - minY + 1, RADIUS * SIZE / far < BOX * SIZE / big);
        }
        if (a.length > 2) preview(icons, new File(a[2]));
    }

    static BufferedImage toPre(BufferedImage s) {
        BufferedImage d = new BufferedImage(s.getWidth(), s.getHeight(), BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = d.createGraphics(); g.drawImage(s, 0, 0, null); g.dispose();
        return d;
    }

    static BufferedImage halve(BufferedImage s) {
        BufferedImage d = new BufferedImage(s.getWidth() / 2, s.getHeight() / 2, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = d.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(s, 0, 0, d.getWidth(), d.getHeight(), null);
        g.dispose();
        return d;
    }

    /** A mock rail: each icon in an unselected circle and a selected rounded square, at 48 and 72 px. */
    static void preview(BufferedImage[] icons, File file) throws Exception {
        int[] nodes = {48, 72};
        int col = 200, rowH = 96;
        BufferedImage img = new BufferedImage(col * nodes.length, rowH * icons.length, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(new Color(0x1E1F22)); g.fillRect(0, 0, img.getWidth(), img.getHeight());
        for (int i = 0; i < icons.length; i++) for (int n = 0; n < nodes.length; n++) {
            int node = nodes[n];
            for (int s = 0; s < 2; s++) {
                int x = n * col + 12 + s * (node + 16), y = i * rowH + (rowH - node) / 2;
                int arc = s == 0 ? node : node * 2 / 3;
                Shape shape = new RoundRectangle2D.Double(x, y, node, node, arc, arc);
                g.setColor(new Color(0x313338)); g.fill(shape);
                Shape old = g.getClip(); g.clip(shape);
                g.drawImage(icons[i], x, y, node, node, null);
                g.setClip(old);
                g.setColor(new Color(255, 0, 0, 90)); g.drawOval(x, y, node - 1, node - 1);
                g.drawLine(x + node / 2, y, x + node / 2, y + node); g.drawLine(x, y + node / 2, x + node, y + node / 2);
            }
        }
        ImageIO.write(img, "png", file);
    }
}
