import 'dart:convert';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'dart:io';
import 'split_scenario.dart';
import 'dart:ui' as ui;

import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:smart_cockpit/main.dart';
import 'package:smart_cockpit/cockpit_design.dart';
import 'package:smart_cockpit/sound_preview.dart';
import 'package:smart_cockpit/protocol.dart';

const _capture = ValueKey('capture');
const _channel = MethodChannel('dev.jxl.cockpit/platform');
const _pages = <String, String>{
  'Home': 'Now playing',
  'Media': 'Bluetooth audio',
  'Navigation': 'Enter destination',
  'Sound': 'JXL sound',
  'Radio': 'FM radio',
  'Vehicle': 'Vehicle telemetry',
  'Apps': 'Application shortcuts',
  'Settings': 'Display and shortcuts',
  'Connection': 'Pairing',
};

Future<void> openPage(WidgetTester tester, String name) async {
  if (name == 'Sound') {
    await tester.tap(find.byTooltip('Sound'));
  } else if (name == 'Connection' || name == 'Radio') {
    await openPage(tester, name == 'Connection' ? 'Settings' : 'Media');
    final target = find.widgetWithText(
        OutlinedButton, name == 'Connection' ? 'Connection' : 'FM radio');
    await tester.ensureVisible(target);
    await tester.tap(target);
  } else {
    final destination = find.byKey(ValueKey('nav-$name'));
    await tester.ensureVisible(destination);
    await tester.tap(destination);
  }
  await tester.pumpAndSettle();
  final confirmation = find.text('I’m parked');
  if (confirmation.evaluate().isNotEmpty) {
    await tester.tap(confirmation);
    await tester.pumpAndSettle();
  }
}

Future<void> capture(WidgetTester tester, String name) async {
  if (!const bool.fromEnvironment('CAPTURE_LAYOUTS')) return;
  final boundary =
      tester.renderObject<RenderRepaintBoundary>(find.byKey(_capture));
  final data = await tester.runAsync(() async {
    final image = await boundary.toImage();
    try {
      return await image.toByteData(format: ui.ImageByteFormat.png);
    } finally {
      image.dispose();
    }
  });
  expect(data, isNotNull);
  final directory = Directory('build/layout-captures')
    ..createSync(recursive: true);
  File('${directory.path}/$name.png')
      .writeAsBytesSync(data!.buffer.asUint8List());
}

class NavigationFixture extends StatelessWidget {
  const NavigationFixture({super.key, this.link});
  final CockpitLink? link;
  @override
  Widget build(BuildContext context) =>
      RepaintBoundary(key: _capture, child: CockpitApp(connection: link));
}

void configure(WidgetTester tester, Size size, {List<Object?>? musicCalls}) {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = size;
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
  final messenger = tester.binding.defaultBinaryMessenger;
  String? layout, appearance;
  messenger.setMockMethodCallHandler(_channel, (call) async {
    if (call.method == 'pickMusic' && musicCalls != null) {
      musicCalls.add('picker');
      return null;
    }
    if (call.method == 'openMusic' && musicCalls != null) {
      musicCalls.add(call.arguments);
      return null;
    }
    if (call.method == 'saveLayout') {
      layout = call.arguments as String;
      return null;
    }
    if (call.method == 'loadAppearance') return appearance;
    if (call.method == 'saveAppearance') {
      appearance = call.arguments as String;
      return null;
    }
    if (call.method == 'loadDestinationShortcuts') return null;
    if (call.method == 'loadLayout') return layout;
    if (call.method == 'mediaState') return <String, Object>{};
    if (['loadLayout', 'saveLayout', 'loadPairing'].contains(call.method))
      return null;
    fail('Unexpected platform call ${call.method}');
  });
  addTearDown(() => messenger.setMockMethodCallHandler(_channel, null));
}

class DeniedCamera extends MobileScannerPlatform {
  @override
  Stream<BarcodeCapture?> get barcodesStream => const Stream.empty();
  @override
  Stream<TorchState> get torchStateStream => const Stream.empty();
  @override
  Stream<double> get zoomScaleStateStream => const Stream.empty();
  @override
  Future<MobileScannerViewAttributes> start(StartOptions options) async {
    throw const MobileScannerException(
        errorCode: MobileScannerErrorCode.permissionDenied);
  }

