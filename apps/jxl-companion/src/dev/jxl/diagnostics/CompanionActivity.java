package dev.jxl.diagnostics;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Base64;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.security.SecureRandom;

public final class CompanionActivity extends Activity {
    private TextView status;
    private TextView credential;
    private Button start, arm, stop;
    private Session session;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        screen.setPadding(padding, padding, padding, padding);
        status = new TextView(this);
        credential = new TextView(this);
        credential.setTextIsSelectable(true);
        screen.addView(status);
        screen.addView(credential);
        start = new Button(this);
        start.setText("Start local session");
        start.setOnClickListener(v -> connect());
        screen.addView(start);
        arm = new Button(this);
        arm.setText("Allow one volume step and restore");
        arm.setOnClickListener(v -> confirm());
        screen.addView(arm);
        stop = new Button(this);
        stop.setText("End session");
        stop.setOnClickListener(v -> close("Session ended."));
        screen.addView(stop);
        setContentView(screen);
        close("Disconnected");
    }

    private void connect() {
        Session next = new Session();
        session = next;
        start.setEnabled(false);
        stop.setEnabled(true);
        status.setText("Connecting to XT…");
        Intent intent = new Intent(XtProtocol.ACTION).setClassName(XtProtocol.PACKAGE, XtProtocol.SERVICE);
        try {
            next.bound = bindService(intent, next, BIND_AUTO_CREATE);
            if (!next.bound) {
                close("XT binding rejected.");
                return;
            }
            status.postDelayed(() -> {
                if (session == next && !next.ready) {
                    close("XT session startup timed out.");
                }
            }, 5000);
        } catch (RuntimeException failure) {
            close("XT bind failed: " + failure.getClass().getSimpleName());
        }
    }

    private void confirm() {
        Session current = session;
        if (current == null || !current.ready) {
            return;
        }
        int level = current.bridge.candidate();
        if (level < 0) {
            status.setText("Use the client to read an unmuted XT level between 2 and 7 first.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Enable a parked volume test?")
                .setMessage("Confirm the vehicle is parked, audio is comfortably quiet, and stock volume matches XT level "
                        + level + ". The client can request one step and one restore.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Enable", (dialog, which) -> {
                    if (session == current) {
                        current.bridge.arm(level);
                        arm.setEnabled(false);
                        status.setText("One step and one restore enabled.");
                    }
                }).show();
    }

    private void close(String reason) {
        Session previous = session;
        session = null;
        if (previous != null) {
            if (previous.bridge != null) {
                previous.bridge.close();
            }
            if (previous.bound) {
                unbindService(previous);
            }
        }
        status.setText(reason);
        credential.setText("");
        start.setEnabled(true);
        stop.setEnabled(false);
        arm.setEnabled(false);
    }

    @Override
    protected void onStop() {
        close("Session ended on leaving the app.");
        super.onStop();
    }

    private final class Session implements ServiceConnection {
        LocalBridge bridge;
        boolean bound, ready;

        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (session != this || bridge != null) {
                return;
            }
            byte[] entropy = new byte[24];
            new SecureRandom().nextBytes(entropy);
            String token = Base64.encodeToString(entropy, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
            bridge = new LocalBridge(binder, token,
                    () -> audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                    () -> audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                    () -> runOnUiThread(() -> {
                        if (session == this) {
                            ready = true;
                            status.setText("XT connected. Local tunnel ready. Volume writes disabled.");
                            credential.setText("Session token: " + token);
                            arm.setEnabled(true);
                        }
                    }),
                    message -> runOnUiThread(() -> {
                        if (session == this) {
                            close(message);
                        }
                    }));
            bridge.start();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (session == this) {
                close("XT disconnected. Check stock volume before reconnecting.");
            }
        }

        @Override
        public void onBindingDied(ComponentName name) {
            onServiceDisconnected(name);
        }
    }
}
