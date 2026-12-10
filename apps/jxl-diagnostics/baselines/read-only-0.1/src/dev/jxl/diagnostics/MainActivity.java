package dev.jxl.diagnostics;

import android.app.Activity;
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

public final class MainActivity extends Activity {
    private static final ComponentName XT = new ComponentName(XtProtocol.PACKAGE, XtProtocol.SERVICE);
    private static final long BIND_TIMEOUT_MS = 5000;
    private static final long READ_TIMEOUT_MS = 3000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService ipc = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss.SSS Z", Locale.US);
    private TextView status, binderStatus, journal;
    private Button connect, disconnect, readXt;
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
        connect = button(body, "Connect to XT service", v -> connect());
        disconnect = button(body, "Disconnect from XT service", v -> close("Manual disconnect"));
        readXt = button(body, "Read current hardware volume", v -> readXt());
        button(body, "Read Android media volume", v -> readAndroid());
        button(body, "Hardware volume changes disabled", null).setEnabled(false);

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
        readXt.setEnabled(session != null && session.ready && !session.reading);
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
            log("Android STREAM_MUSIC " + audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    + " / " + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        } catch (RuntimeException failure) {
            error("Android media volume read failed", failure);
        }
    }

    private void readXt() {
        Session current = session;
        if (current == null || !current.ready || current.reading) {
            return;
        }
        current.reading = true;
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

    private void close(String reason) {
        Session previous = session;
        session = null;
        if (previous != null) {
            previous.closed = true;
            main.removeCallbacks(previous.bindTimeout);
            main.removeCallbacks(previous.readTimeout);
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
        volatile boolean closed;
        IBinder remote;
        XtProtocol protocol;
        boolean linked, registered;

        final Runnable bindTimeout = () -> close("Timed out waiting for Binder readiness");
        final Runnable readTimeout = () -> close("Timed out waiting for both volume callbacks; reconnect before retrying");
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
            haveLevel |= code == 1;
            haveStatus |= code == 2;
            if (haveLevel && haveStatus) {
                reading = false;
                main.removeCallbacks(readTimeout);
                show("Connected", "Volume callbacks received");
            }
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
