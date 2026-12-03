package com.wisteso.wirc.command;

import com.wisteso.wirc.irc.protocol.Ctcp;
import com.wisteso.wirc.irc.protocol.IrcMessage;
import com.wisteso.wirc.irc.session.IrcSession;
import com.wisteso.wirc.model.Buffer;
import com.wisteso.wirc.model.Channel;
import com.wisteso.wirc.model.Line;
import com.wisteso.wirc.model.LineKind;
import com.wisteso.wirc.model.Network;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs what the user typed: plain text is sent to the current channel or direct message, and
 * /commands do what they say. Anything unknown is passed to the server as-is (/whois nick → WHOIS nick).
 */
public final class CommandDispatcher {

    private static final String HELP = "Commands: /join /part /close /query /msg /me /notice /nick /topic /away /back"
            + " /op /deop /voice /devoice /kick /raw /connect /disconnect /quit."
            + " Any other /command is sent to the server as-is, e.g. /whois nick.";

    private final String defaultQuitMessage;

    public CommandDispatcher(String defaultQuitMessage) {
        this.defaultQuitMessage = defaultQuitMessage;
    }

    /**
     * @param buffer the buffer the user typed into
     */
    public void dispatch(Network network, Buffer buffer, String input) {
        if (input.isBlank()) {
            return;
        }
        try {
            if (CommandLine.isCommand(input)) {
                run(new Context(network, buffer), CommandLine.parse(input));
            } else {
                say(new Context(network, buffer), input.startsWith("//") ? input.substring(1) : input);
            }
        } catch (IllegalArgumentException e) {
            warn(buffer, e.getMessage());
        }
    }

    private record Context(Network network, Buffer buffer) {
        IrcSession session() {
            return network.session();
        }

        /** The current channel, or null outside channels. */
        Channel channel() {
            return buffer instanceof Channel c ? c : null;
        }
    }

    private void run(Context ctx, CommandLine command) {
        String args = command.args();
        IrcSession session = ctx.session();
        switch (command.name()) {
            case "me" -> {
                if (args.isBlank()) {
                    usage(ctx, "/me <action>");
                } else if (checkCanTalk(ctx)) {
                    sendSplit(ctx, ctx.buffer().name(), args, true);
                }
            }
            case "msg", "privmsg" -> {
                String[] parts = args.split("\\s+", 2);
                if (parts.length < 2 || parts[1].isBlank()) {
                    usage(ctx, "/msg <nick or #channel> <message>");
                } else {
                    sendSplit(ctx, parts[0], parts[1], false);
                }
            }
            case "query", "q" -> {
                String[] parts = args.split("\\s+", 2);
                if (args.isBlank() || ctx.network().isChannelName(parts[0])) {
                    usage(ctx, "/query <nick> [<message>]");
                    return;
                }
                Buffer query = ctx.network().queryOrCreate(parts[0]);
                ctx.network().requestSelect(query);
                if (parts.length == 2 && !parts[1].isBlank()) {
                    sendSplit(ctx, parts[0], parts[1], false);
                }
            }
            case "notice" -> {
                String[] parts = args.split("\\s+", 2);
                if (parts.length < 2 || parts[1].isBlank()) {
                    usage(ctx, "/notice <nick or #channel> <message>");
                } else {
                    session.send(IrcMessage.of("NOTICE", parts[0], parts[1]));
                }
            }
            case "join", "j" -> {
                String[] parts = args.split("\\s+", 2);
                if (args.isBlank()) {
                    if (ctx.channel() != null && !ctx.channel().isJoined()) {
                        join(ctx, ctx.channel().name(), null); // rejoin after a kick
                    } else {
                        usage(ctx, "/join <#channel>[,<#channel>…] [<key>]");
                    }
                } else {
                    join(ctx, parts[0], parts.length > 1 ? parts[1] : null);
                }
            }
            case "part", "leave" -> part(ctx, args);
            case "close" -> close(ctx);
            case "topic" -> topic(ctx, args);
            case "nick" -> {
                if (args.isBlank() || args.contains(" ")) {
                    usage(ctx, "/nick <new nick>");
                } else {
                    session.send(IrcMessage.of("NICK", args));
                }
            }
            case "away" -> session.send(args.isBlank() ? IrcMessage.of("AWAY", "Away") : IrcMessage.of("AWAY", args));
            case "back" -> session.send(IrcMessage.of("AWAY"));
            case "op" -> memberMode(ctx, command.name(), "+o", args);
            case "deop" -> memberMode(ctx, command.name(), "-o", args);
            case "voice" -> memberMode(ctx, command.name(), "+v", args);
            case "devoice" -> memberMode(ctx, command.name(), "-v", args);
            case "kick" -> kick(ctx, args);
            case "raw", "quote" -> {
                if (args.isBlank()) {
                    usage(ctx, "/raw <IRC line>");
                } else if (session.send(IrcMessage.parse(args))) {
                    ctx.network().status().add(Line.system(LineKind.OUTGOING, "→ " + args));
                }
            }
            case "connect", "reconnect", "server" -> {
                if (session.state().isActive()) {
                    info(ctx.buffer(), "Already connected. Use /disconnect first.");
                } else {
                    session.connect();
                }
            }
            case "disconnect", "quit" -> session.disconnect(args.isBlank() ? defaultQuitMessage : args);
            case "help" -> info(ctx.buffer(), HELP);
            default -> session.send(IrcMessage.parse(command.name() + (args.isEmpty() ? "" : " " + args)));
        }
    }

