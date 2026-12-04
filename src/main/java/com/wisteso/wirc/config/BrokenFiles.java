package com.wisteso.wirc.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** What to do with a settings file that can't be parsed: keep it, out of the way, and say where. */
final class BrokenFiles {

    private BrokenFiles() {
    }

    /**
     * Renames {@code file} to {@code <name>.broken-<time>} so a later save doesn't overwrite what the
     * user had.
     *
     * @return the exception to throw, naming the new file
     */
    static IOException setAside(Path file, Exception cause) throws IOException {
        Path backup = file.resolveSibling(file.getFileName() + ".broken-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
        return new IOException(file.getFileName() + " couldn't be read (" + cause.getMessage()
                + "). It was renamed to " + backup.getFileName() + ".", cause);
    }
}
