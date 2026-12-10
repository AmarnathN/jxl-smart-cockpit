package dev.jxl.companion;

import dev.jxl.protocol.LocalHttp;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiFunction;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

final class SecureApi implements AutoCloseable {
    interface Result {
        String status();
        String json();
    }

    static final int PORT = 8443;
    private final SSLServerSocket server;
    final TrustProtocol authority;
    final String endpoint, fingerprint, privateIp;
    private final BiFunction<LocalHttp, String, Result> handler;
    private final ExecutorService clients = Executors.newFixedThreadPool(2);
    private final Set<Socket> connections = ConcurrentHashMap.newKeySet();

    SecureApi(android.content.Context context, TlsIdentity identity, InetAddress address,
            BiFunction<LocalHttp, String, Result> handler) throws Exception {
        if (!LocalHttp.privateAddress(address)) throw new IOException("Use a private IPv4 interface");
        synchronized (PairingStore.class) {
            boolean enrolled = PairingStore.enrolled(context);
            String secret = enrolled ? PairingStore.loadOrCreate(context) : "";
            authority = new TrustProtocol(secret, enrolled, key -> PairingStore.enroll(context, key));
        }
        this.handler = handler;
        privateIp = address.getHostAddress();
        endpoint = "https://" + privateIp + ":" + PORT + "/v2/enroll";
        fingerprint = identity.fingerprint;
        server = (SSLServerSocket) identity.context.getServerSocketFactory().createServerSocket(PORT, 4, address);
        server.setEnabledProtocols(new String[]{"TLSv1.2"});
    }

    void run() {
        try {
            while (!server.isClosed()) {
                Socket socket = server.accept();
                if (!LocalHttp.privateAddress(socket.getInetAddress()) || connections.size() >= 2) {
                    socket.close();
                    continue;
                }
                connections.add(socket);
                if (server.isClosed()) {
                    connections.remove(socket);
                    socket.close();
                    return;
                }
                clients.execute(() -> respond((SSLSocket) socket));
            }
        } catch (IOException | java.util.concurrent.RejectedExecutionException stopped) {
            close();
        }
    }

    private void respond(SSLSocket socket) {
        try (SSLSocket client = socket) {
            client.setSoTimeout(2500);
            client.startHandshake();
            LocalHttp request = LocalHttp.read(client.getInputStream(), System.nanoTime() + 2500000000L);
            long now = android.os.SystemClock.elapsedRealtime();
            TrustProtocol.Reply gate = authority.authorize(request, now);
            Result result = gate == null ? handler.apply(request, client.getInetAddress().getHostAddress())
                    : reply(gate.status, gate.json);
            byte[] data = result.json().getBytes(StandardCharsets.UTF_8);
            OutputStream out = client.getOutputStream();
            out.write(("HTTP/1.1 " + result.status() + "\r\nContent-Type: application/json\r\n"
                    + "Cache-Control: no-store\r\nConnection: close\r\nContent-Length: " + data.length
                    + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(data);
            out.flush();
        } catch (IOException | RuntimeException ignored) {
            // A client can disconnect at any time. Hardware commands are never retried here.
        } finally {
            connections.remove(socket);
        }
    }

    boolean current(LocalHttp request, long now) {
        return !server.isClosed() && authority.current(request, now);
    }

    static Result reply(String status, String json) {
        return new Result() {
            @Override public String status() { return status; }
            @Override public String json() { return json; }
        };
    }

    @Override public synchronized void close() {
        try { server.close(); } catch (IOException ignored) {}
        for (Socket socket : connections) {
            try { socket.close(); } catch (IOException ignored) {}
        }
        clients.shutdownNow();
    }
}
