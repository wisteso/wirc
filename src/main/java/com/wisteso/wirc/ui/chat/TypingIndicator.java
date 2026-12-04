package com.wisteso.wirc.ui.chat;

import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * The line under the input box: three pulsing dots and "kestrel is typing…", Discord-style. It
 * checks the buffer a few times a second, which also makes notifications lapse on time.
 */
final class TypingIndicator extends JComponent {

    /** A run of text, bold for nicks. */
    record Segment(String text, boolean bold) {
    }

    private static final int HEIGHT = 20;
    private static final int DOT = 4;
    private static final int DOT_GAP = 3;

    private final Timer timer = new Timer(150, e -> tick());
    private Buffer buffer;
    private boolean shown = true;
    private List<Segment> segments = List.of();
    private int phase;

    TypingIndicator() {
        setOpaque(false);
    }

    /** The buffer to watch, or null for none. */
    void setBuffer(Buffer buffer) {
        this.buffer = buffer;
        if (buffer == null) {
            timer.stop();
        } else {
            timer.start();
        }
        tick();
    }

    /** Off: the line stays empty (the space it takes is kept, so nothing moves). */
    void setShown(boolean shown) {
        this.shown = shown;
        tick();
    }

    private void tick() {
        List<Segment> now = buffer == null || !shown ? List.of() : describe(buffer.typingNicks(Instant.now()));
        boolean changed = !now.equals(segments);
        segments = now;
        if (!segments.isEmpty()) {
            phase = (phase + 1) % 8;
            repaint();
        } else if (changed) {
            repaint();
        }
    }

    /** "kestrel is typing…", "kestrel and fen are typing…", "a, b and c are typing…", "Several people…". */
    static List<Segment> describe(List<String> nicks) {
        List<Segment> out = new ArrayList<>();
        switch (nicks.size()) {
            case 0 -> {
                return List.of();
            }
            case 1 -> {
                out.add(new Segment(nicks.getFirst(), true));
                out.add(new Segment(" is typing…", false));
            }
            case 2, 3 -> {
                for (int i = 0; i < nicks.size(); i++) {
                    if (i > 0) {
                        out.add(new Segment(i == nicks.size() - 1 ? " and " : ", ", false));
                    }
                    out.add(new Segment(nicks.get(i), true));
                }
                out.add(new Segment(" are typing…", false));
            }
            default -> out.add(new Segment("Several people are typing…", false));
        }
        return out;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(100, HEIGHT);
    }

    @Override
    protected void paintComponent(Graphics g) {
        if (segments.isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            Font plain = getFont().deriveFont(getFont().getSize2D() - 2f);
            Font bold = plain.deriveFont(Font.BOLD);
            FontMetrics fm = g2.getFontMetrics(plain);
            int baseline = (HEIGHT - fm.getHeight()) / 2 + fm.getAscent();

            // Three dots, the brightest one moving left to right.
            Color muted = Palette.textMuted();
            int x = 4;
            int dotY = baseline - fm.getAscent() / 2 - DOT / 2 + 1;
            for (int i = 0; i < 3; i++) {
                int alpha = phase / 2 % 4 == i ? 255 : 110;
                g2.setColor(new Color(muted.getRed(), muted.getGreen(), muted.getBlue(), alpha));
                g2.fillOval(x, dotY, DOT, DOT);
                x += DOT + DOT_GAP;
            }
            x += 6;

            for (Segment segment : segments) {
                g2.setFont(segment.bold() ? bold : plain);
                g2.setColor(segment.bold() ? Palette.text() : muted);
                g2.drawString(segment.text(), x, baseline);
                x += g2.getFontMetrics().stringWidth(segment.text());
            }
        } finally {
            g2.dispose();
        }
    }
}
