import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:http/http.dart' as http;

import '../config.dart';
import 'keys.dart';
import 'store.dart';

/// برج اتصالات (من قاعدة OpenCelliD المفتوحة — المواقع تقديرية)
class Tower {
  final double lat, lng;
  final int net; // 1=STC, 3=موبايلي, 4=زين...
  final String radio; // GSM / UMTS / LTE / NR
  final int range; // متر تقريبي
  Tower(this.lat, this.lng, this.net, this.radio, this.range);

  /// مرسوم في OpenStreetMap (موقعه أدق من تقدير OpenCelliD)
  bool get isOsm => radio == 'OSM';

  String get operator => switch (net) {
        1 => 'STC',
        3 => 'موبايلي',
        4 => 'زين',
        5 => 'فيرجن',
        6 => 'ليبارا',
        _ => 'أخرى',
      };

  String get gen => switch (radio) {
        'NR' => '5G',
        'LTE' => '4G',
        'UMTS' => '3G',
        'OSM' => 'OSM',
        _ => '2G',
      };

  String get color => switch (net) {
        1 => '#7C3AED', // STC بنفسجي
        3 => '#0EA5E9', // موبايلي أزرق
        4 => '#22C55E', // زين أخضر
        _ => '#94A3B8',
      };
}

class Towers {
  static const _file = 'towers_sa.csv';
  static List<Tower>? _cache;
  static bool _tried = false;

  /// تاريخ آخر تنزيل لقاعدة الأبراج (null = ما نزلت)
  static Future<DateTime?> updatedAt() async {
    final f = await FileStore.file(_file);
    return await f.exists() ? await f.lastModified() : null;
  }

  /// يحدّث القاعدة تلقائياً بالخلفية إذا صار لها أكثر من 14 يوم (مرة وحدة بكل تشغيل)
  static Future<void> _maybeRefresh() async {
    if (_tried) return;
    _tried = true;
    try {
      if (!Keys.isSet(Keys.openCellId)) return;
      final at = await updatedAt();
      if (at == null || DateTime.now().difference(at).inDays < 14) return;
      await download(); // إذا فشل (ما فيه نت) يبقى الملف القديم
    } catch (_) {}
  }

  static Future<bool> downloaded() async => (await FileStore.file(_file)).exists();

  /// ينزّل أبراج السعودية مرة وحدة (يحتاج نت + مفتاح OpenCelliD مجاني)
  static Future<String> download() async {
    if (!Keys.isSet(Keys.openCellId)) {
      return 'أضف مفتاح OpenCelliD من «المزيد ← المفاتيح والإعدادات» أول';
    }
    final url = Uri.parse('https://opencellid.org/ocid/downloads'
        '?token=${Keys.openCellId}&type=mcc&file=${Config.saudiMcc}.csv.gz');
    try {
      final r = await http.get(url).timeout(const Duration(minutes: 5));
      if (r.statusCode != 200 || r.bodyBytes.length < 100) return 'فشل التنزيل (${r.statusCode})';
      final csv = utf8.decode(gzip.decode(r.bodyBytes), allowMalformed: true);
      // نحفظ الأعمدة اللي نحتاجها بس (أصغر وأسرع)
      final out = StringBuffer();
      var n = 0;
      for (final line in const LineSplitter().convert(csv)) {
        final c = line.split(',');
        if (c.length < 9 || c[0] == 'radio') continue;
        // radio,mcc,net,area,cell,unit,lon,lat,range
        out.writeln('${c[7]},${c[6]},${c[2]},${c[0]},${c[8]}');
        n++;
      }
      await (await FileStore.file(_file)).writeAsString(out.toString(), flush: true);
      _cache = null;
      return 'تم تنزيل $n برج ✅';
    } catch (e) {
      return 'فشل التنزيل — تأكد من النت';
    }
  }

  static Future<List<Tower>> all() async {
    if (_cache != null) return _cache!;
    final f = await FileStore.file(_file);
    if (!await f.exists()) return _cache = [];
    final list = <Tower>[];
    for (final line in await f.readAsLines()) {
      final c = line.split(',');
      if (c.length < 5) continue;
      final lat = double.tryParse(c[0]), lng = double.tryParse(c[1]);
      if (lat == null || lng == null) continue;
      list.add(Tower(lat, lng, int.tryParse(c[2]) ?? 0, c[3], int.tryParse(c[4]) ?? 0));
    }
    _maybeRefresh();
    return _cache = list;
  }

  // ---------------------------------------------------------------- أبراج OpenStreetMap
  static const _osmFile = 'towers_osm.csv';
  static final List<Tower> _osm = [];
  static final Set<String> _osmKeys = {};
  static final Map<String, DateTime> _osmCells = {}; // خلايا طلبناها (نجاح أو فشل مؤخراً)
  static final Set<String> _osmOk = {};
  static bool _osmLoaded = false;

