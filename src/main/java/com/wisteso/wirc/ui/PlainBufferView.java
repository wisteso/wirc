package com.wisteso.wirc.ui;

import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.Color;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.Element;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/**
 * Shows a buffer as plain timestamped lines. Interim view for milestone 2: milestone 3 replaces it
 * with a custom-painted MessageView that groups messages Discord-style.
 */
public class PlainBufferView extends JScrollPane {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final int MAX_PARAGRAPHS = 5_000;

    private final JTextPane text = new JTextPane();
    private final Consumer<Line> appender = this::append;
    private Buffer buffer;

    public PlainBufferView() {
        text.setEditable(false);
        text.setBackground(Palette.chat());
        text.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        setViewportView(text);
        setBorder(BorderFactory.createEmptyBorder());
        getViewport().setBackground(Palette.chat());
        getVerticalScrollBar().setUnitIncrement(16);
    }

    public void setBuffer(Buffer newBuffer) {
        if (buffer != null) {
            buffer.removeListener(appender);
        }
        buffer = newBuffer;
        text.setText("");
        if (buffer != null) {
            buffer.lines().forEach(this::insert);
            buffer.addListener(appender);
        }
        scrollToBottom();
    }

    private void append(Line line) {
        JScrollBar bar = getVerticalScrollBar();
        boolean atBottom = bar.getValue() + bar.getVisibleAmount() >= bar.getMaximum() - 8;
        insert(line);
        if (atBottom) {
            scrollToBottom();
        }
    }

    private void insert(Line line) {
        StyledDocument doc = text.getStyledDocument();
        try {
            if (doc.getLength() > 0) {
                doc.insertString(doc.getLength(), "\n", null);
            }
            doc.insertString(doc.getLength(), TIME.format(line.time()) + "  ", style(Palette.textFaint()));
            doc.insertString(doc.getLength(), line.text(), style(colorFor(line)));
            trim(doc);
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void trim(StyledDocument doc) throws BadLocationException {
        Element root = doc.getDefaultRootElement();
        int excess = root.getElementCount() - MAX_PARAGRAPHS;
        if (excess > 0) {
            doc.remove(0, root.getElement(excess - 1).getEndOffset());
        }
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    private static Color colorFor(Line line) {
        return switch (line.kind()) {
            case INFO -> Palette.textMuted();
            case WARNING -> Palette.lineWarning();
            case NOTICE -> Palette.lineNotice();
            case OUTGOING -> Palette.lineOutgoing();
            case SERVER, MESSAGE -> Palette.text();
        };
    }

    private static SimpleAttributeSet style(Color color) {
        SimpleAttributeSet attributes = new SimpleAttributeSet();
        StyleConstants.setForeground(attributes, color);
        return attributes;
    }
}
