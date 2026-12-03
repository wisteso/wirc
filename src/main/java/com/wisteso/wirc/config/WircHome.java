package com.wisteso.wirc.config;

import java.nio.file.Path;

/** Where wIRC keeps its files: {@code ~/.wirc}, or the folder given with {@code -Dwirc.home=...}. */
public final class WircHome {

    private WircHome() {
    }

    public static Path directory() {
        String override = System.getProperty("wirc.home");
        if (override != null && !override.isBlank()) {
            return Path.of(override);
        }
        return Path.of(System.getProperty("user.home"), ".wirc");
    }
}
