package com.wisteso.wirc.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * The column between the server rail and the chat: network name, Status, the Channels group and
 * the Direct messages group, with the user's own nick at the bottom.
 */
public class ChannelSidebar extends Surface {

    static final int WIDTH = 232;

    private final JLabel networkName = new JLabel("No networks");
    private final JLabel nick = new JLabel("Not connected");
    private final JLabel status = new JLabel("Add a network to start");

    public ChannelSidebar() {
        super(new BorderLayout(), Palette::sidebar);

        HeaderBar header = new HeaderBar(Palette::sidebar);
        networkName.putClientProperty(FlatClientProperties.STYLE, "font: bold; foreground: $wirc.text.bright");
        header.add(networkName, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        JPanel channels = new Surface(new BorderLayout(), Palette::sidebar);
        add(channels, BorderLayout.CENTER);

        add(createFooter(), BorderLayout.SOUTH);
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
        JPanel centered = new JPanel(new java.awt.GridBagLayout());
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
