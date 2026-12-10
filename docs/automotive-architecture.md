# Automotive architecture

TW uses a shared vendor framework and several independent clients. The acquired APKs refer to `android.tw.john.TWUtil`, but contain no implementation of that class. Each client opens its own subscription and writes through the framework. `com.tw.service` coordinates stock behavior. `com.tw.service.xt` exposes a narrower AIDL facade. `com.tw.core` runs lifecycle, tracking and reporting functions and separately reads hardware information.

| Package | Evidence and role |
| --- | --- |
| com.tw.service | `TWService.java:303,421–519` shows its null bind, initialization and vendor subscription. `HandlerC0011l.java:195,1216–1247,1628–1651,1776–1790` dispatches key, volume, source and reverse behavior. `A.java:22–229` handles lifecycle events. |
| com.tw.service.xt | `CommandService.java:55–68,80–152,290–329` returns its Binder, opens TWUtil, manages callback lists and dispatches volume. `TWTW.java:25–35` shows open/start. |
| com.tw.core | `MainService.java:51–128,144–152` starts managers and binds the daemon. `messenger/server/MessengerService.java:19–20` hands out a Messenger and `messenger/a.java:25–32` dispatches by message ID. `utils/C0045s.java:24–48` obtains MCU version through a vendor callback. No examined Core route joins the volume call chain. |
| com.tw.eq | `EQActivity.java:20–46` chooses the Normal, PT2313 or Rohm UI. `g/d.java:3–22` directly opens TWUtil. `EQService.java:20–31` returns no Binder and requests state. |
| com.tw.keypad | `SteeringWheelActivity.java:149–181,227–270,312–318` configures learning through `b/e.java` and listens for responses. The key-learning UI and operational key dispatcher are separate. |
| com.tw.radio | `RadioActivity.java:162–211,576–703,843–845` opens TW events, supplies the XT callback implementation and uses FM JNI. `FmNative.java:51–82` locates the JNI boundary. |

Paths in this document resolve within the named APK's `sources` tree under `research/decompiled/jadx-nud33il2/`. The [call chains](../research/findings/capability-call-chains.md) give method-level evidence.

```mermaid
flowchart LR
  C[XT clients] -->|AIDL bind| X[XT CommandService]
  X -->|registered AIDL callbacks| R[RadioActivity]
  X -->|registered AIDL callbacks| B[Bluetooth and media apps]
  X <-->|vendor messages| T[TWUtil framework]
  S[TWService] <-->|vendor messages| T
  E[EQ and key learning] <-->|vendor messages| T
  W[TWCore hardware reporting] --> T
  S -->|stock activity launch| V[ReverseActivity]
  V --> T
  R --> T
  R --> F[FmNative / fmjni]
  T -.-> U[Unresolved native transport and hardware]
  F -.-> H[Unresolved FM driver and audio routing]
```

The package archive scan found no packaged `.so` files in these acquired builds. Radio explicitly loads `fmjni` and also uses the vendor `AudioManagerEx`. The framework implementation, loaded library location, device ACLs, SELinux domains and HAL are absent from the evidence. The Java paths do not establish whether the live transport uses a Unix socket, serial device, Binder service or another driver. Vendor sysfs references in the power path are evidence of coordination with device-specific code, not proof of the transport.
