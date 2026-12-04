package com.wisteso.wirc.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsStoreTest {

    @TempDir
    Path dir;

    @Test
    void defaultsWhenThereIsNoFile() throws IOException {
        Settings s = new SettingsStore(dir.resolve("settings.json")).load();
        assertEquals(Settings.defaults(), s);
        assertTrue(s.logging().enabled(), "chat logging is on by default");
        assertEquals(100, s.logging().backlogLines());
        assertTrue(s.typing().showOthers());
        assertTrue(s.typing().sendMine());
        assertTrue(s.chat().clock24h());
        assertFalse(s.chat().timeOnEveryMessage());
        assertNull(s.window());
    }

    @Test
    void savesAndLoads() throws IOException {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        Settings changed = Settings.defaults()
                .withChat(new Settings.Chat(false, true))
                .withTyping(new Settings.Typing(false, false))
                .withLogging(new Settings.Logging(false, 250))
                .withWindow(new Settings.WindowBounds(-1200, 40, 1400, 900, true));
        store.save(changed);
        assertEquals(changed, store.load());
        assertTrue(Files.readString(store.file()).contains("\"version\": 1"));
    }

    @Test
    void missingAndWrongFieldsFallBackToDefaults() throws IOException {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, """
                {
                  "chat": { "clock24h": false, "timeOnEveryMessage": "yes" },
                  "logging": { "backlogLines": 5000 },
                  "window": { "x": 10, "y": 20, "width": 800 },
                  "somethingNewer": { "a": 1 }
                }
                """);
        Settings s = new SettingsStore(file).load();
        assertFalse(s.chat().clock24h());
        assertFalse(s.chat().timeOnEveryMessage(), "a string isn't a boolean: default");
        assertTrue(s.logging().enabled());
        assertEquals(Settings.Logging.MAX_BACKLOG, s.logging().backlogLines(), "clamped");
        assertEquals(Settings.defaults().typing(), s.typing());
        assertNull(s.window(), "incomplete bounds are ignored");
    }

    @Test
    void brokenFileIsSetAside() throws IOException {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, "{ not json");
        IOException e = assertThrows(IOException.class, () -> new SettingsStore(file).load());
        assertTrue(e.getMessage().contains("settings.json.broken-"), e.getMessage());
        assertFalse(Files.exists(file));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.filter(p -> p.getFileName().toString().startsWith("settings.json.broken-")).count());
        }
    }
}
