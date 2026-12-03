package com.wisteso.wirc;

import com.wisteso.wirc.config.NetworkSettings;
import com.wisteso.wirc.config.NetworkStore;
import com.wisteso.wirc.core.ClientInfo;
import com.wisteso.wirc.ui.MainWindow;
import com.wisteso.wirc.ui.theme.WircDarkLaf;
import java.io.IOException;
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
            NetworkStore store = NetworkStore.standard();
            List<NetworkSettings> saved = List.of();
            String problem = null;
            try {
                saved = store.load();
            } catch (IOException e) {
                problem = e.getMessage();
            }
            MainWindow window = new MainWindow(store, saved);
            window.setVisible(true);
            if (problem != null) {
                JOptionPane.showMessageDialog(window, problem, ClientInfo.NAME, JOptionPane.WARNING_MESSAGE);
            }
        });
    }
}
