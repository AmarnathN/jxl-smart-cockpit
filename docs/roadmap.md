# Roadmap

The current [Phase 6 architecture and capability matrix](phase-6-headless.md) describes Companion 0.5, interface-scoped DHCP recovery, command replay protection and the provisioned parked qualification path. The zero-touch release gate remains **FAIL**.

## Current release sequence

1. Qualify v2 enrollment, expiry, revocation, cold boot, warm resume and recovery on the provisioned private network. Measure zero head-unit touches.
2. Establish a supported headless route and independent state observation for each essential capability. Prioritize source selection and DSP. Require vendor documentation or a supported external service where current evidence ends.
3. Qualify bounded gain and mute per source, FM tuning and deterministic preset handling, BT reconnect, steering and reverse priority. Enable a write in the server allowlist only after the matching physical qualification passes.
4. Complete repeated full ignition cycles using the [qualification suite](../tests/zero-touch.md). Any required head-unit interaction blocks release. Document network address stability or qualify pinned discovery.

## Earlier roadmap

1. Prepare workspace, verify SSH access and tooling, capture and hash original files, inventory executable artifacts, and run JADX.
2. Inventory manifest components, permissions, exported surfaces, intents, Binder dependencies, native code and automotive integration. Prioritize TWCore, TW services, EQ, keypad and radio.
3. Assess normal-app accessibility and fallback architectures. Review results with the owner.
4. Validate authenticated volume control with an Android 8.1 companion and physical response.
5. Build the lightweight companion with state reporting, acknowledgements, error handling, recovery and lifecycle management if the proof succeeds.
6. Build the tablet dashboard and validate audio, navigation and supported hardware flows. Keep OBD-II separate.

The owner superseded the production sequence with comprehensive [hardware qualification](hardware-integration-plan.md). The production companion and tablet app require a favorable qualification review and owner approval.

## Historical cross-platform sequence before the zero-touch decision

1. Build the Java API 27 companion, pinned private LAN protocol and Flutter Android/iOS controller. Preserve the existing diagnostic artifacts.
2. Approve installation and qualify pairing, XT synchronization and Bluetooth music plus independent gain through the product. Capture exact callbacks and audible restoration.
3. Qualify guarded mute, FM, Bluetooth media and stock activity relays. Retain stock DSP, source, reverse and power behavior where no safe ordinary-app contract exists.
4. Qualify supported read-only OBD adapter variants and reliability. Release only after device and platform build verification.
