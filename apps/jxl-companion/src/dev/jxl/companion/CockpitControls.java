package dev.jxl.companion;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;

/** Capability description and state returned by the controller backend.
 * IDs and values are product protocol values, never vendor transactions. */
interface CockpitControls {
    Map<String,Object> state();
    Map<String,Object> set(long revision, String id, int value);
}

final class SimulatedCockpit implements CockpitControls {
    private static final int[] STATIONS = {881, 945, 987, 1023, 1061};
    private final int[] slots = {881, 945, 987};
    private final Map<String, Field> fields = new LinkedHashMap<>();
    private OfflineSoundProfile sound = new OfflineSoundProfile();
    private String savedSound = sound.encode();
    private long revision;
    interface Save { boolean store(String profile, int[] presets); }
    private final Save storage;
    private int track = 1;
    private String lastKey = "None";

    static final class StorageFailure extends RuntimeException {}

    private static final class Field {
        final String group, label;
        final int min, max;
        final String[] choices;
        int value;
        Field(String group, String label, int min, int max, int value, String[] choices) {
            this.group = group; this.label = label; this.min = min; this.max = max;
            this.value = value; this.choices = choices;
        }
    }

    SimulatedCockpit() { this(null, null, (profile, presets) -> true); }

    SimulatedCockpit(String profile, int[] presets, Save storage) {
        this.storage = storage;
        if (profile != null) {
            try { savedSound = OfflineSoundProfile.decode(profile).encode(); }
            catch (IllegalArgumentException ignored) { /* Reject damaged offline preferences. */ }
        }
        if (presets != null && presets.length == slots.length) {
            for (int i = 0; i < slots.length; i++)
                if (presets[i] >= 875 && presets[i] <= 1080) slots[i] = presets[i];
        }
        field("volume","sound","Volume",0,30,7);
        choice("mute","sound","Mute","Off","On");
        choice("preset","sound","Equalizer preset","Flat","Voice","Warm","Bright","Custom");
        for (int i = 0; i < OfflineSoundProfile.BANDS.length; i++)
            field("band"+i,"sound",OfflineSoundProfile.BANDS[i]+" · dB",-6,6,0);
        field("bass","sound","Bass",-6,6,0);
        field("treble","sound","Treble",-6,6,0);
        choice("loudness","sound","Loudness","Off","On");
        field("balance","sound","Balance · left / right",-4,4,0);
        field("fade","sound","Fade · rear / front",-4,4,0);
        choice("zone","sound","Speaker zone","Center","Front left","Front right","Rear left","Rear right","Custom");
        choice("profile","sound","Sound profile","Save","Restore","Neutral");
        choice("source","media","Audio source","Bluetooth","FM","AUX","Local media");
        choice("btlink","media","Bluetooth connection fixture","Disconnected","Connected");
        put("btlink",1);
        choice("play","media","Bluetooth playback","Paused","Playing");
        choice("skip","media","Bluetooth track","Previous","Next");
        field("frequency","radio","FM frequency · MHz",875,1080,945);
        choice("seek","radio","Station seek","Down","Up");
        choice("save","radio","Store station","P1","P2","P3");
        choice("recall","radio","Recall station","P1","P2","P3");
        choice("reverse","vehicle","Reverse observation fixture","Inactive","Active");
        choice("power","vehicle","Power observation fixture","Awake","Asleep","Accessory");
        choice("key","vehicle","Steering input fixture","Volume −","Volume +","Previous","Next","Play / pause");
    }

    private void field(String id,String group,String label,int min,int max,int value) {
        fields.put(id,new Field(group,label,min,max,value,new String[0]));
    }
    private void choice(String id,String group,String label,String... choices) {
        fields.put(id,new Field(group,label,0,choices.length-1,0,choices));
    }
    private int value(String id) { return fields.get(id).value; }
    private void put(String id,int v) { fields.get(id).value = v; }

