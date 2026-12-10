package dev.jxl.protocol;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public final class ProtocolChecks {
    private static LocalHttp parse(String request) throws IOException {
        return LocalHttp.read(new ByteArrayInputStream(request.getBytes(StandardCharsets.US_ASCII)),
                System.nanoTime() + TimeUnit.SECONDS.toNanos(1));
    }

    private static void rejects(String input) throws IOException {
        try {
            parse(input);
            throw new AssertionError("Accepted malformed request");
        } catch (IOException expected) {
            // Fail closed.
        }
    }

    public static void main(String[] args) throws Exception {
        LocalHttp request = parse("GET /v1/state HTTP/1.1\r\nHost: 172.18.1.42\r\nAuthorization: Bearer fixture\r\n\r\n");
        assert request.method.equals("GET") && request.target.equals("/v1/state");
        assert request.authorized("Bearer fixture".getBytes(StandardCharsets.US_ASCII));
        assert !request.authorized("Bearer other".getBytes(StandardCharsets.US_ASCII));
        assert !parse("POST /v1/command/VOLUME HTTP/1.1\r\nContent-Length: 0\r\n\r\n")
                .authorized("Bearer fixture".getBytes(StandardCharsets.US_ASCII));
        rejects("GET /v1/state HTTP/1.1\r\nAuthorization: one\r\nauthorization: two\r\n\r\n");
        rejects("POST /v1/command/STEP_UP HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n");
        rejects("POST /v1/command/STEP_UP HTTP/1.1\r\nContent-Length: 1\r\n\r\nx");
        rejects("GET /v1/state HTTP/1.1\n\n");
        rejects("GET /" + new String(new char[770]).replace('\0', 'a') + " HTTP/1.1\r\n\r\n");
        assert LocalHttp.privateAddress(InetAddress.getByName("172.18.1.42"));
        assert !LocalHttp.privateAddress(InetAddress.getByName("172.32.10.5"));
        assert !LocalHttp.privateAddress(InetAddress.getByName("127.0.0.1"));
        assert !LocalHttp.privateAddress(InetAddress.getByName("::1"));
        System.out.println("HTTP request bounds, authentication and private-interface checks passed.");
    }
}
