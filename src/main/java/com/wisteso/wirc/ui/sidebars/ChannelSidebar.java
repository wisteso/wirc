package com.wisteso.wirc.ui.sidebars;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.components.HeaderBar;
import com.wisteso.wirc.ui.components.SidebarItem;
import com.wisteso.wirc.ui.components.Surface;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagLayout;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;

/**
 * The column between the server rail and the chat: network name, Status, the Channels group and
 * the Direct messages group, with the user's own nick at the bottom. Groups are set apart by spacing
 * and small headers only.
 */
public class ChannelSidebar extends Surface {

    /** What the sidebar asks its owner to do. */
    public interface Actions {
        void select(Buffer buffer);

        /** Leave a channel, or close a direct message or a channel we're no longer in. */
        void close(Buffer buffer);
    }

    static final int WIDTH = 232;

    private final Actions actions;
    private final JLabel networkName = new JLabel();
    private final JPanel items = new JPanel();
    private final JLabel nick = new JLabel();
    private final JLabel status = new JLabel();
    private Network network;
    private Buffer selected;

    public ChannelSidebar(Actions actions) {
        super(new BorderLayout(), Palette::sidebar);
        this.actions = actions;

        HeaderBar header = new HeaderBar(Palette::sidebar);
        networkName.putClientProperty(FlatClientProperties.STYLE, "font: bold; foreground: $wirc.text.bright");
        header.add(networkName, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        items.setOpaque(false);
        items.setLayout(new BoxLayout(items, BoxLayout.Y_AXIS));
        items.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        JPanel itemsTop = new JPanel(new BorderLayout());
        itemsTop.setOpaque(false);
        itemsTop.add(items, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(itemsTop, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);

        add(createFooter(), BorderLayout.SOUTH);
        show(null, null);
    }

    /** Shows a network with one of its buffers selected, or the "no networks" state for null. */
    public void show(Network network, Buffer selected) {
        this.network = network;
        this.selected = selected;
        refresh();
    }

    /** Rebuilds the list and footer after something changed (buffers, unread counts, state). */
    public void refresh() {
        items.removeAll();
        if (network == null) {
            networkName.setText("No networks");
            nick.setText("Not connected");
            status.setText("Add a network to start");
        } else {
            networkName.setText(network.name());
            items.add(item("", "Status", network.status(), false));

            List<Channel> channels = network.channels();
            if (!channels.isEmpty()) {
                items.add(groupHeader("Channels"));
                for (Channel channel : channels) {
                    boolean hash = channel.name().startsWith("#");
                    items.add(item(hash ? "#" : "", hash ? channel.name().substring(1) : channel.name(),
                            channel, !channel.isJoined()));
                }
            }
            List<Buffer> queries = network.queries();
            if (!queries.isEmpty()) {
                items.add(groupHeader("Direct messages"));
                for (Buffer query : queries) {
                    items.add(item("", query.name(), query, false));
                }
            }

            IrcSession session = network.session();
            nick.setText(session.nick());
            SessionState state = session.state();
            boolean tls = session.config().server().tls();
            status.setText(state == SessionState.CONNECTED && tls ? state.label() + " · TLS" : state.label());
        }
        items.revalidate();
        items.repaint();
    }

    private SidebarItem item(String prefix, String name, Buffer buffer, boolean dimmed) {
        SidebarItem item = new SidebarItem(prefix, name);
        item.setAlignmentX(Component.LEFT_ALIGNMENT);
        item.setState(buffer == selected, buffer.isUnread(), buffer.mentions(), dimmed);
        item.setOnClick(() -> actions.select(buffer));
        if (buffer.kind() != Buffer.Kind.STATUS) {
            item.setOnContextMenu(e -> showMenu(e, buffer));
        }
        return item;
    }

    private void showMenu(MouseEvent e, Buffer buffer) {
        boolean joinedChannel = buffer instanceof Channel channel && channel.isJoined();
        JMenuItem close = new JMenuItem(joinedChannel ? "Leave channel" : "Close");
        close.addActionListener(a -> actions.close(buffer));
        JPopupMenu menu = new JPopupMenu();
        menu.add(close);
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    private static Component groupHeader(String text) {
        JLabel label = new JLabel(text.toUpperCase(Locale.ROOT));
        label.putClientProperty(FlatClientProperties.STYLE, "font: bold -2; foreground: $wirc.text.faint");
        label.setBorder(BorderFactory.createEmptyBorder(16, 18, 4, 8));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.add(label, BorderLayout.WEST);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, label.getPreferredSize().height));
        return row;
    }

    private JPanel createFooter() {
        JPanel footer = new Surface(new BorderLayout(8, 0), Palette::footer) {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(super.getPreferredSize().width, 52);
            }
        };
        footer.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 8));

        JPanel text = new JPanel(new BorderLayout());
        text.setOpaque(false);
        nick.putClientProperty(FlatClientProperties.STYLE, "font: bold -1; foreground: $wirc.text.bright");
        status.putClientProperty(FlatClientProperties.STYLE, "font: -2; foreground: $wirc.text.faint");
        text.add(nick, BorderLayout.NORTH);
        text.add(status, BorderLayout.SOUTH);
        JPanel centered = new JPanel(new GridBagLayout());
        centered.setOpaque(false);
        centered.add(text);
        footer.add(centered, BorderLayout.WEST);

        JButton settings = new JButton("⚙"); // gear; replaced by an SVG icon later
        settings.setToolTipText("Settings");
        settings.setFocusable(false);
        settings.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        settings.putClientProperty(FlatClientProperties.STYLE, "foreground: $wirc.text.muted; font: +3");
        footer.add(settings, BorderLayout.EAST);
        return footer;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, super.getPreferredSize().height);
    }
}
