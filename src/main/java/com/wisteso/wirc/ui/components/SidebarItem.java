package com.wisteso.wirc.ui.components;

import com.wisteso.wirc.ui.theme.Palette;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * One clickable row in the channel sidebar ("Status", "# java", a nick…) with rounded hover and
 * selection, bold text when unread, an accent badge with the mention count, and a dimmed look for
 * channels we're not in.
 */
public class SidebarItem extends JComponent {

    private static final int HEIGHT = 34;
    private static final int INSET = 8;
    private static final int ARC = 12;
    private static final int TEXT_X = INSET + 10;

    private final String prefix;
    private final String text;
    private boolean selected;
    private boolean unread;
    private boolean dimmed;
    private int mentions;
    private boolean hovered;
    private Runnable onClick = () -> { };
    private Consumer<MouseEvent> onContextMenu = e -> { };

    /**
     * @param prefix muted text before the name, such as "#" for channels; may be empty
     */
    public SidebarItem(String prefix, String text) {
        this.prefix = prefix;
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
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    onContextMenu.accept(e);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    onContextMenu.accept(e);
                } else if (SwingUtilities.isLeftMouseButton(e) && contains(e.getPoint())) {
                    onClick.run();
                }
            }
        };
        addMouseListener(mouse);
    }

    public void setState(boolean selected, boolean unread, int mentions, boolean dimmed) {
        this.selected = selected;
        this.unread = unread;
        this.mentions = mentions;
        this.dimmed = dimmed;
        repaint();
    }

    public void setOnClick(Runnable onClick) {
        this.onClick = onClick;
    }

    public void setOnContextMenu(Consumer<MouseEvent> onContextMenu) {
        this.onContextMenu = onContextMenu;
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
            int width = getWidth();
            if (selected || hovered) {
                g2.setColor(selected ? Palette.selected() : Palette.hover());
                g2.fillRoundRect(INSET, 1, width - 2 * INSET, getHeight() - 2, ARC, ARC);
            }
            if (unread && !selected) {
                // Short pill on the left edge, like the server rail.
                g2.setColor(Palette.text());
                g2.fillRoundRect(-4, getHeight() / 2 - 4, 8, 8, 8, 8);
            }

            int right = width - INSET - 8;
            if (mentions > 0) {
                right = paintBadge(g2, right) - 6;
            }

            Font font = unread && !dimmed ? getFont().deriveFont(Font.BOLD) : getFont();
            g2.setFont(font);
            FontMetrics fm = g2.getFontMetrics();
            int baseline = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
            int x = TEXT_X;
            if (!prefix.isEmpty()) {
                g2.setColor(Palette.textFaint());
                g2.setFont(getFont());
                g2.drawString(prefix, x, baseline);
                x += g2.getFontMetrics().stringWidth(prefix) + 4;
                g2.setFont(font);
            }
            g2.setColor(dimmed ? Palette.textFaint()
                    : selected || hovered || unread ? Palette.textBright() : Palette.textMuted());
            g2.setClip(0, 0, right, getHeight());
            g2.drawString(text, x, baseline);
        } finally {
            g2.dispose();
        }
    }

    /** Draws the mention badge ending at {@code right}; returns its left edge. */
    private int paintBadge(Graphics2D g2, int right) {
        String count = mentions > 99 ? "99+" : String.valueOf(mentions);
        g2.setFont(getFont().deriveFont(Font.BOLD, getFont().getSize2D() - 2f));
        FontMetrics fm = g2.getFontMetrics();
        int h = 16;
        int w = Math.max(h, fm.stringWidth(count) + 10);
        int x = right - w;
        int y = (getHeight() - h) / 2;
        g2.setColor(Palette.accent());
        g2.fillRoundRect(x, y, w, h, h, h);
        g2.setColor(Palette.onAccent());
        g2.drawString(count, x + (w - fm.stringWidth(count)) / 2, y + (h - fm.getHeight()) / 2 + fm.getAscent());
        return x;
    }
}
