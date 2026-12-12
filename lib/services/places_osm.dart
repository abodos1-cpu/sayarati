import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import 'store.dart';

/// مكان له اسم (وادي، فياض، روضة، طعس، نفود…)
class NamedPlace {
  final String name, kind;
  final double lat, lng;
  NamedPlace(this.name, this.kind, this.lat, this.lng);

  String get color => switch (kind) {
        'wadi' => '#0369A1',
        'fayad' => '#0E7490',
        'rawda' => '#15803D',
        'ta3s' => '#B45309',
        'nafud' => '#C2410C',
        'jabal' => '#7C2D5B',
        'laba' => '#475569',
        _ => '#6B21A8',
      };

  Map<String, dynamic> toJson() => {'n': name, 'k': kind, 'la': lat, 'lo': lng};
  static NamedPlace fromJson(Map m) =>
      NamedPlace(m['n'] as String, m['k'] as String, (m['la'] as num).toDouble(), (m['lo'] as num).toDouble());
}

/// يسحب أسماء البر من OpenStreetMap (عبر Overpass) ويحفظها في الجهاز.
/// مرة وحدة لكل مربع 55 كم تقريباً، وبعدها تشتغل بدون نت.
/// ⚠️ تغطية الأسماء تعتمد على اللي كتبه الناس في OpenStreetMap، وبعض المناطق ناقصة.
class OsmNames {
  static const _file = 'names_cache2.jsonl';
  static const _endpoint = 'https://overpass-api.de/api/interpreter';
  static const _cell = 0.5;
  static const _re = '^(ال)?(وادي|شعيب|شعيبات|فياض|فيضة|روضة|رباض|رياض|طعس|طعوس|نفود|عرق|جبل|جبال|لابة|قاع|قدير|كهف|ثنية|هضبة|حرة|خشم)';

  static List<NamedPlace>? _all;
  static final Set<String> _seen = {};

  static String _kind(String n, Map tags) {
    final s = n.replaceFirst(RegExp(r'^ال'), '');
    if (s.startsWith('وادي') || s.startsWith('شعيب')) return 'wadi';
    if (s.startsWith('فياض') || s.startsWith('فيضة') || s.startsWith('قاع') || s.startsWith('قدير')) return 'fayad';
    if (s.startsWith('جبل') || s.startsWith('جبال') || s.startsWith('هضبة') || s.startsWith('خشم') ||
        s.startsWith('ثنية') || s.startsWith('كهف')) return 'jabal';
    if (s.startsWith('لابة') || s.startsWith('حرة')) return 'laba';
    if (tags['natural'] == 'peak' || tags['natural'] == 'ridge' || tags['natural'] == 'cave_entrance' || tags['natural'] == 'saddle' || tags['natural'] == 'plateau' || tags['natural'] == 'escarpment') return 'jabal';
    if (s.startsWith('روضة') || s.startsWith('رباض') || s.startsWith('رياض')) return 'rawda';
    if (s.startsWith('طعس') || s.startsWith('طعوس')) return 'ta3s';
    if (s.startsWith('نفود') || s.startsWith('عرق')) return 'nafud';
    if (tags['waterway'] == 'wadi' || tags['natural'] == 'valley') return 'wadi';
    if (tags['natural'] == 'sand' || tags['natural'] == 'dune_field') return 'nafud';
    return 'other';
  }

  /// نستبعد أي شيء هو شارع/مبنى/حي/محل حتى لو اسمه يبدأ بـ«وادي» أو «جبل»
  static bool _bad(Map tags) {
    const keys = ['highway', 'building', 'amenity', 'shop', 'landuse', 'railway', 'leisure', 'tourism', 'office', 'boundary', 'man_made', 'public_transport', 'aeroway'];
    for (final k in keys) {
      if (tags.containsKey(k)) return true;
    }
    final pl = tags['place'];
    if (pl != null && pl != 'locality') return true;
    return false;
  }

  static Future<List<NamedPlace>> _load() async {
    if (_all != null) return _all!;
    final rows = await FileStore.readAll(_file);
    final list = <NamedPlace>[];
    for (final r in rows) {
      try {
        final p = NamedPlace.fromJson(r);
        if (_seen.add('${p.name}|${p.lat.toStringAsFixed(3)}|${p.lng.toStringAsFixed(3)}')) list.add(p);
      } catch (_) {}
    }
    return _all = list;
  }

