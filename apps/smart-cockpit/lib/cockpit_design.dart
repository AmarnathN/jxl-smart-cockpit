import 'package:material_ui/material_ui.dart';

abstract final class CockpitSize {
  static const primary = 56.0;
  static const secondary = 48.0;
  static const panelRadius = 18.0;
  static const controlRadius = 12.0;
  static const gap = 8.0;
  static const panelPadding = 18.0;
}

class CockpitIconControl extends StatelessWidget {
  const CockpitIconControl(
      {super.key,
      required this.icon,
      required this.label,
      required this.onPressed,
      this.primary = false,
      this.color});

  final IconData icon;
  final String label;
  final VoidCallback? onPressed;
  final bool primary;
  final Color? color;

  @override
  Widget build(BuildContext context) => SizedBox.square(
        dimension: primary ? CockpitSize.primary : CockpitSize.secondary,
        child: IconButton(
          tooltip: label,
          onPressed: onPressed,
          icon: Icon(icon, color: color),
          style: IconButton.styleFrom(visualDensity: VisualDensity.standard),
        ),
      );
}

class CockpitTelemetryValue extends StatelessWidget {
  const CockpitTelemetryValue(
      {super.key, required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => ConstrainedBox(
        constraints: const BoxConstraints(minWidth: 90),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(label),
          Text(value, style: Theme.of(context).textTheme.titleLarge),
        ]),
      );
}

ThemeData cockpitTheme(Brightness brightness) {
  final night = brightness == Brightness.dark;
  final accent = night ? const Color(0xff84bdb2) : const Color(0xff155e55);
  final background = night ? const Color(0xff14191c) : const Color(0xffeef1ef);
  final surface = night ? const Color(0xff20272a) : Colors.white;
  final scheme =
      ColorScheme.fromSeed(seedColor: accent, brightness: brightness).copyWith(
    primary: accent,
    onPrimary: night ? const Color(0xff102421) : Colors.white,
    surface: surface,
    surfaceContainer: night ? const Color(0xff283134) : const Color(0xffe2e9e5),
    onSurface: night ? const Color(0xfff1f5f3) : const Color(0xff182321),
    onSurfaceVariant: night ? const Color(0xffb3c0bf) : const Color(0xff465957),
    outlineVariant: night ? const Color(0xff394649) : const Color(0xffc0cbc4),
  );
  final base = ThemeData(colorScheme: scheme, useMaterial3: true);
  return base.copyWith(
    scaffoldBackgroundColor: background,
    textTheme: base.textTheme
        .copyWith(
          headlineMedium: const TextStyle(
              fontSize: 32,
              height: 1.1,
              fontWeight: FontWeight.w600,
              letterSpacing: -1),
          titleLarge: const TextStyle(
              fontSize: 23, height: 1.2, fontWeight: FontWeight.w600),
          bodyMedium: const TextStyle(fontSize: 15, height: 1.35),
        )
        .apply(bodyColor: scheme.onSurface, displayColor: scheme.onSurface),
    filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
      minimumSize: const Size.square(CockpitSize.primary),
      visualDensity: VisualDensity.standard,
      shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(CockpitSize.controlRadius)),
    )),
    outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
      minimumSize: const Size.square(CockpitSize.secondary),
      visualDensity: VisualDensity.standard,
      shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(CockpitSize.controlRadius)),
    )),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(
        minimumSize: const Size.square(CockpitSize.secondary),
        visualDensity: VisualDensity.standard,
      ),
    ),
    inputDecorationTheme: const InputDecorationTheme(
      filled: true,
      border: OutlineInputBorder(),
    ),
  );
}

class CockpitPanel extends StatelessWidget {
  const CockpitPanel(
      {super.key,
      required this.title,
      required this.icon,
      required this.children,
      this.minimumHeight = 0,
      this.compact = false});

  final String title;
  final IconData icon;
  final List<Widget> children;
  final double minimumHeight;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    return ConstrainedBox(
      constraints: BoxConstraints(minHeight: minimumHeight),
      child: Material(
        color: scheme.surface,
        shape: RoundedRectangleBorder(
            side: BorderSide(color: scheme.outlineVariant),
            borderRadius: BorderRadius.circular(CockpitSize.panelRadius)),
        child: Padding(
          padding: EdgeInsets.all(
              compact ? CockpitSize.controlRadius : CockpitSize.panelPadding),
          child:
              Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Row(children: [
              Icon(icon, size: 20, color: scheme.primary),
              const SizedBox(width: 10),
              Expanded(child: Text(title, style: theme.textTheme.titleMedium)),
            ]),
            SizedBox(height: compact ? 9 : 14),
            ...children,
          ]),
        ),
      ),
    );
  }
}

