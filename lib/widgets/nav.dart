import 'dart:math';

import 'package:flutter/material.dart';

import '../services/routing.dart';
import '../services/store.dart';
import '../services/voice.dart';
import 'map_layers.dart';
import 'ui.dart';

/// الملاحة: يحسب المسار، يتابع موقعك، ويعطيك التعليمة الجاية
/// إذا الوجهة بعيدة عن آخر نقطة بالطريق (طريق ترابي/بر) نمد خط مباشر لها
NavRoute _ext(NavRoute r, Place to) {
  final l = r.pts.last;
  final d = meters(l[0], l[1], to.lat, to.lng);
  if (d < 60) return r;
  final pts = [...r.pts, [to.lat, to.lng]];
  final cum = [...r.cum, r.cum.last + d];
  return NavRoute(pts, cum, r.steps, r.distance + d, r.duration + d / 8);
}

class NavController extends ChangeNotifier {
  final MapLayers layers;
  NavController(this.layers);

  NavRoute? route;
  Place? dest;
  bool loading = false;
  String? error;
  bool arrived = false;
  bool weak = false; // إشارة GPS ضعيفة (موقع متوقّع)
  bool offRoute = false;
  int _off = 0;
  NavStep? next;
  double toNext = 0, remaining = 0;
  int _i = 0;
  final Set<String> _said = {};
  DateTime _lastFetch = DateTime.fromMillisecondsSinceEpoch(0);

  bool get active => route != null;

  Future<bool> start(double lat, double lng, Place to) async {
    loading = true;
    error = null;
    notifyListeners();
    final r = await Osrm.route(lat, lng, to.lat, to.lng);
    loading = false;
    if (r == null) {
      error = 'تعذّر حساب المسار — تأكد من النت، أو إن المكان على طريق يوصل له بالسيارة';
      notifyListeners();
      return false;
    }
    route = _ext(r, to);
    dest = to;
    arrived = false;
    offRoute = false;
    _off = 0;
    _i = 0;
    _said.clear();
    Voice.load();
    Voice.say('بدأت الملاحة');
    _lastFetch = DateTime.now();
    await layers.setRoute(route!.pts);
    await layers.fitRoute(route!.pts);
    update(lat, lng);
    return true;
  }

  void setWeak(bool v) {
    if (weak == v) return;
    weak = v;
    notifyListeners();
  }

  /// [acc] = دقة الـ GPS بالمتر؛ كل ما كانت أضعف نتساهل أكثر قبل ما نعتبرك خرجت من المسار
  void update(double lat, double lng, {int acc = 0}) {
    final r = route;
    if (r == null) return;
    final n = r.pts.length;
    var best = double.infinity, bj = _i;
    void scan(int from, int to) {
      for (var j = from; j <= to; j++) {
        final d = Osrm.segDist(lat, lng, r.pts[j], r.pts[j + 1]);
        if (d < best) {
          best = d;
          bj = j;
        }
      }
    }

    scan(max(0, _i - 3), min(n - 2, _i + 150));
    final limit = max(130.0, acc * 2.5);
    if (best > limit) scan(0, n - 2);
    if (best > limit) {
      // لازم 3 قراءات ورا بعض خارج المسار قبل ما نعيد الحساب (يمنع القطع من قفزة GPS وحدة)
      _off++;
      offRoute = true;
      if (_off >= 3) {
        _off = 0;
        _reroute(lat, lng);
      }
      notifyListeners();
      return;
    }
    _off = 0;
    offRoute = false;
    _i = bj;
    final v = r.pts[bj + 1];
    final toV = meters(lat, lng, v[0], v[1]);
    remaining = r.cum[n - 1] - r.cum[bj + 1] + toV;
    next = null;
    toNext = 0;
    for (final s in r.steps) {
      if (s.vi > bj) {
        next = s;
        toNext = r.cum[s.vi] - r.cum[bj + 1] + toV;
        break;
      }
    }
    final was = arrived;
    arrived = remaining < 40;
    if (arrived && !was) Voice.say('وصلت إلى وجهتك');
    final nx = next;
    if (nx != null && !arrived) {
      for (final th in [1000, 300, 80]) {
        if (toNext <= th && toNext > th * 0.4) {
          final key = '${nx.vi}_$th';
          if (_said.add(key)) {
            Voice.say(th == 80 ? nx.text : 'بعد ${th == 1000 ? 'كيلو' : '$th متر'}، ${nx.text}');
          }
          break;
        }
      }
    }
    notifyListeners();
  }

