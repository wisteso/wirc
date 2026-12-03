package com.wisteso.wirc.irc.protocol;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One IRC protocol line, in the modern format:
 * <pre>
 *   [@tag=value;tag2 ][:source ]COMMAND[ param ...][ :trailing param]
 * </pre>
 * Instances are immutable and always valid, so {@link #toLine()} never produces a broken line.
 *
 * @param tags    IRCv3 message tags, values unescaped ("" for tags without a value)
 * @param source  where the message came from, or null (messages we send have none)
 * @param command upper-case command or three-digit numeric
 * @param params  parameters; only the last may be empty, contain spaces or start with ':'
 */
public record IrcMessage(Map<String, String> tags, Source source, String command, List<String> params) {

    public IrcMessage {
        tags = tags == null || tags.isEmpty() ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(tags));
        Objects.requireNonNull(command, "command");
        if (command.isEmpty() || containsAny(command, " \r\n\0:")) {
            throw new IllegalArgumentException("Invalid IRC command: '" + command + "'");
        }
        command = command.toUpperCase(Locale.ROOT);
        params = List.copyOf(params);
        for (int i = 0; i < params.size(); i++) {
            String p = params.get(i);
            if (containsAny(p, "\r\n\0")) {
                throw new IllegalArgumentException("IRC parameters cannot contain CR, LF or NUL");
            }
            if (i < params.size() - 1 && needsTrailing(p)) {
                throw new IllegalArgumentException(
                        "Only the last parameter may be empty, contain spaces or start with ':' (parameter " + i + ")");
            }
        }
    }

    /** A message without tags or source, as sent by a client. */
    public static IrcMessage of(String command, String... params) {
        return new IrcMessage(Map.of(), null, command, List.of(params));
    }

    /**
     * Parses one line received from a server. A trailing CR/LF is ignored.
     *
     * @throws IllegalArgumentException if the line has no command
     */
    public static IrcMessage parse(String line) {
        Objects.requireNonNull(line, "line");
        int len = line.length();
        while (len > 0 && (line.charAt(len - 1) == '\n' || line.charAt(len - 1) == '\r')) {
            len--;
        }
        int pos = 0;

        Map<String, String> tags = Map.of();
        if (pos < len && line.charAt(pos) == '@') {
            int end = indexOfSpace(line, pos, len);
            tags = parseTags(line.substring(pos + 1, end));
            pos = end;
        }

        pos = skipSpaces(line, pos, len);
        Source source = null;
        if (pos < len && line.charAt(pos) == ':') {
            int end = indexOfSpace(line, pos, len);
            if (end > pos + 1) {
                source = Source.parse(line.substring(pos + 1, end));
            }
            pos = end;
        }

        pos = skipSpaces(line, pos, len);
        int end = indexOfSpace(line, pos, len);
        String command = line.substring(pos, end);
        if (command.isEmpty()) {
            throw new IllegalArgumentException("No command in IRC line: " + line);
        }
        pos = end;

        List<String> params = new ArrayList<>();
        while (true) {
            pos = skipSpaces(line, pos, len);
            if (pos >= len) {
                break;
            }
            if (line.charAt(pos) == ':') {
                params.add(line.substring(pos + 1, len));
                break;
            }
            end = indexOfSpace(line, pos, len);
            params.add(line.substring(pos, end));
            pos = end;
        }
        return new IrcMessage(tags, source, command, params);
    }

    /** Serializes this message, without the trailing CR LF. */
    public String toLine() {
        StringBuilder sb = new StringBuilder(64);
        if (!tags.isEmpty()) {
            sb.append('@');
            boolean first = true;
            for (Map.Entry<String, String> tag : tags.entrySet()) {
                if (!first) {
                    sb.append(';');
                }
                first = false;
                sb.append(tag.getKey());
                if (!tag.getValue().isEmpty()) {
                    sb.append('=').append(escapeTagValue(tag.getValue()));
                }
            }
            sb.append(' ');
        }
        if (source != null) {
            sb.append(':').append(source.raw()).append(' ');
        }
        sb.append(command);
        for (int i = 0; i < params.size(); i++) {
            String p = params.get(i);
            sb.append(' ');
            if (i == params.size() - 1 && needsTrailing(p)) {
                sb.append(':');
            }
            sb.append(p);
        }
        return sb.toString();
    }

    /** The parameter at {@code index}, or "" if there are fewer parameters. */
    public String param(int index) {
        return index < params.size() ? params.get(index) : "";
    }

    /** The last parameter (usually the human-readable text), or "" if there are none. */
    public String lastParam() {
        return params.isEmpty() ? "" : params.getLast();
    }

    public int paramCount() {
        return params.size();
    }

    /** The value of a tag, or null if the message doesn't carry it. */
    public String tag(String key) {
        return tags.get(key);
    }

    /** The nick (or server name) of the source, or "" if there is no source. */
    public String sourceName() {
        return source == null ? "" : source.nick();
    }

    public boolean isNumeric() {
        return command.length() == 3
                && Character.isDigit(command.charAt(0))
                && Character.isDigit(command.charAt(1))
                && Character.isDigit(command.charAt(2));
    }

    /** When the server says the message was sent (IRCv3 {@code server-time}), if it says. */
    public Optional<Instant> serverTime() {
        String time = tags.get("time");
        if (time == null || time.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(time));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    @Override
    public String toString() {
        return toLine();
    }

    // ---- tags ----

    static Map<String, String> parseTags(String raw) {
        Map<String, String> tags = new LinkedHashMap<>();
        for (String part : raw.split(";")) {
            if (part.isEmpty()) {
                continue;
            }
            int eq = part.indexOf('=');
            if (eq < 0) {
                tags.put(part, "");
            } else {
                tags.put(part.substring(0, eq), unescapeTagValue(part.substring(eq + 1)));
            }
        }
        return tags;
    }

    static String unescapeTagValue(String value) {
        if (value.indexOf('\\') < 0) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (++i >= value.length()) {
                break; // a lone trailing backslash is dropped
            }
            char next = value.charAt(i);
            sb.append(switch (next) {
                case ':' -> ';';
                case 's' -> ' ';
                case 'r' -> '\r';
                case 'n' -> '\n';
                default -> next; // includes "\\" -> "\"
            });
        }
        return sb.toString();
    }

    static String escapeTagValue(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case ';' -> sb.append("\\:");
                case ' ' -> sb.append("\\s");
                case '\\' -> sb.append("\\\\");
                case '\r' -> sb.append("\\r");
                case '\n' -> sb.append("\\n");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    // ---- helpers ----

    private static boolean needsTrailing(String param) {
        return param.isEmpty() || param.indexOf(' ') >= 0 || param.charAt(0) == ':';
    }

    private static boolean containsAny(String s, String chars) {
        for (int i = 0; i < s.length(); i++) {
            if (chars.indexOf(s.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOfSpace(String s, int from, int end) {
        int i = s.indexOf(' ', from);
        return i < 0 || i > end ? end : i;
    }

    private static int skipSpaces(String s, int pos, int end) {
        while (pos < end && s.charAt(pos) == ' ') {
            pos++;
        }
        return pos;
    }
}
