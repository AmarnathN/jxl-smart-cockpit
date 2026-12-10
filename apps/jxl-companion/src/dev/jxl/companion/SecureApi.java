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
    static final int WEB_PORT = 8444;
    private SSLServerSocket webServer;
    private final BrowserDashboard dashboard;
    final String webStatus;
    final TrustProtocol authority;
    final String endpoint, fingerprint, privateIp;
    private final BiFunction<LocalHttp, String, Result> handler;
    private final ExecutorService clients = Executors.newFixedThreadPool(2);
    private final ExecutorService browserClients = Executors.newFixedThreadPool(2);
    private final Set<Socket> browserConnections = ConcurrentHashMap.newKeySet();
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
        dashboard = new BrowserDashboard(privateIp + ":" + WEB_PORT,
                file -> context.getAssets().open("web/" + file));
        String saved = context.getSharedPreferences("browser_tls", 0).getString("leaf", "");
        String message = "Browser certificate has not been provisioned";
        if (!saved.isEmpty()) {
            try {
                java.security.cert.X509Certificate leaf = BrowserProvisioning.parse(
                        android.util.Base64.decode(saved, android.util.Base64.DEFAULT));
                webServer = (SSLServerSocket) identity.browserContext(leaf, privateIp).getServerSocketFactory()
                        .createServerSocket(WEB_PORT, 4, address);
                webServer.setEnabledProtocols(new String[]{"TLSv1.2"});
                message = "https://" + privateIp + ":" + WEB_PORT + "/";
            } catch (Exception unavailable) { message = "Browser listener unavailable. Check certificate, expiry, IP and port."; }
        }
        webStatus = message;
    }

    void run() {
        if (webServer != null) new Thread(() -> accept(webServer, true), "cockpit-browser").start();
        accept(server, false);
    }

    private void accept(SSLServerSocket listener, boolean browser) {
        Set<Socket> active = browser ? browserConnections : connections;
        ExecutorService pool = browser ? browserClients : clients;
        try {
            while (!listener.isClosed()) {
                Socket socket = listener.accept();
                if (!LocalHttp.privateAddress(socket.getInetAddress()) || active.size() >= (browser ? 12 : 2)) {
                    socket.close();
                    continue;
                }
                active.add(socket);
                if (server.isClosed()) {
                    active.remove(socket);
                    socket.close();
                    return;
                }
                pool.execute(() -> respond((SSLSocket) socket, browser));
            }
        } catch (IOException | java.util.concurrent.RejectedExecutionException stopped) {
            if (!browser) close();
        }
    }

    private void respond(SSLSocket socket, boolean browser) {
        try (SSLSocket client = socket) {
            client.setSoTimeout(2500);
            client.startHandshake();
            LocalHttp request = LocalHttp.read(client.getInputStream(), System.nanoTime() + 2500000000L, browser);
            String peer = client.getInetAddress().getHostAddress();
            if (browser) {
                if ("/web/scan".equals(request.target)) {
                    dashboard.scan(request, client.getInputStream(), client.getOutputStream(), authority,
                            endpoint, fingerprint, android.os.SystemClock::elapsedRealtime);
                    return;
                }
                dashboard.serve(request, client.getOutputStream(), r -> {
                    Result result = route(r, peer);
                    return new TrustProtocol.Reply(result.status(), result.json());
                });
                return;
            }
            Result result = route(request, peer);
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
            (browser ? browserConnections : connections).remove(socket);
        }
    }

    private Result route(LocalHttp request, String peer) {
        TrustProtocol.Reply gate = authority.authorize(request, android.os.SystemClock.elapsedRealtime());
        return gate == null ? handler.apply(request, peer) : reply(gate.status, gate.json);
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
        if (webServer != null) try { webServer.close(); } catch (IOException ignored) {}
        try { server.close(); } catch (IOException ignored) {}
        for (Socket socket : connections) {
            try { socket.close(); } catch (IOException ignored) {}
        }
        for (Socket socket : browserConnections) {
            try { socket.close(); } catch (IOException ignored) {}
        }
        clients.shutdownNow();
        browserClients.shutdownNow();
    }
}