  Future<void> _reroute(double lat, double lng) async {
    final to = dest;
    if (to == null || DateTime.now().difference(_lastFetch).inSeconds < 15) return;
    _lastFetch = DateTime.now();
    final r = await Osrm.route(lat, lng, to.lat, to.lng);
    if (r == null || route == null) return;
    route = _ext(r, to);
    _i = 0;
    offRoute = false;
    await layers.setRoute(route!.pts);
    update(lat, lng);
  }

  Future<void> stop() async {
    route = null;
    dest = null;
    next = null;
    arrived = false;
    weak = false;
    offRoute = false;
    await layers.setRoute(null);
    notifyListeners();
  }
}

IconData _icon(String k) => switch (k) {
      'left' => Icons.turn_left,
      'right' => Icons.turn_right,
      'slight_left' => Icons.turn_slight_left,
      'slight_right' => Icons.turn_slight_right,
      'sharp_left' => Icons.turn_sharp_left,
      'sharp_right' => Icons.turn_sharp_right,
      'uturn' => Icons.u_turn_left,
      'roundabout' => Icons.roundabout_left,
      'arrive' => Icons.flag,
      _ => Icons.straight,
    };

/// شريط الملاحة (يحل مكان بطاقة الحالة وقت الملاحة)
class NavBanner extends StatelessWidget {
  final NavController nav;
  final VoidCallback onStop;
  const NavBanner({super.key, required this.nav, required this.onStop});

  String _eta(NavRoute r, double remaining) {
    final mins = (r.duration * (remaining / max(r.distance, 1)) / 60).round();
    if (mins < 60) return '$mins د';
    return '${mins ~/ 60} س ${mins % 60} د';
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: nav,
      builder: (_, __) {
        if (nav.loading) {
          return const GlassCard(child: Text('جاري حساب المسار…', style: TextStyle(fontSize: 17)));
        }
        final r = nav.route;
        if (r == null) return const SizedBox.shrink();
        final s = nav.next;
        return Material(
          color: UiPrefs.card,
          borderRadius: BorderRadius.circular(20),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                Icon(_icon(nav.arrived ? 'arrive' : (s?.icon ?? 'straight')), color: const Color(0xFF22C55E), size: 44),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text(nav.arrived ? 'وصلت إلى وجهتك ✅' : (s?.text ?? 'استمر للأمام'),
                        style: const TextStyle(color: Colors.white, fontSize: 19, fontWeight: FontWeight.w800)),
                    if (!nav.arrived && s != null)
                      Text('بعد ${fmtDist(nav.toNext)}', style: const TextStyle(color: Colors.white70, fontSize: 16)),
                  ]),
                ),
              ]),
              if (nav.offRoute || nav.weak)
                Padding(
                  padding: const EdgeInsets.only(top: 6),
                  child: Text(
                      nav.weak ? '📡 إشارة الـ GPS ضعيفة — موقعك متوقّع مؤقتاً' : '↩️ خرجت عن المسار… نعيد الحساب',
                      style: const TextStyle(color: Color(0xFFFBBF24), fontSize: 14, fontWeight: FontWeight.w700)),
                ),
              const Divider(color: Colors.white24, height: 16),
              Row(children: [
                Expanded(
                  child: Text('${nav.dest?.name ?? ''}\nالمتبقي ${fmtDist(nav.remaining)} • ${_eta(r, nav.remaining)}',
                      style: const TextStyle(color: Colors.white70, fontSize: 14)),
                ),
                ValueListenableBuilder<bool>(
                  valueListenable: Voice.on,
                  builder: (_, on, __) => IconButton(
                    onPressed: Voice.toggle,
                    icon: Icon(on ? Icons.volume_up : Icons.volume_off, color: Colors.white70),
                  ),
                ),
                TextButton.icon(
                  onPressed: onStop,
                  icon: const Icon(Icons.close, color: Colors.redAccent),
                  label: const Text('إنهاء', style: TextStyle(color: Colors.redAccent)),
                ),
              ]),
            ]),
          ),
        );
      },
    );
  }
}
