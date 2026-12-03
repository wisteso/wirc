package com.wisteso.wirc.irc.protocol;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server features announced in RPL_ISUPPORT (005) replies, such as NETWORK, PREFIX and CASEMAPPING.
 * Updated by the connection's reader thread and read from the UI thread, hence the concurrent map.
 */
public final class ISupport {

    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    /** Applies an RPL_ISUPPORT message: {@code 005 <nick> TOKEN TOKEN=value -TOKEN :are supported by this server}. */
    public void update(IrcMessage message) {
        List<String> params = message.params();
        for (int i = 1; i < params.size() - 1; i++) {
            apply(params.get(i));
        }
    }

    void apply(String token) {
        if (token.isEmpty()) {
            return;
        }
        if (token.charAt(0) == '-') {
            tokens.remove(token.substring(1).toUpperCase(Locale.ROOT));
            return;
        }
        int eq = token.indexOf('=');
        String key = (eq < 0 ? token : token.substring(0, eq)).toUpperCase(Locale.ROOT);
        String value = eq < 0 ? "" : unescape(token.substring(eq + 1));
        tokens.put(key, value);
    }

    /** The value of a token ("" for tokens without a value), or null if the server didn't send it. */
    public String get(String key) {
        return tokens.get(key.toUpperCase(Locale.ROOT));
    }

    public boolean has(String key) {
        return tokens.containsKey(key.toUpperCase(Locale.ROOT));
    }

    /** The network's name (e.g. "Libera.Chat"), or null if unknown. */
    public String network() {
        String network = tokens.get("NETWORK");
        return network == null || network.isEmpty() ? null : network;
    }

    public CaseMapping caseMapping() {
        return CaseMapping.fromToken(tokens.get("CASEMAPPING"));
    }

    public PrefixModes prefix() {
        return PrefixModes.parse(tokens.get("PREFIX"));
    }

    /**
     * The four CHANMODES groups: list modes (always take an argument), modes that always take one,
     * modes that take one only when set, and modes that never do.
     */
    public List<String> chanModes() {
        String[] groups = tokens.getOrDefault("CHANMODES", "beI,k,l,imnpst").split(",", -1);
        String[] four = {"", "", "", ""};
        for (int i = 0; i < Math.min(4, groups.length); i++) {
            four[i] = groups[i];
        }
        return List.of(four);
    }

    public String channelTypes() {
        return tokens.getOrDefault("CHANTYPES", "#&");
    }

    public boolean isChannel(String target) {
        return !target.isEmpty() && channelTypes().indexOf(target.charAt(0)) >= 0;
    }

    /** ISUPPORT values escape some bytes as {@code \xHH}. */
    static String unescape(String value) {
        if (value.indexOf('\\') < 0) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 3 < value.length() && value.charAt(i + 1) == 'x') {
                try {
                    sb.append((char) Integer.parseInt(value.substring(i + 2, i + 4), 16));
                    i += 3;
                    continue;
                } catch (NumberFormatException ignored) {
                    // not an escape after all; keep the backslash
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
