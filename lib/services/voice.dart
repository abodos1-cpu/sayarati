import 'package:flutter_tts/flutter_tts.dart';
import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// صوت الملاحة والتنبيهات (عربي). لو الجهاز ما عنده صوت عربي يستخدم الافتراضي.
class Voice {
  static final FlutterTts _t = FlutterTts();
  static final ValueNotifier<bool> on = ValueNotifier(true);
  static bool _init = false, _loaded = false;

  static Future<void> load() async {
    if (_loaded) return;
    _loaded = true;
    try {
      final p = await SharedPreferences.getInstance();
      on.value = p.getBool('voice_on') ?? true;
    } catch (_) {}
  }

  static Future<void> toggle() async {
    on.value = !on.value;
    try {
      (await SharedPreferences.getInstance()).setBool('voice_on', on.value);
    } catch (_) {}
    if (!on.value) {
      try { await _t.stop(); } catch (_) {}
    }
  }

  static Future<void> say(String text) async {
    if (!on.value) return;
    try {
      if (!_init) {
        _init = true;
        try { await _t.setLanguage('ar-SA'); } catch (_) {}
        try { await _t.setSpeechRate(0.5); } catch (_) {}
      }
      await _t.speak(text);
    } catch (_) {}
  }
}
