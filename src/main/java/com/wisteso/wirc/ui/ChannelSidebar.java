package com.wisteso.wirc.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.components.HeaderBar;
import com.wisteso.wirc.ui.components.SidebarItem;
import com.wisteso.wirc.ui.components.Surface;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagLayout;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * The column between the server rail and the chat: network name, Status, the Channels group and
 * the Direct messages group, with the user's own nick at the bottom.
 */
public class ChannelSidebar extends Surface {

    static final int WIDTH = 232;

    private final JLabel networkName = new JLabel();
    private final JPanel items = new JPanel();
    private final SidebarItem statusItem = new SidebarItem("Status");
    private final JLabel nick = new JLabel();
    private final JLabel status = new JLabel();
    private Network network;

    public ChannelSidebar() {
        super(new BorderLayout(), Palette::sidebar);

        HeaderBar header = new HeaderBar(Palette::sidebar);
        networkName.putClientProperty(FlatClientProperties.STYLE, "font: bold; foreground: $wirc.text.bright");
        header.add(networkName, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        items.setOpaque(false);
        items.setLayout(new BoxLayout(items, BoxLayout.Y_AXIS));
        items.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        statusItem.setSelected(true);
        JPanel itemsTop = new JPanel(new BorderLayout());
        itemsTop.setOpaque(false);
        itemsTop.add(items, BorderLayout.NORTH);
        add(itemsTop, BorderLayout.CENTER);

        add(createFooter(), BorderLayout.SOUTH);
        showNetwork(null);
    }

    /** Shows the given network, or the "no networks" state for null. */
    public void showNetwork(Network network) {
        this.network = network;
        items.removeAll();
        if (network != null) {
            items.add(statusItem);
        }
        items.revalidate();
        items.repaint();
        refresh();
    }

    /** Updates the header and footer after a state or nick change. */
    public void refresh() {
        if (network == null) {
            networkName.setText("No networks");
            nick.setText("Not connected");
            status.setText("Add a network to start");
            return;
        }
        IrcSession session = network.session();
        networkName.setText(network.name());
        nick.setText(session.nick());
        SessionState state = session.state();
        boolean tls = session.config().server().tls();
        status.setText(state == SessionState.CONNECTED && tls ? state.label() + " · TLS" : state.label());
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
