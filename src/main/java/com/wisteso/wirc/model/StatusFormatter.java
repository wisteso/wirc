package com.wisteso.wirc.model;

import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.protocol.Numerics;
import java.time.Instant;
import java.util.List;

/** Turns server messages into readable lines for the Status buffer. */
public final class StatusFormatter {

    private static final char CTCP = '\u0001';

    private StatusFormatter() {
    }

    public static Line format(IrcMessage m) {
        Instant time = m.serverTime().orElseGet(Instant::now);
        String from = m.sourceName();
        return switch (m.command()) {
            case "NOTICE" -> new Line(time, LineKind.NOTICE,
                    "-" + (from.isEmpty() ? "server" : from) + "- " + m.lastParam());
            case "PRIVMSG" -> new Line(time, LineKind.MESSAGE, privmsg(from, m.param(0), m.param(1)));
            case "JOIN" -> new Line(time, LineKind.INFO, from + " joined " + m.param(0));
            case "PART" -> new Line(time, LineKind.INFO, from + " left " + m.param(0) + reason(m, 1));
            case "QUIT" -> new Line(time, LineKind.INFO, from + " quit" + reason(m, 0));
            case "NICK" -> new Line(time, LineKind.INFO, from + " is now known as " + m.param(0));
            case "KICK" -> new Line(time, LineKind.INFO,
                    m.param(1) + " was kicked from " + m.param(0) + " by " + from + reason(m, 2));
            case "TOPIC" -> new Line(time, LineKind.INFO,
                    from + " changed the topic of " + m.param(0) + " to: " + m.param(1));
            case "MODE" -> new Line(time, LineKind.INFO,
                    from + " sets mode " + String.join(" ", rest(m.params(), 1)) + " on " + m.param(0));
            case "INVITE" -> new Line(time, LineKind.INFO, from + " invited you to " + m.param(1));
            case "ERROR" -> new Line(time, LineKind.WARNING, m.lastParam());
            default -> m.isNumeric() ? numeric(m, time) : new Line(time, LineKind.SERVER,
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
        return new Line(time, kind, text);
    }

    /** Interim (milestone 2): channel and private messages are shown in Status with their target. */
    private static String privmsg(String from, String target, String text) {
        if (text.length() >= 2 && text.charAt(0) == CTCP) {
            String ctcp = text.substring(1, text.charAt(text.length() - 1) == CTCP ? text.length() - 1 : text.length());
            if (ctcp.startsWith("ACTION ")) {
                return "[" + target + "] * " + from + " " + ctcp.substring(7);
            }
            return from + " sent a CTCP " + ctcp.split(" ", 2)[0] + " request";
        }
        return "[" + target + "] <" + from + "> " + text;
    }

    private static String reason(IrcMessage m, int index) {
        String reason = m.paramCount() > index ? m.param(index) : "";
        return reason.isEmpty() ? "" : " (" + reason + ")";
    }

    private static List<String> rest(List<String> params, int from) {
        return params.size() > from ? params.subList(from, params.size()) : List.of();
    }
}
