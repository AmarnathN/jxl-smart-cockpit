package dev.jxl.companion;

import java.util.List;
import java.util.Map;

public final class CockpitControlChecks {
    private final CockpitControls backend = new SimulatedCockpit();
    private long revision;
    private Map<String,Object> set(String id,int value) {
        Map<String,Object> result = backend.set(revision++,id,value);
        assert result.get("revision").equals(revision);
        return result;
    }
    private int value(String id) {
        for(Object raw : (List<?>)backend.state().get("controls")) {
            Map<?,?> field=(Map<?,?>)raw;
            if(id.equals(field.get("id"))) return (int)field.get("value");
        }
        throw new AssertionError(id);
    }
    private void run() {
        assert backend.state().get("mode").equals("simulated");
        set("preset",1); assert value("band2")==2;
        set("band2",-3); assert value("preset")==4;
        set("zone",4); assert value("balance")==2 && value("fade")==-2;
        set("profile",0); set("profile",2); set("profile",1); assert value("band2")==-3;
        set("source",1); set("frequency",957); set("save",1); set("seek",1); assert value("frequency")==987;
        set("recall",1); assert value("frequency")==957;
        set("source",0); set("play",1); set("key",3); assert backend.state().get("track").equals(2);
        set("btlink",0); assert value("play")==0;
        set("reverse",1); set("power",2); assert backend.state().get("reverse").equals("Active");
        try { backend.set(revision,"play",1); throw new AssertionError(); } catch(IllegalArgumentException ok) {}
        try { backend.set(revision,"volume",31); throw new AssertionError(); } catch(IllegalArgumentException ok) {}
        try { backend.set(0,"volume",1); throw new AssertionError(); } catch(IllegalStateException ok) {}
        try { backend.set(revision,"arbitrary",1); throw new AssertionError(); } catch(IllegalArgumentException ok) {}
        assert backend.state().get("revision").equals(revision);
        CockpitControls noStore = new SimulatedCockpit(null, null, (profile,presets) -> false);
        try { noStore.set(0,"save",0); throw new AssertionError(); }
        catch (SimulatedCockpit.StorageFailure expected) {}
        assert noStore.state().get("revision").equals(0L);
        CockpitControls restart = new SimulatedCockpit(null,new int[]{901,960,1060},(p,f)->true);
        assert restart.state().get("stations").equals(java.util.Arrays.asList(901,960,1060));
    }
    public static void main(String[] args) { new CockpitControlChecks().run(); System.out.println("Paired cockpit command model passed"); }
}
