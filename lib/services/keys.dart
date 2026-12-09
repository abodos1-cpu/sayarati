import 'package:shared_preferences/shared_preferences.dart';

import '../config.dart';

/// المفاتيح اللي يدخلها المستخدم من داخل التطبيق (تتقدم على قيم config.dart)
class Keys {
  static SharedPreferences? _p;
  static Future<void> load() async => _p = await SharedPreferences.getInstance();

  static String _get(String k, String def) {
    final v = _p?.getString('key_$k');
    return (v == null || v.trim().isEmpty) ? def : v.trim();
  }

  static String get firebaseUrl => _get('firebase', Config.firebaseUrl).replaceAll(RegExp(r'/+$'), '');
  static String get openCellId => _get('opencellid', Config.openCellIdToken);
  static String get mapTiler => _get('maptiler', Config.mapTilerKey);
  static String get sentinel => _get('sentinel', Config.sentinelInstanceId);

  static bool isSet(String v) => v.isNotEmpty && !v.startsWith('YOUR');

  static String raw(String k) => _p?.getString('key_$k') ?? '';
  static Future<void> set(String k, String v) async => _p?.setString('key_$k', v.trim());
}
