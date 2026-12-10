import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart';

import 'pairing.dart';
import 'control_model.dart';
import 'cockpit_capabilities.dart';

export 'pairing.dart';

class CockpitLink extends ChangeNotifier {
  CockpitLink({this.discover});
  final Future<String?> Function(String instance)? discover;
  final _uptime = Stopwatch()..start();
  int _discoverAfter = 0, _sequence = 0;
  String? _endpoint;
  bool _active = false;
  Timer? _freshness;
  HttpClient? _client;
  Pairing? _pairing;
  Timer? _timer;
  int _generation = 0;
  bool _polling = false, _sending = false;
  Map<String, dynamic>? state;
  String connection = 'Disconnected';
  String? requestError, lastCommandId;
  ValueChanged<Pairing>? _onAuthenticated;
  Pairing? _enrolling;
  String? _session;
  // XT reports edges only. Accept an observation made during continuous polling.
  int? _reverseWindowStart, _lastStateAt;
  bool? get reverseEngaged {
    final sample = state;
    if (sample == null ||
        _lastStateAt == null ||
        _uptime.elapsedMilliseconds - _lastStateAt! > 7000) return null;
    final simulated = sample['cockpitControls'];
    if (simulated is Map &&
        simulated['mode'] == 'simulated' &&
        simulated['schema'] == 1) {
      return switch (simulated['reverse']) {
        'Active' => true,
        'Inactive' => false,
        _ => null
      };
    }
    if (sample['connected'] != true || sample['reverseInWindow'] != true)
      return null;
    return switch (sample['reverse']) {
      'onReverseStatus(1)' => true,
      'onReverseStatus(0)' => false,
      _ => null
    };
  }

  bool get paired => _pairing != null;
  bool get sending => _sending;

  void pair(Pairing pairing, {ValueChanged<Pairing>? onAuthenticated}) {
    disconnect();
    _pairing = pairing;
    _endpoint = pairing.address;
    _discoverAfter = 0;
    if (onAuthenticated != null) {
      final random = Random.secure();
      _enrolling = Pairing(pairing.address, pairing.fingerprint,
          base64Url.encode(List<int>.generate(24, (_) => random.nextInt(256))));
    }
    _onAuthenticated = onAuthenticated;
    final client =
        HttpClient(context: SecurityContext(withTrustedRoots: false));
    client.findProxy = (_) => 'DIRECT';
    client.connectionTimeout = const Duration(seconds: 3);
    client.badCertificateCallback = (certificate, host, port) =>
        host == _endpoint &&
        isPrivateIp(host) &&
        port == 8443 &&
        sha256.convert(certificate.der).toString() == pairing.fingerprint;
    _client = client;
    connection = 'Connecting';
    notifyListeners();
    resume();
  }

  void suspend() {
    _active = false;
    _generation++;
    _freshness?.cancel();
    _timer?.cancel();
    _polling = false;
    _sending = false;
    _reverseWindowStart = _lastStateAt = null;
    state = null;
    if (paired) {
      connection = 'Suspended';
      notifyListeners();
    }
  }

  void resume() {
    _timer?.cancel();
    if (!paired) return;
    _active = true;
    unawaited(refresh());
    _timer =
        Timer.periodic(const Duration(seconds: 3), (_) => unawaited(refresh()));
  }

  Future<Map<String, dynamic>> _request(
      HttpClient client, Pairing pairing, String method, String path,
      {required String bearer, String? enrollmentKey, int? sequence}) async {
    final uri = Uri(scheme: 'https', host: _endpoint!, port: 8443, path: path);
    final request =
        await client.openUrl(method, uri).timeout(const Duration(seconds: 5));
    request.followRedirects = false;
    request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $bearer');
    if (sequence != null)
      request.headers.set("X-Cockpit-Sequence", sequence.toString());
    if (enrollmentKey != null)
      request.headers.set('X-Cockpit-Device-Key', enrollmentKey);
    if (method == 'POST') request.contentLength = 0;
    final reply = await request.close().timeout(const Duration(seconds: 5));
    if (reply.contentLength < 0 || reply.contentLength > 16384) {
      throw const FormatException('Unexpected companion reply size');
    }
    final text = await utf8.decoder
        .bind(reply)
        .join()
        .timeout(const Duration(seconds: 5));
    final decoded = jsonDecode(text);
    if (decoded is! Map<String, dynamic>)
      throw const FormatException('Invalid reply');
    if (reply.statusCode >= 300) {
      throw HttpException(
          decoded['error']?.toString() ?? 'HTTP ${reply.statusCode}');
    }
    return decoded;
  }

