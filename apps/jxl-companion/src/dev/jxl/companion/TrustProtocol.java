package dev.jxl.companion;

import dev.jxl.protocol.LocalHttp;
import java.nio.charset.StandardCharsets;

/** Null means admission to the authenticated state/command router. */
final class TrustProtocol {
    interface CredentialStore { boolean save(String key) throws Exception; }
    static final class Reply {
        final String status, json;
        Reply(String status, String json) { this.status = status; this.json = json; }
    }

    private final CredentialStore store;
    private final TrustedSession sessions = new TrustedSession();
    private boolean enrolled;
    private byte[] token;

    TrustProtocol(String credential, boolean enrolled, CredentialStore store) {
        this.store = store;
        this.enrolled = enrolled;
        token = ("Bearer " + credential).getBytes(StandardCharsets.US_ASCII);
    }

    static final long ENROLLMENT_MS = 300000;
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private String manualCode;
    private int manualFailures;
    private long expires;

    synchronized String manualCode(long now) {
        return scanWindowOpen(now) && manualFailures < 5 ? manualCode : null;
    }

    synchronized String regenerate(long now) {
        if (enrolled) return null;
        byte[] random = new byte[24];
        RANDOM.nextBytes(random);
        manualCode = String.format(java.util.Locale.ROOT, "%06d", RANDOM.nextInt(1000000));
        manualFailures = 0;
        String code = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        token = ("Bearer " + code).getBytes(StandardCharsets.US_ASCII);
        expires = now + ENROLLMENT_MS;
        return code;
    }

    synchronized boolean canEnroll() { return !enrolled; }

    synchronized boolean isActiveCode(String code, long now) {
        return !enrolled && code != null && now < expires &&
                java.security.MessageDigest.isEqual(token, ("Bearer " + code).getBytes(StandardCharsets.US_ASCII));
    }

    synchronized boolean scanWindowOpen(long now) { return !enrolled && now < expires; }

    boolean current(LocalHttp request, long now) { return sessions.accepts(request, now); }

    synchronized Reply authorize(LocalHttp request, long now) {
        if ("POST".equals(request.method) && "/v2/enroll".equals(request.target)) {
            if (enrolled || now >= expires) return reply("401 Unauthorized", "{\"error\":\"enrollment_denied\"}");
            String bearer = request.header("authorization");
            if (bearer != null && bearer.matches("Bearer [0-9]{6}")) {
                if (manualCode(now) == null) return limited();
                if (!request.authorized(("Bearer " + manualCode).getBytes(StandardCharsets.US_ASCII))) {
                    manualFailures++;
                    return manualFailures >= 5 ? limited() : reply("401 Unauthorized", "{\"error\":\"enrollment_denied\"}");
                }
            } else if (!request.authorized(token)) {
                return reply("401 Unauthorized", "{\"error\":\"enrollment_denied\"}");
            }
            String key = request.enrollmentKey();
            try {
                if (key == null || !key.matches("[A-Za-z0-9_-]{32}") || request.authorized(("Bearer " + key).getBytes(StandardCharsets.US_ASCII)) || !store.save(key)) return reply("400 Bad Request", "{\"error\":\"invalid_enrollment\"}");
            } catch (Exception failure) {
                return reply("503 Service Unavailable", "{\"error\":\"credential_storage\"}");
            }
            token = ("Bearer " + key).getBytes(StandardCharsets.US_ASCII);
            manualCode = null;
            enrolled = true;
            return reply("200 OK", "{\"enrolled\":true}");
        }
        Reply result;
        if ("POST".equals(request.method) && "/v2/session".equals(request.target)) {
            if (!enrolled || !request.authorized(token)) {
                result = reply("401 Unauthorized", "{\"error\":\"authentication_required\"}");
            } else {
                String session = sessions.issue(now);
                result = session == null ? limited() : reply("200 OK", "{\"session\":\"" + session + "\"}");
            }
        } else if (!sessions.accepts(request, now)) {
            result = reply("401 Unauthorized", "{\"error\":\"session_required\"}");
        } else if ("POST".equals(request.method) && !sessions.consume(request.commandSequence())) {
            result = reply("409 Conflict", "{\"error\":\"invalid_or_replayed_sequence\"}");
        } else if (!sessions.admit("POST".equals(request.method), now)) {
            result = limited();
        } else {
            result = null;
        }
        return result;
    }

    private static Reply reply(String status, String json) { return new Reply(status, json); }
    private static Reply limited() { return reply("429 Too Many Requests", "{\"error\":\"rate_limited\"}"); }
}
