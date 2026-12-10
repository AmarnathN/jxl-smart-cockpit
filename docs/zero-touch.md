# Zero-touch JXL product requirement

The current [Phase 6 architecture and capability matrix](phase-6-headless.md) describes Companion 0.5, interface-scoped DHCP recovery, command replay protection and the provisioned parked qualification path. The zero-touch release gate remains **FAIL**.

**Release decision: FAIL.** After a single parked installation, provisioning and secure pairing, Smart Cockpit must be the sole everyday interface. Any essential operation or ordinary recovery that requires JXL touchscreen input fails the release. Opening a stock screen, successful IPC, a queued command or a displayed control cannot establish a pass. Automatic stock reverse-camera presentation is an intended safety function. Administrative revocation and intentional replacement of a trusted device are provisioning events.

## Required behavior

- With the provisioned controller present, recover the hardware service, authenticated network session and fresh hardware state after cold ignition, warm ignition, Companion restart, controller restart and transient network or Binder loss.
- Initial provisioning must bind the intended controller to the intended stereo for media audio as well as Wi-Fi control. Treat an unknown audio peer or a different connected phone as incomplete audio setup. Preserve existing bonds and require an explicit operator decision to switch an occupied stereo.
- Reconnect stock Bluetooth audio when the platform supports it and verify audible routing independently of the control link.
- Execute source selection, bounded amplifier volume and mute, FM tuning and presets, EQ, balance and fader directly through qualified, restricted operations. Each effect needs state evidence and an independent physical observation where applicable.
- Preserve steering controls and automatic stock camera priority throughout startup, control, connection loss and recovery. Keep OBD independent. Provide remote availability, freshness, errors and observations without requiring a JXL diagnostic screen.
- Keep the private interface, pinned TLS identity, revocable trust, operation-specific authorization, bounds, rate limits and no-write-replay behavior. Ship new writes only after source-specific qualification.

## Capability matrix

Status applies to the precise scope in the first column. VERIFIED denotes an actual recorded observation. IMPLEMENTED BUT UNVERIFIED denotes code without the corresponding vehicle qualification. FEASIBLE BUT NOT IMPLEMENTED indicates a specific design with outstanding work. BLOCKED indicates a missing interface, prerequisite or indispensable observation. UNSUPPORTED applies to a specific examined contract. No complete ignition cycle has passed.

