package com.wisteso.wirc.ui.chat;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.ui.components.ChannelName;
import com.wisteso.wirc.ui.components.HeaderBar;
import com.wisteso.wirc.ui.components.Surface;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.GridBagLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.ScrollPaneConstants;

/** The middle column: header with the buffer's name and topic, the messages, and the input field. */
public class ChatPanel extends Surface {

    private static final String EMPTY = "empty";
    private static final String BUFFER = "buffer";
    private static final int HISTORY_SIZE = 100;

    private final JLabel glyph = new JLabel();
    private final JLabel title = new JLabel();
    private final JLabel topic = new JLabel();
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final MessageView messages = new MessageView();
    private final JTextField input = new JTextField();
    private final TypingIndicator typing = new TypingIndicator();
    private final List<String> history = new ArrayList<>();
    private int historyIndex;
    private final NickCompletion completion = new NickCompletion();
    private Runnable onAddNetwork = () -> { };
    private Consumer<String> onInput = text -> { };
    private BiConsumer<Buffer, String> onTyping = (buffer, state) -> { };
    private final TypingNotifier notifier = new TypingNotifier((buffer, state) -> onTyping.accept(buffer, state.value()));

    public ChatPanel() {
        super(new BorderLayout(), Palette::chat);

        HeaderBar header = new HeaderBar(Palette::chat);
        glyph.putClientProperty(FlatClientProperties.STYLE, "font: +5; foreground: $wirc.text.faint");
        title.putClientProperty(FlatClientProperties.STYLE, "font: bold; foreground: $wirc.text.bright");
        topic.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $wirc.text.muted");
        JPanel titleBox = new JPanel();
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.X_AXIS)); // keeps the labels vertically centred
        titleBox.setOpaque(false);
        titleBox.add(glyph);
        titleBox.add(Box.createHorizontalStrut(6));
        titleBox.add(title);
        titleBox.add(Box.createHorizontalStrut(10));
        header.add(titleBox, BorderLayout.WEST);
        header.add(topic, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(messages, ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(Palette.chat());
        messages.setOnTypeAhead(c -> {
            if (input.isEnabled()) {
                input.requestFocusInWindow();
                input.replaceSelection(String.valueOf(c));
            }
        });

        center.setOpaque(false);
        center.add(createEmptyState(), EMPTY);
        center.add(scroll, BUFFER);
        add(center, BorderLayout.CENTER);
        add(createInputBar(), BorderLayout.SOUTH);
        showEmpty();

        Timer pauses = new Timer(1000, e -> notifier.tick(Instant.now()));
        pauses.start();
    }

    /**
     * Called when others should be told we're typing in a buffer: "active", "paused" or "done".
     * It's up to the receiver whether (and how) to send it.
     */
    public void setOnTyping(BiConsumer<Buffer, String> onTyping) {
        this.onTyping = onTyping;
    }

    /** Whether "kestrel is typing…" shows under the input box. */
    public void setShowTyping(boolean show) {
        typing.setShown(show);
    }

    public void setTimeFormat(boolean clock24h, boolean timeOnEveryMessage) {
        messages.setTimeFormat(clock24h, timeOnEveryMessage);
    }

    public void setOnAddNetwork(Runnable action) {
        this.onAddNetwork = action;
    }

    /** Called with each line the user submits. */
    public void setOnInput(Consumer<String> onInput) {
        this.onInput = onInput;
    }

    /** Where Tab completion gets its nicks from. */
    public void setCompletionSource(Supplier<List<String>> nicks) {
        completion.source = nicks;
    }

    public void showEmpty() {
        messages.setBuffer(null);
        typing.setBuffer(null);
        notifier.setBuffer(null);
        glyph.setText("");
        title.setText("");
        topic.setText("");
        input.setEnabled(false);
        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Add a network to start chatting");
        cards.show(center, EMPTY);
    }

    /**
     * @param topicText what to show next to the name: a channel's topic, the server for Status, …
     */
    public void showBuffer(Buffer buffer, String topicText) {
        messages.setBuffer(buffer);
        typing.setBuffer(buffer);
        notifier.setBuffer(buffer);
        updateHeader(buffer, topicText);
        input.setEnabled(true);
        cards.show(center, BUFFER);
    }

    /** Updates the name and topic after a change, without reloading the messages. */
    public void updateHeader(Buffer buffer, String topicText) {
        String name = buffer.name();
        switch (buffer.kind()) {
            case STATUS -> {
                glyph.setText("");
                title.setText(name);
                input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Type a /command, e.g. /join #channel");
            }
            case CHANNEL -> {
                ChannelName split = ChannelName.split(name);
                glyph.setText(split.prefix());
                title.setText(split.rest());
                input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Message " + name);
            }
            case QUERY -> {
                glyph.setText("@");
                title.setText(name);
                input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Message @" + name);
            }
        }
        topic.setText(topicText);
        topic.setToolTipText(topicText.isEmpty() ? null : topicText);
        input.repaint();
    }

    public void focusInput() {
        input.requestFocusInWindow();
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

        for (JComponent c : new JComponent[] {icon, heading, body, add}) {
            c.setAlignmentX(Component.CENTER_ALIGNMENT);
        }
        box.add(icon);
        box.add(Box.createVerticalStrut(16));
        box.add(heading);
        box.add(Box.createVerticalStrut(6));
        box.add(body);
        box.add(Box.createVerticalStrut(20));
        box.add(add);

        JPanel centered = new JPanel(new GridBagLayout());
        centered.setOpaque(false);
        centered.add(box);
        return centered;
    }

    private JPanel createInputBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(4, 16, 0, 16)); // the typing line fills the gap below

        input.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.input.background; arc: 10; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0;"
                        + "margin: 10,14,10,14; placeholderForeground: $wirc.text.faint");
        input.setFocusTraversalKeysEnabled(false); // Tab completes nicks
        input.addActionListener(e -> submit());
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                notifier.textChanged(input.getText(), Instant.now());
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                notifier.textChanged(input.getText(), Instant.now());
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // attribute changes only
            }
        });
        input.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_TAB -> {
                        completion.complete(input);
                        e.consume();
                        return;
                    }
                    case KeyEvent.VK_UP -> {
                        browseHistory(-1);
                        e.consume();
                    }
                    case KeyEvent.VK_DOWN -> {
                        browseHistory(1);
                        e.consume();
                    }
                    default -> {
                    }
                }
                if (e.getKeyCode() != KeyEvent.VK_SHIFT) {
                    completion.reset();
                }
            }
        });
        bar.add(input, BorderLayout.CENTER);
        bar.add(typing, BorderLayout.SOUTH);
        return bar;
    }

    private void submit() {
        String text = input.getText();
        if (text.isBlank()) {
            return;
        }
        history.add(text);
        if (history.size() > HISTORY_SIZE) {
            history.removeFirst();
        }
        historyIndex = history.size();
        notifier.submitted(); // the message itself tells others we stopped typing
        input.setText("");
        onInput.accept(text);
    }

    private void browseHistory(int step) {
        if (history.isEmpty()) {
            return;
        }
        historyIndex = Math.clamp(historyIndex + step, 0, history.size());
        input.setText(historyIndex == history.size() ? "" : history.get(historyIndex));
    }

    /**
     * Tab completion: completes the word before the caret to a matching nick; pressing Tab again
     * cycles through the other matches. At the start of the line it adds ": " like most clients.
     */
    static final class NickCompletion {
        Supplier<List<String>> source = List::of;
        private List<String> matches;
        private int index;
        private int wordStart;
        private int wordEnd;

        void complete(JTextField field) {
            String text = field.getText();
            if (matches == null) {
                int caret = field.getCaretPosition();
                int start = caret;
                while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
                    start--;
                }
                String prefix = text.substring(start, caret).toLowerCase(Locale.ROOT);
                if (prefix.isEmpty()) {
                    return;
                }
                matches = source.get().stream()
                        .filter(nick -> nick.toLowerCase(Locale.ROOT).startsWith(prefix))
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
                if (matches.isEmpty()) {
                    matches = null;
                    return;
                }
                index = 0;
                wordStart = start;
                wordEnd = caret;
            } else {
                index = (index + 1) % matches.size();
            }
            String completed = matches.get(index) + (wordStart == 0 ? ": " : " ");
            String newText = text.substring(0, wordStart) + completed + text.substring(wordEnd);
            field.setText(newText);
            wordEnd = wordStart + completed.length();
            field.setCaretPosition(wordEnd);
        }

        void reset() {
            matches = null;
        }
    }
}
