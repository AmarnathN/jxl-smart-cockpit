package dev.jxl.companion;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import dev.jxl.hardware.HardwareSession;
import dev.jxl.hardware.HardwareState;
import dev.jxl.hardware.Operations;
import dev.jxl.hardware.StockPlatform;
import dev.jxl.protocol.LocalHttp;
import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONException;
import org.json.JSONArray;
import org.json.JSONObject;

public final class CompanionService extends Service implements HardwareSession.Listener {
    private static final String CHANNEL = "jxl-control";
    private static final long FRESH_MS = 15000;
    static final ServiceTrace trace = new ServiceTrace();
    static volatile boolean running;
    static volatile ServiceHealth health = ServiceHealth.STOPPED;
    private int callbacks, failures;
    private long lastCallback = -1;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean queued = new AtomicBoolean();
    private volatile SecureApi api;
    static volatile SecureApi enrollmentListener;
    private volatile boolean stopped;
    private volatile String snapshot = "{\"protocol\":2,\"connected\":false}";
    private final ArrayDeque<String> events = new ArrayDeque<>();
    private volatile long lastControllerAt;
    private volatile String controller;
    private String result = "Waiting for XT";
    private String reverse, power, bluetooth;
    private long reverseObserved = -1;
    private String androidMedia;
    private HardwareSession hardware;
    private CockpitControls simulated;
    private Thread listenerThread;
    private String provisionedIp, provisionedNic;
    private volatile String boundIp;
    private boolean trialChanged, fmRestoreAccepted;
    private String commandId, commandPhase, commandDetail, commandPath;
    private boolean tracking;
    private java.util.function.BooleanSupplier commandGuard = () -> false;

    private android.content.SharedPreferences trial;

