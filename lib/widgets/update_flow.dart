import 'package:flutter/material.dart';

import '../services/updater.dart';
import 'ui.dart';

/// زر «تحديث التطبيق»: يفحص، يسأل، ينزّل، ويفتح شاشة التثبيت
Future<void> showUpdateFlow(BuildContext context) async {
  toast(context, 'جاري فحص التحديثات…');
  UpdateInfo? u;
  int cur = 0;
  try {
    cur = await Updater.currentBuild();
    u = await Updater.check();
  } catch (_) {
    if (context.mounted) toast(context, 'تعذّر فحص التحديثات — تأكد من النت');
    return;
  }
  if (!context.mounted) return;
  if (u == null) {
    toast(context, 'عندك آخر نسخة ✅ (نسختك v$cur)');
    return;
  }
  final head = 'نسختك الحالية: v$cur ← الجديدة: ${u.name}';
  final ok = await confirm(
    context,
    'نسخة جديدة ${u.name}',
    u.notes.isEmpty
        ? '$head\n\nننزّل ونثبّت فوق القديمة. إعداداتك وكشتاتك تبقى.'
        : '$head\n\n${u.notes}\n\nتنزل فوق القديمة وإعداداتك وكشتاتك تبقى.',
  );
  if (!ok || !context.mounted) return;

  final msg = ValueNotifier<String>('جاري التنزيل…');
  showDialog(
    context: context,
    barrierDismissible: false,
    builder: (ctx) => AlertDialog(
      title: const Text('تحديث سيارتي'),
      content: ValueListenableBuilder<String>(valueListenable: msg, builder: (_, m, __) => Text(m)),
      actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('إغلاق'))],
    ),
  );
  try {
    await for (final e in Updater.install(u.url, u.build)) {
      final s = e.status.name;
      if (s == 'DOWNLOADING') {
        msg.value = 'جاري التنزيل… ${e.value ?? ''}%';
      } else if (s == 'INSTALLING') {
        msg.value = 'تنزّل ✅ — تطلع لك شاشة التثبيت، اضغط «تثبيت».\n'
            'إذا طلب «السماح بالتثبيت من هذا المصدر» وافق، ثم ارجع واضغط تحديث مرة ثانية.\n'
            'بعد التثبيت افتح «المزيد ← تحديث التطبيق» لتتأكد إن رقم نسختك صار ${u.name}.';
      } else if (s.contains('ERROR') || s == 'CANCELED') {
        msg.value = 'تعذّر التحديث ($s). تأكد من النت، وإن التطبيق مسموح له بتثبيت التطبيقات من الإعدادات.';
        break;
      }
    }
  } catch (_) {
    msg.value = 'تعذّر التحديث. جرب مرة ثانية.';
  }
}
