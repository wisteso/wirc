package com.wisteso.wirc.model;

import com.wisteso.wirc.irc.protocol.Numerics;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionConfig;
import com.wisteso.wirc.irc.session.SessionEvent;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/**
 * A network the user added: its name, its IRC session and its buffers. Session events arrive on the
 * thread of {@code uiExecutor}, so the buffers are only touched there.
 */
public final class Network {

    private final String customName;
    private final IrcSession session;
    private final Buffer status = new Buffer(Buffer.Kind.STATUS, "Status");
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();

    /**
     * @param customName the name the user gave this network, or null to use the name the server
     *                   announces (ISUPPORT NETWORK), falling back to one made from the host
     */
    public Network(String customName, SessionConfig config, Executor uiExecutor) {
        this.customName = customName == null || customName.isBlank() ? null : customName.strip();
        this.session = new IrcSession(config, uiExecutor, this::onEvent);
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

    /** Called when the connection state or our nick changes. */
    public void addChangeListener(Runnable listener) {
        changeListeners.add(listener);
    }

    private void onEvent(SessionEvent event) {
        switch (event) {
            case SessionEvent.Info e -> status.add(Line.of(LineKind.INFO, e.text()));
            case SessionEvent.Warning e -> status.add(Line.of(LineKind.WARNING, e.text()));
            case SessionEvent.Received e -> {
                status.add(StatusFormatter.format(e.message()));
                if (e.message().command().equals(Numerics.RPL_ISUPPORT)) {
                    fireChanged(); // may have announced the network's name
                }
            }
            case SessionEvent.Sent e -> status.add(Line.of(LineKind.OUTGOING, "→ " + e.message().toLine()));
            case SessionEvent.StateChanged e -> fireChanged();
            case SessionEvent.Registered e -> fireChanged();
            case SessionEvent.NickChanged e -> fireChanged();
        }
    }

    private void fireChanged() {
        changeListeners.forEach(Runnable::run);
    }
}
