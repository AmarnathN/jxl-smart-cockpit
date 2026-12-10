package dev.jxl.hardware;

import android.content.BroadcastReceiver;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import java.util.function.Consumer;

/** Public platform entry points and passive, untrusted OEM event observations. */
public final class StockPlatform {
    public enum Screen {
        EQ("com.tw.eq", "com.tw.eq.EQActivity"),
        FM("com.tw.radio", "com.tw.radio.RadioActivity"),
        BLUETOOTH("com.tw.bt", "com.tw.bt.ATBluetoothActivity"),
        AUX("com.tw.auxin", "com.tw.auxin.AuxInActivity"),
        MUSIC("com.tw.media", "com.tw.music.MusicActivity");

        private final String packageName, activity;

        Screen(String packageName, String activity) {
            this.packageName = packageName;
            this.activity = activity;
        }
    }

    private static final String VOICE = "com.unisound.intent.action.";
    private static final String PLAYING = VOICE + "BT_MUSIC_PLAYING_STATE";
    private static final String METADATA = "com.tw.btmusic.info";

    public static String mediaVolume(Context context) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        return "Android STREAM_MUSIC " + audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                + "/" + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    }

    public static void open(Context context, Screen screen) {
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(screen.packageName, screen.activity));
        if (!(context instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    public static BroadcastReceiver observe(Context context, Consumer<String> event) {
        IntentFilter filter = new IntentFilter();
        for (String action : new String[]{"ACC_ON", "ACC_OFF", "DO_SLEEP", "DO_WAKEUP"}) {
            filter.addAction(VOICE + action);
        }
        filter.addAction(PLAYING);
        filter.addAction(METADATA);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context owner, Intent intent) {
                try {
                    String action = intent.getAction();
                    String detail = "";
                    if (PLAYING.equals(action)) detail = " raw=" + intent.getIntExtra("mPlayState", -1);
                    if (METADATA.equals(action)) {
                        detail = " title=" + limited(intent.getStringExtra("musicTitle"))
                                + " artist=" + limited(intent.getStringExtra("musicaArtist"));
                    }
                    event.accept(action + detail);
                } catch (RuntimeException invalid) {
                    event.accept("Malformed stock event: " + invalid.getClass().getSimpleName());
                }
            }
        };
        context.registerReceiver(receiver, filter);
        return receiver;
    }

    private static String limited(String value) {
        return value == null ? "—" : value.substring(0, Math.min(value.length(), 80)).replaceAll("[\\p{Cntrl}]", " ");
    }

    private StockPlatform() {}
}
