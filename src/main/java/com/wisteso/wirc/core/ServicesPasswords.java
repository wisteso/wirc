package com.wisteso.wirc.core;

import java.util.Locale;

/**
 * Hides passwords in messages the user sends to NickServ, so "/msg NickServ IDENTIFY me secret"
 * doesn't leave the password on screen (or, later, in the logs).
 */
public final class ServicesPasswords {

    static final String MASK = "••••••••";

    private ServicesPasswords() {
    }

    public static String mask(String target, String text) {
        if (!target.equalsIgnoreCase("NickServ")) {
            return text;
        }
        String[] words = text.strip().split(" +");
        String command = words[0].toUpperCase(Locale.ROOT);
        int secret = switch (command) {
            case "IDENTIFY", "ID", "GHOST", "REGAIN", "RECOVER", "RELEASE" -> words.length >= 2 ? words.length - 1 : -1;
            case "REGISTER" -> words.length >= 2 ? 1 : -1;
            default -> -1;
        };
        // GHOST/REGAIN/… take an optional password after the nick: only mask when it's there.
        if (secret < 0 || (secret == 1 && !command.startsWith("ID") && !command.equals("REGISTER"))) {
            return text;
        }
        words[secret] = MASK;
        return String.join(" ", words);
    }
}
