package com.wisteso.wirc.irc.session;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Builds the AUTHENTICATE payload for SASL PLAIN (RFC 4616), split the way IRC requires. */
final class SaslPlain {

    /** IRC limits each AUTHENTICATE line to 400 bytes of base64. */
    static final int CHUNK = 400;

    private SaslPlain() {
    }

    /**
     * The parameters of the AUTHENTICATE lines to send, in order. A final "+" is added when the
     * payload is an exact multiple of 400 bytes, so the server knows it's complete.
     */
    static List<String> responseLines(String account, String password) {
        byte[] payload = (account + '\0' + account + '\0' + password).getBytes(StandardCharsets.UTF_8);
        String encoded = Base64.getEncoder().encodeToString(payload);
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < encoded.length(); i += CHUNK) {
            lines.add(encoded.substring(i, Math.min(encoded.length(), i + CHUNK)));
        }
        if (encoded.length() % CHUNK == 0) {
            lines.add("+");
        }
        return lines;
    }
}
