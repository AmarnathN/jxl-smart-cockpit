# Capability matrix

The current [Phase 6 architecture and capability matrix](phase-6-headless.md) describes Companion 0.5, interface-scoped DHCP recovery, command replay protection and the provisioned parked qualification path. The zero-touch release gate remains **FAIL**.

The [current headless capability matrix](zero-touch.md#capability-matrix) gives product classifications and blockers. The earlier rows below record component-level evidence and historical phases.

Phase 2 static assessment for an ordinary Android 8.1 application running on the JXL. Some capabilities have a reachable Java entry point and an unresolved hardware outcome. Runtime evidence is recorded for XT volume and status readback.

| ID | Capability | Classification | Evidence and constraint |
| --- | --- | --- | --- |
| V01 | Hardware volume step | POTENTIALLY ACCESSIBLE | XT Binder dispatches read-modify-write through TWUtil. Shared request state and boundary values need testing. |
| V02 | Absolute amplifier volume | RUNTIME CONFIRMED ON RADIO | Owner confirmed a slight audible increase and restoration with Android media index unchanged. Exact post-write XT values and full range remain unverified. |
| V03 | Current volume and mute readback | RUNTIME CONFIRMED | Ordinary-app callbacks tracked stock levels 10, 12 and 7. Status 1 was observed throughout. Mute transitions remain untested. |
| V04 | Explicit mute and unmute | POTENTIALLY ACCESSIBLE | XT boolean setter reaches TWUtil. The separate toggle implementation is a no-op. |
| E01 | EQ preset | UNKNOWN | Stock chipset-specific vendor path. Ordinary-app contract and framework access are unverified. |
| E02 | EQ band | UNKNOWN | Stock presenters send variant-specific gain or coefficient data. |
| E03 | Bass and treble | UNKNOWN | Variant-specific tone/band and bass controls. Generic third-party pair is unverified. |
| E04 | Balance and fader | UNKNOWN | Stock zone UI writes through chipset-specific presenters. |
| K01 | Steering wheel events | POTENTIALLY ACCESSIBLE | Some operational keys become Android media keys. Raw steering and learning interfaces remain unresolved. |
| S01 | Source switching | POTENTIALLY ACCESSIBLE | Stock source activities are launchable and may route the selected source. No verified generic headless setter or readback. |
| F01 | FM tuning and seeking | POTENTIALLY ACCESSIBLE | XT relay reaches registered radio activity. Direct stock JNI/routing is privileged. |
| F02 | FM station information | UNKNOWN | Stock RDS and vendor updates exist. General-app readback contract unresolved. |
| F03 | FM presets | POTENTIALLY ACCESSIBLE | XT next/previous reaches stock navigation. Preset management/export is unverified. |
| B01 | Tablet Bluetooth playback | POTENTIALLY ACCESSIBLE | Stock A2DP sink profile code exists. Live routing and coexistence need observation. |
| B02 | Bluetooth media commands | POTENTIALLY ACCESSIBLE | XT callback → stock AVRCP passthrough when BT is active and registered. |
| R01 | Reverse gear observation | POTENTIALLY ACCESSIBLE | Change-only XT callback. The explicit getter is unsupported and event subscription coverage is unresolved. |
| R02 | Reverse camera activation | PRIVILEGED ACCESS REQUIRED | Stock auto-activation path is coordinated by system TWService and vendor reverse activity. No ordinary-app stream or activation contract verified. |
| I01 | ACC observation | POTENTIALLY ACCESSIBLE | Stock broadcasts exist. Delivery, protection and event provenance need verification. |
| I02 | Sleep and wake observation | POTENTIALLY ACCESSIBLE | Stock broadcasts and XT sleep callback. Getter is unsupported and physical transitions are unverified. |

`UNSUPPORTED` applies to the observed XT no-op methods, rather than to the underlying hardware capabilities. The full [interface inventory](../research/findings/interface-inventory.csv) records individual paths and validation conditions.

Phase 3 preparation verified the getter wire contract in more detail. V03 retains its static classification. V02, B01 and B02 retain their prior classifications. No runtime observation changes any classification. See [runtime feasibility](runtime-feasibility.md).

Phase 3 runtime evidence for V03 confirms ordinary-app XT callback delivery. After a two-step stock volume increase, XT readback changed from 10 to 12 while Android STREAM_MUSIC remained 14/15. V02 subsequently passed the audible radio test described above.

Phase 3D Bluetooth scenarios are pending. B01 and B02 retain their static classifications, and V02 is runtime-confirmed on the radio route only. See [Phase 3D Bluetooth validation](runtime-feasibility.md#phase-3d-bluetooth-validation).
BT-01 confirms B01 Bluetooth playback on the owner's Android phone. XT coexistence and steering forwarding remain untested.
BT-02 confirms V03 XT readback while Bluetooth music continues. V02 Bluetooth gain is pending.
BT-04 showed a phone-side increase in audible loudness with V03 XT volume and JXL STREAM_MUSIC unchanged. This does not identify the Bluetooth absolute-volume protocol behavior.
BT-05 confirms stock steering-wheel Volume Up affects XT gain during Bluetooth playback with phone media and JXL STREAM_MUSIC unchanged. App-level raw steering events remain unverified.
BT-06 confirms stock steering-wheel Next and Previous forwarding to the paired Android phone. Play/Pause and ordinary-app initiated XT Bluetooth media commands remain untested.
Phase 3D ended at the owner's direction. Bluetooth is the provisional music transport based on successful playback, XT read coexistence and stock steering behavior. Diagnostic-initiated Bluetooth gain, navigation audio, EQ coexistence and reconnection remain unresolved.

Diagnostics 0.3 implementation and evidence are tracked in the [expanded hardware inventory](hardware-interface-inventory.md). Earlier validated behavior applies to the observed route and build. New console adapters and launchers are locally implemented and runtime-unqualified. Stock DSP UI, manual source observation and passive vehicle events cover interfaces without an established programmatic contract.

The cross-platform product reuses the verified XT command library. The companion advertises only typed operations and consumes one locally approved write at a time. Remote source/EQ actions launch fixed stock activities and have no assumed state result. This product build has no physical runtime evidence yet. See [product readiness](product-readiness.md).

### V1.0 presentation

Home, Music, Navigation and Apps remain available without a head unit. Vehicle has an independent OBD read path. JXL Sound and Radio consult the advertised companion capabilities and active authorization. The persistent gain strip uses fresh XT data and displays unavailable when disconnected or stale. Remote EQ, DSP, active source and FM station readback retain their previous limitations. The UI never uplifts an acknowledged request to an observed physical result. See [automotive UI architecture](automotive-ui.md).

The split dashboard adds local layout editing and saved pane preferences. The six primary destinations consolidate FM and Bluetooth under Media and connection setup under Settings. Amplifier controls consult fresh state and the existing per-operation gate. Artwork, media capability flags and OBD readings come from their respective adapters. The visual redesign adds no automotive command contracts.

Companion 0.7 provides offline simulation for E01–E04 and loudness. The editor models preset, band, tone and zone state locally. Headless hardware controls retain the Phase 6 BLOCKED classification.

Companion 0.8 and Smart Cockpit 0.4 add paired simulation for gain, mute, DSP, zones, sources, FM, Bluetooth, steering, reverse and power. Simulated controls are exposed through a separately scoped authenticated product route. Hardware classifications are unchanged. See [paired control setup and contract](paired-cockpit-controls.md).

R01 now has an implemented, physically unverified passive indicator. Companion timestamps raw reverse callbacks and Smart Cockpit shows an engaged banner for a recent-session value of 1. Zero clears it. Missing events, unexpected codes and interrupted connections yield unknown. A simulated engagement has a distinct label. R02 remains stock-controlled.
