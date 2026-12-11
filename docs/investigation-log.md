# Investigation log

## 2026-12-02 | Phase 1 workspace and acquisition readiness

- Created the requested workspace, recorded the owner-supplied device observations and APK paths, and added Git ignore rules for proprietary output and local secrets. Git initialization was denied because the workspace policy prevents writing `.git`.
- Verified Python 3.9.6, OpenSSH client tools and JADX 1.5.7 on the Mac. The standalone system Java launcher reports no runtime. The installed JADX launcher starts successfully with its own runtime configuration.
- An existing SSH known-host entry was found for the supplied endpoint. A strict host-key SSH probe and the acquisition tool's probe both failed before authentication with `Operation not permitted` opening the socket. Current reachability, authentication and APK readability therefore remain unverified. No settings or credentials were changed on the head unit.
- Exercised acquisition with synthetic local data. Hash and size verification, repeat-run reuse and preservation of a conflicting original passed. No manufacturer files were extracted. JADX's empty-input check worked. Actual APK decompilation and optimized-file discovery require a live transfer.
- Run acquisition in the Mac terminal on the private hotspot while parked. Review the acquisition and JADX logs before starting Phase 2. Head-unit SSH key installation remains pending owner approval.

## 2026-12-02 | Phase 1 owner-assisted acquisition and decompilation

- The owner authenticated from the Mac terminal with the existing SSH password and strict host verification. Read-only Termux SSH successfully accessed all 13 supplied APK paths. The acquisition report records each path, size and matching device SHA-256. Independent local verification matched all 13 recorded hashes and sizes, totaling 25,211,571 bytes. All archives passed ZIP integrity checks and contain one root-level `classes.dex`. The optimized-file lookup is conditional on missing DEX, so associated ODEX, VDEX, OAT and ART presence remains unverified.
- Acquisition evidence is in `research/logs/acquire-yt8au2e6.json` and its sibling command log. The JSON lists no acquisition errors. The command log contains only the OpenSSH control connection exit acknowledgement.
- The first JADX run failed during initialization on all 13 APKs because the default macOS application support directory was outside permitted write locations. Logs are in `research/logs/jadx-h8unktie/`. The wrapper now uses per-run temporary configuration, cache and working directories.
- The standard rerun decoded all 13 manifests and emitted Java output for all 13 APKs. Twelve runs exited successfully. AUX input reported one decompiler error and exited 3. The fallback-mode retry for AUX input exited successfully and emitted seven Java files with low-level instructions. Keep both sets of AUX input output. Logs and outputs use run names `jadx-nud33il2` and `jadx-fallback-6bSoks`.
- No key was installed. Interactive password authentication was sufficient for acquisition. Git remains uninitialized because the managed workspace restricts writes to `.git`.
- Phase 1 acquisition and local preparation are complete for the 13 known paths. Phase 2 is justified for interface inventory. Normal-app accessibility and hardware behavior remain unknown.

## Phase 2 | Static automotive interface discovery

- Reviewed six priority applications and cross-checked AUX, Bluetooth, media and reverse dependencies. Mapped TWUtil as the shared vendor boundary, system TWService as stock coordinator, and XT CommandService as the AIDL facade. Recorded source routes, restrictions and uncertainty in the Phase 2 findings and updated the capability matrix.
- Verified in XT low-level output that the separate mute toggle and reverse/sleep query branches return without action. Standard volume getters, explicit mute and the absolute volume setter have actual vendor paths. Matched the setter to the vendor endpoint used by the stock seekbar.
- Indexed all 13 manifest component sets and scanned APK contents for bundled native libraries. No packaged shared objects were found. Vendor framework implementation, platform permission grants, driver and audio HAL remain unresolved.
- Retried strict read-only SSH for the two missing package paths. Managed socket access was denied before authentication. No package queries reached the head unit. No state changes, installs or hardware commands were performed.
- Prepared a later validation plan and recorded a CONDITIONAL GO for Phase 3 review. Live amplification, route coexistence and callback delivery remain open.

## Phase 3 | Diagnostic preparation

- Rechecked Phase 2 evidence and matched XT's service, volume transactions and callbacks against the stock AIDL Stub and proxy. The getter requests vendor state and asynchronously returns two values.
- Implemented a standalone API 27 debug diagnostic that binds on request and reads XT and Android volume independently. It has no outbound hardware-changing calls. Deployment and runtime remain approval-gated.
- Local build preflight failed because the API 27 platform and Android Build-Tools are missing. The managed environment could not resolve Google's SDK host. No APK or digest was produced. See the runtime feasibility document for the verified contract and manual procedure.
- Parsed the Java sources in Java 8 mode, checked shell syntax, and compared the manifest and outbound transaction allowlist to the read-only design and stock Stub. These checks do not replace Android SDK compilation or device testing.

