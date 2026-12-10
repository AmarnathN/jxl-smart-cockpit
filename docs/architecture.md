# Smart Cockpit architecture

The current [Phase 6 architecture and capability matrix](phase-6-headless.md) describes Companion 0.5, interface-scoped DHCP recovery, command replay protection and the provisioned parked qualification path. The zero-touch release gate remains **FAIL**.

Smart Cockpit is a Flutter app for Android phones/tablets and iPhone/iPad. JXL Companion is a native Java Android 8.1 service. The two audio and control paths are independent.

```mermaid
flowchart LR
  Music[Phone music and navigation] -->|Stock A2DP| BT[JXL Bluetooth sink and amplifier]
  UI[Flutter Smart Cockpit] <-->|Pinned HTTPS and bearer token| S[JXL Companion]
  S <-->|Typed XT IPC| X[Shared hardware session]
  X <-->|Binder| T[Stock XT CommandService]
  O[Separate Wi-Fi OBD read path] --> UI
```

## Production local control

The [zero-touch product requirement](zero-touch.md) is a permanent release condition. Source routing and hardware control must work through supported headless paths. Automatic stock camera display and steering remain owned by the original system.

Companion 0.4 persists the selected private IPv4 and starts its foreground service on system boot following provisioning. A sticky restart reuses configuration. The listener retries with capped backoff. XT separately rebinds on failure and refreshes hardware observations while a controller is present. Warm ignition without OS boot and changed DHCP addresses remain qualification gaps. Android 8.1 permits manifest delivery of BOOT_COMPLETED and requires prompt foreground promotion. [Android background execution](https://developer.android.com/about/versions/oreo/background) · [Android broadcast exceptions](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions)

The controller pins the certificate and disables redirects and proxies. Protocol v2 consumes a one-time local enrollment code to register a randomly generated per-controller credential. Both sides store the credential using platform secure storage. One enrolled controller can open short-lived in-memory sessions. The peer IP is diagnostics only. Session tokens authorize state and scoped commands. The server rejects unqualified capabilities even when requested directly. HTTP 202 acknowledges queue placement. Physical effects require independent evidence. Current release scopes permit VOLUME and BT_STATUS reads. The controller renews sessions automatically and never replays hardware commands.

Use GET /v2/state and typed POST /v2/command routes over private HTTPS port 8443. Provisioning and session issuance use separate POST /v2/enroll and /v2/session routes. v1 credentials and endpoints have no authority in v2. Upgrade requires one new provisioning. See the [security model](security-permission-model.md) and [zero-touch matrix](zero-touch.md).

## Clients and telemetry

Flutter owns layout, pairing, reconnect, command gating and rendering. Kotlin observes user-authorized Android media sessions. Swift uses the supported Apple Music player APIs and system navigation links. Platform permissions and network reachability can independently affect features.

Vehicle data lives in a separate Dart library. The first transport is read-only Wi-Fi ELM-style TCP mode 01 queries. No values are displayed as hardware data unless parsed from a reply. The BLE adapter profile and authentication, adapter initialization requirements and vehicle PID support are unqualified. Pairing and OBD endpoints are separate.
