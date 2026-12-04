package com.wisteso.wirc;

import com.wisteso.wirc.config.NetworkSettings;
import com.wisteso.wirc.config.NetworkStore;
import com.wisteso.wirc.config.Settings;
import com.wisteso.wirc.config.SettingsStore;
import com.wisteso.wirc.core.ClientInfo;
import com.wisteso.wirc.ui.MainWindow;
import com.wisteso.wirc.ui.theme.WircDarkLaf;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/** Starts wIRC. Called by {@link com.wisteso.wirc.launcher.Launcher} once the Java version is known to be fine. */
public final class App {

    private App() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            WircDarkLaf.setup();
            List<String> problems = new ArrayList<>();
            SettingsStore settingsStore = SettingsStore.standard();
            Settings prefs = Settings.defaults();
            try {
                prefs = settingsStore.load();
            } catch (IOException e) {
                problems.add(e.getMessage());
            }
            NetworkStore store = NetworkStore.standard();
            List<NetworkSettings> saved = List.of();
            try {
                saved = store.load();
            } catch (IOException e) {
                problems.add(e.getMessage());
            }
            MainWindow window = new MainWindow(store, saved, settingsStore, prefs);
            window.setVisible(true);
            if (!problems.isEmpty()) {
                JOptionPane.showMessageDialog(window, String.join("\n\n", problems), ClientInfo.NAME,
                        JOptionPane.WARNING_MESSAGE);
            }
        });
    }
}
