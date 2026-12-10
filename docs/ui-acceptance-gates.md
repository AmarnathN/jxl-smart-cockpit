# Smart Cockpit UI acceptance gates

| Phase | Status | Evidence |
| --- | --- | --- |
| A · Baseline inspection | Partial | Inspected the Flutter shell, adapter channel handlers, pairing and XT protocol, capability state and OBD paths. The prior Android client APK and iOS simulator Runner were found and left intact. Historical companion and diagnostic APK checksums matched. Baseline Java hardware/HTTP and Dart pairing/OBD checks passed. Capturing a before screenshot was blocked by CoreSimulator access and a timed-out Devices Hub inspection. |
| B · Automotive design system | Completed locally | Shared theme tokens, typography, spacing, surfaces, rail, icon controls and telemetry readings. Headless render measured 56×56 or larger for primary actions and 48×48 or larger for tested secondary targets. No dependency changes for these gates. |
| C · Application redesign | Completed locally | Nine screens in the existing Flutter app, adaptive split Home on tablet, stacked portrait layout and parked configuration. Companion, transport, secure storage, media and OBD integrations retain their existing entry points and authorization. |
| D · Regression and visual qualification | Partial | Flutter analysis and host Java/Dart checks passed. Headless Flutter tested six viewports in both themes, connected fixture, unavailable, reconnecting, authorization and pairing error. Standard widget runner is blocked by its loopback listener. Android packaging is blocked by Gradle's file-lock socket. iOS packaging is blocked by Xcode cache and simulator access. The user-specified iPad Air device directory exists, but runtime access remains blocked. |
| E · Delivery | Partial | Source, checks, screen documentation and 108 actual Flutter captures are available. The pre-redesign Android APK and iOS Runner are historical artifacts. No redesigned installable package or native device confirmation has been produced. |

## Changed-file inventory

| Path | Change |
| --- | --- |
| `apps/smart-cockpit/lib/main.dart` | Adaptive shell and screens, navigation and gain controls, parked setup and existing feature wiring. |
| `apps/smart-cockpit/lib/cockpit_design.dart` | Themes, sizing tokens, surfaces, rail, reusable icon and telemetry controls. |
| `apps/smart-cockpit/lib/cockpit_capabilities.dart` | Read-only presentation projection of actual JXL interface availability, freshness and existing grants. |
| `apps/smart-cockpit/test/layout_test.dart` | Responsive route, theme and status assertions with optional capture. |
| `apps/smart-cockpit/tool/capture.dart` | Uses the real Flutter product in the headless engine for raster captures and direct acceptance checks. |
| `tests/smart-cockpit/presentation_check.dart` | Standalone capability, authorization and stale-state checks. |
| `docs/automotive-ui.md`, `docs/ui-acceptance-gates.md` | Design, screen architecture, validation and gate status. |
| `docs/capability-matrix.md`, `docs/product-readiness.md`, `docs/decisions.md`, `docs/investigation-log.md` | Capability mapping, limitations, rationale and observations. |

## Artifact identification

- Prior Smart Cockpit Android APK SHA-256 is `4a4f04199c147654a7803dfb57e59eb1507bb518271ee6c422b94cee6650dc9a`. It reports `dev.jxl.smart_cockpit` version 0.2.0 and is not a redesign artifact.
- The existing simulator Runner identifies as `dev.jxl.smartCockpit`. Its prior launch on iPad Air was reported by the owner.
- The [redesign capture archive](../apps/smart-cockpit/build/smart-cockpit-v1-screenshots.zip) is actual headless output for nine screens, two themes and six viewport sizes. This archive is not an installable package.

## Open gates

App packaging, real iPad Air interaction, keyboard/focus, VoiceOver/TalkBack, actual companion pairing and reconnection, media adapters, OBD hardware, and authorized gain and restoration still need native runs. Use a parked vehicle for hardware work after approval. No change was made to the physical JXL.

## Split dashboard revision

The split dashboard supersedes the earlier nine-item navigation. Implementation and operating instructions are in [automotive UI](automotive-ui.md). Changes cover Flutter main.dart and split_dashboard.dart, the Android and iOS preference channel handlers and their bootstrap sources, layout tests, split_scenario.dart and the headless capture runner. Documentation updates cover architecture, capabilities, decisions, investigation history and these gates.

[Tablet editor](../apps/smart-cockpit/build/layout-captures/air-tablet-night-Editor.png) · [All 109 renders](../apps/smart-cockpit/build/split-dashboard-screens.zip). Local gesture and display checks passed. Full Android and iOS builds and physical device qualification remain open. To review on the previously configured iPad Air, boot it in Xcode Devices Hub and run the following from a Mac terminal with simulator access.

```sh
cd ~/jxl-smart-cockpit/apps/smart-cockpit
flutter run -d 5FBDA54E-F62E-492B-ADDB-84F435A6097A
```