  static int _opNet(String? s) {
    final l = (s ?? '').toLowerCase();
    if (l.contains('stc') || l.contains('الاتصالات السعودية') || l.contains('saudi telecom')) return 1;
    if (l.contains('mobily') || l.contains('موبايلي')) return 3;
    if (l.contains('zain') || l.contains('زين')) return 4;
    return 0;
  }

  static Future<void> _loadOsm() async {
    if (_osmLoaded) return;
    _osmLoaded = true;
    try {
      final f = await FileStore.file(_osmFile);
      if (!await f.exists()) return;
      for (final line in await f.readAsLines()) {
        final c = line.split(',');
        if (c.length < 3) continue;
        final lat = double.tryParse(c[0]), lng = double.tryParse(c[1]);
        if (lat == null || lng == null) continue;
        if (_osmKeys.add('${lat.toStringAsFixed(5)},${lng.toStringAsFixed(5)}')) {
          _osm.add(Tower(lat, lng, int.tryParse(c[2]) ?? 0, 'OSM', 0));
        }
      }
    } catch (_) {}
  }

  /// يجيب أبراج OpenStreetMap للمنطقة (خلية 0.2° تقريباً 22 كم) مرة وحدة بكل تشغيل
  static Future<void> _fetchOsmCell(double lat, double lng) async {
    const cs = 0.2;
    final i = (lat / cs).floor(), j = (lng / cs).floor();
    final key = '$i,$j';
    final prev = _osmCells[key];
    if (prev != null && (_osmOk.contains(key) || DateTime.now().difference(prev).inSeconds < 120)) return;
    _osmCells[key] = DateTime.now();
    final s = i * cs, w = j * cs, n = s + cs, e = w + cs;
    final bb = '$s,$w,$n,$e';
    final q = '[out:json][timeout:25];('
        'node["man_made"~"^(mast|tower|communications_tower)\$"]["tower:type"="communication"]($bb);'
        'node["man_made"="communications_tower"]($bb);'
        'node["man_made"~"^(mast|tower)\$"]["communication:mobile_phone"="yes"]($bb);'
        ');out;';
    for (final ep in const ['https://overpass-api.de/api/interpreter', 'https://overpass.kumi.systems/api/interpreter']) {
      try {
        final r = await http
            .post(Uri.parse(ep), body: {'data': q}, headers: {'User-Agent': 'Sayarati/0.1'})
            .timeout(const Duration(seconds: 30));
        if (r.statusCode != 200) continue;
        final data = jsonDecode(utf8.decode(r.bodyBytes)) as Map;
        final add = StringBuffer();
        for (final el in (data['elements'] as List? ?? const [])) {
          if (el is! Map || el['lat'] == null) continue;
          final la = (el['lat'] as num).toDouble(), lo = (el['lon'] as num).toDouble();
          final tags = el['tags'] is Map ? el['tags'] as Map : const {};
          final net = _opNet('${tags['operator'] ?? tags['brand'] ?? tags['network'] ?? ''}');
          if (_osmKeys.add('${la.toStringAsFixed(5)},${lo.toStringAsFixed(5)}')) {
            _osm.add(Tower(la, lo, net, 'OSM', 0));
            add.writeln('$la,$lo,$net');
          }
        }
        if (add.isNotEmpty) {
          await (await FileStore.file(_osmFile)).writeAsString(add.toString(), mode: FileMode.append, flush: true);
        }
        _osmOk.add(key);
        return;
      } catch (_) {}
    }
  }

  /// الأبراج داخل مربع حول نقطة (للعرض على الخريطة): OpenCelliD + أبراج OpenStreetMap
  static Future<List<Tower>> around(double lat, double lng, double km, {int limit = 300}) async {
    final dLat = km / 111.0, dLng = km / (111.0 * cos(lat * pi / 180).abs().clamp(0.1, 1));
    bool inBox(Tower t) => (t.lat - lat).abs() < dLat && (t.lng - lng).abs() < dLng;
    final res = (await all()).where(inBox).toList();
    await _loadOsm();
    _fetchOsmCell(lat, lng); // بالخلفية؛ تظهر عند إعادة الرسم
    for (final o in _osm.where(inBox)) {
      // إذا فيه برج OpenCelliD قريب منه (100 م) نكتفي به
      if (res.any((t) => !t.isOsm && (t.lat - o.lat).abs() < 0.001 && (t.lng - o.lng).abs() < 0.001 && meters(t.lat, t.lng, o.lat, o.lng) < 100)) {
        continue;
      }
      res.add(o);
    }
    res.sort((a, b) => meters(lat, lng, a.lat, a.lng).compareTo(meters(lat, lng, b.lat, b.lng)));
    return res.take(limit).toList();
  }

  static Future<Tower?> nearest(double lat, double lng) async {
    Tower? best;
    var bd = double.infinity;
    for (final t in await all()) {
      if ((t.lat - lat).abs() > 1.5 || (t.lng - lng).abs() > 1.5) continue;
      final d = meters(lat, lng, t.lat, t.lng);
      if (d < bd) {
        bd = d;
        best = t;
      }
    }
    return best;
  }
}
