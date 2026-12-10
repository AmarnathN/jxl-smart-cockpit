# Parked runtime validation checklist

Record timestamp, audio source, stock level and maximum, XT level/status, Android media index/max, observed sound, and log excerpts for each applicable trial.

## Before installation

- [x] Build completed, signing and alignment verified, local hash recorded.
- [x] Owner approved staging and manual installation.
- [x] Verify transferred SHA-256 and install with the stock installer.
- [ ] Owner approved starting the runtime session while parked.

## Phase 3A · Binder

- [ ] Record ordinary app UID, resolution, permission returned by PackageManager, and bind result.
- [ ] Record service connection callback, live Binder descriptor and callback registration result.
- [ ] Disconnect manually, reconnect and compare. Record any real Binder death or binding-death event if it occurs naturally. Do not kill or restart the stock service to force a test.

## Phase 3B · Read-only

- [ ] Capture stock slider, mute status and selected source at a safe level.
- [ ] Read XT level/status and Android STREAM_MUSIC separately.
- [ ] Manually adjust stock level once, then repeat both reads. Compare whether values track the stock display and whether Android and XT indices move independently.
- [ ] Prefer a known stock FM or wired AUX source for distinguishing amplifier gain from Android playback gain. Mark cached-versus-live interpretation unresolved if measurements cannot distinguish them.
- [ ] Record timeouts, failed permission checks and callbacks arriving outside a requested read.

## Phase 3C · Bounded write

- [ ] Confirm separate approval after reviewed 3B results. Use version 0.2 only after confirming the parked baseline.
- [ ] Record original safe low level and verified active bounds. Establish a single safe step.
- [ ] In a later approved build, apply one bounded change. Compare XT, stock display, Android stream and audible response. Restore baseline via stock controls.
- [ ] Stop on a mismatch, unexpected source or safety issue. No maximum-volume, repeated, or automatic trials.

## Phase 3D · Bluetooth

- [ ] Use the existing phone, with separately approved pairing if needed.
- [ ] Play a known track through JXL speakers and record active route and XT readback.
- [ ] Log whether wheel next, previous and play/pause reach the phone. Test a navigation announcement during music and note audio focus behavior.
- [ ] Record source changes and recovery. Independently controlled gain requires prior 3C success and approval.

### Phase 3C observation record

| Observation | Baseline | After one step | After restore |
| --- | --- | --- | --- |
| Stock source and displayed level | Radio at 7 | Pending | Pending |
| Binder command accepted | N/A | Pending | Pending |
| XT level and mute status | 7, status 1 (unmuted) | Pending | Pending |
| Android STREAM_MUSIC index and maximum | 14/15 | Unchanged per owner | Unchanged per owner |
| Owner-reported audible response | Comfortably quiet | Slightly louder | Original loudness restored |

Production qualification now requires the [zero-touch suite](zero-touch.md). Earlier manual JXL controls in this checklist describe historical engineering experiments. They cannot satisfy the production gate.
