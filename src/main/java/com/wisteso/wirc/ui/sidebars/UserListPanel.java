package com.wisteso.wirc.ui.sidebars;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.irc.protocol.PrefixModes;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Member;
import com.wisteso.wirc.model.Network;
import com.wisteso.wirc.ui.components.HeaderBar;
import com.wisteso.wirc.ui.components.Surface;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

/**
 * The right-hand column: who's in the current channel, grouped by their highest rank
 * (Ops, Voiced, Members, …). Away users are dimmed. Double-click someone to message them.
 */
public class UserListPanel extends Surface {

    static final int WIDTH = 220;

    /** A row in the list: a group header or a member. */
    private sealed interface Entry {
    }

    private record Header(String label, int count) implements Entry {
    }

    private record MemberEntry(Member member) implements Entry {
    }

    private final DefaultListModel<Entry> model = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(model);
    private final JLabel title = new JLabel();
    private Network network;
    private Channel channel;
    private Consumer<String> onOpenQuery = nick -> { };
    private Consumer<String> onWhois = nick -> { };

    public UserListPanel() {
        super(new BorderLayout(), Palette::sidebar);
        HeaderBar header = new HeaderBar(Palette::sidebar);
        title.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $wirc.text.muted");
        header.add(title, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        list.setCellRenderer(new Renderer());
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setBackground(Palette.sidebar());
        list.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                String nick = nickAt(e);
                if (nick != null && SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 2) {
                    onOpenQuery.accept(nick);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowMenu(e);
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
    }

    public void setOnOpenQuery(Consumer<String> onOpenQuery) {
        this.onOpenQuery = onOpenQuery;
    }

    public void setOnWhois(Consumer<String> onWhois) {
        this.onWhois = onWhois;
    }

    /** Shows the members of a channel; the panel hides itself for anything else. */
    public void showChannel(Network network, Channel channel) {
        this.network = network;
        this.channel = channel;
        setVisible(channel != null);
        refresh();
    }

    public void refresh() {
        model.clear();
        if (channel == null) {
            return;
        }
        List<Member> members = channel.members();
        title.setText(members.size() == 1 ? "1 member" : members.size() + " members");

        PrefixModes prefixModes = network.session().isupport().prefix();
        Comparator<Member> byNick = Comparator.comparing(m -> network.fold(m.nick()));
        members.sort(Comparator.<Member>comparingInt(m -> rank(m, prefixModes)).thenComparing(byNick));
        Map<String, List<Member>> groups = new LinkedHashMap<>();
        for (Member member : members) {
            groups.computeIfAbsent(groupLabel(member.highestPrefix(), prefixModes), k -> new ArrayList<>()).add(member);
        }
        List<Entry> entries = new ArrayList<>(members.size() + groups.size());
        groups.forEach((label, group) -> {
            entries.add(new Header(label, group.size()));
            group.forEach(m -> entries.add(new MemberEntry(m)));
        });
        model.addAll(entries);
    }

    private static int rank(Member member, PrefixModes prefixModes) {
        int rank = prefixModes.rankOfSymbol(member.highestPrefix());
        return rank < 0 ? Integer.MAX_VALUE : rank;
    }

    /** "Ops" for '@', "Voiced" for '+', and so on, based on the mode letter behind the symbol. */
    static String groupLabel(char symbol, PrefixModes prefixModes) {
        int rank = prefixModes.rankOfSymbol(symbol);
        if (rank < 0) {
            return "Members";
        }
        char mode = prefixModes.modes().charAt(rank);
        return switch (mode) {
            case 'q' -> "Owners";
            case 'a' -> "Admins";
            case 'o' -> "Ops";
            case 'h' -> "Half-ops";
            case 'v' -> "Voiced";
            default -> "Mode +" + mode;
        };
    }

    private String nickAt(MouseEvent e) {
        int index = list.locationToIndex(e.getPoint());
        if (index < 0 || !list.getCellBounds(index, index).contains(e.getPoint())) {
            return null;
        }
        return model.get(index) instanceof MemberEntry entry ? entry.member().nick() : null;
    }

    private void maybeShowMenu(MouseEvent e) {
        String nick = e.isPopupTrigger() ? nickAt(e) : null;
        if (nick == null) {
            return;
        }
        list.setSelectedIndex(list.locationToIndex(e.getPoint()));
        JMenuItem message = new JMenuItem("Message");
        message.addActionListener(a -> onOpenQuery.accept(nick));
        JMenuItem whois = new JMenuItem("Who is this?");
        whois.addActionListener(a -> onWhois.accept(nick));
        JPopupMenu menu = new JPopupMenu();
        menu.add(message);
        menu.add(whois);
        menu.show(list, e.getX(), e.getY());
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, super.getPreferredSize().height);
    }

    private static final class Renderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean selected, boolean focused) {
            super.getListCellRendererComponent(list, value, index, selected && value instanceof MemberEntry, false);
            switch (value) {
                case Header h -> {
                    setText(h.label().toUpperCase(Locale.ROOT) + " — " + h.count());
                    setFont(list.getFont().deriveFont(java.awt.Font.BOLD, list.getFont().getSize2D() - 2f));
                    setForeground(Palette.textFaint());
                    setBorder(BorderFactory.createEmptyBorder(index == 0 ? 8 : 18, 8, 4, 8));
                }
                case MemberEntry m -> {
                    setText(m.member().nick());
                    setFont(list.getFont());
                    if (!selected) {
                        setForeground(m.member().isAway() ? Palette.textFaint() : Palette.text());
                    }
                    setToolTipText(m.member().isAway() ? "Away" : null);
                    setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                }
                default -> {
                }
            }
            if (!(selected && value instanceof MemberEntry)) {
                setBackground(Palette.sidebar());
            }
            return this;
        }
    }
}