  Future<void> refresh() async {
    final client = _client;
    final pairing = _pairing;
    if (!_active || _polling || client == null || pairing == null) return;
    final generation = _generation;
    final pollEpoch = _controlEpoch;
    _polling = true;
    try {
      if (_session == null) {
        final candidate = _enrolling;
        final identity = candidate ?? pairing;
        Future<Map<String, dynamic>> openSession() =>
            _request(client, pairing, 'POST', '/v2/session',
                bearer: identity.token);
        late Map<String, dynamic> granted;
        try {
          granted = await openSession();
        } on HttpException catch (error) {
          if (candidate == null ||
              error.message != 'authentication_required' ||
              generation != _generation) rethrow;
          await _request(client, pairing, 'POST', '/v2/enroll',
              bearer: pairing.token, enrollmentKey: candidate.token);
          if (generation != _generation) return;
          granted = await openSession();
        }
        if (generation != _generation) return;
        final key = granted['session'];
        if (key is! String || !RegExp(r'^[A-Za-z0-9_-]{43}$').hasMatch(key))
          throw const FormatException('Invalid session');
        _session = key;
        _sequence = 0;
        _pairing = identity;
        _enrolling = null;
        _onAuthenticated?.call(identity);
        _onAuthenticated = null;
      }
      final started = _uptime.elapsedMilliseconds;
      final data = await _request(client, pairing, 'GET', '/v2/state',
          bearer: _session!);
      if (data['protocol'] != 2)
        throw const FormatException('Incompatible companion');
      if (generation != _generation) return;
      final incoming = RemoteControls.parse(data['cockpitControls']);
      if (incoming != null && _sending) return;
      if (incoming != null && _controlEpoch != pollEpoch) return;
      final received = _uptime.elapsedMilliseconds;
      if (data['connected'] != true) {
        _reverseWindowStart = null;
      } else if (_lastStateAt == null ||
          received - _lastStateAt! > 7000 ||
          _reverseWindowStart == null) {
        _reverseWindowStart = started;
      }
      _lastStateAt = received;
      final reverseAge = data['reverseAgeMs'];
      data['reverseInWindow'] = _reverseWindowStart != null &&
          reverseAge is int &&
          reverseAge >= 0 &&
          reverseAge <= started - _reverseWindowStart!;
      state = data;
      _freshness?.cancel();
      final age = data['volumeAgeMs'];
      final remaining = age is int
          ? (15000 - age - (_uptime.elapsedMilliseconds - started))
              .clamp(0, 6000)
          : 6000;
      if (remaining == 0) data['fresh'] = false;
      _freshness = Timer(Duration(milliseconds: remaining), () {
        if (generation == _generation && identical(state, data)) {
          state = {...data, 'fresh': false};
          notifyListeners();
        }
      });
      connection = incoming?.simulated == true
          ? 'Companion simulation'
          : data['connected'] == true
              ? 'JXL connected'
              : 'XT reconnecting';
    } on Exception catch (error) {
      if (generation != _generation) return;
      if (error is HttpException && error.message == 'session_required')
        _session = null;
      _reverseWindowStart = _lastStateAt = null;
      state = null;
      connection = switch (error) {
        HandshakeException() => 'JXL identity could not be verified',
        HttpException(
          message: 'enrollment_denied' || 'authentication_required'
        ) =>
          'Pairing rejected',
        HttpException(message: 'controller_active') =>
          'Another controller is active',
        _ => 'Connection unavailable',
      };
      if ((error is SocketException ||
              error is TimeoutException ||
              error is HandshakeException) &&
          _enrolling == null &&
          discover != null &&
          _uptime.elapsedMilliseconds >= _discoverAfter) {
        notifyListeners();
        _discoverAfter = _uptime.elapsedMilliseconds + 12000;
        try {
          final address =
              await discover!('JXL-${pairing.fingerprint.substring(0, 16)}')
                  .timeout(const Duration(seconds: 6));
          if (generation == _generation &&
              address != null &&
              isPrivateIp(address) &&
              address != _endpoint) {
            _endpoint = address;
            _session = null;
          }
        } on Exception {
          /* Known endpoint remains available for the next poll. */
        }
      }
    } finally {
      if (generation == _generation) {
        _polling = false;
        notifyListeners();
      }
    }
  }

  int _controlEpoch = 0;
  Future<void> setRemote(int revision, String id, int value,
      {String mode = 'simulated'}) async {
    final model = RemoteControls.parse(state?['cockpitControls']);
    final client = _client, pairing = _pairing, session = _session;
    if (!_active ||
        _sending ||
        model == null ||
        model.mode != mode ||
        (!model.simulated &&
            (state?['connected'] != true ||
                state?['fresh'] != true ||
                state?['busy'] == true ||
                state?['authorization'] != 'trusted_session')) ||
        model.revision != revision ||
        model.fields[id]?.accepts(value) != true ||
        client == null ||
        pairing == null ||
        session == null) return;
    final generation = _generation;
    _controlEpoch++;
    _sending = true;
    requestError = null;
    notifyListeners();
    try {
      final reply = await _request(
          client, pairing, 'POST', '/v2/controls/$mode/$revision/$id/$value',
          bearer: session, sequence: ++_sequence);
      final next = RemoteControls.parse(reply['cockpitControls']);
      if (next == null || next.mode != mode || next.revision != revision + 1)
        throw const FormatException('Invalid control readback');
      if (generation == _generation && state != null) {
        state!['cockpitControls'] = reply['cockpitControls'];
      }
    } on Exception catch (error) {
      if (generation == _generation)
        requestError = error is HttpException
            ? error.message
            : 'Readback unavailable. Waiting for Companion.';
    } finally {
      if (generation == _generation) {
        _controlEpoch++;
        _sending = false;
        notifyListeners();
      }
    }
  }

