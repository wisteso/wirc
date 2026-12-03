package com.wisteso.wirc.ui;

import com.wisteso.wirc.command.CommandDispatcher;
import com.wisteso.wirc.config.NetworkSettings;
import com.wisteso.wirc.config.NetworkStore;
import com.wisteso.wirc.core.ClientInfo;
import com.wisteso.wirc.core.EventRouter;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionState;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Member;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.chat.ChatPanel;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.ui.dialogs.NetworkDialog;
import com.wisteso.wirc.ui.dialogs.PromptDialog;
import com.wisteso.wirc.ui.sidebars.ChannelSidebar;
import com.wisteso.wirc.ui.sidebars.ServerRail;
import com.wisteso.wirc.ui.sidebars.UserListPanel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Image;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The single wIRC window:
 * <pre>
 *   server rail | channel sidebar | chat | user list
 * </pre>
 * It owns the list of networks, keeps {@code networks.json} in step with it, and decides what each
 * column shows.
 */
public class MainWindow extends JFrame {

    /** How long to wait for QUIT messages to go out when the window closes. */
    private static final int QUIT_DELAY_MS = 800;

    private final NetworkStore store;
    private final List<Network> networks = new ArrayList<>();
    /** Each network's saved settings; pinned channels are kept in step with the model. */
    private final Map<Network, NetworkSettings> settings = new HashMap<>();
    /** The buffer last shown for each network, so switching back returns to it. */
    private final Map<Network, Buffer> lastBuffer = new HashMap<>();
    private final CommandDispatcher commands = new CommandDispatcher(ClientInfo.nameWithVersion());
    private final ServerRail rail = new ServerRail(new RailActions());
    private final ChannelSidebar sidebar = new ChannelSidebar(new SidebarActions());
    private final ChatPanel chat = new ChatPanel();
    private final UserListPanel users = new UserListPanel();
    private Network network;
    private Buffer buffer;

    /**
     * @param saved the networks from {@code networks.json}; those set to connect on startup connect now
     */
    public MainWindow(NetworkStore store, List<NetworkSettings> saved) {
        super(ClientInfo.NAME);
        this.store = store;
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

        for (NetworkSettings s : saved) {
            Network added = open(s);
            if (added != null && s.connectOnStartup()) {
                added.session().connect();
            }
        }
        if (!networks.isEmpty()) {
            showNetwork(networks.getFirst());
        }
    }

    // ---- networks ----

    /** Creates the network for saved settings and adds it to the rail; null if the settings are unusable. */
    private Network open(NetworkSettings s) {
        Network added;
        try {
            added = EventRouter.newNetwork(s.name(), s.toSessionConfig(), SwingUtilities::invokeLater);
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(this, "A saved network couldn't be opened (" + e.getMessage() + ").",
                    ClientInfo.NAME, JOptionPane.WARNING_MESSAGE);
            return null;
        }
        settings.put(added, s);
        applyPinned(added, s.channels());
        added.addChangeListener(() -> onNetworkChanged(added));
        networks.add(added);
        return added;
    }

    private void addNetwork() {
        NetworkDialog.show(this, null).ifPresent(s -> {
            Network added = open(s);
            if (added != null) {
                save();
                show(added, added.status());
                added.session().connect();
            }
        });
    }

    private void editNetwork(Network target) {
        NetworkSettings before = settings.get(target);
        NetworkDialog.show(this, before).ifPresent(after -> {
            settings.put(target, after);
            target.setCustomName(after.name());
            target.session().setConfig(after.toSessionConfig());
            applyPinned(target, after.channels());
            save();
            if (target.session().state().isActive() && !sameConnection(before, after)) {
                target.status().add(Line.system(LineKind.INFO,
                        "Saved. The new server and login settings are used from the next time you connect."));
            }
            if (target == network) {
                show(network, buffer);
            }
        });
    }

    private static boolean sameConnection(NetworkSettings a, NetworkSettings b) {
        return a.toSessionConfig().equals(b.toSessionConfig());
    }

    private void removeNetwork(Network removed) {
        int answer = JOptionPane.showConfirmDialog(this,
                "Remove " + removed.name() + "? Its saved settings, including passwords, are deleted.",
                "Remove network", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }
        removed.session().disconnect(ClientInfo.nameWithVersion());
        networks.remove(removed);
        settings.remove(removed);
        lastBuffer.remove(removed);
        save();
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

    // ---- saving ----

    /** Writes networks.json: every network in rail order, with its pinned channels as the model has them. */
    private void save() {
        List<NetworkSettings> all = networks.stream()
                .map(n -> settings.get(n).withChannels(n.pinnedChannels()))
                .toList();
        try {
            store.save(all);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Couldn't save " + store.file() + ": " + e.getMessage(),
                    ClientInfo.NAME, JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Pins exactly these channels: new ones are added (and joined if connected), dropped ones unpinned. */
    private static void applyPinned(Network target, List<String> names) {
        Set<String> wanted = new HashSet<>();
        names.forEach(name -> wanted.add(target.fold(name)));
        for (Channel channel : target.channels()) {
            if (channel.isPinned() && !wanted.contains(target.fold(channel.name()))) {
                setPinned(target, channel, false);
            }
        }
        for (String name : names) {
            Channel channel = target.channelOrCreate(name);
            if (!channel.isPinned()) {
                setPinned(target, channel, true);
            }
        }
    }

    private static void setPinned(Network target, Channel channel, boolean pinned) {
        channel.setPinned(pinned);
        if (pinned && !channel.isJoined() && target.session().state() == SessionState.CONNECTED) {
            target.session().sendQuietly(IrcMessage.of("JOIN", channel.name()));
        } else if (!pinned && !channel.isJoined()) {
            target.remove(channel); // only the pin kept it in the list
        }
    }

    private void saveIfPinsChanged(Network changed) {
        NetworkSettings saved = settings.get(changed);
        if (saved != null && !saved.channels().equals(changed.pinnedChannels())) {
            settings.put(changed, saved.withChannels(changed.pinnedChannels()));
            save();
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
        saveIfPinsChanged(changed);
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

    private void joinChannelPrompt() {
        if (network == null) {
            return;
        }
        PromptDialog.ask(this, "Join a channel", "Which channel on " + network.name() + "?", "#channel", "Join",
                text -> text.contains(" ") || text.contains(",") ? "Enter one channel name, without spaces." : null)
                .ifPresent(name -> commands.dispatch(network, buffer, "/join " + name));
    }

    private void newMessagePrompt() {
        if (network == null) {
            return;
        }
        PromptDialog.ask(this, "New message", "Who do you want to message on " + network.name() + "?", "nickname",
                "Open", text -> text.contains(" ") ? "Nicknames can't contain spaces."
                        : network.isChannelName(text) ? "That's a channel. Use the + next to Channels to join it." : null)
                .ifPresent(this::openQuery);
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
        public void edit(Network target) {
            editNetwork(target);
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
            if (target instanceof Channel channel && channel.isPinned() && !channel.isJoined()
                    && network.session().state() == SessionState.CONNECTED) {
                join(channel); // clicking a dimmed pinned channel joins it
            }
        }

        @Override
        public void close(Buffer target) {
            closeBuffer(target);
        }

        @Override
        public void join(Channel channel) {
            commands.dispatch(network, channel, "/join " + channel.name());
        }

        @Override
        public void setPinned(Channel channel, boolean pinned) {
            MainWindow.setPinned(network, channel, pinned);
        }

        @Override
        public void joinChannel() {
            joinChannelPrompt();
        }

        @Override
        public void newMessage() {
            newMessagePrompt();
        }
    }
}
