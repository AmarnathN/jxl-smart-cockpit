import 'dart:async';
import 'dart:convert';
import 'dart:io';

enum Metric {
  speed('010D', 'Vehicle speed', 'km/h'),
  rpm('010C', 'Engine speed', 'rpm'),
  coolant('0105', 'Coolant', '°C'),
  voltage('0142', 'Control module voltage', 'V'),
  fuel('012F', 'Fuel level', '%');

  const Metric(this.request, this.label, this.unit);
  final String request, label, unit;

  double? decode(String raw) {
    final replyPrefix = '41${request.substring(2)}';
    for (final line in raw.toUpperCase().split(RegExp(r'[\r\n]'))) {
      final data = line.replaceAll(' ', '').replaceAll('>', '');
      final index = data.indexOf(replyPrefix);
      final bytes = this == rpm || this == voltage ? 2 : 1;
      if (index < 0 || data.length < index + 4 + bytes * 2) continue;
      final value = int.tryParse(
        data.substring(index + 4, index + 4 + bytes * 2),
        radix: 16,
      );
      if (value == null) continue;
      return switch (this) {
        Metric.speed => value.toDouble(),
        Metric.rpm => value / 4,
        Metric.coolant => value - 40.0,
        Metric.voltage => value / 1000,
        Metric.fuel => value * 100 / 255,
      };
    }
    return null;
  }
}

/// One request at a time. Commands are fixed OBD mode 01 reads only.
Future<Map<Metric, double?>> readWifiObd(String host, int port) async {
  final socket = await Socket.connect(
    host,
    port,
    timeout: const Duration(seconds: 2),
  );
  final stream = StreamIterator<String>(ascii.decoder.bind(socket));
  final values = <Metric, double?>{};
  try {
    for (final metric in Metric.values) {
      socket.write('${metric.request}\r');
      var buffer = '';
      final deadline = DateTime.now().add(const Duration(seconds: 3));
      while (!buffer.contains('>')) {
        final remaining = deadline.difference(DateTime.now());
        if (remaining <= Duration.zero ||
            !await stream.moveNext().timeout(remaining)) {
          throw const FormatException('OBD adapter response incomplete');
        }
        buffer += stream.current;
        if (buffer.length > 1024)
          throw const FormatException('OBD adapter response too large');
      }
      values[metric] = metric.decode(buffer);
    }
    return values;
  } finally {
    socket.destroy();
    await stream.cancel();
  }
}
