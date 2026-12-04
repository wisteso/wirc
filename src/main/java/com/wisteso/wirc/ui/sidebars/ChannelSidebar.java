package com.wisteso.wirc.ui.sidebars;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.components.ChannelName;
import com.wisteso.wirc.ui.components.GearIcon;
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

        void join(Channel channel);

        void setPinned(Channel channel, boolean pinned);

        /** The "+" next to Channels. */
        void joinChannel();

        /** The "+" next to Direct messages. */
        void newMessage();

        /** The gear at the bottom. */
        void openSettings();
    }

    static final int WIDTH = 232;
    static final int SETTINGS_BUTTON = 32;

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

            // Both headers always show, so their "+" buttons are there even when a group is empty.
            items.add(groupHeader("Channels", "Join a channel", actions::joinChannel));
            for (Channel channel : network.channels()) {
                ChannelName name = ChannelName.split(channel.name());
                items.add(item(name.prefix(), name.rest(), channel, !channel.isJoined()));
            }
            items.add(groupHeader("Direct messages", "New message", actions::newMessage));
            for (Buffer query : network.queries()) {
                items.add(item("", query.name(), query, false));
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
        JPopupMenu menu = new JPopupMenu();
        if (buffer instanceof Channel channel) {
            if (channel.isJoined()) {
                menu.add(menuItem("Leave channel", () -> actions.close(channel)));
            } else {
                menu.add(menuItem("Join channel", () -> actions.join(channel)));
            }
            menu.add(channel.isPinned()
                    ? menuItem("Unpin", () -> actions.setPinned(channel, false))
                    : menuItem("Pin (keep listed, join on connect)", () -> actions.setPinned(channel, true)));
            if (!channel.isJoined() && !channel.isPinned()) {
                menu.addSeparator();
                menu.add(menuItem("Close", () -> actions.close(channel)));
            }
        } else {
            menu.add(menuItem("Close", () -> actions.close(buffer)));
        }
        menu.show(e.getComponent(), e.getX(), e.getY());
    }

    private static JMenuItem menuItem(String text, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(a -> action.run());
        return item;
    }

    /** A small uppercase group name with a "+" on the right. */
    private static Component groupHeader(String text, String addTooltip, Runnable onAdd) {
        JLabel label = new JLabel(text.toUpperCase(Locale.ROOT));
        label.putClientProperty(FlatClientProperties.STYLE, "font: bold -2; foreground: $wirc.text.faint");
        label.setBorder(BorderFactory.createEmptyBorder(16, 18, 4, 8));

        JButton add = new JButton("+");
        add.setToolTipText(addTooltip);
        add.setFocusable(false);
        add.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        add.putClientProperty(FlatClientProperties.STYLE,
                "font: +3; foreground: $wirc.text.faint; hoverForeground: $wirc.text.bright; margin: 0,6,0,6;"
                        + "hoverBackground: null; pressedBackground: null");
        add.addActionListener(e -> onAdd.run());
        JPanel addBox = new JPanel(new BorderLayout());
        addBox.setOpaque(false);
        addBox.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 10));
        addBox.add(add, BorderLayout.CENTER);

        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.add(label, BorderLayout.WEST);
        row.add(addBox, BorderLayout.EAST);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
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

        // A small rounded square, centred: in the EAST slot directly it would stretch to the footer's height.
        JButton settings = new JButton(new GearIcon(18));
        settings.setToolTipText("Settings");
        settings.setFocusable(false);
        settings.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        settings.putClientProperty(FlatClientProperties.STYLE, "arc: 8; margin: 0,0,0,0");
        Dimension square = new Dimension(SETTINGS_BUTTON, SETTINGS_BUTTON);
        settings.setPreferredSize(square);
        settings.setMinimumSize(square);
        settings.setMaximumSize(square);
        settings.addActionListener(e -> actions.openSettings());
        JPanel settingsBox = new JPanel(new GridBagLayout());
        settingsBox.setOpaque(false);
        settingsBox.add(settings);
        footer.add(settingsBox, BorderLayout.EAST);
        return footer;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, super.getPreferredSize().height);
    }
}
