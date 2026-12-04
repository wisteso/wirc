package com.wisteso.wirc.ui.chat;

import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.ui.theme.NickColors;
import com.wisteso.wirc.ui.theme.Palette;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.net.URI;
import java.text.AttributedString;
import java.text.BreakIterator;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.ChangeListener;

/**
 * Shows a buffer the Discord way: consecutive messages from one nick are grouped under a single
 * nick-and-time header, hovering a message highlights it and shows its time in the left gutter,
 * and messages mentioning the user get an accent tint. Text can be selected and copied, and links clicked.
 * <p>
 * Everything is painted by hand: each {@link MessageRow} is wrapped with a {@link LineBreakMeasurer},
 * and only the rows in view are painted. Sits inside a JScrollPane.
 */
public class MessageView extends JComponent implements Scrollable {

    /** Where nicks and text start; the gutter to the left holds the hover timestamp. */
    static final int TEXT_X = 72;
    private static final int GUTTER_GAP = 12;
    private static final int PAD_RIGHT = 24;
    private static final int PAD_TOP = 8;
    private static final int PAD_BOTTOM = 16;
    private static final int GROUP_GAP = 14;
    private static final int SYSTEM_GAP = 6;
    private static final int ROW_PAD = 2;
    private static final int DAY_HEIGHT = 40;
    private static final Duration GROUP_WINDOW = Duration.ofMinutes(5);
    private static final int MAX_ROWS = 6_000;

    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final DateTimeFormatter CLOCK_24H = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE);
    private static final DateTimeFormatter CLOCK_12H = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).withZone(ZONE);
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT);
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG);

    /** A place in the text: row index and char index within the row's text. */
    private record Pos(int row, int index) implements Comparable<Pos> {
        @Override
        public int compareTo(Pos o) {
            return row != o.row ? Integer.compare(row, o.row) : Integer.compare(index, o.index);
        }
    }

    /** Fonts and metrics, derived from the theme's default font. */
    private record Fonts(Font base, Font bold, Font italic, Font small, Font smallBold, int lineHeight, int ascent) {
        static Fonts create(JComponent c) {
            Font base = UIManager.getFont("Label.font");
            if (base == null) {
                base = c.getFont();
            }
            FontMetrics fm = c.getFontMetrics(base);
            return new Fonts(base, base.deriveFont(Font.BOLD), base.deriveFont(Font.ITALIC),
                    base.deriveFont(base.getSize2D() - 2f), base.deriveFont(Font.BOLD, base.getSize2D() - 2f),
                    fm.getHeight() + 3, fm.getAscent() + 1);
        }
    }

    private final List<MessageRow> rows = new ArrayList<>();
    private final Consumer<Line> appender = this::append;
    private Buffer buffer;
    private Line lastLine;
    private Fonts fonts;
    private int layoutWidth = -1;
    /** The text settings the rows were laid out with; a change (e.g. another monitor's scale) means relayout. */
    private FontRenderContext frc;
    private int contentHeight = PAD_TOP + PAD_BOTTOM;
    private int hoverRow = -1;
    private Pos anchor;
    private Pos caret;
    private UrlFinder.Link pressedLink;
    private Consumer<Character> onTypeAhead = c -> { };
    private final ChangeListener viewportListener = e -> viewportChanged();
    /** Whether the view follows the newest message. Only scrolling changes this; resizing never does. */
    private boolean pinnedToBottom = true;
    private DateTimeFormatter clock = CLOCK_24H;
    private boolean timeOnEveryMessage;
    private Dimension seenExtent;
    private Dimension seenSize;

    public MessageView() {
        setFocusable(true);
        setAutoscrolls(true);
        Mouse mouse = new Mouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
                char c = e.getKeyChar();
                boolean shortcut = (e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK
                        | InputEvent.META_DOWN_MASK)) != 0;
                if (!shortcut && c != KeyEvent.CHAR_UNDEFINED && !Character.isISOControl(c)) {
                    onTypeAhead.accept(c);
                }
            }
        });
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_C, menuKey), "copy");
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_A, menuKey), "selectAll");
        getActionMap().put("copy", action(this::copySelection));
        getActionMap().put("selectAll", action(this::selectAll));
    }

    /**
     * @param clock24h           "14:05" rather than "2:05 PM"
     * @param timeOnEveryMessage show the time in the gutter of every line, not only the one under the mouse
     */
    public void setTimeFormat(boolean clock24h, boolean timeOnEveryMessage) {
        this.clock = clock24h ? CLOCK_24H : CLOCK_12H;
        this.timeOnEveryMessage = timeOnEveryMessage;
        repaint();
    }

    /** Called with characters typed while the view has focus, so they can go to the input field. */
    public void setOnTypeAhead(Consumer<Character> onTypeAhead) {
        this.onTypeAhead = onTypeAhead;
    }

    public void setBuffer(Buffer newBuffer) {
        if (buffer != null) {
            buffer.removeListener(appender);
        }
        buffer = newBuffer;
        anchor = caret = null;
        hoverRow = -1;
        pinnedToBottom = true;
        rebuild();
        if (buffer != null) {
            buffer.addListener(appender);
        }
        scrollToBottomLater();
    }

    @Override
    public void updateUI() {
        super.updateUI();
        fonts = null; // theme or font changed: lay everything out again
        layoutWidth = -1;
    }

    // ---- rows ----

    private void rebuild() {
        rows.clear();
        lastLine = null;
        if (buffer != null) {
            buffer.lines().forEach(this::addRows);
        }
        layoutWidth = -1;
        revalidate();
        repaint();
    }

    private void append(Line line) {
        int first = rows.size();
        addRows(line);
        if (rows.size() > MAX_ROWS) {
            rebuild(); // the buffer dropped its oldest lines; follow suit
        } else if (fonts != null && layoutWidth > 0) {
            layoutFrom(first);
        }
        revalidate(); // the view grows; viewportChanged() keeps it at the bottom if it was there
        repaint();
    }

    private void addRows(Line line) {
        LocalDate day = LocalDate.ofInstant(line.time(), ZONE);
        boolean newDay = lastLine == null || !day.equals(LocalDate.ofInstant(lastLine.time(), ZONE));
        if (newDay) {
            rows.add(MessageRow.day(day));
        }
        rows.add(MessageRow.of(line, newDay || !continuesGroup(lastLine, line)));
        lastLine = line;
    }

    /** Messages from the same nick within a few minutes of each other share one header. */
    private static boolean continuesGroup(Line previous, Line line) {
        boolean groupable = line.kind() == LineKind.MESSAGE || line.kind() == LineKind.NOTICE;
        return groupable
                && previous.kind() == line.kind()
                && previous.nick() != null
                && previous.nick().equalsIgnoreCase(line.nick())
                && !Duration.between(previous.time(), line.time()).abs().minus(GROUP_WINDOW).isPositive();
    }

    // ---- layout ----

    private int viewportWidth() {
        return getParent() instanceof JViewport viewport ? viewport.getWidth() : getWidth();
    }

    private void ensureLayout() {
        if (fonts == null) {
            fonts = Fonts.create(this);
            layoutWidth = -1;
        }
        int width = viewportWidth();
        FontRenderContext current = textContext();
        if (width > 0 && (width != layoutWidth || !current.equals(frc))) {
            layoutWidth = width;
            frc = current;
            layoutFrom(0);
        }
    }

    /**
     * How the text is measured and drawn. Wrapped text keeps the settings it was laid out with, whatever
     * the Graphics says later, so they have to be right here: the component's own context carries the
     * display scale (letters are placed on real screen pixels, so spacing stays even at 125% or 150%)
     * but has no antialiasing, because a plain JComponent never gets the look and feel's text settings.
     */
    private FontRenderContext textContext() {
        FontRenderContext own = getFontMetrics(fonts.base()).getFontRenderContext();
        return new FontRenderContext(own.getTransform(), textAntialiasing(), own.getFractionalMetricsHint());
    }

    private void layoutFrom(int index) {
        int wrapWidth = Math.max(80, layoutWidth - TEXT_X - PAD_RIGHT);
        int y = index == 0 ? PAD_TOP : rows.get(index - 1).y + rows.get(index - 1).height;
        for (int i = index; i < rows.size(); i++) {
            MessageRow row = rows.get(i);
            row.y = y;
            layoutRow(row, i > 0 ? rows.get(i - 1) : null, frc, wrapWidth);
            y += row.height;
        }
        contentHeight = y + PAD_BOTTOM;
    }

    private void layoutRow(MessageRow row, MessageRow previous, FontRenderContext frc, int wrapWidth) {
        if (row.type == MessageRow.Type.DAY) {
            row.height = DAY_HEIGHT;
            return;
        }
        boolean afterDay = previous == null || previous.type == MessageRow.Type.DAY;
        if (afterDay) {
            row.gapAbove = 0;
        } else if (row.type == MessageRow.Type.CHAT && row.groupStart) {
            row.gapAbove = GROUP_GAP;
        } else if (row.type == MessageRow.Type.SYSTEM && previous.type == MessageRow.Type.CHAT) {
            row.gapAbove = SYSTEM_GAP;
        } else {
            row.gapAbove = 0;
        }
        row.headerHeight = row.hasHeader() ? fonts.lineHeight() : 0;

        String text = row.text.isEmpty() ? " " : row.text;
        LineBreakMeasurer measurer = new LineBreakMeasurer(attributed(row, text).getIterator(), frc);
        List<TextLayout> layouts = new ArrayList<>(1);
        List<Integer> starts = new ArrayList<>(1);
        while (measurer.getPosition() < text.length()) {
            starts.add(measurer.getPosition());
            layouts.add(measurer.nextLayout(wrapWidth));
        }
        row.layouts = layouts;
        row.starts = starts.stream().mapToInt(Integer::intValue).toArray();
        row.height = row.gapAbove + ROW_PAD + row.headerHeight + layouts.size() * fonts.lineHeight() + ROW_PAD;
    }

    private AttributedString attributed(MessageRow row, String text) {
        AttributedString as = new AttributedString(text);
        boolean action = row.line.kind() == LineKind.ACTION;
        Font font = action ? fonts.italic() : fonts.base();
        as.addAttribute(TextAttribute.FONT, font);
        if (action && row.nickLength > 0) {
            as.addAttribute(TextAttribute.FONT, fonts.bold(), 0, row.nickLength);
            as.addAttribute(TextAttribute.FOREGROUND, NickColors.forNick(row.line.nick()), 0, row.nickLength);
        }
        for (UrlFinder.Link link : row.links) {
            as.addAttribute(TextAttribute.FOREGROUND, Palette.link(), link.start(), link.end());
            as.addAttribute(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON, link.start(), link.end());
        }
        applyFontFallback(as, text, font);
        return as;
    }

    /** Characters the UI font can't draw (emoji, many scripts) use Java's composite "Dialog" font instead. */
    private static void applyFontFallback(AttributedString as, String text, Font font) {
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int next = i + Character.charCount(cp);
            if (!font.canDisplay(cp)) {
                int end = next;
                while (end < text.length() && !font.canDisplay(text.codePointAt(end))) {
                    end += Character.charCount(text.codePointAt(end));
                }
                as.addAttribute(TextAttribute.FONT, new Font(Font.DIALOG, font.getStyle(), font.getSize()), i, end);
                next = end;
            }
            i = next;
        }
    }

    /** Pushes the content to the bottom when it's shorter than the view, like a chat app. */
    private int offsetY() {
        return Math.max(0, getHeight() - contentHeight);
    }

    private int rowIndexAt(int contentY) {
        int lo = 0;
        int hi = rows.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (rows.get(mid).y <= contentY) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    // ---- painting ----

    @Override
    protected void paintComponent(Graphics g) {
        ensureLayout();
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") instanceof Map<?, ?> hints) {
                g2.addRenderingHints(hints);
            }
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, textAntialiasing());
            Rectangle clip = g2.getClipBounds();
            g2.setColor(Palette.chat());
            g2.fillRect(clip.x, clip.y, clip.width, clip.height);
            if (rows.isEmpty()) {
                return;
            }
            int offset = offsetY();
            g2.translate(0, offset);
            int top = clip.y - offset;
            int bottom = clip.y + clip.height - offset;
            for (int i = rowIndexAt(top); i < rows.size(); i++) {
                MessageRow row = rows.get(i);
                if (row.y > bottom) {
                    break;
                }
                if (row.type == MessageRow.Type.DAY) {
                    paintDay(g2, row);
                } else {
                    paintRow(g2, i, row);
                }
            }
        } finally {
            g2.dispose();
        }
    }

    /** Text antialiasing as the desktop does it (ClearType on Windows); greyscale if it has no preference. */
    private static Object textAntialiasing() {
        if (Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") instanceof Map<?, ?> hints) {
            Object value = hints.get(RenderingHints.KEY_TEXT_ANTIALIASING);
            if (value != null && value != RenderingHints.VALUE_TEXT_ANTIALIAS_OFF
                    && value != RenderingHints.VALUE_TEXT_ANTIALIAS_DEFAULT) {
                return value;
            }
        }
        return RenderingHints.VALUE_TEXT_ANTIALIAS_ON;
    }

    private void paintDay(Graphics2D g2, MessageRow row) {
        String label = dayLabel(row.day);
        g2.setFont(fonts.smallBold());
        FontMetrics fm = g2.getFontMetrics();
        int width = getWidth();
        int cy = row.y + DAY_HEIGHT / 2;
        g2.setColor(Palette.selected());
        g2.fillRect(16, cy, width - 32, 1);
        int labelWidth = fm.stringWidth(label);
        int x = (width - labelWidth) / 2;
        g2.setColor(Palette.chat());
        g2.fillRect(x - 8, cy - fm.getHeight() / 2, labelWidth + 16, fm.getHeight());
        g2.setColor(Palette.textFaint());
        g2.drawString(label, x, cy - fm.getHeight() / 2 + fm.getAscent());
    }

    private void paintRow(Graphics2D g2, int index, MessageRow row) {
        Line line = row.line;
        int top = row.y + row.gapAbove;
        int height = row.height - row.gapAbove;
        int width = getWidth();
        if (line.highlight()) {
            Color accent = Palette.accent();
            g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 28));
            g2.fillRect(0, top, width, height);
            g2.setColor(accent);
            g2.fillRect(0, top, 2, height);
        } else if (index == hoverRow) {
            g2.setColor(Palette.hover());
            g2.fillRoundRect(6, top, width - 12, height, 10, 10);
        }

        int y = top + ROW_PAD;
        if (row.hasHeader()) {
            g2.setFont(fonts.bold());
            g2.setColor(NickColors.forNick(line.nick()));
            g2.drawString(line.nick(), TEXT_X, y + fonts.ascent());
            int x = TEXT_X + g2.getFontMetrics().stringWidth(line.nick()) + 8;
            g2.setFont(fonts.small());
            g2.setColor(Palette.textFaint());
            g2.drawString(headerTime(line.time()), x, y + fonts.ascent());
            y += row.headerHeight;
        } else if (index == hoverRow || timeOnEveryMessage) {
            g2.setFont(fonts.small());
            g2.setColor(Palette.textFaint());
            String time = clock.format(line.time());
            g2.drawString(time, TEXT_X - GUTTER_GAP - g2.getFontMetrics().stringWidth(time), y + fonts.ascent());
        }

        paintSelection(g2, index, row, y);
        g2.setColor(textColor(line));
        for (int k = 0; k < row.layouts.size(); k++) {
            row.layouts.get(k).draw(g2, TEXT_X, y + fonts.ascent() + k * fonts.lineHeight());
        }
    }

    private void paintSelection(Graphics2D g2, int index, MessageRow row, int textTop) {
        if (!hasSelection()) {
            return;
        }
        Pos start = min(anchor, caret);
        Pos end = max(anchor, caret);
        if (index < start.row() || index > end.row()) {
            return;
        }
        int from = index == start.row() ? start.index() : 0;
        int to = index == end.row() ? end.index() : row.text.length();
        if (from >= to) {
            return;
        }
        Color selection = UIManager.getColor("TextArea.selectionBackground");
        g2.setColor(selection != null ? selection : Palette.selected());
        for (int k = 0; k < row.layouts.size(); k++) {
            TextLayout layout = row.layouts.get(k);
            int lineStart = row.starts[k];
            int a = Math.max(from, lineStart) - lineStart;
            int b = Math.min(to, lineStart + layout.getCharacterCount()) - lineStart;
            if (a < b) {
                AffineTransform at = AffineTransform.getTranslateInstance(TEXT_X,
                        textTop + fonts.ascent() + k * fonts.lineHeight());
                g2.fill(at.createTransformedShape(layout.getLogicalHighlightShape(a, b)));
            }
        }
    }

    private static Color textColor(Line line) {
        return switch (line.kind()) {
            case MESSAGE, ACTION, SERVER -> Palette.text();
            case NOTICE -> Palette.lineNotice();
            case INFO -> Palette.textMuted();
            case WARNING -> Palette.lineWarning();
            case OUTGOING -> Palette.lineOutgoing();
        };
    }

    private String headerTime(Instant time) {
        LocalDate day = LocalDate.ofInstant(time, ZONE);
        LocalDate today = LocalDate.now(ZONE);
        String at = clock.format(time);
        if (day.equals(today)) {
            return "Today at " + at;
        }
        if (day.equals(today.minusDays(1))) {
            return "Yesterday at " + at;
        }
        return SHORT_DATE.format(day) + " " + at;
    }

    private static String dayLabel(LocalDate day) {
        LocalDate today = LocalDate.now(ZONE);
        if (day.equals(today)) {
            return "Today";
        }
        if (day.equals(today.minusDays(1))) {
            return "Yesterday";
        }
        return LONG_DATE.format(day);
    }

    // ---- hit testing ----

    /** The text position under a point (in component coordinates), or null if there are no rows. */
    private Pos posAt(Point p) {
        if (rows.isEmpty() || fonts == null) {
            return null;
        }
        int y = p.y - offsetY();
        int i = rowIndexAt(y);
        MessageRow row = rows.get(i);
        if (row.layouts.isEmpty()) {
            return new Pos(i, 0);
        }
        int textTop = row.textTop(ROW_PAD);
        if (y < textTop) {
            return new Pos(i, 0);
        }
        int k = Math.min((y - textTop) / fonts.lineHeight(), row.layouts.size() - 1);
        int index = row.starts[k] + row.layouts.get(k).hitTestChar(p.x - TEXT_X, 0).getInsertionIndex();
        return new Pos(i, Math.min(index, row.text.length()));
    }

    /** The link under a point, or null. */
    private UrlFinder.Link linkAt(Point p) {
        if (rows.isEmpty() || fonts == null) {
            return null;
        }
        int y = p.y - offsetY();
        MessageRow row = rows.get(rowIndexAt(y));
        if (row.links.isEmpty() || row.layouts.isEmpty()) {
            return null;
        }
        int textTop = row.textTop(ROW_PAD);
        int k = (y - textTop) / fonts.lineHeight();
        if (y < textTop || k >= row.layouts.size()) {
            return null;
        }
        TextLayout layout = row.layouts.get(k);
        if (p.x < TEXT_X || p.x > TEXT_X + layout.getAdvance()) {
            return null;
        }
        return row.linkAt(row.starts[k] + layout.hitTestChar(p.x - TEXT_X, 0).getCharIndex());
    }

    private int rowAt(Point p) {
        if (rows.isEmpty()) {
            return -1;
        }
        int y = p.y - offsetY();
        int i = rowIndexAt(y);
        MessageRow row = rows.get(i);
        return y >= row.y && y < row.y + row.height && row.type != MessageRow.Type.DAY ? i : -1;
    }

    // ---- selection and copying ----

    private boolean hasSelection() {
        return anchor != null && caret != null && anchor.compareTo(caret) != 0;
    }

    private void selectAll() {
        if (!rows.isEmpty()) {
            anchor = new Pos(0, 0);
            caret = new Pos(rows.size() - 1, rows.getLast().text.length());
            repaint();
        }
    }

    private void selectWord(Pos at) {
        String text = rows.get(at.row()).text;
        if (text.isEmpty()) {
            return;
        }
        BreakIterator words = BreakIterator.getWordInstance();
        words.setText(text);
        int index = Math.min(at.index(), text.length() - 1);
        int end = words.following(index);
        int start = words.previous();
        anchor = new Pos(at.row(), start);
        caret = new Pos(at.row(), end == BreakIterator.DONE ? text.length() : end);
    }

    private void copySelection() {
        if (hasSelection()) {
            String text = selectedText();
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        }
    }

    /** One row: just the selected text. Several rows: one line each, with time and nick, like a log. */
    String selectedText() {
        Pos start = min(anchor, caret);
        Pos end = max(anchor, caret);
        if (start.row() == end.row()) {
            return rows.get(start.row()).text.substring(start.index(), end.index());
        }
        StringBuilder sb = new StringBuilder();
        for (int i = start.row(); i <= end.row(); i++) {
            MessageRow row = rows.get(i);
            if (row.type == MessageRow.Type.DAY) {
                continue;
            }
            int from = i == start.row() ? start.index() : 0;
            int to = i == end.row() ? end.index() : row.text.length();
            if (!sb.isEmpty()) {
                sb.append(System.lineSeparator());
            }
            sb.append('[').append(clock.format(row.line.time())).append("] ");
            if (row.type == MessageRow.Type.CHAT && row.line.kind() != LineKind.ACTION) {
                sb.append('<').append(row.line.nick()).append("> ");
            }
            sb.append(row.text, from, to);
        }
        return sb.toString();
    }

    private static Pos min(Pos a, Pos b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private static Pos max(Pos a, Pos b) {
        return a.compareTo(b) <= 0 ? b : a;
    }

    private static void openLink(UrlFinder.Link link) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(UrlFinder.href(link.url())));
            }
        } catch (Exception e) {
            System.err.println("wIRC: couldn't open " + link.url() + ": " + e.getMessage());
        }
    }

    private void showMenu(MouseEvent e) {
        UrlFinder.Link link = linkAt(e.getPoint());
        JPopupMenu menu = new JPopupMenu();
        JMenuItem copy = new JMenuItem("Copy");
        copy.setEnabled(hasSelection());
        copy.addActionListener(a -> copySelection());
        menu.add(copy);
        if (link != null) {
            JMenuItem open = new JMenuItem("Open link");
            open.addActionListener(a -> openLink(link));
            JMenuItem copyLink = new JMenuItem("Copy link");
            copyLink.addActionListener(a -> Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(UrlFinder.href(link.url())), null));
            menu.add(open);
            menu.add(copyLink);
        }
        menu.show(this, e.getX(), e.getY());
    }

    private final class Mouse extends MouseAdapter {
        @Override
        public void mousePressed(MouseEvent e) {
            if (e.isPopupTrigger()) {
                showMenu(e);
                return;
            }
            if (!SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            requestFocusInWindow();
            Pos pos = posAt(e.getPoint());
            if (pos == null) {
                return;
            }
            if (e.getClickCount() == 2) {
                selectWord(pos);
            } else if (e.getClickCount() >= 3) {
                anchor = new Pos(pos.row(), 0);
                caret = new Pos(pos.row(), rows.get(pos.row()).text.length());
            } else if (e.isShiftDown() && anchor != null) {
                caret = pos;
            } else {
                anchor = caret = pos;
                pressedLink = linkAt(e.getPoint());
            }
            repaint();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (anchor == null || !SwingUtilities.isLeftMouseButton(e)) {
                return;
            }
            Pos pos = posAt(e.getPoint());
            if (pos != null) {
                caret = pos;
                pressedLink = null;
                scrollRectToVisible(new Rectangle(e.getX(), e.getY(), 1, 1));
                repaint();
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (e.isPopupTrigger()) {
                showMenu(e);
                return;
            }
            UrlFinder.Link link = pressedLink;
            pressedLink = null;
            if (link != null && link.equals(linkAt(e.getPoint())) && !hasSelection()) {
                openLink(link);
            }
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            int row = rowAt(e.getPoint());
            if (row != hoverRow) {
                hoverRow = row;
                repaint();
            }
            setCursor(linkAt(e.getPoint()) != null
                    ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    : Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
        }

        @Override
        public void mouseExited(MouseEvent e) {
            if (hoverRow != -1) {
                hoverRow = -1;
                repaint();
            }
        }
    }

    // ---- scrolling ----

    @Override
    public void addNotify() {
        super.addNotify();
        if (getParent() instanceof JViewport viewport) {
            viewport.addChangeListener(viewportListener);
        }
    }

    @Override
    public void removeNotify() {
        if (getParent() instanceof JViewport viewport) {
            viewport.removeChangeListener(viewportListener);
        }
        super.removeNotify();
    }

    /**
     * The viewport reports scrolling and resizing alike. A resize (window, sidebars, text rewrapping
     * at a new width, new messages) keeps the view at the bottom if it was there; a scroll decides
     * whether it is.
     */
    private void viewportChanged() {
        if (!(getParent() instanceof JViewport viewport)) {
            return;
        }
        Dimension extent = viewport.getExtentSize();
        Dimension size = getSize();
        boolean resized = !extent.equals(seenExtent) || !size.equals(seenSize);
        seenExtent = extent;
        seenSize = size;
        if (resized && pinnedToBottom) {
            int bottom = Math.max(0, size.height - extent.height);
            if (viewport.getViewPosition().y != bottom) {
                viewport.setViewPosition(new Point(0, bottom));
            }
            return;
        }
        pinnedToBottom = isScrolledToBottom();
    }

    private boolean isScrolledToBottom() {
        if (!(getParent() instanceof JViewport viewport)) {
            return true;
        }
        Rectangle view = viewport.getViewRect();
        return view.y + view.height >= getHeight() - 8;
    }

    private void scrollToBottomLater() {
        SwingUtilities.invokeLater(() -> {
            if (getParent() instanceof JViewport viewport) {
                viewport.getParent().validate();
                viewport.setViewPosition(new Point(0, Math.max(0, getHeight() - viewport.getHeight())));
            }
        });
    }

    @Override
    public Dimension getPreferredSize() {
        ensureLayout();
        return new Dimension(TEXT_X + 200, contentHeight);
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL && fonts != null ? fonts.lineHeight() * 3 : 16;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? Math.max(visible.height - 48, 48) : visible.width;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport viewport && viewport.getHeight() > getPreferredSize().height;
    }

    private static AbstractAction action(Runnable runnable) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                runnable.run();
            }
        };
    }
}
