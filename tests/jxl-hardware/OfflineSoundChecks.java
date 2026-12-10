package dev.jxl.companion;

public final class OfflineSoundChecks {
    private static void rejects(Runnable operation) {
        try { operation.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejection");
    }

    public static void main(String[] args) {
        OfflineSoundProfile p = new OfflineSoundProfile();
        String neutral = p.encode();
        for (OfflineSoundProfile.Preset preset : OfflineSoundProfile.Preset.values()) {
            if (preset == OfflineSoundProfile.Preset.CUSTOM) continue;
            p.select(preset);
            assert OfflineSoundProfile.decode(p.encode()).preset() == preset;
        }
        p.band(3, -4); p.bass(6); p.treble(-6); p.zone(-4,4); p.loudness(true);
        String draft = p.encode();
        OfflineSoundProfile restored = OfflineSoundProfile.decode(draft);
        assert restored.preset() == OfflineSoundProfile.Preset.CUSTOM;
        assert restored.encode().equals(draft);
        rejects(() -> p.zone(1,5));
        rejects(() -> p.band(3,7));
        rejects(() -> p.treble(-7));
        rejects(() -> OfflineSoundProfile.decode(draft.replace("CUSTOM", "FLAT")));
        rejects(() -> OfflineSoundProfile.decode("v2,unknown"));
        assert p.encode().equals(draft);
        assert OfflineSoundProfile.decode(neutral).encode().equals(new OfflineSoundProfile().encode());
        System.out.println("Offline sound profile checks passed");
    }
}
