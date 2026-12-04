package com.wisteso.wirc.log;

import com.wisteso.wirc.model.Line;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Reads the last messages of a channel or direct message back from its log folder, newest day first,
 * reading only the end of each file so a huge log doesn't slow anything down.
 */
final class BacklogReader {

    /** How much of the end of each day's file to read. */
    static final int TAIL_BYTES = 256 * 1024;
    /** How many days back to look. */
    static final int MAX_FILES = 30;

    private BacklogReader() {
    }

    /** Up to {@code count} chat lines (messages, actions, notices), oldest first. */
    static List<Line> read(Path folder, int count, ZoneId zone, String ownNick) throws IOException {
        if (count <= 0 || !Files.isDirectory(folder)) {
            return List.of();
        }
        List<Path> days;
        try (Stream<Path> files = Files.list(folder)) {
            days = files.filter(p -> p.getFileName().toString().matches("\\d{4}-\\d{2}-\\d{2}\\.log"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .limit(MAX_FILES)
                    .toList();
        }
        List<Line> newestFirst = new ArrayList<>();
        for (Path day : days) {
            List<String> text = tail(day);
            for (int i = text.size() - 1; i >= 0 && newestFirst.size() < count; i--) {
                Line line = LogFormat.parse(text.get(i), zone, ownNick);
                if (line != null && line.isChat()) {
                    newestFirst.add(line);
                }
            }
            if (newestFirst.size() >= count) {
                break;
            }
        }
        Collections.reverse(newestFirst);
        return newestFirst;
    }

    /** The file's lines, or its last {@link #TAIL_BYTES} worth without the first partial line. */
    private static List<String> tail(Path file) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            long length = in.length();
            long start = Math.max(0, length - TAIL_BYTES);
            byte[] bytes = new byte[(int) (length - start)];
            in.seek(start);
            in.readFully(bytes);
            int from = 0;
            if (start > 0) {
                while (from < bytes.length && bytes[from] != '\n') {
                    from++;
                }
                from++;
            }
            if (from >= bytes.length) {
                return List.of();
            }
            return new String(bytes, from, bytes.length - from, StandardCharsets.UTF_8).lines().toList();
        }
    }
}
