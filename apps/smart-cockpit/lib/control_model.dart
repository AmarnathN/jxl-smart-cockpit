class RemoteField {
  RemoteField(this.id, this.group, this.label, this.min, this.max, this.value,
      this.choices, this.writable);
  final String id, group, label;
  final int min, max, value;
  final List<String> choices;
  final bool writable;

  static RemoteField? parse(dynamic raw, bool simulated) {
    if (raw is! Map) return null;
    final id = raw['id'],
        group = raw['group'],
        label = raw['label'],
        lo = raw['min'],
        hi = raw['max'],
        v = raw['value'],
        choices = raw['choices'];
    if (id is! String ||
        !RegExp(r'^[a-z0-9]{1,16}$').hasMatch(id) ||
        !const {'sound', 'media', 'radio', 'vehicle'}.contains(group) ||
        label is! String ||
        label.length > 80 ||
        lo is! int ||
        hi is! int ||
        v is! int ||
        lo >= hi ||
        hi - lo > 512 ||
        v < lo ||
        v > hi ||
        choices is! List ||
        choices.length > 16 ||
        choices.any((c) => c is! String || c.length > 48) ||
        (choices.isNotEmpty && (lo != 0 || choices.length != hi + 1)))
      return null;
    return RemoteField(id, group as String, label, lo, hi, v,
        choices.cast<String>(), simulated || raw['qualifiedWrite'] == true);
  }

  bool accepts(int n) =>
      writable &&
      n >= min &&
      n <= max &&
      !(choices.isNotEmpty && choices[n] == 'Custom');
  String format(int n) =>
      id == 'frequency' ? (n / 10).toStringAsFixed(1) : n.toString();
}

class RemoteControls {
  RemoteControls(this.revision, this.fields, this.extra);
  final int revision;
  final Map<String, RemoteField> fields;
  final Map extra;
  String get mode => extra['mode'] as String;
  bool get simulated => mode == 'simulated';
  static RemoteControls? parse(dynamic raw) {
    if (raw is! Map ||
        !const {'simulated', 'hardware'}.contains(raw['mode']) ||
        raw['schema'] != 1 ||
        raw['revision'] is! int ||
        raw['revision'] < 0 ||
        raw['controls'] is! List) return null;
    final list = raw['controls'] as List;
    if (list.isEmpty || list.length > 64) return null;
    final fields = <String, RemoteField>{};
    for (final item in list) {
      final field = RemoteField.parse(item, raw['mode'] == 'simulated');
      if (field == null || fields.containsKey(field.id)) return null;
      fields[field.id] = field;
    }
    return RemoteControls(raw['revision'], fields, raw);
  }
}
