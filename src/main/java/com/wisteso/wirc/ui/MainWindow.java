package com.wisteso.wirc.ui;

import com.wisteso.wirc.command.CommandDispatcher;
import com.wisteso.wirc.core.ClientInfo;
import com.wisteso.wirc.core.EventRouter;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Member;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.chat.ChatPanel;
import com.wisteso.wirc.ui.dialogs.AddNetworkDialog;
import com.wisteso.wirc.ui.sidebars.ChannelSidebar;
import com.wisteso.wirc.ui.sidebars.ServerRail;
import com.wisteso.wirc.ui.sidebars.UserListPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    /** The buffer last shown for each network, so switching back returns to it. */
    private final Map<Network, Buffer> lastBuffer = new HashMap<>();
    private final CommandDispatcher commands = new CommandDispatcher(ClientInfo.nameWithVersion());
    private final ServerRail rail = new ServerRail(new RailActions());
    private final ChannelSidebar sidebar = new ChannelSidebar(new SidebarActions());
    private final ChatPanel chat = new ChatPanel();
    private final UserListPanel users = new UserListPanel();
    private Network network;
    private Buffer buffer;

    public MainWindow() {
        super(ClientInfo.NAME);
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
            if (network != null) {
                commands.dispatch(network, buffer, text);
            }
        });
        chat.setCompletionSource(this::completionNicks);
        users.setOnOpenQuery(this::openQuery);
        users.setOnWhois(nick -> {
            if (network != null) {
                network.session().send(IrcMessage.of("WHOIS", nick));
            }
        });
        users.showChannel(null, null);

        setMinimumSize(new Dimension(900, 520));
        setSize(1280, 800);
        setLocationRelativeTo(null);
    }

    // ---- networks ----

    private void addNetwork() {
        AddNetworkDialog.show(this).ifPresent(result -> {
            Network added = EventRouter.newNetwork(result.name(), result.config(), SwingUtilities::invokeLater);
            added.addChangeListener(() -> onNetworkChanged(added));
            networks.add(added);
            show(added, added.status());
            added.session().connect();
        });
    }

    private void removeNetwork(Network removed) {
        removed.session().disconnect(ClientInfo.nameWithVersion());
        networks.remove(removed);
        lastBuffer.remove(removed);
        if (removed == network) {
            if (networks.isEmpty()) {
                show(null, null);
            } else {
                showNetwork(networks.getFirst());
            }
        } else {
            rail.setNetworks(networks, network);
        }
    }

    private void showNetwork(Network target) {
        Buffer last = lastBuffer.get(target);
        show(target, last != null && target.contains(last) ? last : target.status());
    }

    // ---- what's on screen ----

    /** Shows a buffer of a network (both null: the "no networks" state). */
    private void show(Network targetNetwork, Buffer targetBuffer) {
        if (buffer != null) {
            buffer.setActive(false);
        }
        network = targetNetwork;
        buffer = targetBuffer;
        if (network == null) {
            sidebar.show(null, null);
            chat.showEmpty();
            users.showChannel(null, null);
        } else {
            lastBuffer.put(network, buffer);
            buffer.setActive(true);
            sidebar.show(network, buffer);
            chat.showBuffer(buffer, headerText(network, buffer));
            users.showChannel(network, buffer instanceof Channel channel ? channel : null);
            chat.focusInput();
        }
        rail.setNetworks(networks, network);
    }

    private void onNetworkChanged(Network changed) {
        rail.repaint();
        Buffer requested = changed.takeSelectRequest();
        if (requested != null && changed.contains(requested)) {
            show(changed, requested);
            return;
        }
        if (changed != network) {
            return;
        }
        if (!changed.contains(buffer)) {
            show(changed, changed.status()); // the buffer was closed
            return;
        }
        sidebar.refresh();
        chat.updateHeader(buffer, headerText(changed, buffer));
        users.refresh();
    }

    private static String headerText(Network network, Buffer buffer) {
        return switch (buffer.kind()) {
            case STATUS -> {
                IrcSession session = network.session();
                yield session.config().server().describe() + " · " + session.state().label();
            }
            case CHANNEL -> ((Channel) buffer).topic();
            case QUERY -> "Direct message";
        };
    }

    private List<String> completionNicks() {
        if (buffer instanceof Channel channel) {
            return channel.members().stream().map(Member::nick).toList();
        }
        if (buffer != null && buffer.kind() == Buffer.Kind.QUERY) {
            return List.of(buffer.name());
        }
        return List.of();
    }

    private void openQuery(String nick) {
        if (network != null) {
            show(network, network.queryOrCreate(nick));
        }
    }

    private void closeBuffer(Buffer closing) {
        if (network != null) {
            commands.dispatch(network, closing, "/close");
        }
    }

    // ---- quitting ----

    /** Says goodbye to every network, gives the QUIT messages a moment to go out, then exits. */
    private void quit() {
        boolean anyActive = false;
        for (Network n : networks) {
            if (n.session().state().isActive()) {
                anyActive = true;
            }
            n.session().disconnect(ClientInfo.nameWithVersion());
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
        public void select(Network target) {
            showNetwork(target);
        }

        @Override
        public void addNetwork() {
            MainWindow.this.addNetwork();
        }

        @Override
        public void connect(Network target) {
            target.session().connect();
        }

        @Override
        public void disconnect(Network target) {
            target.session().disconnect(ClientInfo.nameWithVersion());
        }

        @Override
        public void remove(Network target) {
            removeNetwork(target);
        }
    }

    private final class SidebarActions implements ChannelSidebar.Actions {
        @Override
        public void select(Buffer target) {
            show(network, target);
        }

        @Override
        public void close(Buffer target) {
            closeBuffer(target);
        }
    }
}
