package com.wisteso.wirc;

import com.wisteso.wirc.ui.MainWindow;
import com.wisteso.wirc.ui.theme.WircDarkLaf;
import javax.swing.SwingUtilities;

/** Starts wIRC. Called by {@link com.wisteso.wirc.launcher.Launcher} once the Java version is known to be fine. */
public final class App {

    public static final String NAME = "wIRC";

    private App() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            WircDarkLaf.setup();
            new MainWindow().setVisible(true);
        });
    }

    /** "2.0" style version from the jar manifest, or "dev" when running from an IDE. */
    public static String version() {
        String v = App.class.getPackage().getImplementationVersion();
        if (v == null) {
            return "dev";
        }
        String[] parts = v.split("[.-]");
        return parts.length >= 2 ? parts[0] + "." + parts[1] : v;
    }

    /** "wIRC 2.0", for places where showing the version makes sense. */
    public static String nameWithVersion() {
        return NAME + " " + version();
    }
}
