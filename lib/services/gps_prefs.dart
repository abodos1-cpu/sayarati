import 'package:flutter/foundation.dart';
import 'package:geolocator/geolocator.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// مصدر الـ GPS:
/// - «قمر مباشر» (raw) = نقرأ من شريحة الـ GPS نفسها بدون دمج مع الشبكة/الواي فاي (أدق، وما يقفز)
/// - «تلقائي» = مزوّد قوقل المدمج (أسرع بالبداية لكن أحياناً يقفز أو يضيع بشاشات السيارات)
class GpsPrefs {
  static bool raw = true;

  static Future<void> load({required bool defaultRaw}) async {
    try {
      final p = await SharedPreferences.getInstance();
      raw = p.getBool('gps_raw') ?? defaultRaw;
    } catch (_) {
      raw = defaultRaw;
    }
  }

  static Future<void> set(bool v) async {
    raw = v;
    try {
      await (await SharedPreferences.getInstance()).setBool('gps_raw', v);
    } catch (_) {}
  }

  static LocationSettings settings({int distance = 0, int seconds = 1, bool? forceRaw}) {
    if (defaultTargetPlatform == TargetPlatform.android) {
      return AndroidSettings(
        accuracy: LocationAccuracy.best,
        distanceFilter: distance,
        intervalDuration: Duration(seconds: seconds),
        forceLocationManager: forceRaw ?? raw,
      );
    }
    return LocationSettings(accuracy: LocationAccuracy.best, distanceFilter: distance);
  }
}
