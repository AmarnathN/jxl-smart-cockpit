# JXL Diagnostics engineering console

Version 0.3 is an ordinary Android 8.1 update to the installed Diagnostics app. Use the section selector to reach the twelve console views. **Overview** handles XT sessions and opens the preserved volume diagnostic. Operation screens show available actions, raw observations, results and failures. For FM and Bluetooth, Binder acceptance requires a separate stock UI and listening check.

Build and verify on the Mac:

```sh
cd /Users/vayu/jxl-smart-cockpit
tests/jxl-hardware/run.sh
JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./apps/jxl-diagnostics/build.sh
(cd apps/jxl-diagnostics/build && shasum -a 256 -c SHA256SUMS)
```

Use the existing debug keystore for an in-place update. Original source baselines are in `baselines/` and their APKs and checksum files in `build/baselines/`.

## Manual update after owner approval

While parked and using the hotspot, run from Mac Terminal. Substitute the current JXL IP as needed, keeping strict host-key checks enabled.

```sh
cd /Users/vayu/jxl-smart-cockpit/apps/jxl-diagnostics/build &&
shasum -a 256 -c SHA256SUMS &&
ssh -o StrictHostKeyChecking=yes -p 8022 "${JXL_SSH_TARGET:?Set JXL_SSH_TARGET to the Termux user and private IP}" '
  set -eC
  cat > /sdcard/Download/jxl-diagnostics-0.3.apk
  /system/bin/sha256sum /sdcard/Download/jxl-diagnostics-0.3.apk
' < jxl-diagnostics-debug.apk
```

Compare the remote digest to the local checksum. In the JXL stock file manager open **Downloads → jxl-diagnostics-0.3.apk → Update or Install → Done**. Keep the prior app installed so the package installer updates it in place. Use [hardware qualification](../../tests/hardware-qualification.md) only after runtime approval.

The console adds no requested permissions. Commit only source and documentation. Build files and debug keys remain local.
