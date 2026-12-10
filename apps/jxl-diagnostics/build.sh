#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"

sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
tools="$sdk/build-tools/${JXL_BUILD_TOOLS_VERSION:-35.0.0}"
platform="$sdk/platforms/android-27/android.jar"
jdk="${JAVA_HOME:-/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home}"
export JAVA_HOME="$jdk"
export PATH="$jdk/bin:$PATH"

if [[ ! -r "$platform" ]]; then
  printf 'Missing Android API 27 SDK platform: %s\n' "$platform" >&2
  exit 1
fi
for tool in aapt2 d8 zipalign apksigner; do
  if [[ ! -x "$tools/$tool" ]]; then
    printf 'Missing SDK Build-Tools executable: %s\n' "$tools/$tool" >&2
    exit 1
  fi
done
"$jdk/bin/javac" -version
mkdir -p build
keystore="$PWD/build/debug.keystore"
if [[ ! -f "$keystore" ]]; then
  "$jdk/bin/keytool" -genkeypair -keystore "$keystore" -storetype JKS \
    -storepass android -keypass android -alias androiddebugkey \
    -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA -keysize 2048 -validity 10000
fi

stage="$(mktemp -d "$PWD/build/stage.XXXXXXXX")"
trap 'rm -rf "$stage"' EXIT
mkdir -p "$stage/classes" "$stage/dex"
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml -o "$stage/unsigned.apk"
"$jdk/bin/javac" --release 8 -classpath "$platform" -d "$stage/classes" src/dev/jxl/diagnostics/*.java ../../libs/jxl-hardware/src/dev/jxl/hardware/*.java
"$jdk/bin/jar" cf "$stage/classes.jar" -C "$stage/classes" .
"$tools/d8" --min-api 27 --lib "$platform" --output "$stage/dex" "$stage/classes.jar"
(cd "$stage/dex" && zip -q "$stage/unsigned.apk" classes.dex)
"$tools/zipalign" -f 4 "$stage/unsigned.apk" "$stage/aligned.apk"
"$tools/apksigner" sign --ks "$keystore" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --min-sdk-version 27 \
  --out "$stage/jxl-diagnostics-debug.apk" "$stage/aligned.apk"
"$tools/apksigner" verify --min-sdk-version 27 --verbose "$stage/jxl-diagnostics-debug.apk"
"$tools/zipalign" -c 4 "$stage/jxl-diagnostics-debug.apk"
"$tools/aapt2" dump badging "$stage/jxl-diagnostics-debug.apk"
(cd "$stage" && shasum -a 256 jxl-diagnostics-debug.apk > SHA256SUMS)
mv "$stage/jxl-diagnostics-debug.apk" "$stage/SHA256SUMS" build/
cat build/SHA256SUMS
