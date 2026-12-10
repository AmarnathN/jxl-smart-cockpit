# Hardware integration implementation plan

1. Preserve diagnostics 0.1 and 0.2, the companion proof, original APKs and the observation history. Inspect all acquired manifests and use the Phase 2 call chains and the XT Stub/stock client implementations as contract evidence.
2. Add an API 27 library with a typed operation registry, state snapshots and command qualification. Isolate Android Binder and stock broadcasts from controllers. Permit one request at a time and require a fresh session after timeout, protocol failure or Binder death.
3. Implement verified-protocol volume and mute, FM tuning and seek/preset navigation, Bluetooth state and media relay, stock source and EQ UI entry points, foreground Android media key observations, and passive reverse and power observations. Document absent external controls, unsupported method bodies and privileged boundaries. Preserve stock camera, steering and power handling.
4. Build twelve engineering views around the same connection and event state. Start every category disarmed. Use one-shot confirmation and conservative bounds for experiments. Separate middleware acceptance, vendor readback and the operator's physical observations.
5. Run host-side tests for contract and state logic, then compile, debug-sign and independently verify the API 27 package. Keep device deployment and runtime qualification at the owner approval gate.
6. Qualify audio operations independently on FM, Bluetooth, AUX and local media. Record callback, stock and audible observations per trial. Review unresolved limits before production development.

The diagnostic's app and debug signing identity remain the same. Companion proof and previous diagnostic artifacts remain available. Production remains stopped until the qualification criteria are met.
