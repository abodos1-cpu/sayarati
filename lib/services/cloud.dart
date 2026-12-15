import 'dart:convert';

import 'package:http/http.dart' as http;

import 'store.dart';

/// الاتصال بقاعدة Firebase عبر REST (بدون أي مكتبات Firebase ثقيلة)
class Cloud {
  final String db;
  final String carId;
  Cloud(this.db, this.carId);

  Uri _u(String path, [String query = '']) =>
      Uri.parse('${db.replaceAll(RegExp(r'/$'), '')}/cars/$carId/$path.json$query');

  Future<bool> putLast(Map<String, dynamic> body) async {
    try {
      final r = await http.put(_u('last'), body: jsonEncode(body)).timeout(const Duration(seconds: 8));
      return r.statusCode >= 200 && r.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  Future<bool> patchTrail(List<Map<String, dynamic>> pts) async {
    if (pts.isEmpty) return true;
    final body = {for (final p in pts) '${p['t']}': p};
    try {
      final r = await http.patch(_u('trail'), body: jsonEncode(body)).timeout(const Duration(seconds: 12));
      return r.statusCode >= 200 && r.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  /// يقرأ عقدة (مثل pins أو look). يرجّع {} إذا فاضية، و null إذا فشل الاتصال
  Future<Map<String, dynamic>?> getMap(String path) async {
    try {
      final r = await http.get(_u(path)).timeout(const Duration(seconds: 10));
      if (r.statusCode != 200) return null;
      final d = jsonDecode(r.body);
      if (d == null) return <String, dynamic>{};
      return d is Map ? Map<String, dynamic>.from(d) : null;
    } catch (_) {
      return null;
    }
  }

  Future<bool> patchMap(String path, Map<String, dynamic> body) async {
    try {
      final r = await http.patch(_u(path), body: jsonEncode(body)).timeout(const Duration(seconds: 12));
      return r.statusCode >= 200 && r.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  Future<bool> putMap(String path, Map<String, dynamic> body) async {
    try {
      final r = await http.put(_u(path), body: jsonEncode(body)).timeout(const Duration(seconds: 12));
      return r.statusCode >= 200 && r.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  Future<Map<String, dynamic>?> getLast() async {
    try {
      final r = await http.get(_u('last')).timeout(const Duration(seconds: 8));
      if (r.statusCode != 200) return null;
      final d = jsonDecode(r.body);
      return d is Map<String, dynamic> ? d : null;
    } catch (_) {
      return null;
    }
  }

  Future<List<Pt>> getTrail(Duration since) async {
    final from = DateTime.now().subtract(since).millisecondsSinceEpoch.toString();
    final q = '?orderBy=${Uri.encodeQueryComponent('"\$key"')}&startAt=${Uri.encodeQueryComponent('"$from"')}';
    try {
      final r = await http.get(_u('trail', q)).timeout(const Duration(seconds: 12));
      if (r.statusCode != 200) return [];
      final d = jsonDecode(r.body);
      if (d is! Map) return [];
      final keys = d.keys.map((k) => k.toString()).toList()..sort();
      return [for (final k in keys) Pt.fromJson(d[k] as Map)];
    } catch (_) {
      return [];
    }
  }
}
