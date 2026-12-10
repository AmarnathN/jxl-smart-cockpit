import 'dart:io';
import 'package:flutter/foundation.dart'
    show debugDefaultTargetPlatformOverride;
import '../test/split_scenario.dart';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:smart_cockpit/main.dart';
import 'package:smart_cockpit/cockpit_design.dart';
import 'package:smart_cockpit/protocol.dart';

class CaptureController extends LiveWidgetController {
  CaptureController(super.binding);
  @override
  Future<void> sendEventToBinding(PointerEvent event) async {
    (binding as TestWidgetsFlutterBinding).handlePointerEventForSource(event,
        source: TestBindingEventSource.test);
  }
}

/// Local visual coverage for the real app using the Flutter headless engine.
Future<void> main() async {
  final binding = LiveTestWidgetsFlutterBinding()
    ..framePolicy = LiveTestWidgetsFlutterBindingFramePolicy.fullyLive;
  debugDefaultTargetPlatformOverride = TargetPlatform.android;
  final controller = CaptureController(binding);
  const channel = MethodChannel('dev.jxl.cockpit/platform');
  String? savedLayout;
  binding.defaultBinaryMessenger.setMockMethodCallHandler(channel,
      (call) async {
    if (call.method == 'saveLayout') {
      savedLayout = call.arguments as String;
      return null;
    }
    if (['loadAppearance', 'saveAppearance'].contains(call.method)) return null;
    if (call.method == 'loadDestinationShortcuts') return null;
    if (call.method == 'loadLayout') return savedLayout;
    if (call.method == 'mediaState') return <String, Object>{};
    if (call.method == 'loadPairing') return null;
    throw StateError('Unexpected platform call ${call.method}');
  });
  final output = Directory('build/layout-captures')
    ..createSync(recursive: true);
  const pages = [
    'Home',
    'Media',
    'Navigation',
    'Sound',
    'Radio',
    'Vehicle',
    'Apps',
    'Settings',
    'Connection'
  ];
  var completed = false;
  await binding.runTest(() async {
    if (const bool.fromEnvironment('VERIFY_STATE_ONLY')) {
      await verifyConnectionViews(binding, controller);
      completed = true;
      return;
    }
    final access = binding.ensureSemantics();
    controller.view.devicePixelRatio = 1;
    controller.view.physicalSize = const Size(1180, 820);
    await binding.setSurfaceSize(const Size(1180, 820));
    runApp(const CockpitApp(key: ValueKey('split-test')));
    await controller.pumpAndSettle();
    await exerciseSplit(controller, () async {
      await controller.pumpAndSettle();
    }, () async {
      runApp(const CockpitApp(key: ValueKey('restore-test')));
    });
    savedLayout = null;
    access.dispose();
    stdout.writeln(
        'Parked editing, swap, tray drop, resize, focus, save and reload passed.');
    for (final (viewport, size) in <(String, Size)>[
      ('phone-landscape', const Size(852, 393)),
      ('phone-portrait', const Size(390, 844)),
      ('compact-tablet', const Size(960, 600)),
      ('mini-tablet', const Size(1133, 744)),
      ('air-tablet', const Size(1180, 820)),
      ('large-tablet', const Size(1376, 1032)),
    ]) {
      controller.view.devicePixelRatio = 1;
      controller.view.physicalSize = size;
      await binding.setSurfaceSize(size);
      final canvas = GlobalKey();
      runApp(RepaintBoundary(
          key: canvas, child: CockpitApp(key: ValueKey(viewport))));
      await controller.pumpAndSettle();

      Future<void> open(String page) async {
        if (page == 'Sound') {
          await controller.tap(find.byTooltip('Sound'));
        } else if (page == 'Connection' || page == 'Radio') {
          await open(page == 'Connection' ? 'Settings' : 'Media');
          final target = find.widgetWithText(
              OutlinedButton, page == 'Connection' ? 'Connection' : 'FM radio');
          await controller.ensureVisible(target);
          controller.widget<OutlinedButton>(target).onPressed!();
        } else {
          final target = find.byKey(ValueKey('nav-$page'));
          await controller.ensureVisible(target);
          controller.widget<InkWell>(target).onTap!();
        }
        await controller.pumpAndSettle();
        final confirm = find.text('I’m parked');
        if (confirm.evaluate().isNotEmpty) {
          final action =
              find.ancestor(of: confirm, matching: find.byType(FilledButton));
          controller.widget<FilledButton>(action).onPressed!();
          await controller.pumpAndSettle();
        }
      }

      for (final mode in ['night', 'day']) {
        if (mode == 'day') {
          await open('Settings');
          final theme = find.text('Day');
          await controller.ensureVisible(theme);
          final toggle =
              find.ancestor(of: theme, matching: find.byType(ChoiceChip));
          controller.widget<ChoiceChip>(toggle).onSelected!(true);
          await controller.pumpAndSettle();
        }
        for (final page in pages) {
          await open(page);
          if (page == 'Home') {
            verifyTouchSizes(controller);
          }
          Future<void> saveFrame(String name) async {
            final boundary = canvas.currentContext!.findRenderObject()!
                as RenderRepaintBoundary;
            final image = await boundary.toImage();
            try {
              final bytes =
                  await image.toByteData(format: ui.ImageByteFormat.png);
              if (bytes == null)
                throw StateError('PNG encoder returned no data');
              File('${output.path}/$name.png')
                  .writeAsBytesSync(bytes.buffer.asUint8List());
            } finally {
              image.dispose();
            }
          }

          await saveFrame('$viewport-$mode-$page');
          if (viewport == 'air-tablet' && page == 'Home' && mode == 'night') {
            await controller.tap(find.byTooltip('Edit layout'));
            await controller.pumpAndSettle();
            if (find.text('I’m parked').evaluate().isNotEmpty) {
              await controller.tap(find.text('I’m parked'));
              await controller.pumpAndSettle();
            }
            await saveFrame('air-tablet-night-Editor');
            await controller.tap(find.byTooltip('Save layout'));
            await controller.pumpAndSettle();
          }
        }
      }
    }
    runApp(const SizedBox());
    completed = true;
  }, () {}, description: 'Headless cockpit rendering');
  debugDefaultTargetPlatformOverride = null;
  binding.postTest();
  if (!completed) exit(1);
  if (!const bool.fromEnvironment('VERIFY_STATE_ONLY')) {
    stdout.writeln('Captured real Flutter renders in ${output.path}');
  }
  exit(0);
}