| Capability | Status | Evidence or remaining dependency |
|---|---|---|
| Ordinary UID XT binding and volume readback | VERIFIED | XT callbacks followed stock 10 → 12 → 7. Android media stayed at 14/15. Diagnostic build and tested JXL only. |
| One bounded FM gain increase and restoration | VERIFIED | Owner heard the increase and return and reported Binder acceptance with unchanged Android index. Exact post-write XT values missing. |
| Routine remote volume on all required routes | BLOCKED | No source-independent range or repeatable production route confirmation. Diagnostic trial records a quiet baseline and allows one change and restore. No arbitrary or repeated gain adapter has been qualified. |
| Remote mute and unmute | BLOCKED | Explicit XT setter exists. Both physical transitions, exact callbacks and restoration across sources are pending. Toggle implementation is a no-op. |
| JXL read API, status and diagnostics | IMPLEMENTED BUT UNVERIFIED | Companion 0.4 advertises XT volume and BT-status reads when connected. Remote snapshot includes callback age classification, result and event history. Authenticated vehicle path awaits testing. |
| Cold boot, service process restart | IMPLEMENTED BUT UNVERIFIED | Persisted provisioning, protected platform boot event, foreground notification, sticky restart. Post-unlock storage and TW process policy require on-unit testing. |
| Warm resume while process survives, Binder death recovery | IMPLEMENTED BUT UNVERIFIED | Main-loop tick resumes, monitors bound XT and retries with backoff. Binder death and exact callback recovery have no vehicle observation. |
| Warm ignition with Companion killed and no OS restart or boot broadcast | BLOCKED | Stock TWCore BootReceiver handles ACC and wake for its own system UID. Ordinary-app restart delivery in this situation has no evidence. Never use an untrusted vehicle broadcast as command authorization. |
| Saved controller trust, renewal, revocation and same-address reconnect | IMPLEMENTED BUT UNVERIFIED | Pinned v2 enrollment, volatile sessions, persistent platform credentials, polling, listener retry and server-side allowlist. Native cold-start, expiry and revocation tests outstanding. |
| Changed DHCP address | FEASIBLE BUT NOT IMPLEMENTED | Current server and client retain provisioned IPv4. Qualify a stable lease or implement local discovery with the same pinned certificate, an approved private interface and identity verification before any credential transmission. |
| Headless selection and confirmation of FM, BT, AUX and local media | BLOCKED | TWService tracks source; AUX performs vendor writes inside its activity. XT openProject launches activities. No established generic setter/readback. Stock voice FM integration has broader effects and uncorrelated feedback. |
| FM tuning, seek and existing preset navigation while stock receiver is registered | IMPLEMENTED BUT UNVERIFIED | Shared XT adapter relays into RadioActivity and FmNative. Cold-start registration, actual tuned station, and audio without opening radio are unresolved. Production release scope denies these writes. |
| FM presets from any initial source, list/save/recall by slot | BLOCKED | Stock station state and preset storage belong to radio. Next/previous can seek when presets are empty. No external preset management or station acknowledgement established. |
| XT FM band-change relay as a hardware band setter | UNSUPPORTED | Registered stock callback is empty. Separate band request only caches a value in the examined branch. |
| EQ presets/bands, balance, fader, tone and loudness | BLOCKED | EQ selects Normal/PT2313/Rohm presenters, opens TWUtil and exchanges chipset-specific state. EQService.onBind returns null. No supported ordinary-app headless control/readback established. Equalizer app lacks a shared UID declaration; that alone proves neither access nor denial. |
| Stock phone A2DP audio, XT read during playback | VERIFIED | BT-01 and BT-02. Phone-side gain changed loudness independently of the two observed JXL indices in BT-04. |
| Automatic A2DP reconnection and source reacquisition after ignition | BLOCKED | ATBluetoothReceiver starts ATBluetoothService on boot. C0020g operates stock profile clients. Starting a service does not establish a paired peer reconnected or the amplifier selected it. Run BT reconnect tests without opening stock UI. |
| Stock wheel volume up, next and previous on Bluetooth | VERIFIED | BT-05/06. Keep original forwarding. Play/pause, long press and full-cycle preservation remain unqualified. |
| Stock reverse camera preservation under production operation | IMPLEMENTED BUT UNVERIFIED | Companion subscribes passively. Stock TWService and ReverseActivity own activation and dismissal. Physical preemption and restoration require comparison to the original parked behavior. |
| XT reverse/sleep events; passive ACC hints | IMPLEMENTED BUT UNVERIFIED | Changes are observed where delivered. Initial state and raw integer semantics are unresolved. Event absence is unknown. |
| XT reverse/sleep getters | UNSUPPORTED | Both getters have empty implementations. Stock reverse video has no established external stream. |
| Complete zero-touch everyday operation | BLOCKED | Source selection, remote sound controls, tuner independence, repeated ignition and Bluetooth recovery prevent acceptance. |

## Investigation scope and evidence

Reverified the acquisition hashes and ZIP integrity for all 13 APKs. Matched each to its decoded manifest and JADX source tree. Cross-checked the 67 XT request and eight callback definitions, manifest inventory, prior capability chains and runtime log. Focused source review on the receivers, binders, services and presenters relevant to headless operation. The missing TWUtil implementation and vendor native libraries limit conclusions about supported external access.

| Acquired package group | Relevance |
|---|---|
| Core, service, service.xt | Core BootReceiver handles stock lifecycle. TWService coordinates source, wheel and reverse. XT is the separate exported command facade. |
| EQ, keypad, radio | Chipset presenters, learning vs operational key events, registered radio callbacks and stock FM JNI. |
| BT, AUX, media, reverse | Stock profiles, activity-mediated routing, local media callback and automatic camera ownership. |
| CarSetting, bootanimation, carchoose | Stock settings, boot visuals and vehicle/factory configuration. Inventory provides no qualified ordinary-app headless API for the gaps. Factory/MCU operations are outside product scope. |

Source anchors include EQService.java lines 20–31, EQActivity.java lines 20–46, RadioActivity.java lines 97–123 and 843–845, ATBluetoothReceiver.java lines 8–14, C0020g.java lines 128–136 and 262–272, Core BootReceiver.java lines 14–49 and TWService's HandlerC0011l.java lines 1628–1651 and 1776–1790. See the [cross-package chains](../research/findings/capability-call-chains.md), [XT contract inventory](../research/findings/xt-binder-contracts.csv), [runtime evidence](runtime-feasibility.md) and [qualification suite](../tests/zero-touch.md).

### Web cockpit sound controls

The browser dashboard is an operator interface for real JXL volume, equalizer and speaker placement (left/right balance and front/rear fader). A read-only dashboard is an integration milestone. Use the same authenticated Companion authorization, source-specific qualifications and hardware state readbacks as the native controller. A simulated zone selection or phone-side audio effect cannot qualify a JXL speaker control. For an unavailable control, show its capability status without an active adjustment. Web controls for routine driving require initial provisioning only.
