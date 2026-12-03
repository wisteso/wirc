package com.wisteso.wirc.launcher;

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import javax.swing.JOptionPane;

/**
 * Entry point of the jar. This class is compiled for Java 8 so that it can run on old Java
 * installations and explain the problem, instead of failing with UnsupportedClassVersionError.
 * <p>
 * Keep it tiny: it must not reference any other wIRC class directly.
 */
public final class Launcher {

    static final int REQUIRED_JAVA = 25;
    static final String APP_CLASS = "com.wisteso.wirc.App";
    static final String DOWNLOAD_URL = "https://adoptium.net/temurin/releases/?version=" + REQUIRED_JAVA;

    private Launcher() {
    }

    public static void main(String[] args) throws Throwable {
        if (javaFeatureVersion() >= REQUIRED_JAVA) {
            startApp(args);
        } else {
            reportOldJava();
            System.exit(1);
        }
    }

    private static void startApp(String[] args) throws Throwable {
        try {
            Class.forName(APP_CLASS).getMethod("main", String[].class).invoke(null, (Object) args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    static int javaFeatureVersion() {
        String spec = System.getProperty("java.specification.version", "0");
        if (spec.startsWith("1.")) {
            spec = spec.substring(2); // "1.8" -> "8"
        }
        int dot = spec.indexOf('.');
        if (dot >= 0) {
            spec = spec.substring(0, dot);
        }
        try {
            return Integer.parseInt(spec);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void reportOldJava() {
        String message = "wIRC needs Java " + REQUIRED_JAVA + " or newer.\n"
                + "This computer is running Java " + System.getProperty("java.version") + ".";
        System.err.println(message);
        System.err.println("Download Java: " + DOWNLOAD_URL);

        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        Object[] options = {"Download Java", "Close"};
        int choice = JOptionPane.showOptionDialog(null, message, "wIRC",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0 && Desktop.isDesktopSupported()) {
            try {
                Desktop.getDesktop().browse(new URI(DOWNLOAD_URL));
            } catch (Exception e) {
                System.err.println("Could not open a browser: " + e);
            }
        }
    }
}
