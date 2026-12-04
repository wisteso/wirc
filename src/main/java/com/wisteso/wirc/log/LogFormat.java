package com.wisteso.wirc.log;

import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;

/**
 * How logs look on disk: {@code logs/<network>/<channel-or-nick>/YYYY-MM-DD.log}, UTF-8, one line each:
 * <pre>
 * [2026-12-02T14:02:11] &lt;kestrel&gt; message
 * [2026-12-02T14:02:15] * kestrel waves
 * [2026-12-02T14:02:20] -kestrel- a notice
 * [2026-12-02T14:03:00] *** fen joined.
 * </pre>
 * Times and file dates are local. mIRC formatting codes are kept as they arrived.
 */
public final class LogFormat {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final Set<String> RESERVED = Set.of("CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");

    private LogFormat() {
    }

    /** The folder for one channel or direct message. Names are lowercased, as IRC ignores case. */
    public static Path folder(Path logs, String network, String buffer) {
        return logs.resolve(safeName(network)).resolve(safeName(buffer.toLowerCase(Locale.ROOT)));
    }

    public static Path file(Path folder, LocalDate day) {
        return folder.resolve(day + ".log");
    }

    /**
     * A name that's a valid file name everywhere: characters Windows forbids become '_', as do
     * leading dots and trailing dots or spaces; device names like "con" get a '_' in front.
     */
    public static String safeName(String name) {
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            sb.append(c < 32 || "/\\:*?\"<>|".indexOf(c) >= 0 ? '_' : c);
        }
        for (int i = 0; i < sb.length() && sb.charAt(i) == '.'; i++) {
            sb.setCharAt(i, '_');
        }
        for (int i = sb.length() - 1; i >= 0 && (sb.charAt(i) == '.' || sb.charAt(i) == ' '); i--) {
            sb.setCharAt(i, '_');
        }
        String safe = sb.isEmpty() ? "_" : sb.toString();
        String stem = safe.contains(".") ? safe.substring(0, safe.indexOf('.')) : safe;
        return RESERVED.contains(stem.toUpperCase(Locale.ROOT)) ? "_" + safe : safe;
    }

    /** The line as written to the log, without a line ending. */
    public static String format(Line line, ZoneId zone) {
        String stamp = "[" + STAMP.format(LocalDateTime.ofInstant(line.time(), zone).truncatedTo(ChronoUnit.SECONDS)) + "] ";
        return stamp + switch (line.kind()) {
            case MESSAGE -> "<" + line.nick() + "> " + line.text();
            case ACTION -> "* " + line.nick() + " " + line.text();
            case NOTICE -> "-" + line.nick() + "- " + line.text();
            default -> "*** " + line.text();
        };
    }

    /**
     * Reads back a logged line; null if it isn't one wIRC wrote. Status-type lines come back as INFO.
     *
     * @param ownNick lines from this nick are marked as the user's own
     */
    public static Line parse(String text, ZoneId zone, String ownNick) {
        if (text.length() < 22 || text.charAt(0) != '[' || text.charAt(20) != ']' || text.charAt(21) != ' ') {
            return null;
        }
        Instant time;
        try {
            time = LocalDateTime.parse(text.substring(1, 20), STAMP).atZone(zone).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
        String rest = text.substring(22);
        if (rest.startsWith("*** ")) {
            return Line.system(time, LineKind.INFO, rest.substring(4));
        }
        if (rest.startsWith("* ")) {
            return chat(time, LineKind.ACTION, rest.substring(2), ' ', ownNick);
        }
        if (rest.startsWith("<")) {
            int end = rest.indexOf("> ");
            return end > 1 ? chatLine(time, LineKind.MESSAGE, rest.substring(1, end), rest.substring(end + 2), ownNick)
                    : null;
        }
        if (rest.startsWith("-")) {
            int end = rest.indexOf("- ", 1);
            return end > 1 ? chatLine(time, LineKind.NOTICE, rest.substring(1, end), rest.substring(end + 2), ownNick)
                    : null;
        }
        return null;
    }

    private static Line chat(Instant time, LineKind kind, String nickAndText, char separator, String ownNick) {
        int split = nickAndText.indexOf(separator);
        return split > 0
                ? chatLine(time, kind, nickAndText.substring(0, split), nickAndText.substring(split + 1), ownNick)
                : null;
    }

    private static Line chatLine(Instant time, LineKind kind, String nick, String text, String ownNick) {
        return Line.chat(time, kind, nick, text, false, nick.equalsIgnoreCase(ownNick));
    }
}
