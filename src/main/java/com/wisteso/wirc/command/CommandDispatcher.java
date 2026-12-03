package com.wisteso.wirc.command;

import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.model.Network;
import java.util.List;

/**
 * Runs what the user typed into the Status window. Milestone 3 extends this to channels and
 * direct messages (plain text, /me, /part without arguments, …).
 */
public final class CommandDispatcher {

    private final String defaultQuitMessage;

    public CommandDispatcher(String defaultQuitMessage) {
        this.defaultQuitMessage = defaultQuitMessage;
    }

    public void dispatch(Network network, String input) {
        if (input.isBlank()) {
            return;
        }
        if (!CommandLine.isCommand(input)) {
            warn(network, "This is the Status window, so there's nobody to talk to here."
                    + " Join a channel with /join #channel.");
            return;
        }
        try {
            run(network, CommandLine.parse(input));
        } catch (IllegalArgumentException e) {
            warn(network, e.getMessage());
        }
    }

    private void run(Network network, CommandLine command) {
        IrcSession session = network.session();
        String args = command.args();

        switch (command.name()) {
            case "raw", "quote" -> {
                if (args.isBlank()) {
                    usage(network, "/raw <IRC line>");
                } else {
                    sendParsed(network, args);
                }
            }
            case "connect", "reconnect", "server" -> {
                if (session.state().isActive()) {
                    info(network, "Already connected. Use /disconnect first.");
                } else {
                    session.connect();
                }
            }
            case "disconnect", "quit" -> session.disconnect(args.isBlank() ? defaultQuitMessage : args);
            case "join", "j" -> {
                if (args.isBlank()) {
                    usage(network, "/join <#channel>[,<#channel>…] [<key>]");
                } else {
                    session.send(new IrcMessage(null, null, "JOIN", List.of(args.split("\\s+", 2))));
                }
            }
            case "part", "leave" -> {
                String[] parts = args.split("\\s+", 2);
                if (args.isBlank()) {
                    usage(network, "/part <#channel> [<reason>]");
                } else {
                    session.send(parts.length == 1 ? IrcMessage.of("PART", parts[0]) : IrcMessage.of("PART", parts[0], parts[1]));
                }
            }
            case "nick" -> {
                if (args.isBlank() || args.contains(" ")) {
                    usage(network, "/nick <new nick>");
                } else {
                    session.send(IrcMessage.of("NICK", args));
                }
            }
            case "msg", "notice" -> {
                String[] parts = args.split("\\s+", 2);
                if (parts.length < 2 || parts[1].isEmpty()) {
                    usage(network, "/" + command.name() + " <nick or #channel> <message>");
                } else {
                    session.send(IrcMessage.of(command.name().equals("msg") ? "PRIVMSG" : "NOTICE", parts[0], parts[1]));
                }
            }
            case "me" -> warn(network, "/me only works in a channel or a direct message.");
            case "help" -> info(network, "Commands: /join /part /msg /notice /nick /raw /connect /disconnect /quit."
                    + " Any other /command is sent to the server as-is, e.g. /whois nick.");
            default -> sendParsed(network, command.name() + (args.isEmpty() ? "" : " " + args));
        }
    }

    private void sendParsed(Network network, String line) {
        IrcMessage message;
        try {
            message = IrcMessage.parse(line);
        } catch (IllegalArgumentException e) {
            warn(network, "That isn't a valid IRC line: " + e.getMessage());
            return;
        }
        network.session().send(message);
    }

    private static void usage(Network network, String usage) {
        warn(network, "Usage: " + usage);
    }

    private static void info(Network network, String text) {
        network.status().add(Line.of(LineKind.INFO, text));
    }

    private static void warn(Network network, String text) {
        network.status().add(Line.of(LineKind.WARNING, text));
    }
}
