import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import 'store.dart';

/// معلم كبير (محطة، مستشفى، جامعة، مول، مطار) يبان من زوم بعيد
class MajorPoi {
  final String name, kind;
  final double lat, lng;
  MajorPoi(this.name, this.kind, this.lat, this.lng);

  String get color => switch (kind) {
        'fuel' => '#D97706',
        'hospital' => '#DC2626',
        'university' => '#7C3AED',
        'mall' => '#DB2777',
        'airport' => '#0369A1',
        _ => '#475569',
      };

  /// ترتيب الأهمية (الأقل يظهر أول عند الزحمة)
  int get rank => switch (kind) {
        'airport' => 0,
        'university' => 1,
        'hospital' => 2,
        'mall' => 3,
        _ => 4,
      };

  Map<String, dynamic> toJson() => {'n': name, 'k': kind, 'la': lat, 'lo': lng};
  static MajorPoi fromJson(Map m) =>
      MajorPoi(m['n'] as String, m['k'] as String, (m['la'] as num).toDouble(), (m['lo'] as num).toDouble());
}

/// يسحب المعالم الكبيرة من OpenStreetMap (Overpass) ويحفظها بالجهاز: مربع درجة × درجة، مرة وحدة.
/// بيانات الخريطة الأساسية ما فيها معالم قبل زوم 12، فهذي الطبقة تسد الفراغ من زوم 8.
class MajorPois {
  static const _file = 'pois_major1.jsonl';
  static const _endpoint = 'https://overpass-api.de/api/interpreter';
  static const _cell = 1.0;

  static List<MajorPoi>? _all;
  static final Set<String> _seen = {};

  static String _kind(Map t) {
    if (t['aeroway'] == 'aerodrome') return 'airport';
    if (t['amenity'] == 'fuel') return 'fuel';
    if (t['amenity'] == 'hospital') return 'hospital';
    if (t['amenity'] == 'university') return 'university';
    if (t['shop'] == 'mall') return 'mall';
    return 'other';
  }

  static Future<List<MajorPoi>> _load() async {
    if (_all != null) return _all!;
    final rows = await FileStore.readAll(_file);
    final list = <MajorPoi>[];
    for (final r in rows) {
      try {
        final p = MajorPoi.fromJson(r);
        if (_seen.add('${p.name}|${p.lat.toStringAsFixed(4)}|${p.lng.toStringAsFixed(4)}')) list.add(p);
      } catch (_) {}
    }
    return _all = list;
  }

  static Future<int?> _fetchCell(int i, int j) async {
    final s = i * _cell, w = j * _cell, n = s + _cell, e = w + _cell;
    final bb = '($s,$w,$n,$e)';
    final q = '[out:json][timeout:50];('
        'nwr["amenity"="fuel"]["name"]$bb;'
        'nwr["amenity"="hospital"]["name"]$bb;'
        'nwr["amenity"="university"]["name"]$bb;'
        'nwr["shop"="mall"]["name"]$bb;'
        'nwr["aeroway"="aerodrome"]["name"]$bb;'
        ');out center 2500;';
    try {
      final r = await http
          .post(Uri.parse(_endpoint), body: {'data': q}, headers: {'User-Agent': 'Sayarati/0.1'})
          .timeout(const Duration(seconds: 60));
      if (r.statusCode != 200) return null;
      final d = jsonDecode(utf8.decode(r.bodyBytes)) as Map;
      final els = (d['elements'] as List?) ?? [];
      await _load();
      final out = StringBuffer();
      var added = 0;
      for (final el in els) {
        final m = el as Map;
        final tags = (m['tags'] as Map?) ?? {};
        final name = (tags['name:ar'] ?? tags['name'])?.toString();
        if (name == null || name.trim().isEmpty) continue;
        double? lat, lng;
        if (m['lat'] != null) {
          lat = (m['lat'] as num).toDouble();
          lng = (m['lon'] as num).toDouble();
        } else if (m['center'] != null) {
          lat = ((m['center'] as Map)['lat'] as num).toDouble();
          lng = ((m['center'] as Map)['lon'] as num).toDouble();
        }
        if (lat == null || lng == null) continue;
        final p = MajorPoi(name.trim(), _kind(tags), lat, lng);
        if (p.kind == 'other') continue;
        if (!_seen.add('${p.name}|${lat.toStringAsFixed(4)}|${lng.toStringAsFixed(4)}')) continue;
        _all!.add(p);
        out.writeln(jsonEncode(p.toJson()));
        added++;
      }
      if (added > 0) {
        await (await FileStore.file(_file)).writeAsString(out.toString(), mode: FileMode.append, flush: true);
      }
      return added;
    } catch (_) {
      return null;
    }
  }

  /// يحمّل المربعات الناقصة للمنطقة الظاهرة (أقصى 3 كل مرة)
  static Future<void> ensure(double s, double w, double n, double e) async {
    final i0 = (s / _cell).floor(), i1 = (n / _cell).floor();
    final j0 = (w / _cell).floor(), j1 = (e / _cell).floor();
    if ((i1 - i0 + 1) * (j1 - j0 + 1) > 12) return;
    final p = await SharedPreferences.getInstance();
    final done = (p.getStringList('poi_cells1') ?? []).toSet();
    var fetched = 0;
    for (var i = i0; i <= i1 && fetched < 3; i++) {
      for (var j = j0; j <= j1 && fetched < 3; j++) {
        final key = '$i,$j';
        if (done.contains(key)) continue;
        fetched++;
        if (await _fetchCell(i, j) != null) done.add(key);
      }
    }
    if (fetched > 0) await p.setStringList('poi_cells1', done.toList());
  }

  static Future<List<MajorPoi>> inBounds(double s, double w, double n, double e, {int limit = 600}) async {
    final all = await _load();
    final res = all.where((p) => p.lat >= s && p.lat <= n && p.lng >= w && p.lng <= e).toList();
    if (res.length > limit) {
      res.sort((a, b) => a.rank.compareTo(b.rank));
      return res.take(limit).toList();
    }
    return res;
  }
}
