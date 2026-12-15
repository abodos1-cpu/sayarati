import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'package:shared_preferences/shared_preferences.dart';

import '../widgets/ui.dart';
import 'car_icon.dart';
import 'cloud.dart';

/// الكشتات: تخزين محلي + مزامنة تلقائية بين الجوال وشاشة السيارة عبر Firebase
/// كل كشتة لها id و u (وقت آخر تعديل). الأحدث يفوز، والمحذوف يُسجَّل كـ«شاهد حذف» عشان ما يرجع.
class PinStore {
  static int _now() => DateTime.now().millisecondsSinceEpoch;
  static int uOf(Map m) => (m['u'] as num?)?.toInt() ?? (m['t'] as num?)?.toInt() ?? 0;

  static String newId() => 'p${_now().toRadixString(36)}${Random().nextInt(1 << 30).toRadixString(36)}';

  static Map<String, dynamic> make(String name, double lat, double lng, String icon) {
    final n = _now();
    return {'id': newId(), 'name': name, 'icon': icon, 'lat': lat, 'lng': lng, 't': n, 'u': n};
  }

  static void touch(Map<String, dynamic> p) => p['u'] = _now();

  static List<Map<String, dynamic>> load(SharedPreferences p) {
    final out = <Map<String, dynamic>>[];
    try {
      for (final e in jsonDecode(p.getString('pins') ?? '[]') as List) {
        final m = Map<String, dynamic>.from(e as Map);
        final t = (m['t'] as num?)?.toInt() ?? 0;
        m['id'] ??= 'p$t'; // كشتات قديمة: نفس الـid على الجهازين لو نفس الوقت
        m['u'] ??= t;
        out.add(m);
      }
    } catch (_) {}
    return out;
  }

  static Map<String, int> _tombs(SharedPreferences p) {
    try {
      final m = jsonDecode(p.getString('pins_del') ?? '{}') as Map;
      return {for (final e in m.entries) e.key.toString(): (e.value as num).toInt()};
    } catch (_) {
      return {};
    }
  }

  static Future<void> save(SharedPreferences p, List<Map<String, dynamic>> pins) =>
      p.setString('pins', jsonEncode(pins));

  static Future<void> removeAt(SharedPreferences p, List<Map<String, dynamic>> pins, int i) async {
    final t = _tombs(p);
    t['${pins[i]['id']}'] = _now();
    pins.removeAt(i);
    await p.setString('pins_del', jsonEncode(t));
    await save(p, pins);
  }

  static bool _busy = false;

  /// يدمج المحلي مع السحابة (الأحدث يفوز). يعدّل [pins] مباشرة. يرجّع true إذا تغيّرت القائمة.
  static Future<bool> sync(SharedPreferences p, List<Map<String, dynamic>> pins, Cloud cloud) async {
    if (_busy) return false;
    _busy = true;
    try {
      final remote = await cloud.getMap('pins');
      if (remote == null) return false;
      final tombs = _tombs(p);
      final win = <String, Map<String, dynamic>>{};
      void consider(Map<String, dynamic> r) {
        final id = r['id']?.toString();
        if (id == null) return;
        final cur = win[id];
        if (cur == null || uOf(r) > uOf(cur)) win[id] = r;
      }

      for (final x in pins) {
        consider(x);
      }
      tombs.forEach((id, u) => consider({'id': id, 'del': true, 'u': u}));
      for (final v in remote.values) {
        if (v is Map) consider(Map<String, dynamic>.from(v));
      }

      final push = <String, dynamic>{};
      for (final w in win.values) {
        final r = remote[w['id']];
        if (r is! Map || uOf(Map<String, dynamic>.from(r)) < uOf(w)) push['${w['id']}'] = w;
      }
      if (push.isNotEmpty) await cloud.patchMap('pins', push);

      final live = [for (final w in win.values) if (w['del'] != true) w]
        ..sort((a, b) => ((a['t'] as num?) ?? 0).compareTo((b['t'] as num?) ?? 0));
      final newTombs = {for (final w in win.values) if (w['del'] == true) '${w['id']}': uOf(w)};

      final before = jsonEncode(pins);
      pins
        ..clear()
        ..addAll(live);
      await save(p, pins);
      await p.setString('pins_del', jsonEncode(newTombs));
      return before != jsonEncode(pins);
    } catch (_) {
      return false;
    } finally {
      _busy = false;
    }
  }
}

/// مظهر التطبيق (شكل/لون/حجم أيقونة السيارة + غمقان وشفافية الأزرار): يتزامن بين الجهازين
class LookSync {
  static Timer? _deb;
  static bool _applying = false;
  static String _last = '';
  static SharedPreferences? _p;
  static Cloud? Function()? _cloudOf;

  static double _r(double v) => double.parse(v.toStringAsFixed(2));

  static Map<String, dynamic> _snap() => {
        'model': CarIcon.modelId,
        'color': CarIcon.colorHex,
        'size': _r(CarIcon.size),
        'rot': CarIcon.rotate,
        'cone': CarIcon.cone,
        'opacity': _r(UiPrefs.opacity),
        'tone': _r(UiPrefs.tone),
      };

  static Future<void> start(SharedPreferences p, Cloud? Function() cloudOf) async {
    _p = p;
    _cloudOf = cloudOf;
    await CarIcon.ensureLoaded();
    CarIcon.rev.removeListener(_changed);
    UiPrefs.rev.removeListener(_changed);
    CarIcon.rev.addListener(_changed);
    UiPrefs.rev.addListener(_changed);
    _last = jsonEncode(_snap());
  }

  static void _changed() {
    if (_applying) return;
    _deb?.cancel();
    _deb = Timer(const Duration(milliseconds: 1500), push);
  }

  static Future<void> push() async {
    final c = _cloudOf?.call(), p = _p;
    if (c == null || p == null) return;
    final s = _snap();
    final j = jsonEncode(s);
    if (j == _last) return;
    final u = DateTime.now().millisecondsSinceEpoch;
    s['u'] = u;
    if (await c.putMap('look', s)) {
      _last = j;
      await p.setInt('look_u', u);
    }
  }

  /// يسحب المظهر من السحابة إذا كان أحدث من اللي عندنا. يرجّع true إذا طبّقه.
  static Future<bool> pull() async {
    final c = _cloudOf?.call(), p = _p;
    if (c == null || p == null) return false;
    final r = await c.getMap('look');
    if (r == null || r.isEmpty) return false;
    final ru = (r['u'] as num?)?.toInt() ?? 0;
    if (ru <= (p.getInt('look_u') ?? 0)) return false;
    _applying = true;
    try {
      await CarIcon.update(
        model: r['model'] as String?,
        color: r['color'] as String?,
        sz: (r['size'] as num?)?.toDouble(),
        rot: r['rot'] as bool?,
        cn: r['cone'] as bool?,
      );
      UiPrefs.opacity = (r['opacity'] as num?)?.toDouble() ?? UiPrefs.opacity;
      UiPrefs.tone = (r['tone'] as num?)?.toDouble() ?? UiPrefs.tone;
      await UiPrefs.save();
      UiPrefs.apply();
      await p.setInt('look_u', ru);
      _last = jsonEncode(_snap());
    } finally {
      _applying = false;
    }
    return true;
  }
}
