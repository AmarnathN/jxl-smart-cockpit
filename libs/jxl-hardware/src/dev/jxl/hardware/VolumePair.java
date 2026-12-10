package dev.jxl.hardware;

final class VolumePair {
    private Integer level, status;

    boolean add(int code, int value) {
        if (code == 1 && level == null && value >= 0) {
            level = value;
        } else if (code == 2 && status == null && (value == 0 || value == 1)) {
            status = value;
        } else {
            throw new IllegalStateException("Invalid or duplicate volume callback");
        }
        return level != null && status != null;
    }

    HardwareState state(long now) {
        return new HardwareState(level, status, now);
    }
}
