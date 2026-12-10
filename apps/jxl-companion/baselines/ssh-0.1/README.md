# JXL Companion 0.1

Android 8.1 proof of concept. The Mac client connects through the existing Termux SSH service. The companion listens only on JXL loopback and requires a randomly generated session token. Leaving the activity ends the session and invalidates the token. Bluetooth music remains on the stock JXL route.

## Build

From the repository root:

```sh
JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./apps/jxl-companion/build.sh
(cd apps/jxl-companion/build && shasum -a 256 -c SHA256SUMS)
```

The build uses SDK Platform 27 and Build-Tools 35.0.0. It compiles against the verified diagnostic XT protocol source. Companion has its own package ID and debug key, so it installs alongside Diagnostics.

## First parked device test after approval

Verify the checksum locally. Transfer the APK over the existing SSH connection, using the current JXL IP and strict host verification.

```sh
cd /Users/vayu/jxl-smart-cockpit/apps/jxl-companion/build
shasum -a 256 -c SHA256SUMS &&
ssh -o StrictHostKeyChecking=yes -p 8022 "${JXL_SSH_TARGET:?Set JXL_SSH_TARGET to the Termux user and private IP}" '
  set -eC
  cat > /sdcard/Download/jxl-companion-debug.apk
  /system/bin/sha256sum /sdcard/Download/jxl-companion-debug.apk
' < jxl-companion-debug.apk
```

Compare the remote hash to the local `SHA256SUMS`. Use the stock JXL file manager to open **Downloads → jxl-companion-debug.apk → Install → Done**. Open JXL Companion and tap **Start local session**. Leave the activity in the foreground.

From a Mac terminal, start the tunnel and leave it open. The local and remote listeners are both loopback-only.

```sh
ssh -N -o StrictHostKeyChecking=yes -o ExitOnForwardFailure=yes \
  -L 127.0.0.1:8765:127.0.0.1:8765 -p 8022 "${JXL_SSH_TARGET:?Set JXL_SSH_TARGET to the Termux user and private IP}"
```

From a second Terminal window:

```sh
cd /Users/vayu/jxl-smart-cockpit
python3 apps/jxl-companion/client.py read
```

Enter the token shown by JXL Companion directly at the prompt. The response gives XT level, mute status and JXL Android media index. For an approved write trial, keep the source playing quietly, record an unmuted read at 2–7, and confirm the matching stock level on the JXL. Tap **Allow one volume step and restore**. Run the same client with `up` or `down` once, confirm the audible response, then run `restore` once. Compare the readings and audible restoration. If anything is unexpected or the reply is lost, stop and check and restore volume using stock controls.

The tested XT protocol has no callback request IDs. The companion serializes requests, checks the expected next state and never retries writes. Command acceptance and readback do not establish an audible response. The SSH forwarding feature and live companion control still require a parked test on the JXL.