    private void say(Context ctx, String text) {
        if (ctx.buffer().kind() == Buffer.Kind.STATUS) {
            warn(ctx.buffer(), "This is the Status window, so there's nobody to talk to here."
                    + " Join a channel with /join #channel.");
            return;
        }
        if (checkCanTalk(ctx)) {
            sendSplit(ctx, ctx.buffer().name(), text, false);
        }
    }

    private boolean checkCanTalk(Context ctx) {
        if (ctx.buffer().kind() == Buffer.Kind.STATUS) {
            warn(ctx.buffer(), "That only works in a channel or a direct message.");
            return false;
        }
        Channel channel = ctx.channel();
        if (channel != null && !channel.isJoined()) {
            warn(channel, "You're not in " + channel.name() + ". Use /join to go back in.");
            return false;
        }
        return true;
    }

    private void sendSplit(Context ctx, String target, String text, boolean action) {
        IrcSession session = ctx.session();
        int overhead = action ? "\u0001ACTION \u0001".length() : 0;
        int max = MessageSplitter.maxTextBytes("PRIVMSG", target, session.nick(), overhead);
        for (String part : MessageSplitter.split(text, max)) {
            session.send(IrcMessage.of("PRIVMSG", target, action ? Ctcp.action(part) : part));
        }
    }

    private void join(Context ctx, String channels, String key) {
        String names = withChannelPrefix(ctx, channels);
        ctx.network().expectJoin(names);
        ctx.session().send(key == null ? IrcMessage.of("JOIN", names) : IrcMessage.of("JOIN", names, key));
    }

    /** "/join java" means "/join #java". */
    private static String withChannelPrefix(Context ctx, String channels) {
        StringBuilder sb = new StringBuilder();
        for (String name : channels.split(",")) {
            if (name.isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(',');
            }
            sb.append(ctx.network().isChannelName(name) ? name : "#" + name);
        }
        return sb.toString();
    }

    private void part(Context ctx, String args) {
        String[] parts = args.split("\\s+", 2);
        String name;
        String reason;
        if (!args.isBlank() && ctx.network().isChannelName(parts[0])) {
            name = parts[0];
            reason = parts.length > 1 ? parts[1] : "";
        } else if (ctx.channel() != null) {
            name = ctx.channel().name();
            reason = args;
        } else {
            usage(ctx, "/part [<#channel>] [<reason>]");
            return;
        }
        Channel channel = ctx.network().channel(name);
        if (channel != null && !channel.isJoined()) {
            if (channel.isPinned()) {
                warn(ctx.buffer(), "You're not in " + channel.name() + ". Unpin it to remove it from the list.");
            } else {
                ctx.network().remove(channel); // not in it anyway: just close it
            }
            return;
        }
        ctx.session().send(reason.isBlank() ? IrcMessage.of("PART", name) : IrcMessage.of("PART", name, reason));
    }

    private void close(Context ctx) {
        switch (ctx.buffer().kind()) {
            case STATUS -> warn(ctx.buffer(), "The Status window can't be closed. Remove the network instead.");
            case CHANNEL -> part(ctx, "");
            case QUERY -> ctx.network().remove(ctx.buffer());
        }
    }

    private void topic(Context ctx, String args) {
        String[] parts = args.split("\\s+", 2);
        if (!args.isBlank() && ctx.network().isChannelName(parts[0])) {
            ctx.session().send(parts.length > 1 ? IrcMessage.of("TOPIC", parts[0], parts[1]) : IrcMessage.of("TOPIC", parts[0]));
        } else if (ctx.channel() != null) {
            String name = ctx.channel().name();
            ctx.session().send(args.isBlank() ? IrcMessage.of("TOPIC", name) : IrcMessage.of("TOPIC", name, args));
        } else {
            usage(ctx, "/topic [<#channel>] [<new topic>]");
        }
    }

    /** /op, /voice and friends: one MODE line for all the given nicks, e.g. "MODE #c +oo a b". */
    private void memberMode(Context ctx, String commandName, String mode, String args) {
        if (ctx.channel() == null || args.isBlank()) {
            usage(ctx, "/" + commandName + " <nick> [<nick>…] (in a channel)");
            return;
        }
        List<String> nicks = List.of(args.strip().split("\\s+"));
        List<String> params = new ArrayList<>();
        params.add(ctx.channel().name());
        params.add(mode.charAt(0) + String.valueOf(mode.charAt(1)).repeat(nicks.size()));
        params.addAll(nicks);
        ctx.session().send(new IrcMessage(null, null, "MODE", params));
    }

    private void kick(Context ctx, String args) {
        String[] parts = args.split("\\s+", 2);
        if (ctx.channel() == null || args.isBlank()) {
            usage(ctx, "/kick <nick> [<reason>] (in a channel)");
            return;
        }
        String name = ctx.channel().name();
        ctx.session().send(parts.length > 1 ? IrcMessage.of("KICK", name, parts[0], parts[1]) : IrcMessage.of("KICK", name, parts[0]));
    }

    private static void usage(Context ctx, String usage) {
        warn(ctx.buffer(), "Usage: " + usage);
    }

    private static void info(Buffer buffer, String text) {
        buffer.add(Line.system(LineKind.INFO, text));
    }

    private static void warn(Buffer buffer, String text) {
        buffer.add(Line.system(LineKind.WARNING, text));
    }
}
