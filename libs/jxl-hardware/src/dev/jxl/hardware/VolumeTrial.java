package dev.jxl.hardware;

final class VolumeTrial {
    private HardwareState baseline;
    private HardwareState changed;

    void approve(HardwareState observed, long now) {
        if (baseline != null || observed == null || !observed.isFresh(now)
                || observed.level < 2 || observed.level > 7) {
            throw new IllegalStateException("Read a fresh baseline between 2 and 7");
        }
        baseline = observed;
    }

    HardwareState target(Operations operation, HardwareState current) {
        if (baseline == null) {
            throw new IllegalStateException("No authorized audio baseline");
        }
        if (operation == Operations.RESTORE) {
            if (changed == null || !changed.matches(current)) {
                throw new IllegalStateException("Cannot restore from unexpected volume or mute state");
            }
            return baseline;
        }
        if (changed != null || !baseline.matches(current)) {
            throw new IllegalStateException("Baseline changed or step already used");
        }
        switch (operation) {
            case STEP_UP:
            case STEP_DOWN:
                if (current.muted) throw new IllegalStateException("Unmute before testing volume");
                return new HardwareState(current.level + (operation == Operations.STEP_UP ? 1 : -1), 1, 0);
            case MUTE:
            case UNMUTE:
                boolean mute = operation == Operations.MUTE;
                if (current.muted == mute) throw new IllegalStateException("Already in requested mute state");
                return new HardwareState(current.level, mute ? 0 : 1, 0);
            default: throw new IllegalArgumentException("Unsupported volume operation");
        }
    }

    public static boolean matchesJournal(int level, Operations step, HardwareState current, long now) {
        if (level < 2 || level > 7 || current == null || !current.isFresh(now)) return false;
        if (step == Operations.STEP_UP) return current.level == level + 1 && !current.muted;
        return step == Operations.MUTE && current.level == level && current.muted;
    }

    void acknowledgeBaseline(int level, HardwareState current, long now) {
        if (level < 2 || level > 7 || current == null || !current.isFresh(now) || current.level != level
                || current.muted || (baseline != null && !baseline.matches(current))) {
            throw new IllegalStateException("Current state differs from original safe baseline");
        }
        baseline = null;
        changed = null;
    }

    void recover(int level, Operations step, HardwareState current, long now) {
        if (baseline != null || !matchesJournal(level, step, current, now))
            throw new IllegalStateException("Interrupted trial state does not match its journal");
        baseline = new HardwareState(level, 1, now);
        changed = current;
    }

    void verified(Operations operation, HardwareState state) {
        if (operation == Operations.RESTORE) {
            baseline = null;
            changed = null;
        } else {
            changed = state;
        }
    }
}
