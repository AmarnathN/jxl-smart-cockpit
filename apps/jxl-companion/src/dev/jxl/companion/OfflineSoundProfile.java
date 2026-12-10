package dev.jxl.companion;

import java.util.Arrays;

/** Offline fixture units only. No value in this class is a TW wire parameter. */
final class OfflineSoundProfile {
    enum Preset { FLAT, VOICE, WARM, BRIGHT, CUSTOM }
    static final String[] BANDS = {"100 Hz", "400 Hz", "1 kHz", "4 kHz", "10 kHz"};
    private static final int[][] CURVES = {
        {0,0,0,0,0}, {-2,-1,2,2,0}, {2,1,0,-1,-2}, {-1,0,0,1,2}
    };
    private final int[] bands = new int[BANDS.length];
    private Preset preset = Preset.FLAT;
    private int bass, treble, balance, fade;
    private boolean loudness;

    Preset preset() { return preset; }
    int band(int index) { return bands[index]; }
    int bass() { return bass; }
    int treble() { return treble; }
    int balance() { return balance; }
    int fade() { return fade; }
    boolean loudness() { return loudness; }

    void select(Preset next) {
        if (next == Preset.CUSTOM) throw new IllegalArgumentException("Edit a band for Custom");
        System.arraycopy(CURVES[next.ordinal()], 0, bands, 0, bands.length);
        preset = next;
    }

    private static int bounded(int n, int limit) {
        if (n < -limit || n > limit) throw new IllegalArgumentException("Outside demo range");
        return n;
    }

    void band(int i, int n) {
        bands[i] = bounded(n, 6);
        preset = Preset.CUSTOM;
    }
    void bass(int n) { bass = bounded(n, 6); }
    void treble(int n) { treble = bounded(n, 6); }
    void zone(int x, int y) {
        bounded(x, 4); bounded(y, 4);
        balance = x; fade = y;
    }
    void loudness(boolean enabled) { loudness = enabled; }

    String encode() {
        StringBuilder s = new StringBuilder("v1,").append(preset.name());
        for (int n : bands) s.append(',').append(n);
        return s.append(',').append(bass).append(',').append(treble).append(',')
            .append(balance).append(',').append(fade).append(',').append(loudness ? 1 : 0).toString();
    }

    static OfflineSoundProfile decode(String raw) {
        if (raw == null || raw.length() > 96) throw new IllegalArgumentException("Invalid profile");
        String[] f = raw.split(",", -1);
        if (f.length != 12 || !"v1".equals(f[0])) throw new IllegalArgumentException("Invalid profile version");
        OfflineSoundProfile p = new OfflineSoundProfile();
        for (int i = 0; i < p.bands.length; i++) p.band(i, Integer.parseInt(f[i+2]));
        p.preset = Preset.valueOf(f[1]);
        if (p.preset != Preset.CUSTOM && !Arrays.equals(p.bands, CURVES[p.preset.ordinal()]))
            throw new IllegalArgumentException("Preset and bands disagree");
        p.bass(Integer.parseInt(f[7]));
        p.treble(Integer.parseInt(f[8]));
        p.zone(Integer.parseInt(f[9]), Integer.parseInt(f[10]));
        if (!"0".equals(f[11]) && !"1".equals(f[11])) throw new IllegalArgumentException("Invalid loudness");
        p.loudness("1".equals(f[11]));
        return p;
    }
}
