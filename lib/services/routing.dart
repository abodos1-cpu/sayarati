import 'dart:convert';
import 'dart:math';

import 'package:http/http.dart' as http;

import 'keys.dart';
import 'store.dart';

/// مكان (نتيجة بحث أو أقرب خدمة)
class Place {
  final String name, sub;
  final double lat, lng;
  final double? dist; // متر من موقعك (للخدمات القريبة)
  final String icon;
  const Place(this.name, this.sub, this.lat, this.lng, {this.dist, this.icon = '📍'});
}

/// نوع خدمة قريبة
class Cat {
  final String id, label, icon, filter;
  const Cat(this.id, this.label, this.icon, this.filter);
}

const kCats = <Cat>[
  Cat('fuel', 'محطة بنزين', '⛽', '["amenity"="fuel"]'),
  Cat('cafe', 'كوفي', '☕', '["amenity"="cafe"]'),
  Cat('pharmacy', 'صيدلية', '💊', '["amenity"="pharmacy"]'),
  Cat('mosque', 'مسجد', '🕌', '["amenity"="place_of_worship"]["religion"="muslim"]'),
  Cat('restaurant', 'مطعم', '🍽️', '["amenity"~"^(restaurant|fast_food)\$"]'),
  Cat('hospital', 'مستشفى', '🏥', '["amenity"~"^(hospital|clinic)\$"]'),
  Cat('market', 'سوبرماركت', '🛒', '["shop"~"^(supermarket|convenience)\$"]'),
  Cat('atm', 'صراف / بنك', '🏧', '["amenity"~"^(atm|bank)\$"]'),
  Cat('hotel', 'فندق', '🏨', '["tourism"~"^(hotel|motel|guest_house)\$"]'),
  Cat('mall', 'مول', '🛍️', '["shop"="mall"]'),
  Cat('landmark', 'معالم', '🏛️', '["tourism"~"^(attraction|viewpoint|museum)\$"]'),
];

const _h = {'User-Agent': 'Sayarati/0.1'};

/// بحث بالاسم (Photon على بيانات OpenStreetMap) ومحصور بالسعودية وما حولها
class Geo {
  static Future<List<Place>> search(String q, {double? lat, double? lng}) async {
    final qs = <String>{q};
    final stripped = q.replaceFirst(RegExp(r'^\s*(حي|حى|مدينة|شارع)\s+'), '');
    if (stripped != q && stripped.isNotEmpty) qs.add(stripped);
    final futures = <Future<List<Place>>>[];
    for (final t in qs) {
      futures.add(_photon(t, lat, lng).catchError((_) => <Place>[]));
      futures.add(_nominatim(t).catchError((_) => <Place>[]));
      if (Keys.isSet(Keys.mapTiler)) futures.add(_maptiler(t, lat, lng).catchError((_) => <Place>[]));
    }
    final all = (await Future.wait(futures)).expand((e) => e).toList();
    final seen = <String>{};
    final out = <Place>[];
    for (final p in all) {
      final k = '${p.name}|${p.lat.toStringAsFixed(2)}|${p.lng.toStringAsFixed(2)}';
      if (seen.add(k)) out.add(p);
    }
    if (lat != null && lng != null) {
      out.sort((a, b) => meters(lat, lng, a.lat, a.lng).compareTo(meters(lat, lng, b.lat, b.lng)));
    }
    return out.take(15).toList();
  }

  static Future<List<Place>> _nominatim(String q) async {
    final uri = Uri.https('nominatim.openstreetmap.org', '/search', {
      'q': q,
      'format': 'jsonv2',
      'accept-language': 'ar',
      'countrycodes': 'sa',
      'addressdetails': '1',
      'limit': '10',
    });
    final r = await http.get(uri, headers: _h).timeout(const Duration(seconds: 12));
    if (r.statusCode != 200) return [];
    final out = <Place>[];
    for (final e in (jsonDecode(utf8.decode(r.bodyBytes)) as List)) {
      final m = e as Map;
      final a = (m['address'] as Map?) ?? {};
      final name = (m['name'] ?? '').toString().isNotEmpty
          ? m['name'].toString()
          : (m['display_name'] ?? '').toString().split('،').first;
      if (name.isEmpty) continue;
      final sub = [a['suburb'] ?? a['neighbourhood'], a['city'] ?? a['town'] ?? a['village'], a['state']]
          .where((x) => x != null && x.toString().isNotEmpty && x.toString() != name)
          .map((x) => x.toString())
          .join('، ');
      out.add(Place(name, sub, double.parse('${m['lat']}'), double.parse('${m['lon']}')));
    }
    return out;
  }

