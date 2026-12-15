import 'dart:math';

import 'package:flutter/material.dart';
import 'package:maplibre_gl/maplibre_gl.dart';

import 'ui.dart';

/// مناطق جاهزة للتنزيل بدون نت (حدود تقريبية + أقصى تقريب مناسب لحجمها)
class OfflineArea {
  final String name, hint;
  final LatLngBounds? bounds; // null = المنطقة الظاهرة على الشاشة
  final int minZoom, maxZoom;
  const OfflineArea(this.name, this.hint, this.bounds, this.minZoom, this.maxZoom);
}

final _areas = <OfflineArea>[
  const OfflineArea('المنطقة الظاهرة الحين', 'الأدق — قرّب على مكان الكشتة قبل لا تنزّل', null, 5, 15),
  OfflineArea('الرياض ونواحيها', 'شوارع وأحياء وطرق (تقريب عالي)',
      LatLngBounds(southwest: const LatLng(24.30, 46.30), northeast: const LatLng(25.10, 47.25)), 5, 14),
  OfflineArea('الصمان والدهناء (وسط وشرق)', 'طرق ودروب وأسماء البر (تقريب متوسط)',
      LatLngBounds(southwest: const LatLng(24.50, 46.50), northeast: const LatLng(28.00, 50.00)), 5, 12),
  OfflineArea('المملكة كاملة', 'مدن وطرق رئيسية فقط (للتخطيط العام)',
      LatLngBounds(southwest: const LatLng(16.00, 34.50), northeast: const LatLng(32.30, 55.70)), 3, 9),
];

/// تقدير عدد البلاطات (tiles) لمنطقة
int estimateTiles(LatLngBounds b, int z0, int z1) {
  int x(double lon, int z) => ((lon + 180) / 360 * pow(2, z)).floor();
  int y(double lat, int z) {
    final r = lat * pi / 180;
    return ((1 - log(tan(r) + 1 / cos(r)) / pi) / 2 * pow(2, z)).floor();
  }

  var n = 0;
  for (var z = z0; z <= z1; z++) {
    final xs = x(b.northeast.longitude, z) - x(b.southwest.longitude, z) + 1;
    final ys = y(b.southwest.latitude, z) - y(b.northeast.latitude, z) + 1;
    n += xs.abs() * ys.abs();
  }
  return n;
}

const _maxTiles = 5500; // حد MapLibre الافتراضي على أندرويد ~6000

/// نافذة اختيار المنطقة ثم التنزيل
Future<void> showOfflinePicker(BuildContext context, MapLibreMapController c, String styleUrl) async {
  final picked = await showModalBottomSheet<OfflineArea>(
    context: context,
    isScrollControlled: true,
    builder: (ctx) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          const Text('تنزيل خريطة بدون نت', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
          const SizedBox(height: 4),
          const Text('اختر المنطقة. التنزيل بالثيم الحالي، ويشتغل الباقي بدون نت.',
              style: TextStyle(fontSize: 13)),
          const SizedBox(height: 8),
          for (final a in _areas)
            ListTile(
              leading: const Icon(Icons.download_for_offline),
              title: Text(a.name),
              subtitle: Text(a.hint),
              onTap: () => Navigator.pop(ctx, a),
            ),
        ]),
      ),
    ),
  );
  if (picked == null || !context.mounted) return;

  LatLngBounds bounds;
  var z0 = picked.minZoom, z1 = picked.maxZoom;
  if (picked.bounds == null) {
    bounds = await c.getVisibleRegion();
    final zoom = c.cameraPosition?.zoom ?? 10;
    if (!context.mounted) return;
    if (zoom < 8) {
      ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('قرّب الخريطة أكثر على المنطقة اللي تبي تنزلها (مثلاً منطقة الكشتة)')));
      return;
    }
    z0 = (zoom - 2).clamp(5, 12).round();
  } else {
    bounds = picked.bounds!;
  }
  // نخفّض أقصى تقريب لين يدخل تحت الحد
  while (z1 > z0 && estimateTiles(bounds, z0, z1) > _maxTiles) {
    z1--;
  }
  final tiles = estimateTiles(bounds, z0, z1);
  if (tiles > _maxTiles) {
    if (context.mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('المنطقة كبيرة على التنزيل — قرّب أكثر أو اختر منطقة أصغر')));
    }
    return;
  }
  if (!context.mounted) return;
  final ok = await confirm(context, 'تنزيل «${picked.name}»',
      'تقريب $z0 إلى $z1 (حوالي $tiles قطعة). لازم نت أثناء التنزيل. نبدأ؟');
  if (!ok || !context.mounted) return;

  final progress = ValueNotifier<double>(0);
  final msg = ValueNotifier<String>('جاري التنزيل…');
  showDialog(
    context: context,
    barrierDismissible: false,
    builder: (ctx) => AlertDialog(
      title: Text('تنزيل ${picked.name}'),
      content: ValueListenableBuilder<double>(
        valueListenable: progress,
        builder: (_, v, __) => Column(mainAxisSize: MainAxisSize.min, children: [
          LinearProgressIndicator(value: v / 100),
          const SizedBox(height: 12),
          ValueListenableBuilder<String>(valueListenable: msg, builder: (_, m, __) => Text(m)),
        ]),
      ),
      actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('إغلاق'))],
    ),
  );
  try {
    await downloadOfflineRegion(
      OfflineRegionDefinition(
        bounds: bounds,
        mapStyleUrl: styleUrl,
        minZoom: z0.toDouble(),
        maxZoom: z1.toDouble(),
      ),
      metadata: {'name': '${picked.name} ${DateTime.now().toIso8601String().substring(0, 10)}'},
      onEvent: (e) {
        if (e is InProgress) {
          progress.value = e.progress;
          msg.value = 'جاري التنزيل… ${e.progress.round()}%';
        } else if (e is Success) {
          progress.value = 100;
          msg.value = 'تم ✅ — هذي المنطقة تشتغل الحين بدون نت';
        } else if (e is Error) {
          msg.value = 'صار خطأ — تأكد من النت وجرب منطقة أصغر';
        }
      },
    );
  } catch (_) {
    msg.value = 'صار خطأ — تأكد من النت وجرب منطقة أصغر';
  }
}
