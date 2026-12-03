package com.wisteso.wirc.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reads and writes {@code networks.json}: the saved networks, in server-rail order. The file holds
 * passwords in plain text, so it's written readable by the current user only.
 */
public final class NetworkStore {

    /** The file's top level. {@code version} lets later versions of wIRC convert older files. */
    private record NetworksFile(int version, List<NetworkSettings> networks) {
    }

    private static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;

    public NetworkStore(Path file) {
        this.file = file;
    }

    /** {@code networks.json} in the wIRC folder. */
    public static NetworkStore standard() {
        return new NetworkStore(WircHome.directory().resolve("networks.json"));
    }

    public Path file() {
        return file;
    }

    /**
     * The saved networks; none if the file doesn't exist yet.
     *
     * @throws IOException if the file can't be read or isn't valid. The broken file is renamed first
     *                     (see the message), so saving later doesn't overwrite what the user had.
     */
    public List<NetworkSettings> load() throws IOException {
        String json;
        try {
            json = Files.readString(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return List.of();
        }
        try {
            NetworksFile parsed = GSON.fromJson(json, NetworksFile.class);
            if (parsed == null || parsed.networks() == null) {
                return List.of();
            }
            return new ArrayList<>(parsed.networks().stream().filter(Objects::nonNull).toList());
        } catch (JsonParseException e) {
            Path backup = file.resolveSibling(file.getFileName() + ".broken-"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
            throw new IOException(file.getFileName() + " couldn't be read (" + e.getMessage()
                    + "). It was renamed to " + backup.getFileName() + ".", e);
        }
    }

    public void save(List<NetworkSettings> networks) throws IOException {
        PrivateFiles.write(file, GSON.toJson(new NetworksFile(VERSION, List.copyOf(networks))) + System.lineSeparator());
    }
}
