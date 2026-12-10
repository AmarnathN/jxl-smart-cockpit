#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
# Uses the selected developer directory, without changing the Mac's global Xcode.
version=$(xcodebuild -version | awk '/^Xcode / {print $2}')
if [[ "$version" != 13.4.1 ]]; then
    echo "Selected Xcode: $version. Use the documented Xcode 13.4.1 / Monterey build host." >&2
    exit 1
fi
: "${DEVELOPMENT_TEAM:?Set DEVELOPMENT_TEAM to your Apple development team ID}"
: "${LEGACY_BUNDLE_ID:?Set LEGACY_BUNDLE_ID to the app identifier you provisioned for this iPad}"
xcodebuild -project LegacyCockpit.xcodeproj -scheme LegacyCockpit -configuration Debug \
    -destination 'generic/platform=iOS' -sdk iphoneos -derivedDataPath build/device \
    DEVELOPMENT_TEAM="$DEVELOPMENT_TEAM" PRODUCT_BUNDLE_IDENTIFIER="$LEGACY_BUNDLE_ID" build
app=build/device/Build/Products/Debug-iphoneos/LegacyCockpit.app
binary="$app/LegacyCockpit"
xcrun lipo -verify_arch armv7 "$binary"
codesign --verify --strict "$app"
test -s "$app/embedded.mobileprovision"
min=$(/usr/libexec/PlistBuddy -c 'Print :MinimumOSVersion' "$app/Info.plist")
[[ "$min" == 10.0 ]]
echo "Verified signed armv7 build, minimum iOS $min: $PWD/$app"