## Phase 3 | Diagnostic APK built

- Confirmed SDK Platform 27, Build-Tools 35.0.0, platform-tools and Temurin Java 17.0.21.1. Used explicit SDK paths because the managed shell did not inherit the Android SDK variables.
- Built and debug-signed the read-only APK. API 27-only v2 signature verification, packaged-manifest inspection, alignment, ZIP integrity and SHA-256 verification passed. The APK size is 16,811 bytes. SHA-256 is `191351198c8dfc6fc0fcf69bbc282aff407f22183d7d27830bc7d56ed0834f16`.
- The APK remains local. No transfer, installation or execution was performed.

## Phase 3A/3B | Deployment approved, transfer pending

- Owner approved transfer and manual stock installation of the verified read-only build. Recomputed the SHA-256 and matched the recorded digest. The local APK remains 16,811 bytes.
- Retried strict SSH at the last known JXL address. The managed shell returned `Operation not permitted` before authentication. Current address, remote transfer and remote digest remain unverified.
- The owner's Mac terminal is the previously verified SSH path. Awaiting a remote digest before installation and live observations before recording any runtime result. Phase 3C remains separately approval-gated.

## Phase 3A | Transfer verified

- Owner confirmed SSH access at the current hotspot address and transferred the diagnostic APK to shared Downloads from the Mac terminal. The first attempt failed with a Termux storage permission error. After storage access was enabled, the remote SHA-256 matched the previously verified local APK exactly.
- Manual stock installation is approved and pending observed outcome. No diagnostic launch, Binder experiment or hardware write has been reported.
- Owner reported completion of the stock manual installation step. Launch and Binder behavior are awaiting observation.
- Owner reported `alive=true` in JXL Diagnostics. This build emits that field after matching the expected XT Binder descriptor and successfully returning from callback registration. The full resolution, descriptor and UID log lines have not been supplied. Callback delivery and volume values remain unverified.
- First XT read reported by owner: `onSystemVolume(10)` and `onVolumeStatus(1)`. Both callbacks were observed on the head unit. The reviewed firmware maps status 1 to a clear mute bit. Android media level, stock display comparison and response to a manual adjustment are pending.
- Baseline Android media read reported by owner: `STREAM_MUSIC 14/15`, alongside XT level 10 and status 1. The baseline values differ numerically. Their relationship under a stock volume adjustment remains unverified.
- Owner increased volume by two steps with the stock JXL control. Repeat XT callbacks reported level 12 and status 1, while Android STREAM_MUSIC remained 14/15. This confirms XT readback tracks the tested stock adjustment independently of the Android media index. Stock display value, audible effect and manual reconnect remain unrecorded. No diagnostic hardware write occurred.
- Owner reported no issues disconnecting and reconnecting, and the same status as before disconnect. The immediately preceding read was XT level 12 and status 1. No timeout or exception was reported. Binder death and timeout paths were not exercised.
- Owner reduced stock JXL volume from 12 to 7. XT returned `onSystemVolume(7)` and `onVolumeStatus(1)`, matching the owner-reported stock level and showing a clear mute bit. Android media volume was not re-read at 7. The read-only comparison is complete. No diagnostic hardware write was performed.

## Phase 3C | Controlled-write package prepared

- Owner accepted Phase 3A/3B results and approved Phase 3C implementation and build. Preserved original 0.1 source and APK. The original APK hash still matches.
- Verified stock XT absolute setter transaction 45 and built 0.2 with the original package ID and debug signer. API 27 signature, alignment, archive and permission checks passed. SHA-256 is `ad5a7f0714260a05166e5554a16f4fd75d0fe1ad3e04ffcb17bc90da73690066`.
- Implemented explicit confirmation, one bounded step and one restore, each with preflight and readback. Experimental baseline 2–7 and target 1–8 are guardrails. The active stock maximum is unverified. No transfer, installation or hardware write was performed for 0.2.
- Owner reported completing the 0.2 transfer and manual update instructions. Remote digest output was not supplied. The parked playback baseline and explicit confirmation before the first write remain pending.
- Phase 3C baseline reported on stock radio playback. Stock and XT volume were 7, XT status was 1, and Android STREAM_MUSIC was 14/15. Explicit confirmation of parked conditions and comfortably quiet playback is pending. No write has been reported.
- Owner confirmed parked, quiet radio playback and proceeded with one diagnostic +1 step and a restore. Reported the step worked and the level returned without issues. Exact post-step and post-restore Binder, XT and Android media log lines were not supplied. The direction of the audible change and whether perceived loudness returned to baseline have not been explicitly reported.
- Owner explicitly confirmed that the radio sounded slightly louder after +1 and returned to its original loudness after Restore. This was an audible observation, without a calibrated measurement. Exact command, XT and Android media log readings remain pending.
- Owner reported seeing `Binder accepted` in the Phase 3C log. The accepted target and whether both acceptance lines were present were not specified. The post-command XT and Android media readings are still pending.
- Owner confirmed Android STREAM_MUSIC stayed unchanged during the Phase 3C step and restore. The baseline was 14/15. Exact post-command XT callback values remain pending.

