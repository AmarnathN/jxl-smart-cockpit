package dev.jxl.companion;

import dev.jxl.protocol.LocalHttp;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/** Same-origin page and cookie adapter. All device operations still enter TrustProtocol. */
final class BrowserDashboard {
    interface Assets { InputStream open(String path) throws IOException; }
    interface Router { TrustProtocol.Reply route(LocalHttp request); }
    private static final String COOKIE = "jxl_web_device";
    private static final SecureRandom RNG = new SecureRandom();
    private final String host;
    private final Assets assets;

    BrowserDashboard(String host, Assets assets) { this.host = host; this.assets = assets; }

    private long nextScan;
    private synchronized boolean admitScan(long now) {
        if (now < nextScan) return false;
        nextScan = now + 1500;
        return true;
    }

    void scan(LocalHttp req, InputStream input, OutputStream out, TrustProtocol authority,
              String endpoint, String fingerprint, java.util.function.LongSupplier elapsed) throws IOException {
        String status = "403 Forbidden", json = "{\"error\":\"scan_denied\"}";
        if (host.equals(req.header("host")) && (req.header("origin") == null || ("https://" + host).equals(req.header("origin")))
                && "1".equals(req.header("x-cockpit-web")) && "POST".equals(req.method)
                && "/web/scan".equals(req.target) && "application/octet-stream".equals(req.header("content-type"))
                && Integer.toString(LocalHttp.QR_BYTES).equals(req.header("content-length"))) {
            if (!authority.scanWindowOpen(elapsed.getAsLong())) {
                String reason = authority.canEnroll() ? "enrollment_closed" : "already_paired";
                respond(out, status, "application/json", "", bytes("{\"error\":\"" + reason + "\"}"));
                return;
            }
            if (!admitScan(elapsed.getAsLong())) {
                respond(out, "429 Too Many Requests", "application/json", "", bytes("{\"error\":\"retry_later\"}"));
                return;
            }
            byte[] pixels = new byte[LocalHttp.QR_BYTES];
            long deadline = elapsed.getAsLong() + 4000;
            for (int pos = 0; pos < pixels.length;) {
                int count = input.read(pixels, pos, pixels.length - pos);
                if (count <= 0 || elapsed.getAsLong() >= deadline) throw new IOException("Incomplete scan");
                pos += count;
            }
            status = "422 Unprocessable Entity"; json = "{\"error\":\"invalid_qr\"}";
            try {
                int side = LocalHttp.QR_SIDE;
                com.google.zxing.LuminanceSource image = new com.google.zxing.PlanarYUVLuminanceSource(
                        pixels, side, side, 0, 0, side, side, false);
                String qr = new com.google.zxing.qrcode.QRCodeReader().decode(new com.google.zxing.BinaryBitmap(
                        new com.google.zxing.common.HybridBinarizer(image))).getText();
                // Accept only the exact enrollment format emitted by this Companion identity.
                json = "{\"error\":\"wrong_qr\"}";
                String prefix = EnrollmentQr.prefix(endpoint, fingerprint);
                if (qr.startsWith(prefix) && qr.substring(prefix.length()).matches("[A-Za-z0-9_-]{32}\",\"expiresAt\":[0-9]{13}\\}")) {
                    String code = qr.substring(prefix.length(), prefix.length() + 32);
                    json = "{\"error\":\"inactive_code\"}";
                    long expires = Long.parseLong(qr.substring(qr.length() - 14, qr.length() - 1));
                    if (expires > System.currentTimeMillis() && authority.isActiveCode(code, elapsed.getAsLong())) {
                        status = "200 OK"; json = "{\"token\":\"" + code + "\"}";
                    }
                }
            } catch (com.google.zxing.ReaderException unreadable) { /* Return the generic scan error. */ }
        }
        respond(out, status, "application/json", "", bytes(json));
    }