    @Override public synchronized Map<String,Object> state() {
        List<Map<String,Object>> controls = new ArrayList<>();
        for (Map.Entry<String,Field> entry : fields.entrySet()) {
            Field f = entry.getValue();
            Map<String,Object> item = new LinkedHashMap<>();
            item.put("id",entry.getKey());
            item.put("group",f.group);
            item.put("label",f.label);
            item.put("min",f.min);
            item.put("max",f.max);
            item.put("value",f.value);
            item.put("choices",Arrays.asList(f.choices));
            controls.add(item);
        }
        Map<String,Object> state = new LinkedHashMap<>();
        state.put("mode","simulated");
        state.put("schema",1);
        state.put("revision",revision);
        state.put("controls",controls);
        state.put("track",track);
        state.put("stations",Arrays.asList(slots[0],slots[1],slots[2]));
        state.put("lastKey",lastKey);
        for (String id : Arrays.asList("reverse","power")) {
            Field f = fields.get(id);
            state.put(id,f.choices[f.value]);
        }
        return state;
    }

    @Override public synchronized Map<String,Object> set(long expected,String id,int n) {
        if (expected != revision) throw new IllegalStateException("stale_revision");
        Field f = fields.get(id);
        if (f == null || n < f.min || n > f.max || ("preset".equals(id) && n == 4)
                || ("zone".equals(id) && n == 5)) throw new IllegalArgumentException("invalid_control");
        if (("play".equals(id) || "skip".equals(id)) && value("btlink") == 0)
            throw new IllegalArgumentException("bluetooth_disconnected");
        switch (id) {
            case "btlink":
                if (n == 0) put("play",0);
                break;
            case "preset": sound.select(OfflineSoundProfile.Preset.values()[n]); break;
            case "bass": sound.bass(n); break;
            case "treble": sound.treble(n); break;
            case "loudness": sound.loudness(n == 1); break;
            case "balance": sound.zone(n,sound.fade()); break;
            case "fade": sound.zone(sound.balance(),n); break;
            case "zone": sound.zone(n==0 ? 0 : n%2==1 ? -2 : 2, n==0 ? 0 : n<=2 ? 2 : -2); break;
            case "profile":
                if (n==0) {
                    String profile = sound.encode();
                    if (!storage.store(profile, slots.clone())) throw new StorageFailure();
                    savedSound = profile;
                }
                if (n==1) sound = OfflineSoundProfile.decode(savedSound);
                if (n==2) sound = new OfflineSoundProfile();
                break;
            case "seek":
                int current = value("frequency");
                int next = n==1 ? STATIONS[0] : STATIONS[STATIONS.length-1];
                for (int i=0; i<STATIONS.length; i++) {
                    int candidate = STATIONS[n==1 ? i : STATIONS.length-1-i];
                    if (n==1 ? candidate>current : candidate<current) { next=candidate; break; }
                }
                put("frequency",next); break;
            case "save":
                int[] nextSlots = slots.clone();
                nextSlots[n] = value("frequency");
                if (!storage.store(savedSound, nextSlots)) throw new StorageFailure();
                slots[n] = nextSlots[n];
                break;
            case "recall": put("frequency",slots[n]); break;
            case "skip": track = Math.floorMod(track-1+(n==1?1:-1),6)+1; break;
            case "key":
                lastKey=f.choices[n];
                if(n<2) put("volume",Math.max(0,Math.min(30,value("volume")+(n==1?1:-1))));
                else if(value("btlink")==0 || value("source")!=0) break;
                else if(n<4) track=Math.floorMod(track-1+(n==3?1:-1),6)+1;
                else put("play",1-value("play"));
                break;
            default:
                if(id.startsWith("band")) sound.band(Integer.parseInt(id.substring(4)),n);
        }
        put(id,n);
        put("preset",sound.preset().ordinal());
        for(int i=0;i<OfflineSoundProfile.BANDS.length;i++) put("band"+i,sound.band(i));
        put("bass",sound.bass()); put("treble",sound.treble()); put("loudness",sound.loudness()?1:0);
        int x=sound.balance(), y=sound.fade();
        put("balance",x); put("fade",y);
        put("zone",x==0 && y==0 ? 0 : Math.abs(x)==2 && Math.abs(y)==2 ? (y>0?1:3)+(x>0?1:0) : 5);
        revision++;
        return state();
    }
}
