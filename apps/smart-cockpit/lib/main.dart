import 'dart:async';
import 'package:flutter/foundation.dart'
    show defaultTargetPlatform, TargetPlatform;
import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:obd_integration/obd.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import 'protocol.dart';
import 'remote_controls.dart';
import 'cockpit_capabilities.dart';
import 'cockpit_design.dart';
import 'layout/cockpit_shell.dart';
import 'split_dashboard.dart';
import 'sound_preview.dart';

void main() => runApp(const CockpitApp());

const _native = MethodChannel('dev.jxl.cockpit/platform');

class CockpitApp extends StatefulWidget {
  const CockpitApp({super.key, this.connection});

  final CockpitLink? connection;

  @override
  State<CockpitApp> createState() => _CockpitAppState();
}

class _CockpitAppState extends State<CockpitApp> with WidgetsBindingObserver {
  late final CockpitLink link;
  ThemeMode theme = ThemeMode.dark;
  int themeRevision = 0;

  Future<void> restoreTheme() async {
    final revision = themeRevision;
    try {
      final name = await _native.invokeMethod<String>('loadAppearance');
      if (!mounted || revision != themeRevision) return;
      for (final mode in ThemeMode.values) {
        if (mode.name == name) setState(() => theme = mode);
      }
    } on Exception {/* Keep the local theme if storage is unavailable. */}
  }

  Future<void> setAppearance(ThemeMode mode) async {
    themeRevision++;
    setState(() => theme = mode);
    try {
      await _native.invokeMethod<void>('saveAppearance', mode.name);
    } on Exception {
      showMessage('Appearance changed for this trip only.');
    }
  }

  CockpitPage page = CockpitPage.home;
  int frequency = 875;
  Map<dynamic, dynamic> media = {};
  Map<Metric, double?>? metrics;
  DateTime? lastVehicleRead;
  bool scanning = false, editing = false;
  DashLayout layout = const DashLayout();
  int layoutRevision = 0;
  Future<void> loadLayout() async {
    final revision = layoutRevision;
    try {
      final saved = await _native.invokeMethod<String>('loadLayout');
      if (mounted && revision == layoutRevision)
        setState(() => layout = DashLayout.decode(saved));
    } on PlatformException {
      return;
    } on MissingPluginException {
      return;
    }
  }

  Future<void> finishEditing() async {
    setState(() => editing = false);
    try {
      await _native.invokeMethod<void>('saveLayout', layout.encode());
    } on PlatformException {
      showMessage('Layout available for this session only.');
    } on MissingPluginException {
      showMessage('Layout available for this session only.');
    }
  }

  bool parked = false;
  final shortcuts = <String, String>{};
  bool savedPairing = false, pairingLoaded = false, scannerOpen = false;
  bool get canEnroll =>
      parked &&
      pairingLoaded &&
      !savedPairing &&
      !link.paired &&
      pairingStorageError == null;
  String? pairingStorageError;
  int pairingRevision = 0;
  DateTime now = DateTime.now();
  late final Timer clock;
  final ip = TextEditingController();
  final pin = TextEditingController();
  final token = TextEditingController();
  String? previewPlace;
  final destination = TextEditingController();
  final obdIp = TextEditingController();
  final obdPort = TextEditingController(text: '35000');

