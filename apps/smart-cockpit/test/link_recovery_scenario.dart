// Exercise the real polling client without opening sockets or accessing hardware.
import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'package:smart_cockpit/protocol.dart';

void _check(bool ok, String detail) {
  if (!ok) throw StateError(detail);
}

class _Headers implements HttpHeaders {
  final values = <String, String>{};
  @override
  void set(String name, Object value, {bool preserveHeaderCase = false}) {
    values[name.toLowerCase()] = value.toString();
  }

  @override
  dynamic noSuchMethod(Invocation call) => super.noSuchMethod(call);
}

class _Response extends Stream<List<int>> implements HttpClientResponse {
  _Response(this.statusCode, Map<String, Object> data)
      : bytes = utf8.encode(jsonEncode(data));
  final List<int> bytes;
  @override
  final int statusCode;
  @override
  int get contentLength => bytes.length;
  @override
  StreamSubscription<List<int>> listen(void Function(List<int>)? onData,
          {Function? onError, void Function()? onDone, bool? cancelOnError}) =>
      Stream.value(bytes).listen(onData,
          onError: onError, onDone: onDone, cancelOnError: cancelOnError);
  @override
  dynamic noSuchMethod(Invocation call) => super.noSuchMethod(call);
}

class _Request implements HttpClientRequest {
  _Request(this.reply);
  final _Response Function(_Request) reply;
  @override
  final _Headers headers = _Headers();
  @override
  bool followRedirects = true;
  @override
  int contentLength = 0;
  @override
  Future<HttpClientResponse> close() async {
    _check(!followRedirects, 'Authenticated redirect enabled');
    return reply(this);
  }

  @override
  dynamic noSuchMethod(Invocation call) => super.noSuchMethod(call);
}

class _OtherCertificate implements X509Certificate {
  @override
  Uint8List get der => Uint8List.fromList([1, 2, 3]);
  @override
  dynamic noSuchMethod(Invocation call) => super.noSuchMethod(call);
}

class _Client implements HttpClient {
  @override
  bool Function(X509Certificate, String, int)? badCertificateCallback;

  String session = List.filled(43, 'a').join();
  String online = '10.0.0.2';
  bool expired = false, qualification = false;
  int sampleAge = 20;
  int reverseAge = 99999;
  String reverse = 'onReverseStatus(1)';
  bool simulated = false;
  int revision = 0, balance = 0;
  Map<String, Object> get controls => {
        'mode': 'simulated',
        'schema': 1,
        'revision': revision,
        'controls': [
          {
            'id': 'balance',
            'label': 'Balance',
            'group': 'sound',
            'min': -4,
            'max': 4,
            'value': balance,
            'choices': []
          }
        ]
      };
  String? bootstrap, enrolledKey;
  int enrollments = 0;
  int opens = 0;
  final commands = <String>[];
  final sequences = <String?>[];
  @override
  Future<HttpClientRequest> openUrl(String method, Uri url) async {
    if (url.host != online) throw const SocketException('Offline');
    return _Request((r) {
      if (bootstrap != null) {
        final bearer = r.headers.values['authorization'];
        if (url.path == '/v2/enroll') {
          if (enrolledKey != null || bearer != 'Bearer $bootstrap')
            return _Response(401, {'error': 'enrollment_denied'});
          enrolledKey = r.headers.values['x-cockpit-device-key'];
          enrollments++;
          return _Response(200, {'enrolled': true});
        }
        if (url.path == '/v2/session' &&
            (enrolledKey == null || bearer != 'Bearer $enrolledKey')) {
          return _Response(401, {'error': 'authentication_required'});
        }
      }
      if (url.path == '/v2/session') {
        opens++;
        return _Response(200, {'session': session});
      }
      if (expired || r.headers.values['authorization'] != 'Bearer $session')
        return _Response(401, {'error': 'session_required'});
      if (url.path == '/v2/state')
        return _Response(200, {
          'protocol': 2,
          'reverseAgeMs': reverseAge,
          'reverse': reverse,
          if (simulated) 'cockpitControls': controls,
          'connected': true,
          'fresh': true,
          'busy': false,
          'volumeAgeMs': sampleAge,
          if (qualification) ...{'trialBaseline': -1, 'fmTrialBaseline': -1},
          'level': 6,
          'muted': false,
          'authorization': 'trusted_session',
          'capabilities': [
            {'id': 'VOLUME', 'available': true}
          ]
        });
      commands.add(url.path);
      sequences.add(r.headers.values['x-cockpit-sequence']);
      if (simulated && url.path == '/v2/controls/simulated/0/balance/-2') {
        balance = -2;
        revision++;
        return _Response(200, {'cockpitControls': controls});
      }
      return _Response(202, {'status': 'queued', 'id': 'sample-command'});
    });
  }

