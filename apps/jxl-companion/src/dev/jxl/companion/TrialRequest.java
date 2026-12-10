package dev.jxl.companion;

/** Restricted parked route grammar. FM values are observed baselines in tenths of MHz. */
final class TrialRequest {
    enum Group { AUDIO, FM, BT }
    final Group group;
    final String operation;
    final int baseline;

    private TrialRequest(Group group, String operation, int baseline) {
        this.group = group;
        this.operation = operation;
        this.baseline = baseline;
    }

    static TrialRequest parse(String path) {
        if (path.matches("BT_(NEXT|PREVIOUS|TOGGLE)")) return new TrialRequest(Group.BT, path, -1);
        String[] parts = path.split("/", -1);
        if (parts.length != 2) throw new IllegalArgumentException();
        String op = parts[0];
        if (op.matches("STEP_UP|MUTE|RESTORE|ACK_RESTORED") && parts[1].matches("[2-8]")) {
            int level = Integer.parseInt(parts[1]);
            if (level == 8 && (op.equals("STEP_UP") || op.equals("MUTE"))) throw new IllegalArgumentException();
            return new TrialRequest(Group.AUDIO, op, level);
        }
        if (op.matches("FM_(TUNE|SEEK_UP|SEEK_DOWN|NEXT|PREVIOUS)|RESTORE_FM|CONFIRM_FM")
                && parts[1].matches("[1-9][0-9]{2,3}")) {
            int frequency = Integer.parseInt(parts[1]);
            if (frequency >= 875 && frequency <= 1080) return new TrialRequest(Group.FM, op, frequency);
        }
        throw new IllegalArgumentException();
    }
}
