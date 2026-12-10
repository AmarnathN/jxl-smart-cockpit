# Shared JXL hardware library

The API 27 Java library lives in [libs/jxl-hardware](../libs/jxl-hardware). The engineering console uses typed operations and platform adapters. A future companion can use the same API without depending on the diagnostic Activity.

| Layer | Responsibility |
| --- | --- |
| CapabilityRegistry and Operations | Describe available categories and constrain the console to typed operations. The registry describes evidence, rather than probing hardware through writes. |
| HardwareSession | Explicit Android service binding, descriptor verification, general callback registration, serialized IPC on a worker thread, deadline and death handling, manual reconnection through a fresh session. Listener delivery is on the main thread. |
| XtWire and callback | Exact parcel descriptor and fields, transaction codes, raw event decoding, and reply exception handling. |
| HardwareState and VolumePair | Immutable volume/mute snapshot with elapsed monotonic timestamp. The observer sees freshness independently of Binder state and absent values stay unknown. |
| RequestGate, VolumeTrial and CallbackWait | One request in flight per session, one-shot operator authorization, bounded target from a fresh matching baseline, deadlines, and post-command readback before allowing a restore. |
| StockPlatform | Public STREAM_MUSIC observation, exact stock activity launches, and untrusted Bluetooth/ACC/power event observation. |
| EngineeringActivity | Shared connection and log across twelve views, explicit action confirmations, preserved volume diagnostic entry point, and manual qualification evidence. |

Volume and mute requests perform preflight and compare readback. Tune, seek and playback relays report Binder acceptance only. Their stock handlers do not provide a correlated acknowledgement. Reverse, sleep, Bluetooth metadata and Android keys are observations only. An in-flight synchronous Binder call can outlive the UI deadline. A late reply is ignored, and operator inspection of stock state is required before reconnecting. The XT wire has no request IDs, so callback attribution is best effort. Closing a session clears its state and prevents further requests. Do not deliberately kill the stock service to test reconnection.

The console calls stock EQ and source activities only after confirmation. Those activities may change sources. Returning to the console requires reconnecting. No commands are sent for camera or power, no stock broadcasts are emitted, and no steering input is reinjected.
