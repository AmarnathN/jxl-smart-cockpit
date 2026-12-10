# Phase 3 runtime feasibility

The diagnostic is an ordinary API 27 app under `dev.jxl.diagnostics`. Its manifest requests zero permissions and declares only a launcher activity. It has no network code, background service, shared UID or hardware writes. All diagnostic actions start with a button press. The app disconnects when it leaves the foreground and keeps a selectable in-memory log.

## Verified XT contract

| Item | Verified definition |
| --- | --- |
| Target | Package `com.tw.service.xt`, class `com.tw.service.xt.CommandService`, process `:remote`. |
| Bind | Explicit `ComponentName` and action `com.tw.service.xt.CommandService.Bind` with `Context.BIND_AUTO_CREATE`, as used by the stock radio XT adapter. |
| Main descriptor | `com.tw.service.xt.aidl.ITWCommandAidl`. |
| Register/unregister | `void registerTWCommandCallback(ITWCommandCallbackAidl)` = 1 and `void unRegisterTWCommandCallback(ITWCommandCallbackAidl)` = 2. Each carries a strong Binder. |
| Read | `void getVolume()` = 46 and `void getVolumeStatus()` = 47. Both take no arguments and enter the same vendor read path. The diagnostic sends only 46. |
| Writes for later review | `void volumeValue(int)` = 45, `void volumeUp()` = 40, `void volumeDown()` = 41, and `void setVolumeMute(boolean)` = 54. Absolute value is a signed parcel int. Boolean is marshalled as an int. Transaction 42 is a no-op mute toggle in this build. The diagnostic contains no outbound write operations. |
| Reply format | Synchronous transaction flags 0, reply exception status and no direct return value for the above methods. |
| Callback descriptor | `com.tw.service.xt.aidl.ITWCommandCallbackAidl`. Callback 1 is `onSystemVolume(int)`, callback 2 is `onVolumeStatus(int)`. The stock proxy calls synchronously and reads exception status. Callbacks 3–8 are acknowledged without inspecting unrelated payloads. |
| Value interpretation | XT masks off the high bit for level and reports status 0 when the high bit is set, otherwise 1. The stock overlay treats the high bit as mute. Convenience endpoints use 0 and 30; the overlay takes its actual maximum from a separate event field that XT does not return. The absolute path has no visible clamp. |
| Runtime lifecycle | Binding can start the target service. Its `onCreate` opens TWUtil, attaches a handler and sends vendor initialization traffic. `onBind` returns the command Binder. Register before asking for volume. The callback list and pending query state are shared and results have no request ID. |
| Caller permissions | The manifest exports the service with no binding permission. The service runs under system shared UID. The visible Stub enforces interface descriptors and the reviewed path contains no caller UID, signature or permission check. Live permission policy and component uptime are pending. |

Evidence under the local JADX trees:

- `com.tw.xtservice.xml:2–25` and radio `com/eckom/xtlibrary/twproject/a.java:42–52` establish explicit binding.
- XT `aidl/ITWCommandAidl.java:146–213,239–248,434–474,504–508` and `aidl/a.java:21–47,672–683` establish wire format. XT callback Stub and proxy are `aidl/ITWCommandCallbackAidl.java:28–110` and `aidl/c.java:21–46`.
- XT `CommandService.java:54–92,318–329`, `binder/a.java:166–179` and `a.java:49–75` prove the getter is implemented. The dispatcher sets a pending flag and requests state via TWUtil. The handler fans out the two decoded integers. Fallback `CommandService.java:1079–1110` corroborates the branches.
- Stock service `X.java:22–25` sends the same vendor write as the XT absolute setter. `HandlerC0011l.java:1216–1235` reads stock level and mute, and `HandlerC0006g.java:63–75` applies the event-derived slider maximum. `TWService.java:599–606` separately manipulates Android `STREAM_MUSIC`.

Binder descriptor verification, callback registration, binder death and service disconnection are logged. A read expires after three seconds and requires a fresh manual connection after a timeout. Callback values are displayed as observations because concurrent stock clients can trigger indistinguishable callbacks. Leaving the app discards the active binding. The log is bounded and reset when the activity is recreated.

## Phase 3A/3B read-only build and integrity

The read-only diagnostic built successfully with Temurin Java 17.0.21.1, Android SDK Platform 27 and Build-Tools 35.0.0. The build was run with explicit SDK variables because the managed shell did not inherit them. The SDK manager was present on PATH and platform-tools were present under the SDK.