## Phase 3D | Bluetooth validation started

- Owner accepted Phase 3C as a functional radio pass with exact post-write XT values unrecorded. Phase 3D will use the installed diagnostic and the owner's Android phone, one scenario at a time. BT-01 stock pairing and speaker playback is first. No Bluetooth runtime result has been reported.
- BT-01 PASS. Owner confirmed the phone connected to stock JXL Bluetooth and music played through the car speakers.
- BT-02 initial report: `onSystemVolume(1)`, `onVolumeStatus(10)`, Android STREAM_MUSIC 14/15. Status 10 is outside the expected 0/1 range. Exact log labels, any diagnostic error, and whether Bluetooth playback continued are awaiting confirmation. No BT-03 write is authorized from this reading.
- BT-02 PASS. Owner confirmed uninterrupted Bluetooth music and reported the diagnostic UI showed Connected, Volume callbacks received and XT volume 10 (unmuted). This valid completed UI state resolves the initial transposed callback report. JXL STREAM_MUSIC was 14/15. No write was performed.
- Phase 3D partial BT-04 observation. Owner reported raising phone volume increased speaker sound with XT volume and JXL STREAM_MUSIC unchanged, and also reported a reduction in speaker sound. The action associated with that reduction is unclear. No BT-03 write or restore result was established from this report.
- BT-04 correction and PASS for the observed interaction. Raising phone media volume made the speakers louder. XT hardware volume and JXL STREAM_MUSIC stayed the same. The number of phone steps and absolute-volume protocol behavior were not established. This was a phone-side adjustment, separate from the pending BT-03 diagnostic write.
- Owner reported BT-03 completed. Exact XT callbacks, the two media-index comparisons and explicit audible response remain unreported. BT-03 is blocked on result evidence. No repeat requested.
- BT-05 PASS for steering-wheel Volume Up during Bluetooth playback. Owner confirmed louder output and that only XT volume changed. Exact indices and Volume Down were not reported. This was a stock steering-wheel input rather than the BT-03 diagnostic write.
- BT-06 PASS for Next and Previous. Owner observed both actions change tracks on the Bluetooth phone. Play/Pause was not reported. The observed behavior confirms stock steering media forwarding for those two buttons.

## Phase 4 | Minimal companion build

- Owner directed work to the companion and skipped the remaining Phase 3D tests. Recorded Bluetooth as provisional for music, with working stock playback and steering on the tested phone. BT-03 evidence gaps and BT-07–BT-10 remain open.
- Built an API 27 companion with a foreground loopback server behind the existing SSH tunnel, an ephemeral token, serialized XT reads and one explicitly approved bounded step and restore per session. Uses the existing XT protocol source and a separate application identity.
- Verified the signed APK locally and used a mock XT endpoint to check disarmed rejection, read, one step, restore and repeated-write rejection. The companion APK was not transferred, installed or run on JXL. Live SSH forwarding, callback delivery and audible control remain device tests.

## Comprehensive hardware qualification | Local engineering build

- Preserved 0.1 and 0.2 diagnostic source and verified APKs, the earlier companion proof and every acquired APK. Audited 13 APK inventories and extended the interface findings with every XT command and general callback Stub definition.
- Created a reusable API 27 hardware library and a twelve-view console. Included guarded volume/mute, FM and Bluetooth relay, stock UI launchers and passive observations. Explicitly withheld ambiguous, privileged and unrelated hardware operations.
- Host checks passed for contract mapping, volume pair decoding, state freshness, bounded actions/restore, one-shot authorization, concurrent admission, session invalidation and callback timeout. Built and signature-verified 0.3 locally. No deployment or new hardware tests took place.
- Owner reported installing Diagnostics 0.3 through the stock installer. The remote checksum output was not supplied. Console launch, XT binding and readback are pending. No new hardware-changing experiment has been reported.
- Owner reported the initial 0.3 console check was all good after launch, XT connection and XT/Android volume reads. Exact callback values, media index and connection log were not supplied. Manual disconnect/reconnect remains pending for C01.

## Cross-platform product | First local build

