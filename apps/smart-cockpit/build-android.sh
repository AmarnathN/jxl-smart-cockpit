#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
flutter build apk --debug
apk=build/app/outputs/flutter-apk/app-debug.apk
tools="${ANDROID_HOME:-$HOME/Library/Android/sdk}/build-tools/${JXL_BUILD_TOOLS_VERSION:-35.0.0}"
manifest=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
if [[ "$manifest" == *NOTIFICATION_LISTENER* || "$manifest" == *NotificationListenerService* || "$manifest" == *MusicAccessService* ]]; then
  echo "Unexpected notification listener in built APK" >&2
  exit 1
fi
for package in com.spotify.music com.jio.media.jiobeats; do
  [[ "$manifest" == *"$package"* ]] || { echo "Missing music app query for $package" >&2; exit 1; }
done
"$tools/apksigner" verify --verbose "$apk"
verified=build/app/outputs/flutter-apk/smart-cockpit-music.apk
cp "$apk" "$verified"
shasum -a 256 "$verified"
