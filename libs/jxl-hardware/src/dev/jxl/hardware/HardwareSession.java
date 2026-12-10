package dev.jxl.hardware;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** One foreground connection. Public operations and listener delivery use the main thread. */
public final class HardwareSession implements AutoCloseable {
    public interface Listener {
        void event(String kind, String detail);
        void changed();
    }

    private static final long RESPONSE_MS = 3000;
    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayBlockingQueue<int[]> volumeEvents = new ArrayBlockingQueue<>(16);
    private final ArrayBlockingQueue<Integer> btEvents = new ArrayBlockingQueue<>(8);
    private final VolumeTrial trial = new VolumeTrial();
    private final RequestGate requests = new RequestGate();
    private final IBinder.DeathRecipient death = () -> main.post(() -> fail("Binder died"));
    private final Callback callback = new Callback();

    private IBinder remote;
    private boolean bound, ready;
    private volatile boolean closed;
    private boolean registered, linked;
    private volatile HardwareState volume;
    private Runnable deadline;

    public HardwareSession(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void connect() {
        if (closed || bound) {
            return;
        }
        try {
            ComponentName name = new ComponentName(XtWire.PACKAGE, XtWire.COMPONENT);
            context.getPackageManager().getServiceInfo(name, 0);
            bound = context.bindService(new Intent(XtWire.COMPONENT + ".Bind").setComponent(name),
                    connection, Context.BIND_AUTO_CREATE);
            if (bound) {
                scheduleTimeout("XT connection timed out", 5000);
                listener.event("Connection", "Resolving and binding " + name.flattenToShortString());
            } else {
                fail("XT refused binding");
            }
        } catch (Exception error) {
            fail(error.toString());
        }
    }

    public boolean isReady() { return ready && !closed; }
    public boolean isBusy() { return requests.isBusy(); }
    public HardwareState volume() { return volume; }

    public void approveVolume() {
        if (!isReady() || isBusy()) {
            throw new IllegalStateException("XT session unavailable or busy");
        }
        trial.approve(volume, SystemClock.elapsedRealtime());
    }

    public boolean canRecoverTrial(int baseline, Operations step) {
        return isReady() && !isBusy() && VolumeTrial.matchesJournal(baseline, step, volume, SystemClock.elapsedRealtime());
    }

    public void acknowledgeBaseline(int baseline) {
        if (!isReady() || isBusy()) throw new IllegalStateException("XT unavailable or busy");
        trial.acknowledgeBaseline(baseline, volume, SystemClock.elapsedRealtime());
    }

    public void recoverTrial(int baseline, Operations step) {
        if (!canRecoverTrial(baseline, step)) throw new IllegalStateException("No fresh matching interrupted trial");
        trial.recover(baseline, step, volume, SystemClock.elapsedRealtime());
    }

    public void approveOnce(Operations operation) {
        if (!isReady() || isBusy() || !operation.changesState) {
            throw new IllegalStateException("Operation unavailable");
        }
        requests.approve(operation);
    }

    public void submit(Operations operation, Integer argument) {
        submitBefore(operation, argument, Long.MAX_VALUE, () -> true);
    }

    public void submitBefore(Operations operation, Integer argument, long expiresAtElapsed, java.util.function.BooleanSupplier authorized) {
        if (!isReady() || isBusy()) {
            listener.event("Rejected", "XT session unavailable or busy");
            return;
        }
        if (operation == Operations.FM_TUNE) {
            if (argument == null) {
                listener.event("Rejected", "Select an FM frequency");
                return;
            }
            try {
                XtWire.fmArgument(argument);
            } catch (IllegalArgumentException error) {
                listener.event("Rejected", error.getMessage());
                return;
            }
        } else if (argument != null) {
            listener.event("Rejected", "Operation does not accept a parameter");
            return;
        }
        if (!requests.begin(operation)) {
            listener.event("Rejected", "Operator confirmation required");
            return;
        }
        listener.event("Request", operation.label + (argument == null ? "" : " " + argument));
        listener.changed();
        scheduleTimeout("XT request timed out. Check stock controls before reconnecting.", 8500);
        worker.execute(() -> {
            try {
                execute(operation, argument, expiresAtElapsed, authorized);
                main.post(() -> {
                    if (!closed) {
                        cancelTimeout();
                        requests.complete();
                        listener.changed();
                    }
                });
            } catch (Exception error) {
                main.post(() -> fail(error.toString() + ". Check stock controls."));
            }
        });
    }

    private void execute(Operations operation, Integer argument, long expiresAtElapsed, java.util.function.BooleanSupplier authorized) throws Exception {
        switch (operation) {
            case VOLUME:
                readVolume();
                return;
            case STEP_UP: case STEP_DOWN: case MUTE: case UNMUTE: case RESTORE:
                HardwareState before = readVolume();
                HardwareState target = trial.target(operation, before);
                if (SystemClock.elapsedRealtime() >= expiresAtElapsed || !authorized.getAsBoolean())
                    throw new IllegalStateException("Parked command expired before hardware write");
                if (target.level != before.level) {
                    call(XtWire.ABSOLUTE, target.level, null);
                } else {
                    call(XtWire.MUTE, target.muted ? 1 : 0, null);
                }
                emit("Binder accepted", operation.label + " → " + target);
                HardwareState after = readVolume();
                if (!target.matches(after)) {
                    throw new IllegalStateException("Unexpected XT readback " + after);
                }
                trial.verified(operation, after);
                emit("Vendor state matched", operation.label + " → " + after + "; physical response pending");
                return;
            case BT_STATUS:
                btEvents.clear();
                call(XtWire.transaction(operation), null, null);
                emit("Binder accepted", operation.label);
                int status = CallbackWait.until(btEvents, callbackDeadline(), "No stock Bluetooth status callback");
                emit("Vendor state observed", "Bluetooth raw connection status " + status);
                return;
            default:
                if (SystemClock.elapsedRealtime() >= expiresAtElapsed || !authorized.getAsBoolean())
                    throw new IllegalStateException("Parked relay expired");
                call(XtWire.transaction(operation),
                        argument == null ? null : XtWire.fmArgument(argument), null);
                emit("Binder accepted", operation.label + "; stock receiver and physical effect unverified");
        }
    }

    private HardwareState readVolume() throws Exception {
        volumeEvents.clear();
        call(XtWire.transaction(Operations.VOLUME), null, null);
        VolumePair pair = new VolumePair();
        long until = callbackDeadline();
        while (!closed) {
            int[] event = CallbackWait.until(volumeEvents, until, "XT volume callback timed out");
            if (pair.add(event[0], event[1])) {
                HardwareState observed = pair.state(SystemClock.elapsedRealtime());
                volume = observed;
                emit("Vendor state observed", observed.toString());
                return observed;
            }
        }
        throw new IllegalStateException("Session closed");
    }

    private long callbackDeadline() {
        return System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RESPONSE_MS);
    }

