# Paired cockpit controls

Smart Cockpit 0.4 renders controls from Companion 0.8 on its normal Sound, Media, FM and Vehicle screens. Volume and mute are also available from the persistent audio bar. The controller can exercise the product protocol with a spare Android device running Companion. The head unit is unnecessary for this workflow.

## Start a simulated car

1. Connect both devices to the same private LAN with client-to-client connectivity. On the Companion device open setup. If its service is already running, stop it before changing the backend.
2. Select the LAN interface, enable **Use simulated car for paired Smart Cockpit**, and start the private companion. Its setup status should say **Simulated car active**. Simulation skips XT binding and stock broadcast observation.
3. Use the existing pairing if already trusted. For a new installation generate the QR enrollment code and scan it under Smart Cockpit **Settings → Connection**. Existing certificate trust is never silently replaced. For testing away from a paired car, use a separate controller installation or profile to preserve its trust.
4. Open Sound. Select Voice, change a band, and confirm Custom appears. Move the zone to Rear right and check both axes. Save the sound profile, reset to neutral, then restore. In FM tune a frequency, save P1, seek and recall P1. Slot values and explicitly saved sound settings survive service restarts. Other simulated controls start from their fixture defaults.
5. Under Media, change source, playback and track. Vehicle contains simulated steering, power and reverse inputs. The adjacent OBD dashboard continues to require independent adapter data. Simulated audio and reverse controls produce no speaker output or camera video.
6. Stop the service and clear the simulated-car selection before starting a live JXL session. No simulated setting is replayed to hardware.

## Product protocol

GET `/v2/state` optionally includes `cockpitControls` with schema, backend mode, monotonic revision within the service instance, field descriptors and readback. Each descriptor includes a product ID, group, display label, inclusive bounds, choices and current value. Numeric positions use the units advertised by the selected backend. The initial simulation is deliberately independent of the TW chipset. Old Companions continue to use their existing screens and routes.

POST `/v2/controls/{mode}/{revision}/{id}/{integer}` uses the existing pinned TLS session, bearer, increasing command sequence, and rate limit. The simulated driver validates bounds, state and revision before changing its model. Success returns the next revision and a complete state readback. A stale edit returns HTTP 409. Invalid controls return 400. Storage failure returns 503. Network errors require fresh readback. The controller never retries a write automatically.

Only the simulated mode implements this new route today. Live Companion continues to enforce its established hardware scopes. A future live driver must advertise only verified units and implemented capabilities, restrict writes server-side, supply hardware-derived freshness and readback, and reject stale revisions. Smart Cockpit requires explicit qualified write capability for each live field. Physical safety inputs such as reverse and ignition must remain observation-only in a live driver. The simulated range, seat positions, station list and EQ preset numbers cannot be used as TW wire values.

## Qualification still open

Two-device TLS pairing, actual network interruptions and native app installation require device integration. Physical EQ, zones, source control, radio readback, Bluetooth routing, camera access, and ignition behavior remain subject to their existing hardware evidence and qualification gates.
