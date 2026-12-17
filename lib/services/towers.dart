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

  /// الأبراج داخل مربع حول نقطة (للعرض على الخريطة)
  static Future<List<Tower>> around(double lat, double lng, double km, {int limit = 300}) async {
    final dLat = km / 111.0, dLng = km / (111.0 * cos(lat * pi / 180).abs().clamp(0.1, 1));
    final res = (await all())
        .where((t) => (t.lat - lat).abs() < dLat && (t.lng - lng).abs() < dLng)
        .toList();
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