  static Future<List<Place>> _maptiler(String q, double? lat, double? lng) async {
    final uri = Uri.https('api.maptiler.com', '/geocoding/${Uri.encodeComponent(q)}.json', {
      'key': Keys.mapTiler,
      'language': 'ar',
      'country': 'sa',
      'limit': '8',
      if (lat != null && lng != null) 'proximity': '$lng,$lat',
    });
    final r = await http.get(uri, headers: _h).timeout(const Duration(seconds: 12));
    if (r.statusCode != 200) return [];
    final out = <Place>[];
    for (final f in ((jsonDecode(utf8.decode(r.bodyBytes)) as Map)['features'] as List? ?? [])) {
      final c = (f['center'] as List?) ?? (f['geometry']?['coordinates'] as List?);
      if (c == null || c.length < 2) continue;
      final name = (f['text'] ?? '').toString();
      if (name.isEmpty) continue;
      final pn = (f['place_name'] ?? '').toString();
      out.add(Place(name, pn.startsWith(name) ? pn.substring(name.length).replaceFirst(RegExp(r'^[,،\s]+'), '') : pn,
          (c[1] as num).toDouble(), (c[0] as num).toDouble()));
    }
    return out;
  }

  static Future<List<Place>> _photon(String q, double? lat, double? lng) async {
    final uri = Uri.https('photon.komoot.io', '/api/', {
      'q': q,
      'limit': '10',
      'bbox': '34.4,16.2,55.8,32.3',
      if (lat != null && lng != null) ...{'lat': '$lat', 'lon': '$lng'},
    });
    final r = await http.get(uri, headers: _h).timeout(const Duration(seconds: 12));
    if (r.statusCode != 200) return [];
    final d = jsonDecode(utf8.decode(r.bodyBytes)) as Map;
    final out = <Place>[];
    for (final f in (d['features'] as List? ?? [])) {
      final p = (f['properties'] as Map?) ?? {};
      final c = (f['geometry'] as Map?)?['coordinates'] as List?;
      if (c == null || c.length < 2) continue;
      final name = (p['name'] ?? p['street'] ?? '').toString();
      if (name.isEmpty) continue;
      final sub = [p['street'], p['district'], p['city'], p['state']]
          .where((e) => e != null && e.toString().isNotEmpty && e.toString() != name)
          .map((e) => e.toString())
          .join('، ');
      out.add(Place(name, sub, (c[1] as num).toDouble(), (c[0] as num).toDouble()));
    }
    return out;
  }
}

/// أقرب خدمة (Overpass): نوسّع البحث تدريجياً 3 ثم 10 ثم 30 كم
class Nearby {
  static Future<List<Place>> find(Cat cat, double lat, double lng) async {
    for (final radius in [3000, 10000, 30000]) {
      final q = '[out:json][timeout:25];nwr(around:$radius,$lat,$lng)${cat.filter};out center 60;';
      final r = await http
          .post(Uri.parse('https://overpass-api.de/api/interpreter'), body: {'data': q}, headers: _h)
          .timeout(const Duration(seconds: 30));
      if (r.statusCode != 200) throw Exception('overpass ${r.statusCode}');
      final els = ((jsonDecode(utf8.decode(r.bodyBytes)) as Map)['elements'] as List?) ?? [];
      final out = <Place>[];
      for (final el in els) {
        final m = el as Map;
        final tags = (m['tags'] as Map?) ?? {};
        double? la, lo;
        if (m['lat'] != null) {
          la = (m['lat'] as num).toDouble();
          lo = (m['lon'] as num).toDouble();
        } else if (m['center'] != null) {
          la = ((m['center'] as Map)['lat'] as num).toDouble();
          lo = ((m['center'] as Map)['lon'] as num).toDouble();
        }
        if (la == null || lo == null) continue;
        final name = (tags['name:ar'] ?? tags['name'] ?? tags['brand'] ?? cat.label).toString();
        out.add(Place(name, '', la, lo, dist: meters(lat, lng, la, lo), icon: cat.icon));
      }
      if (out.isNotEmpty) {
        out.sort((a, b) => a.dist!.compareTo(b.dist!));
        return out.take(12).toList();
      }
    }
    return [];
  }
}

class NavStep {
  final String text, icon;
  final double lat, lng;
  int vi = 0; // أقرب نقطة بالمسار
  NavStep(this.text, this.icon, this.lat, this.lng);
}

class NavRoute {
  final List<List<double>> pts; // [lat,lng]
  final List<double> cum; // مسافة تراكمية عند كل نقطة
  final List<NavStep> steps;
  final double distance, duration;
  NavRoute(this.pts, this.cum, this.steps, this.distance, this.duration);
}