class CockpitRail extends StatelessWidget {
  const CockpitRail(
      {super.key,
      required this.items,
      required this.selected,
      required this.onSelect,
      required this.compact});

  final List<(String, IconData)> items;
  final int selected;
  final ValueChanged<int> onSelect;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: scheme.surface,
      child: SizedBox(
        width: compact ? 58 : 82,
        child: Column(children: [
          SizedBox(
              height: compact ? 44 : 64,
              child: Center(
                  child: Icon(Icons.directions_car_filled_rounded,
                      color: scheme.primary))),
          Expanded(
              child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(5, 0, 5, 8),
            child: Column(
                children: List.generate(items.length, (i) {
              final active = selected == i;
              final item = items[i];
              return Padding(
                padding: const EdgeInsets.only(bottom: 4),
                child: Tooltip(
                  message: item.$1,
                  child: Semantics(
                    button: true,
                    selected: active,
                    label: item.$1,
                    child: InkWell(
                      key: ValueKey('nav-${item.$1}'),
                      borderRadius: BorderRadius.circular(12),
                      onTap: () => onSelect(i),
                      child: Ink(
                        width: double.infinity,
                        height: compact
                            ? CockpitSize.secondary
                            : CockpitSize.primary,
                        decoration: BoxDecoration(
                            color: active
                                ? scheme.surfaceContainer
                                : Colors.transparent,
                            borderRadius: BorderRadius.circular(12)),
                        child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Icon(item.$2,
                                  size: 22,
                                  color: active
                                      ? scheme.primary
                                      : scheme.onSurfaceVariant),
                              if (!compact)
                                Text(item.$1,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: TextStyle(
                                        fontSize: 11,
                                        color: active
                                            ? scheme.primary
                                            : scheme.onSurfaceVariant)),
                            ]),
                      ),
                    ),
                  ),
                ),
              );
            })),
          )),
        ]),
      ),
    );
  }
}

/// Compact portrait navigation keeps the dashboard's full width available.
class CockpitDock extends StatelessWidget {
  const CockpitDock(
      {super.key,
      required this.items,
      required this.selected,
      required this.onSelect});
  final List<(String, IconData)> items;
  final int selected;
  final ValueChanged<int> onSelect;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Material(
        color: colors.surface,
        child: SafeArea(
            top: false,
            child: Row(children: [
              for (var i = 0; i < items.length; i++)
                Expanded(
                    child: Semantics(
                        button: true,
                        selected: selected == i,
                        child: InkWell(
                            key: ValueKey('nav-${items[i].$1}'),
                            onTap: () => onSelect(i),
                            child: Padding(
                                padding:
                                    const EdgeInsets.symmetric(vertical: 5),
                                child: Column(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Container(
                                          width: 46,
                                          height: 30,
                                          alignment: Alignment.center,
                                          decoration: BoxDecoration(
                                              color: selected == i
                                                  ? colors.primaryContainer
                                                  : null,
                                              borderRadius:
                                                  BorderRadius.circular(16)),
                                          child: Icon(items[i].$2,
                                              size: 21,
                                              color: selected == i
                                                  ? colors.onPrimaryContainer
                                                  : colors.onSurfaceVariant)),
                                      Text(
                                          items[i].$1 == 'Navigation'
                                              ? 'Maps'
                                              : items[i].$1,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: TextStyle(
                                              fontSize: 11,
                                              fontWeight: selected == i
                                                  ? FontWeight.bold
                                                  : FontWeight.normal)),
                                    ])))))
            ])));
  }
}

class CockpitPlaybackProgress extends StatelessWidget {
  const CockpitPlaybackProgress(
      {super.key, required this.position, required this.duration});
  final Object? position, duration;

  String time(num milliseconds) {
    final seconds = milliseconds ~/ 1000;
    return '${seconds ~/ 60}:${(seconds % 60).toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    final length = duration, current = position;
    if (length is! num ||
        !length.isFinite ||
        length <= 0 ||
        current is! num ||
        !current.isFinite ||
        current < 0) return const SizedBox.shrink();
    final elapsed = current.clamp(0, length);
    final text = '${time(elapsed)} / ${time(length)}';
    return Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: Semantics(
            label: 'Playback progress',
            value: text,
            child: ExcludeSemantics(
                child: Row(children: [
              Expanded(
                  child: LinearProgressIndicator(
                      value: elapsed / length,
                      borderRadius: BorderRadius.circular(8))),
              const SizedBox(width: 10),
              Text(text, style: Theme.of(context).textTheme.labelMedium)
            ]))));
  }
}
