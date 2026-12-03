package com.wisteso.wirc.irc.protocol;

import java.util.ArrayList;
import java.util.List;

/**
 * One mode being set or unset, e.g. {@code +o kestrel}.
 *
 * @param argument the mode's argument, or null if it has none
 */
public record ModeChange(boolean adding, char mode, String argument) {

    /**
     * Splits the parameters of a channel MODE message ({@code +ov-k nick1 nick2 key}, everything after the
     * channel name) into single changes. Which modes take an argument comes from ISUPPORT CHANMODES and PREFIX.
     */
    public static List<ModeChange> parse(List<String> params, ISupport isupport) {
        List<ModeChange> changes = new ArrayList<>();
        if (params.isEmpty()) {
            return changes;
        }
        List<String> types = isupport.chanModes();
        String prefixModes = isupport.prefix().modes();
        String modes = params.getFirst();
        int argIndex = 1;
        boolean adding = true;
        for (int i = 0; i < modes.length(); i++) {
            char c = modes.charAt(i);
            if (c == '+' || c == '-') {
                adding = c == '+';
                continue;
            }
            boolean takesArgument = prefixModes.indexOf(c) >= 0
                    || types.get(0).indexOf(c) >= 0
                    || types.get(1).indexOf(c) >= 0
                    || (adding && types.get(2).indexOf(c) >= 0);
            String argument = takesArgument && argIndex < params.size() ? params.get(argIndex++) : null;
            changes.add(new ModeChange(adding, c, argument));
        }
        return changes;
    }
}
