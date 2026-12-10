package dev.jxl.diagnostics;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.RemoteException;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

public final class MainActivity extends Activity {
    private static final ComponentName XT = new ComponentName(XtProtocol.PACKAGE, XtProtocol.SERVICE);
    private static final long BIND_TIMEOUT_MS = 5000;
    private static final long READ_TIMEOUT_MS = 3000;
    private static final int MIN_BASELINE = 2;
    private static final int MAX_BASELINE = 7;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService ipc = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss.SSS Z", Locale.US);
    private TextView status, binderStatus, journal, volume, mediaVolume;
    private Button connect, disconnect, readXt;
    private Button arm, increase, decrease, restore;
    private Session session;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int inset = (int) (16 * getResources().getDisplayMetrics().density);
        body.setPadding(inset, inset, inset, inset);
        ScrollView screen = new ScrollView(this);
        screen.setFillViewport(true);
        screen.addView(body);
        setContentView(screen);

        TextView title = new TextView(this);
        title.setText("JXL Diagnostics");
        title.setTextSize(24);
        body.addView(title);
        status = new TextView(this);
        binderStatus = new TextView(this);
        body.addView(status);
        body.addView(binderStatus);
        volume = new TextView(this);
        mediaVolume = new TextView(this);
        volume.setText("XT volume: —");
        mediaVolume.setText("Android media volume: —");
        body.addView(volume);
        body.addView(mediaVolume);
        connect = button(body, "Connect to XT service", v -> connect());
        disconnect = button(body, "Disconnect from XT service", v -> close("Manual disconnect"));
        readXt = button(body, "Read current hardware volume", v -> readXt(level -> {}));
        button(body, "Read Android media volume", v -> readAndroid());
        arm = button(body, "Enable one-step write experiment", v -> confirmWrite());
        increase = button(body, "Volume +1", v -> changeVolume(1));
        decrease = button(body, "Volume -1", v -> changeVolume(-1));
        restore = button(body, "Restore baseline volume", v -> changeVolume(0));

