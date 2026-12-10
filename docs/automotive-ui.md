# Smart Cockpit dashboard

Home opens with Media and Navigation sharing the available space 55/45. The primary destinations are Home, Media, Navigation, Vehicle, Apps and Settings. Media groups playback, Bluetooth and FM. Connection management lives in Settings. Sound stays in the amplifier bar. Wide tablets use a horizontal navigation strip. Compact screens use a rail, with the dashboard panes stacked when the workspace is narrow.

While parked, select **Edit layout** on Home. Drag a panel from the tray to replace one, drag a pane handle onto the other pane to swap them, or tap the pane title to choose a replacement. Drag the divider between 30% and 70%, or expand a pane and restore the split. **Save layout** stores the panel names, ratio and expanded pane in Android display preferences or iOS UserDefaults. The app validates these values on load. The editing lock and hardware command grants are excluded from this preference.

Media shows native metadata and supplied artwork. A stationary record illustration fills the sleeve when artwork is unavailable. The compass is a destination emblem. Home and Work lead to parked setup until their destinations have been entered. Vehicle uses the separate manual OBD read. The persistent amplifier controls depend on fresh JXL state and existing authorization.

The layout model, editor and illustrations are in [split_dashboard.dart](../apps/smart-cockpit/lib/split_dashboard.dart). The [gesture scenario](../apps/smart-cockpit/test/split_scenario.dart) runs against the production app with a test platform channel. Native storage across a real process restart and physical finger tracking still require device testing.

## Previous dashboard baseline

The redesign runs in the existing Flutter product. It shares a charcoal and muted teal night palette, a brighter daylight palette, an automotive surface component, and a persistent vertical rail. The rail keeps icons at short and narrow sizes, adds labels when space permits, and scrolls independently. Text and controls stay in a persistent top status strip and bottom gain strip. Content splits into two primary cards when the space beside the rail permits it. Narrow screens stack those cards. Height constraints govern compact touch layouts and the larger media artwork.

| Screen | Purpose |
| --- | --- |
| Home | Glanceable clock and connection indicator, actual media session, destination shortcuts, quick access to Radio, Sound, Vehicle and Apps, and optional last-read telemetry. Pairing details stay off this screen. |
| Music | Platform-provided track, artwork, playback progress and capability-gated playback actions, plus external music launch. Stock Bluetooth status/control uses advertised JXL operations. |
| Navigation | Destination and saved-in-session Home/Work shortcuts. OS launch into Google Maps or an available browser; no embedded map. |
| Sound | JXL level/mute state and existing guarded commands. Stock EQ and source launchers are distinguished from native hardware adjustment. |
| Radio | Bounded FM selection and existing seek/preset relay, shown for the currently authorized operation. Current station is verified on the stock display. |
| Vehicle | Independent read-only Wi-Fi OBD telemetry. Displays only received readings, marked as a manual read. |
| Apps | Music and navigation app shortcuts. |
| Settings | Day/night, optional Home cards, destination shortcuts and music permission access. |
| Connection | Secure pairing, disconnect/forget, errors and collapsed engineering detail. |

The parked prompt gates pairing, configuration, diagnostics and destination entry. It is manual operator confirmation rather than speed or ignition detection. Backgrounding relocks it. Shortcut launches and supported playback controls remain quick to reach. JXL per-operation authorization and bounds remain enforced by the companion.

`CockpitCapabilities` projects the current adapter snapshot into presentation state. Stale or disconnected XT state cannot populate level or mute. Missing API capabilities do not produce active controls. The app uses `CockpitLink` for commands and does not infer availability from the presence of an icon. Standalone media/navigation and the separate OBD path can work without JXL. Existing TLS pinning, native playback, secure pairing and OBD transport are unchanged.

Display preferences and destination shortcuts currently last for the app session. The platform integrations and hardware limits in [product readiness](product-readiness.md) still apply. No direct DSP, generic iOS media control, external reverse video, or unsupported transport was added.

## Rendering and verification

The responsive tests cover representative phone portrait and landscape, compact tablet, mini tablet, Air-sized tablet, and large tablet constraints. They exercise every route and the day and night themes. The headless capture harness renders the real product with platform data unavailable. These are viewport tests and captures, independent of hardware and the named device models.

