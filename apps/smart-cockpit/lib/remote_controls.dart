import 'package:material_ui/material_ui.dart';
import 'cockpit_design.dart';

import 'control_model.dart';
export 'control_model.dart';

class RemoteControlPanel extends StatelessWidget {
  const RemoteControlPanel(
      {super.key,
      required this.model,
      required this.group,
      required this.busy,
      required this.send,
      this.error});
  final RemoteControls model;
  final String group;
  final bool busy;
  final String? error;
  final void Function(String, int) send;
  bool disabled(RemoteField f) =>
      (f.id == 'play' || f.id == 'skip') && model.fields['btlink']?.value == 0;
  @override
  Widget build(BuildContext context) => CockpitPanel(
          title: const {
            'sound': 'Sound and speaker zones',
            'radio': 'FM radio',
            'media': 'Audio sources and playback',
            'vehicle': 'Vehicle observations'
          }[group]!,
          icon: const {
            'sound': Icons.tune,
            'radio': Icons.radio,
            'media': Icons.music_note,
            'vehicle': Icons.directions_car
          }[group]!,
          children: [
            Text(model.simulated
                ? 'Simulated car · Companion'
                : 'JXL · Companion'),
            if (group == 'media' && model.simulated)
              Text('Sample track ${model.extra["track"]}'),
            if (group == 'radio' && model.extra['stations'] is List)
              Text((model.extra['stations'] as List)
                  .whereType<int>()
                  .indexed
                  .map((p) => 'P${p.$1 + 1}  ${(p.$2 / 10).toStringAsFixed(1)}')
                  .join('     ')),
            if (group == 'vehicle')
              Text(
                  'Reverse: ${model.extra["reverse"]} · Power: ${model.extra["power"]}\nLast steering input: ${model.extra["lastKey"]}'),
            for (final f in model.fields.values.where((f) => f.group == group))
              Padding(
                  padding: const EdgeInsets.symmetric(vertical: 8),
                  child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        if (f.choices.isEmpty)
                          _RemoteSlider(
                              key: ValueKey(f.id),
                              field: f,
                              busy: busy || !f.writable,
                              onSet: (v) => send(f.id, v))
                        else ...[
                          Text(f.label),
                          Wrap(spacing: 6, children: [
                            for (int i = 0; i < f.choices.length; i++)
                              if (const {
                                'skip',
                                'key',
                                'profile',
                                'seek',
                                'recall',
                                'save'
                              }.contains(f.id))
                                TextButton(
                                    onPressed:
                                        busy || disabled(f) || !f.writable
                                            ? null
                                            : () => send(f.id, i),
                                    child: Text(f.choices[i]))
                              else
                                ChoiceChip(
                                    label: Text(f.choices[i]),
                                    selected: i == f.value,
                                    onSelected:
                                        busy || disabled(f) || !f.accepts(i)
                                            ? null
                                            : (_) => send(f.id, i))
                          ])
                        ]
                      ])),
            if (error != null) Text(error!),
          ]);
}

class _RemoteSlider extends StatefulWidget {
  const _RemoteSlider(
      {super.key,
      required this.field,
      required this.busy,
      required this.onSet});
  final RemoteField field;
  final bool busy;
  final ValueChanged<int> onSet;
  @override
  State<_RemoteSlider> createState() => _RemoteSliderState();
}

class _RemoteSliderState extends State<_RemoteSlider> {
  int? draft;
  @override
  Widget build(BuildContext context) {
    final f = widget.field, n = draft ?? f.value;
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      Text('${f.label} · ${f.format(n)}'),
      Semantics(
          label: f.label,
          child: Slider(
              min: f.min.toDouble(),
              max: f.max.toDouble(),
              divisions: f.max - f.min,
              value: n.toDouble(),
              onChanged:
                  widget.busy ? null : (v) => setState(() => draft = v.round()),
              onChangeEnd: (v) {
                setState(() => draft = null);
                if (v.round() != f.value) widget.onSet(v.round());
              }))
    ]);
  }
}
