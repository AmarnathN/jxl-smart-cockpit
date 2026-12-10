import 'dart:math' as math;
import 'package:material_ui/material_ui.dart';

enum DashPane { media, navigation, clock, vehicle }

extension PaneTitle on DashPane {
  String get title => name[0].toUpperCase() + name.substring(1);
}

class DashLayout {
  const DashLayout(
      [this.first = DashPane.media,
      this.second = DashPane.navigation,
      this.share = 55,
      this.focus = -1]);
  final DashPane first, second;
  final int share, focus;
  DashLayout place(DashPane pane, int slot) {
    if (slot == 0)
      return DashLayout(pane, pane == second ? first : second, share, focus);
    return DashLayout(pane == first ? second : first, pane, share, focus);
  }

  DashLayout resize(int value) =>
      DashLayout(first, second, value.clamp(30, 70), focus);
  DashLayout expand(int index) =>
      DashLayout(first, second, share, focus == index ? -1 : index);
  String encode() => '${first.name}/${second.name}/$share/$focus';
  static DashLayout decode(String? text) {
    final parts = text?.split('/');
    if (parts == null || parts.length != 4) return const DashLayout();
    final a = DashPane.values.asNameMap()[parts[0]],
        b = DashPane.values.asNameMap()[parts[1]];
    final share = int.tryParse(parts[2]), focus = int.tryParse(parts[3]);
    if (a == null ||
        b == null ||
        a == b ||
        share == null ||
        share < 30 ||
        share > 70 ||
        focus == null ||
        focus < -1 ||
        focus > 1) return const DashLayout();
    return DashLayout(a, b, share, focus);
  }
}