- Owner approved Flutter/Dart for Android and iOS plus native Java companion. Preserved Diagnostics and the original companion proof.
- Implemented private TLS API, short-lived write authorization, session pairing, capability reporting, XT reconnect and polling in Java. Added Flutter dashboard and settings, native media/navigation adapters and separate Wi-Fi OBD mode 01 reads.
- Java 17 and Android API 27/Build-Tools 35.0.0 are usable. Flutter and Dart are unavailable; Flutter's download host could not be resolved. Xcode Command Line Tools provide a Swift parser, but full Xcode and simulator are absent. Frontend compilation and Dart tests remain pending.
- No transfer, installation or physical runtime experiment was performed for these builds.
- Final Companion 0.2 APK SHA-256 is `10a52987079b341c418d6b70f2a475f37cef2e351fb80192d08f5410ed73f108`. API 27 signature, retained signer, archive, alignment and checksum verification passed. Previous 0.1 Companion and 0.3 Diagnostics also matched their recorded hashes. Java protocol and hardware tests passed. Swift parse and bootstrap shell syntax checks passed.

## Cross-platform product | Toolchain verification and persistent pairing

- Ran Flutter doctor with a writable SDK copy. Flutter 3.50.1 and Dart 3.14.0 were available. Xcode 27.2 and its simulator SDK were present. Doctor reported missing Android platform 36, an ADB socket permission error, Xcode setup issues and inaccessible network hosts. Reused the accepted Android SDK licenses in a writable SDK directory, but the SDK download could not resolve Google's host.
- Generated the frontend platform runners and resolved pub dependencies offline. Corrected a Dart conditional syntax error and made wide-layout navigation scrollable on short landscape screens. Added a viewport render and pairing navigation test with optional PNG capture.
- Added persistent encrypted Android pairing, device-only iOS Keychain storage and a revocable head-unit token. Verified that saving is gated on an authenticated state response and write grants remain ephemeral. HTTPS protocol v1 remains compatible with earlier Companion 0.2 at the source level.
- Companion 0.3 built and verified. APK SHA-256 is `5e5aed18b86a5c88149a6a4f409618a88ab2fa5cb1cd245c478b72bf6ea8111d`. Diagnostics still matches its recorded hash. Java regression, stand-alone Dart and iOS adapter type-check passed.
- Android frontend build blocked on Gradle download and missing SDK. iOS build blocked on Xcode cache and CoreSimulator restrictions. Flutter analyzer and widget runner could not load compiler components in the session. No rendered screenshots or physical results exist.
- Fallback source analysis through the cached analyzer package finished with no diagnostics after migration to Material UI. Retried the Android platform download with the existing accepted license files; Google's repository remained inaccessible. Neither simulator nor emulator rendering was available.

## Smart Cockpit V1.0 | Automotive interface redesign

- Reworked only Flutter presentation, retaining the Companion, native channel, protocol/pairing and OBD implementations. Added persistent navigation and volume access, adaptive Home, nine destinations, a capability projection and parked-only setup.
- Verified Flutter static analysis and existing Java and Dart regressions. Flutter test could not bind its loopback listener. Created a headless Flutter capture harness and used it to correct daylight contrast, rail behavior on short landscape screens and Material ink placement. Capture targets cover six viewport sizes and both themes.
- Android build blocked at Gradle file-lock socket initialization. iOS build encountered Xcode cache permission and CoreSimulator connection failures. No new mobile package or physical JXL modification was performed.
- Final headless render exited successfully. Verified all 108 PNG dimensions and packaged an archive. A separate render test exercised disconnected, authorized, reconnecting and pairing-error states and the parked gate. Captures are standalone Flutter output at target viewport sizes rather than simulator or hardware captures.

## V1.0 staged acceptance gates

- Reviewed the historical Android 0.2.0 artifact and prior iOS Runner. Re-ran host regressions and matched existing JXL Companion and Diagnostics APK checksums.
- Inspected the supplied iPad Air simulator record and attempted Xcode and Devices Hub access. CoreSimulator could not connect and the Devices Hub tool session timed out. No baseline screenshot or native iPad Air observation was captured.
- Added reusable touch-size tokens and controls. Headless state verification measured the 56/48 logical-pixel targets on actual rendered widgets. Standard Flutter tests, Gradle packaging and iOS packaging remained blocked in this managed session.

## Approved split dashboard implementation

Implemented draggable pane replacement and swapping, bounded resizing, focus and restore, parked editing, and local layout preferences in the production controller. Reorganized the primary destinations into six groups. The Companion protocol and hardware service required no changes.

Flutter analysis passed and the production Dart entry point compiled into a host Flutter bundle. The headless Flutter engine exercised parked confirmation, actual pointer drags, panel replacement, resizing, expansion, save and app widget restart with a mock preference channel. The accessibility run exposed missing increase/decrease descriptions on the adjustable divider. Added both descriptions. Visual inspection caught artwork painting into the editor toolbar. Clipped painting to the media surface and rerendered. Verified 109 PNGs by viewport and archived them in apps/smart-cockpit/build/split-dashboard-screens.zip. Connection-state checks and standalone Java/Dart regressions passed. The Swift adapter typechecked with the simulator SDK.

