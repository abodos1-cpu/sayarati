import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// شكل السيارة (منظر من فوق، المقدمة للأعلى)
class CarModel {
  final String id, name, kind;
  final double len, wid, hood, cab; // الطول، العرض، طول الكبوت، طول الكابينة (نسب من الطول)
  const CarModel(this.id, this.name, this.kind, this.len, this.wid, this.hood, this.cab);
}

/// أيقونة السيارة على الخريطة: الشكل واللون والحجم والاتجاه (تنحفظ)
class CarIcon {
  static const models = <CarModel>[
    CarModel('sedan', 'سيدان', 'sedan', 152, 68, .20, .40),
    CarModel('small', 'سيارة صغيرة', 'small', 108, 62, .18, .52),
    CarModel('sport', 'سبورت', 'sport', 150, 76, .34, .30),
    CarModel('suv', 'جيب', 'suv', 142, 80, .18, .60),
    CarModel('x4', 'جيب كبير', 'x4', 152, 88, .16, .62),
    CarModel('pickup', 'بكب', 'pickup', 172, 78, .20, .30),
    CarModel('arrow', 'سهم', 'arrow', 120, 84, 0, 0),
  ];

  /// 'auto' = اللون يتحدد من التطبيق (أزرق للسيارة نفسها، وحسب الحالة في الجوال)
  static const colors = <List<String>>[
    ['auto', 'تلقائي'],
    ['#2563EB', 'أزرق'],
    ['#38BDF8', 'سماوي'],
    ['#14B8A6', 'تركوازي'],
    ['#22C55E', 'أخضر'],
    ['#A3E635', 'ليموني'],
    ['#FACC15', 'أصفر'],
    ['#F97316', 'برتقالي'],
    ['#EF4444', 'أحمر'],
    ['#EC4899', 'وردي'],
    ['#8B5CF6', 'بنفسجي'],
    ['#92400E', 'بني'],
    ['#D2B48C', 'رملي'],
    ['#B8860B', 'ذهبي'],
    ['#F5F5F5', 'أبيض'],
    ['#9CA3AF', 'فضي'],
    ['#4B5563', 'رمادي'],
    ['#111827', 'أسود'],
  ];

  static String modelId = 'sedan';
  static String colorHex = 'auto';
  static double size = 1.0;
  static bool rotate = true; // السيارة تدور مع اتجاه الحركة
  static bool cone = true; // شعاع يوضح الاتجاه قدام السيارة
  static final rev = ValueNotifier<int>(0);
  static bool _loaded = false;

  static CarModel get model => models.firstWhere((m) => m.id == modelId, orElse: () => models.first);

  static bool get isPreset => colorHex == 'auto' || colors.any((c) => c[0] == colorHex);

  static Future<void> ensureLoaded() async {
    if (_loaded) return;
    _loaded = true;
    try {
      final p = await SharedPreferences.getInstance();
      modelId = p.getString('car_icon_model') ?? modelId;
      colorHex = p.getString('car_icon_color') ?? colorHex;
      size = p.getDouble('car_icon_size') ?? size;
      rotate = p.getBool('car_icon_rotate') ?? rotate;
      cone = p.getBool('car_icon_cone') ?? cone;
    } catch (_) {}
  }

  static Future<void> _save() async {
    try {
      final p = await SharedPreferences.getInstance();
      await p.setString('car_icon_model', modelId);
      await p.setString('car_icon_color', colorHex);
      await p.setDouble('car_icon_size', size);
      await p.setBool('car_icon_rotate', rotate);
      await p.setBool('car_icon_cone', cone);
    } catch (_) {}
  }

  static Future<void> update({String? model, String? color, double? sz, bool? rot, bool? cn}) async {
    if (model != null) modelId = model;
    if (color != null) colorHex = color;
    if (sz != null) size = sz;
    if (rot != null) rotate = rot;
    if (cn != null) cone = cn;
    await _save();
    rev.value++;
  }

  static Color parse(String hex) => Color(int.parse('FF${hex.substring(1)}', radix: 16));

  static String toHex(Color c) => '#${(c.value & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase()}';

  /// لون الجسم: اختيار المستخدم، أو اللون التلقائي اللي يمرره التطبيق
  static Color bodyColor(String autoHex) => parse(colorHex == 'auto' ? autoHex : colorHex);

  static String imageKey(Color body) => 'car-$modelId-${body.value.toRadixString(16)}-${cone ? 1 : 0}';

  static Color _l(Color c, double a) {
    final h = HSLColor.fromColor(c);
    return h.withLightness((h.lightness + a).clamp(0.0, 1.0).toDouble()).toColor();
  }

  static double _radius(String kind, double w) => switch (kind) {
        'sedan' => w * 0.36,
        'small' => w * 0.42,
        'sport' => w * 0.30,
        'suv' => w * 0.20,
        'x4' => w * 0.13,
        'pickup' => w * 0.16,
        _ => w * 0.3,
      };