class SplitDashboard extends StatelessWidget {
  const SplitDashboard(
      {super.key,
      required this.layout,
      required this.editing,
      required this.onChange,
      required this.panel});
  final DashLayout layout;
  final bool editing;
  final ValueChanged<DashLayout> onChange;
  final Widget Function(DashPane) panel;
  @override
  Widget build(BuildContext context) => Column(children: [
        if (editing)
          SizedBox(
              height: 52,
              child: ListView(scrollDirection: Axis.horizontal, children: [
                for (final type in DashPane.values)
                  Draggable<DashPane>(
                      data: type,
                      feedback: Material(
                          child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Text(type.title))),
                      child: Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                          child: Row(children: [
                            const Icon(Icons.drag_indicator, size: 16),
                            Text(type.title)
                          ])))
              ])),
        Expanded(child: LayoutBuilder(builder: (context, box) {
          final horizontal = box.maxWidth >= 530;
          final axis = horizontal ? Axis.horizontal : Axis.vertical;
          final accent = Theme.of(context).colorScheme.primary;
          Widget pane(int index) {
            final type = index == 0 ? layout.first : layout.second;
            return DragTarget<DashPane>(
                onWillAcceptWithDetails: (d) => editing && d.data != type,
                onAcceptWithDetails: (d) {
                  if (editing) onChange(layout.place(d.data, index));
                },
                builder: (context, drops, _) => Material(
                    key: ValueKey('pane-$index'),
                    color: Theme.of(context).colorScheme.surface,
                    shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(20),
                        side: BorderSide(
                            color: drops.isEmpty ? Colors.transparent : accent,
                            width: 3)),
                    clipBehavior: Clip.antiAlias,
                    child: Column(children: [
                      if (editing)
                        Row(children: [
                          Draggable<DashPane>(
                              data: type,
                              maxSimultaneousDrags: 1,
                              feedback: Material(
                                  borderRadius: BorderRadius.circular(12),
                                  child: Padding(
                                      padding: const EdgeInsets.all(16),
                                      child: Text(type.title))),
                              child: Tooltip(
                                  message: 'Drag ${type.title} to swap panes',
                                  child: const SizedBox.square(
                                      dimension: 48,
                                      child: Icon(Icons.drag_indicator)))),
                          Expanded(
                              child: PopupMenuButton<DashPane>(
                                  tooltip: 'Choose panel',
                                  onSelected: (p) =>
                                      onChange(layout.place(p, index)),
                                  itemBuilder: (_) => [
                                        for (final p in DashPane.values)
                                          PopupMenuItem(
                                              value: p, child: Text(p.title))
                                      ],
                                  child: SizedBox(
                                      height: 48,
                                      child: Align(
                                          alignment: Alignment.centerLeft,
                                          child: Text(type.title,
                                              overflow:
                                                  TextOverflow.ellipsis))))),
                          IconButton(
                              tooltip: layout.focus == index
                                  ? 'Restore split'
                                  : 'Expand panel',
                              onPressed: () => onChange(layout.expand(index)),
                              icon: Icon(layout.focus == index
                                  ? Icons.close_fullscreen
                                  : Icons.open_in_full)),
                        ]),
                      Expanded(child: panel(type))
                    ])));
          }

          if (layout.focus >= 0) return pane(layout.focus);
          final extent =
              (horizontal ? box.maxWidth : box.maxHeight) - (editing ? 48 : 12);
          void update(DragUpdateDetails d) {
            final render = context.findRenderObject() as RenderBox;
            final local = render.globalToLocal(d.globalPosition);
            final position = horizontal ? local.dx : local.dy;
            if (extent > 0)
              onChange(layout.resize(((position - 24) * 100 / extent).round()));
          }

          return Flex(
              direction: axis,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Expanded(flex: layout.share, child: pane(0)),
                if (editing)
                  Semantics(
                      label: 'Resize split',
                      increasedValue:
                          '${layout.resize(layout.share + 5).share} percent',
                      decreasedValue:
                          '${layout.resize(layout.share - 5).share} percent',
                      value: '${layout.share} percent',
                      onIncrease: () =>
                          onChange(layout.resize(layout.share + 5)),
                      onDecrease: () =>
                          onChange(layout.resize(layout.share - 5)),
                      child: GestureDetector(
                          behavior: HitTestBehavior.opaque,
                          onHorizontalDragUpdate: horizontal ? update : null,
                          onVerticalDragUpdate: horizontal ? null : update,
                          child: SizedBox(
                              width: horizontal ? 48 : null,
                              height: horizontal ? null : 48,
                              child: Center(
                                  child: Container(
                                      width: horizontal ? 5 : 40,
                                      height: horizontal ? 40 : 5,
                                      decoration: BoxDecoration(
                                          color: accent,
                                          borderRadius:
                                              BorderRadius.circular(4)))))))
                else
                  SizedBox(
                      width: horizontal ? 12 : null,
                      height: horizontal ? null : 12),
                Expanded(flex: 100 - layout.share, child: pane(1)),
              ]);
        }))
      ]);
}

