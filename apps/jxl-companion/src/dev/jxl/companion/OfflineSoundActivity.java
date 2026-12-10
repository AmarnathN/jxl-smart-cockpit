package dev.jxl.companion;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import java.util.Locale;

/** A local editor with no binding, transport, or hardware adapter. */
public final class OfflineSoundActivity extends Activity {
    private OfflineSoundProfile profile;
    private LinearLayout body;
    private ScrollView scroll;
    private TextView presetLabel;
    private static final String SLOT = "sound_profile";
    private interface Change { void set(int value); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        profile = new OfflineSoundProfile();
        String message = "";
        try {
            String saved = state == null ? saved() : state.getString("draft", saved());
            if (saved != null) profile = OfflineSoundProfile.decode(saved);
        } catch (IllegalArgumentException invalid) { message = "Invalid offline profile. Showing neutral settings."; }
        scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        body.setPadding(pad,pad,pad,pad);
        scroll.addView(body);
        setContentView(scroll);
        render();
        if (!message.isEmpty()) notice(message);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("draft", profile.encode());
    }

    private String saved() {
        return getSharedPreferences("offline_sound", MODE_PRIVATE).getString(SLOT, null);
    }

    private TextView text(String value, int size) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        body.addView(label);
        return label;
    }

    private void button(LinearLayout parent, String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
    }

    private void slider(String name, int limit, int initial, Change change) {
        TextView label = text(name + "  " + initial, 16);
        SeekBar bar = new SeekBar(this);
        bar.setContentDescription(name);
        bar.setMax(2 * limit);
        bar.setProgress(initial + limit);
        body.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (!user) return;
                int n = progress - limit;
                change.set(n);
                label.setText(name + "  " + n);
                presetLabel.setText(presetTitle());
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
    }

    private String presetTitle() {
        return "Preset · " + profile.preset().name().toLowerCase(Locale.ROOT);
    }

    private void render() {
        int y = scroll.getScrollY();
        body.removeAllViews();
        text("Offline sound studio", 24);
        text("Simulation · Changes affect only this profile. Audio output and JXL settings are unchanged.", 16);
        presetLabel = text(presetTitle(), 20);
        for (OfflineSoundProfile.Preset p : OfflineSoundProfile.Preset.values()) {
            if (p != OfflineSoundProfile.Preset.CUSTOM)
                button(body, p.name().toLowerCase(Locale.ROOT), () -> { profile.select(p); render(); });
        }
        text("Equalizer · demo dB", 20);
        for (int i = 0; i < OfflineSoundProfile.BANDS.length; i++) {
            final int band = i;
            slider(OfflineSoundProfile.BANDS[i], 6, profile.band(i), n -> profile.band(band, n));
        }
        slider("Bass", 6, profile.bass(), profile::bass);
        slider("Treble", 6, profile.treble(), profile::treble);
        Switch loudness = new Switch(this);
        loudness.setText("Loudness");
        loudness.setChecked(profile.loudness());
        loudness.setOnCheckedChangeListener((view, enabled) -> profile.loudness(enabled));
        body.addView(loudness);
        text("Speaker zones", 20);
        slider("Left (−) / right (+)", 4, profile.balance(), n -> profile.zone(n, profile.fade()));
        slider("Rear (−) / front (+)", 4, profile.fade(), n -> profile.zone(profile.balance(), n));
        zoneChoice("Front left", -2, 2);
        zoneChoice("Front right", 2, 2);
        zoneChoice("Rear left", -2, -2);
        zoneChoice("Rear right", 2, -2);
        zoneChoice("Center speakers", 0, 0);
        button(body, "Save offline profile", () -> {
            boolean ok = getSharedPreferences("offline_sound", MODE_PRIVATE).edit()
                .putString(SLOT, profile.encode()).commit();
            notice(ok ? "Offline profile saved" : "Could not save profile");
        });
        button(body, "Restore saved profile", () -> {
            if (saved() == null) { notice("Save a profile first"); return; }
            try { profile = OfflineSoundProfile.decode(saved()); render(); notice("Saved profile restored"); }
            catch (IllegalArgumentException invalid) { notice("Invalid saved profile"); }
        });
        button(body, "Reset draft to neutral", () -> { profile = new OfflineSoundProfile(); render(); });
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void zoneChoice(String name, int balance, int fade) {
        button(body, name, () -> { profile.zone(balance, fade); render(); });
    }

    private void notice(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