    void serve(LocalHttp req, OutputStream out, Router router) throws IOException {
        String status = "403 Forbidden", type = "application/json", cookie = "";
        byte[] data = bytes("{\"error\":\"browser_request_denied\"}");
        boolean originOk = req.header("origin") == null || ("https://" + host).equals(req.header("origin"));
        if (host.equals(req.header("host")) && originOk) {
            String path = req.target;
            if ("GET".equals(req.method) && path.matches("/(|index\\.html|(sound|cockpit|destinations|vehicle)\\.css|(dashboard|companion|sound|vehicle)\\.js|(compass|record)\\.svg)")) {
                String file = path.equals("/") ? "index.html" : path.substring(1);
                type = file.endsWith(".js") ? "application/javascript" : file.endsWith(".css") ? "text/css"
                        : file.endsWith(".svg") ? "image/svg+xml" : "text/html; charset=utf-8";
                try (InputStream source = assets.open(file)) {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] chunk = new byte[4096];
                    int count;
                    while ((count = source.read(chunk)) != -1) buffer.write(chunk, 0, count);
                    data = buffer.toByteArray();
                    status = "200 OK";
                }
            } else if ("1".equals(req.header("x-cockpit-web"))) {
                boolean post = "POST".equals(req.method);
                TrustProtocol.Reply result = null;
                String key = credential(req.header("cookie"));
                if (post && path.equals("/web/enroll") && key == null) {
                    String code = req.header("x-enrollment-code");
                    if (code != null && code.matches("(?:[0-9]{6}|[A-Za-z0-9_-]{32})")) {
                        byte[] random = new byte[24]; RNG.nextBytes(random);
                        String candidate = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
                        result = router.route(req.withBrowserCredential("/v2/enroll", code, candidate));
                        if ("200 OK".equals(result.status)) cookie = setCookie(candidate, 31536000);
                    }
                } else if (post && path.equals("/web/session")) {
                    result = key == null ? new TrustProtocol.Reply("401 Unauthorized","{\"error\":\"no_pairing\"}")
                        : router.route(req.withBrowserCredential("/v2/session", key, null));
                    if (result.status.startsWith("401")) cookie = setCookie("", 0);
                } else if ((post && path.matches("/v2/command/(VOLUME|BT_STATUS)"))
                        || (post && path.matches("/v2/parked/(STEP_UP|MUTE|RESTORE|ACK_RESTORED)/[2-8]"))
                        || (post && path.matches("/v2/controls/simulated/[0-9]{1,15}/(volume|mute|preset|band[0-4]|balance|fade|zone)/-?[0-9]{1,2}"))
                        || ("GET".equals(req.method) && path.equals("/v2/state"))) {
                    result = router.route(req);
                }
                if (result != null) { status = result.status; data = bytes(result.json); }
            }
        }
        respond(out, status, type, cookie, data);
    }

    private static void respond(OutputStream out, String status, String type, String cookie, byte[] data) throws IOException {
        String headers = "HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nCache-Control: no-store"
                + "\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer"
                + "\r\nContent-Security-Policy: default-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none';"
                + " frame-ancestors 'none'; img-src 'self' blob:; media-src 'self' blob:; style-src 'self' 'unsafe-inline'; form-action https://www.google.com"
                + cookie + "\r\nConnection: close\r\nContent-Length: " + data.length + "\r\n\r\n";
        out.write(bytes(headers)); out.write(data); out.flush();
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static String setCookie(String key, int age) {
        return "\r\nSet-Cookie: " + COOKIE + "=" + key + "; Path=/web; Secure; HttpOnly; SameSite=Strict; Max-Age=" + age;
    }
    private static String credential(String cookies) {
        if (cookies != null) for (String part : cookies.split(";")) {
            String value = part.trim();
            if (value.matches(COOKIE + "=[A-Za-z0-9_-]{32}")) return value.substring(COOKIE.length()+1);
        }
        return null;
    }
}
