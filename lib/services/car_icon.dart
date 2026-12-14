import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// شكل سيارة (منظر من فوق، المقدمة للأعلى)
class CarModel {
  final String id, name, kind;
  final double len, wid, hood, cab; // الطول، العرض، طول الكبوت، طول الكابينة (نسب من الطول)
  const CarModel(this.id, this.name, this.kind, this.len, this.wid, this.hood, this.cab);
}

/// أيقونة السيارة على الخريطة: الشكل واللون والحجم (تنحفظ)
class CarIcon {
  static const models = <CarModel>[
    CarModel('sedan', 'سيدان', 'sedan', 150, 70, .22, .42),
    CarModel('small', 'سيارة صغيرة', 'small', 118, 64, .20, .50),
    CarModel('sport', 'سبورت', 'sport', 142, 72, .30, .34),
    CarModel('suv', 'جيب', 'suv', 152, 78, .20, .56),
    CarModel('x4', 'جيب كبير', 'x4', 158, 84, .18, .60),
    CarModel('pickup', 'بكب', 'pickup', 166, 78, .20, .34),
  ];

  /// 'auto' = اللون يتحدد من التطبيق (أزرق للسيارة نفسها، وحسب الحالة في الجوال)
  static const colors = <List<String>>[
    ['auto', 'تلقائي'],
    ['#2563EB', 'أزرق'],
    ['#EF4444', 'أحمر'],
    ['#22C55E', 'أخضر'],
    ['#F59E0B', 'برتقالي'],
    ['#F5F5F5', 'أبيض'],
    ['#111827', 'أسود'],
    ['#8B5CF6', 'بنفسجي'],
    ['#9CA3AF', 'فضي'],
  ];

  static String modelId = 'sedan';
  static String colorHex = 'auto';
  static double size = 1.0;
  static final rev = ValueNotifier<int>(0);
  static bool _loaded = false;

  static CarModel get model => models.firstWhere((m) => m.id == modelId, orElse: () => models.first);

  static Future<void> ensureLoaded() async {
    if (_loaded) return;
    _loaded = true;
    try {
      final p = await SharedPreferences.getInstance();
      modelId = p.getString('car_icon_model') ?? modelId;
      colorHex = p.getString('car_icon_color') ?? colorHex;
      size = p.getDouble('car_icon_size') ?? size;
    } catch (_) {}
  }

  static Future<void> _save() async {
    try {
      final p = await SharedPreferences.getInstance();
      await p.setString('car_icon_model', modelId);
      await p.setString('car_icon_color', colorHex);
      await p.setDouble('car_icon_size', size);
    } catch (_) {}
  }

  static Future<void> setModel(String id) async {
    modelId = id;
    await _save();
    rev.value++;
  }

  static Future<void> setColor(String hex) async {
    colorHex = hex;
    await _save();
    rev.value++;
  }

  static Future<void> setSize(double s) async {
    size = s;
    await _save();
    rev.value++;
  }

  static Color parse(String hex) => Color(int.parse('FF${hex.substring(1)}', radix: 16));

  /// لون الجسم: اختيار المستخدم، أو اللون التلقائي اللي يمرره التطبيق
  static Color bodyColor(String autoHex) => parse(colorHex == 'auto' ? autoHex : colorHex);

  static String imageKey(Color body, [CarModel? m]) => 'car-${(m ?? model).id}-${body.value.toRadixString(16)}';

  static Color _l(Color c, double a) {
    final h = HSLColor.fromColor(c);
    return h.withLightness((h.lightness + a).clamp(0.0, 1.0).toDouble()).toColor();
  }

