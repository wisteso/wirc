package com.wisteso.wirc.core;

/** The client's name and version, as shown to the user and sent in CTCP VERSION replies. */
public final class ClientInfo {

    public static final String NAME = "wIRC";
    public static final String URL = "https://github.com/wisteso/wirc";

    private ClientInfo() {
    }

    /** "2.0" style version from the jar manifest, or "dev" when running from an IDE. */
    public static String version() {
        String v = ClientInfo.class.getPackage().getImplementationVersion();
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
