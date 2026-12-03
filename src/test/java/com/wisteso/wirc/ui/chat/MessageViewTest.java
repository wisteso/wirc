package com.wisteso.wirc.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.time.Instant;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class MessageViewTest {

    /** Narrowing the window rewraps the text; the view must grow with it and stay scrolled to the bottom. */
    @Test
    void staysSizedAndAtBottomAfterRewrapping() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        MessageView view = new MessageView();
        JScrollPane scroll = new JScrollPane(view);
        JFrame frame = new JFrame();
        frame.setContentPane(scroll);
        frame.addNotify(); // native peer so validate() works, without ever showing the window
        try {
            Buffer buffer = new Buffer(Buffer.Kind.CHANNEL, "#test", () -> { });
            Instant start = Instant.parse("2026-12-03T10:00:00Z");
            for (int i = 0; i < 40; i++) {
                buffer.add(Line.chat(start.plusSeconds(i * 600L), LineKind.MESSAGE, "nick" + (i % 3),
                        "message " + i + " has enough words in it that it wraps once the window gets narrow",
                        false, false));
            }
            view.setBuffer(buffer);

            resizeAndPaint(frame, scroll, 700, 300);
            assertAtBottom(view, scroll);
            resizeAndPaint(frame, scroll, 260, 300); // the same messages now take more lines

            assertEquals(view.getPreferredSize().height, view.getHeight());
            assertAtBottom(view, scroll);

            buffer.add(Line.chat(start.plusSeconds(40 * 600L), LineKind.MESSAGE, "nick0", "new message", false, false));
            frame.validate();
            assertAtBottom(view, scroll); // follows new messages

            scroll.getViewport().setViewPosition(new Point(0, 100)); // the user scrolls up to read
            resizeAndPaint(frame, scroll, 500, 280);
            buffer.add(Line.chat(start.plusSeconds(41 * 600L), LineKind.MESSAGE, "nick1", "another one", false, false));
            frame.validate();
            assertEquals(100, scroll.getViewport().getViewPosition().y, "left where the user scrolled to");
        } finally {
            frame.dispose();
        }
    }

    private static void assertAtBottom(MessageView view, JScrollPane scroll) {
        Rectangle visible = scroll.getViewport().getViewRect();
        assertEquals(view.getHeight(), visible.y + visible.height, "scrolled to the bottom");
    }

    /** Resizes, paints once (which is when the view rewraps), then lets queued layout and scrolling run. */
    private static void resizeAndPaint(JFrame frame, JScrollPane scroll, int width, int height) throws Exception {
        frame.setSize(width, height);
        frame.validate();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        scroll.paint(g);
        g.dispose();
        frame.validate();                           // what the RepaintManager does after a revalidate()
        SwingUtilities.invokeAndWait(() -> { });    // runs any scroll-to-bottom the view queued
    }
}
