package dev.jxl.hardware;

public final class HardwareState {
    public final int level;
    public final boolean muted;
    public final long observedMillis;

    public HardwareState(int level, int muteStatus, long observedMillis) {
        if (level < 0 || (muteStatus != 0 && muteStatus != 1)) {
            throw new IllegalArgumentException("Invalid XT volume/mute callback");
        }
        this.level = level;
        this.muted = muteStatus == 0;
        this.observedMillis = observedMillis;
    }

    public boolean isFresh(long now) {
        long age = now - observedMillis;
        return age >= 0 && age <= 15000;
    }

    public boolean matches(HardwareState other) {
        return level == other.level && muted == other.muted;
    }

    @Override
    public String toString() {
        return "XT " + level + (muted ? " muted" : " unmuted");
    }
}