  @override
  void close({bool force = false}) {}
  @override
  dynamic noSuchMethod(Invocation call) {
    if (call.isSetter) return null;
    return super.noSuchMethod(call);
  }
}

Future<void> exerciseLinkRecovery() async {
  final server = _Client();
  await HttpOverrides.runZoned(() async {
    final pin = List.filled(64, 'f').join(),
        token = List.filled(32, 'b').join();
    final link = CockpitLink(discover: (name) async {
      _check(name == 'JXL-${pin.substring(0, 16)}', 'Wrong discovery identity');
      return server.online;
    });
    Future<void> settle() =>
        Future<void>.delayed(const Duration(milliseconds: 20));
    try {
      link.pair(Pairing(server.online, pin, token));
      _check(
          server.badCertificateCallback!(
                  _OtherCertificate(), server.online, 8443) ==
              false,
          'Untrusted certificate accepted');
      await settle();
      _check(
          link.state?['level'] == 6 && server.opens == 1, 'Saved trust failed');
      _check(link.reverseEngaged == null, 'Cached event reported as current');
      server.reverseAge = 0;
      await link.refresh();
      _check(link.reverseEngaged == true, 'Reverse engage missing');
      server.reverse = 'onReverseStatus(0)';
      await link.refresh();
      _check(link.reverseEngaged == false, 'Reverse release missing');
      server.reverse = 'onReverseStatus(4)';
      await link.refresh();
      _check(link.reverseEngaged == null,
          'Unexpected event interpreted as reverse');
      await link.command('VOLUME');
      await settle();
      await link.command('STEP_UP');
      await settle();
      await link.parkedTrial('STEP_UP', 6);
      _check(server.commands.length == 1 && server.sequences.single == '1',
          'Release scope or sequence failed');
      link.suspend();
      _check(link.state == null, 'Suspended state remained visible');
      link.resume();
      await settle();
      server.expired = true;
      await link.refresh();
      _check(link.state == null, 'Expired session retained state');
      server.expired = false;
      server.session = List.filled(43, 'c').join();
      await link.refresh();
      _check(server.opens == 2 && link.state != null, 'Session renewal failed');
      server.online = '10.0.0.3';
      await link.refresh();
      _check(link.state == null, 'Lost network retained state');
      await link.refresh();
      _check(server.opens == 3 && link.state?['level'] == 6,
          'Address recovery failed');
      _check(server.commands.length == 1, 'Recovery replayed a command');
      server.qualification = true;
      await link.refresh();
      await link.parkedTrial('MUTE', 7);
      await link.parkedRelay('FM_TUNE', observed: 1081);
      _check(server.commands.length == 1,
          'Stale expected value or invalid tuner range passed');
      await link.parkedTrial('MUTE', 6);
      await settle();
      _check(
          server.commands.last == '/v2/parked/MUTE/6' &&
              link.lastCommandId == 'sample-command',
          'Bounded trial admission failed');
      await link.parkedRelay('FM_TUNE', observed: 875);
      await settle();
      _check(
          server.commands.last == '/v2/parked/FM_TUNE/875' &&
              server.sequences.last == '2',
          'FM grammar or sequence failed');
      server.sampleAge = 16000;
      await link.refresh();
      await link.parkedTrial('STEP_UP', 6);
      _check(link.state?['fresh'] == false && server.commands.length == 3,
          'Expired XT data enabled a trial');
      server.simulated = true;
      await link.refresh();
      await link.setRemote(0, 'balance', -2);
      _check(
          link.connection == 'Companion simulation' &&
              link.state?['cockpitControls']['revision'] == 1 &&
              server.commands.last == '/v2/controls/simulated/0/balance/-2',
          'Simulator request or state replacement failed');
      final count = server.commands.length;
      await link.setRemote(0, 'balance', 2);
      await link.setRemote(1, 'balance', 8);
      await link.setRemote(1, 'unknown', 0);
      _check(server.commands.length == count,
          'Invalid simulator request dispatched');
      server.simulated = false;
      link.disconnect();
      server.bootstrap = token;
      String? stored;
      link.pair(Pairing(server.online, pin, token),
          onAuthenticated: (identity) {
        stored = identity.encodeForStorage();
      });
      await settle();
      _check(stored != null && Pairing.fromStorage(stored!).token != token,
          'Bootstrap was saved');
      link.disconnect();
      final restarted = CockpitLink();
      try {
        restarted.pair(Pairing.fromStorage(stored!));
        await settle();
        _check(server.enrollments == 1 && restarted.state != null,
            'Restart required another enrollment');
      } finally {
        restarted.dispose();
      }
    } finally {
      link.dispose();
    }
  }, createHttpClient: (_) => server);
}
