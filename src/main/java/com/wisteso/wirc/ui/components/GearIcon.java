package com.wisteso.wirc.ui.components;

import com.wisteso.wirc.ui.theme.Palette;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.AbstractButton;
import javax.swing.Icon;

/** A settings gear, drawn as a shape so it looks the same with every font. Brightens on hover. */
public final class GearIcon implements Icon {

    private static final int TEETH = 8;

    private final int size;

    public GearIcon(int size) {
        this.size = size;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        boolean hover = c instanceof AbstractButton b && b.getModel().isRollover();
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setColor(hover ? Palette.textBright() : Palette.textMuted());
            g2.translate(x, y);
            g2.fill(shape(size));
        } finally {
            g2.dispose();
        }
    }

    /** A ring with eight rounded teeth and a hole, filling a {@code size} square. */
    static Area shape(double size) {
        double c = size / 2;
        double outer = size * 0.50;   // tooth tips
        double body = size * 0.36;    // ring
        double hole = size * 0.15;
        double toothWidth = size * 0.20;

        Area gear = new Area(new Ellipse2D.Double(c - body, c - body, body * 2, body * 2));
        RoundRectangle2D tooth = new RoundRectangle2D.Double(c - toothWidth / 2, c - outer, toothWidth, outer,
                toothWidth * 0.45, toothWidth * 0.45);
        for (int i = 0; i < TEETH; i++) {
            gear.add(new Area(AffineTransform.getRotateInstance(2 * Math.PI * i / TEETH, c, c)
                    .createTransformedShape(tooth)));
        }
        gear.subtract(new Area(new Ellipse2D.Double(c - hole, c - hole, hole * 2, hole * 2)));
        return gear;
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return size;
    }
}
