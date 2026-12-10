import '../../apps/smart-cockpit/lib/pairing.dart';
import '../../libs/obd-integration/lib/obd.dart';

void check(bool test, String detail) {
  if (!test) throw StateError(detail);
}

void expectInvalid(void Function() action) {
  try {
    action();
  } on FormatException {
    return;
  }
  throw StateError('Invalid pairing should fail');
}

void main() {
  final pin = List.filled(64, 'a').join();
  final token = List.filled(32, '_').join();
  final pairing = Pairing('172.18.1.42', pin.toUpperCase(), token);
  final restored = Pairing.fromStorage(pairing.encodeForStorage());
  check(restored.address == pairing.address, 'Saved address did not match');
  check(restored.fingerprint == pin, 'Pin was not normalized');
  check(restored.token == token, 'Token did not round trip');
  expectInvalid(() => Pairing('172.32.10.5', pin, token));
  expectInvalid(() => Pairing('127.0.0.1', pin, token));
  expectInvalid(() => Pairing('10.0.0.1', 'bad-pin', token));
  expectInvalid(() => Pairing.fromStorage('{"address":"10.0.0.1"}'));
  check(Metric.rpm.decode('010C\r41 0C 1F 40\r>') == 2000, 'RPM decoding');
  check(Metric.coolant.decode('41 05 5A\r>') == 50, 'Coolant decoding');
  check(
    Metric.speed.decode('NO DATA\r>') == null,
    'Missing reading became data',
  );
  check(
    Metric.voltage.decode('41 42 36\r>') == null,
    'Truncated reading became data',
  );
  print(
    'Dart pairing round-trip, validation and read-only OBD decoding passed.',
  );
}
