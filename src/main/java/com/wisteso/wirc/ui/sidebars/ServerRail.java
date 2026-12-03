package com.wisteso.wirc.ui.sidebars;

import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.theme.NetworkIcons;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BasicStroke;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/**
 * The column of round network nodes on the far left, with the "add network" node below them.
 * The selected node is a rounded square in the accent colour with a pill on its left edge.
 */
public class ServerRail extends JComponent {

    /** What the rail asks its owner to do. */
    public interface Actions {
        void select(Network network);

        void addNetwork();

        void connect(Network network);

        void disconnect(Network network);

        void edit(Network network);

        void remove(Network network);
    }

    static final int WIDTH = 72;
    static final int NODE = 48;
    static final int NODE_ARC = 32;
    static final int GAP = 8;
    static final int TOP = 12;
    /** How strongly a logo shows while its network isn't connected. */
    static final float DISCONNECTED_ALPHA = 0.45f;

    /** A node on the rail; {@code network} is null for the "add network" node. */
    private record Slot(Network network, Rectangle bounds) {
    }

    private final Actions actions;
    private List<Network> networks = List.of();
    private Network selected;
    private int hoverIndex = -1;

    public ServerRail(Actions actions) {
        this.actions = actions;
        setToolTipText("");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setHoverIndex(slotIndexAt(e.getX(), e.getY()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setHoverIndex(-1);
            }

            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!maybeShowMenu(e) && e.getButton() == MouseEvent.BUTTON1) {
                    int index = slotIndexAt(e.getX(), e.getY());
                    if (index >= 0) {
                        Network network = slots().get(index).network();
                        if (network == null) {
                            actions.addNetwork();
                        } else {
                            actions.select(network);
                        }
                    }
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setNetworks(List<Network> networks, Network selected) {
        this.networks = List.copyOf(networks);
        this.selected = selected;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, 0);
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        int index = slotIndexAt(e.getX(), e.getY());
        if (index < 0) {
            return null;
        }
        Network network = slots().get(index).network();
        return network == null ? "Add a network" : network.name() + " · " + network.session().state().label();
    }

    private List<Slot> slots() {
        List<Slot> slots = new ArrayList<>(networks.size() + 1);
        int x = (WIDTH - NODE) / 2;
        int y = TOP;
        for (Network network : networks) {
            slots.add(new Slot(network, new Rectangle(x, y, NODE, NODE)));
            y += NODE + GAP;
        }
        if (!networks.isEmpty()) {
            y += 2 + GAP; // separator
        }
        slots.add(new Slot(null, new Rectangle(x, y, NODE, NODE)));
        return slots;
    }

    private int slotIndexAt(int x, int y) {
        List<Slot> slots = slots();
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).bounds().contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private void setHoverIndex(int index) {
        if (index != hoverIndex) {
            hoverIndex = index;
            setCursor(index >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            repaint();
        }
    }

    private boolean maybeShowMenu(MouseEvent e) {
        if (!e.isPopupTrigger()) {
            return false;
        }
        int index = slotIndexAt(e.getX(), e.getY());
        Network network = index < 0 ? null : slots().get(index).network();
        if (network == null) {
            return true;
        }
        boolean active = network.session().state().isActive();
        JPopupMenu menu = new JPopupMenu();
        JMenuItem connect = new JMenuItem(active ? "Disconnect" : "Connect");
        connect.addActionListener(a -> {
            if (active) {
                actions.disconnect(network);
            } else {
                actions.connect(network);
            }
        });
        JMenuItem edit = new JMenuItem("Edit network…");
        edit.addActionListener(a -> actions.edit(network));
        JMenuItem remove = new JMenuItem("Remove network…");
        remove.addActionListener(a -> actions.remove(network));
        menu.add(connect);
        menu.add(edit);
        menu.addSeparator();
        menu.add(remove);
        menu.show(this, e.getX(), e.getY());
        return true;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(Palette.rail());
            g2.fillRect(0, 0, getWidth(), getHeight());

            List<Slot> slots = slots();
            for (int i = 0; i < slots.size(); i++) {
                Slot slot = slots.get(i);
                boolean hovered = i == hoverIndex;
                if (slot.network() == null) {
                    if (!networks.isEmpty()) {
                        paintSeparator(g2, slot.bounds().y - GAP - 2);
                    }
                    paintAddNode(g2, slot.bounds(), hovered);
                } else {
                    paintNetworkNode(g2, slot.network(), slot.bounds(), hovered);
                }
            }
        } finally {
            g2.dispose();
        }
    }

    private void paintNetworkNode(Graphics2D g2, Network network, Rectangle r, boolean hovered) {
        boolean isSelected = network == selected;
        boolean connected = network.session().state() == SessionState.CONNECTED;

        // Pill on the left edge: tall when selected, medium on hover, short when there's something unread.
        if (isSelected || hovered || network.hasUnread()) {
            int h = isSelected ? 40 : hovered ? 20 : 8;
            g2.setColor(Palette.text());
            g2.fillRoundRect(-4, r.y + (NODE - h) / 2, 8, h, 8, 8);
        }

        int arc = isSelected || hovered ? NODE_ARC : NODE;
        Optional<String> icon = NetworkIcons.iconFor(network.session().config().server().host());
        if (icon.isPresent()) {
            // Logos keep their own colours; the shape and the pill show hover and selection.
            NetworkIcons.paintNode(g2, icon.get(), r.x, r.y, NODE, arc, Palette.selected(),
                    connected ? 1f : DISCONNECTED_ALPHA);
        } else {
            paintInitials(g2, network, r, arc, isSelected || hovered, connected);
        }

        int mentions = network.mentions();
        if (mentions > 0) {
            paintBadge(g2, r, mentions);
        }
    }

    private void paintInitials(Graphics2D g2, Network network, Rectangle r, int arc, boolean lit, boolean connected) {
        g2.setColor(lit ? Palette.accent() : Palette.selected());
        g2.fillRoundRect(r.x, r.y, NODE, NODE, arc, arc);

        g2.setFont(getFont().deriveFont(Font.BOLD, 15f));
        g2.setColor(lit ? Palette.onAccent() : connected ? Palette.text() : Palette.textFaint());
        String initials = initials(network.name());
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(initials, r.x + (NODE - fm.stringWidth(initials)) / 2,
                r.y + (NODE - fm.getHeight()) / 2 + fm.getAscent());
    }

    /** Mention count in the bottom-right corner, cut out of the rail background. */
    private void paintBadge(Graphics2D g2, Rectangle r, int mentions) {
        String count = mentions > 99 ? "99+" : String.valueOf(mentions);
        g2.setFont(getFont().deriveFont(Font.BOLD, 11f));
        FontMetrics fm = g2.getFontMetrics();
        int h = 16;
        int w = Math.max(h, fm.stringWidth(count) + 8);
        int x = r.x + NODE - w + 4;
        int y = r.y + NODE - h + 4;
        g2.setColor(Palette.rail());
        g2.fillRoundRect(x - 3, y - 3, w + 6, h + 6, h + 6, h + 6);
        g2.setColor(Palette.accent());
        g2.fillRoundRect(x, y, w, h, h, h);
        g2.setColor(Palette.onAccent());
        g2.drawString(count, x + (w - fm.stringWidth(count)) / 2, y + (h - fm.getHeight()) / 2 + fm.getAscent());
    }

    private void paintSeparator(Graphics2D g2, int y) {
        g2.setColor(Palette.selected());
        g2.fillRoundRect((WIDTH - 32) / 2, y, 32, 2, 2, 2);
    }

    private void paintAddNode(Graphics2D g2, Rectangle r, boolean hovered) {
        int arc = hovered ? NODE_ARC : NODE;
        g2.setColor(hovered ? Palette.accent() : Palette.selected());
        g2.fillRoundRect(r.x, r.y, NODE, NODE, arc, arc);

        g2.setColor(hovered ? Palette.onAccent() : Palette.addNode());
        g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int cx = r.x + NODE / 2;
        int cy = r.y + NODE / 2;
        int arm = 8;
        g2.drawLine(cx - arm, cy, cx + arm, cy);
        g2.drawLine(cx, cy - arm, cx, cy + arm);
    }

    /**
     * For networks without a logo: first letters of the first two words
     * ("Libera.Chat" gives "LC"), or the first two letters of a single word ("OFTC" gives "OF").
     */
    static String initials(String name) {
        String[] words = name.strip().split("[\\s._\\-]+");
        if (words.length >= 2 && !words[0].isEmpty() && !words[1].isEmpty()) {
            return (words[0].substring(0, 1) + words[1].substring(0, 1)).toUpperCase(Locale.ROOT);
        }
        String word = words.length == 0 ? "" : words[0];
        if (word.isEmpty()) {
            return "?";
        }
        return word.length() == 1
                ? word.toUpperCase(Locale.ROOT)
                : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.charAt(1);
    }
}