    private BroadcastReceiver receiver;
    private int retryDelay = 2000;
    private long retryAt;

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (running) return START_STICKY;
        String ip = getSharedPreferences("startup", MODE_PRIVATE).getString("address", null);
        if (ip == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        provisionedIp = ip;
        provisionedNic = getSharedPreferences("startup", MODE_PRIVATE).getString("interface", null);
        trial = getSharedPreferences("qualification_journal", MODE_PRIVATE);
        running = true;
        trace.add(ServiceTrace.Event.START,SystemClock.elapsedRealtime());
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "JXL Companion", NotificationManager.IMPORTANCE_LOW));
        PendingIntent launch = PendingIntent.getActivity(this, 0, new Intent(this, SetupActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(21, new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_manage)
                .setContentTitle("JXL Companion").setContentText("Local control service active")
                .setContentIntent(launch).build());

        if (getSharedPreferences("startup", MODE_PRIVATE).getBoolean("simulation", false)) {
            android.content.SharedPreferences saved = getSharedPreferences("simulated_car", MODE_PRIVATE);
            int[] slots = {saved.getInt("slot0",881),saved.getInt("slot1",945),saved.getInt("slot2",987)};
            simulated = new SimulatedCockpit(saved.getString("sound",null), slots,
                    (profile, presets) -> saved.edit().putString("sound",profile)
                        .putInt("slot0",presets[0]).putInt("slot1",presets[1]).putInt("slot2",presets[2]).commit());
        }
        if (simulated == null) receiver = StockPlatform.observe(this, value -> event("Untrusted broadcast", value));
        listenerThread = new Thread(() -> serve(ip), "cockpit-tls");
        listenerThread.start();
        main.post(tick);
        return START_STICKY;
    }

    private void serve(String ip) {
        long delay = 2000;
        while (!stopped) {
            startApi(ip);
            if (stopped) return;
            try { Thread.sleep(delay); } catch (InterruptedException end) { return; }
            delay = Math.min(30000, delay * 2);
        }
    }

    private void startApi(String ip) {
        try {
            String currentIp = LanEndpoint.address(provisionedNic, ip);
            if (currentIp == null) {
                trace.add(ServiceTrace.Event.NETWORK,SystemClock.elapsedRealtime());
                return;
            }
            InetAddress address = InetAddress.getByName(currentIp);
            TlsIdentity identity = TlsIdentity.load(this);
            SecureApi listener = new SecureApi(this, identity, address, this::request);
            boundIp = currentIp;
            api = listener;
            enrollmentListener = listener;
            if (stopped) {
                enrollmentListener = null;
                listener.close();
                return;
            }
            main.post(() -> {
                if (!stopped) {
                    trace.add(ServiceTrace.Event.LISTEN,SystemClock.elapsedRealtime());
                    publish();
                }
            });
            try (AutoCloseable advertisement = LanEndpoint.advertise(this, identity.fingerprint, currentIp)) {
                listener.run();
            } finally {
                enrollmentListener = null;
                listener.close();
                boundIp = null;
                if (!stopped) trace.add(ServiceTrace.Event.LOST,SystemClock.elapsedRealtime());
            }

        } catch (Exception failure) {
            main.post(() -> {
                if (!stopped) {
                    trace.add(failure instanceof java.net.BindException ? ServiceTrace.Event.PORT :
                            ServiceTrace.Event.TLS,SystemClock.elapsedRealtime());
                    publish();
                }
            });
        }
    }

    private SecureApi.Result request(LocalHttp request, String peer) {
        long now = SystemClock.elapsedRealtime();
        if (stopped) return SecureApi.reply("503 Service Unavailable", "{\"error\":\"stopping\"}");
        controller = peer;
        lastControllerAt = now;
        if ("GET".equals(request.method) && "/v2/state".equals(request.target)) {
            try {
                JSONObject view = new JSONObject(snapshot);
                long observed = view.optLong("observedElapsed", -1);
                long age = observed < 0 ? Long.MAX_VALUE : now - observed;
                long reverseTime = view.optLong("reverseObservedElapsed", -1);
                view.remove("reverseObservedElapsed");
                if (reverseTime >= 0 && reverseTime <= now) view.put("reverseAgeMs", now - reverseTime);
                view.remove("observedElapsed");
                if (simulated != null) view.put("cockpitControls", new JSONObject(simulated.state()));
                view.put("volumeAgeMs", observed < 0 ? JSONObject.NULL : age);
                view.put("fresh", view.optBoolean("connected") && age >= 0 && age <= FRESH_MS);
                return SecureApi.reply("200 OK", view.toString());
            } catch (JSONException invalid) {
                return SecureApi.reply("503 Service Unavailable", "{\"error\":\"state_unavailable\"}");
            }
        }
        if (simulated != null) {
            if (!"POST".equals(request.method) || !request.target.startsWith("/v2/controls/simulated/"))
                return SecureApi.reply("403 Forbidden", "{\"error\":\"simulation_only\"}");
            String[] args = request.target.substring("/v2/controls/simulated/".length()).split("/", -1);
            try {
                if (args.length != 3 || !args[0].matches("[0-9]{1,15}") || !args[1].matches("[a-z0-9]{1,16}")
                        || !args[2].matches("-?[0-9]{1,4}")) throw new IllegalArgumentException();
                JSONObject controls = new JSONObject(simulated.set(Long.parseLong(args[0]), args[1], Integer.parseInt(args[2])));
                return SecureApi.reply("200 OK", new JSONObject().put("cockpitControls", controls).toString());
            } catch (SimulatedCockpit.StorageFailure failure) {
                return SecureApi.reply("503 Service Unavailable", "{\"error\":\"profile_storage_unavailable\"}");
            } catch (IllegalStateException stale) {
                return SecureApi.reply("409 Conflict", "{\"error\":\"stale_revision\"}");
            } catch (IllegalArgumentException | JSONException invalid) {
                return SecureApi.reply("400 Bad Request", "{\"error\":\"invalid_control\"}");
            }
        }
        if ("POST".equals(request.method) && request.target.startsWith("/v2/parked/")) {
            return qualification(request, request.target.substring("/v2/parked/".length()));
        }
        if (!"POST".equals(request.method) || !request.target.startsWith("/v2/command/")) {
            return SecureApi.reply("404 Not Found", "{\"error\":\"unknown_route\"}");
        }
        String[] parts = request.target.substring(12).split("/", -1);
        Operations operation;
        Integer argument = null;
        try {
            operation = Operations.valueOf(parts[0]);
            if (operation == Operations.FM_TUNE && parts.length == 2 && parts[1].matches("[0-9]{3,4}")) {
                argument = Integer.parseInt(parts[1]);
                if (argument < 875 || argument > 1080) throw new IllegalArgumentException();
            } else if (parts.length != 1 || operation == Operations.FM_TUNE) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException invalid) {
            return SecureApi.reply("400 Bad Request", "{\"error\":\"invalid_command\"}");
        }
        if (!TrustedSession.permits(operation)) {
            return SecureApi.reply("403 Forbidden", "{\"error\":\"capability_not_qualified\"}");
        }
        Integer value = argument;
        return enqueue(request, () -> dispatch(operation, value));
    }

    private SecureApi.Result enqueue(LocalHttp request, Runnable execute) {
        if (!queued.compareAndSet(false, true))
            return SecureApi.reply("409 Conflict", "{\"error\":\"request_pending\"}");
        final String id = java.util.UUID.randomUUID().toString();
        final long deadline = SystemClock.elapsedRealtime() + 1500;
        final SecureApi listener = api;
        main.post(() -> {
            try {
                commandId = id;
                commandPath = request.target;
                commandPhase = "rejected";
                long now = SystemClock.elapsedRealtime();
                if (stopped || now >= deadline || listener == null || listener != api || !listener.current(request, now)
                        || hardware == null || !hardware.isReady() || hardware.isBusy())
                    throw new IllegalStateException("Session or XT no longer ready");
                commandGuard = () -> !stopped && listener == api && listener.current(request, SystemClock.elapsedRealtime());
                tracking = true;
                commandPhase = "submitted";
                commandDetail = null;
                execute.run();
            } catch (RuntimeException rejected) {
                commandPhase = "rejected";
                commandDetail = rejected.getMessage();
                result = "Rejected: " + commandDetail;
            } finally {
                if (!tracking || hardware == null || !hardware.isBusy()) {
                    tracking = false;
                    commandGuard = () -> false;
                    queued.set(false);
                }
                publish();
            }
        });
        return SecureApi.reply("202 Accepted", "{\"status\":\"queued\",\"id\":\"" + id + "\"}");
    }

    // Separate provisioning scope. Each request carries the level last seen by the operator.
    private SecureApi.Result qualification(LocalHttp request, String path) {
        if (!getSharedPreferences("startup", MODE_PRIVATE).getBoolean("qualification", false))
            return SecureApi.reply("403 Forbidden", "{\"error\":\"qualification_disabled\"}");
        final TrialRequest test;
        try { test = TrialRequest.parse(path); }
        catch (IllegalArgumentException invalid) {
            return SecureApi.reply("400 Bad Request", "{\"error\":\"invalid_trial\"}");
        }
        return enqueue(request, () -> {
            switch (test.group) {
                case BT:
                    if (trial.contains("fm") || trial.contains("baseline")) throw new IllegalStateException("Restore the open trial first");
                    submitRelay(Operations.valueOf(test.operation), null);
                    break;
                case FM:
                    fmTrial(test.operation, test.baseline);
                    break;
                case AUDIO:
                    performTrial(test.operation, test.baseline);
                    break;
            }
        });
    }

    private void checkRelayVolume() {
        HardwareState volume = hardware.volume();
        if (volume == null || !volume.isFresh(SystemClock.elapsedRealtime()) || volume.muted || volume.level < 2 || volume.level > 7)
            throw new IllegalStateException("A fresh quiet, unmuted XT level 2–7 is required");
    }

    private void submitRelay(Operations op, Integer value) {
        checkRelayVolume();
        hardware.approveOnce(op);
        hardware.submitBefore(op, value, SystemClock.elapsedRealtime() + 1500, commandGuard);
    }

    private void fmTrial(String name, int observed) {
        if (trial.contains("baseline")) throw new IllegalStateException("Restore the open audio trial first");
        int baseline = trial.getInt("fm", -1);
        if ("CONFIRM_FM".equals(name)) {
            if (baseline != observed || !fmRestoreAccepted) throw new IllegalStateException("Restore and verify the original station first");
            if (!trial.edit().remove("fm").commit()) throw new IllegalStateException("Journal unavailable");
            fmRestoreAccepted = false;
            commandPhase = "operator_acknowledged";
            result = "Operator confirmed original station; no XT tuner readback";
        } else if ("RESTORE_FM".equals(name)) {
            if (baseline != observed) throw new IllegalStateException("No matching baseline");
            fmRestoreAccepted = false;
            submitRelay(Operations.FM_TUNE, baseline);
        } else {
            if (baseline != -1) throw new IllegalStateException("FM trial awaiting restoration");
            checkRelayVolume();
            if (!trial.edit().putInt("fm", observed).commit()) throw new IllegalStateException("Journal unavailable");
            Operations op = Operations.valueOf(name);
            submitRelay(op, op == Operations.FM_TUNE ? Integer.valueOf(observed == 1080 ? 1079 : observed + 1) : null);
        }
    }

    private Operations journalStep() {
        String name = trial.getString("step", "");
        if ("STEP_UP".equals(name)) return Operations.STEP_UP;
        if ("MUTE".equals(name)) return Operations.MUTE;
        return null;
    }

    private void performTrial(String name, int expectedLevel) {
        if (stopped || hardware == null || !hardware.isReady() || hardware.isBusy())
            throw new IllegalStateException("XT unavailable or busy");
        if (trial.contains("fm")) throw new IllegalStateException("Restore the open FM trial first");
        HardwareState current = hardware.volume();
        if (current == null || !current.isFresh(SystemClock.elapsedRealtime()) || current.level != expectedLevel)
            throw new IllegalStateException("Read a fresh matching XT level");
        int baseline = trial.getInt("baseline", -1);
        if ("ACK_RESTORED".equals(name)) {
            hardware.acknowledgeBaseline(baseline);
            trialChanged = false;
            if (!trial.edit().clear().commit()) throw new IllegalStateException("Journal unavailable");
            commandPhase = "operator_acknowledged";
            result = "Operator confirmed recovered baseline";
            return;
        }
        Operations operation = Operations.valueOf(name);
        if (operation == Operations.RESTORE) {
            if (!trialChanged) hardware.recoverTrial(baseline, journalStep());
        } else {
            if (baseline != -1 || current.muted || current.level < 2 || current.level > 7)
                throw new IllegalStateException("Requires unmuted baseline 2–7 and no open trial");
            if (!trial.edit().putInt("baseline", current.level).putString("step", name).commit()) throw new IllegalStateException("Journal unavailable");
            hardware.approveVolume();
        }
        hardware.approveOnce(operation);
        hardware.submitBefore(operation, null, SystemClock.elapsedRealtime() + 4000, commandGuard);
    }

    private void dispatch(Operations operation, Integer argument) {
        if (stopped || !TrustedSession.permits(operation)) return;
        if (hardware == null || !hardware.isReady() || hardware.isBusy()) {
            result = "Rejected: XT unavailable or busy";
        } else {
            hardware.submit(operation, argument);
        }
        publish();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (stopped) return;
            long now = SystemClock.elapsedRealtime();
            SecureApi listener = api;
            if (listener != null && boundIp != null && provisionedNic != null) {
                try {
                    if (!java.util.Objects.equals(boundIp, LanEndpoint.address(provisionedNic, provisionedIp))) listener.close();
                } catch (java.net.SocketException lost) { listener.close(); }
            }
            if (simulated == null && hardware == null && now >= retryAt) {
                hardware = new HardwareSession(CompanionService.this, CompanionService.this);
                hardware.connect();
            }
            if (hardware != null && hardware.isReady() && !hardware.isBusy()
                    && lastControllerAt > 0 && now - lastControllerAt < 10000) {
                hardware.submit(Operations.VOLUME, null);
            }
            if (simulated == null) androidMedia = StockPlatform.mediaVolume(CompanionService.this);
            publish();
            main.postDelayed(this, 4000);
        }
    };

    @Override public void event(String kind, String detail) {
        if (stopped) return;
        if ("Callback".equals(kind)) {
            callbacks++;
            lastCallback = SystemClock.elapsedRealtime();
        }
        ServiceTrace.Event event=null;
        switch (kind) {
            case "Failure": failures++; event=ServiceTrace.Event.FAILURE; break;
            case "Rejected": event=ServiceTrace.Event.REJECT; break;
            case "Connection": event=detail.endsWith("callback registered") ? ServiceTrace.Event.READY : ServiceTrace.Event.BIND; break;
            case "Binder accepted": event=ServiceTrace.Event.ACCEPT; break;
            case "Vendor state matched": event=ServiceTrace.Event.MATCH; break;
        }
        if (event!=null) trace.add(event,SystemClock.elapsedRealtime());
        if (!"Untrusted broadcast".equals(kind)) {
            if (events.size() == 16) events.removeFirst();
            events.addLast(System.currentTimeMillis() + " " + kind + " · "
                    + detail.substring(0, Math.min(detail.length(), 220)));
        }
        if (tracking && ("Binder accepted".equals(kind) || kind.startsWith("Vendor state") || "Failure".equals(kind) || "Rejected".equals(kind))) {
            if ("Binder accepted".equals(kind) && commandPath.startsWith("/v2/parked/RESTORE_FM/"))
                fmRestoreAccepted = true;
            commandPhase = kind;
            commandDetail = detail;
        }
        if ("Callback".equals(kind) && detail.startsWith("onReverseStatus(")) {
            reverse = detail;
            reverseObserved = SystemClock.elapsedRealtime();
        }
        if (detail.startsWith("onSleepStatus") || detail.contains(".ACC_") || detail.contains(".DO_")) power = "Untrusted broadcast".equals(kind) ? "Untrusted hint: " + detail : detail;
        if (detail.startsWith("onBtConnectedStatus") || detail.contains("BT_MUSIC_PLAYING_STATE") || detail.contains("com.tw.btmusic.info")) bluetooth = "Untrusted broadcast".equals(kind) ? "Untrusted hint: " + detail : detail;
        if ("Vendor state matched".equals(kind) && trial.contains("baseline")) {
            boolean restored = detail.startsWith(Operations.RESTORE.label + " →");
            trialChanged = !restored;
            if (restored && !trial.edit().clear().commit()) result = "Journal cleanup failed";
        }
        if ("Failure".equals(kind)) {
            if (tracking || "submitted".equals(commandPhase) || "Binder accepted".equals(commandPhase)) {
                commandPhase = "outcome_unknown";
                commandDetail = detail;
            }
            tracking = false;
            commandGuard = () -> false;
            queued.set(false);
            fmRestoreAccepted = false;
            trialChanged = false;
            hardware = null;

            reverse = power = bluetooth = null;
            reverseObserved = -1;
            retryAt = SystemClock.elapsedRealtime() + retryDelay;
            retryDelay = Math.min(30000, retryDelay * 2);
        } else if ("Connection".equals(kind) && hardware != null && hardware.isReady()) {
            retryDelay = 2000;
        }
        boolean backgroundRead = detail.equals(Operations.VOLUME.label) ||
                ("Vendor state observed".equals(kind) && detail.startsWith("XT "));
        if (!backgroundRead && ("Failure".equals(kind) || "Rejected".equals(kind)
                || "Binder accepted".equals(kind) || kind.startsWith("Vendor state"))) {
            result = kind + " · " + detail;
        }
        publish();
    }

    @Override public void changed() {
        if (tracking && hardware != null && hardware.isReady() && !hardware.isBusy()) {
            tracking = false;
            commandGuard = () -> false;
            queued.set(false);
        }
        publish();
    }

    private void publish() {
        HardwareState volume = hardware == null ? null : hardware.volume();
        boolean connected = hardware != null && hardware.isReady();
        long now = SystemClock.elapsedRealtime();

        try {
            JSONObject state = new JSONObject();
            state.put("protocol", 2);
            state.put("commandSequence", true);
            if (commandId != null) state.put("lastCommand", new JSONObject()
                    .put("id",commandId).put("phase",commandPhase).put("detail",commandDetail));
            if (getSharedPreferences("startup", MODE_PRIVATE).getBoolean("qualification", false)) {
                state.put("trialBaseline", trial.getInt("baseline", -1));
                state.put("trialCanRestore", hardware != null && hardware.canRecoverTrial(trial.getInt("baseline", -1), journalStep()));
                state.put("fmTrialBaseline", trial.getInt("fm", -1));
                state.put("fmRestoreAccepted", fmRestoreAccepted);
            }
            state.put("connected", connected);
            state.put("busy", hardware != null && hardware.isBusy());
            state.put("level", volume == null ? JSONObject.NULL : volume.level);
            state.put("muted", volume == null ? JSONObject.NULL : volume.muted);
            state.put("observedElapsed", volume == null ? JSONObject.NULL : volume.observedMillis);
            state.put("fresh", volume != null && now - volume.observedMillis <= FRESH_MS);
            state.put("authorization", "trusted_session");
            state.put("result", result);
            state.put("androidMedia", androidMedia == null ? JSONObject.NULL : androidMedia);
            state.put("bluetooth", bluetooth == null ? JSONObject.NULL : bluetooth);
            state.put("reverseObservedElapsed", reverseObserved);
            state.put("reverse", reverse == null ? JSONObject.NULL : reverse);
            state.put("power", power == null ? JSONObject.NULL : power);
            state.put("events", new JSONArray(events));
            JSONArray capabilities = new JSONArray();
            for (Operations operation : Operations.values()) {
                JSONObject capability = new JSONObject();
                capability.put("id", operation.name());
                capability.put("available", connected && TrustedSession.permits(operation));
                capability.put("write", operation.changesState);
                capability.put("verification", operation == Operations.VOLUME
                        ? "prior_device_read_verified"
                        : operation == Operations.STEP_UP || operation == Operations.RESTORE
                            ? "prior_fm_only" : "unverified");
                capabilities.put(capability);
            }
            state.put("capabilities", capabilities);
            snapshot = state.toString();
        } catch (JSONException impossible) {
            snapshot = "{\"protocol\":2,\"connected\":false}";
        }
        health = new ServiceHealth(running, simulated != null, connected, enrollmentListener != null,
                controller != null && now-lastControllerAt < 30000, callbacks, failures, lastCallback);
    }

    @Override public void onDestroy() {
        stopped = true;
        running = false;
        health = ServiceHealth.STOPPED;
        main.removeCallbacksAndMessages(null);
        if (listenerThread != null) listenerThread.interrupt();
        if (api != null) api.close();
        if (receiver != null) unregisterReceiver(receiver);
        if (hardware != null) hardware.close();
        stopForeground(true);
        trace.add(ServiceTrace.Event.STOP,SystemClock.elapsedRealtime());
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