  /// يرسم الأيقونة PNG مربعة (عشان تدور حول مركزها): ظل وتدرج وزجاج وإضاءات وشعاع اتجاه
  static Future<Uint8List> render(CarModel m, Color body, {double px = 2, bool? withCone}) async {
    const S = 280.0;
    const cx = S / 2, cy = S / 2;
    final showCone = withCone ?? cone;
    final rec = ui.PictureRecorder();
    final c = Canvas(rec, Rect.fromLTWH(0, 0, S * px, S * px));
    c.scale(px);

    if (m.kind == 'arrow') {
      _arrow(c, body, cx, cy, showCone);
    } else {
      _car(c, m, body, cx, cy, showCone);
    }

    final img = await rec.endRecording().toImage((S * px).toInt(), (S * px).toInt());
    final bd = await img.toByteData(format: ui.ImageByteFormat.png);
    return bd!.buffer.asUint8List();
  }

  static void _coneShape(Canvas c, double cx, double frontY, Color body) {
    final path = Path()
      ..moveTo(cx, frontY)
      ..lineTo(cx - 96, 4)
      ..lineTo(cx + 96, 4)
      ..close();
    // شعاع بنفس لون المؤشر، واضح عند السيارة ويتلاشى للأمام
    c.drawPath(
        path,
        Paint()
          ..shader = ui.Gradient.linear(Offset(cx, frontY), Offset(cx, 4),
              [body.withOpacity(0.95), body.withOpacity(0.55), body.withOpacity(0.0)], [0, 0.55, 1]));
    // خطّين جانبيين يحدّدون الشعاع
    final edge = Paint()
      ..style = PaintingStyle.stroke
      ..strokeCap = StrokeCap.round
      ..strokeWidth = 5
      ..shader = ui.Gradient.linear(Offset(cx, frontY), Offset(cx, 4),
          [const Color(0xFFFFFFFF), const Color(0x00FFFFFF)]);
    c.drawLine(Offset(cx, frontY), Offset(cx - 96, 4), edge);
    c.drawLine(Offset(cx, frontY), Offset(cx + 96, 4), edge);
  }

