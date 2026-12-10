# Smart Cockpit readiness

The current [Phase 6 architecture and capability matrix](phase-6-headless.md) describes Companion 0.5, interface-scoped DHCP recovery, command replay protection and the provisioned parked qualification path. The zero-touch release gate remains **FAIL**.

**Current release gate: FAIL.** Companion 0.4 and the matching v2 controller implement enrollment, trusted sessions and boot recovery. Routine writes remain outside the qualified allowlist. See the [current matrix](zero-touch.md) and [qualification suite](../tests/zero-touch.md). The table below records an earlier build.

| Deliverable | Current result |
| --- | --- |
| JXL Companion 0.3 | Built and signed for API 27. SHA-256 `5e5aed18b86a5c88149a6a4f409618a88ab2fa5cb1cd245c478b72bf6ea8111d`. Checksum, ZIP integrity, alignment and signature checks passed. |
| Smart Cockpit Android | No APK. Android SDK Platform 36 was absent, SDK download failed resolving Google's host and the build could not download Gradle 9.5.0. |
| Smart Cockpit iOS simulator | No application artifact. Flutter/Xcode reached Swift Package Manager, where the managed session could not write Xcode caches. CoreSimulator service access also failed. The Swift adapter type-checked against the iOS Simulator SDK and Flutter framework. |
| UI verification | Render tests exist for landscape phone, portrait phone and landscape tablet. Flutter's shader/compiler processes were blocked or exited before tests ran. No actual screenshots were captured. |
| Regression | Offline Flutter dependencies resolved. Standalone Dart pairing and OBD checks passed. Java XT state, timeout, authorization and HTTP checks passed. The standard Flutter analyzer was blocked by AOT library signing policy. The cached Dart analyzer library completed with no diagnostics after migration to the supported Material UI import. |
| Deployment | No physical device deployment or new hardware writes took place. |

Flutter 3.50.1, Dart 3.14.0, Java 17 and Xcode 27.2 were present. Flutter doctor ran from a writable SDK copy and reported accepted Android licenses, missing Android SDK components, an ADB listener permission failure, Xcode setup issues and unreachable download hosts.

## Historical 0.3 production coverage

The companion APK uses the existing XT library and protocol v1. It retains its pin and securely persists a revocable pairing token. The Flutter client saves an authenticated pairing in platform secure storage and polls automatically after transient network failure and app resume. HTTPS requests reject redirects and use the explicit physical pin. Commands still require a live, expiring, one-shot local grant. No commands are automatically replayed.

The Flutter client includes Home, Music, Navigation, Sound, Radio, Vehicle and Pairing, and has Android and iOS platform adapters. Android media controls depend on a user-authorized media session. iOS controls are limited to Apple Music. Direct DSP, external reverse video, live source and station readback remain unavailable through established interfaces. Stock Bluetooth is provisional for music. Wi-Fi OBD is read-only and depends on a compatible adapter. BLE OBD, DTC display and WebSocket streaming remain open.

Compatibility with Companion 0.2 is established at the source contract level for HTTPS port 8443, bearer authentication, state fields and typed command paths. 0.2 still rotates its token on restart; 0.3 is required for pairing to survive a restart. Live TLS handshakes, platform secure storage and full end-to-end reconnect remain to be qualified.

## Next gate

Use the [frontend build and pairing instructions](../apps/smart-cockpit/README.md) and [Companion installation](../apps/jxl-companion/README.md) after owner approval for physical devices. First qualify the correct and incorrect pins/tokens, saved pairing after both apps restart, temporary network failure, reconnect and stale state. Then approve separate parked Bluetooth gain, restore and [hardware qualification](../tests/hardware-qualification.md) experiments.

## V1.0 automotive redesign

The redesign was applied directly to Smart Cockpit. [Screen architecture and validation](automotive-ui.md) describe the new views, actual headless app captures and remaining platform validation. The companion and diagnostic APK checksums remain unchanged. Existing client artifacts on disk predate the redesign.


## Local 0.4 artifacts

The API 27 Companion debug APK is [available locally](../apps/jxl-companion/build/jxl-companion-debug.apk). SHA-256 is `e68e9a5b398c3e321a0279ac4df2b18d5cda3aa738e1c455cd76c0b50d96ad45`. APK signature schemes v2 and v3 and ZIP alignment passed. The previous 0.3 APK remains in the local build baselines. The matching Flutter v2 controller compiled as a host bundle and passed static analysis. The headless state run rendered unavailable, authorized-fixture, reconnecting and pairing-error states. That fixture is a presentation test, independent of the 0.4 server policy, which denies all writes. A matched pair of new mobile installers and parked end-to-end validation remain pending.