  @override
  void initState() {
    super.initState();
    link = widget.connection ??
        CockpitLink(
            discover: (name) =>
                _native.invokeMethod<String>('discoverCompanion', name));
    WidgetsBinding.instance.addObserver(this);
    link.addListener(_redraw);
    clock = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      setState(() => now = DateTime.now());
      if (now.second % 5 == 0 &&
          (page == CockpitPage.home || page == CockpitPage.media))
        unawaited(readMedia());
    });
    unawaited(readMedia());
    unawaited(restorePairing());
    unawaited(loadLayout());
    unawaited(restoreTheme());
    unawaited(loadShortcuts());
  }

  void _redraw() {
    if (mounted) setState(() {});
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      link.resume();
      unawaited(readMedia());
    } else if (state == AppLifecycleState.paused ||
        state == AppLifecycleState.detached) {
      link.suspend();
      parked = false;
      editing = false;
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    clock.cancel();
    link.removeListener(_redraw);
    if (widget.connection == null) link.dispose();
    for (final controller in [ip, pin, token, destination, obdIp, obdPort]) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> readMedia() async {
    try {
      final value =
          await _native.invokeMapMethod<dynamic, dynamic>('mediaState');
      if (mounted && value != null) setState(() => media = value);
    } on PlatformException {
      if (mounted) setState(() => media = {});
    } on MissingPluginException {
      if (mounted) setState(() => media = {});
    }
  }

  Future<void> platform(String method, [Object? argument]) async {
    try {
      await _native.invokeMethod<void>(method, argument);
      await readMedia();
    } on PlatformException catch (error) {
      showMessage(error.message ?? 'Action unavailable');
    } on MissingPluginException {
      showMessage('This platform adapter is unavailable.');
    }
  }

  void showMessage(String message) {
    if (mounted) {
      ScaffoldMessenger.of(_bodyContext)
          .showSnackBar(SnackBar(content: Text(message)));
    }
  }

  late BuildContext _bodyContext;

  void pair() {
    if (!canEnroll) return;
    try {
      final details =
          Pairing(ip.text.trim(), pin.text.trim(), token.text.trim());
      pairingRevision++;
      link.pair(details,
          onAuthenticated: (credential) => unawaited(savePairing(credential)));
      token.clear();
    } on FormatException catch (error) {
      showMessage(error.message);
    }
  }

  Future<void> scanPairingCode() async {
    if (!canEnroll || scannerOpen) return;
    scannerOpen = true;
    try {
      final raw =
          await Navigator.of(_bodyContext).push<String>(MaterialPageRoute(
        builder: (_) => const _PairingScanner(),
      ));
      if (raw == null || !mounted || !canEnroll) return;
      final value = Pairing.fromQr(raw);
      final accepted = await showDialog<bool>(
          context: _bodyContext,
          builder: (context) => AlertDialog(
                title: const Text('Pair with JXL Companion?'),
                content: Text(
                    'Connect securely to ${value.address} with certificate ${value.fingerprint}?'),
                actions: [
                  TextButton(
                      onPressed: () => Navigator.pop(context, false),
                      child: const Text('Cancel')),
                  FilledButton(
                      onPressed: () => Navigator.pop(context, true),
                      child: const Text('Continue'))
                ],
              ));
      if (accepted == true && mounted && canEnroll) {
        Pairing.fromQr(raw);
        ip.text = value.address;
        pin.text = value.fingerprint;
        token.text = value.token;
        pair();
      }
    } on FormatException catch (error) {
      showMessage(error.message);
    } finally {
      scannerOpen = false;
    }
  }

  Future<void> restorePairing() async {
    final revision = pairingRevision;
    try {
      final stored = await _native.invokeMethod<String>('loadPairing');
      if (!mounted || revision != pairingRevision || stored == null) return;
      final details = Pairing.fromStorage(stored);
      savedPairing = true;
      ip.text = details.address;
      pin.text = details.fingerprint;
      link.pair(details);
    } on Exception {
      if (mounted && revision == pairingRevision) {
        setState(
            () => pairingStorageError = 'Saved pairing could not be loaded.');
      }
    } finally {
      if (mounted) setState(() => pairingLoaded = true);
    }
  }

  Future<void> savePairing(Pairing details) async {
    final revision = pairingRevision;
    try {
      await _native.invokeMethod<void>(
          'savePairing', details.encodeForStorage());
      if (mounted && revision == pairingRevision) {
        setState(() {
          savedPairing = true;
          pairingStorageError = null;
        });
      }
    } on Exception {
      if (mounted && revision == pairingRevision) {
        setState(() => pairingStorageError =
            'Paired for this session. Secure storage was unavailable.');
      }
    }
  }

  Future<void> forgetPairing() async {
    pairingRevision++;
    link.disconnect();
    token.clear();
    try {
      await _native.invokeMethod<void>('forgetPairing');
      if (mounted)
        setState(() {
          savedPairing = false;
          pairingStorageError = null;
        });
    } on Exception {
      if (mounted)
        setState(
            () => pairingStorageError = 'Could not delete the saved pairing.');
    }
  }

  Future<void> readVehicle() async {
    final port = int.tryParse(obdPort.text.trim());
    if (!isPrivateIp(obdIp.text.trim()) ||
        port == null ||
        port < 1 ||
        port > 65535) {
      showMessage('Enter the private adapter IP and TCP port.');
      return;
    }
    setState(() {
      scanning = true;
      metrics = null;
    });
    try {
      final result = await readWifiObd(obdIp.text.trim(), port);
      if (mounted)
        setState(() {
          metrics = result;
          lastVehicleRead = DateTime.now();
        });
    } on Exception catch (error) {
      showMessage('OBD adapter unavailable: $error');
    } finally {
      if (mounted) setState(() => scanning = false);
    }
  }

  CockpitCapabilities get capabilities =>
      CockpitCapabilities(link.state, sending: link.sending);

  bool get simulatedReverse =>
      link.state?['cockpitControls'] is Map &&
      link.state?['cockpitControls']['mode'] == 'simulated';

  Widget reverseBanner(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Semantics(
        liveRegion: true,
        child: ColoredBox(
            color: colors.tertiaryContainer,
            child: Padding(
                padding:
                    const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                child: Row(children: [
                  Icon(Icons.directions_car_outlined,
                      color: colors.onTertiaryContainer),
                  const SizedBox(width: 8),
                  Flexible(
                      child: Text(
                          simulatedReverse
                              ? 'Simulation · Reverse engaged'
                              : 'Reverse engaged · Check JXL display',
                          style: TextStyle(
                              color: colors.onTertiaryContainer,
                              fontWeight: FontWeight.bold)))
                ]))));
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'Smart Cockpit',
      themeMode: theme,
      theme: cockpitTheme(Brightness.light),
      darkTheme: cockpitTheme(Brightness.dark),
      home: Builder(builder: (context) {
        _bodyContext = context;
        return CockpitShell(
            selected: page,
            onSelect: select,
            header: (context, view) => link.reverseEngaged == true
                ? reverseBanner(context)
                : header(context, view),
            audio: volumeBar,
            body: (context, view) {
              if (page == CockpitPage.home)
                return Padding(
                    padding: EdgeInsets.symmetric(
                        horizontal: view.gutter, vertical: 8),
                    child: SplitDashboard(
                        layout: layout,
                        editing: editing && parked,
                        onChange: (value) {
                          if (editing && parked)
                            setState(() {
                              layoutRevision++;
                              layout = value;
                            });
                        },
                        panel: dashboardPane));
              final sections = content(context);
              final maxWidth =
                  sections.any((section) => section is CockpitPanelPair)
                      ? 1320.0
                      : 840.0;
              return ListView(
                  key: PageStorageKey('page-${page.name}'),
                  padding: EdgeInsets.fromLTRB(
                      view.gutter, view.short ? 2 : 8, view.gutter, 14),
                  children: [
                    for (final section in sections)
                      Align(
                          alignment: Alignment.topCenter,
                          child: ConstrainedBox(
                              constraints: BoxConstraints(maxWidth: maxWidth),
                              child: SizedBox(
                                  width: double.infinity, child: section))),
                  ]);
            });
      }),
    );
  }

  void select(CockpitPage next) {
    if (editing && next != CockpitPage.home) unawaited(finishEditing());
    if (next == CockpitPage.connection || next == CockpitPage.settings) {
      requireParked(() => setState(() => page = next));
    } else {
      setState(() => page = next);
    }
    if (next == CockpitPage.media) unawaited(readMedia());
  }

  Future<void> requireParked(VoidCallback action) async {
    if (!parked) {
      final confirmed = await showDialog<bool>(
          context: _bodyContext,
          builder: (context) => AlertDialog(
                title: const Text('Parked use only'),
                content: const Text(
                    'Confirm the vehicle is parked before opening this control.'),
                actions: [
                  TextButton(
                      onPressed: () => Navigator.pop(context, false),
                      child: const Text('Cancel')),
                  FilledButton(
                      onPressed: () => Navigator.pop(context, true),
                      child: const Text('I’m parked')),
                ],
              ));
      if (!mounted || confirmed != true) return;
      setState(() => parked = true);
    }
    action();
  }

  void toggleLayout() {
    if (editing) {
      unawaited(finishEditing());
      return;
    }
    requireParked(() => setState(() {
          layoutRevision++;
          editing = true;
        }));
  }

  Widget header(BuildContext context, CockpitViewport view) {
    final short = view.short, wide = view.wide, gutter = view.gutter;
    final time =
        '${now.hour.toString().padLeft(2, '0')}:${now.minute.toString().padLeft(2, '0')}';
    final scheme = Theme.of(context).colorScheme;
    return Padding(
      padding:
          EdgeInsets.fromLTRB(gutter, short ? 3 : 12, gutter, short ? 3 : 10),
      child: Row(children: [
        Expanded(
            child: Text(
                page == CockpitPage.home
                    ? (view.width < 480 ? 'Cockpit' : 'Smart Cockpit')
                    : page.label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context)
                    .textTheme
                    .titleLarge
                    ?.copyWith(fontSize: short ? 19 : 23))),
        if (page == CockpitPage.home && wide)
          Tooltip(
              message: editing ? 'Save layout' : 'Edit layout',
              child: TextButton.icon(
                  onPressed: toggleLayout,
                  icon: Icon(editing
                      ? Icons.done
                      : Icons.dashboard_customize_outlined),
                  label: Text(editing ? 'Save layout' : 'Edit layout')))
        else if (page == CockpitPage.home)
          CockpitIconControl(
              label: editing ? 'Save layout' : 'Edit layout',
              icon: editing ? Icons.done : Icons.dashboard_customize_outlined,
              onPressed: toggleLayout),
        CockpitIconControl(
          label: link.connection,
          onPressed: () => select(CockpitPage.connection),
          icon: capabilities.connected
              ? Icons.link_rounded
              : Icons.link_off_rounded,
          color:
              capabilities.connected ? scheme.primary : scheme.onSurfaceVariant,
        ),
        if (wide) ...[
          Text(link.paired ? link.connection : 'Standalone',
              style: TextStyle(color: scheme.onSurfaceVariant)),
          const SizedBox(width: 18),
        ],
        if (wide && !short)
          Padding(
              padding: const EdgeInsets.only(right: 16),
              child:
                  Text(MaterialLocalizations.of(context).formatShortDate(now))),
        Text(time,
            style: Theme.of(context).textTheme.titleLarge?.copyWith(
                fontSize: short
                    ? 18
                    : wide
                        ? 36
                        : 22,
                fontFeatures: const [FontFeature.tabularFigures()])),
      ]),
    );
  }

  Widget volumeBar(BuildContext context, CockpitViewport view) {
    final gutter = view.gutter;
    final state = capabilities;
    final sim = RemoteControls.parse(link.state?['cockpitControls']);
    final volume = sim?.fields['volume'];
    final silent = sim?.fields['mute'];
    final label = volume != null
        ? '${sim!.simulated ? "Sim volume" : "JXL volume"} ${volume.value}${silent?.value == 1 ? " · Muted" : ""}'
        : state.level == null
            ? 'JXL volume unavailable'
            : state.muted == true
                ? '${state.level} · Muted'
                : 'JXL volume ${state.level}';
    final mute = state.muted == true ? 'UNMUTE' : 'MUTE';
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: scheme.surface,
      child: Padding(
        padding: EdgeInsets.symmetric(horizontal: gutter, vertical: 4),
        child: Row(children: [
          if (view.wide)
            Icon(Icons.volume_up_outlined, size: 21, color: scheme.primary),
          if (view.wide) const SizedBox(width: 8),
          Expanded(
              child: Text(label,
                  maxLines: 2, style: const TextStyle(fontSize: 14))),
          if (sim != null && volume != null && silent != null) ...[
            for (final choice in [
              (-1, Icons.remove, 'Volume down'),
              (1, Icons.add, 'Volume up')
            ])
              CockpitIconControl(
                  label: choice.$3,
                  icon: choice.$2,
                  primary: true,
                  onPressed: link.sending ||
                          (!sim.simulated && !state.fresh) ||
                          !volume.accepts(volume.value + choice.$1)
                      ? null
                      : () => link.setRemote(
                          sim.revision, 'volume', volume.value + choice.$1,
                          mode: sim.mode)),
            CockpitIconControl(
                label: silent.value == 1 ? 'Unmute' : 'Mute',
                icon: silent.value == 1 ? Icons.volume_off : Icons.volume_mute,
                primary: true,
                onPressed: link.sending ||
                        !silent.writable ||
                        (!sim.simulated && !state.fresh)
                    ? null
                    : () => link.setRemote(
                        sim.revision, 'mute', 1 - silent.value,
                        mode: sim.mode)),
          ] else ...[
            iconCommand('STEP_DOWN', 'Volume down', Icons.remove),
            iconCommand('STEP_UP', 'Volume up', Icons.add),
            iconCommand(
                mute,
                state.muted == true ? 'Unmute' : 'Mute',
                state.muted == true
                    ? Icons.volume_off_rounded
                    : Icons.volume_mute_rounded),
          ],
          if (view.width >= 480)
            SizedBox(
                height: 26,
                child: VerticalDivider(color: scheme.outlineVariant)),
          CockpitIconControl(
              label: "Sound",
              icon: Icons.tune,
              primary: true,
              onPressed: () => select(CockpitPage.sound)),
        ]),
      ),
    );
  }

  Widget iconCommand(String operation, String label, IconData icon) {
    return CockpitIconControl(
      label: label,
      icon: icon,
      primary: true,
      onPressed: capabilities.fresh &&
              (!(operation == 'MUTE' || operation == 'UNMUTE') ||
                  capabilities.muted != null) &&
              capabilities.allows(operation)
          ? () => link.command(operation)
          : null,
    );
  }

  Widget control(String op, String label, {int? tune}) {
    final read = op == 'VOLUME' || op == 'BT_STATUS';
    return OutlinedButton(
      onPressed: capabilities.allows(op, read: read)
          ? () => link.command(op, frequency: tune)
          : null,
      child: Text(label),
    );
  }

  Widget actions(List<Widget> items) => Wrap(
      spacing: CockpitSize.gap, runSpacing: CockpitSize.gap, children: items);

  Widget action(IconData icon, String label, VoidCallback callback,
          {bool primary = false}) =>
      OutlinedButton.icon(
        onPressed: callback,
        icon: Icon(icon, size: 19),
        label: Text(label),
        style: primary
            ? OutlinedButton.styleFrom(
                minimumSize: const Size.square(CockpitSize.primary))
            : null,
      );

  Widget music(BuildContext context, {bool compact = false, double? height}) {
    final title = media['title']?.toString();
    final artist = media['artist']?.toString();
    final hasTrack = title != null && title.isNotEmpty;
    final artwork = media['artwork'];
    final position = media['position'];
    final duration = media['duration'];
    final scheme = Theme.of(context).colorScheme;
    final size = compact
        ? 48.0
        : height != null && height >= 250
            ? 108.0
            : 70.0;
    return CockpitPanel(
        title: 'Now playing',
        icon: Icons.graphic_eq_rounded,
        compact: compact,
        minimumHeight: height ?? (compact ? 166 : 214),
        children: [
          Row(children: [
            ClipRRect(
                borderRadius: BorderRadius.circular(12),
                child: SizedBox.square(
                    dimension: size,
                    child: artwork is Uint8List
                        ? Image.memory(artwork,
                            fit: BoxFit.cover,
                            errorBuilder: (context, error, stackTrace) => Icon(
                                Icons.music_note_rounded,
                                color: scheme.primary))
                        : const ColoredBox(
                            color: Color(0xff172626),
                            child: CustomPaint(painter: RecordSleeve())))),
            const SizedBox(width: 12),
            Expanded(
                child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                  if (media['source'] is String)
                    Text(media['source'] as String,
                        style: Theme.of(context).textTheme.labelMedium),
                  Text(hasTrack ? title : 'Choose your music',
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context)
                          .textTheme
                          .titleLarge
                          ?.copyWith(fontSize: compact ? 18 : null)),
                  if (artist != null && artist.isNotEmpty)
                    Text(artist, maxLines: 1, overflow: TextOverflow.ellipsis),
                ])),
          ]),
          CockpitPlaybackProgress(position: position, duration: duration),
          const SizedBox(height: 8),
          actions([
            if (media['controllable'] == true) ...[
              if (media['canPrevious'] == true)
                mediaButton('previous', Icons.skip_previous, 'Previous track'),
              if (media['canToggle'] == true)
                mediaButton(
                    'toggle',
                    media['playing'] == true ? Icons.pause : Icons.play_arrow,
                    media['playing'] == true ? 'Pause' : 'Play'),
              if (media['canNext'] == true)
                mediaButton('next', Icons.skip_next, 'Next track'),
            ],
            if (defaultTargetPlatform == TargetPlatform.android ||
                defaultTargetPlatform == TargetPlatform.iOS)
              FilledButton.icon(
                  onPressed: () => requireParked(() => platform('pickMusic')),
                  icon: const Icon(Icons.library_music_outlined),
                  label: Text(androidMusic
                      ? 'Choose audio file'
                      : 'Choose from library')),
          ]),
          const Divider(height: 24),
          actions(musicLaunchers()),
        ]);
  }

  bool get androidMusic => defaultTargetPlatform == TargetPlatform.android;
  List<Widget> musicLaunchers() => [
        for (final name
            in androidMusic ? ['JioSaavn', 'Spotify'] : ['Music app'])
          TextButton.icon(
              onPressed: () =>
                  platform('openMusic', androidMusic ? name : null),
              icon: const Icon(Icons.open_in_new),
              label: Text(name)),
      ];

  Widget mediaButton(String command, IconData icon, String label) =>
      CockpitIconControl(
        label: label,
        icon: icon,
        primary: true,
        onPressed: () => platform('mediaControl', command),
      );

  Widget navigation(
          {bool dashboard = false, bool compact = false, double? height}) =>
      CockpitPanel(
        title: 'Navigation',
        icon: Icons.near_me_outlined,
        compact: compact,
        minimumHeight: height ?? (dashboard ? (compact ? 166 : 214) : 0),
        children: [
          if (!dashboard && parked) ...[
            field(destination, 'Destination',
                onSubmitted: (_) => previewDestination(destination.text)),
            const SizedBox(height: 8),
          ],
          actions([
            for (final entry in shortcuts.entries)
              action(
                  entry.key == 'Home'
                      ? Icons.home_outlined
                      : Icons.work_outline,
                  entry.key,
                  () => previewDestination(entry.value),
                  primary: true),
            if (dashboard)
              action(Icons.search, 'Destination',
                  () => select(CockpitPage.navigation), primary: true)
            else if (!parked)
              action(
                  Icons.search, 'Enter destination', () => requireParked(() {}),
                  primary: true)
            else
              FilledButton.icon(
                  onPressed: () => previewDestination(destination.text),
                  icon: const Icon(Icons.place_outlined),
                  label: const Text('Preview destination')),
          ]),
          if (!dashboard && previewPlace != null) ...[
            const SizedBox(height: 12),
            Text(previewPlace!, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            ClipRRect(
                borderRadius: BorderRadius.circular(16),
                child: SizedBox(
                    height: (MediaQuery.sizeOf(context).height * .42)
                        .clamp(180, 400)
                        .toDouble(),
                    child: defaultTargetPlatform == TargetPlatform.iOS
                        ? UiKitView(
                            key: ValueKey(previewPlace),
                            viewType: 'cockpit/destination',
                            creationParams: previewPlace,
                            creationParamsCodec: const StandardMessageCodec())
                        : AndroidView(
                            key: ValueKey(previewPlace),
                            viewType: 'cockpit/destination',
                            creationParams: previewPlace,
                            creationParamsCodec:
                                const StandardMessageCodec()))),
            const SizedBox(height: 8),
            action(Icons.open_in_new, 'Directions in Google Maps',
                () => goTo(previewPlace!)),
          ],
          if (dashboard && shortcuts.isEmpty) ...[
            const SizedBox(height: 6),
            const Text('Directions open in Google Maps.'),
          ],
        ],
      );

  void previewDestination(String input) {
    final place = input.trim();
    if (place.isEmpty || place.length > 250) {
      showMessage('Enter a destination of up to 250 characters.');
      return;
    }
    if (!androidMusic && defaultTargetPlatform != TargetPlatform.iOS) {
      goTo(place);
      return;
    }
    FocusManager.instance.primaryFocus?.unfocus();
    setState(() {
      previewPlace = place;
      page = CockpitPage.navigation;
    });
  }

  void goTo(String destinationText) {
    final route = destinationText.trim();
    if (route.isEmpty) {
      showMessage('Enter a destination first.');
      return;
    }
    unawaited(platform('navigate', route));
  }

  Widget dashboardPane(DashPane pane) =>
      LayoutBuilder(builder: (context, bounds) {
        final theme = Theme.of(context);
        final mediaPane = pane == DashPane.media;
        final art = media['artwork'];
        final clockText = TimeOfDay.fromDateTime(now).format(context);
        final title = switch (pane) {
          DashPane.media => media['title']?.toString().trim().isNotEmpty == true
              ? media['title'].toString()
              : 'Ready to play',
          DashPane.navigation => 'Where to?',
          DashPane.vehicle => metrics?.values.any((v) => v != null) == true
              ? 'Last manual read'
              : 'No OBD readings',
          DashPane.clock => clockText,
        };
        final ink = mediaPane ? Colors.white : theme.colorScheme.onSurface;
        final inset = bounds.maxWidth < 260 ? 12.0 : 22.0;
        final typography = TextStyle(
            color: ink,
            fontSize: (bounds.maxWidth * (pane == DashPane.clock ? 0.2 : 0.102))
                .clamp(25, 82),
            height: 1.03,
            fontWeight: FontWeight.w600,
            letterSpacing: -1.3);
        return Stack(fit: StackFit.expand, children: [
          if (mediaPane) ...[
            const ColoredBox(color: Color(0xff172626)),
            Positioned.fill(
                bottom: bounds.maxHeight * .34,
                child: RepaintBoundary(
                    child: art is Uint8List && art.isNotEmpty
                        ? Image.memory(art,
                            fit: BoxFit.cover,
                            gaplessPlayback: true,
                            errorBuilder: (_, __, ___) =>
                                const CustomPaint(painter: RecordSleeve()))
                        : const CustomPaint(painter: RecordSleeve()))),
          ] else if (pane == DashPane.navigation)
            Positioned.fill(
                child: RepaintBoundary(
                    child: CustomPaint(
                        painter: AtlasContours(theme.colorScheme.primary)))),
          if (pane == DashPane.navigation)
            Positioned(
                top: inset,
                right: inset,
                child: SizedBox.square(
                    dimension: (bounds.maxHeight * .3)
                        .clamp(40, bounds.maxWidth < 280 ? 70 : 180),
                    child: CustomPaint(
                        painter: CompassMark(theme.colorScheme.primary)))),
          SingleChildScrollView(
              child: ConstrainedBox(
                  constraints: BoxConstraints(minHeight: bounds.maxHeight),
                  child: Padding(
                      padding: EdgeInsets.all(inset),
                      child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Align(
                                alignment: Alignment.centerLeft,
                                child: DecoratedBox(
                                    decoration: BoxDecoration(
                                        color: mediaPane
                                            ? const Color(0xff172626)
                                            : theme.colorScheme.surface,
                                        borderRadius:
                                            BorderRadius.circular(24)),
                                    child: Padding(
                                        padding: const EdgeInsets.symmetric(
                                            horizontal: 12, vertical: 8),
                                        child: Row(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              Icon(
                                                  switch (pane) {
                                                    DashPane.media =>
                                                      Icons.album_outlined,
                                                    DashPane.navigation =>
                                                      Icons.explore_outlined,
                                                    DashPane.vehicle =>
                                                      Icons.speed,
                                                    DashPane.clock =>
                                                      Icons.schedule
                                                  },
                                                  color: mediaPane
                                                      ? const Color(0xffa4d6bd)
                                                      : theme
                                                          .colorScheme.primary,
                                                  size: 18),
                                              const SizedBox(width: 8),
                                              Text(pane.title,
                                                  style: TextStyle(
                                                      color: ink,
                                                      fontWeight:
                                                          FontWeight.w600))
                                            ])))),
                            Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  DecoratedBox(
                                      decoration: BoxDecoration(
                                          color: mediaPane
                                              ? const Color(0xff172626)
                                              : theme.colorScheme.surface,
                                          borderRadius:
                                              BorderRadius.circular(8)),
                                      child: Text(title,
                                          maxLines: 2,
                                          overflow: TextOverflow.ellipsis,
                                          style: typography)),
                                  if (mediaPane &&
                                      (media['artist']?.toString().isNotEmpty ??
                                          false))
                                    Text(media['artist'].toString(),
                                        style: TextStyle(
                                            color: ink, fontSize: 18)),
                                  if (pane == DashPane.clock)
                                    Text(
                                        MaterialLocalizations.of(context)
                                            .formatFullDate(now),
                                        style: theme.textTheme.titleMedium),
                                  const SizedBox(height: 12),
                                  if (mediaPane)
                                    Theme(
                                        data: cockpitTheme(Brightness.dark),
                                        child: Builder(
                                            builder: (context) => Column(
                                                    crossAxisAlignment:
                                                        CrossAxisAlignment
                                                            .start,
                                                    children: [
                                                      CockpitPlaybackProgress(
                                                          position:
                                                              media['position'],
                                                          duration: media[
                                                              'duration']),
                                                      Wrap(
                                                          spacing: 6,
                                                          runSpacing: 4,
                                                          crossAxisAlignment:
                                                              WrapCrossAlignment
                                                                  .center,
                                                          children: [
                                                            if (media[
                                                                    'controllable'] ==
                                                                true) ...[
                                                              if (media[
                                                                      'canPrevious'] ==
                                                                  true)
                                                                mediaButton(
                                                                    'previous',
                                                                    Icons
                                                                        .skip_previous,
                                                                    'Previous track'),
                                                              if (media[
                                                                      'canToggle'] ==
                                                                  true)
                                                                mediaButton(
                                                                    'toggle',
                                                                    media['playing'] ==
                                                                            true
                                                                        ? Icons
                                                                            .pause
                                                                        : Icons
                                                                            .play_arrow,
                                                                    media['playing'] ==
                                                                            true
                                                                        ? 'Pause'
                                                                        : 'Play'),
                                                              if (media[
                                                                      'canNext'] ==
                                                                  true)
                                                                mediaButton(
                                                                    'next',
                                                                    Icons
                                                                        .skip_next,
                                                                    'Next track')
                                                            ],
                                                            ...musicLaunchers()
                                                          ])
                                                    ]))),
                                  if (pane == DashPane.navigation ||
                                      pane == DashPane.clock)
                                    Wrap(spacing: 8, runSpacing: 6, children: [
                                      FilledButton.icon(
                                          onPressed: () =>
                                              select(CockpitPage.navigation),
                                          icon: const Icon(
                                              Icons.near_me_outlined),
                                          label: const Text('Destination')),
                                      for (final name in ['Home', 'Work'])
                                        TextButton.icon(
                                            style: TextButton.styleFrom(
                                                minimumSize:
                                                    const Size(56, 56)),
                                            onPressed: () {
                                              final place = shortcuts[name];
                                              if (place == null) {
                                                requireParked(
                                                    () => editShortcut(name));
                                              } else {
                                                previewDestination(place);
                                              }
                                            },
                                            icon: Icon(name == 'Home'
                                                ? Icons.home_outlined
                                                : Icons.work_outline),
                                            label: Text(shortcuts
                                                    .containsKey(name)
                                                ? name
                                                : 'Set ${name.toLowerCase()}')),
                                    ]),
                                  if (pane == DashPane.vehicle) ...[
                                    if (metrics != null)
                                      Wrap(
                                          spacing: 14,
                                          runSpacing: 8,
                                          children: [
                                            for (final m in Metric.values)
                                              if (metrics![m] != null)
                                                CockpitTelemetryValue(
                                                    label: m.label,
                                                    value:
                                                        '${metrics![m]!.toStringAsFixed(m == Metric.voltage ? 2 : 0)} ${m.unit}')
                                          ]),
                                    TextButton(
                                        onPressed: () =>
                                            select(CockpitPage.vehicle),
                                        child: const Text('Vehicle dashboard'))
                                  ]
                                ])
                          ]))))
        ]);
      });

  Widget radioShortcut() => Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Align(
          alignment: AlignmentDirectional.centerStart,
          child: action(Icons.radio_outlined, 'FM radio',
              () => select(CockpitPage.radio))));

  List<Widget> content(BuildContext context) {
    final state = link.state;
    final result = link.requestError ?? state?['result']?.toString();
    final sim = RemoteControls.parse(state?['cockpitControls']);
    final group = const {
      CockpitPage.media: 'media',
      CockpitPage.sound: 'sound',
      CockpitPage.radio: 'radio',
      CockpitPage.vehicle: 'vehicle'
    }[page];
    if (sim != null && group != null && page != CockpitPage.vehicle) {
      final remotePanel = RemoteControlPanel(
          model: sim,
          group: group,
          busy: link.sending || (!sim.simulated && !capabilities.fresh),
          error: link.requestError,
          send: (id, value) =>
              link.setRemote(sim.revision, id, value, mode: sim.mode));
      return [
        if (page == CockpitPage.media) radioShortcut(),
        if (page == CockpitPage.media)
          CockpitPanelPair(primary: music(context), secondary: remotePanel)
        else
          remotePanel,
      ];
    }
    switch (page) {
      case CockpitPage.media:
        return [
          radioShortcut(),
          CockpitPanelPair(
              primary: music(context),
              secondary: CockpitPanel(
                  title: 'Bluetooth audio',
                  icon: Icons.bluetooth_rounded,
                  children: [
                    const Text(
                        'Wi-Fi control is separate from media audio. The connected Bluetooth device has not been verified.'),
                    if (state?['bluetooth'] case final String reading)
                      Text('Last JXL observation · $reading'),
                    actions([
                      if (capabilities.supports('BT_STATUS'))
                        control('BT_STATUS', 'Read Bluetooth status'),
                      if (capabilities.supports('BT_TOGGLE'))
                        control('BT_TOGGLE', 'JXL play/pause'),
                      if (capabilities.supports('BT_NEXT'))
                        control('BT_NEXT', 'JXL next'),
                      if (capabilities.supports('BT_PREVIOUS'))
                        control('BT_PREVIOUS', 'JXL previous'),
                    ]),
                  ])),
        ];
      case CockpitPage.navigation:
        return [navigation()];
      case CockpitPage.sound:
        return [
          CockpitPanelPair(
              primary:
                  CockpitPanel(title: 'JXL sound', icon: Icons.tune, children: [
                if (capabilities.connected) ...[
                  Text(state?['androidMedia']?.toString() ??
                      'Android media volume unavailable'),
                  if (capabilities.supports('VOLUME'))
                    control('VOLUME', 'Refresh volume'),
                  if (capabilities.supports('RESTORE'))
                    control('RESTORE', 'Restore baseline'),
                ] else
                  const Text('JXL hardware controls require a connection.'),
                const SizedBox(height: 8),
                const Text(
                    'JXL equalizer presets, speaker balance and front/rear fade have no verified remote control.'),
                if (link.requestError != null) Text(link.requestError!),
              ]),
              secondary: SoundPreview(
                  parked: parked, unlock: () => requireParked(() {}))),
          const SizedBox(height: 12),
          CockpitPanel(
              title: 'Music app sound settings',
              icon: Icons.library_music_outlined,
              children: [
                const Text(
                    'For streaming music, use the playback settings available in your music app.'),
                Wrap(spacing: 12, runSpacing: 8, children: [
                  for (final player
                      in defaultTargetPlatform == TargetPlatform.android
                          ? ['JioSaavn', 'Spotify']
                          : ['Apple Music'])
                    TextButton.icon(
                        onPressed: () => requireParked(() => platform(
                            'openMusic',
                            defaultTargetPlatform == TargetPlatform.android
                                ? player
                                : null)),
                        icon: const Icon(Icons.open_in_new),
                        label: Text('Open $player')),
                ]),
              ]),
        ];
      case CockpitPage.radio:
        return [
          CockpitPanel(
              title: 'FM radio',
              icon: Icons.radio_outlined,
              children: [
                const Text('Remote station readback is unavailable.'),
                if (!capabilities.supports('FM_TUNE'))
                  const Text('Remote tuning is unavailable.')
                else ...[
                  DropdownButton<int>(
                      value: frequency,
                      menuMaxHeight: 300,
                      items: List.generate(206, (index) {
                        final value = 875 + index;
                        return DropdownMenuItem(
                            value: value,
                            child:
                                Text('${(value / 10).toStringAsFixed(1)} MHz'));
                      }),
                      onChanged: (value) {
                        if (value != null) setState(() => frequency = value);
                      }),
                  control('FM_TUNE', 'Tune selected frequency',
                      tune: frequency),
                ],
                for (final entry in const {
                  'FM_SEEK_DOWN': 'Seek down',
                  'FM_SEEK_UP': 'Seek up',
                  'FM_PREVIOUS': 'Previous preset or seek',
                  'FM_NEXT': 'Next preset or seek'
                }.entries)
                  if (capabilities.supports(entry.key))
                    control(entry.key, entry.value),
                if (link.requestError != null) Text(link.requestError!),
              ])
        ];
      case CockpitPage.vehicle:
        return [
          if (sim != null)
            RemoteControlPanel(
                model: sim,
                group: 'vehicle',
                busy: link.sending || (!sim.simulated && !capabilities.fresh),
                error: link.requestError,
                send: (id, value) =>
                    link.setRemote(sim.revision, id, value, mode: sim.mode)),
          if (!simulatedReverse)
            Text(switch (link.reverseEngaged) {
              true => 'JXL reverse signal · Engaged',
              false => 'JXL reverse signal · Inactive',
              null => 'JXL reverse signal · Unknown'
            }),
          CockpitPanelPair(
              primary: vehicleReadings(),
              secondary: CockpitPanel(
                  title: 'Wi-Fi OBD adapter',
                  icon: Icons.wifi,
                  children: [
                    if (!parked)
                      action(Icons.settings_ethernet, 'Configure adapter',
                          () => requireParked(() {}))
                    else ...[
                      field(obdIp, 'Adapter IPv4 address'),
                      field(obdPort, 'Adapter TCP port'),
                      FilledButton(
                          onPressed: scanning ? null : readVehicle,
                          child: Text(
                              scanning ? 'Reading…' : 'Read vehicle data')),
                    ],
                  ])),
        ];
      case CockpitPage.apps:
        return [
          CockpitPanel(
              title: 'Application shortcuts',
              icon: Icons.apps_rounded,
              children: [
                actions([
                  ...musicLaunchers(),
                  action(Icons.navigation_outlined, 'Google Maps directions',
                      () => select(CockpitPage.navigation)),
                ]),
              ])
        ];
      case CockpitPage.settings:
        return settings();
      case CockpitPage.connection:
        return connection(result);
      case CockpitPage.home:
        return const [];
    }
  }

  Widget vehicleReadings({bool compact = false}) => CockpitPanel(
        title: 'Vehicle telemetry',
        icon: Icons.directions_car_outlined,
        compact: compact,
        children: [
          if (metrics == null) const Text('No OBD readings.'),
          if (metrics != null) ...[
            Text(lastVehicleRead == null
                ? 'Last manual read'
                : 'Last manual read · ${TimeOfDay.fromDateTime(lastVehicleRead!).format(_bodyContext)}'),
            const SizedBox(height: 8),
            Wrap(spacing: 18, runSpacing: 10, children: [
              for (final metric in Metric.values)
                if (!compact || metrics![metric] != null)
                  CockpitTelemetryValue(
                    label: metric.label,
                    value: metrics![metric] == null
                        ? 'Unavailable'
                        : '${metrics![metric]!.toStringAsFixed(metric == Metric.voltage ? 2 : 0)} ${metric.unit}',
                  ),
            ]),
          ],
        ],
      );

  List<Widget> settings() => [
        if (!parked)
          action(Icons.lock_outline, 'Unlock parked settings',
              () => requireParked(() {}))
        else
          CockpitPanel(
              title: 'Display and shortcuts',
              icon: Icons.settings_outlined,
              children: [
                Wrap(spacing: 8, runSpacing: 6, children: [
                  for (final option in const [
                    (ThemeMode.light, Icons.light_mode_outlined, 'Day'),
                    (ThemeMode.dark, Icons.dark_mode_outlined, 'Night'),
                    (
                      ThemeMode.system,
                      Icons.brightness_auto_outlined,
                      'Device'
                    ),
                  ])
                    ChoiceChip(
                        label: Text(option.$3),
                        avatar: Icon(option.$2, size: 18),
                        selected: theme == option.$1,
                        onSelected: (_) => setAppearance(option.$1))
                ]),
                action(Icons.link_rounded, 'Connection',
                    () => select(CockpitPage.connection)),
                action(
                    Icons.dashboard_customize_outlined,
                    'Edit home layout',
                    () => setState(() {
                          page = CockpitPage.home;
                          layoutRevision++;
                          editing = true;
                        })),
                actions([
                  action(Icons.home_outlined, 'Edit Home destination',
                      () => editShortcut('Home')),
                  action(Icons.work_outline, 'Edit Work destination',
                      () => editShortcut('Work')),
                  if (!androidMusic || media['spotifyAvailable'] == true)
                    action(
                        Icons.music_note,
                        androidMusic ? 'Connect Spotify' : 'Music access',
                        () => platform('mediaAccess')),
                ]),
              ]),
      ];

  Future<void> loadShortcuts() async {
    try {
      final raw =
          await _native.invokeMethod<String>('loadDestinationShortcuts');
      if (raw == null || !mounted || shortcuts.isNotEmpty) return;
      final values = jsonDecode(raw);
      if (values is Map) {
        setState(() {
          for (final name in ['Home', 'Work']) {
            final value = values[name];
            if (value is String && value.isNotEmpty && value.length <= 250)
              shortcuts[name] = value;
          }
        });
      }
    } on Exception {
      // Destinations can still be entered for this trip.
    }
  }

  Future<void> editShortcut(String name) async {
    var location = shortcuts[name] ?? '';
    final result = await showDialog<String>(
        context: _bodyContext,
        builder: (context) => AlertDialog(
              title: Text('$name destination'),
              content: TextFormField(
                  initialValue: location,
                  autofocus: true,
                  maxLength: 250,
                  decoration:
                      const InputDecoration(labelText: 'Address or place'),
                  onChanged: (value) => location = value),
              actions: [
                TextButton(
                    onPressed: () => Navigator.pop(context),
                    child: const Text('Cancel')),
                FilledButton(
                    onPressed: () => Navigator.pop(context, location.trim()),
                    child: const Text('Save')),
              ],
            ));
    if (!mounted || result == null) return;
    setState(() {
      if (result.isEmpty) {
        shortcuts.remove(name);
      } else {
        shortcuts[name] = result;
      }
    });
    try {
      await _native.invokeMethod<void>(
          'saveDestinationShortcuts', jsonEncode(shortcuts));
    } on Exception {
      showMessage('Destination available for this trip only.');
    }
  }

  Future<void> confirmTrial(String operation, int expected) async {
    if (!parked) return;
    final ok = await showDialog<bool>(
        context: _bodyContext,
        builder: (context) => AlertDialog(
                title: const Text('Parked audio qualification'),
                content: Text(
                    'Confirm separate test approval, vehicle parked, stable FM or Bluetooth playback at safe loudness and current XT level $expected. Request $operation once. Stop on unexpected sound or readback.'),
                actions: [
                  TextButton(
                      onPressed: () => Navigator.pop(context, false),
                      child: const Text('Cancel')),
                  FilledButton(
                      onPressed: () => Navigator.pop(context, true),
                      child: const Text('Confirm once'))
                ]));
    if (mounted && parked && ok == true)
      await link.parkedTrial(operation, expected);
  }

  int? trialStation;
  Future<void> confirmRelay(String op, {int? station}) async {
    if (!parked) return;
    final fm = station != null;
    final ok = await showDialog<bool>(
        context: _bodyContext,
        builder: (context) => AlertDialog(
                title: Text(fm
                    ? 'Parked FM qualification'
                    : 'Parked Bluetooth qualification'),
                content: Text(fm
                    ? 'Confirm separate approval, safe listening level and active FM. Independently verify the original station ${(station / 10).toStringAsFixed(1)} MHz. Request $op once and observe the stock tuner and audio.'
                    : 'Confirm separate approval, safe Bluetooth playback and a visible phone media session. Request $op once. Check the actual track or play state on the phone.'),
                actions: [
                  TextButton(
                      onPressed: () => Navigator.pop(context, false),
                      child: const Text('Cancel')),
                  FilledButton(
                      onPressed: () => Navigator.pop(context, true),
                      child: const Text('Confirm once'))
                ]));
    if (mounted && parked && ok == true)
      await link.parkedRelay(op, observed: station);
  }

  Widget relayTrials(Map state, int baseline) {
    final idle = baseline == -1;
    final station = idle ? trialStation : baseline;
    return Column(children: [
      if (idle)
        DropdownButton<int>(
            value: trialStation,
            hint: const Text('Observed FM baseline'),
            menuMaxHeight: 260,
            items: [
              for (var n = 875; n <= 1080; n++)
                DropdownMenuItem(
                    value: n, child: Text('${(n / 10).toStringAsFixed(1)} MHz'))
            ],
            onChanged: (v) => setState(() => trialStation = v)),
      actions([
        if (idle)
          for (final item in const {
            'BT_NEXT': 'BT next',
            'BT_PREVIOUS': 'BT previous',
            'BT_TOGGLE': 'BT play/pause'
          }.entries)
            action(Icons.bluetooth, item.value, () => confirmRelay(item.key)),
        if (idle && station != null)
          for (final item in const {
            'FM_TUNE': 'Tune adjacent frequency',
            'FM_SEEK_UP': 'Seek up',
            'FM_SEEK_DOWN': 'Seek down',
            'FM_NEXT': 'Next preset or seek',
            'FM_PREVIOUS': 'Previous preset or seek'
          }.entries)
            action(Icons.radio, item.value,
                () => confirmRelay(item.key, station: station)),
        if (!idle)
          action(Icons.restore, 'Restore FM baseline',
              () => confirmRelay('RESTORE_FM', station: station)),
        if (!idle && state['fmRestoreAccepted'] == true)
          action(Icons.check, 'Confirm original station heard',
              () => confirmRelay('CONFIRM_FM', station: station))
      ])
    ]);
  }

  List<Widget> connection(String? result) {
    if (!parked)
      return [
        action(Icons.lock_outline, 'Unlock parked connection settings',
            () => requireParked(() {}))
      ];
    final state = link.state;
    return [
      CockpitPanel(title: 'Pairing', icon: Icons.link_rounded, children: [
        Text(link.connection),
        const SizedBox(height: 8),
        if (savedPairing &&
            link.paired &&
            state != null &&
            RemoteControls.parse(state['cockpitControls'])?.simulated !=
                true) ...[
          Text('Bluetooth audio setup',
              style: Theme.of(_bodyContext).textTheme.titleMedium),
          const Text(
              'Pair this phone or tablet with the JXL stereo for media audio. The connected Bluetooth device has not been verified.'),
          if (androidMusic)
            action(Icons.bluetooth, 'Open Bluetooth settings',
                () => platform('openBluetoothSettings'))
          else if (defaultTargetPlatform == TargetPlatform.iOS)
            const Text(
                'On this device, open Settings → Bluetooth and select the stereo.'),
          const SizedBox(height: 12),
        ],
        if (canEnroll) ...[
          const Text(
              'Join the same private network, then scan the code on JXL Companion.'),
          const SizedBox(height: 12),
          FilledButton.icon(
              onPressed: scanPairingCode,
              icon: const Icon(Icons.qr_code_scanner),
              label: const Text('Scan QR Code')),
          ExpansionTile(
              key: const PageStorageKey('manual-pairing'),
              title: const Text('Enter details manually'),
              children: [
                field(ip, 'JXL IPv4 address'),
                field(pin, 'Certificate fingerprint'),
                field(token, 'One-time enrollment code', obscure: true),
                Align(
                    alignment: Alignment.centerLeft,
                    child: OutlinedButton(
                        onPressed: pair, child: const Text('Connect'))),
              ]),
        ],
        actions([
          if (savedPairing && !link.paired)
            FilledButton(
                onPressed: restorePairing, child: const Text('Reconnect')),
          if (link.paired)
            OutlinedButton(
                onPressed: () {
                  pairingRevision++;
                  link.disconnect();
                },
                child: const Text('Disconnect')),
          if (savedPairing || pairingStorageError != null)
            OutlinedButton(
                onPressed: () async {
                  final forget = await showDialog<bool>(
                      context: _bodyContext,
                      builder: (ctx) => AlertDialog(
                              title: const Text('Forget this JXL?'),
                              content: const Text(
                                  'To pair again, revoke the saved controller on Companion and scan a new code.'),
                              actions: [
                                TextButton(
                                    onPressed: () => Navigator.pop(ctx, false),
                                    child: const Text('Cancel')),
                                FilledButton(
                                    onPressed: () => Navigator.pop(ctx, true),
                                    child: const Text('Forget')),
                              ]));
                  if (mounted && parked && forget == true)
                    await forgetPairing();
                },
                child: const Text('Forget pairing')),
        ]),
        if (pairingStorageError != null) Text(pairingStorageError!),
      ]),
      const SizedBox(height: 12),
      CockpitPanel(
          title: 'Troubleshooting',
          icon: Icons.build_outlined,
          children: [
            ExpansionTile(
                key: const PageStorageKey('engineering'),
                title: const Text('Engineering observations'),
                children: [
                  if (state?['fmTrialBaseline'] case final int fmBaseline)
                    if (capabilities.muted == false &&
                        (capabilities.level ?? 0) >= 2 &&
                        (capabilities.level ?? 8) <= 7 &&
                        state?['busy'] != true &&
                        !link.sending &&
                        state?['trialBaseline'] == -1)
                      relayTrials(state!, fmBaseline),
                  if (state?['trialBaseline'] case final int baseline)
                    if (capabilities.level case final int level)
                      if (capabilities.fresh &&
                          !link.sending &&
                          state?['busy'] != true)
                        actions([
                          if (baseline == -1 &&
                              state?['fmTrialBaseline'] == -1 &&
                              capabilities.muted == false &&
                              level >= 2 &&
                              level <= 7) ...[
                            action(Icons.add, 'Test one volume step',
                                () => confirmTrial('STEP_UP', level)),
                            action(Icons.volume_off, 'Test mute',
                                () => confirmTrial('MUTE', level))
                          ],
                          if (baseline >= 2 &&
                              state?['trialCanRestore'] == true)
                            action(Icons.restore, 'Restore trial baseline',
                                () => confirmTrial('RESTORE', level)),
                          if (baseline == level &&
                              capabilities.muted == false &&
                              state?['trialCanRestore'] == false)
                            action(Icons.check, 'Confirm recovered baseline',
                                () => confirmTrial('ACK_RESTORED', level))
                        ]),
                  if (state?['lastCommand'] case final Map command)
                    ListTile(
                        title: Text(
                            '${command['id'] == link.lastCommandId ? 'My command' : 'Last command'} · ${command['phase']}'),
                        subtitle: Text(
                            '${command['id']}\n${command['detail'] ?? ''}')),
                  ListTile(title: Text(result ?? 'No command result')),
                  ListTile(
                      title: Text(
                          'Reverse · ${state?['reverse'] ?? 'No event observed'}')),
                  ListTile(
                      title: Text(
                          'Power · ${state?['power'] ?? 'No event observed'}')),
                  const ListTile(
                      title: Text(
                          'Reverse video stays on the stock JXL display.')),
                  if (state?['events'] case final List<dynamic> events)
                    Padding(
                        padding: const EdgeInsets.all(12),
                        child: SelectableText(events
                            .map((event) => event.toString())
                            .join('\n'))),
                ]),
          ]),
    ];
  }

  Widget field(
    TextEditingController controller,
    String label, {
    bool obscure = false,
    ValueChanged<String>? onSubmitted,
  }) =>
      Padding(
          padding: const EdgeInsets.only(bottom: 8),
          child: TextField(
            key: PageStorageKey(label),
            controller: controller,
            obscureText: obscure,
            autocorrect: false,
            enableSuggestions: false,
            onSubmitted: onSubmitted,
            decoration: InputDecoration(labelText: label),
          ));
}

class _PairingScanner extends StatefulWidget {
  const _PairingScanner();
  @override
  State<_PairingScanner> createState() => _PairingScannerState();
}

class _PairingScannerState extends State<_PairingScanner> {
  final camera = MobileScannerController(formats: const [BarcodeFormat.qrCode]);
  bool returned = false;

  @override
  void dispose() {
    unawaited(camera.dispose());
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
      appBar: AppBar(title: const Text('Scan JXL pairing code')),
      body: MobileScanner(
          controller: camera,
          errorBuilder: (context, error) => Center(
              child: Text(error.errorCode ==
                      MobileScannerErrorCode.permissionDenied
                  ? 'Camera permission denied. Go back to enter the pairing details manually.'
                  : 'Camera unavailable. Go back to enter the pairing details manually.')),
          onDetect: (capture) {
            if (returned || ModalRoute.of(context)?.isCurrent != true) return;
            for (final barcode in capture.barcodes) {
              final raw = barcode.rawValue;
              if (raw == null) continue;
              returned = true;
              Navigator.pop(context, raw);
              return;
            }
          }));
}
