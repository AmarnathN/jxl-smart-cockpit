import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:smart_cockpit/main.dart';
import 'package:smart_cockpit/split_dashboard.dart';

Future<void> exerciseSplit(WidgetController driver,
    Future<void> Function() settle, Future<void> Function() restart) async {
  SplitDashboard home() =>
      driver.widget<SplitDashboard>(find.byType(SplitDashboard));
  Future<void> press(Finder target) async {
    await driver.tap(target);
    await settle();
  }

  void check(bool pass, String what) {
    if (!pass) throw StateError(what);
  }

  await press(find.byTooltip('Edit layout'));
  check(!home().editing, 'Editor opened before parked confirmation');
  await press(find.text('I’m parked'));
  check(home().editing, 'Editor stayed locked');
  final handle = find.byTooltip('Drag Media to swap panes');
  final second = find.byKey(const ValueKey('pane-1'));
  await driver.drag(
      handle, driver.getCenter(second) - driver.getCenter(handle));
  await settle();
  check(home().layout.second == DashPane.media, 'Pane swap failed');
  final divider = find.bySemanticsLabel('Resize split');
  await driver.drag(divider, const Offset(-120, 0));
  await settle();
  check(home().layout.share < 55, 'Divider did not resize');
  final clock = find.byWidgetPredicate(
      (w) => w is Draggable<DashPane> && w.data == DashPane.clock);
  await driver.drag(clock, driver.getCenter(second) - driver.getCenter(clock));
  await settle();
  check(home().layout.second == DashPane.clock, 'Tray drop failed');
  await press(find.byTooltip('Expand panel').last);
  check(home().layout.focus == 1, 'Focus not entered');
  await press(find.byTooltip('Restore split'));
  check(home().layout.focus == -1, 'Split not restored');
  final value = home().layout.encode();
  await press(find.byTooltip('Save layout'));
  check(!home().editing, 'Workspace stayed unlocked');
  await restart();
  await settle();
  check(home().layout.encode() == value && !home().editing,
      'Saved layout failed to restore');
  check(
      find.byType(CockpitApp).evaluate().isNotEmpty, 'Production app missing');
}
