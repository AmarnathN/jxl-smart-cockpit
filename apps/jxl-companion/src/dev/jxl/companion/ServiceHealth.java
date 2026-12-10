package dev.jxl.companion;

/** Local diagnostic snapshot. Only typed states and counters can enter a copied report. */
final class ServiceHealth {
    final boolean running, simulated, binder, listening, controllerRecent;
    final int callbacks, failures;
    final long lastCallback;
    static final ServiceHealth STOPPED = new ServiceHealth(false,false,false,false,false,0,0,-1);

    ServiceHealth(boolean running, boolean simulated, boolean binder, boolean listening,
                  boolean controllerRecent, int callbacks, int failures, long lastCallback) {
        this.running=running;
        this.simulated=simulated;
        this.binder=binder;
        this.listening=listening;
        this.controllerRecent=controllerRecent;
        this.callbacks=callbacks;
        this.failures=failures;
        this.lastCallback=lastCallback;
    }

    String headline() {
        if (!running) return "Service stopped";
        if (!listening) return "Waiting for private network";
        if (simulated) return "Simulated car online";
        return binder ? "JXL connected" : "Waiting for XT";
    }

    String report(long now, boolean paired) {
        String age = lastCallback < 0 ? "None" : Math.max(0,now-lastCallback)/1000 + " s ago";
        return "Service · " + (running ? "Running" : "Stopped")
            + "\nPrivate TLS listener · " + (listening ? "Listening" : "Offline")
            + "\nPairing · " + (paired ? "Enrolled" : "Unpaired")
            + "\nController activity (30 s) · " + (controllerRecent ? "Observed" : "None")
            + "\nXT Binder · " + (!running ? "Offline" : simulated ? "Unused in simulation" : binder ? "Connected" : "Unavailable")
            + "\nXT callbacks · " + callbacks + "\nLast callback · " + age
            + "\nHardware failures this run · " + failures;
    }

    String guidance(boolean paired) {
        if (!running) return "Choose the private network and start Companion.";
        if (!listening) return "Check the selected Wi-Fi interface and hotspot.";
        if (!paired) return "Open Pairing to connect Smart Cockpit.";
        if (!controllerRecent) return "Open Smart Cockpit on the same private network.";
        if (!simulated && !binder) return "The network is available. Companion is retrying the XT service.";
        return simulated ? "Smart Cockpit can use the simulated controls." : "Manage everyday controls from Smart Cockpit.";
    }
}
