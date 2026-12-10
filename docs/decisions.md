# Decisions

- Use SSH stream reads for acquisition. This works with Termux app permissions and avoids relying on USB, wireless ADB or a remote SFTP subsystem.
- Require a trusted SSH host key. Use an interactive password prompt or an approved key kept outside the repository.
- Store originals separately from generated outputs. Verify transfer size and SHA-256 against independent device-side metadata before publishing an original locally.
- Defer application development until feasibility is reviewed with the owner.
- Treat the exported XT typed volume readback as the leading ordinary-app candidate. Require observed callback values and a physical gain response before accepting amplifier control.
- Choose an in-range absolute step for the first later write. XT relative operations have shared pending state and no visible bounds check.
- Keep stock Bluetooth/AUX routing and proprietary hardware controls as independent feasibility tracks.
- Keep low-level vendor transport, camera activation and power control outside the runtime validation scope. Consider reverse and power callbacks only for separately approved passive observation.
- Use a separate ordinary-UID diagnostic app for the first runtime evidence, with explicit binding and a read-only Binder transaction allowlist.
- Keep any bounded write out of the initial diagnostic APK. Require successful read-only validation and separate approval before introducing it.
- Use Bluetooth as provisional tablet music transport. Keep routing and source selection with stock JXL controls pending further evidence.
- Use the existing SSH transport to encrypt the first network proof, with a loopback-only companion listener and an ephemeral application token. Start on the Mac before building a tablet client.
- Pause production companion and tablet work until comprehensive hardware qualification is reviewed and approved.
- Use the OEM renderer and controls for EQ/DSP, source state and camera where an ordinary-app contract is unverified or restricted. Keep raw vehicle observations passive and unauthenticated broadcasts advisory.
- Treat FM and Bluetooth relay acceptance as middleware evidence. Require the stock UI, physical device or audible output to corroborate it.

## Final product direction

- Implement the production code in native Java on JXL and shared Flutter/Dart on Android and iOS, with Kotlin and Swift platform adapters. Preserve existing diagnostic builds and the earlier SSH proof.
- Use stock A2DP for audio. Use a pinned TLS connection on a selected private interface for control. In the initial build authentication is one ephemeral token per foreground service session, with no persistent client secret or public listener.
- Keep all writes explicitly parked and one-shot until qualified. Keep DSP, external reverse video and raw steering unavailable programmatically where the evidence does not support a contract.
- Keep OBD read-only and separate. Start with compatible Wi-Fi adapters. BLE support requires a verified adapter profile before shipping.
- Persist pairing only after authenticating a protocol v1 response through the configured certificate pin. Store it in platform secure storage and require explicit revocation or forgetting to remove it. Keep local write authorization ephemeral.
- Keep the V1.0 automotive presentation independent of pairing, transport and native adapters. Use a read-only capability projection for rendering while the companion remains the write authority.
- Keep pairing and diagnostics in a parked-only Connection view. Use original automotive styling, window constraints and stock media/artwork sources.

## Adjustable production dashboard

Adopt the approved split-screen direction in the existing Flutter controller. Start with Media and Navigation so both panes are useful before a JXL or OBD adapter is connected. Support Clock and Vehicle as parked layout choices. Keep navigation external and render actual artwork or a static illustration. Store display layout separately from pairing credentials and hardware authorization.

## Permanent zero-touch release gate

Smart Cockpit is the sole everyday infotainment UI after initial provisioning. Retire one-shot JXL grants and stock activity relays from production. Use a revocable single-controller credential, expiring sessions and explicit release scopes. Historical engineering evidence remains useful within its tested route. Unqualified essential functions fail release. See [requirements](zero-touch.md).

## Phase 6 release and qualification separation

Keep the dashboard visual design fixed. Grant short, bounded parked operations only when the optional qualification scope was selected during provisioning and the operator confirms the individual test on Smart Cockpit. Routine writes stay closed until the corresponding source and restoration are physically qualified. Accept no substitute for a visible original reverse-camera display while external video remains blocked. Final acceptance requires all essential functions and 30 consecutive zero-touch ignition/reconnection cycles.