/// Static sleeve illustration for media sessions without supplied artwork.
class RecordSleeve extends CustomPainter {
  const RecordSleeve();
  @override
  void paint(Canvas c, Size s) {
    final area = Offset.zero & s;
    c.save();
    c.clipRect(area);
    c.drawRect(area, Paint()..color = const Color(0xff233735));
    final center = Offset(s.width * .65, s.height * .50),
        r = math.min(s.width * .68, s.height * .87);
    c.drawCircle(center + const Offset(2, 5), r + 2,
        Paint()..color = const Color(0xff142021));
    final disc = Rect.fromCircle(center: center, radius: r);
    c.drawCircle(
        center,
        r,
        Paint()
          ..shader = const SweepGradient(colors: [
            Color(0xff101a1b),
            Color(0xff3b5050),
            Color(0xff152022),
            Color(0xff0d1517),
            Color(0xff334846),
            Color(0xff101a1b)
          ]).createShader(disc));
    final groove = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = .85;
    for (var i = 0; i < 50; i++) {
      groove.color =
          i % 4 == 0 ? const Color(0x886b8b81) : const Color(0x55415b50);
      c.drawCircle(center, r * (.31 + i * .0137), groove);
    }
    c.drawCircle(center, r * .29, Paint()..color = const Color(0xffc6a989));
    c.drawArc(Rect.fromCircle(center: center, radius: r * .29), math.pi,
        math.pi, false, Paint()..color = const Color(0xffd4b99b));
    c.drawCircle(center, r * .043, Paint()..color = const Color(0xff564c42));
    c.drawCircle(center - const Offset(1, 1), r * .023,
        Paint()..color = const Color(0xffdce5dc));
    final arm = Path()
      ..moveTo(s.width * .92, -2)
      ..lineTo(s.width * .92, s.height * .25)
      ..lineTo(center.dx + r * .36, center.dy + r * .46);
    c.drawPath(
        arm.shift(const Offset(2, 4)),
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 6
          ..color = const Color(0x66000000));
    c.drawPath(
        arm,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 4
          ..color = const Color(0xffbac6bb));
    c.save();
    c.translate(center.dx + r * .36, center.dy + r * .46);
    c.rotate(.56);
    c.drawRRect(
        RRect.fromRectAndRadius(
            Rect.fromCenter(
                center: Offset.zero, width: r * .055, height: r * .16),
            const Radius.circular(3)),
        Paint()..color = const Color(0xffc9ab81));
    c.restore();
    c.restore();
  }

  @override
  bool shouldRepaint(RecordSleeve oldDelegate) => false;
}

/// Compass rose used as a static destination emblem.
class CompassMark extends CustomPainter {
  const CompassMark(this.accent);
  final Color accent;
  @override
  void paint(Canvas c, Size size) {
    final r = size.shortestSide * .47;
    c.translate(size.width / 2, size.height / 2);
    final brush = Paint()..color = accent.withValues(alpha: .6);
    for (int i = 0; i < 64; i++) {
      brush.strokeWidth = i % 8 == 0 ? 2 : 1;
      c.drawLine(
          Offset(0, -r), Offset(0, -r * (i % 8 == 0 ? .84 : .96)), brush);
      c.rotate(math.pi / 32);
    }
    c.rotate(math.pi * .24);
    c.drawPath(
        Path()
          ..moveTo(0, -r * .76)
          ..lineTo(r * .23, r * .37)
          ..lineTo(0, r * .17)
          ..close(),
        Paint()..color = accent);
    c.drawPath(
        Path()
          ..moveTo(0, -r * .76)
          ..lineTo(-r * .23, r * .37)
          ..lineTo(0, r * .17)
          ..close(),
        Paint()..color = accent.withValues(alpha: .48));
  }

  @override
  bool shouldRepaint(CompassMark oldDelegate) => oldDelegate.accent != accent;
}

/// Abstract contour engraving, independent of routes and location.
class AtlasContours extends CustomPainter {
  const AtlasContours(this.color);
  final Color color;
  @override
  void paint(Canvas canvas, Size size) {
    canvas.save();
    canvas.clipRect(Offset.zero & size);
    final stroke = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1;
    for (int line = 0; line < 21; line++) {
      final path = Path();
      for (int step = 0; step <= 90; step++) {
        final angle = step * math.pi / 45;
        final radius = (.09 + line * .036) *
            (1 + .12 * math.sin(3 * angle) + .075 * math.cos(5 * angle));
        final x = size.width * (.86 + radius * math.cos(angle));
        final y =
            size.height * .21 + size.width * radius * .8 * math.sin(angle);
        if (step == 0) {
          path.moveTo(x, y);
        } else {
          path.lineTo(x, y);
        }
      }
      stroke.color = color.withValues(alpha: line % 4 == 0 ? .23 : .11);
      canvas.drawPath(path..close(), stroke);
    }
    canvas.restore();
  }

  @override
  bool shouldRepaint(AtlasContours oldDelegate) => oldDelegate.color != color;
}