Future<void> verifyConnectionViews(LiveTestWidgetsFlutterBinding binding,
    LiveWidgetController controller) async {
  final link = CockpitLink();
  const size = Size(852, 393);
  controller.view.devicePixelRatio = 1;
  controller.view.physicalSize = size;
  await binding.setSurfaceSize(size);
  runApp(CockpitApp(connection: link));
  await controller.pumpAndSettle();

  void requireVisible(Finder finder) {
    if (finder.evaluate().isEmpty) throw StateError('Missing widget: $finder');
  }

  requireVisible(find.text('JXL volume unavailable'));
  verifyTouchSizes(controller);
  if (find.text('Pairing').evaluate().isNotEmpty) {
    throw StateError('Pairing appeared on the home screen');
  }
  link.state = {
    'connected': true,
    'fresh': true,
    'level': 7,
    'muted': false,
    'authorization': 'trusted_session',
    'capabilities': [
      {'id': 'STEP_UP', 'available': true}
    ],
  };
  link.connection = 'JXL connected';
  await controller.pump(const Duration(seconds: 1));
  requireVisible(find.text('JXL volume 7'));
  final increase =
      controller.widget<IconButton>(find.widgetWithIcon(IconButton, Icons.add));
  if (increase.onPressed == null)
    throw StateError('Authorized control is disabled');
  link.state = {'connected': false, 'fresh': false, 'level': 7};
  link.connection = 'XT reconnecting';
  await controller.pump(const Duration(seconds: 1));
  requireVisible(find.text('JXL volume unavailable'));
  if (controller
          .widget<IconButton>(find.widgetWithIcon(IconButton, Icons.add))
          .onPressed !=
      null) {
    throw StateError('Disconnected control remains enabled');
  }
  link.connection = 'Pairing rejected';
  await controller.pump(const Duration(seconds: 1));
  requireVisible(find.byTooltip('Pairing rejected'));
  controller
      .widget<IconButton>(
        find.byWidgetPredicate((widget) =>
            widget is IconButton && widget.tooltip == 'Pairing rejected'),
      )
      .onPressed!();
  await controller.pumpAndSettle();
  requireVisible(find.text('Parked use only'));
  final confirm = find.ancestor(
      of: find.text('I’m parked'), matching: find.byType(FilledButton));
  controller.widget<FilledButton>(confirm).onPressed!();
  await controller.pumpAndSettle();
  requireVisible(find.text('Pairing'));
  File('build/layout-captures/state-check.txt').writeAsStringSync(
      'Rendered unavailable, authorized, reconnecting and pairing-error states. Parked gate and 56/48 target measurements passed.\n');
  runApp(const SizedBox());
  await controller.pumpAndSettle();
  link.dispose();
  stdout.writeln('Rendered connection state and parked access checks passed.');
}

void verifyTouchSizes(LiveWidgetController controller) {
  void atLeast(Finder finder, double target) {
    final size = controller.getSize(finder);
    if (size.width < target || size.height < target) {
      throw StateError(
          'Touch target $finder is $size, expected at least $target');
    }
  }

  atLeast(find.widgetWithIcon(IconButton, Icons.add), CockpitSize.primary);
  atLeast(find.widgetWithIcon(IconButton, Icons.remove), CockpitSize.primary);
  atLeast(find.byKey(const ValueKey('nav-Home')), CockpitSize.secondary);
  atLeast(find.widgetWithIcon(IconButton, Icons.link_off_rounded),
      CockpitSize.secondary);
  for (final name in [
    if (find.text('Spotify').evaluate().isNotEmpty) ...[
      'JioSaavn',
      'Spotify'
    ] else
      'Music app',
    'Destination'
  ]) {
    atLeast(find.widgetWithText(FilledButton, name), CockpitSize.primary);
  }
}
