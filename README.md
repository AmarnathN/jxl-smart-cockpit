# JXL Smart Cockpit

The [permanent zero-touch product requirement](docs/zero-touch.md) governs release. The [ignition and recovery qualification gate](tests/zero-touch.md) currently fails.

A tablet-first infotainment project for the 2013 Honda Amaze. The existing JXL stereo remains the candidate hardware backend for stock vehicle integration.

Phase 1 acquisition is complete. Phase 2 findings are recorded in the automotive architecture, security model and capability matrix. See the [device profile](docs/device-profile.md), [investigation log](docs/investigation-log.md), [architecture](docs/architecture.md), [capability matrix](docs/capability-matrix.md), [decisions](docs/decisions.md) and [roadmap](docs/roadmap.md).

## Acquire APKs on the Mac

Run while parked, with the Mac and head unit on the private hotspot. Supply the current Termux SSH destination in your Mac terminal.

```sh
printf 'Termux SSH destination (user@host): '
read -r JXL_SSH_TARGET
python3 tools/acquire.py --target "$JXL_SSH_TARGET" --port 8022
```

SSH uses the Mac's existing trusted host key and supports a password prompt in an interactive terminal. For a changed IP, verify the host key through your trusted device access before accepting it for the new address. An approved SSH key or an existing SSH config alias can also be used. Keep aliases, credentials and endpoint details outside the repo. The helper attempts an OpenSSH control socket to reuse authentication and falls back to individual SSH sessions if multiplexing is unavailable.

Originals land in `research/apks/`, the acquisition report and command errors in `research/logs/`. For APKs without root-level DEX entries, sibling optimized files are inventoried, and readable artifacts are captured with hashes. Existing originals are checked and preserved on repeat runs.

```sh
python3 tools/decompile.py
```

JADX writes to a fresh output directory for each run and records per-APK diagnostics. Decoded manifests are collected under `research/manifests/`. Treat output from runs with errors as partial. All research output directories are Git-ignored apart from their placeholders.
