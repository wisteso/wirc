package com.wisteso.wirc.log;

import com.wisteso.wirc.config.PrivateFiles;
import com.wisteso.wirc.config.WircHome;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.Network;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Writes channels and direct messages to plain-text daily logs (see {@link LogFormat}), and reads
 * the last few messages back when one opens. Status isn't logged.
 * <p>
 * Lines are written in order on one background thread, so the UI never waits for the disk. Reading
 * backlog goes through the same thread, so it sees every line written before it.
 */
public final class ChatLogger implements Network.BufferWatcher {

    /** How long opening a channel may wait for its backlog before showing it without. */
    private static final long BACKLOG_WAIT_MS = 1_500;

    private final Path logs;
    private final ZoneId zone;
    private final Function<Network, String> folderName;
    private final Consumer<String> onError;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(
            Thread.ofVirtual().name("wirc-chat-log").factory());
    private volatile boolean enabled;
    private volatile int backlogLines;
    private volatile boolean errorReported;

    /**
     * @param folderName the folder name for a network's logs; it should stay the same across sessions
     * @param onError    told about the first write failure (on the writer thread), so it can be shown
     */
    public ChatLogger(Path logs, ZoneId zone, Function<Network, String> folderName, Consumer<String> onError) {
        this.logs = logs;
        this.zone = zone;
        this.folderName = folderName;
        this.onError = onError;
    }

    /** {@code logs/} in the wIRC folder. */
    public static Path standardFolder() {
        return WircHome.directory().resolve("logs");
    }

    public Path folder() {
        return logs;
    }

    /**
     * @param enabled      write logs, and show backlog from them
     * @param backlogLines how many messages to load when a channel or direct message opens
     */
    public void configure(boolean enabled, int backlogLines) {
        this.enabled = enabled;
        this.backlogLines = backlogLines;
        if (enabled) {
            errorReported = false; // let a new failure be reported again after the user re-enables logging
        }
    }

    @Override
    public void opened(Network network, Buffer buffer) {
        int count = backlogLines;
        if (!enabled || count <= 0) {
            return;
        }
        Path folder = LogFormat.folder(logs, folderName.apply(network), buffer.name());
        String ownNick = network.session().nick();
        try {
            List<Line> lines = writer.submit(() -> BacklogReader.read(folder, count, zone, ownNick))
                    .get(BACKLOG_WAIT_MS, TimeUnit.MILLISECONDS);
            buffer.addBacklog(lines);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RejectedExecutionException e) {
            // No backlog this time; the channel works the same without it.
        }
    }

    @Override
    public void lineAdded(Network network, Buffer buffer, Line line) {
        if (!enabled || buffer.kind() == Buffer.Kind.STATUS) {
            return;
        }
        Path folder = LogFormat.folder(logs, folderName.apply(network), buffer.name());
        String text = LogFormat.format(line, zone) + System.lineSeparator();
        LocalDate day = LocalDate.ofInstant(line.time(), zone);
        if (!writer.isShutdown()) {
            writer.execute(() -> write(folder, day, text));
        }
    }

    private void write(Path folder, LocalDate day, String text) {
        try {
            if (!Files.isDirectory(folder)) {
                PrivateFiles.createDirectory(logs);
                Files.createDirectories(folder);
            }
            Files.writeString(LogFormat.file(folder, day), text, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException e) {
            if (!errorReported) {
                errorReported = true;
                onError.accept("Couldn't write the chat log in " + folder + ": " + e.getMessage());
            }
        }
    }

    /** Waits briefly for queued lines to reach the disk. Called when wIRC quits. */
    public void flush() {
        writer.shutdown();
        try {
            writer.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