The standard widget runner could not bind a loopback port. Gradle could not create its lock coordination socket. Xcode could not reach CoreSimulator or write SwiftPM caches. Mobile packaging, native layout persistence and physical interaction remain unqualified. No deployment or hardware write took place.

## Zero-touch architecture and Companion 0.4

Reverified all 13 original APKs against the accepted SHA-256 report and matched their manifest and decompilation trees. Revisited XT, TWService, radio, EQ, BT, Core lifecycle and passive reverse paths against prior hardware observations. Stock BT starts its service on boot. Automatic profile reconnection and audio source acquisition remain unobserved. No qualified standalone DSP, generic source or preset management API was found.

Replaced local per-write approvals and stock-launch paths in production with protocol v2, revocable one-controller enrollment, short-lived sessions, typed release scopes and rate limits. Implemented provisioned Android boot startup, sticky service restart and listener retry on the existing private address. Preserved the previous Companion build locally. Updated permanent instructions, product requirements, capability statuses and the parked qualification suite.

Host tests exercised enrollment denial, bootstrap consumption, session expiry, rotation, invalidation on restart and revocation, separate rate limits and fail-closed release scopes. The API 27 debug APK built and passed alignment and v2/v3 signature verification. Dart regressions and static analysis passed. The Flutter host bundle compiled. No physical install, ignition cycle, Bluetooth reconnection or hardware write was performed. The zero-touch release gate fails.

## Phase 6 headless integration

Companion 0.5 adds sequenced command admission, in-memory command receipts and opted-in parked trials in the existing products. Quiet gain/mute trials compare before/after XT state and journal the original baseline. FM trials journal the operator's observed station; station confirmation remains manual. Bluetooth media relays require observable playback on the phone. No factory, MCU, camera or source-control path was introduced.