  static void _arrow(Canvas c, Color body, double cx, double cy, bool showCone) {
    if (showCone) _coneShape(c, cx, cy - 66, body);
    final p = Path()
      ..moveTo(cx, cy - 66)
      ..lineTo(cx + 56, cy + 58)
      ..lineTo(cx, cy + 32)
      ..lineTo(cx - 56, cy + 58)
      ..close();
    c.drawPath(
        p.shift(const Offset(4, 7)),
        Paint()
          ..color = const Color(0x88000000)
          ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 6));
    c.drawPath(
        p,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeJoin = StrokeJoin.round
          ..strokeWidth = 12
          ..color = const Color(0xF2FFFFFF));
    c.drawPath(
        p,
        Paint()
          ..shader = ui.Gradient.linear(Offset(cx - 56, cy), Offset(cx + 56, cy),
              [_l(body, .2), body, _l(body, -.22)], [0, .5, 1]));
    c.drawPath(
        p,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeJoin = StrokeJoin.round
          ..strokeWidth = 2
          ..color = _l(body, -.3));
  }

  static void _car(Canvas c, CarModel m, Color body, double cx, double cy, bool showCone) {
    final l = m.len, w = m.wid;
    final top = cy - l / 2;
    final bottom = cy + l / 2;
    final r = _radius(m.kind, w);
    final rect = RRect.fromRectAndRadius(Rect.fromCenter(center: Offset(cx, cy), width: w, height: l), Radius.circular(r));

    if (showCone) _coneShape(c, cx, top - 2, body);

    // ظل
    c.drawRRect(
        rect.shift(const Offset(5, 8)),
        Paint()
          ..color = const Color(0x88000000)
          ..maskFilter = const MaskFilter.blur(BlurStyle.normal, 6));

    // الكفرات (الجيبات والبكب أعرض)
    final big = m.kind == 'x4' || m.kind == 'pickup' || m.kind == 'suv';
    final ww = big ? 12.0 : 9.0, wh = big ? 26.0 : 22.0;
    final wp = Paint()..color = const Color(0xFF0B0B0B);
    for (final dy in [-l * 0.30, l * 0.30]) {
      for (final side in [-1.0, 1.0]) {
        c.drawRRect(
            RRect.fromRectAndRadius(
                Rect.fromCenter(center: Offset(cx + side * (w / 2 - 1), cy + dy), width: ww, height: wh), const Radius.circular(3)),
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

    final cabTop = top + l * m.hood;
    final cabH = l * m.cab;
    final dark = _l(body, -.2);

    // السبورت: خطين سباق على الكبوت والشنطة
    if (m.kind == 'sport') {
      final sp = Paint()..color = const Color(0x55FFFFFF);
      c.drawRect(Rect.fromLTWH(cx - 9, top + 10, 5, cabTop - top - 10), sp);
      c.drawRect(Rect.fromLTWH(cx + 4, top + 10, 5, cabTop - top - 10), sp);
      c.drawRect(Rect.fromLTWH(cx - 9, cabTop + cabH + 2, 5, bottom - (cabTop + cabH) - 14), sp);
      c.drawRect(Rect.fromLTWH(cx + 4, cabTop + cabH + 2, 5, bottom - (cabTop + cabH) - 14), sp);
    }

    // السيدان: غطاء شنطة واضح
    if (m.kind == 'sedan') {
      final trunk = RRect.fromRectAndRadius(
          Rect.fromLTRB(cx - w * 0.36, cabTop + cabH + 3, cx + w * 0.36, bottom - 9), Radius.circular(w * 0.18));
      c.drawRRect(trunk, Paint()..color = _l(body, -.07));
      c.drawRRect(
          trunk,
          Paint()
            ..style = PaintingStyle.stroke
            ..strokeWidth = 1.4
            ..color = dark);
    }

    // البكب: صندوق مفتوح بأضلاع
    if (m.kind == 'pickup') {
      final bedTop = cabTop + cabH + 3;
      final bed = RRect.fromRectAndRadius(Rect.fromLTRB(cx - w * 0.41, bedTop, cx + w * 0.41, bottom - 6), const Radius.circular(4));
      c.drawRRect(bed, Paint()..color = const Color(0xFF1F2937));
      c.drawRRect(
          bed,
          Paint()
            ..style = PaintingStyle.stroke
            ..strokeWidth = 2.5
            ..color = _l(body, .1));
      final rib = Paint()
        ..color = const Color(0xFF374151)
        ..strokeWidth = 2;
      final n = 4;
      for (var i = 1; i <= n; i++) {
        final y = bedTop + (bottom - 6 - bedTop) * i / (n + 1);
        c.drawLine(Offset(cx - w * 0.38, y), Offset(cx + w * 0.38, y), rib);
      }
    }

    // الزجاج
    final cab = RRect.fromRectAndRadius(Rect.fromLTWH(cx - w * 0.41, cabTop, w * 0.82, cabH), Radius.circular(w * 0.16));
    c.drawRRect(cab, Paint()..color = const Color(0xFF1B2733));

    // السقف
    final roofTop = cabTop + cabH * (m.kind == 'sport' ? 0.30 : 0.24);
    final roofH = cabH * (m.kind == 'sport' ? 0.42 : (m.kind == 'suv' || m.kind == 'x4' ? 0.58 : 0.50));
    final roof = RRect.fromRectAndRadius(
        Rect.fromLTWH(cx - w * 0.36, roofTop, w * 0.72, roofH), Radius.circular(w * (m.kind == 'x4' || m.kind == 'suv' ? 0.08 : 0.14)));
    c.drawRRect(
        roof,
        Paint()
          ..shader = ui.Gradient.linear(
              Offset(cx - w * 0.36, roofTop), Offset(cx + w * 0.36, roofTop + roofH), [_l(body, .16), _l(body, -.04)]));

    // سكك السقف للجيبات، وسقّاطة كاملة للجيب الكبير
    if (m.kind == 'suv' || m.kind == 'x4') {
      final rp = Paint()
        ..color = const Color(0xFF1F2937)
        ..strokeWidth = 2.4
        ..strokeCap = StrokeCap.round;
      c.drawLine(Offset(cx - w * 0.28, roofTop + 3), Offset(cx - w * 0.28, roofTop + roofH - 3), rp);
      c.drawLine(Offset(cx + w * 0.28, roofTop + 3), Offset(cx + w * 0.28, roofTop + roofH - 3), rp);
      if (m.kind == 'x4') {
        for (var i = 1; i <= 3; i++) {
          final y = roofTop + roofH * i / 4;
          c.drawLine(Offset(cx - w * 0.28, y), Offset(cx + w * 0.28, y), rp);
        }
      }
    }

    // الجيب الكبير: مصدّ أمامي + استبنة
    if (m.kind == 'x4') {
      c.drawRRect(
          RRect.fromRectAndRadius(Rect.fromLTWH(cx - w * 0.36, top - 1, w * 0.72, 8), const Radius.circular(3)),
          Paint()..color = const Color(0xFF6B7280));
      c.drawCircle(Offset(cx, bottom + 4), 10, Paint()..color = const Color(0xFF0B0B0B));
      c.drawCircle(Offset(cx, bottom + 4), 5, Paint()..color = const Color(0xFF6B7280));
    }

    // السبورت: جناح خلفي
    if (m.kind == 'sport') {
      c.drawRRect(
          RRect.fromRectAndRadius(Rect.fromLTWH(cx - w * 0.42, bottom - 12, w * 0.84, 6), const Radius.circular(3)),
          Paint()..color = const Color(0xFF111111));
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
              Rect.fromCenter(center: Offset(cx + side * w * 0.27, top + (m.kind == 'x4' ? 13 : 7)), width: 13, height: 5),
              const Radius.circular(2.5)),
          hp);
      c.drawRRect(
          RRect.fromRectAndRadius(
              Rect.fromCenter(center: Offset(cx + side * w * 0.27, bottom - 4), width: 13, height: 4.5), const Radius.circular(2)),
          tp);
    }

    // لمعة
    c.drawRRect(
        RRect.fromRectAndRadius(Rect.fromLTWH(cx - w * 0.30, top + l * 0.07, w * 0.18, l * 0.08), const Radius.circular(6)),
        Paint()..color = const Color(0x33FFFFFF));
  }
}
