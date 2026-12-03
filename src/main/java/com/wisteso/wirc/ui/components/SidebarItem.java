package com.wisteso.wirc.ui.components;

import com.wisteso.wirc.ui.theme.Palette;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;

/** One clickable row in the channel sidebar ("Status", "# java", a nick…), with rounded hover/selection. */
public class SidebarItem extends JComponent {

    private static final int HEIGHT = 34;
    private static final int INSET = 8;
    private static final int ARC = 12;

    private String text;
    private boolean selected;
    private boolean hovered;
    private Runnable onClick = () -> { };

    public SidebarItem(String text) {
        this.text = text;
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                hovered = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hovered = false;
                repaint();
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                onClick.run();
            }
        };
        addMouseListener(mouse);
    }

    public void setText(String text) {
        this.text = text;
        repaint();
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
        repaint();
    }

    public void setOnClick(Runnable onClick) {
        this.onClick = onClick;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(100, HEIGHT);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, HEIGHT);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            if (selected || hovered) {
                g2.setColor(selected ? Palette.selected() : Palette.hover());
                g2.fillRoundRect(INSET, 1, getWidth() - 2 * INSET, getHeight() - 2, ARC, ARC);
            }
            g2.setFont(getFont());
            g2.setColor(selected || hovered ? Palette.textBright() : Palette.textMuted());
            FontMetrics fm = g2.getFontMetrics();
            int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(text, INSET + 10, y);
        } finally {
            g2.dispose();
        }
    }
}