  static Future<int?> _fetchCell(int i, int j) async {
    final s = i * _cell, w = j * _cell, n = s + _cell, e = w + _cell;
    final bb = '($s,$w,$n,$e)';
    // دقة أعلى: نجيب بس المعالم الطبيعية أو المواقع (locality) — مو الشوارع والأحياء والمحلات
    final q = '[out:json][timeout:40];('
        'nwr["waterway"="wadi"]["name"]$bb;'
        'nwr["natural"~"^(valley|sand|dune_field|peak|ridge|cave_entrance|saddle|plateau|rock|cliff|escarpment)\$"]["name"]$bb;'
        'nwr["place"="locality"]["name"~"$_re"]$bb;'
        'nwr["natural"]["name"~"$_re"]$bb;'
        ');out center 1500;';
    try {
      final r = await http
          .post(Uri.parse(_endpoint), body: {'data': q}, headers: {'User-Agent': 'Sayarati/0.1'})
          .timeout(const Duration(seconds: 50));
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
        if (_bad(tags)) continue;
        double? lat, lng;
        if (m['lat'] != null) {
          lat = (m['lat'] as num).toDouble();
          lng = (m['lon'] as num).toDouble();
        } else if (m['center'] != null) {
          lat = ((m['center'] as Map)['lat'] as num).toDouble();
          lng = ((m['center'] as Map)['lon'] as num).toDouble();
        }
        if (lat == null || lng == null) continue;
        final p = NamedPlace(name.trim(), _kind(name, tags), lat, lng);
        if (!_seen.add('${p.name}|${lat.toStringAsFixed(3)}|${lng.toStringAsFixed(3)}')) continue;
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

  /// يحمّل الأسماء الناقصة للمنطقة الظاهرة. يرجّع رسالة للمستخدم (أو null إذا ما فيه جديد)
  static Future<String?> ensure(double s, double w, double n, double e) async {
    final i0 = (s / _cell).floor(), i1 = (n / _cell).floor();
    final j0 = (w / _cell).floor(), j1 = (e / _cell).floor();
    if ((i1 - i0 + 1) * (j1 - j0 + 1) > 9) return 'قرّب الخريطة أكثر عشان نحمّل أسماء المنطقة';
    final p = await SharedPreferences.getInstance();
    final done = (p.getStringList('names_cells3') ?? []).toSet();
    var fetched = 0, added = 0;
    var failed = false;
    for (var i = i0; i <= i1 && fetched < 4; i++) {
      for (var j = j0; j <= j1 && fetched < 4; j++) {
        final key = '$i,$j';
        if (done.contains(key)) continue;
        fetched++;
        final r = await _fetchCell(i, j);
        if (r == null) {
          failed = true;
        } else {
          added += r;
          done.add(key);
        }
      }
    }
    await p.setStringList('names_cells3', done.toList());
    if (failed) return 'تعذّر تحميل أسماء المنطقة (تأكد من النت وجرب مرة ثانية)';
    if (fetched > 0 && added == 0) return 'ما لقينا أسماء مسجلة في هذي المنطقة على الخريطة المفتوحة';
    if (added > 0) return 'تم تحميل $added اسم (وديان، فياض، رباض، طعوس، نفود…)';
    return null;
  }

  static Future<List<NamedPlace>> inBounds(double s, double w, double n, double e, {int limit = 400}) async {
    final all = await _load();
    final res = all.where((p) => p.kind != 'other' && p.lat >= s && p.lat <= n && p.lng >= w && p.lng <= e).toList();
    if (res.length > limit) {
      final cy = (s + n) / 2, cx = (w + e) / 2;
      res.sort((a, b) => ((a.lat - cy) * (a.lat - cy) + (a.lng - cx) * (a.lng - cx))
          .compareTo((b.lat - cy) * (b.lat - cy) + (b.lng - cx) * (b.lng - cx)));
      return res.take(limit).toList();
    }
    return res;
  }
}
