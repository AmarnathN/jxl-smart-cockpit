import '../../apps/smart-cockpit/lib/cockpit_capabilities.dart';

void check(bool condition) {
  if (!condition) throw StateError('Unexpected capability projection');
}

void main() {
  const offline = CockpitCapabilities(null, sending: false);
  check(offline.level == null && !offline.allows('STEP_UP'));
  final snapshot = <String, dynamic>{
    'connected': true,
    'fresh': true,
    'level': 7,
    'muted': false,
    'authorization': 'trusted_session',
    'capabilities': [
      {'id': 'STEP_UP', 'available': true},
      {'id': 'MUTE', 'available': false},
      {'id': 'VOLUME', 'available': true},
    ],
  };
  final connected = CockpitCapabilities(snapshot, sending: false);
  check(connected.level == 7 && connected.muted == false);
  check(connected.allows('STEP_UP') && !connected.allows('MUTE'));
  check(connected.allows('VOLUME', read: true));
  check(!CockpitCapabilities(snapshot, sending: true).allows('STEP_UP'));
  final stale = CockpitCapabilities({
    ...snapshot,
    'fresh': false,
  }, sending: false);
  check(stale.level == null && stale.muted == null);
  final reconnecting = CockpitCapabilities({
    ...snapshot,
    'connected': false,
  }, sending: false);
  check(reconnecting.level == null && !reconnecting.allows('STEP_UP'));
  print(
    'Cockpit availability, authorization and stale state projection passed.',
  );
}
