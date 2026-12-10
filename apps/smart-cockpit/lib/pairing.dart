import 'dart:convert';

bool isPrivateIp(String input) {
  final parts = input.split('.');
  if (parts.length != 4 ||
      parts.any((p) => !RegExp(r'^(0|[1-9][0-9]{0,2})$').hasMatch(p))) {
    return false;
  }
  final bytes = parts.map(int.parse).toList();
  if (bytes.any((b) => b > 255)) return false;
  return bytes[0] == 10 ||
      (bytes[0] == 172 && bytes[1] >= 16 && bytes[1] <= 31) ||
      (bytes[0] == 192 && bytes[1] == 168);
}

class Pairing {
  Pairing(this.address, String pin, this.token)
      : fingerprint = pin.toLowerCase().replaceAll(':', '') {
    if (!isPrivateIp(address) ||
        !RegExp(r'^[a-f0-9]{64}$').hasMatch(fingerprint) ||
        !RegExp(r'^[a-zA-Z0-9_-]{32}$').hasMatch(token)) {
      throw const FormatException(
          'Check the private IP, fingerprint and token.');
    }
  }

  final String address, fingerprint, token;

  factory Pairing.fromStorage(String encoded) {
    final data = jsonDecode(encoded);
    if (data is! Map<String, dynamic> ||
        data['address'] is! String ||
        data['fingerprint'] is! String ||
        data['token'] is! String) {
      throw const FormatException('Invalid saved pairing');
    }
    return Pairing(data['address'] as String, data['fingerprint'] as String,
        data['token'] as String);
  }

  factory Pairing.fromQr(String encoded) {
    const invalid = FormatException('Invalid or expired JXL enrollment code.');
    if (encoded.length > 1024) throw invalid;
    final dynamic value;
    try {
      value = jsonDecode(encoded);
    } on FormatException {
      throw invalid;
    }
    if (value is! Map<String, dynamic> ||
        value.length != 6 ||
        value['protocol'] is! int ||
        value['protocol'] != 2 ||
        value['version'] is! int ||
        value['version'] != 1 ||
        value['expiresAt'] is! int ||
        value['expiresAt'] <= DateTime.now().millisecondsSinceEpoch ||
        value['endpoint'] is! String ||
        value['fingerprint'] is! String ||
        value['token'] is! String) throw invalid;
    final endpoint = RegExp(r'^https://([0-9.]+):8443/v2/enroll$')
        .firstMatch(value['endpoint']);
    if (endpoint == null) throw invalid;
    return Pairing(endpoint.group(1)!, value['fingerprint'], value['token']);
  }

  String encodeForStorage() => jsonEncode({
        'address': address,
        'fingerprint': fingerprint,
        'token': token,
      });
}
