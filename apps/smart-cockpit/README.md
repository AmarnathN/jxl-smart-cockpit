# Smart Cockpit

Flutter Android/iOS product client. Source is in `lib/`. Native Kotlin and Swift sources are applied by `bootstrap.sh` to toolchain-generated runners. The dashboard uses the paired JXL state with large controls and dark/light themes. Android opens JioSaavn and Spotify directly. Spotify App Remote is optional. On iOS the adapter is limited to Apple Music. Navigation opens a Google Maps URL through the OS.

## Build

Install Flutter and platform SDKs. On macOS install full Xcode and an iOS simulator runtime. The bootstrap expects an up-to-date Flutter template with Swift implicit-engine registration. Android uses the compile SDK requested by the generated Flutter template rather than the JXL's API 27 SDK.

```sh
cd apps/smart-cockpit
flutter doctor -v
./bootstrap.sh
flutter analyze
flutter test
flutter build apk --debug
flutter build ios --simulator --debug
```

The usual outputs are `build/app/outputs/flutter-apk/app-debug.apk` and `build/ios/iphonesimulator/Runner.app`. Simulator builds cannot be installed on a physical iPhone or iPad. Physical iOS builds require signing and provisioning for Runner in Xcode. After owner approval, install the Android APK with the stock installer or run the signed iOS build from Xcode on a selected device.

## First parked integration after owner approval

1. Use the matching Companion 0.5 and sequenced v2 controller. During initial parked provisioning, put both devices on the private network, select a stable private JXL IPv4 and start Companion. Enter the address, exact certificate fingerprint and one-time enrollment code in **Settings → Connection**. Grant local networking on iOS when prompted.
2. Pair Bluetooth during provisioning. On Android, choose JioSaavn or Spotify in the media pane. iOS supports Apple Music access. Subsequent routing and reconnect must pass without using a stock screen.
3. Verify authenticated state and fresh callbacks on Smart Cockpit. Run the [zero-touch qualification suite](../../tests/zero-touch.md) after approval. Release policy currently admits status reads only. Source selection, amplifier writes, FM presets and EQ are incomplete.
4. For administrative replacement or loss, stop Companion and revoke saved pairing on JXL. Restart and provision the replacement device. Older protocol v1 clients require a coordinated upgrade. A changed certificate must be physically reverified. After loss of a known address, the native adapter can resolve the paired service on the same LAN. The full pinned identity is still required. Optional parked qualification is documented in [Phase 6](../../docs/phase-6-headless.md).

### Managed-workspace verification

Flutter 3.50.1 resolved packages offline. In the regular Mac Terminal run Android SDK Manager to install Platform 36 and Build-Tools 36.0.0, complete any Xcode first-launch prompts, and let Gradle fetch its wrapper and dependencies.

```sh
sdkmanager "platforms;android-36" "build-tools;36.0.0"
cd /Users/vayu/jxl-smart-cockpit/apps/smart-cockpit
./bootstrap.sh
flutter analyze
flutter test --dart-define=CAPTURE_LAYOUTS=true
flutter build apk --debug
flutter build ios --simulator --debug
shasum -a 256 build/app/outputs/flutter-apk/app-debug.apk
```

The layout suite renders the Flutter Home at phone landscape, phone portrait and tablet landscape sizes and checks Pairing navigation. With the flag above it writes actual Flutter widget captures to `build/layout-captures`. Simulator screenshots are a separate check. Use the Simulator UI or `xcrun simctl io booted screenshot <output.png>` when a simulator is running. On a physical iPhone or iPad use the appropriate Apple development team and provisioning profile in Runner's Xcode Signing & Capabilities, enable Developer Mode if prompted, then build and run via Xcode after owner approval. Grant Local Network when the app asks.

## Android music build

Run `./build-android.sh` from this directory for the two music shortcuts. It verifies the packaged manifest, APK signature and checksum. The output is `build/app/outputs/flutter-apk/smart-cockpit-music.apk`.

For optional Spotify metadata, artwork and playback controls, register an Android application in the Spotify developer dashboard using package `dev.jxl.smart_cockpit`, the SHA-1 fingerprint of the actual Android signing certificate, and redirect URI `dev.jxl.smartcockpit://spotify-callback`. Use the public client ID only. Install Spotify and sign in on the phone.

```bash
cd ~/jxl-smart-cockpit/apps/smart-cockpit
mkdir -p android/app/libs
curl -fL https://raw.githubusercontent.com/spotify/android-sdk/master/app-remote-lib/spotify-app-remote-release-0.8.0.aar -o android/app/libs/spotify-app-remote.aar
SPOTIFY_CLIENT_ID=YOUR_REGISTERED_CLIENT_ID ./build-android.sh
```

While parked, open Settings → Connect Spotify and authorize the app. Playback stays in Spotify. The dashboard reads Spotify player state and exposes available transport controls. Selecting JioSaavn stops Spotify state retrieval. Select Spotify again to resume the integration. For a physical check, play a track in each app, check the Bluetooth speaker output and compare steering-wheel next/previous against the active phone player.

Version 0.4 supports the [paired Companion control contract](../../docs/paired-cockpit-controls.md), including the Sound, FM, Media and Vehicle workflows away from the head unit.