From `apps/smart-cockpit`, run `flutter analyze` and `flutter test --dart-define=CAPTURE_LAYOUTS=true`. Captures go to `build/layout-captures/`. A headless capture can run when the normal Flutter test runner cannot use its loopback socket:

```sh
flutter build bundle --target-platform=darwin --target=tool/capture.dart --asset-dir=build/layout-bundle
# Use the flutter_tester executable from the installed Flutter engine's host cache.
flutter_tester --disable-vm-service --disable-vm-service-publication --enable-software-rendering \
  --flutter-assets-dir="$PWD/build/layout-bundle" "$PWD/build/layout-bundle/kernel_blob.bin"
```

Run the regular Android and iOS packaging and simulator checks separately. Headless Flutter captures do not qualify native keyboards, physical touch behavior, platform channels, or hardware output.

## Local validation results

Flutter static analysis passed. Standalone pairing/OBD checks, capability projection checks, and the existing Java hardware/HTTP regressions passed. The standard widget runner could not bind its loopback socket in the managed session. The Flutter headless engine ran the visual harness with the VM service disabled, rendering all nine screens in both themes at six viewport sizes. Its visual checks caught and corrected daylight text contrast and Material ink placement. The screenshots show the real standalone app with no fabricated hardware, telemetry, or media values.

Android packaging stopped at Gradle's file-lock socket. The iOS build encountered Swift Package Manager cache permission errors and the managed session could not connect to CoreSimulator. Existing Android and iOS artifacts predate this redesign. No new mobile artifact, simulator launch, or physical installation was verified. Full native channel, live JXL and physical touch verification remain open.

The separate headless state run confirmed the app shows an unavailable volume offline, enables a matching authorized operation in the connected fixture, disables it again while reconnecting, and opens pairing error details only after the parked gate. The screenshot archive contains 108 PNGs verified against their six requested viewport dimensions. See [screenshot archive](../apps/smart-cockpit/build/smart-cockpit-v1-screenshots.zip), [tablet night Home](../apps/smart-cockpit/build/layout-captures/air-tablet-night-Home.png), and [phone daylight Home](../apps/smart-cockpit/build/layout-captures/phone-portrait-day-Home.png).

## Touch sizing

Primary volume, mute, playback and main dashboard destinations have a minimum 56 logical pixels in both directions. Secondary navigation and status actions have a 48-point minimum. Theme, surface, icon-control and telemetry components share the same design tokens. See [acceptance gates and changed-file inventory](ui-acceptance-gates.md).

## December dashboard revision

Compact portrait windows under 600 logical pixels wide place six destinations in a bottom dock. Landscape and larger windows retain the side rail. The home workspace keeps its saved split, panel swap, focus and resize gestures. Media shows supplied cover art or a static illustrated record. Navigation places the destination action first, with a decorative contour engraving independent of location. Setup and pairing remain under Settings. Home and Work destinations use application-local Android preferences and iOS defaults. The vehicle page timestamps the last manual OBD read. Availability, freshness and authorization still determine which audio controls can be used.

Appearance supports Day, Night and Device, with the selection saved locally on the controller. Connection settings prioritize QR enrollment and disclose the manual fields on demand. Media shows elapsed time and duration when progress metadata is available.

## Adaptive phone and tablet shell

The Flutter product shares named destinations, feature state, pairing, and hardware control logic across phone and tablet windows. The [shell and panel layout](../apps/smart-cockpit/lib/layout/cockpit_shell.dart) own the navigation chrome and content viewport. The app supplies the header (including the reverse indication), screen body, and persistent audio bar. Window resizing does not create another connection or require a separate tablet route.

Media pairs playback with audio controls, Sound pairs JXL status with its listening preview when remote controls are unavailable, and Vehicle pairs telemetry with adapter setup. A panel pair stacks when constrained and uses two columns once both panels have 360 logical pixels plus the 16-pixel gap. Larger accessibility text increases the width required for two columns. Settings and connection forms keep a bounded reading width. Home retains the adjustable split workspace.