/// حساب المسار بالسيارة (OSRM العام) + تعليمات بالعربي
class Osrm {
  static Future<NavRoute?> route(double la1, double lo1, double la2, double lo2) async {
    try {
      final uri = Uri.parse('https://router.project-osrm.org/route/v1/driving/$lo1,$la1;$lo2,$la2'
          '?overview=full&geometries=geojson&steps=true');
      final r = await http.get(uri, headers: _h).timeout(const Duration(seconds: 20));
      if (r.statusCode != 200) return null;
      final j = jsonDecode(utf8.decode(r.bodyBytes)) as Map;
      final routes = j['routes'] as List?;
      if (routes == null || routes.isEmpty) return null;
      final rt = routes.first as Map;
      final coords = (rt['geometry'] as Map)['coordinates'] as List;
      final pts = [
        for (final c in coords) [(c[1] as num).toDouble(), (c[0] as num).toDouble()]
      ];
      if (pts.length < 2) return null;
      final cum = <double>[0];
      for (var i = 1; i < pts.length; i++) {
        cum.add(cum.last + meters(pts[i - 1][0], pts[i - 1][1], pts[i][0], pts[i][1]));
      }
      final steps = <NavStep>[];
      for (final leg in (rt['legs'] as List)) {
        for (final s in ((leg as Map)['steps'] as List)) {
          final mv = (s as Map)['maneuver'] as Map;
          final loc = mv['location'] as List;
          final name = (s['name'] ?? '').toString();
          final t = _text('${mv['type']}', '${mv['modifier'] ?? ''}', name, mv['exit']);
          steps.add(NavStep(t.$1, t.$2, (loc[1] as num).toDouble(), (loc[0] as num).toDouble()));
        }
      }
      // ربط كل خطوة بأقرب نقطة بالمسار (بالترتيب)
      var from = 0;
      for (final s in steps) {
        var best = double.infinity, bi = from;
        for (var i = from; i < pts.length; i++) {
          final d = meters(s.lat, s.lng, pts[i][0], pts[i][1]);
          if (d < best) {
            best = d;
            bi = i;
            if (d < 1) break;
          }
        }
        s.vi = bi;
        from = bi;
      }
      return NavRoute(pts, cum, steps, (rt['distance'] as num).toDouble(), (rt['duration'] as num).toDouble());
    } catch (_) {
      return null;
    }
  }

  static (String, String) _text(String type, String mod, String name, Object? exit) {
    final on = name.isEmpty ? '' : ' إلى $name';
    String dir(String m) => switch (m) {
          'left' => 'يسار',
          'right' => 'يمين',
          'slight left' => 'يسار قليلاً',
          'slight right' => 'يمين قليلاً',
          'sharp left' => 'يسار بحدة',
          'sharp right' => 'يمين بحدة',
          _ => '',
        };
    String icon(String m) => switch (m) {
          'left' => 'left',
          'right' => 'right',
          'slight left' => 'slight_left',
          'slight right' => 'slight_right',
          'sharp left' => 'sharp_left',
          'sharp right' => 'sharp_right',
          'uturn' => 'uturn',
          _ => 'straight',
        };
    switch (type) {
      case 'depart':
        return ('انطلق${name.isEmpty ? '' : ' على $name'}', 'straight');
      case 'arrive':
        return ('وصلت إلى وجهتك', 'arrive');
      case 'roundabout':
      case 'rotary':
      case 'roundabout turn':
        return ('ادخل الدوّار${exit != null ? ' وخذ المخرج $exit' : ''}$on', 'roundabout');
      case 'fork':
        return ('عند التفرّع خذ ${dir(mod).isEmpty ? 'الأمام' : dir(mod)}$on', icon(mod));
      case 'merge':
        return ('اندمج مع الطريق$on', icon(mod));
      case 'on ramp':
      case 'off ramp':
        return ('اخرج من المنحدر${dir(mod).isEmpty ? '' : ' ${dir(mod)}'}$on', icon(mod));
      default:
        if (mod == 'uturn') return ('استدر للخلف', 'uturn');
        if (mod == 'straight' || mod.isEmpty) return ('استمر للأمام$on', 'straight');
        return ('انعطف ${dir(mod)}$on', icon(mod));
    }
  }

  /// أقصر مسافة (متر) من نقطة إلى قطعة من المسار
  static double segDist(double lat, double lng, List<double> a, List<double> b) {
    final k = cos(lat * pi / 180);
    double x(double lo) => lo * 111320 * k;
    double y(double la) => la * 110540;
    final px = x(lng), py = y(lat), ax = x(a[1]), ay = y(a[0]), bx = x(b[1]), by = y(b[0]);
    final dx = bx - ax, dy = by - ay;
    final l2 = dx * dx + dy * dy;
    final t = l2 == 0 ? 0.0 : (((px - ax) * dx + (py - ay) * dy) / l2).clamp(0.0, 1.0).toDouble();
    final cx = ax + t * dx, cy = ay + t * dy;
    return sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy));
  }
}
