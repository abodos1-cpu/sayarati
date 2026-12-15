import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

class TabDef {
  final String id, label;
  final IconData icon;
  const TabDef(this.id, this.label, this.icon);
}

/// التبويبات السفلية: اختر اللي تبيه ورتّبه (تنحفظ). لكل جهاز (سيارة/جوال) قائمته.
class TabsPrefs {
  static const _carTabs = <TabDef>[
    TabDef('trip', 'الرحلة', Icons.route),
    TabDef('wild', 'البر', Icons.terrain),
    TabDef('map', 'الخرائط', Icons.layers),
    TabDef('search', 'بحث', Icons.search),
    TabDef('locate', 'موقعي', Icons.my_location),
    TabDef('pin', 'ثبّت كشتة', Icons.add_location_alt),
    TabDef('tower', 'أقرب برج', Icons.cell_tower),
    TabDef('gnss', 'الأقمار', Icons.satellite_alt),
    TabDef('more', 'المزيد', Icons.apps),
  ];
  static const _phoneTabs = <TabDef>[
    TabDef('gocar', 'ودّني لها', Icons.directions_walk),
    TabDef('bt', 'بلوتوث', Icons.bluetooth),
    TabDef('guard', 'تنبيه الحركة', Icons.shield_outlined),
    TabDef('findcar', 'وين سيارتي', Icons.directions_car),
    TabDef('map', 'الخرائط', Icons.layers),
    TabDef('search', 'بحث', Icons.search),
    TabDef('locate', 'موقعي', Icons.my_location),
    TabDef('pin', 'ثبّت كشتة', Icons.add_location_alt),
    TabDef('wild', 'البر', Icons.terrain),
    TabDef('tower', 'أقرب برج', Icons.cell_tower),
    TabDef('gnss', 'الأقمار', Icons.satellite_alt),
    TabDef('more', 'المزيد', Icons.apps),
  ];

  static const maxTabs = 5;
  static bool phone = false;

  static List<TabDef> get all => phone ? _phoneTabs : _carTabs;
  static List<String> get _defaultOn =>
      phone ? ['gocar', 'bt', 'guard', 'map', 'more'] : ['trip', 'wild', 'map', 'more'];

  static List<String> order = [for (final t in _carTabs) t.id];
  static Set<String> on = {'trip', 'wild', 'map', 'more'};
  static final rev = ValueNotifier<int>(0);

  static TabDef def(String id) => all.firstWhere((t) => t.id == id, orElse: () => all.last);

  static List<String> get visible => [for (final id in order) if (on.contains(id)) id];

  static Future<void> load({bool phone = false}) async {
    TabsPrefs.phone = phone;
    order = [for (final t in all) t.id];
    on = {..._defaultOn};
    try {
      final p = await SharedPreferences.getInstance();
      final o = p.getStringList('tabs_order');
      if (o != null) {
        final known = o.where((id) => all.any((t) => t.id == id)).toList();
        for (final t in all) {
          if (!known.contains(t.id)) known.add(t.id);
        }
        order = known;
      }
      final s = p.getStringList('tabs_on');
      if (s != null) on = s.where((id) => all.any((t) => t.id == id)).toSet();
      on.add('more');
    } catch (_) {}
  }

  static Future<void> _save() async {
    try {
      final p = await SharedPreferences.getInstance();
      await p.setStringList('tabs_order', order);
      await p.setStringList('tabs_on', on.toList());
    } catch (_) {}
    rev.value++;
  }

  /// يرجّع false إذا ما قدر (المزيد ثابت، وأقصى عدد 5)
  static Future<bool> toggle(String id, bool value) async {
    if (id == 'more') return false;
    if (value && on.length >= maxTabs) return false;
    value ? on.add(id) : on.remove(id);
    await _save();
    return true;
  }

  static Future<void> move(int from, int to) async {
    final l = [...order];
    final id = l.removeAt(from);
    l.insert(to > from ? to - 1 : to, id);
    order = l;
    await _save();
  }

  static Future<void> reset() async {
    order = [for (final t in all) t.id];
    on = {..._defaultOn};
    await _save();
  }
}
