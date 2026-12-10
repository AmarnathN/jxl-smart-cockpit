#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
command -v flutter >/dev/null || { echo 'Install Flutter and put flutter on PATH.' >&2; exit 1; }

if [[ ! -d android || ! -d ios ]]; then
  stage="$(mktemp -d)"
  trap 'rm -rf "$stage"' EXIT
  flutter create --platforms=android,ios --org dev.jxl --project-name smart_cockpit --no-pub "$stage/runner"
  for target in android ios; do
    if [[ ! -d "$target" ]]; then cp -R "$stage/runner/$target" "./$target"; fi
  done
fi
cp platform/android/MainActivity.kt android/app/src/main/kotlin/dev/jxl/smart_cockpit/MainActivity.kt
cp platform/ios/AppDelegate.swift ios/Runner/AppDelegate.swift
python3 - <<'PY'
from pathlib import Path
import plistlib
manifest = Path('android/app/src/main/AndroidManifest.xml')
source = manifest.read_text()
permissions = '<uses-permission android:name="android.permission.INTERNET" />'
if permissions not in source:
    source = source.replace('<application', permissions + '\n    <application', 1)
for package in ['com.spotify.music', 'com.jio.media.jiobeats']:
    if f'android:name="{package}"' not in source:
        source = source.replace('<queries>', '<queries>\n        <package android:name="' + package + '" />', 1)
if 'android:allowBackup=' not in source:
    source = source.replace('<application', '<application android:allowBackup="false"', 1)
manifest.write_text(source.replace('android:label="smart_cockpit"', 'android:label="Smart Cockpit"'))
info = Path('ios/Runner/Info.plist')
data = plistlib.loads(info.read_bytes())
data['CFBundleDisplayName'] = 'Smart Cockpit'
data['NSCameraUsageDescription'] = 'Scan the pairing code displayed on your JXL Companion.'
data['NSBonjourServices'] = ['_jxl-cockpit._tcp']
data['NSLocalNetworkUsageDescription'] = 'Connect to the paired JXL companion or your local OBD adapter.'
data['NSAppleMusicUsageDescription'] = 'Show and control the Apple Music session in Smart Cockpit.'
info.write_bytes(plistlib.dumps(data))
PY
flutter pub get "$@"