        journal = new TextView(this);
        journal.setTextIsSelectable(true);
        journal.setTypeface(android.graphics.Typeface.MONOSPACE);
        body.addView(journal);
        show("Disconnected", "None");
        log("Started. UID " + Process.myUid() + ". Buttons initiate all diagnostic reads.");
    }

    private Button button(LinearLayout body, String label, View.OnClickListener action) {
        Button view = new Button(this);
        view.setText(label);
        view.setOnClickListener(action);
        body.addView(view);
        return view;
    }

    private void show(String connection, String binder) {
        status.setText("Connection: " + connection);
        binderStatus.setText("Binder: " + binder);
        connect.setEnabled(session == null);
        disconnect.setEnabled(session != null);
        boolean idle = session != null && session.ready && !session.reading && !session.writing;
        readXt.setEnabled(idle);
        arm.setEnabled(idle && session.canArm());
        increase.setEnabled(idle && session.baseline != null && session.step == null);
        decrease.setEnabled(increase.isEnabled());
        restore.setEnabled(idle && session.step != null && !session.restored
                && session.step.equals(session.level) && session.muteStatus == 1);
    }

    private void log(String message) {
        String previous = journal.getText().toString();
        if (previous.length() > 12000) {
            previous = previous.substring(previous.indexOf('\n', previous.length() - 10000) + 1);
        }
        journal.setText(previous + clock.format(new Date()) + " " + message + "\n");
    }

    private void error(String operation, Exception failure) {
        log(operation + "\n" + Log.getStackTraceString(failure));
    }

    private void connect() {
        if (session != null) {
            return;
        }
        Session next = new Session();
        try {
            ServiceInfo info = getPackageManager().getServiceInfo(XT, 0);
            log("Resolved " + XT.flattenToShortString() + " exported=" + info.exported
                    + " enabled=" + info.enabled + " permission=" + info.permission);
            session = next;
            show("Connecting", "Awaiting onServiceConnected");
            Intent intent = new Intent(XtProtocol.ACTION).setComponent(XT);
            next.bound = bindService(intent, next, BIND_AUTO_CREATE);
            log("bindService returned " + next.bound);
            if (!next.bound) {
                close("Binding rejected");
                return;
            }
            main.postDelayed(next.bindTimeout, BIND_TIMEOUT_MS);
        } catch (PackageManager.NameNotFoundException | RuntimeException failure) {
            error("Resolve or bind failed", failure);
            close("Resolve or bind failed");
        }
    }

    private void readAndroid() {
        try {
            AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
            String reading = "Android STREAM_MUSIC " + audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    + " / " + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            mediaVolume.setText(reading);
            log(reading);
        } catch (RuntimeException failure) {
            error("Android media volume read failed", failure);
        }
    }

    private void readXt(IntConsumer completed) {
        Session current = session;
        if (current == null || !current.ready || current.reading) {
            return;
        }
        current.reading = true;
        current.completed = completed;
        current.haveLevel = false;
        current.haveStatus = false;
        show("Connected", "Reading XT volume");
        log("Requested getVolume() once; callbacks have no request ID.");
        main.postDelayed(current.readTimeout, READ_TIMEOUT_MS);
        ipc.execute(() -> {
            if (current.closed) {
                return;
            }
            try {
                current.protocol.getVolume();
            } catch (RemoteException | RuntimeException failure) {
                current.fail("XT volume read failed", failure);
            }
        });
    }

    private void confirmWrite() {
        Session current = session;
        if (current == null || !current.canArm()) {
            return;
        }
        int baseline = current.level;
        new AlertDialog.Builder(this)
                .setTitle("Enable one bounded XT volume step?")
                .setMessage("Confirm the vehicle is parked, audio is playing at a safe low level, "
                        + "and stock volume matches XT level " + baseline + ".")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm safe baseline", (dialog, which) -> {
                    if (session == current && current.canArm() && current.level == baseline) {
                        current.baseline = baseline;
                        log("Operator confirmed safe XT baseline " + baseline);
                        readAndroid();
                        show("Connected", "Write enabled for one step and restore");
                    }
                }).show();
    }

    private void changeVolume(int direction) {
        Session current = session;
        if (current == null || current.baseline == null || current.reading || current.writing
                || current.restored || (direction == 0) != (current.step != null)) {
            return;
        }
        int expected = direction == 0 ? current.step : current.baseline;
        int target = current.baseline + direction;
        readXt(level -> {
            if (level != expected || current.muteStatus != 1) {
                close("Write cancelled: XT preflight did not match the unmuted expected level");
                return;
            }
            current.write(target, direction == 0);
        });
    }

    private void close(String reason) {
        Session previous = session;
        session = null;
        volume.setText("XT volume: —");
        if (previous != null) {
            previous.closed = true;
            main.removeCallbacks(previous.bindTimeout);
            main.removeCallbacks(previous.readTimeout);
            main.removeCallbacks(previous.writeTimeout);
            if (previous.bound) {
                try {
                    unbindService(previous);
                } catch (RuntimeException failure) {
                    error("Unbind failed", failure);
                }
            }
            if (previous.remote != null) {
                ipc.execute(previous::release);
            }
        }
        show("Disconnected", "None");
        log(reason);
    }

    @Override
    protected void onStop() {
        if (session != null) {
            close("Activity left foreground; reconnect manually.");
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        ipc.shutdown();
        super.onDestroy();
    }

    private final class Session implements ServiceConnection {
        boolean bound, ready, reading, haveLevel, haveStatus;
        boolean writing, restored;
        Integer level, baseline, step;
        int pendingLevel, pendingStatus, muteStatus;
        IntConsumer completed;
        volatile boolean closed;
        IBinder remote;
        XtProtocol protocol;
        boolean linked, registered;

        final Runnable bindTimeout = () -> close("Timed out waiting for Binder readiness");
        final Runnable readTimeout = () -> close("Timed out waiting for both volume callbacks; reconnect before retrying");
        final Runnable writeTimeout = () -> close("Write status unknown after timeout. Use stock controls to check and restore volume.");
        final IBinder.DeathRecipient death = () -> main.post(() -> ended("Binder death"));
        final XtProtocol.VolumeCallback callback = new XtProtocol.VolumeCallback() {
            @Override
            void onVolumeField(int code, int value) {
                main.post(() -> volumeField(code, value));
            }
        };

        @Override
        public void onServiceConnected(ComponentName component, IBinder binder) {
            if (session != this || remote != null) {
                return;
            }
            remote = binder;
            log("onServiceConnected " + component.flattenToShortString());
            show("Connected", "Checking descriptor and registering callback");
            ipc.execute(() -> setup(binder));
        }

        private void setup(IBinder binder) {
            try {
                if (closed) {
                    return;
                }
                String descriptor = binder.getInterfaceDescriptor();
                if (!XtProtocol.DESCRIPTOR.equals(descriptor)) {
                    throw new IllegalStateException("Unexpected Binder descriptor: " + descriptor);
                }
                binder.linkToDeath(death, 0);
                linked = true;
                protocol = new XtProtocol(binder);
                if (closed) {
                    return;
                }
                protocol.register(callback);
                registered = true;
                main.post(() -> {
                    if (session == this) {
                        main.removeCallbacks(bindTimeout);
                        ready = true;
                        show("Connected", "Callback registered");
                        log("Binder descriptor " + descriptor + "; alive=" + binder.isBinderAlive());
                    }
                });
            } catch (RemoteException | RuntimeException failure) {
                fail("Binder setup failed", failure);
            }
        }

        private void volumeField(int code, int value) {
            if (session != this) {
                return;
            }
            String field = code == 1 ? "onSystemVolume" : "onVolumeStatus";
            log(field + "(" + value + ")" + (reading ? "" : " outside requested read"));
            if (!reading) {
                return;
            }
            if ((code == 1 && value < 0) || (code == 2 && value != 0 && value != 1)
                    || (code == 1 ? haveLevel : haveStatus)) {
                close("Invalid or duplicate XT callback. Check volume using stock controls.");
                return;
            }
            if (code == 1) {
                pendingLevel = value;
            } else {
                pendingStatus = value;
            }
            haveLevel |= code == 1;
            haveStatus |= code == 2;
            if (haveLevel && haveStatus) {
                reading = false;
                main.removeCallbacks(readTimeout);
                level = pendingLevel;
                muteStatus = pendingStatus;
                volume.setText("XT volume: " + level + (muteStatus == 1 ? " (unmuted)" : " (muted)"));
                show("Connected", "Volume callbacks received");
                completed.accept(level);
            }
        }

        private boolean canArm() {
            return baseline == null && level != null && muteStatus == 1
                    && level >= MIN_BASELINE && level <= MAX_BASELINE;
        }

        private void write(int target, boolean restoring) {
            writing = true;
            show("Connected", "Waiting for XT write reply");
            log("Sending volumeValue(" + target + ")");
            main.postDelayed(writeTimeout, READ_TIMEOUT_MS);
            ipc.execute(() -> {
                if (closed) {
                    return;
                }
                try {
                    protocol.setVolume(target);
                    main.post(() -> {
                        if (session != this) {
                            return;
                        }
                        main.removeCallbacks(writeTimeout);
                        writing = false;
                        log("Binder accepted volumeValue(" + target + ")");
                        readXt(observed -> {
                            if (observed != target || muteStatus != 1) {
                                close("Unexpected XT readback. Stop and restore using stock controls.");
                                return;
                            }
                            restored = restoring;
                            step = restoring ? null : target;
                            log(restoring ? "XT baseline restored" : "XT step verified by readback");
                            readAndroid();
                            show("Connected", restoring ? "Experiment complete" : "Restore available");
                        });
                    });
                } catch (RemoteException | RuntimeException failure) {
                    fail("XT write failed. Check volume using stock controls.", failure);
                }
            });
        }

        private void fail(String operation, Exception failure) {
            main.post(() -> {
                if (session == this) {
                    error(operation, failure);
                    close(operation);
                }
            });
        }

        private void release() {
            try {
                if (registered && remote.isBinderAlive()) {
                    protocol.unregister(callback);
                }
            } catch (RemoteException | RuntimeException failure) {
                main.post(() -> error("Callback cleanup failed", failure));
            } finally {
                if (linked) {
                    remote.unlinkToDeath(death, 0);
                }
            }
        }

        private void ended(String event) {
            if (session == this) {
                close(event + "; reconnect manually");
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName component) {
            ended("onServiceDisconnected " + component.flattenToShortString());
        }

        @Override
        public void onBindingDied(ComponentName component) {
            ended("onBindingDied " + component.flattenToShortString());
        }
    }
}