  Future<void> command(String operation, {int? frequency}) async {
    final client = _client;
    final pairing = _pairing;
    if (_sending || client == null || pairing == null) return;
    final session = _session;
    if (session == null ||
        !CockpitCapabilities(state, sending: _sending).allows(operation,
            read: operation == 'VOLUME' || operation == 'BT_STATUS')) return;
    final suffix = frequency == null ? '' : '/$frequency';
    await _send(client, pairing, session, '/v2/command/$operation$suffix');
  }

  Future<void> parkedTrial(String op, int expected) async {
    final snapshot = state,
        client = _client,
        pairing = _pairing,
        session = _session;
    if (!_active ||
        _sending ||
        client == null ||
        pairing == null ||
        session == null ||
        snapshot == null ||
        snapshot['trialBaseline'] is! int ||
        snapshot['connected'] != true ||
        snapshot['fresh'] != true ||
        snapshot['busy'] == true ||
        snapshot['level'] != expected ||
        expected < 2 ||
        expected > 8 ||
        !const {'STEP_UP', 'MUTE', 'RESTORE', 'ACK_RESTORED'}.contains(op))
      return;
    await _send(client, pairing, session, '/v2/parked/$op/$expected');
  }

  Future<void> parkedRelay(String op, {int? observed}) async {
    final client = _client,
        pairing = _pairing,
        session = _session,
        snapshot = state;
    if (!_active ||
        _sending ||
        client == null ||
        pairing == null ||
        session == null ||
        snapshot == null ||
        snapshot['connected'] != true ||
        snapshot['busy'] == true ||
        snapshot['fmTrialBaseline'] is! int ||
        snapshot['trialBaseline'] != -1) return;
    final bt = const {'BT_NEXT', 'BT_PREVIOUS', 'BT_TOGGLE'}.contains(op);
    final fm = const {
      'FM_TUNE',
      'FM_SEEK_UP',
      'FM_SEEK_DOWN',
      'FM_NEXT',
      'FM_PREVIOUS',
      'RESTORE_FM',
      'CONFIRM_FM'
    }.contains(op);
    final gain = snapshot['level'];
    if (op != 'CONFIRM_FM' &&
        (snapshot['fresh'] != true ||
            snapshot['muted'] != false ||
            gain is! int ||
            gain < 2 ||
            gain > 7)) return;
    if (bt && (observed != null || snapshot['fmTrialBaseline'] != -1)) return;
    if (fm && (observed == null || observed < 875 || observed > 1080)) return;
    if (!fm && !bt) return;
    await _send(
        client, pairing, session, '/v2/parked/$op${bt ? '' : '/$observed'}');
  }

  Future<void> _send(
      HttpClient client, Pairing pairing, String session, String path) async {
    final generation = _generation;
    _sending = true;
    lastCommandId = null;
    requestError = null;
    notifyListeners();
    try {
      final admitted = await _request(client, pairing, 'POST', path,
          bearer: session, sequence: ++_sequence);
      if (generation == _generation) lastCommandId = admitted['id'] as String?;
    } on Exception catch (error) {
      if (generation == _generation)
        requestError = error is HttpException
            ? 'Request rejected: ${error.message}'
            : 'Command outcome unknown. Refresh the observed state. $error';
    } finally {
      if (generation == _generation) {
        _sending = false;
        notifyListeners();
        unawaited(refresh());
      }
    }
  }

  void disconnect() {
    _active = false;
    _freshness?.cancel();
    _session = null;
    _enrolling = null;
    _generation++;
    _timer?.cancel();
    _client?.close(force: true);
    _client = null;
    _pairing = null;
    _onAuthenticated = null;
    _polling = false;
    _sending = false;
    requestError = null;
    lastCommandId = null;
    _reverseWindowStart = _lastStateAt = null;
    state = null;
    connection = 'Disconnected';
    notifyListeners();
  }

  @override
  void dispose() {
    _active = false;
    _freshness?.cancel();
    _session = null;
    _enrolling = null;
    _generation++;
    _timer?.cancel();
    _client?.close(force: true);
    super.dispose();
  }
}
