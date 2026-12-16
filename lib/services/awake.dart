import 'package:shared_preferences/shared_preferences.dart';
import 'package:wakelock_plus/wakelock_plus.dart';

/// إبقاء الشاشة شغالة: تلقائياً أثناء الملاحة، أو دائماً إذا فعّلت الخيار
class Awake {
  static bool _nav = false;
  static bool always = false;

  static Future<void> load() async {
    try {
      always = (await SharedPreferences.getInstance()).getBool('awake_always') ?? false;
    } catch (_) {}
    _apply();
  }

  static Future<void> setAlways(bool v) async {
    always = v;
    try {
      await (await SharedPreferences.getInstance()).setBool('awake_always', v);
    } catch (_) {}
    _apply();
  }

  static void nav(bool on) {
    if (_nav == on) return;
    _nav = on;
    _apply();
  }

  static void _apply() {
    try {
      if (_nav || always) {
        WakelockPlus.enable();
      } else {
        WakelockPlus.disable();
      }
    } catch (_) {}
  }
}
