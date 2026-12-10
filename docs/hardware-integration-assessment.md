# Hardware integration assessment

**Production decision — NO-GO pending qualification.** The engineering build is ready for approved installation and parked observation. The owner reported successful initial launch, XT connection and reads in 0.3. Exact readings and manual reconnect are pending. New hardware-changing adapters remain unqualified.

| Area | Evidence and disposition |
| --- | --- |
| XT volume | Prior ordinary-app binding and callbacks confirmed. XT tracked stock 10 → 12 → 7. JXL STREAM_MUSIC stayed 14/15 during the first adjustment. A guarded FM write audibly increased sound and restore returned original loudness. Exact post-write callback values are missing. 0.3 must be qualified on each route. |
| Mute | Explicit vendor setter wired with matching pre/post readback. Transition, audible silence and restore untested. |
| EQ and DSP | Stock variant launcher and manual test coverage available. No verified ordinary-app external DSP controls, preset data, or band readback. |
| Sources and FM | Stock activity launches and conditional FM relay are implemented. Frequency readback, direct band switching, preset management, general source change and native equivalents remain unavailable through the console. |
| Bluetooth and steering | Stock playback, coexistence with XT reads, stock wheel volume, Next and Previous verified on the phone. Programmatic Bluetooth media commands and independent diagnostic gain during Bluetooth are unqualified. Metadata and state broadcasts are passive hints. |
| Reverse and power | Raw passive observations only. Keep stock camera and power logic. No external camera experience established. |
| Support artifacts | Source, old APKs, architecture, full XT command/general callback contract inventory, host tests and parked qualification suite are preserved locally. |

Bluetooth remains provisional for music. Qualification must establish Bluetooth gain and focus/reconnection behavior, or document an alternate route. Test AUX when installed and accessible, and preserve FM and local media as separate fixtures. The console is not a production release.
