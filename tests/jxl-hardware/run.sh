#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
jdk="${JAVA_HOME:-$(/usr/libexec/java_home -v 17)}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
lib=libs/jxl-hardware/src/dev/jxl/hardware
"$jdk/bin/javac" --release 8 -d "$out" "$lib"/{Operations,HardwareState,VolumeTrial,VolumePair,XtWire,RequestGate,CallbackWait}.java tests/jxl-hardware/HardwareChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.hardware.HardwareChecks
"$jdk/bin/javac" --release 8 -d "$out" libs/cockpit-protocol/java/dev/jxl/protocol/LocalHttp.java tests/jxl-hardware/ProtocolChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.protocol.ProtocolChecks
"$jdk/bin/javac" --release 8 -cp "$out" -d "$out" apps/jxl-companion/src/dev/jxl/companion/{TrustedSession,TrustProtocol,TrialRequest}.java tests/jxl-hardware/SessionChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.companion.SessionChecks
qrjar=apps/jxl-companion/libs/zxing-core-3.5.3.jar
"$jdk/bin/javac" --release 8 -cp "$qrjar" -d "$out" apps/jxl-companion/src/dev/jxl/companion/EnrollmentQr.java tests/jxl-hardware/EnrollmentQrChecks.java
"$jdk/bin/java" -ea -cp "$qrjar:$out" dev.jxl.companion.EnrollmentQrChecks
"$jdk/bin/javac" --release 8 -d "$out" apps/jxl-companion/src/dev/jxl/companion/OfflineSoundProfile.java tests/jxl-hardware/OfflineSoundChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.companion.OfflineSoundChecks
"$jdk/bin/javac" --release 8 -cp "$out" -d "$out" apps/jxl-companion/src/dev/jxl/companion/CockpitControls.java tests/jxl-hardware/CockpitControlChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.companion.CockpitControlChecks
"$jdk/bin/javac" --release 8 -d "$out" apps/jxl-companion/src/dev/jxl/companion/{ServiceHealth,ServiceTrace}.java tests/jxl-hardware/HealthChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.companion.HealthChecks
"$jdk/bin/keytool" -genkeypair -alias listener -dname 'CN=Test Listener' -keyalg EC -groupname secp256r1 \
    -storetype PKCS12 -keystore "$out/tls.p12" -storepass test-only >/dev/null
"$jdk/bin/javac" --release 8 -d "$out" apps/jxl-companion/src/dev/jxl/companion/ServerIdentityKeyManager.java tests/jxl-hardware/TlsKeyChecks.java
"$jdk/bin/java" -ea -cp "$out" dev.jxl.companion.TlsKeyChecks "$out/tls.p12"
"$jdk/bin/javac" --release 8 -cp "$qrjar:$out" -d "$out" apps/jxl-companion/src/dev/jxl/companion/BrowserDashboard.java tests/jxl-hardware/BrowserDashboardChecks.java
"$jdk/bin/java" -ea -cp "$qrjar:$out" dev.jxl.companion.BrowserDashboardChecks
