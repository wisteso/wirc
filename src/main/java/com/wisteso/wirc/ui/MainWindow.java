package com.wisteso.wirc.ui;

import com.wisteso.wirc.App;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Image;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/**
 * The single wIRC window:
 * <pre>
 *   server rail | channel sidebar | chat | user list
 * </pre>
 */
public class MainWindow extends JFrame {

    private final ServerRail rail = new ServerRail();
    private final ChannelSidebar sidebar = new ChannelSidebar();
    private final ChatPanel chat = new ChatPanel();
    private final UserListPanel users = new UserListPanel();

    public MainWindow() {
        super(App.NAME);
        setIconImages(loadIcons());
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JPanel left = new JPanel(new BorderLayout());
        left.add(rail, BorderLayout.WEST);
        left.add(sidebar, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout());
        content.add(left, BorderLayout.WEST);
        content.add(chat, BorderLayout.CENTER);
        content.add(users, BorderLayout.EAST);
        setContentPane(content);

        rail.setOnAddNetwork(this::addNetwork);
        chat.setOnAddNetwork(this::addNetwork);

        setMinimumSize(new Dimension(900, 520));
        setSize(1240, 780);
        setLocationRelativeTo(null);
    }

    private void addNetwork() {
        JOptionPane.showMessageDialog(this, "Adding networks arrives in a later milestone.",
                App.nameWithVersion(), JOptionPane.INFORMATION_MESSAGE);
    }

    private static List<Image> loadIcons() {
        return List.of(16, 48).stream()
                .map(size -> new ImageIcon(MainWindow.class.getResource(
                        "/com/wisteso/wirc/icons/wirc-" + size + ".png")).getImage())
                .toList();
    }
}
