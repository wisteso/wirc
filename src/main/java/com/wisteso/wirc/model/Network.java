package com.wisteso.wirc.model;

import com.wisteso.wirc.irc.session.IrcSession;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/**
 * A network the user added: its IRC session, the Status buffer, and its channels and direct messages.
 * Only used on the UI thread; {@code core.EventRouter} keeps it up to date from the session's events.
 */
public final class Network {

    private String customName;
    private final IrcSession session;
    private final Executor uiExecutor;
    private final Buffer status;
    private final List<Buffer> buffers = new ArrayList<>();
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private final Set<String> expectedJoins = new HashSet<>();
    private Buffer selectRequest;
    private boolean changePending;
    private BufferWatcher watcher;

    /**
     * @param customName the name the user gave this network, or null to use the name the server
     *                   announces (ISUPPORT NETWORK), falling back to one made from the host
     */
    public Network(String customName, IrcSession session, Executor uiExecutor) {
        this.customName = customName == null || customName.isBlank() ? null : customName.strip();
        this.session = session;
        this.uiExecutor = uiExecutor;
        this.status = new Buffer(Buffer.Kind.STATUS, "Status", this::changed);
    }

    /** Changes the user-chosen name; null or blank means "use the name the server announces". */
    public void setCustomName(String name) {
        this.customName = name == null || name.isBlank() ? null : name.strip();
        changed();
    }

    /** Names of the pinned channels, in list order. */
    public List<String> pinnedChannels() {
        return channels().stream().filter(Channel::isPinned).map(Channel::name).toList();
    }

    public String name() {
        if (customName != null) {
            return customName;
        }
        String announced = session.isupport().network();
        return announced != null ? announced : nameFromHost(session.config().server().host());
    }

    /** "irc.libera.chat" becomes "Libera", "irc.oftc.net" becomes "Oftc". */
    static String nameFromHost(String host) {
        String[] labels = host.toLowerCase(Locale.ROOT).split("\\.");
        String pick = labels[0];
        if (labels.length > 1 && (pick.equals("irc") || pick.equals("chat") || pick.equals("www"))) {
            pick = labels[1];
        }
        return pick.isEmpty() ? host : Character.toUpperCase(pick.charAt(0)) + pick.substring(1);
    }

    public IrcSession session() {
        return session;
    }

    public Buffer status() {
        return status;
    }

    /** Case-folds a nick or channel name the way this server does. */
    public String fold(String name) {
        return session.isupport().caseMapping().toLower(name);
    }

    public boolean isChannelName(String target) {
        return session.isupport().isChannel(target);
    }

    // ---- buffers ----

    /** Channels, sorted by name. */
    public List<Channel> channels() {
        return buffers.stream()
                .filter(Channel.class::isInstance)
                .map(Channel.class::cast)
                .sorted(Comparator.comparing(c -> fold(c.name())))
                .toList();
    }

    /** Direct messages, sorted by nick. */
    public List<Buffer> queries() {
        return buffers.stream()
                .filter(b -> b.kind() == Buffer.Kind.QUERY)
                .sorted(Comparator.comparing(b -> fold(b.name())))
                .toList();
    }

    public Channel channel(String name) {
        String folded = fold(name);
        for (Buffer b : buffers) {
            if (b instanceof Channel c && fold(c.name()).equals(folded)) {
                return c;
            }
        }
        return null;
    }

    public Channel channelOrCreate(String name) {
        Channel channel = channel(name);
        if (channel == null) {
            channel = new Channel(name, this::changed, this::fold);
            opened(channel);
        }
        return channel;
    }

    /**
     * Something told about channels and direct messages as they open and as lines arrive in them
     * (chat logging). Not told about Status.
     */
    public interface BufferWatcher {
        /** Before anything is added to it: the moment to load backlog. */
        void opened(Network network, Buffer buffer);

        void lineAdded(Network network, Buffer buffer, Line line);
    }

    public void setBufferWatcher(BufferWatcher watcher) {
        this.watcher = watcher;
    }

    private void opened(Buffer buffer) {
        if (watcher != null) {
            watcher.opened(this, buffer);
        }
        buffer.addListener(line -> {
            if (watcher != null) {
                watcher.lineAdded(this, buffer, line);
            }
        });
        buffers.add(buffer);
        changed();
    }

    public Buffer query(String nick) {
        String folded = fold(nick);
        for (Buffer b : buffers) {
            if (b.kind() == Buffer.Kind.QUERY && fold(b.name()).equals(folded)) {
                return b;
            }
        }
        return null;
    }

    public Buffer queryOrCreate(String nick) {
        Buffer query = query(nick);
        if (query == null) {
            query = new Buffer(Buffer.Kind.QUERY, nick, this::changed);
            opened(query);
        }
        return query;
    }

    /** The channel or direct message with this name, or null. */
    public Buffer find(String name) {
        Channel channel = channel(name);
        return channel != null ? channel : query(name);
    }

    public boolean contains(Buffer buffer) {
        return buffer == status || buffers.contains(buffer);
    }

    public void remove(Buffer buffer) {
        if (buffers.remove(buffer)) {
            changed();
        }
    }

    /** Mentions waiting in all of this network's buffers. */
    public int mentions() {
        int total = status.mentions();
        for (Buffer b : buffers) {
            total += b.mentions();
        }
        return total;
    }

    public boolean hasUnread() {
        return status.isUnread() || buffers.stream().anyMatch(Buffer::isUnread);
    }

    // ---- requests from commands to the UI ----

    /** Remembers that the user asked to join these channels (comma-separated), so the UI shows them once joined. */
    public void expectJoin(String channels) {
        for (String channel : channels.split(",")) {
            if (!channel.isBlank()) {
                expectedJoins.add(fold(channel.strip()));
            }
        }
    }

    public boolean takeExpectedJoin(String channel) {
        return expectedJoins.remove(fold(channel));
    }

    /** Asks the UI to show this buffer. */
    public void requestSelect(Buffer buffer) {
        selectRequest = buffer;
        changed();
    }

    /** The buffer the UI was asked to show, if any; clears the request. */
    public Buffer takeSelectRequest() {
        Buffer request = selectRequest;
        selectRequest = null;
        return request;
    }

    // ---- change notification ----

    /** Called when anything the UI shows about this network changes. */
    public void addChangeListener(Runnable listener) {
        changeListeners.add(listener);
    }

    /** Notifies listeners once per batch of changes (events often come in bursts, e.g. NAMES). */
    public void changed() {
        if (changePending) {
            return;
        }
        changePending = true;
        uiExecutor.execute(() -> {
            changePending = false;
            changeListeners.forEach(Runnable::run);
        });
    }
}
