# Parked hardware qualification

Owner approval is required before APK deployment and before new hardware-changing experiments. Use a comfortable listening level, then change one variable at a time. If an unexpected effect occurs, end the diagnostic session, restore via stock controls, and record the failure. Keep the voice, call, ignition and reverse stock paths under operator control.

## Evidence record for each trial

Record test ID, date, APK SHA-256, preconditions, selected source, initial stock and XT state, operator confirmation, exact command/argument, Binder result, timestamped callback values, stock display, audible or physical observation, Android and phone media indices, restored state, result (PASS / FAIL / BLOCKED / NOT TESTED) and local evidence reference. Report unavailable fields explicitly. Record a new row for each source and each operation. The installed 0.2 evidence stays in the investigation log.

| Test ID | Parked procedure and pass criterion | 0.3 |
| --- | --- | --- |
| C01 | Bind with normal UID, read descriptor and registration logs, disconnect and reconnect; read again. Check end-of-session cleanup. | In progress. Initial connection and reads worked per owner. Exact logs and reconnect pending. |
| C02 | Record genuine timeout or Binder death if observed. Confirm session closes, stale results do not reappear and manual reconnection starts a fresh read. Never kill the stock service. | NOT TESTED |
| A01-FM/BT/AUX/LOCAL | Read XT and Android media and compare with stock display on each source. Observe a manual stock step. | NOT TESTED |
| A02-FM/BT/AUX/LOCAL | From quiet baseline 2–7, perform one approved +1, verify exact callback and audible change, record both media indices, restore and verify. Run separate trial for −1. | NOT TESTED |
| A03-FM/BT/AUX/LOCAL | Mute once from a quiet known baseline, capture callback and silence, then restore. Separately test explicit unmute only from a known quiet level and restore original mute. | NOT TESTED |
| E01-FM/BT/AUX/LOCAL | Compare one stock EQ preset, then restore. Compare audible tone from an unchanged source track/station. | NOT TESTED |
| E02-FM/BT/AUX/LOCAL | If stock UI exposes controls, test a single adjustment in each selected band, bass, treble, loudness, balance and fader. Restore after each. | NOT TESTED |
| S01-FM/BT/AUX/LOCAL | Using console or stock launcher, select each source and confirm stock source indicator and sound, then restore original source. Note focus and interruptions. | NOT TESTED |
| F01 | With stock radio registered and quiet, note current station. Tune one known in-range alternate. Check displayed frequency and audio, then restore stock station. | NOT TESTED |
| F02 | Test seek up/down and next/previous separately. Check stock station and preset order, and restore after each. | NOT TESTED |
| F03 | Observe stock band, preset count and available RDS. If band switching is available in stock UI, exercise it and restore. | NOT TESTED |
| B01 | Pair/reconnect using stock Bluetooth. Compare connected and disconnected raw XT status against stock UI. Observe metadata and play-state broadcasts if delivered. | NOT TESTED |
| B02 | Trigger one XT toggle, next and previous independently. Verify each action on the phone and restore playback/track if needed. | NOT TESTED |
| B03 | Compare a one-step phone change with XT and JXL indices, then restore. Absolute-volume protocol remains unknown unless observed independently. | NOT TESTED |
| B04 | While music continues, observe a Maps test prompt, duck/pause and recovery. Check Bluetooth playback with ordinary Wi-Fi traffic, then check device reconnect and playback recovery. | NOT TESTED |
| K01 | Test wheel volume ±, next/prev, play/pause and mode if present. Observe phone, stock readings and console keys without forwarding. Exercise only stock-supported long presses. | NOT TESTED |
| R01 | In a separately agreed stationary and secured test, observe stock reverse display and gear transition alongside passive callbacks. Preserve original camera behavior. | NOT TESTED |
| P01 | Observe normal parked ACC off/on and wake behavior. Compare broadcasts and XT raw callback, then reconnect diagnostic and stock Bluetooth. No commands issued. | NOT TESTED |

If AUX, a button, or an operation cannot be observed, mark BLOCKED with the reason. If a vendor interface is unavailable, compare the stock behavior only and keep the programmatic capability unresolved.