Provisioned-interface rebinding and DNS-SD discovery reuse the enrolled pin and credentials. Reconnect never replays a hardware action. Cross-checked the acquisition set, stock interface inventory and previous FM/BT observations. Local test results, changed files, build SHA-256 and native packaging blockers are in the [phase report](phase-6-headless.md#build-and-regression-evidence). No physical experiment was performed. The required consecutive ignition and reconnection count remains 0/30.

### Phone-landscape Media regression

Reproduced the missing Bluetooth panel assertion at 852 × 393. Media opened correctly. Its scrolling list builds the lower panel on demand. The layout test now scrolls the Media list, checks the heading is hit-testable, and returns to the FM shortcut. The Flutter host engine ran all 11 existing test cases successfully, including all six viewport sizes. Static analysis passed. The standard test launcher was blocked at loopback socket creation in this workspace.

### Offline QR enrollment

Companion 0.6 generates a five-minute bootstrap code in memory on operator request. Regeneration, listener restart, successful enrollment and expiry invalidate it. ZXing Core 3.5.3 renders the private v2 enrollment endpoint, TLS pin, temporary code and display expiry. Smart Cockpit's Connection screen accepts bundled scanner input or manual entry. Scanned values require parked confirmation. Existing persisted trust prevents a new enrollment until explicitly forgotten.

Java tests passed for QR image decoding, authorization, expiry, regeneration and single use. Flutter host tests exercised payload rejection, certificate mismatch, network recovery, simulated camera permission denial, duplicate detection and cancellation. Companion API 27 APK alignment and v2/v3 signatures verified. Gradle could not open its lock socket in the managed workspace. Controller APK packaging and an Android/iOS camera scan followed by a real authenticated reconnect remain open. No physical installation occurred.

## Dashboard revision, 7 December

Updated the production Flutter home, rail, audio bar and destination preferences. A phone landscape render showed the destination action below the fold. Moving the compass into the background and ordering Destination first made the action visible at 852 × 393. Rendered day and night screens at six viewport sizes with the Flutter host engine. Android packaging reached the Gradle file lock socket, which the workspace denied. The iOS build encountered CoreSimulator and SwiftPM cache access errors. Physical deployment, saved destinations on native devices, and headless vehicle qualification remain open.

## Android music shortcuts, 8 December

The Android controller source and bootstrap now omit the notification-listener service. JioSaavn and Spotify have separate package-specific launch actions. Optional Spotify App Remote uses a developer-registered client ID, direct authorization and the installed Spotify app. Flutter static analysis and 14 host tests passed, including both launcher channel arguments. A writable Gradle cache still encountered a denied lock socket. The official Spotify AAR was unavailable locally and DNS blocked its download. The optional adapter compilation, fresh packaged APK inspection, Play Protect decision, and physical playback remain unverified. The build script checks the actual packaged manifest before copying the signed music APK to its distinct output name.

## Controller usability and regression checks, 8 December

Added compact portrait navigation, saved appearance, QR-first connection settings, trusted-device removal confirmation and media progress labels. The manual enrollment expansion test exposed a scroll-state key collision, corrected with distinct storage keys. Flutter analysis reported no issues. All 15 host tests passed and the capture harness rendered day and night screens at six viewport sizes. Native preference persistence and physical interaction still require device validation. The Android build was blocked by sandbox denial of the Gradle lock socket.

## Equalizer and stereo listening preview, 8 December

Rechecked E01–E04 against the existing call-chain inventory. The active vendor DSP variant, callable control contract and zone readback remain unresolved. Sound now offers a parked, controller-local two-second stereo reference mix, a neutral comparison, and music app launch shortcuts. PCM tests check independent channels and bounded gain. Physical speaker assignment, sensory effects and native-device playback are unverified. Gradle packaging again encountered a denied file-lock socket.

## Companion 0.7 offline sound editor

Added a non-exported offline profile editor to the Companion setup screen for EQ, tone, loudness, balance and fade development away from the vehicle. The isolated model exercises bounded edits, preset selection, persistence and baseline restoration. It has no XT or network command path. Hardware, HTTP, trusted session, enrollment QR and offline sound regression groups passed. The signed API 27 APK verified with APK Signature Schemes v2 and v3. SHA-256 is 21584b5c13b360b0f4b78cd2c3e8f14abbdfe57856394c1da9719e9cff850411. On-device UI and actual DSP read/write qualification are pending. The previous APK was archived locally by checksum.

## Paired production controls, 8 December

Companion 0.8 adds a separately selected simulated car backend. Smart Cockpit 0.4 uses the existing pinned connection to display descriptors, submit bounded commands and render returned state in the production screens. Both sides validate revisions and field values. Java regression coverage includes model transitions and failed persistence; Flutter coverage exercises session sequencing, readback, rejected edits and the paired Sound screen. The signed API 27 Companion APK passed v2/v3 signature verification. Flutter APK packaging encountered a denied Gradle lock socket and the iOS simulator build encountered inaccessible CoreSimulator and SwiftPM caches. Physical-device pairing and JXL qualification remain open.

## Passive reverse indicator

Smart Cockpit 0.4.1 uses a cross-screen reverse indicator and shows Unknown on Vehicle when there is no usable signal. Companion 0.8.1 timestamps passive XT callbacks for authenticated readback. XT handler cases 523 and 40732 forward the changed raw value (com.tw.service.xt/a.java:95–102). Stock TW service handles the nonzero branch for camera activation (HandlerC0011l.java:1628 onward); stock reverse activity finishes on zero (com.tw.reverse/m.java:404–408). The controller conservatively recognizes only 1 and 0 from a continuously observed session. Delivery and polarity on this physical JXL are unverified. Live state follows the existing three-second polling cycle. No camera activation, gear query or video path was added.

## A1458 read-only client milestone

Added a separate Objective-C UIKit iOS 10 device target for manual pinned enrollment, device-only Keychain storage, session reopening and v2 state polling. Host protocol tests passed. Xcode 27.2 on arm64 macOS 26.7.3 compiled and linked an unsigned arm64 comparison build. The requested armv7/iOS 10 build failed at target validation; this Xcode requires iOS 15 or later and rejects armv7. The signing query in this session reported zero valid identities. An actual 32-bit signed artifact, TLS enrollment on iOS 10 and physical-device qualification remain pending. See apps/smart-cockpit-ios10/README.md for the legacy build-host and provisioning procedure.

## Shared phone and tablet presentation

Extracted the adaptive Flutter shell, named destinations and reusable paired-panel layout. Media, Sound and Vehicle arrange related panels according to available content width and text scale. A resize test edits a parked sound draft on a portrait phone, resizes to tablet landscape, then returns to portrait and checks the draft survives. Regression coverage includes the existing six viewport sizes. The Android Flutter bundle compiled locally. APK packaging stopped at the workspace restriction on the Gradle lock socket. Physical-device behavior remains unverified.

## Companion operator interface and debugging, 0.9

Reworked setup into Overview, Pairing and Diagnostics with an adaptive overview, refreshable private-interface selection, explicit parked QR generation and a confirmed service stop. Added typed service health and a bounded, runtime-only event history for local troubleshooting. The clipboard report uses predefined categories and excludes raw event strings, credentials and endpoint details. Added a separate developer application ID with debugger access and Java debug symbols. Verified seven Java regression groups, API 27 packaging, normal/developer manifest flags, signature verification and artifact checksums. No Android emulator was available; screen rendering, scanner usability on the JXL and live debugger attachment remain unverified. No physical deployment was performed.

## Android integration builds — adaptive cockpit and Companion diagnostics

Built Smart Cockpit 0.4.1 (version code 5), JXL Companion 0.9 standard and the separately installable developer variant. Flutter analysis was clean; 19 Flutter host tests and seven Java regression groups passed. No physical installations or hardware commands were performed.

Gradle could not create its lock socket in the workspace. For this controller integration APK, the Android SDK tools compiled the current Kotlin adapter and the default Spotify implementation, rebuilt the app dex, and packaged a fresh Flutter debug bundle. The build reused the existing scanner and other dependency dex, native dependencies and unchanged resources. All original project class descriptors are present; the new project dex does not overlap dependency dex. The updated compiled manifest differs from the prior packaged manifest only in the version fields. All three stripped Flutter engine libraries matched the cached engine bytes, and every bundled Flutter asset was compared to the new build output. The verified Android controller retains the prior local debug signer, package ID and music app queries. Spotify and JioSaavn app launch are included; Spotify App Remote credentials were not configured for this build.

| Artifact | SHA-256 |
| --- | --- |
| smart-cockpit-0.4.1-debug.apk | 96479a03cea51c9361d5c92489e8c0e94416c70ab8bdbea80a12d4e401745644 |
| jxl-companion-debug.apk | 673c2adacf24805a3926061f6b3c400bed45cd6b1c92bb5ae8ec0c0a3b93bbe8 |
| jxl-companion-developer.apk | 699ffa2783b66535e5e6ed03fffea824bca7a2e0f1f948d450c9adbe33f2a633 |

APK signatures, checksums and ZIP alignment verified. iOS simulator packaging remained blocked by Xcode's SwiftPM manifest cache write restriction and unavailable CoreSimulator. The Android package builds have not yet been launched or paired together on devices.

## Companion 0.9.1 manual pairing

Added individual clipboard actions for the private IPv4 address, full certificate fingerprint, and active one-time code. The UI rechecks the issuing listener and token authority when copying a code. All seven host regression groups passed, including expiry, regeneration and consumption checks. Both Companion APKs passed signature and checksum verification. On-device clipboard behavior is pending operator validation.

### 2026-12-08 — Developer-phone enrollment TLS failure

Both TLS 1.2 probes closed before returning a peer certificate, including the RSA PKCS#1-only probe. Recent Companion logs contained key authorization and private-key signing errors. The precise Android Keystore error was not captured. Companion 0.9.2 provisions a P-256 signing key supporting prehashed TLS signatures for unenrolled installations and explicitly selects the advertised leaf certificate. Previously enrolled installations retain their selected identity. Both API 27 APK builds, package signature checks and eight host regression groups passed. Repeating the handshake and completing pinned enrollment on the developer phone remain pending.

### 2026-12-08 — Developer-phone pairing succeeded

The updated Companion Developer listener negotiated TLS 1.2 with ECDHE-ECDSA-AES128-GCM-SHA256. The operator confirmed that the presented certificate fingerprint matched Companion's display and subsequently reported that Smart Cockpit connected after manual enrollment. This verifies initial connectivity on the developer phone in simulated-car mode. Reconnection using saved credentials after a controller restart and enrollment on the physical JXL remain unverified.

### Smart Cockpit 0.4.2 — In-app music and destination previews

Android can open user-selected audio documents and play/pause them inside the cockpit. Local playback pauses when the activity stops. iOS adds a native Apple Music library picker. Navigation previews a searched destination inside the app using the device geocoder and OpenStreetMap on Android, or local search and MapKit on iOS. Guided navigation remains an explicit external action. The developer APK uses the existing configuration without Spotify App Remote credentials. Verified 20 Flutter host tests, iOS simulator SDK type checking and Android APK signature/alignment using cached dependencies. Native playback, actual destination lookup/map rendering and interaction on devices are pending.

### 2026-12-09 — Real JXL connection and controller reopen

Operator confirmed matching volume after stock adjustment and automatic reconnection after reopening the Android controller with Companion still running. See [runtime feasibility](runtime-feasibility.md).

2026-12-09: The operator confirmed audible Bluetooth playback through the car speakers from the intended Android phone after manual device selection. The JXL initially had another active peer. See [runtime feasibility](runtime-feasibility.md).

2026-12-09: Operator confirmed foreground Smart Cockpit displayed “JXL connected” during Bluetooth playback through the car speakers. This run used manual audio-device selection and included no app-initiated gain change.

2026-12-09: Operator confirmed automatic JXL media-audio reconnection after a phone-side Bluetooth toggle. See [runtime feasibility](runtime-feasibility.md) for scope.

2026-12-09: Google Maps voice playback, audible YouTube Music ducking and loudness restoration passed over the JXL Bluetooth route in the parked test.

2026-12-10: Added a standalone browser sound console in apps/web-console. Local-file Web Audio volume, mute, EQ and stereo pan are implemented. Front/rear is a visual fixture. No Companion requests, pairing secrets or car writes. Node UI-state checks passed; actual browser playback and vehicle integration remain unverified. The existing Companion still requires a browser trust/enrollment solution and qualified write scopes for live use.

iPad 4 web dashboard: adapted apps/web-console for iOS 10 Safari with a landscape clock/date, Maps destination handoff, local audio, five-band EQ and a channel-splitter stereo balance path. Static hosting needs no Flutter or Xcode. The speaker fader is a visual preview. Host event-handler and prefixed Web Audio checks passed; physical iPad Safari, hosting TLS trust and live Companion access are unverified.

iPad browser dashboard now follows the Flutter cockpit shell. Six primary destinations, landscape rail and narrow portrait dock, configurable media/navigation/clock/vehicle panes, and persistent local player controls use static assets. Split and theme persist where browser storage is available. Browser sound and navigation handler tests passed. Live JXL/OBD integration and physical iOS 10 visual qualification remain outstanding.

2026-12-10: Implemented a local Safari dashboard on a separate optional Companion HTTPS listener. The static site opens the private dashboard. Browser enrollment reuses the single-controller authority, and live controls use existing capability gates. Host Java and browser-client regressions passed. Both Companion variants built with the web assets embedded. Physical iPad 4 trust provisioning, Safari session persistence and end-to-end local hardware readback remain unverified. Private IP changes require certificate reprovisioning. See [browser provisioning](browser-companion.md).

2026-12-10: Companion 0.10.1 adds QR photo enrollment to the local web console. Safari can use a camera photo or saved image, with manual one-time code entry as fallback. The HTTPS endpoint accepts a fixed-size grayscale frame during active provisioning, validates the decoded stock QR against this Companion, and leaves enrollment to explicit confirmation. Host Java QR round-trip, rejection and session tests and browser handler tests passed. Standard API 27 APK built and signature verified. Physical iPad 4 photo capture and parked enrollment are pending.

2026-12-10: Updated the web console presentation with system typography, consistent navigation icons, day and night surfaces, and responsive split-dashboard controls. All three Node regression suites passed. Local headless browser attempts produced no screenshots, so iPad Safari visual qualification remains open.

2026-12-11: Browser QR photos now use the centered square of portrait or landscape images to retain enrollment-code detail within the bounded grayscale upload. Companion 0.10.2 distinguishes an unreadable image from a different device, inactive code, existing controller, or scan rate limit. The reported iPad failure had no diagnostic code, so its exact cause and physical-camera recovery remain unverified.

2026-12-11: Investigated the iPad's repeated close-up prompt. In 0.10.2 the same text covered failed photo preparation, unrecognized server replies and ZXing decode failures. Version 0.10.3 distinguishes these cases and lets the operator preserve an off-center QR using the whole photo. Host browser tests cover both frame modes. Physical decoding on the user's iPad remains unverified.

2026-12-11: Added a six-digit browser enrollment code in Companion 0.10.4. Manual attempts share a five-guess limit per operator-generated window. QR tokens, persistent device keys and authenticated session formats retain their existing lengths. Physical iPad manual enrollment remains to be verified.

2026-12-11: Companion 0.10.5 embeds app-first links in the browser Media, Apps and Navigation screens. Taps delegate to the platform URL handler. Android Chrome uses package-targeted intents with HTTPS fallbacks. iPad uses direct HTTPS links and depends on installed app versions, provider associations and user link preferences. Browser tests cover link generation, absent-app fallback URL construction and direction query encoding. Physical app launches on the iPad remain unverified.

2026-12-11 — The web console now adapts its dock, rail, editable Home panes, application shortcuts, local audio mixer and Vehicle recording explorer to phone and tablet layouts. The explorer accepts a bounded native JSON recording and exposes time-based sample inspection. Import tests cover malformed inputs, missing values, source transitions and retaining the selected sample across resizing. Four Node logic suites and the JVM hardware/Companion contract suite passed. Headless Chrome passed 36 route and viewport checks and exercised recording import and selection with synthetic data. All 11 source web assets matched the assets packaged in the standard Companion APK. SHA-256 `0ab3d428dad7c2abdf5317da2de8016877fdc196f88786be57993006b271bced`. This was a local build. Hosting, device installation, physical Safari use and live Companion interaction were not exercised.