  /// يرسم السيارة PNG بشكل شبه مجسم (تدرج وظل وزجاج وإضاءات)
  static Future<Uint8List> render(CarModel m, Color body, {double px = 2}) async {
    const W = 120.0, H = 190.0;
    final rec = ui.PictureRecorder();
    final c = Canvas(rec, Rect.fromLTWH(0, 0, W * px, H * px));
    c.scale(px);
    const cx = W / 2, cy = H / 2;
    final l = m.len, w = m.wid;
    final top = cy - l / 2;
    final bottom = cy + l / 2;
    final rect = RRect.fromRectAndRadius(
        Rect.fromCenter(center: const Offset(cx, cy), width: w, height: l), Radius.circular(w * 0.32));

    // ظل
    c.drawRRect(rect.shift(const Offset(5, 8)),
        Paint()..color = const Color(0x88000000)..maskFilter = const MaskFilter.blur(BlurStyle.normal, 6));

    // الكفرات
    final wp = Paint()..color = const Color(0xFF0B0B0B);
    for (final dy in [-l * 0.30, l * 0.30]) {
      for (final side in [-1.0, 1.0]) {
        c.drawRRect(
            RRect.fromRectAndRadius(
                Rect.fromCenter(center: Offset(cx + side * (w / 2 - 1), cy + dy), width: 9, height: 22),
                const Radius.circular(3)),
            wp);
      }
    }

    // هالة بيضاء عشان تبين فوق الصور الفضائية
    c.drawRRect(
        rect,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 5
          ..color = const Color(0xE6FFFFFF));

    // الجسم بتدرج جانبي
    c.drawRRect(
        rect,
        Paint()
          ..shader = ui.Gradient.linear(Offset(cx - w / 2, cy), Offset(cx + w / 2, cy),
              [_l(body, .22), body, _l(body, -.26)], [0, .45, 1]));

    // صندوق البكب
    final cabTop = top + l * m.hood;
    final cabH = l * m.cab;
    if (m.kind == 'pickup') {
      final bedTop = cabTop + cabH + 3;
      final bed = RRect.fromRectAndRadius(
          Rect.fromLTRB(cx - w * 0.40, bedTop, cx + w * 0.40, bottom - 7), const Radius.circular(5));
      c.drawRRect(bed, Paint()..color = _l(body, -.2));
      c.drawRRect(
          bed,
          Paint()
            ..style = PaintingStyle.stroke
            ..strokeWidth = 1.5
            ..color = _l(body, .15));
    }

    // الزجاج
    final cab = RRect.fromRectAndRadius(
        Rect.fromLTWH(cx - w * 0.41, cabTop, w * 0.82, cabH), Radius.circular(w * 0.2));
    c.drawRRect(cab, Paint()..color = const Color(0xFF1B2733));

    // السقف
    final roofTop = cabTop + cabH * 0.26;
    final roofH = cabH * 0.48;
    final roof = RRect.fromRectAndRadius(
        Rect.fromLTWH(cx - w * 0.36, roofTop, w * 0.72, roofH), Radius.circular(w * 0.14));
    c.drawRRect(
        roof,
        Paint()
          ..shader = ui.Gradient.linear(Offset(cx - w * 0.36, roofTop), Offset(cx + w * 0.36, roofTop + roofH),
              [_l(body, .16), _l(body, -.04)]));

    // سكك السقف للجيبات
    if (m.kind == 'suv' || m.kind == 'x4') {
      final rp = Paint()
        ..color = const Color(0xFF1F2937)
        ..strokeWidth = 2
        ..strokeCap = StrokeCap.round;
      c.drawLine(Offset(cx - w * 0.28, roofTop + 3), Offset(cx - w * 0.28, roofTop + roofH - 3), rp);
      c.drawLine(Offset(cx + w * 0.28, roofTop + 3), Offset(cx + w * 0.28, roofTop + roofH - 3), rp);
    }

    // الاستبنة للجيب الكبير
    if (m.kind == 'x4') {
      c.drawCircle(Offset(cx, bottom + 4), 9, Paint()..color = const Color(0xFF0B0B0B));
      c.drawCircle(Offset(cx, bottom + 4), 4.5, Paint()..color = const Color(0xFF6B7280));
    }

    // المرايا
    final mp = Paint()..color = _l(body, -.1);
    for (final side in [-1.0, 1.0]) {
      c.drawOval(Rect.fromCenter(center: Offset(cx + side * (w / 2 + 1.5), cabTop + 7), width: 7, height: 10), mp);
    }

    // أضواء أمامية (فاتحة) وخلفية (حمراء)
    final hp = Paint()..color = const Color(0xFFFFF3B0);
    final tp = Paint()..color = const Color(0xFFEF4444);
    for (final side in [-1.0, 1.0]) {
      c.drawRRect(
          RRect.fromRectAndRadius(
              Rect.fromCenter(center: Offset(cx + side * w * 0.27, top + 7), width: 13, height: 5), const Radius.circular(2.5)),
          hp);
      c.drawRRect(
          RRect.fromRectAndRadius(
              Rect.fromCenter(center: Offset(cx + side * w * 0.27, bottom - 6), width: 13, height: 4.5), const Radius.circular(2)),
          tp);
    }

    // لمعة
    c.drawRRect(
        RRect.fromRectAndRadius(
            Rect.fromLTWH(cx - w * 0.30, top + l * 0.07, w * 0.18, l * 0.10), const Radius.circular(6)),
        Paint()..color = const Color(0x33FFFFFF));

    final img = await rec.endRecording().toImage((W * px).toInt(), (H * px).toInt());
    final bd = await img.toByteData(format: ui.ImageByteFormat.png);
    return bd!.buffer.asUint8List();
  }
}
