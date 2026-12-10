# Smart Cockpit for iPad 4 — first device milestone

This native UIKit target is for the Wi-Fi A1458 on iOS 10. It uses Objective-C, system frameworks and Companion's v2 API. It implements manual enrollment, certificate-pinned state polling, and Keychain-backed reconnection at the saved private IPv4 address. The first acceptance target is one authenticated simulated state read on the actual iPad. The Flutter dashboard is a separate target.

## Build requirements

Use a Mac environment compatible with macOS Monterey 12 and Xcode 13.4.1. Download the Xcode archive from [Apple Developer Downloads](https://developer.apple.com/download/all/?q=Xcode%2013.4.1). Check [Apple's Xcode 13.4.1 requirements](https://developer.apple.com/documentation/xcode-release-notes/xcode-13_4_1-release-notes). Xcode 14 removed iOS 10 and armv7 build support. The source has been compiled and linked for arm64 with modern Xcode; a legacy compiler and device test are still required.

1. Put Xcode 13.4.1 in Applications on the compatible host and complete its first launch. Use the full Xcode app, including the iPhoneOS SDK.
2. On that host configure an Apple development team, a valid development signing identity with its private key, and a development profile covering your app ID and the A1458's UDID. Use Xcode's signing settings or your normal Apple development provisioning process. Keep the signing material on your Mac. A simulator, unsigned build or modern-device arm64 binary cannot qualify this target.
3. From this directory set the developer path to the actual installed Xcode, then run the build. Supply your own team and app identifier through environment variables.

~~~sh
export DEVELOPER_DIR="/Applications/Xcode-13.4.1.app/Contents/Developer"
xcodebuild -version
security find-identity -v -p codesigning
export DEVELOPMENT_TEAM="YOUR_TEAM_ID"
export LEGACY_BUNDLE_ID="YOUR_PROVISIONED_BUNDLE_ID"
./build-device.sh
~~~

The script builds without deploying and checks the armv7 slice, bundle minimum OS, embedded profile and code signature. The result is build/device/Build/Products/Debug-iphoneos/LegacyCockpit.app. These checks do not prove that the profile covers this particular iPad; verify installation separately after approval.

## Parked or bench qualification

Use a spare Companion in simulated-car mode on the same private network. Companion currently enrolls one controller. Use a separate instance for this test if your existing Companion already trusts the production phone. Keep the Companion IP stable during this milestone.

1. After installation approval, install the signed app on the A1458 using Xcode Devices and Simulators. Launch Smart Cockpit.
2. Generate a one-time code on Companion. Enter its private IPv4 address, SHA-256 fingerprint and code. Review the address and fingerprint on both screens and confirm pairing.
3. Expect **Simulated car**, the volume and reverse status. Relaunch the app; it should resume polling with its saved Keychain identity. Interrupt Wi-Fi and reconnect to the same address. Verify the app clears the old reading and recovers.
4. On an unpaired test installation, try an incorrect fingerprint. Authentication must fail and the Companion enrollment token must remain usable. Try an expired code and verify that state is inaccessible. Record actual outcomes without recording tokens.
5. If the app is terminated between server enrollment and saving the verified identity, recovery may require revoking the test pairing on Companion and starting again. Repeating the same enrollment within the running app reuses its candidate device key.

The client reads state every three seconds while active. Missing or stale live gain is shown as unknown. Legacy v1 does not implement hardware writes, QR scanning, most dashboard screens, address discovery or live reverse interpretation. Manual entries and transport/session secrets are not logged. A new trust relationship requires operator confirmation.