- APK is [jxl-diagnostics-debug.apk](../apps/jxl-diagnostics/build/baselines/read-only-0.1/jxl-diagnostics-debug.apk), 16,811 bytes.
- SHA-256 is `191351198c8dfc6fc0fcf69bbc282aff407f22183d7d27830bc7d56ed0834f16`. The digest is also in [SHA256SUMS](../apps/jxl-diagnostics/build/baselines/read-only-0.1/SHA256SUMS).
- The packaged manifest confirms minimum and target API 27, zero requested permissions, no shared UID, and a single launcher activity. ZIP integrity and alignment checks passed.
- API 27-only signature verification passed using APK Signature Scheme v2 and the Android Debug certificate. The verifier also reported that API 27 does not recognize the v3 signature reference. This did not prevent successful v2 verification.

To rebuild on the Mac, use the default SDK path or set `ANDROID_SDK_ROOT` for a custom location. [Android SDK Build-Tools](https://developer.android.com/tools/releases/build-tools)

```sh
cd /Users/vayu/jxl-smart-cockpit
cd apps/jxl-diagnostics/baselines/read-only-0.1
JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./build.sh
cd build
shasum -a 256 -c SHA256SUMS
```

The script generates a local Android Debug JKS, then packages, aligns, signs and verifies the APK and writes `SHA256SUMS`. Build products and the debug key stay in the ignored build directory.

## Phase 3A/3B manual transfer and installation

Remain parked. Keep the JXL and Mac on the private hotspot. Set the target from the current Termux SSH destination and check the local digest. The commands require Termux to have existing write access to shared Downloads. If that access is unavailable, record the error and resolve it through stock permissions with approval.

```sh
cd /Users/vayu/jxl-smart-cockpit/apps/jxl-diagnostics/build/baselines/read-only-0.1
shasum -a 256 -c SHA256SUMS
printf 'Termux SSH destination (user@host): '
read -r JXL_SSH_TARGET
ssh -o StrictHostKeyChecking=yes -p 8022 "$JXL_SSH_TARGET" \
  'set -C; cat > /sdcard/Download/jxl-diagnostics-debug.apk' \
  < jxl-diagnostics-debug.apk
ssh -o StrictHostKeyChecking=yes -p 8022 "$JXL_SSH_TARGET" \
  '/system/bin/sha256sum /sdcard/Download/jxl-diagnostics-debug.apk'
```

The transfer fails if the destination already exists so an earlier APK is preserved. Compare the remote digest to `SHA256SUMS`. After approval, use the JXL's stock file manager to open Downloads → `jxl-diagnostics-debug.apk` → Install. If Android presents its per-source **Install unknown apps** screen, approve that file manager only if permitted, return to the installer and tap Install. If policy blocks installation, stop and record the message. Use **Done** to leave the app closed until the runtime session is approved. [Android 8 installation behavior](https://developer.android.com/about/versions/oreo/android-8.0-changes#security)

## Runtime results

The owner installed and ran the read-only diagnostic. XT Binder setup, callback delivery and manual reconnect succeeded. XT reported levels 10, 12 and 7 while the owner adjusted stock volume. Status remained 1. Android STREAM_MUSIC stayed 14/15 during the 10-to-12 comparison. Timeout, Binder death, mute transitions, diagnostic writes and Bluetooth coexistence remain untested. Use the [validation checklist](../tests/runtime-validation-checklist.md) to record results.

## Phase 3C controlled-write build

The experiment uses XT `void volumeValue(int)`, transaction 45, with the command descriptor and one signed parcel integer. The stock Stub reads that integer, dispatches it through `binder/a.java:166–169` and invokes the same TWUtil absolute level endpoint as the stock slider. The void Binder reply has no hardware acknowledgement. See XT `aidl/a.java:657–668`, `aidl/ITWCommandAidl.java:459–463`, and `CommandService.java:310–329`. Stock convenience endpoints use 0 and 30. The actual device maximum is still unverified. Observed readback values are 7, 10 and 12.

The diagnostic uses a conservative experiment cap of 8 and floor of 1, with an unmuted starting level between 2 and 7. These are application guardrails. Listening level must be confirmed by the parked operator. The diagnostic allows one step in either direction and one restore. Each requires its own button press and a fresh, matching preflight read. A subsequent query checks vendor state and logs Android media independently. On timeout, exception, invalid callback or mismatched state the app disconnects and disarms. If audible behavior is unexpected, stop the experiment and use the stock controls. Restore uses the original level only if the verified stepped level still matches. Callback attribution is limited by the stock protocol's lack of request IDs. Avoid other volume adjustments while a diagnostic operation is in progress.

### Build and update

Version 0.2 uses the same package and signing certificate as 0.1. API 27-only signature verification, alignment, ZIP integrity and package permission inspection passed. The archived 0.2 build is [jxl-diagnostics-debug.apk](../apps/jxl-diagnostics/build/baselines/controlled-0.2/jxl-diagnostics-debug.apk). Its [SHA256SUMS](../apps/jxl-diagnostics/build/baselines/controlled-0.2/SHA256SUMS) is `ad5a7f0714260a05166e5554a16f4fd75d0fe1ad3e04ffcb17bc90da73690066`.

The original source is archived in [read-only-0.1](../apps/jxl-diagnostics/baselines/read-only-0.1). The original [APK](../apps/jxl-diagnostics/build/baselines/read-only-0.1/jxl-diagnostics-debug.apk) still matches its original digest. Continue using the existing local debug keystore when rebuilding an update.

While parked and on the same hotspot, transfer the 0.2 build to a new filename in Downloads. Use the current IP and existing strict host trust. The managed shell previously could not reach the head unit, so use the Mac terminal.

```sh
cd /Users/vayu/jxl-smart-cockpit/apps/jxl-diagnostics/build/baselines/controlled-0.2
shasum -a 256 -c SHA256SUMS &&
ssh -o StrictHostKeyChecking=yes -p 8022 "${JXL_SSH_TARGET:?Set JXL_SSH_TARGET to the Termux user and private IP}" '
  set -eC
  cat > /sdcard/Download/jxl-diagnostics-0.2.apk
  /system/bin/sha256sum /sdcard/Download/jxl-diagnostics-0.2.apk
' < jxl-diagnostics-debug.apk
```

After the remote checksum matches, use the stock file manager to open **Downloads → jxl-diagnostics-0.2.apk → Update or Install → Done**. Keep the existing app installed so the package installer can update it normally.

### Controlled experiment

First establish a playing source at a safe low level, connect, and record matching XT and stock levels plus Android STREAM_MUSIC. Pause before arming or pressing a write button so the owner can confirm the baseline. After confirmation, use **Volume +1** once and record Binder acceptance, XT readback, Android media index and separately reported audible change. After evaluating the result, use **Restore baseline volume** once and verify both readbacks and audible restoration. Use stock controls to recover if any part fails. No write has been executed yet.

**Observed Phase 3C result.** The parked radio test began at stock and XT level 7, status 1, and Android STREAM_MUSIC 14/15. The owner reported Binder acceptance, a slight audible increase after one step, original loudness after restore, and an unchanged Android media index. Exact post-command XT callback values were not supplied. Independent audible gain control is confirmed for the tested radio route. Bluetooth coexistence remains untested.

## Phase 3D Bluetooth validation

Use the installed 0.2 diagnostic and the owner's Android phone. Run one scenario at a time while parked at a comfortable listening level. Record audible observations separately from XT callback values, the phone's media volume and JXL STREAM_MUSIC. Bluetooth is a candidate primary transport pending these observations.

| ID | Scenario | Result | Observations |
| --- | --- | --- | --- |
| BT-01 | Stock pairing and speaker playback | PASS | Owner confirmed the phone connected and music played through the car speakers. |
| BT-02 | Diagnostic and XT readback during playback | PASS | Music continued through car speakers. UI showed Connected, Volume callbacks received and XT 10 unmuted. JXL STREAM_MUSIC was 14/15. |
| BT-03 | Bounded XT gain step and restore | BLOCKED | Owner reported completing the scenario. Post-write and restored callbacks, media readings and audible outcome were not supplied. |
| BT-04 | Phone volume adjustment | PASS | Raising phone volume made speakers louder while XT and JXL STREAM_MUSIC stayed unchanged. Exact step count and Bluetooth absolute-volume mechanism unverified. |
| BT-05 | Steering wheel volume | PASS | Steering-wheel Volume Up made the Bluetooth music louder. XT alone changed. Phone media and JXL STREAM_MUSIC stayed fixed. Volume Down and exact indices were not reported. |
| BT-06 | Steering wheel next, previous and play/pause | PASS | Next and Previous changed tracks on the phone. Play/Pause was not reported. |
| BT-07 | Parked Maps voice announcement | NOT TESTED | Record announcement, ducking and recovery. |
| BT-08 | Stock EQ preset change and restore | NOT TESTED | |
| BT-09 | Diagnostic disconnect and reconnect | NOT TESTED | |
| BT-10 | Bluetooth disconnect and reconnect | NOT TESTED | |

Assess primary transport after the playback, coexistence, gain and reconnection scenarios. Record unavailable controls or conditions explicitly.

The owner ended Phase 3D after BT-06 and directed work to companion development. BT-07 through BT-10 remain NOT TESTED. BT-03 remains blocked on exact readbacks and listening observations. Bluetooth is a reasonable provisional primary transport for music on the tested phone. Verified evidence covers connection, playback, XT read coexistence, stock steering volume and Next/Previous. Programmatic gain on Bluetooth, navigation mixing, EQ and reconnection remain open. Phase 4 uses the FM-validated XT path and leaves source selection to stock controls.

## Comprehensive hardware qualification

The updated [0.3 engineering console](../apps/jxl-diagnostics/README.md) is built locally. See the [hardware integration assessment](hardware-integration-assessment.md) and [parked qualification suite](../tests/hardware-qualification.md). Deployment and new hardware experiments await approval.

### 2026-12-09 — Production apps on the real JXL

With Companion 0.9.2 running and Smart Cockpit 0.4.2 on the Android phone, the operator reported that the displayed volume followed a stock JXL adjustment and matched the head unit. After closing Smart Cockpit from Recents and reopening it, the phone returned to JXL connected with matching volume and no pairing prompt. Both observations passed for this run. The source, exact indices, elapsed time and Android process lifetime were not measured. Ignition recovery and Bluetooth gain qualification remain open.

**Bluetooth audio routing — PASS for this phone after manual selection.** The JXL initially showed another active Bluetooth device while Smart Cockpit had Wi-Fi control. The JXL found the intended phone through its stock search. The operator first observed a saved pairing, subsequently saw the JXL as the phone’s media output, and heard the phone track through the car speakers. The operator then confirmed that foreground Smart Cockpit still displayed “JXL connected” during audible playback. Bluetooth playback and the Wi-Fi control connection coexisted in this run. Automatic peer selection with both devices present and independent XT gain during Bluetooth playback remain unqualified.

Bluetooth phone-volume interaction: the operator reported XT volume 6 with the Android phone's media slider at maximum. After one phone-side decrement the speakers sounded quieter. In response to the post-step readback prompt the operator reiterated “base line in jxl is 6”; this is consistent with an unchanged index, but the wording does not independently establish a fresh callback. No app-issued gain command was tested.

During Bluetooth playback, the operator confirmed that Smart Cockpit and the stock JXL display showed matching hardware volume and changed only when the operator adjusted it. The operator reported quieter speakers after a stock JXL decrease while the phone media volume stayed unchanged. The last reported matching index was 6. No spontaneous volume change was observed. The intermediate index, raw callbacks and an app-issued Bluetooth gain command were not captured.

YouTube Music steering test: the initial steering-wheel Next press did not start another track. YouTube Music’s own Next advanced and played. With the stock JXL Bluetooth music screen open, the operator reported that both its on-screen Next and steering-wheel Next changed tracks. Stock forwarding worked in that state. Whether foregrounding the stock screen was necessary, and whether exactly one track advanced per press, remain unverified.

On the follow-up with Smart Cockpit foregrounded on the phone, the operator reported that playback continued after pressing Home on the JXL and steering-wheel Next worked with the stock Bluetooth screen in the background. This confirms stock forwarding in that run. The earlier missed press remains unexplained. No additional media forwarding was enabled.

Bluetooth interruption: the operator confirmed that after toggling Bluetooth off and back on at the Android phone, JXL media audio reconnected automatically without manually selecting the stereo or touching the JXL. PASS for this paired phone and interruption. Elapsed time and the availability of the previously connected competing phone were not recorded. Ignition-cycle recovery and replacement-tablet provisioning remain untested.

For subsequent parked tests, the operator chose a single-controller baseline: assume the Smart Cockpit phone is the JXL’s only paired and connected media device. The other phone’s Bluetooth was disabled during the successful reconnect test. The JXL bond list was not inspected or modified in this step. Competing-phone selection is deferred.

2026-12-09 — BT-07 PASS for the parked Android phone, YouTube Music and Google Maps configuration. The operator heard the Maps announcement through the car speakers, heard the music get quieter during the announcement, and heard it return to normal afterward. This is an audible observation; phone and XT volume indices were not sampled during the announcement.

2026-12-09 — Steering-wheel play/pause PASS for YouTube Music over the single-phone JXL Bluetooth route. With Smart Cockpit open, the operator confirmed the stock button paused and resumed playback.

2026-12-09 — Steering-wheel Previous PASS for YouTube Music on the single-phone Bluetooth route. The operator confirmed that pressing Previous near the beginning of the track played the prior song. Stock Next, Previous and play/pause have now each been observed working in this configuration.
