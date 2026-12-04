package com.wisteso.wirc.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Reads and writes {@code settings.json}. Anything missing or of the wrong type falls back to its
 * default, so files from older (or newer) versions load without fuss.
 */
public final class SettingsStore {

    private static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;

    public SettingsStore(Path file) {
        this.file = file;
    }

    /** {@code settings.json} in the wIRC folder. */
    public static SettingsStore standard() {
        return new SettingsStore(WircHome.directory().resolve("settings.json"));
    }

    public Path file() {
        return file;
    }

    /**
     * The saved settings, or the defaults if there's no file yet.
     *
     * @throws IOException if the file can't be read or isn't JSON. It's renamed first (see the
     *                     message), so saving the defaults later doesn't overwrite it.
     */
    public Settings load() throws IOException {
        String json;
        try {
            json = Files.readString(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return Settings.defaults();
        }
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            root = parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
        } catch (JsonParseException e) {
            throw BrokenFiles.setAside(file, e);
        }
        return fromJson(root);
    }

    public void save(Settings settings) throws IOException {
        PrivateFiles.write(file, GSON.toJson(toJson(settings)) + System.lineSeparator());
    }

    static Settings fromJson(JsonObject root) {
        Settings d = Settings.defaults();
        JsonObject chat = object(root, "chat");
        JsonObject typing = object(root, "typing");
        JsonObject logging = object(root, "logging");
        JsonObject window = object(root, "window");
        Settings.WindowBounds bounds = null;
        if (window != null && isInt(window, "x") && isInt(window, "y") && isInt(window, "width")
                && isInt(window, "height")) {
            bounds = new Settings.WindowBounds(window.get("x").getAsInt(), window.get("y").getAsInt(),
                    window.get("width").getAsInt(), window.get("height").getAsInt(),
                    bool(window, "maximized", false));
        }
        return new Settings(
                new Settings.Chat(bool(chat, "clock24h", d.chat().clock24h()),
                        bool(chat, "timeOnEveryMessage", d.chat().timeOnEveryMessage())),
                new Settings.Typing(bool(typing, "showOthers", d.typing().showOthers()),
                        bool(typing, "sendMine", d.typing().sendMine())),
                new Settings.Logging(bool(logging, "enabled", d.logging().enabled()),
                        isInt(logging, "backlogLines") ? logging.get("backlogLines").getAsInt()
                                : d.logging().backlogLines()),
                bounds);
    }

    static JsonObject toJson(Settings s) {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        root.add("chat", GSON.toJsonTree(s.chat()));
        root.add("typing", GSON.toJsonTree(s.typing()));
        root.add("logging", GSON.toJsonTree(s.logging()));
        if (s.window() != null) {
            root.add("window", GSON.toJsonTree(s.window()));
        }
        return root;
    }

    private static JsonObject object(JsonObject parent, String name) {
        JsonElement e = parent == null ? null : parent.get(name);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static boolean bool(JsonObject o, String name, boolean fallback) {
        JsonElement e = o == null ? null : o.get(name);
        return e instanceof JsonPrimitive p && p.isBoolean() ? p.getAsBoolean() : fallback;
    }

    private static boolean isInt(JsonObject o, String name) {
        JsonElement e = o == null ? null : o.get(name);
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            return false;
        }
        double value = p.getAsDouble();
        return value == Math.rint(value) && Math.abs(value) <= Integer.MAX_VALUE;
    }
}
