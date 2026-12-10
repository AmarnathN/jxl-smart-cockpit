/// Read-only presentation projection. The companion remains the write authority.
class CockpitCapabilities {
  const CockpitCapabilities(this.state, {required this.sending});

  final Map<String, dynamic>? state;
  final bool sending;

  bool get connected => state?['connected'] == true;
  bool get fresh => connected && state?['fresh'] == true;
  int? get level =>
      fresh && state?['level'] is int ? state!['level'] as int : null;
  bool? get muted =>
      fresh && state?['muted'] is bool ? state!['muted'] as bool : null;

  bool supports(String operation) {
    final operations = state?['capabilities'];
    return connected &&
        operations is List &&
        operations.any(
          (item) =>
              item is Map &&
              item['id'] == operation &&
              item['available'] == true,
        );
  }

  bool allows(String operation, {bool read = false}) =>
      supports(operation) &&
      state?['busy'] != true &&
      !sending &&
      state?['authorization'] == 'trusted_session' &&
      (read || fresh);
}