    private void call(int code, Integer argument, IBinder handle) throws RemoteException {
        if (closed && code != XtWire.UNREGISTER) {
            throw new IllegalStateException("Session closed");
        }
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(XtWire.COMMAND);
            if (argument != null) data.writeInt(argument);
            if (handle != null) data.writeStrongBinder(handle);
            if (!remote.transact(code, data, reply, 0)) throw new RemoteException("Unhandled XT transaction " + code);
            reply.readException();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void emit(String kind, String detail) {
        main.post(() -> {
            if (!closed) listener.event(kind, detail);
        });
    }

    private void scheduleTimeout(String message, long millis) {
        cancelTimeout();
        deadline = () -> fail(message);
        main.postDelayed(deadline, millis);
    }

    private void cancelTimeout() {
        if (deadline != null) main.removeCallbacks(deadline);
    }

    private void fail(String reason) {
        if (!closed) {
            close();
            listener.event("Failure", reason);
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        ready = false;
        requests.close();
        volume = null;
        cancelTimeout();
        worker.execute(() -> {
            if (registered) {
                try {
                    call(XtWire.UNREGISTER, null, callback);
                } catch (Exception ignored) {
                    // A dead service already lost its callback list.
                }
            }
            if (linked) remote.unlinkToDeath(death, 0);
        });
        worker.shutdown();
        if (bound) {
            context.unbindService(connection);
            bound = false;
        }
        listener.changed();
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (closed || remote != null) return;
            remote = binder;
            worker.execute(() -> {
                try {
                    String descriptor = binder.getInterfaceDescriptor();
                    if (!XtWire.COMMAND.equals(descriptor)) throw new IllegalStateException("Unexpected descriptor " + descriptor);
                    binder.linkToDeath(death, 0);
                    linked = true;
                    call(XtWire.REGISTER, null, callback);
                    registered = true;
                    main.post(() -> {
                        if (!closed) {
                            cancelTimeout();
                            ready = true;
                            listener.event("Connection", descriptor + " callback registered");
                            listener.changed();
                        }
                    });
                } catch (Exception error) {
                    main.post(() -> fail(error.toString()));
                }
            });
        }

        @Override public void onServiceDisconnected(ComponentName name) { fail("XT disconnected"); }
        @Override public void onBindingDied(ComponentName name) { fail("XT binding died"); }
    };

    private final class Callback extends Binder {
        Callback() { attachInterface(null, XtWire.CALLBACK); }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code < 1 || code > 8 || reply == null) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(XtWire.CALLBACK);
            if (!closed && (code == 1 || code == 2 || code == 5 || code == 6 || code == 7)) {
                int value = data.readInt();
                if (code <= 2) volumeEvents.offer(new int[]{code, value});
                if (code == 5) btEvents.offer(value);
                String[] names = {"", "onSystemVolume", "onVolumeStatus", "", "",
                        "onBtConnectedStatus", "onReverseStatus", "onSleepStatus"};
                emit("Callback", names[code] + "(" + value + ")");
            }
            reply.writeNoException();
            return true;
        }
    }
}