  @override
  Future<void> dispose() async {}
  @override
  Future<void> stop() async {}
}

void main() {
  testWidgets(
      'Sound stays open and keeps its draft across phone and tablet layouts',
      (tester) async {
    configure(tester, const Size(393, 852));
    await tester.pumpWidget(const NavigationFixture());
    await openPage(tester, 'Sound');
    expect(find.byType(CockpitDock), findsOneWidget);
    final preview = find.byType(SoundPreview);
    final hardware = find.widgetWithText(CockpitPanel, 'JXL sound');
    expect(tester.getTopLeft(preview).dy,
        greaterThan(tester.getTopLeft(hardware).dy));
    final unlock = find.text('Set up while parked');
    await tester.ensureVisible(unlock);
    await tester.tap(unlock);
    await tester.pumpAndSettle();
    await tester.tap(find.text('I’m parked'));
    await tester.pumpAndSettle();
    final bass = tester.widget<Slider>(
        find.descendant(of: preview, matching: find.byType(Slider)).first);
    bass.onChanged!(-6);
    await tester.pump();
    tester.view.physicalSize = const Size(1180, 820);
    await tester.pumpAndSettle();
    expect(find.byType(CockpitRail), findsOneWidget);
    expect(tester.getTopLeft(preview).dx,
        greaterThan(tester.getTopLeft(hardware).dx));
    expect(tester.getTopLeft(preview).dy,
        closeTo(tester.getTopLeft(hardware).dy, 1));
    expect(find.text('Bass · -6 dB'), findsOneWidget);
    tester.view.physicalSize = const Size(393, 852);
    await tester.pumpAndSettle();
    expect(find.text('Bass · -6 dB'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox());
  });
  testWidgets('paired simulation exposes remote sound controls without XT',
      (tester) async {
    configure(tester, const Size(960, 600));
    final link = CockpitLink()
      ..state = {
        'protocol': 2,
        'connected': false,
        'cockpitControls': {
          'mode': 'simulated',
          'schema': 1,
          'revision': 3,
          'controls': [
            {
              'id': 'preset',
              'group': 'sound',
              'label': 'Equalizer preset',
              'choices': ['Flat', 'Voice', 'Custom'],
              'min': 0,
              'max': 2,
              'value': 1
            },
            {
              'id': 'fade',
              'group': 'sound',
              'label': 'Fade',
              'choices': [],
              'min': -4,
              'max': 4,
              'value': 2
            }
          ]
        }
      };
    await tester.pumpWidget(NavigationFixture(link: link));
    await openPage(tester, 'Sound');
    expect(find.text('Simulated car · Companion'), findsOneWidget);
    expect(
        tester
            .widget<ChoiceChip>(find.widgetWithText(ChoiceChip, 'Voice'))
            .selected,
        isTrue);
    expect(
        tester
            .widget<ChoiceChip>(find.widgetWithText(ChoiceChip, 'Custom'))
            .onSelected,
        isNull);
    expect(find.text('Fade · 2'), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
    link.dispose();
  });
  testWidgets('listening controls require parked confirmation and start silent',
      (tester) async {
    configure(tester, const Size(1024, 768));
    await tester.pumpWidget(const NavigationFixture());
    await openPage(tester, 'Sound');
    expect(find.text('Hear mix'), findsNothing);
    final unlock = find.text('Set up while parked');
    await tester.ensureVisible(unlock);
    await tester.tap(unlock);
    await tester.pumpAndSettle();
    await tester.tap(find.text('I’m parked'));
    await tester.pumpAndSettle();
    expect(find.text('Stereo balance · Center'), findsOneWidget);
    expect(find.text('Hear neutral'), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
  });

  testWidgets(
      'manual pairing stays secondary and appearance restores after restart',
      (tester) async {
    configure(tester, const Size(390, 844));
    await tester.pumpWidget(const NavigationFixture());
    await tester.pumpAndSettle();
    await openPage(tester, 'Connection');
    expect(find.text('Scan QR Code'), findsOneWidget);
    expect(find.text('JXL IPv4 address'), findsNothing);
    await tester.tap(find.text('Enter details manually'));
    await tester.pumpAndSettle();
    expect(find.text('JXL IPv4 address'), findsOneWidget);
    await openPage(tester, 'Settings');
    final day = find.widgetWithText(ChoiceChip, 'Day');
    await tester.tap(day);
    await tester.pumpAndSettle();
    await tester.pumpWidget(const NavigationFixture(key: ValueKey('restart')));
    await tester.pumpAndSettle();
    expect(tester.widget<MaterialApp>(find.byType(MaterialApp)).themeMode,
        ThemeMode.light);
    await tester.pumpWidget(const SizedBox());
  });
  testWidgets('device music opens its picker only after parked confirmation',
      (tester) async {
    final calls = <Object?>[];
    configure(tester, const Size(1180, 820), musicCalls: calls);
    await tester.pumpWidget(const NavigationFixture());
    await openPage(tester, 'Media');
    final pick = find.text('Choose audio file');
    await tester.ensureVisible(pick);
    await tester.tap(pick);
    await tester.pumpAndSettle();
    expect(calls, isEmpty);
    await tester.tap(find.text('I’m parked'));
    await tester.pumpAndSettle();
    expect(calls, ['picker']);
    await tester.pumpWidget(const SizedBox());
  }, variant: TargetPlatformVariant.only(TargetPlatform.android));

  testWidgets('Android music shortcuts launch only the selected player',
      (tester) async {
    final calls = <Object?>[];
    configure(tester, const Size(1180, 820), musicCalls: calls);
    await tester.pumpWidget(const NavigationFixture());
    await tester.pumpAndSettle();
    for (final name in ['JioSaavn', 'Spotify']) {
      await tester.tap(find.widgetWithText(TextButton, name));
      await tester.pumpAndSettle();
    }
    expect(calls, ['JioSaavn', 'Spotify']);
    await tester.pumpWidget(const SizedBox());
  }, variant: TargetPlatformVariant.only(TargetPlatform.android));
  testWidgets('camera denial, duplicate detections and cancelled enrollment',
      (tester) async {
    configure(tester, const Size(1180, 820));
    final previous = MobileScannerPlatform.instance;
    MobileScannerPlatform.instance = DeniedCamera();
    addTearDown(() => MobileScannerPlatform.instance = previous);
    await tester.pumpWidget(const NavigationFixture());
    await tester.pumpAndSettle();
    await openPage(tester, 'Connection');
    await tester.tap(find.text('Scan QR Code'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Camera permission denied.'), findsOneWidget);
    final detect =
        tester.widget<MobileScanner>(find.byType(MobileScanner)).onDetect!;
    final capture = BarcodeCapture(barcodes: [
      Barcode(
          rawValue: jsonEncode({
        'protocol': 2,
        'version': 1,
        'expiresAt': DateTime.now().millisecondsSinceEpoch + 60000,
        'endpoint': 'https://10.0.0.2:8443/v2/enroll',
        'fingerprint': 'a' * 64,
        'token': 'b' * 32
      }))
    ]);
    detect(capture);
    detect(capture);
    await tester.pumpAndSettle();
    expect(find.text('Pair with JXL Companion?'), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();
    expect(find.text('Scan QR Code'), findsOneWidget);
    expect(find.text('Connecting'), findsNothing);
    await tester.pumpWidget(const SizedBox());
  });
  testWidgets('parked split workspace gestures and saved layout',
      (tester) async {
    configure(tester, const Size(1180, 820));
    await tester.pumpWidget(const CockpitApp());
    await tester.pumpAndSettle();
    await exerciseSplit(tester, () async {
      await tester.pumpAndSettle();
    }, () async {
      await tester.pumpWidget(const CockpitApp(key: ValueKey('restored')));
    });
    await tester.pumpWidget(const SizedBox());
  });
  for (final viewport in <(String, Size)>[
    ('phone-portrait', const Size(390, 844)),
    ('phone-landscape', const Size(852, 393)),
    ('compact-tablet', const Size(960, 600)),
    ('mini-tablet', const Size(1133, 744)),
    ('air-tablet', const Size(1180, 820)),
    ('large-tablet', const Size(1376, 1032)),
  ]) {
    testWidgets('all pages fit on ${viewport.$1}', (tester) async {
      configure(tester, viewport.$2);
      await tester.pumpWidget(const NavigationFixture());
      await tester.pumpAndSettle();
      await capture(tester, '${viewport.$1}-night-Home');
      for (final entry in _pages.entries.skip(1)) {
        await openPage(tester, entry.key);
        final heading = find.text(entry.value);
        if (entry.key == 'Media') {
          final mediaPage = find.byKey(const PageStorageKey('page-media'));
          expect(mediaPage, findsOneWidget);
          final scrollable =
              find.descendant(of: mediaPage, matching: find.byType(Scrollable));
          await tester.scrollUntilVisible(heading, 120, scrollable: scrollable);
          expect(heading.hitTestable(), findsOneWidget);
          await tester.scrollUntilVisible(
              find.widgetWithText(OutlinedButton, 'FM radio'), -120,
              scrollable: scrollable);
          await tester.pumpAndSettle();
        } else {
          expect(heading, findsWidgets);
        }
        expect(tester.takeException(), isNull, reason: entry.key);
        await capture(tester, '${viewport.$1}-night-${entry.key}');
      }
      await openPage(tester, 'Settings');
      final theme = find.widgetWithText(ChoiceChip, 'Day');
      await tester.ensureVisible(theme);
      await tester.tap(theme);
      await tester.pumpAndSettle();
      expect(tester.widget<ChoiceChip>(theme).selected, isTrue);
      for (final entry in _pages.entries) {
        await openPage(tester, entry.key);
        expect(tester.takeException(), isNull, reason: 'Day ${entry.key}');
        await capture(tester, '${viewport.$1}-day-${entry.key}');
      }
      await tester.pumpWidget(const SizedBox());
    });
  }

  testWidgets('standalone, verified state, reconnect and error handling',
      (tester) async {
    configure(tester, const Size(852, 393));
    final link = CockpitLink();
    addTearDown(link.dispose);
    await tester.pumpWidget(NavigationFixture(link: link));
    await tester.pumpAndSettle();
    expect(find.text('Ready to play'), findsOneWidget);
    expect(find.text('JXL volume unavailable'), findsOneWidget);
    expect(find.text('Pairing'), findsNothing);
    expect(
        find.widgetWithIcon(IconButton, Icons.add).evaluate().single.widget,
        isA<IconButton>()
            .having((button) => button.onPressed, 'onPressed', isNull));

    link.state = {
      'connected': true,
      'fresh': true,
      'level': 7,
      'muted': false,
      'authorization': 'trusted_session',
      'capabilities': [
        {'id': 'STEP_UP', 'available': true},
        {'id': 'MUTE', 'available': false},
      ],
    };
    link.connection = 'JXL connected';
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('JXL volume 7'), findsOneWidget);
    expect(
        find.widgetWithIcon(IconButton, Icons.add).evaluate().single.widget,
        isA<IconButton>()
            .having((button) => button.onPressed, 'onPressed', isNotNull));
    expect(find.byTooltip('Mute'), findsOneWidget);
    link.state = {'connected': false, 'fresh': false, 'level': 7};
    link.connection = 'XT reconnecting';
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('JXL volume unavailable'), findsOneWidget);
    expect(find.byTooltip('XT reconnecting'), findsOneWidget);
    link.connection = 'Pairing rejected';
    await tester.pump(const Duration(seconds: 1));
    expect(find.byTooltip('Pairing rejected'), findsOneWidget);
    await tester.tap(find.byTooltip('Pairing rejected'));
    await tester.pumpAndSettle();
    expect(find.text('Parked use only'), findsOneWidget);
    expect(find.text('Pairing'), findsNothing);
    await tester.tap(find.text('I’m parked'));
    await tester.pumpAndSettle();
    expect(find.text('Pairing'), findsOneWidget);
    await tester.pumpWidget(const SizedBox());
  });
}
