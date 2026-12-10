import 'package:material_ui/material_ui.dart';
import '../cockpit_design.dart';

enum CockpitPage {
  home('Home', Icons.dashboard_rounded),
  media('Media', Icons.graphic_eq_rounded),
  navigation('Navigation', Icons.navigation_rounded),
  sound('Sound', Icons.tune_rounded),
  radio('Radio', Icons.radio_rounded),
  vehicle('Vehicle', Icons.directions_car_rounded),
  apps('Apps', Icons.apps_rounded),
  settings('Settings', Icons.settings_rounded),
  connection('Connection', Icons.link_rounded);

  const CockpitPage(this.label, this.icon);
  final String label;
  final IconData icon;

  static const primary = [home, media, navigation, vehicle, apps, settings];
  CockpitPage get parent => switch (this) {
        radio => media,
        connection => settings,
        _ => this,
      };
}

/// The usable content viewport after navigation and safe-area insets.
class CockpitViewport {
  const CockpitViewport(this.width, this.height);
  final double width, height;
  bool get short => height < 490;
  bool get wide => width >= 650;
  double get gutter => width < 420 ? 10 : 20;
}

typedef CockpitRegion = Widget Function(
    BuildContext context, CockpitViewport viewport);

class CockpitShell extends StatelessWidget {
  const CockpitShell(
      {super.key,
      required this.selected,
      required this.onSelect,
      required this.header,
      required this.body,
      required this.audio});

  final CockpitPage selected;
  final ValueChanged<CockpitPage> onSelect;
  final CockpitRegion header, body, audio;

  @override
  Widget build(BuildContext context) =>
      LayoutBuilder(builder: (context, frame) {
        final destinations = [
          for (final p in CockpitPage.primary) (p.label, p.icon)
        ];
        final index = CockpitPage.primary.indexOf(selected.parent);
        void navigate(int index) => onSelect(CockpitPage.primary[index]);
        final dock = frame.maxWidth < 600 && frame.maxHeight > frame.maxWidth;
        return Scaffold(
          bottomNavigationBar: dock
              ? CockpitDock(
                  items: destinations, selected: index, onSelect: navigate)
              : null,
          body: SafeArea(
              bottom: !dock,
              child: Row(children: [
                if (dock)
                  const SizedBox.shrink()
                else
                  CockpitRail(
                      items: destinations,
                      selected: index,
                      onSelect: navigate,
                      compact: frame.maxWidth < 680 || frame.maxHeight < 490),
                Expanded(child: LayoutBuilder(builder: (context, box) {
                  final view = CockpitViewport(box.maxWidth, box.maxHeight);
                  return Column(children: [
                    header(context, view),
                    Expanded(child: body(context, view)),
                    audio(context, view)
                  ]);
                })),
              ])),
        );
      });
}

/// Keeps the same two panel subtrees when resizing, including text focus and
/// unfinished local edits. Each panel gets at least 360 points side by side.
class CockpitPanelPair extends StatelessWidget {
  const CockpitPanelPair(
      {super.key, required this.primary, required this.secondary});
  final Widget primary, secondary;
  @override
  Widget build(BuildContext context) => LayoutBuilder(builder: (context, box) {
        const gap = 16.0;
        final scaledText = MediaQuery.textScalerOf(context).scale(16);
        final minimum = 360.0 * (scaledText / 16).clamp(1.0, 2.0);
        final columns = box.maxWidth >= 2 * minimum + gap;
        final width = columns ? (box.maxWidth - gap) / 2 : box.maxWidth;
        return Wrap(spacing: gap, runSpacing: 12, children: [
          SizedBox(width: width, child: primary),
          SizedBox(width: width, child: secondary),
        ]);
      });
}
