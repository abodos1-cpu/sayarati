import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:geolocator/geolocator.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import 'store.dart';
import 'voice.dart';

/// تنبيهات السرعة: حد السرعة من OpenStreetMap (إذا مسجل) + كاميرات ساهر القريبة.
/// إذا ما فيه حد مسجل للطريق نستخدم «حد التنبيه العام» اللي تضبطه (افتراضي 140).
class SpeedGuard extends ChangeNotifier {
  int speed = 0; // كم/س
  int? limit; // حد الطريق الحالي (إذا معروف)
  int fallback = 140;
  bool over = false;
  double? camDist;

  List<List<double>> cams = [];
  final Set<String> _warned = {};
  StreamSubscription<Position>? _sub;
  bool _busy = false;
  double? _fl, _fo;
  DateTime _ft = DateTime.fromMillisecondsSinceEpoch(0);
  DateTime _alertT = DateTime.fromMillisecondsSinceEpoch(0);

  Future<void> start() async {
    if (_sub != null) return;
    try {
      final p = await SharedPreferences.getInstance();
      fallback = p.getInt('speed_fallback') ?? 140;
      await Voice.load();
      var perm = await Geolocator.checkPermission();
      if (perm == LocationPermission.denied || perm == LocationPermission.deniedForever) return;
      _sub = Geolocator.getPositionStream(
              locationSettings: const LocationSettings(accuracy: LocationAccuracy.high, distanceFilter: 5))
          .listen((q) => update(q.latitude, q.longitude, (q.speed * 3.6).round().clamp(0, 300)),
              onError: (_) {});
    } catch (_) {}
  }

  void stop() {
    _sub?.cancel();
    _sub = null;
  }

  Future<void> setFallback(int v) async {
    fallback = v.clamp(40, 220);
    try {
      (await SharedPreferences.getInstance()).setInt('speed_fallback', fallback);
    } catch (_) {}
    notifyListeners();
  }

  void update(double lat, double lng, int kmh) {
    speed = kmh;
    _maybeFetch(lat, lng);

    camDist = null;
    String? cid;
    for (final c in cams) {
      final d = meters(lat, lng, c[0], c[1]);
      if (d < 500 && (camDist == null || d < camDist!)) {
        camDist = d;
        cid = '${c[0]},${c[1]}';
      }
    }
    if (camDist != null && cid != null && kmh > 20 && _warned.add(cid)) {
      Voice.say('انتبه، كاميرا مراقبة السرعة أمامك بعد ${(camDist! / 50).round() * 50} متر');
      HapticFeedback.heavyImpact();
    }

    final lim = limit ?? fallback;
    over = kmh > lim + (limit != null ? 3 : 0);
    final now = DateTime.now();
    if (over && now.difference(_alertT).inSeconds > 12) {
      _alertT = now;
      Voice.say(limit != null ? 'انتبه، تجاوزت السرعة المسموحة $limit' : 'انتبه، سرعتك عالية');
      HapticFeedback.heavyImpact();
    }
    notifyListeners();
  }

  Future<void> _maybeFetch(double lat, double lng) async {
    if (_busy || speed < 5) return;
    final now = DateTime.now();
    final moved = (_fl == null) ? 9999 : meters(lat, lng, _fl!, _fo!);
    if (now.difference(_ft).inSeconds < 20 || (moved < 150 && now.difference(_ft).inSeconds < 90)) return;
    _busy = true;
    _ft = now;
    _fl = lat;
    _fo = lng;
    try {
      final q = '[out:json][timeout:15];('
          'way(around:30,$lat,$lng)["highway"]["maxspeed"];'
          'node(around:1500,$lat,$lng)["highway"="speed_camera"];'
          ');out center tags 40;';
      final r = await http
          .post(Uri.parse('https://overpass-api.de/api/interpreter'),
              body: {'data': q}, headers: {'User-Agent': 'Sayarati/0.1'})
          .timeout(const Duration(seconds: 20));
      if (r.statusCode == 200) {
        final els = ((jsonDecode(utf8.decode(r.bodyBytes)) as Map)['elements'] as List?) ?? [];
        int? lim;
        final cs = <List<double>>[];
        for (final e in els) {
          final m = e as Map;
          final tags = (m['tags'] as Map?) ?? {};
          if (m['type'] == 'node' && tags['highway'] == 'speed_camera') {
            cs.add([(m['lat'] as num).toDouble(), (m['lon'] as num).toDouble()]);
          } else if (tags['maxspeed'] != null && lim == null) {
            final s = tags['maxspeed'].toString();
            final n = int.tryParse(RegExp(r'^\d+').stringMatch(s) ?? '');
            if (n != null) lim = s.contains('mph') ? (n * 1.609).round() : n;
          }
        }
        limit = lim;
        cams = cs;
      }
    } catch (_) {}
    _busy = false;
    notifyListeners();
  }
}
