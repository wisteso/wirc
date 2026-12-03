package com.wisteso.wirc.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridBagLayout;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** The middle column: buffer header with topic, the message area, and the input field. */
public class ChatPanel extends Surface {

    private final JLabel title = new JLabel();
    private final JLabel topic = new JLabel();
    private final JTextField input = new JTextField();
    private Runnable onAddNetwork = () -> { };

    public ChatPanel() {
        super(new BorderLayout(), Palette::chat);

        HeaderBar header = new HeaderBar(Palette::chat);
        title.putClientProperty(FlatClientProperties.STYLE, "font: bold; foreground: $wirc.text.bright");
        topic.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $wirc.text.muted");
        header.add(title, BorderLayout.WEST);
        header.add(topic, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        add(createEmptyState(), BorderLayout.CENTER);
        add(createInputBar(), BorderLayout.SOUTH);
    }

    public void setOnAddNetwork(Runnable action) {
        this.onAddNetwork = action;
    }

    private JPanel createEmptyState() {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel icon = new JLabel(new ImageIcon(ChatPanel.class.getResource("/com/wisteso/wirc/icons/wirc-48.png")));
        JLabel heading = new JLabel("Start by adding a network");
        heading.putClientProperty(FlatClientProperties.STYLE, "font: bold +5; foreground: $wirc.text.bright");
        JLabel body = new JLabel("Connect to an IRC network like Libera.Chat or OFTC to join channels.");
        body.putClientProperty(FlatClientProperties.STYLE, "foreground: $wirc.text.muted");

        JButton add = new JButton("Add network");
        add.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.accent; foreground: $wirc.accent.foreground; font: bold;"
                        + "borderWidth: 0; focusWidth: 0; innerFocusWidth: 0; margin: 8,18,8,18");
        add.addActionListener(e -> onAddNetwork.run());

        for (Component c : new Component[] {icon, heading, body, add}) {
            ((javax.swing.JComponent) c).setAlignmentX(Component.CENTER_ALIGNMENT);
        }
        box.add(icon);
        box.add(Box.createVerticalStrut(16));
        box.add(heading);
        box.add(Box.createVerticalStrut(6));
        box.add(body);
        box.add(Box.createVerticalStrut(20));
        box.add(add);

        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(box);
        return center;
    }

    private JPanel createInputBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(4, 16, 20, 16));

        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Message");
        input.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.input.background; arc: 10; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0;"
                        + "margin: 10,14,10,14; placeholderForeground: $wirc.text.faint");
        input.setEnabled(false);
        bar.add(input, BorderLayout.CENTER);
        return bar;
    }
}
