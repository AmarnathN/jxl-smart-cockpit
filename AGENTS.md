# JXL Smart Cockpit

- Permanent release constraint: after initial installation, provisioning and pairing, Smart Cockpit is the sole everyday interface. Every essential feature and ordinary recovery must work with zero JXL touches. Stock screen launches and recurring JXL approvals fail the gate. Preserve automatic stock safety functions. Enforce pinned trusted sessions, qualified scopes, validation, rate limits and revocation. See docs/zero-touch.md and tests/zero-touch.md.

- The cross-platform product is the active phase. Build native Java JXL Companion and Flutter Smart Cockpit with Kotlin and Swift adapters. Preserve Diagnostics as an engineering artifact. Device deployment and new hardware-changing tests require approval.
- Keep confirmed observations, hypotheses and unknowns distinct. Log milestones, evidence, errors and blockers.
- Run vehicle experiments only while parked. Obtain explicit approval before any head-unit state change, including adding an SSH key.
- Use read-only Termux SSH for acquisition. Termux has application permissions. Preserve strict SSH host verification and keep credentials, endpoint details and device-specific secrets out of Git.
- Preserve original APKs and optimized binaries locally. Keep proprietary binaries, decompiled output, raw manifests and logs out of Git.
- Do not root, flash firmware, modify MCU firmware, change system properties or factory settings, disable SELinux or Android security mechanisms, or issue undocumented MCU or CAN commands.
- Preserve stock steering controls, reverse camera and audio. Keep OBD-II separate from proprietary JXL control.
