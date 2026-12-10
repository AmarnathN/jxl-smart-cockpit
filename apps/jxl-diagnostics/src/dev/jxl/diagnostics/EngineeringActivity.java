package dev.jxl.diagnostics;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import dev.jxl.hardware.CapabilityRegistry;
import dev.jxl.hardware.HardwareSession;
import dev.jxl.hardware.HardwareState;
import dev.jxl.hardware.Operations;
import dev.jxl.hardware.StockPlatform;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.EnumMap;
import java.util.Locale;

public final class EngineeringActivity extends Activity implements HardwareSession.Listener {
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private final ArrayDeque<String> log = new ArrayDeque<>();
    private final EnumMap<CapabilityRegistry, String> observations = new EnumMap<>(CapabilityRegistry.class);
    private HardwareSession session;
    private BroadcastReceiver receiver;
    private CapabilityRegistry page = CapabilityRegistry.OVERVIEW;
    private LinearLayout body;
    private TextView summary, journal;
    private String lastResult = "—", latestCallback = "—", lastError = "—", media = "—";
    private boolean baselineApproved;
    private int frequency = 875;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (12 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        Spinner sections = spinner(CapabilityRegistry.values());
        layout.addView(sections);
        ScrollView scroller = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(body);
        layout.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);
        sections.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                page = CapabilityRegistry.values()[index];
                render();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        render();
    }

    @Override protected void onStart() {
        super.onStart();
        receiver = StockPlatform.observe(this, detail -> event("Untrusted broadcast", detail));
    }

    @Override protected void onStop() {
        unregisterReceiver(receiver);
        disconnect();
        super.onStop();
    }

    private void connect() {
        disconnect();
        session = new HardwareSession(this, this);
        session.connect();
        render();
    }

    private void disconnect() {
        HardwareSession previous = session;
        session = null;
        baselineApproved = false;
        if (previous != null) previous.close();
        render();
    }

    private void render() {
        body.removeAllViews();
        label(page.description);
        summary = label("");
        journal = null;
        boolean ready = session != null && session.isReady() && !session.isBusy();
        if (page == CapabilityRegistry.OVERVIEW) {
            button("Connect / reconnect XT", this::connect).setEnabled(session == null);
            button("Disconnect XT", this::disconnect).setEnabled(session != null);
            button("Open preserved volume diagnostic", () ->
                    startActivity(new Intent(this, MainActivity.class)));
        }
        if (page == CapabilityRegistry.VOLUME) {
            button("Read Android media volume", () -> {
                media = StockPlatform.mediaVolume(this);
                event("Android media", media);
            });
            button("Confirm parked volume baseline", this::authorizeBaseline).setEnabled(ready);
        }
        Spinner stations = null;
        if (page == CapabilityRegistry.FM) {
            String[] options = new String[206];
            for (int i = 0; i < options.length; i++) options[i] = String.format(Locale.US, "%.1f MHz", (i + 875) / 10.0);
            stations = spinner(options);
            stations.setSelection(frequency - 875);
            stations.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                    frequency = 875 + index;
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {}
            });
            body.addView(stations);
        }
        for (Operations operation : Operations.values()) {
            if (operation.category.equals(page.title)) {
                boolean volumeWrite = page == CapabilityRegistry.VOLUME && operation.changesState;
                button(operation.label, () -> invoke(operation)).setEnabled(ready && (!volumeWrite || baselineApproved));
            }
        }
        if (page == CapabilityRegistry.SOURCE || page == CapabilityRegistry.EQ) {
            for (StockPlatform.Screen screen : StockPlatform.Screen.values()) {
                if (page == CapabilityRegistry.SOURCE || screen == StockPlatform.Screen.EQ) {
                    button("Open stock " + screen.name(), () -> confirm("Open stock " + screen.name(),
                            "Confirm parked and note the current source or preset so you can restore it with stock controls.",
                            () -> StockPlatform.open(this, screen)));
                }
            }
        }
        if (page == CapabilityRegistry.LOGS || page == CapabilityRegistry.EVENTS) {
            journal = label("");
            journal.setTextIsSelectable(true);
        }
        if (page == CapabilityRegistry.MATRIX) {
            for (CapabilityRegistry item : CapabilityRegistry.values()) {
                if (item != page) label(item.title + "\n" + item.description);
            }
        }
        refresh();
    }

    private void authorizeBaseline() {
        confirm("Authorize volume trial",
                "Confirm the vehicle is parked, the source is playing safely at stock level 2–7, and the fresh XT read matches the stock level. If muted, confirm this level was comfortably quiet before muting.",
                () -> {
                    session.approveVolume();
                    baselineApproved = true;
                    event("Operator", "Volume baseline authorized");
                    render();
                });
    }

    private void invoke(Operations operation) {
        Integer argument = operation == Operations.FM_TUNE ? frequency : null;
        if (!operation.changesState) {
            session.submit(operation, argument);
            return;
        }
        confirm(operation.label,
                "Confirm parked, quiet playback and the appropriate stock source. Record the baseline and stop on unexpected behavior. Restore using the stock controls if needed.",
                () -> {
                    session.approveOnce(operation);
                    session.submit(operation, argument);
                });
    }

    private void confirm(String title, String message, Runnable action) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm once", (dialog, which) -> {
                    try {
                        action.run();
                    } catch (RuntimeException error) {
                        event("Failure", error.toString());
                    }
                }).show();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent key) {
        switch (key.getKeyCode()) {
            case KeyEvent.KEYCODE_VOLUME_UP: case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE: case KeyEvent.KEYCODE_HEADSETHOOK:
                event("Android key", KeyEvent.keyCodeToString(key.getKeyCode())
                        + " action=" + key.getAction() + " repeat=" + key.getRepeatCount());
                break;
        }
        return super.dispatchKeyEvent(key);
    }

    @Override public void changed() { render(); }

    @Override public void event(String kind, String detail) {
        String entry = clock.format(new Date()) + " " + kind + " · " + detail;
        if (log.size() == 100) log.removeFirst();
        log.addLast(entry);
        if ("Failure".equals(kind) || "Rejected".equals(kind)) lastError = entry;
        if ("Failure".equals(kind) && session != null && !session.isReady()) {
            session = null;
            baselineApproved = false;
            render();
        }
        if ("Callback".equals(kind) || "Untrusted broadcast".equals(kind)) latestCallback = entry;
        if ("Binder accepted".equals(kind) || kind.startsWith("Vendor state")) lastResult = entry;
        if (detail.startsWith("onReverseStatus")) observations.put(CapabilityRegistry.REVERSE, entry);
        if (detail.startsWith("onSleepStatus") || detail.contains(".ACC_") || detail.contains(".DO_SLEEP")
                || detail.contains(".DO_WAKEUP")) observations.put(CapabilityRegistry.POWER, entry);
        if (detail.startsWith("onBtConnectedStatus") || detail.contains("BT_MUSIC_PLAYING_STATE")
                || detail.contains("com.tw.btmusic.info")) observations.put(CapabilityRegistry.BLUETOOTH, entry);
        if ("Android key".equals(kind)) observations.put(CapabilityRegistry.STEERING, entry);
        if ("Vendor state matched".equals(kind) && session != null) {
            if (detail.startsWith(Operations.RESTORE.label)) baselineApproved = false;
            media = StockPlatform.mediaVolume(this);
            if (log.size() == 100) log.removeFirst();
            log.addLast(clock.format(new Date()) + " " + media);
        }
        refresh();
    }

    private void refresh() {
        HardwareState volume = session == null ? null : session.volume();
        String connection = session == null ? "Disconnected" : session.isReady() ? "Connected" : "Connecting";
        summary.setText(connection + (session != null && session.isBusy() ? " · Busy" : "")
                + "\n" + (volume == null ? "XT volume unknown" : volume + " · read "
                + Math.max(0, (SystemClock.elapsedRealtime() - volume.observedMillis) / 1000) + "s ago")
                + "\n" + media + "\nObserved: " + observations.getOrDefault(page, "—")
                + "\nLatest callback: " + latestCallback + "\nLast result: " + lastResult + "\nLast error: " + lastError);
        if (journal != null) journal.setText(String.join("\n", log));
    }

    private <T> Spinner spinner(T[] items) {
        Spinner view = new Spinner(this);
        ArrayAdapter<T> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        view.setAdapter(adapter);
        return view;
    }

    private TextView label(String content) {
        TextView text = new TextView(this);
        text.setText(content);
        body.addView(text);
        return text;
    }

    private Button button(String title, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setOnClickListener(view -> action.run());
        body.addView(button);
        return button;
    }
}
