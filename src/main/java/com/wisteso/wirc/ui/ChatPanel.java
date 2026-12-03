package com.wisteso.wirc.ui;

import com.formdev.flatlaf.FlatClientProperties;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.ui.components.HeaderBar;
import com.wisteso.wirc.ui.components.Surface;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.GridBagLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** The middle column: buffer header with topic, the buffer itself, and the input field. */
public class ChatPanel extends Surface {

    private static final String EMPTY = "empty";
    private static final String BUFFER = "buffer";
    private static final int HISTORY_SIZE = 100;

    private final JLabel title = new JLabel();
    private final JLabel topic = new JLabel();
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final PlainBufferView bufferView = new PlainBufferView();
    private final JTextField input = new JTextField();
    private final List<String> history = new ArrayList<>();
    private int historyIndex;
    private Runnable onAddNetwork = () -> { };
    private Consumer<String> onInput = text -> { };

    public ChatPanel() {
        super(new BorderLayout(), Palette::chat);

        HeaderBar header = new HeaderBar(Palette::chat);
        title.putClientProperty(FlatClientProperties.STYLE, "font: bold; foreground: $wirc.text.bright");
        topic.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $wirc.text.muted");
        header.add(title, BorderLayout.WEST);
        header.add(topic, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        center.setOpaque(false);
        center.add(createEmptyState(), EMPTY);
        center.add(bufferView, BUFFER);
        add(center, BorderLayout.CENTER);
        add(createInputBar(), BorderLayout.SOUTH);
        showEmpty();
    }

    public void setOnAddNetwork(Runnable action) {
        this.onAddNetwork = action;
    }

    /** Called with each line the user submits. */
    public void setOnInput(Consumer<String> onInput) {
        this.onInput = onInput;
    }

    public void showEmpty() {
        bufferView.setBuffer(null);
        title.setText("");
        topic.setText("");
        input.setEnabled(false);
        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Add a network to start chatting");
        cards.show(center, EMPTY);
    }

    public void showBuffer(Buffer buffer, String titleText, String topicText) {
        bufferView.setBuffer(buffer);
        title.setText(titleText);
        topic.setText(topicText);
        input.setEnabled(true);
        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT,
                buffer.kind() == Buffer.Kind.STATUS ? "Type a /command, e.g. /join #channel" : "Message " + titleText);
        cards.show(center, BUFFER);
    }

    public void setTopic(String topicText) {
        topic.setText(topicText);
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
        bar.setBorder(BorderFactory.createEmptyBorder(4, 16, 20, 16));

        input.putClientProperty(FlatClientProperties.STYLE,
                "background: $wirc.input.background; arc: 10; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0;"
                        + "margin: 10,14,10,14; placeholderForeground: $wirc.text.faint");
        input.addActionListener(e -> submit());
        input.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_UP) {
                    browseHistory(-1);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    browseHistory(1);
                    e.consume();
                }
            }
        });
        bar.add(input, BorderLayout.CENTER);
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
}
