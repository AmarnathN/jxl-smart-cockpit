package dev.jxl.diagnostics;

import android.os.IBinder;
import android.os.RemoteException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

final class LocalBridge {
    private static final int PORT = 8765;
    private static final long READ_MS = 3000;
    private final IBinder binder;
    private final byte[] token;
    private final IntSupplier media, mediaMax;
    private final Runnable ready;
    private final Consumer<String> failure;
    private final ArrayBlockingQueue<int[]> events = new ArrayBlockingQueue<>(16);
    private final XtProtocol.VolumeCallback callback = new XtProtocol.VolumeCallback() {
        @Override
        void onVolumeField(int code, int value) {
            events.offer(new int[]{code, value});
        }
    };
    private volatile boolean stopped;
    private volatile int candidate = -1, armedBaseline = -1;
    private volatile ServerSocket listener;
    private volatile Socket active;
    private XtProtocol xt;
    // Only the server thread can mutate test state.
    private Integer baseline, stepped;
    private boolean restored;

    LocalBridge(IBinder binder, String token, IntSupplier media, IntSupplier mediaMax,
            Runnable ready, Consumer<String> failure) {
        this.binder = binder;
        this.token = token.getBytes(StandardCharsets.US_ASCII);
        this.media = media;
        this.mediaMax = mediaMax;
        this.ready = ready;
        this.failure = failure;
    }

    void start() {
        new Thread(this::serve, "jxl-loopback").start();
    }

    int candidate() {
        return candidate;
    }

    void arm(int level) {
        armedBaseline = level;
    }

    void close() {
        stopped = true;
        try {
            if (listener != null) {
                listener.close();
            }
        } catch (IOException ignored) {
        }
        try {
            if (active != null) {
                active.close();
            }
        } catch (IOException ignored) {
        }
    }

    private void serve() {
        boolean registered = false;
        try (ServerSocket server = new ServerSocket(PORT, 4, InetAddress.getByName("127.0.0.1"))) {
            listener = server;
            if (stopped) {
                return;
            }
            if (!XtProtocol.DESCRIPTOR.equals(binder.getInterfaceDescriptor())) {
                throw new IllegalStateException("XT descriptor mismatch");
            }
            if (stopped) {
                return;
            }
            xt = new XtProtocol(binder);
            xt.register(callback);
            registered = true;
            if (!stopped) {
                ready.run();
            }
            while (!stopped) {
                try (Socket client = server.accept()) {
                    active = client;
                    if (!stopped) {
                        serveClient(client);
                    }
                } finally {
                    active = null;
                }
            }
        } catch (IOException | RemoteException | RuntimeException error) {
            if (!stopped) {
                failure.accept("Session stopped: " + error.getMessage() + ". Check stock volume.");
            }
        } finally {
            close();
            if (registered) {
                try {
                    xt.unregister(callback);
                } catch (RemoteException | RuntimeException ignored) {
                }
            }
        }
    }

    private void serveClient(Socket client) throws RemoteException {
        String request;
        try {
            request = requestLine(client);
        } catch (IOException invalid) {
            return;
        }
        int separator = request.indexOf(' ');
        String response;
        if (separator != token.length || !MessageDigest.isEqual(token,
                request.substring(0, separator).getBytes(StandardCharsets.US_ASCII))) {
            response = "ERROR unauthorized";
        } else {
            try {
                response = execute(request.substring(separator + 1));
            } catch (RemoteException | RuntimeException error) {
                respond(client, "ERROR XT operation failed; check stock volume");
                throw error;
            }
        }
        respond(client, response);
    }

    private static void respond(Socket client, String response) {
        try {
            client.getOutputStream().write((response + "\n").getBytes(StandardCharsets.US_ASCII));
        } catch (IOException ignored) {
            // A disconnected client must query the state again; a write is never retried.
        }
    }

    private static String requestLine(Socket client) throws IOException {
        InputStream input = client.getInputStream();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (bytes.size() < 80) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw new SocketTimeoutException();
            }
            client.setSoTimeout((int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining)));
            int value = input.read();
            if (value == '\n') {
                return new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
            }
            if (value < 32 || value > 126) {
                throw new IOException("Incomplete or invalid request");
            }
            bytes.write(value);
        }
        throw new IOException("Request too long");
    }

    private String execute(String command) throws RemoteException {
        if ("READ".equals(command)) {
            int[] values = read();
            candidate = values[1] == 1 && values[0] >= 2 && values[0] <= 7 ? values[0] : -1;
            return snapshot("OK", values);
        }
        boolean restore = "RESTORE".equals(command);
        if (!restore && !"UP".equals(command) && !"DOWN".equals(command)) {
            return "ERROR unknown command";
        }
        if (armedBaseline < 2 || armedBaseline > 7 || restored || restore != (stepped != null)) {
            return "ERROR write unavailable for this session";
        }
        int[] prior = read();
        if (prior[1] != 1 || (!restore && prior[0] != armedBaseline)
                || (restore && prior[0] != stepped)) {
            throw new IllegalStateException("XT preflight differed from the allowed state");
        }
        int target;
        if (restore) {
            target = baseline;
        } else {
            baseline = prior[0];
            target = baseline + ("UP".equals(command) ? 1 : -1);
        }
        if (stopped) {
            return "ERROR session closed";
        }
        xt.setVolume(target);
        int[] result = read();
        if (result[0] != target || result[1] != 1) {
            throw new IllegalStateException("XT readback mismatch after Binder accepted the write");
        }
        if (restore) {
            restored = true;
        } else {
            stepped = target;
        }
        return snapshot("OK binder=accepted readback=matched", result);
    }

    private int[] read() throws RemoteException {
        events.clear();
        xt.getVolume();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(READ_MS);
        int[] result = {-1, -1};
        try {
            while (!stopped && (result[0] < 0 || result[1] < 0)) {
                long remaining = deadline - System.nanoTime();
                int[] field = remaining <= 0 ? null : events.poll(remaining, TimeUnit.NANOSECONDS);
                if (field == null) {
                    throw new IllegalStateException("XT read timed out");
                }
                int index = field[0] - 1;
                if (result[index] != -1 || field[1] < 0 || (index == 1 && field[1] > 1)) {
                    throw new IllegalStateException("Invalid or duplicate XT callback");
                }
                result[index] = field[1];
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("XT read interrupted", interrupted);
        }
        if (stopped) {
            throw new IllegalStateException("Session closed");
        }
        return result;
    }

    private String snapshot(String prefix, int[] values) {
        return prefix + " xt=" + values[0] + " muted=" + (values[1] == 0)
                + " stream_music=" + media.getAsInt() + "/" + mediaMax.getAsInt();
    }
}
