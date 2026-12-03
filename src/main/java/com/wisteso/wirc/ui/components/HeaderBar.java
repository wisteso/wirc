package com.wisteso.wirc.ui.components;

import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.function.Supplier;
import javax.swing.BorderFactory;

/** The 48px bar at the top of the sidebar, chat and user list, with a thin divider underneath. */
public class HeaderBar extends Surface {

    public static final int HEIGHT = 48;

    public HeaderBar(Supplier<Color> background) {
        super(new BorderLayout(8, 0), background);
        setBorder(BorderFactory.createEmptyBorder(0, 16, 1, 12));
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(super.getPreferredSize().width, HEIGHT);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        g.setColor(Palette.divider());
        g.fillRect(0, getHeight() - 1, getWidth(), 1);
    }
}
