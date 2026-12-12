import 'dart:math';

import 'package:flutter/material.dart';

import '../services/routing.dart';
import '../services/store.dart';
import 'map_layers.dart';
import 'ui.dart';

/// الملاحة: يحسب المسار، يتابع موقعك، ويعطيك التعليمة الجاية
class NavController extends ChangeNotifier {
  final MapLayers layers;
  NavController(this.layers);

  NavRoute? route;
  Place? dest;
  bool loading = false;
  String? error;
  bool arrived = false;
  NavStep? next;
  double toNext = 0, remaining = 0;
  int _i = 0;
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
    route = r;
    dest = to;
    arrived = false;
    _i = 0;
    _lastFetch = DateTime.now();
    await layers.setRoute(r.pts);
    await layers.fitRoute(r.pts);
    update(lat, lng);
    return true;
  }

  void update(double lat, double lng) {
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
    if (best > 150) scan(0, n - 2);
    if (best > 150) {
      _reroute(lat, lng);
      return;
    }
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
    arrived = remaining < 40;
    notifyListeners();
  }

  Future<void> _reroute(double lat, double lng) async {
    final to = dest;
    if (to == null || DateTime.now().difference(_lastFetch).inSeconds < 15) return;
    _lastFetch = DateTime.now();
    final r = await Osrm.route(lat, lng, to.lat, to.lng);
    if (r == null || route == null) return;
    route = r;
    _i = 0;
    await layers.setRoute(r.pts);
    update(lat, lng);
  }

  Future<void> stop() async {
    route = null;
    dest = null;
    next = null;
    arrived = false;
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
          color: kCard,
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
              const Divider(color: Colors.white24, height: 16),
              Row(children: [
                Expanded(
                  child: Text('${nav.dest?.name ?? ''}\nالمتبقي ${fmtDist(nav.remaining)} • ${_eta(r, nav.remaining)}',
                      style: const TextStyle(color: Colors.white70, fontSize: 14)),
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
