package com.wisteso.wirc.ui;

import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;

/**
 * The column of round network nodes on the far left. For now it only draws the "add network"
 * node; network nodes, selection pills and badges come with the network model.
 */
public class ServerRail extends JComponent {

    static final int WIDTH = 72;
    static final int NODE = 48;
    static final int GAP = 8;
    static final int TOP = 12;

    private Runnable onAddNetwork = () -> { };
    private boolean addHovered;

    public ServerRail() {
        setToolTipText("");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setAddHovered(addNodeContains(e.getX(), e.getY()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setAddHovered(false);
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (addNodeContains(e.getX(), e.getY())) {
                    onAddNetwork.run();
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setOnAddNetwork(Runnable action) {
        this.onAddNetwork = action;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, 0);
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        return addNodeContains(e.getX(), e.getY()) ? "Add a network" : null;
    }

    private int addNodeY() {
        return TOP;
    }

    private boolean addNodeContains(int x, int y) {
        int nx = (WIDTH - NODE) / 2;
        return x >= nx && x < nx + NODE && y >= addNodeY() && y < addNodeY() + NODE;
    }

    private void setAddHovered(boolean hovered) {
        if (hovered != addHovered) {
            addHovered = hovered;
            setCursor(hovered ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setColor(Palette.rail());
            g2.fillRect(0, 0, getWidth(), getHeight());
            paintAddNode(g2, (WIDTH - NODE) / 2, addNodeY());
        } finally {
            g2.dispose();
        }
    }

    private void paintAddNode(Graphics2D g2, int x, int y) {
        // Circle at rest; morphs to a rounded square in the accent colour on hover (Discord-style).
        int arc = addHovered ? 16 : NODE;
        g2.setColor(addHovered ? Palette.accent() : Palette.selected());
        g2.fillRoundRect(x, y, NODE, NODE, arc, arc);

        g2.setColor(addHovered ? Palette.onAccent() : Palette.addNode());
        g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int cx = x + NODE / 2;
        int cy = y + NODE / 2;
        int r = 8;
        g2.drawLine(cx - r, cy, cx + r, cy);
        g2.drawLine(cx, cy - r, cx, cy + r);
    }
}
