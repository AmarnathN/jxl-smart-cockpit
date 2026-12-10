package dev.jxl.companion;

import dev.jxl.hardware.Operations;
import dev.jxl.protocol.LocalHttp;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/** One revocable controller credential, one volatile session. Times are monotonic. */
final class TrustedSession {
    private static final long LIFETIME = 10 * 60_000L;
    private final SecureRandom random = new SecureRandom();
    private byte[] bearer;
    private long expires, issueAfter, stateAfter, commandAfter, lastSequence;

    synchronized String issue(long now) {
        if (now < issueAfter) return null;
        byte[] nonce = new byte[32];
        random.nextBytes(nonce);
        String session = Base64.getUrlEncoder().withoutPadding().encodeToString(nonce);
        bearer = ("Bearer " + session).getBytes(StandardCharsets.US_ASCII);
        lastSequence = 0;
        expires = now + LIFETIME;
        issueAfter = now + 2000;
        return session;
    }

    synchronized boolean accepts(LocalHttp request, long now) {
        return bearer != null && now < expires && request.authorized(bearer);
    }

    synchronized boolean consume(long sequence) {
        if (sequence <= lastSequence) return false;
        lastSequence = sequence;
        return true;
    }

    synchronized boolean admit(boolean command, long now) {
        if (now < (command ? commandAfter : stateAfter)) return false;
        if (command) commandAfter = now + 1000;
        else stateAfter = now + 200;
        return true;
    }

    static boolean permits(Operations operation) {
        // Expand only after the source-specific zero-touch qualification passes.
        return operation == Operations.VOLUME || operation == Operations.BT_STATUS;
    }
}
