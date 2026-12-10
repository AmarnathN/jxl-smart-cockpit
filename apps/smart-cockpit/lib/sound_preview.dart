import 'dart:async';
import 'dart:math' as math;
import 'dart:typed_data';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'cockpit_design.dart';

/// Two-second stereo reference with independently attenuable bass, mid and
/// treble voices. Fixed headroom avoids adjusting the device playback level.
Uint8List soundReference(int bass, int mid, int treble, int balance) {
  final levels = [bass, mid, treble];
  if (levels.any((v) => v < -12 || v > 0) || balance.abs() > 4) {
    throw ArgumentError('Preview settings outside supported range');
  }
  const rate = 22050, frames = rate * 2;
  final data = ByteData(44 + frames * 4);
  void tag(int offset, String value) {
    for (var i = 0; i < value.length; i++) {
      data.setUint8(offset + i, value.codeUnitAt(i));
    }
  }

  void u16(int offset, int value) =>
      data.setUint16(offset, value, Endian.little);
  void u32(int offset, int value) =>
      data.setUint32(offset, value, Endian.little);
  tag(0, 'RIFF');
  u32(4, data.lengthInBytes - 8);
  tag(8, 'WAVE');
  tag(12, 'fmt ');
  u32(16, 16);
  u16(20, 1);
  u16(22, 2);
  u32(24, rate);
  u32(28, rate * 4);
  u16(32, 4);
  u16(34, 16);
  tag(36, 'data');
  u32(40, frames * 4);
  final gain = levels.map((v) => math.pow(10, v / 20).toDouble()).toList();
  final left = 1 - math.max(0, balance) / 4;
  final right = 1 + math.min(0, balance) / 4;
  for (var i = 0; i < frames; i++) {
    final t = i / rate;
    final beat = (t * 2) % 1;
    final note = [110.0, 130.81, 164.81, 146.83][(t * 2).floor()];
    final phase = 2 * math.pi * note * t;
    final envelope = math.min(1.0, beat * 24) * math.min(1.0, (1 - beat) * 12);
    final sample = 1400 *
        envelope *
        (gain[0] * math.sin(phase) +
            gain[1] * math.sin(phase * 5) +
            gain[2] * math.sin(phase * 24));
    data.setInt16(44 + i * 4, (sample * left).round(), Endian.little);
    data.setInt16(46 + i * 4, (sample * right).round(), Endian.little);
  }
  return data.buffer.asUint8List();
}

class SoundPreview extends StatefulWidget {
  const SoundPreview({super.key, required this.parked, required this.unlock});
  final bool parked;
  final VoidCallback unlock;
  @override
  State<SoundPreview> createState() => _SoundPreviewState();
}

class _SoundPreviewState extends State<SoundPreview> {
  static const channel = MethodChannel('dev.jxl.cockpit/platform');
  final levels = [0, 0, 0];
  int balance = 0;
  bool busy = false;
  String? error;
  Future<void> play(bool neutral) async {
    if (busy || !widget.parked) return;
    setState(() {
      busy = true;
      error = null;
    });
    try {
      final bytes = neutral
          ? soundReference(0, 0, 0, 0)
          : soundReference(levels[0], levels[1], levels[2], balance);
      await channel.invokeMethod<void>('playSoundReference', bytes);
      await Future<void>.delayed(const Duration(seconds: 2));
    } catch (_) {
      if (mounted)
        setState(() => error = 'Audio preview unavailable on this device.');
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  void dispose() {
    if (busy)
      unawaited(
          channel.invokeMethod<void>('stopSoundReference').catchError((_) {}));
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => CockpitPanel(
        title: 'Listening preview',
        icon: Icons.headphones,
        children: [
          const Text(
              'Compare a two-second stereo sample on the current audio output. Pause music and set a low listening volume first.'),
          if (!widget.parked)
            TextButton(
                onPressed: widget.unlock,
                child: const Text('Set up while parked'))
          else ...[
            for (var i = 0; i < 4; i++)
              Builder(builder: (context) {
                final label =
                    ['Bass', 'Midrange', 'Treble', 'Stereo balance'][i];
                final value = i == 3 ? balance : levels[i];
                final reading = i == 3
                    ? (value == 0
                        ? 'Center'
                        : '${value.abs() * 25}% ${value < 0 ? "left" : "right"}')
                    : '$value dB';
                return Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('$label · $reading'),
                      Semantics(
                          label: label,
                          child: Slider(
                              value: value.toDouble(),
                              min: i == 3 ? -4 : -12,
                              max: i == 3 ? 4 : 0,
                              divisions: i == 3 ? 8 : 6,
                              semanticFormatterCallback: (_) => reading,
                              onChanged: busy
                                  ? null
                                  : (v) => setState(() {
                                        if (i == 3) {
                                          balance = v.round();
                                        } else {
                                          levels[i] = v.round();
                                        }
                                      }))),
                    ]);
              }),
            Wrap(spacing: 12, children: [
              FilledButton(
                  onPressed: busy ? null : () => play(false),
                  child: const Text('Hear mix')),
              TextButton(
                  onPressed: busy ? null : () => play(true),
                  child: const Text('Hear neutral')),
            ]),
            if (error != null) Text(error!),
          ],
        ],
      );
}
