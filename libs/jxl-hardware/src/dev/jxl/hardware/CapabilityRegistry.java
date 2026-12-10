package dev.jxl.hardware;

public enum CapabilityRegistry {
    OVERVIEW("Overview", "Ordinary-app Binder connection verified in Diagnostics 0.1/0.2. This build awaits device qualification."),
    VOLUME("Volume and mute", "XT level read and FM gain qualified in earlier builds. Mute and Bluetooth gain await qualification. Android media level is a separate observation."),
    EQ("Equalizer and DSP", "Stock EQ supports hardware variants. Preset, band, bass, treble, loudness and zone IPC are unknown. Use stock controls and restore manually."),
    SOURCE("Audio sources", "Stock activities are launchable. Current source, headless source control and source-change callbacks have no established ordinary-app contract."),
    FM("FM radio", "XT tune, seek and preset navigation relay to the registered stock radio client. Acceptance is not tuner confirmation. Frequency, band, presets and RDS readback are unavailable here."),
    BLUETOOTH("Bluetooth", "Stock playback and wheel Next/Previous verified. XT relay and vendor observations in this build await testing. Device identity and separate play/pause are unverified."),
    STEERING("Steering wheel", "Observe Android keys delivered to this foreground activity. Raw wheel, long presses and forwarding depend on stock routing. No forwarding is installed."),
    REVERSE("Reverse camera state", "Passive XT callback, raw integer. Getter is a no-op. Camera activation and external streaming are restricted. Use the stock display."),
    POWER("Power and lifecycle", "Passive raw XT sleep callback and untrusted stock ACC/sleep/wake broadcasts. Keep stock ignition and power logic."),
    EVENTS("Hardware event monitor", "Timestamped events from XT, Android key delivery and stock broadcasts. Broadcasts are unverified hints."),
    LOGS("Diagnostic logs", "Connection, callbacks and command outcomes. Audible/physical response must be observed separately."),
    MATRIX("Capability matrix", "Status is scoped to the tested route and build.");

    public final String title;
    public final String description;

    CapabilityRegistry(String title, String description) {
        this.title = title;
        this.description = description;
    }

    @Override public String toString() { return title; }
}
