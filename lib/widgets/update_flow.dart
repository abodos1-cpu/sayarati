import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:url_launcher/url_launcher.dart';

import '../services/updater.dart';
import 'ui.dart';

/// زر «تحديث التطبيق»: يفحص، يسأل، ينزّل، ويفتح شاشة التثبيت
Future<void> showUpdateFlow(BuildContext context) async {
  toast(context, 'جاري فحص التحديثات…');
  UpdateInfo? u;
  try {
    u = await Updater.check();
  } catch (_) {
    if (context.mounted) toast(context, 'تعذّر فحص التحديثات — تأكد من النت');
    return;
  }
  if (!context.mounted) return;
  if (u == null) {
    toast(context, 'عندك آخر نسخة ✅');
    return;
  }
  final ok = await confirm(
    context,
    'نسخة جديدة ${u.name}',
    u.notes.isEmpty
        ? 'نزّل ونثبّت النسخة الجديدة فوق القديمة. إعداداتك وكشتاتك تبقى.'
        : '${u.notes}\n\nتنزل فوق القديمة وإعداداتك وكشتاتك تبقى.',
  );
  if (!ok || !context.mounted) return;

  // صلاحية «تثبيت التطبيقات»: بدونها أندرويد يرفض التثبيت. نطلبها قبل التنزيل
  try {
    var st = await Permission.requestInstallPackages.status;
    if (!st.isGranted) {
      if (context.mounted) toast(context, 'فعّل «السماح بالتثبيت من هذا المصدر» ثم ارجع للتطبيق');
      st = await Permission.requestInstallPackages.request();
    }
    if (!st.isGranted) {
      if (context.mounted) {
        toast(context, 'ما انسمح بالتثبيت — فعّلها من الإعدادات ثم جرب مرة ثانية');
      }
      return;
    }
  } catch (_) {}
  if (!context.mounted) return;

  final msg = ValueNotifier<String>('جاري التنزيل…');
  final failed = ValueNotifier<bool>(false);
  final url = u.url;
  showDialog(
    context: context,
    barrierDismissible: false,
    builder: (ctx) => AlertDialog(
      title: const Text('تحديث سيارتي'),
      content: ValueListenableBuilder<String>(valueListenable: msg, builder: (_, m, __) => Text(m)),
      actions: [
        ValueListenableBuilder<bool>(
          valueListenable: failed,
          builder: (_, f, __) => f
              ? TextButton(
                  onPressed: () => launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication),
                  child: const Text('تنزيل من المتصفح'))
              : const SizedBox.shrink(),
        ),
        TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('إغلاق')),
      ],
    ),
  );
  try {
    await for (final e in Updater.install(u.url)) {
      final s = e.status.name;
      if (s == 'DOWNLOADING') {
        msg.value = 'جاري التنزيل… ${e.value ?? ''}%';
      } else if (s == 'INSTALLING') {
        msg.value = 'تنزّل ✅ — تطلع لك شاشة التثبيت، اضغط «تثبيت».\n\n'
            'لو طلع «التطبيق غير مثبّت» أو «تعارض»: نسختك الحالية بتوقيع قديم، '
            'احذفها مرة وحدة فقط وثبّت الجديدة، وبعدها كل التحديثات تنزل لوحدها.';
      } else if (s.contains('ERROR') || s == 'CANCELED') {
        msg.value = 'تعذّر التحديث\nالسبب: $s ${e.value ?? ''}\n\n'
            'جرب «تنزيل من المتصفح» تحت: ينزّل الملف ويثبّته النظام نفسه.';
        failed.value = true;
        break;
      }
    }
  } catch (err) {
    msg.value = 'تعذّر التحديث\n$err\n\nجرب «تنزيل من المتصفح» تحت.';
    failed.value = true;
  }
}
