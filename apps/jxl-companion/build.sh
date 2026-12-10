#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"

variant="${1:-standard}"
case "$variant" in
  standard|developer) ;;
  *) echo "Usage: ./build.sh [standard|developer]" >&2; exit 2 ;;
esac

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

qrjar="$PWD/libs/zxing-core-3.5.3.jar"
echo "8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82  $qrjar" | shasum -a 256 -c -
stage="$(mktemp -d "$PWD/build/stage.XXXXXXXX")"
trap 'rm -rf "$stage"' EXIT
mkdir -p "$stage/classes" "$stage/dex"
manifest=AndroidManifest.xml
apk_name=jxl-companion-debug.apk
sums=SHA256SUMS
javac_flags=()
if [[ "$variant" == developer ]]; then
    manifest="$stage/AndroidManifest.xml"
    apk_name=jxl-companion-developer.apk
    sums=SHA256SUMS-developer
    javac_flags=(-g)
    python3 - "$manifest" <<'PYMANIFEST'
import sys
from xml.etree import ElementTree as ET
ns = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', ns)
tree = ET.parse('AndroidManifest.xml')
root = tree.getroot()
original = root.attrib['package']
root.set('package', original + '.developer')
app = root.find('application')
app.set('{%s}debuggable' % ns, 'true')
app.set('{%s}label' % ns, 'JXL Companion Dev')
for component in app:
    key = '{%s}name' % ns
    name = component.get(key, '')
    if name.startswith('.'):
        component.set(key, original + name)
tree.write(sys.argv[1], encoding='utf-8', xml_declaration=True)
PYMANIFEST
fi
mkdir -p "$stage/assets/web"
cp ../web-console/*.html ../web-console/*.js ../web-console/*.css ../web-console/*.svg "$stage/assets/web/"
"$tools/aapt2" link -A "$stage/assets" -I "$platform" --manifest "$manifest" -o "$stage/unsigned.apk"
"$jdk/bin/javac" ${javac_flags[@]+"${javac_flags[@]}"} --release 8 -classpath "$platform:$qrjar" -d "$stage/classes" src/dev/jxl/companion/*.java ../../libs/jxl-hardware/src/dev/jxl/hardware/*.java ../../libs/cockpit-protocol/java/dev/jxl/protocol/*.java
"$jdk/bin/jar" cf "$stage/classes.jar" -C "$stage/classes" .
"$tools/d8" --min-api 27 --lib "$platform" --output "$stage/dex" "$stage/classes.jar" "$qrjar"
(cd "$stage/dex" && zip -q "$stage/unsigned.apk" classes.dex)
"$tools/zipalign" -f 4 "$stage/unsigned.apk" "$stage/aligned.apk"
"$tools/apksigner" sign --ks "$keystore" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --min-sdk-version 27 \
  --out "$stage/$apk_name" "$stage/aligned.apk"
"$tools/apksigner" verify --min-sdk-version 27 --verbose "$stage/$apk_name"
"$tools/zipalign" -c 4 "$stage/$apk_name"
"$tools/aapt2" dump badging "$stage/$apk_name"
tree=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$stage/$apk_name")
expected_debug=false
expected_id=dev.jxl.companion
if [[ "$variant" == developer ]]; then
    expected_debug=true
    expected_id=dev.jxl.companion.developer
fi
if [[ "$tree" != *"A: package=\"$expected_id\""* || "$tree" != *":debuggable(0x0101000f)=$expected_debug"* ]]; then
    echo "Packaged application ID or debugger setting does not match the requested variant." >&2
    exit 1
fi
(cd "$stage" && shasum -a 256 "$apk_name" > "$sums")
mv "$stage/$apk_name" "$stage/$sums" build/
cat "build/$sums"
