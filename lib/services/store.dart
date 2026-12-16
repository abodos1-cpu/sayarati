import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:path_provider/path_provider.dart';

/// نقطة موقع
class Pt {
  final double lat, lng;
  final int t; // ms
  final int spd; // كم/س
  final int acc; // متر
  final int hdg; // اتجاه الحركة بالدرجات (-1 = غير معروف)
  Pt(this.lat, this.lng, this.t, {this.spd = 0, this.acc = 0, this.hdg = -1});

  Map<String, dynamic> toJson() =>
      {'lat': lat, 'lng': lng, 't': t, 'spd': spd, 'acc': acc, if (hdg >= 0) 'hdg': hdg};
  static Pt fromJson(Map m) => Pt((m['lat'] as num).toDouble(), (m['lng'] as num).toDouble(),
      (m['t'] as num).toInt(),
      spd: (m['spd'] ?? 0 as num).toInt(),
      acc: (m['acc'] ?? 0 as num).toInt(),
      hdg: ((m['hdg'] ?? -1) as num).toInt());

  double distanceTo(Pt o) => meters(lat, lng, o.lat, o.lng);
}

double meters(double la1, double lo1, double la2, double lo2) {
  const r = 6371000.0;
  double rad(double d) => d * pi / 180;
  final dLa = rad(la2 - la1), dLo = rad(lo2 - lo1);
  final s = pow(sin(dLa / 2), 2) + cos(rad(la1)) * cos(rad(la2)) * pow(sin(dLo / 2), 2);
  return 2 * r * asin(sqrt(s));
}

/// الاتجاه بالدرجات من نقطة لنقطة (0 = شمال)
double bearing(double la1, double lo1, double la2, double lo2) {
  double rad(double d) => d * pi / 180;
  final y = sin(rad(lo2 - lo1)) * cos(rad(la2));
  final x = cos(rad(la1)) * sin(rad(la2)) - sin(rad(la1)) * cos(rad(la2)) * cos(rad(lo2 - lo1));
  return (atan2(y, x) * 180 / pi + 360) % 360;
}

/// ملفات بسيطة (سطر JSON لكل نقطة) — تشتغل من الخلفية ومن الواجهة
class FileStore {
  static Future<File> _f(String name) async {
    final d = await getApplicationDocumentsDirectory();
    return File('${d.path}/$name');
  }

  static Future<void> append(String name, Map<String, dynamic> row) async {
    final f = await _f(name);
    await f.writeAsString('${jsonEncode(row)}\n', mode: FileMode.append, flush: true);
  }

  static Future<List<Map<String, dynamic>>> readAll(String name) async {
    final f = await _f(name);
    if (!await f.exists()) return [];
    final out = <Map<String, dynamic>>[];
    for (final line in await f.readAsLines()) {
      if (line.trim().isEmpty) continue;
      try { out.add(jsonDecode(line) as Map<String, dynamic>); } catch (_) {}
    }
    return out;
  }

  static Future<void> writeAll(String name, List<Map<String, dynamic>> rows) async {
    final f = await _f(name);
    await f.writeAsString(rows.map(jsonEncode).map((s) => '$s\n').join(), flush: true);
  }

  static Future<void> clear(String name) async {
    final f = await _f(name);
    if (await f.exists()) await f.writeAsString('');
  }

  static Future<File> file(String name) => _f(name);
}
