package com.wisteso.wirc.irc.protocol;

/** Numeric replies wIRC handles specially. See https://modern.ircdocs.horse/ for the full list. */
public final class Numerics {

    public static final String RPL_WELCOME = "001";
    public static final String RPL_ISUPPORT = "005";

    public static final String RPL_MOTD = "372";
    public static final String RPL_MOTDSTART = "375";
    public static final String RPL_ENDOFMOTD = "376";
    public static final String ERR_NOMOTD = "422";

    public static final String ERR_ERRONEUSNICKNAME = "432";
    public static final String ERR_NICKNAMEINUSE = "433";
    public static final String ERR_NICKCOLLISION = "436";
    public static final String ERR_UNAVAILRESOURCE = "437";

    public static final String RPL_LOGGEDIN = "900";
    public static final String RPL_LOGGEDOUT = "901";
    public static final String ERR_NICKLOCKED = "902";
    public static final String RPL_SASLSUCCESS = "903";
    public static final String ERR_SASLFAIL = "904";
    public static final String ERR_SASLTOOLONG = "905";
    public static final String ERR_SASLABORTED = "906";
    public static final String ERR_SASLALREADY = "907";
    public static final String RPL_SASLMECHS = "908";

    private Numerics() {
    }

    /** True for 4xx and 5xx numerics, which report errors. */
    public static boolean isError(String numeric) {
        return numeric.length() == 3 && (numeric.charAt(0) == '4' || numeric.charAt(0) == '5');
    }
}
