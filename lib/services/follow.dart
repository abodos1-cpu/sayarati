import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart' show IconData, Icons;
import 'package:maplibre_gl/maplibre_gl.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../widgets/map_layers.dart';

/// أوضاع متابعة المؤشر
enum FollowMode { free, fixed, auto, heading }

/// يتحكم بكاميرا الخريطة وهي تتابع السيارة:
/// - fixed: المؤشر بالنص والزوم زي ما هو
/// - auto: المؤشر بالنص والزوم يتغير مع السرعة وقرب المنعطف
/// - heading: زي auto + الخريطة تدور مع اتجاه حركتك
/// - free: بدون متابعة (إذا حرّكت الخريطة بيدك؛ وقت الملاحة ترجع المتابعة تلقائياً بعد شوي)
class FollowCtl extends ChangeNotifier {
  final MapLayers layers;
  FollowCtl(this.layers);

  FollowMode mode = FollowMode.fixed;
  FollowMode _last = FollowMode.fixed;
  bool navActive = false;
  Timer? _resume;

  bool get following => mode != FollowMode.free;

  String get label => switch (mode) {
        FollowMode.free => 'بدون متابعة — اضغط ترجع المتابعة',
        FollowMode.fixed => 'متابعة المؤشر (زوم ثابت)',
        FollowMode.auto => 'متابعة + زوم تلقائي',
        FollowMode.heading => 'متابعة + الخريطة تدور مع اتجاهك',
      };

  IconData get icon => switch (mode) {
        FollowMode.free => Icons.location_searching,
        FollowMode.fixed => Icons.my_location,
        FollowMode.auto => Icons.zoom_out_map,
        FollowMode.heading => Icons.navigation,
      };

  Future<void> load() async {
    try {
      final i = (await SharedPreferences.getInstance()).getInt('follow_mode') ?? 1;
      _last = FollowMode.values[i.clamp(1, 3)];
      mode = _last;
    } catch (_) {}
  }

  Future<void> _save() async {
    try {
      await (await SharedPreferences.getInstance()).setInt('follow_mode', _last.index);
    } catch (_) {}
  }

  /// المستخدم حرّك الخريطة أو راح لمكان ثاني
  void pause() {
    if (mode == FollowMode.free) return;
    mode = FollowMode.free;
    notifyListeners();
    _resume?.cancel();
    if (navActive) {
      _resume = Timer(const Duration(seconds: 12), () {
        if (navActive) engage();
      });
    }
  }

  /// رجّع المتابعة
  void engage() {
    _resume?.cancel();
    if (mode == FollowMode.free) {
      mode = _last;
      notifyListeners();
    }
  }

  /// يبدّل بين الأوضاع: ثابت ← تلقائي ← اتجاه ← بدون متابعة
  void cycle() {
    _resume?.cancel();
    final next = switch (mode) {
      FollowMode.fixed => FollowMode.auto,
      FollowMode.auto => FollowMode.heading,
      FollowMode.heading => FollowMode.free,
      FollowMode.free => _last,
    };
    if (next != FollowMode.free) {
      _last = next;
      _save();
    }
    mode = next;
    notifyListeners();
  }

  /// يتحرك مع كل موقع جديد
  Future<void> update(double lat, double lng, {double? heading, int speed = 0, double? toNext}) async {
    if (mode == FollowMode.free) return;
    final m = layers.c;
    if (m == null) return;
    final cam = m.cameraPosition;
    var zoom = cam?.zoom ?? 15.0;
    if (mode == FollowMode.auto || mode == FollowMode.heading) {
      var z = speed < 15 ? 17.4 : speed < 40 ? 16.8 : speed < 70 ? 16.1 : speed < 100 ? 15.4 : 14.8;
      if (navActive && toNext != null && toNext < 300) z += 0.7;
      z = z.clamp(12.0, 18.2).toDouble();
      if ((z - zoom).abs() > 0.3) zoom = z;
    }
    try {
      final target = LatLng(lat, lng);
      if (mode == FollowMode.heading) {
        final b = (heading != null && speed >= 5) ? heading : (cam?.bearing ?? 0.0);
        await m.animateCamera(CameraUpdate.newCameraPosition(
            CameraPosition(target: target, zoom: zoom, bearing: b, tilt: cam?.tilt ?? 0.0)));
      } else if (mode == FollowMode.auto) {
        await m.animateCamera(CameraUpdate.newLatLngZoom(target, zoom));
      } else {
        await m.animateCamera(CameraUpdate.newLatLng(target));
      }
    } catch (_) {}
  }

  @override
  void dispose() {
    _resume?.cancel();
    super.dispose();
  }
}
