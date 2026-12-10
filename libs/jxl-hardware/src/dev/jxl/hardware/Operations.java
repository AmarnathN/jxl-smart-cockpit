package dev.jxl.hardware;

/** Application-facing operations. Android Binder details remain in the transport. */
public enum Operations {
    VOLUME("Volume and mute", "Read XT volume and mute", false),
    STEP_UP("Volume and mute", "Volume +1", true),
    STEP_DOWN("Volume and mute", "Volume -1", true),
    MUTE("Volume and mute", "Mute", true),
    UNMUTE("Volume and mute", "Unmute", true),
    RESTORE("Volume and mute", "Restore baseline", true),
    FM_TUNE("FM radio", "Tune selected FM frequency", true),
    FM_SEEK_UP("FM radio", "Seek up", true),
    FM_SEEK_DOWN("FM radio", "Seek down", true),
    FM_NEXT("FM radio", "Next preset or seek", true),
    FM_PREVIOUS("FM radio", "Previous preset or seek", true),
    BT_STATUS("Bluetooth", "Read stock Bluetooth status", false),
    BT_TOGGLE("Bluetooth", "Toggle phone playback", true),
    BT_NEXT("Bluetooth", "Next track", true),
    BT_PREVIOUS("Bluetooth", "Previous track", true),
    OPEN_FM("Stock activity", "Open stock FM", true),
    OPEN_BLUETOOTH("Stock activity", "Open stock Bluetooth", true),
    OPEN_AUX("Stock activity", "Open stock AUX", true),
    OPEN_MUSIC("Stock activity", "Open stock local music", true),
    OPEN_EQ("Stock activity", "Open stock equalizer", true);

    public final String category;
    public final String label;
    public final boolean changesState;

    Operations(String category, String label, boolean changesState) {
        this.category = category;
        this.label = label;
        this.changesState = changesState;
    }
}
