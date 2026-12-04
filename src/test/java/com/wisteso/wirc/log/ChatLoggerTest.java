package com.wisteso.wirc.log;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wisteso.wirc.irc.net.ServerAddress;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.irc.session.SessionConfig;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.model.Network;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChatLoggerTest {

    private static final ZoneId ZONE = ZoneOffset.UTC;

    @TempDir
    Path dir;

    private final List<String> errors = new ArrayList<>();

    private ChatLogger logger(boolean enabled, int backlog) {
        ChatLogger logger = new ChatLogger(dir.resolve("logs"), ZONE, n -> "Libera", errors::add);
        logger.configure(enabled, backlog);
        return logger;
    }

    private static Network network(ChatLogger logger) {
        Network network = new Network(null,
                new IrcSession(SessionConfig.simple(ServerAddress.tls("irc.libera.chat"), "me"), Runnable::run, e -> { }),
                Runnable::run);
        network.setBufferWatcher(logger);
        return network;
    }

    private static Line say(String time, String nick, String text) {
        return Line.chat(Instant.parse(time), LineKind.MESSAGE, nick, text, false, nick.equals("me"));
    }

    @Test
    void writesChannelsAndDirectMessagesByDay() throws IOException {
        ChatLogger logger = logger(true, 100);
        Network network = network(logger);
        Channel java = network.channelOrCreate("#Java");
        java.add(say("2026-12-01T23:59:00Z", "kestrel", "late"));
        java.add(say("2026-12-02T00:01:00Z", "me", "early"));
        java.add(Line.system(Instant.parse("2026-12-02T00:02:00Z"), LineKind.INFO, "fen joined."));
        network.queryOrCreate("Kestrel").add(say("2026-12-02T00:03:00Z", "kestrel", "psst"));
        network.status().add(Line.system(LineKind.INFO, "Connecting…"));
        logger.flush();

        Path folder = dir.resolve("logs/Libera/#java");
        assertEquals(List.of("[2026-12-01T23:59:00] <kestrel> late"), lines(folder.resolve("2026-12-01.log")));
        assertEquals(List.of("[2026-12-02T00:01:00] <me> early", "[2026-12-02T00:02:00] *** fen joined."),
                lines(folder.resolve("2026-12-02.log")));
        assertEquals(List.of("[2026-12-02T00:03:00] <kestrel> psst"),
                lines(dir.resolve("logs/Libera/kestrel/2026-12-02.log")));
        try (Stream<Path> networks = Files.list(dir.resolve("logs/Libera"))) {
            assertEquals(2, networks.count(), "Status isn't logged");
        }
        assertEquals(List.of(), errors);
    }

    @Test
    void reopeningShowsTheLastMessagesAsBacklog() throws IOException {
        ChatLogger first = logger(true, 100);
        Channel before = network(first).channelOrCreate("#java");
        for (int i = 0; i < 5; i++) {
            before.add(say("2026-12-0" + (i + 1) + "T10:00:00Z", i % 2 == 0 ? "kestrel" : "me", "message " + i));
            before.add(Line.system(Instant.parse("2026-12-0" + (i + 1) + "T10:00:01Z"), LineKind.INFO, "noise"));
        }
        first.flush();

        ChatLogger second = logger(true, 3);
        Channel after = network(second).channelOrCreate("#JAVA");
        List<Line> backlog = after.lines();
        assertEquals(List.of("message 2", "message 3", "message 4"), backlog.stream().map(Line::text).toList(),
                "the last three messages, across days, without the join/part noise");
        assertTrue(backlog.get(1).self(), "our own lines are recognised by nick");
        assertFalse(after.isUnread(), "backlog isn't unread");

        after.add(say("2026-12-06T10:00:00Z", "fen", "new"));
        second.flush();
        assertEquals(List.of("[2026-12-06T10:00:00] <fen> new"),
                lines(dir.resolve("logs/Libera/#java/2026-12-06.log")), "backlog isn't written again");
    }

    @Test
    void readsOnlyTheEndOfALargeFile() throws IOException {
        Path folder = dir.resolve("logs/Libera/#big");
        Files.createDirectories(folder);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            sb.append("[2026-12-02T10:00:00] <kestrel> line ").append(i).append(" ").append("x".repeat(20)).append('\n');
        }
        Files.writeString(folder.resolve(LocalDate.of(2026, 12, 2) + ".log"), sb);
        assertTrue(Files.size(folder.resolve("2026-12-02.log")) > BacklogReader.TAIL_BYTES);

        List<Line> backlog = BacklogReader.read(folder, 2, ZONE, "me");
        assertEquals(List.of("line 19998 " + "x".repeat(20), "line 19999 " + "x".repeat(20)),
                backlog.stream().map(Line::text).toList());
    }

    @Test
    void writesNothingWhenOff() {
        ChatLogger logger = logger(false, 100);
        Buffer query = network(logger).queryOrCreate("kestrel");
        query.add(say("2026-12-02T10:00:00Z", "kestrel", "secret"));
        logger.flush();
        assertFalse(Files.exists(dir.resolve("logs")));
    }

    private static List<String> lines(Path file) throws IOException {
        return Files.readAllLines(file, StandardCharsets.UTF_8);
    }
}
