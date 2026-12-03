package com.wisteso.wirc.ui;

import com.wisteso.wirc.App;
import com.wisteso.wirc.command.CommandDispatcher;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.dialogs.AddNetworkDialog;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The single wIRC window:
 * <pre>
 *   server rail | channel sidebar | chat | user list
 * </pre>
 * It owns the list of networks and decides what each column shows.
 */
public class MainWindow extends JFrame {

    /** How long to wait for QUIT messages to go out when the window closes. */
    private static final int QUIT_DELAY_MS = 800;

    private final List<Network> networks = new ArrayList<>();
    private final CommandDispatcher commands = new CommandDispatcher(App.nameWithVersion());
    private final ServerRail rail = new ServerRail(new RailActions());
    private final ChannelSidebar sidebar = new ChannelSidebar();
    private final ChatPanel chat = new ChatPanel();
    private final UserListPanel users = new UserListPanel();
    private Network selected;

    public MainWindow() {
        super(App.NAME);
        setIconImages(loadIcons());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                quit();
            }
        });

        JPanel left = new JPanel(new BorderLayout());
        left.add(rail, BorderLayout.WEST);
        left.add(sidebar, BorderLayout.CENTER);

        JPanel content = new JPanel(new BorderLayout());
        content.add(left, BorderLayout.WEST);
        content.add(chat, BorderLayout.CENTER);
        content.add(users, BorderLayout.EAST);
        setContentPane(content);

        chat.setOnAddNetwork(this::addNetwork);
        chat.setOnInput(text -> {
            if (selected != null) {
                commands.dispatch(selected, text);
            }
        });

        setMinimumSize(new Dimension(900, 520));
        setSize(1240, 780);
        setLocationRelativeTo(null);
    }

    private void addNetwork() {
        AddNetworkDialog.show(this).ifPresent(result -> {
            Network network = new Network(result.name(), result.config(), SwingUtilities::invokeLater);
            network.addChangeListener(() -> onNetworkChanged(network));
            networks.add(network);
            select(network);
            network.session().connect();
        });
    }

    private void select(Network network) {
        selected = network;
        sidebar.showNetwork(network);
        if (network == null) {
            chat.showEmpty();
        } else {
            chat.showBuffer(network.status(), "Status", statusTopic(network));
            chat.focusInput();
        }
        rail.setNetworks(networks, selected);
    }

    private void remove(Network network) {
        network.session().disconnect(App.nameWithVersion());
        networks.remove(network);
        if (network == selected) {
            select(networks.isEmpty() ? null : networks.getFirst());
        } else {
            rail.setNetworks(networks, selected);
        }
    }

    private void onNetworkChanged(Network network) {
        rail.repaint();
        if (network == selected) {
            sidebar.refresh();
            chat.setTopic(statusTopic(network));
        }
    }

    private static String statusTopic(Network network) {
        return network.session().config().server().describe() + " · " + network.session().state().label();
    }

    /** Says goodbye to every network, gives the QUIT messages a moment to go out, then exits. */
    private void quit() {
        boolean anyActive = false;
        for (Network network : networks) {
            if (network.session().state().isActive()) {
                anyActive = true;
            }
            network.session().disconnect(App.nameWithVersion());
        }
        setVisible(false);
        if (!anyActive) {
            exit();
            return;
        }
        Timer timer = new Timer(QUIT_DELAY_MS, e -> exit());
        timer.setRepeats(false);
        timer.start();
    }

    private void exit() {
        dispose();
        System.exit(0);
    }

    private static List<Image> loadIcons() {
        return List.of(16, 48).stream()
                .map(size -> new ImageIcon(MainWindow.class.getResource(
                        "/com/wisteso/wirc/icons/wirc-" + size + ".png")).getImage())
                .toList();
    }

    private final class RailActions implements ServerRail.Actions {
        @Override
        public void select(Network network) {
            MainWindow.this.select(network);
        }

        @Override
        public void addNetwork() {
            MainWindow.this.addNetwork();
        }

        @Override
        public void connect(Network network) {
            network.session().connect();
        }

        @Override
        public void disconnect(Network network) {
            network.session().disconnect(App.nameWithVersion());
        }

        @Override
        public void remove(Network network) {
            MainWindow.this.remove(network);
        }
    }
}
