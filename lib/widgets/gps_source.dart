import 'package:flutter/material.dart';

import '../services/awake.dart';
import '../services/car_service.dart';
import '../services/gps_prefs.dart';
import 'ui.dart';

/// اختيار مصدر الـ GPS (قمر مباشر / تلقائي)
Future<void> pickGpsSource(BuildContext context, {bool restartCar = false}) async {
  final v = await showDialog<bool>(
    context: context,
    builder: (ctx) => SimpleDialog(
      title: const Text('مصدر الـ GPS'),
      children: [
        ListTile(
          leading: Icon(GpsPrefs.raw ? Icons.check_circle : Icons.circle_outlined, color: const Color(0xFF22C55E)),
          title: const Text('قمر مباشر (أدق)'),
          subtitle: const Text('يقرأ من شريحة الـ GPS نفسها بدون دمج مع الشبكة — أقل قفزات. أول تثبيت ممكن ياخذ دقيقة.'),
          onTap: () => Navigator.pop(ctx, true),
        ),
        ListTile(
          leading: Icon(!GpsPrefs.raw ? Icons.check_circle : Icons.circle_outlined, color: const Color(0xFF22C55E)),
          title: const Text('تلقائي (قوقل)'),
          subtitle: const Text('أسرع بالبداية، لكن أحياناً يقفز أو يضيع في شاشات السيارات.'),
          onTap: () => Navigator.pop(ctx, false),
        ),
      ],
    ),
  );
  if (v == null || v == GpsPrefs.raw) return;
  await GpsPrefs.set(v);
  if (restartCar) {
    await CarService.stop();
    await Future.delayed(const Duration(seconds: 2));
    await CarService.start();
  }
  if (context.mounted) toast(context, v ? 'تم: قمر مباشر ✅' : 'تم: تلقائي ✅');
}

/// تبديل «الشاشة شغالة دائماً»
Future<void> toggleAwake(BuildContext context) async {
  await Awake.setAlways(!Awake.always);
  if (context.mounted) {
    toast(context, Awake.always ? 'الشاشة بتبقى شغالة دائماً ✅' : 'الشاشة تبقى شغالة أثناء الملاحة بس');
  }
}
