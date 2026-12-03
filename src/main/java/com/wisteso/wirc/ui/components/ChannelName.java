package com.wisteso.wirc.ui.components;

/**
 * A channel name split for display: the leading '#'s, drawn faint, and the rest. "#java" shows as
 * "# java" and "##chat" (a Libera "community" channel) as "## chat".
 */
public record ChannelName(String prefix, String rest) {

    public static ChannelName split(String name) {
        int i = 0;
        while (i < name.length() - 1 && name.charAt(i) == '#') {
            i++;
        }
        return new ChannelName(name.substring(0, i), name.substring(i));
    }
}
