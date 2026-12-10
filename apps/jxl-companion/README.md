# JXL Companion 0.5

API 27 foreground service for the zero-touch JXL backend. During initial provisioning select the private hotspot IPv4 and start Companion. Smart Cockpit uses the displayed pin and one-time enrollment code. A single trusted controller can renew sessions without further JXL input. Select the private network interface during provisioning. A stable lease is useful on hotspots that suppress discovery. For approved qualification builds the optional parked capability enables the tablet engineering path. See [Phase 6](../../docs/phase-6-headless.md). See the [current capability and release gate](../../docs/zero-touch.md).

## Local build

```sh
JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./apps/jxl-companion/build.sh
(cd apps/jxl-companion/build && shasum -a 256 -c SHA256SUMS)
```

## Manual transfer and installation after owner approval

From the Mac terminal on the private hotspot, set JXL_SSH_TARGET to the known Termux username and current JXL IPv4 in user@address form. This transfer refuses to overwrite an existing remote APK.

```sh
cd /Users/vayu/jxl-smart-cockpit/apps/jxl-companion/build &&
shasum -a 256 -c SHA256SUMS &&
ssh -o StrictHostKeyChecking=yes -p 8022 "$JXL_SSH_TARGET" '
  set -eC
  cat > /sdcard/Download/jxl-companion-0.5.apk
  /system/bin/sha256sum /sdcard/Download/jxl-companion-0.5.apk
' < jxl-companion-debug.apk
```

Match the remote SHA-256 with the local file. On the head unit, open **Downloads → jxl-companion-0.5.apk → Install or Update → Done** using the stock package installer. The companion has a separate package from Diagnostics. After parked runtime approval use [Smart Cockpit pairing and test steps](../smart-cockpit/README.md#first-parked-integration-after-owner-approval). Keep the port local to the hotspot. Do not set router forwarding.

**Stop companion** closes the listener and retains pairing. To invalidate a saved token, stop the service, choose **Revoke saved pairing**, then restart to generate a new token.

### QR enrollment in Companion 0.6

While parked, start the private Companion and tap **Generate / regenerate pairing code (parked)**. On the same private network, open **Settings → Connection → Scan QR Code** on the controller. Review the address and certificate, then tap **Continue**. Manual entry uses the same displayed code. Each code is valid for five minutes and generation replaces the previous one immediately. Set both device clocks accurately for the displayed expiry. Securely saved pairing reconnects using the existing protocol. For an intentional controller replacement, forget the old controller pairing and revoke trust on Companion before enrolling again.

## Offline sound studio (0.7)

Open Companion → **Offline sound studio** → **Open studio**. The editor runs without a hotspot, running Companion service, pairing or XT Binder connection. Choose Flat, Voice, Warm or Bright, or edit five bands for a custom curve. Bass, treble, loudness, stereo balance and front/rear fade are independent settings. Seat shortcuts reposition the two zone axes together. Save keeps one reference profile on this installation. Restore discards draft edits and reloads that reference. Reset changes the draft only.

The displayed frequencies, ranges and seat positions belong to the simulation. The editor does not produce audio. Its private preferences are separate from pairing and startup. The network API cannot submit a studio profile. No saved profile is replayed on boot, pairing or XT connection.

### When the JXL is available

1. While parked, identify the stock EQ variant and record the source, original preset, displayed band labels and zone position before making changes.
2. Trace the installed variant’s preset, band and zone readback to a supported interface accessible to an ordinary app. Check permissions, units and axis direction for each feature.
3. Compare read-only observations against the stock UI. Record missing readback explicitly.
4. After separate approval, qualify one bounded adjustment and restore its observed baseline on each applicable source. Record callbacks, stock UI and physical observation independently. Keep unqualified features out of routine remote scopes.

For remote simulation in the production Smart Cockpit screens, use **Use simulated car for paired Smart Cockpit** at service startup. See [paired cockpit controls](../../docs/paired-cockpit-controls.md).

## Companion 0.9 operator and developer builds

Overview shows service readiness and separates network setup from pairing. On wide displays status and configuration sit side by side. Use Refresh addresses after joining a hotspot. Pairing shows the enrollment QR, local certificate fingerprint and manual fallback. Diagnostics shows listener availability, pairing, recent authenticated controller activity, Binder state, callback age and failure counts. Its copy action contains only predefined status fields and a bounded, in-memory timeline. Repeated event categories are grouped; their age is measured from the first occurrence in that group. No network endpoint, certificate fingerprint, enrollment code, device key, raw command or vendor payload enters the copied report.

Run `./build.sh` for the normal API 27 application. Its historical output filename is `build/jxl-companion-debug.apk`; the manifest disables debugger attachment. Run `./build.sh developer` for `build/jxl-companion-developer.apk`. The developer variant includes Java debug information, has its own package, credentials and preferences, and initially selects simulation. Both variants verify the packaged application ID and debugger flag.

For a bench debugging session, use a separate authorized Android device or emulator with the developer APK and an authorized ADB connection. In Android Studio use **Profile or Debug APK**, open the developer APK, add the Companion and hardware-library Java source directories, and attach the Java debugger to **dev.jxl.companion.developer**. Breakpoints in `CompanionService.request` can inspect authenticated command admission; pausing there can cause the client to time out. Keep only one Companion service listening on the same address and port. A separate test controller preserves the production controller’s certificate trust. Debugger access is unnecessary for the on-device health report.

For manual enrollment on the same Android device, open **Pairing** and use **Copy private IP**, **Copy SHA-256 fingerprint**, and **Copy one-time code**. Switch to Smart Cockpit and paste each value into its matching field before copying the next one. Replacing or consuming the code, listener replacement, and expiry disable copying the old code. The clipboard entries carry Android's sensitive-content flag; presentation depends on the Android version.

For local iPad Safari access, see [browser provisioning and qualification](../../docs/browser-companion.md).
