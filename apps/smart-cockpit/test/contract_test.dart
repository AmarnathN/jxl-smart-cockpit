import 'dart:convert';
import 'dart:typed_data';
import 'package:smart_cockpit/sound_preview.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:obd_integration/obd.dart';
import 'package:smart_cockpit/protocol.dart';

void main() {
  test('listening preview limits gain and routes stereo channels independently',
      () {
    final neutral = ByteData.sublistView(soundReference(0, 0, 0, 0));
    final left = ByteData.sublistView(soundReference(0, 0, 0, -4));
    final right = ByteData.sublistView(soundReference(0, 0, 0, 4));
    final quiet = ByteData.sublistView(soundReference(-12, -12, -12, 0));
    expect(neutral.lengthInBytes, 176444);
    var peak = 0;
    for (var i = 44; i < neutral.lengthInBytes; i += 4) {
      final sample = neutral.getInt16(i, Endian.little);
      if (sample.abs() > peak) peak = sample.abs();
      if (neutral.getInt16(i + 2, Endian.little) != sample ||
          left.getInt16(i + 2, Endian.little) != 0 ||
          right.getInt16(i, Endian.little) != 0 ||
          left.getInt16(i, Endian.little) != sample ||
          right.getInt16(i + 2, Endian.little) != sample ||
          (quiet.getInt16(i, Endian.little) - sample * 0.251189).abs() > 1) {
        fail('Incorrect preview gain or stereo routing at byte $i');
      }
    }
    expect(peak, inInclusiveRange(2000, 4200));
    expect(() => soundReference(2, 0, 0, 0), throwsArgumentError);
    expect(() => soundReference(0, 0, 0, 5), throwsArgumentError);
  });

  test('pairing permits private IPv4 and exact credential formats only', () {
    expect(isPrivateIp('172.18.1.42'), isTrue);
    expect(isPrivateIp('172.32.10.5'), isFalse);
    expect(isPrivateIp('localhost'), isFalse);
    expect(isPrivateIp('192.168.1.256'), isFalse);
    final example = List.filled(64, 'a').join();
    final token = List.filled(32, '_').join();
    expect(Pairing('10.0.0.1', example, token).fingerprint, example);
    expect(() => Pairing('8.8.8.8', example, token), throwsFormatException);
    expect(() => Pairing('10.0.0.1', 'bad pin', token), throwsFormatException);
    expect(
        () => Pairing('10.0.0.1', example, 'bad token'), throwsFormatException);
  });

  test('QR accepts the private enrollment endpoint and rejects invalid fields',
      () {
    final fields = <String, Object>{
      'protocol': 2,
      'version': 1,
      'endpoint': 'https://192.168.1.5:8443/v2/enroll',
      'fingerprint': 'a' * 64,
      'token': '_' * 32,
      'expiresAt': DateTime.now().millisecondsSinceEpoch + 60000,
    };
    expect(Pairing.fromQr(jsonEncode(fields)).address, '192.168.1.5');
    for (final change in [
      {'protocol': 1},
      {'version': 3},
      {'expiresAt': 1},
      {'token': 9},
      {'fingerprint': 'bad'},
      {'endpoint': 'https://8.8.8.8:8443/v2/enroll'},
      {'endpoint': 'http://192.168.1.5:8443/v2/enroll'},
      {'endpoint': 'https://192.168.1.5:8443/v2/session'}
    ]) {
      expect(() => Pairing.fromQr(jsonEncode({...fields, ...change})),
          throwsFormatException);
    }
  });

  test('vehicle data is decoded only from populated mode 01 replies', () {
    expect(Metric.rpm.decode('010C\r41 0C 1F 40\r>'), 2000);
    expect(Metric.coolant.decode('41 05 5A\r>'), 50);
    expect(Metric.speed.decode('NO DATA\r>'), isNull);
    expect(Metric.voltage.decode('41 42 36\r>'), isNull);
  });
}
