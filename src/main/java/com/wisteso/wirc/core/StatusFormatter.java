package com.wisteso.wirc.core;

import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.protocol.Numerics;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import java.time.Instant;
import java.util.List;

/** Turns server messages that have no better home into readable lines, mostly for the Status buffer. */
public final class StatusFormatter {

    private StatusFormatter() {
    }

    public static Line format(IrcMessage m) {
        Instant time = m.serverTime().orElseGet(Instant::now);
        String from = m.sourceName();
        return switch (m.command()) {
            case "NOTICE" -> Line.chat(time, LineKind.NOTICE, from.isEmpty() ? "server" : from, m.lastParam(), false, false);
            case "INVITE" -> Line.system(time, LineKind.INFO, from + " invited you to " + m.param(1));
            case "MODE" -> Line.system(time, LineKind.INFO,
                    from + " sets mode " + String.join(" ", rest(m.params(), 1)) + " on " + m.param(0));
            case "ERROR" -> Line.system(time, LineKind.WARNING, m.lastParam());
            default -> m.isNumeric() ? numeric(m, time) : Line.system(time, LineKind.SERVER,
                    (from.isEmpty() ? "" : from + " ") + m.command() + " " + String.join(" ", m.params()));
        };
    }

    private static Line numeric(IrcMessage m, Instant time) {
        // The first parameter of a numeric is our own nick, which isn't worth showing.
        String text = String.join(" ", rest(m.params(), 1));
        if (m.command().equals(Numerics.RPL_MOTD) && text.startsWith("- ")) {
            text = text.substring(2);
        }
        LineKind kind = Numerics.isError(m.command()) ? LineKind.WARNING : LineKind.SERVER;
        return Line.system(time, kind, text);
    }

    static List<String> rest(List<String> params, int from) {
        return params.size() > from ? params.subList(from, params.size()) : List.of();
    }
}
