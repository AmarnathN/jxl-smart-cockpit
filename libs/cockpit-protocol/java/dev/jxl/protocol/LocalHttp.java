package dev.jxl.protocol;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class LocalHttp {
    public final String method, target;
    private final Map<String, String> headers;

    private LocalHttp(String method, String target, Map<String, String> headers) {
        this.method = method;
        this.target = target;
        this.headers = headers;
    }

    public static boolean privateAddress(InetAddress address) {
        return address instanceof Inet4Address && address.isSiteLocalAddress();
    }

    public long commandSequence() {
        String sequence = headers.get("x-cockpit-sequence");
        if (sequence == null || !sequence.matches("[1-9][0-9]{0,14}")) return 0;
        return Long.parseLong(sequence);
    }

    public String header(String name) { return headers.get(name); }

    public LocalHttp withBrowserCredential(String target, String bearer, String candidate) {
        Map<String,String> copy = new HashMap<>(headers);
        copy.put("authorization", "Bearer " + bearer);
        copy.remove("x-cockpit-device-key");
        if (candidate != null) copy.put("x-cockpit-device-key", candidate);
        return new LocalHttp(method, target, copy);
    }

    public String enrollmentKey() { return headers.get("x-cockpit-device-key"); }

    public boolean authorized(byte[] expected) {
        String actual = headers.get("authorization");
        return actual != null && MessageDigest.isEqual(expected, actual.getBytes(StandardCharsets.US_ASCII));
    }

    public static LocalHttp read(InputStream input, long deadlineNanos) throws IOException {
        return read(input, deadlineNanos, false);
    }

    public static final int QR_SIDE = 384;
    public static final int QR_BYTES = QR_SIDE * QR_SIDE;

    public static LocalHttp read(InputStream input, long deadlineNanos, boolean browser) throws IOException {
        String[] first = line(input, deadlineNanos).split(" ", -1);
        if (first.length != 3 || !first[2].equals("HTTP/1.1")
                || !(first[0].equals("GET") || first[0].equals("POST")) || !first[1].startsWith("/")) {
            throw new IOException("Invalid request line");
        }
        Map<String, String> headers = new HashMap<>();
        for (int i = 0; i < 24; i++) {
            String field = line(input, deadlineNanos);
            if (field.isEmpty()) {
                String length = headers.get("content-length");
                boolean qr = browser && "POST".equals(first[0]) && "/web/scan".equals(first[1])
                        && Integer.toString(QR_BYTES).equals(length);
                if (headers.containsKey("transfer-encoding") || (!qr && length != null && !length.equals("0"))) {
                    throw new IOException("Request body is unsupported");
                }
                return new LocalHttp(first[0], first[1], headers);
            }
            int colon = field.indexOf(':');
            if (colon <= 0 || !field.substring(0, colon).matches("[A-Za-z0-9-]+")) {
                throw new IOException("Invalid header");
            }
            String name = field.substring(0, colon).toLowerCase(Locale.US);
            if (headers.put(name, field.substring(colon + 1).trim()) != null) {
                throw new IOException("Duplicate header");
            }
        }
        throw new IOException("Too many headers");
    }

    private static String line(InputStream input, long deadline) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        while (bytes.size() < 768 && System.nanoTime() < deadline) {
            int value = input.read();
            if (value == '\r' && input.read() == '\n') {
                return new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
            }
            if (value < 32 || value > 126) throw new IOException("Invalid line");
            bytes.write(value);
        }
        throw new IOException("Header limit exceeded");
    }
}
