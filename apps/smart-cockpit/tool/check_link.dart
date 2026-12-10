import 'dart:io';
import '../test/link_recovery_scenario.dart';

Future<void> main() async {
  try {
    await exerciseLinkRecovery();
    stdout.writeln(
        'v2 controller session, sequencing, scope denial, suspend and rediscovery checks passed.');
    exit(0);
  } catch (error, stack) {
    stderr.writeln('$error\n$stack');
    exit(1);
  }
}
