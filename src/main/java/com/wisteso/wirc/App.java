package com.wisteso.wirc;

import com.wisteso.wirc.ui.MainWindow;
import com.wisteso.wirc.ui.theme.WircDarkLaf;
import javax.swing.SwingUtilities;

/** Starts wIRC. Called by {@link com.wisteso.wirc.launcher.Launcher} once the Java version is known to be fine. */
public final class App {

    private App() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            WircDarkLaf.setup();
            new MainWindow().setVisible(true);
        });
    }
}
