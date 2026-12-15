import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';

/// شكل علامة المكان المحفوظ (كشتة، بيت، شركة…)
class PinShape {
  final String id, name;
  final IconData? icon; // null = نرسمه يدوي (الخيمة)
  final Color color;
  const PinShape(this.id, this.name, this.icon, this.color);
}

class PinIcon {
  static const shapes = <PinShape>[
    PinShape('pin', 'دبوس', Icons.place, Color(0xFFF97316)),
    PinShape('tent', 'مخيم', null, Color(0xFF0F766E)),
    PinShape('house', 'بيت', Icons.home, Color(0xFF2563EB)),
    PinShape('office', 'شركة', Icons.apartment, Color(0xFF475569)),
    PinShape('fire', 'مشب / نار', Icons.local_fire_department, Color(0xFFDC2626)),
    PinShape('flag', 'علم', Icons.flag, Color(0xFF9333EA)),
    PinShape('star', 'نجمة', Icons.star, Color(0xFFCA8A04)),
    PinShape('water', 'بئر / ماء', Icons.water_drop, Color(0xFF0284C7)),
    PinShape('tree', 'روضة', Icons.park, Color(0xFF15803D)),
    PinShape('parking', 'موقف', Icons.local_parking, Color(0xFF1D4ED8)),
  ];

  static PinShape byId(String? id) => shapes.firstWhere((s) => s.id == id, orElse: () => shapes.first);

  static String key(String? id) => 'pin-${byId(id).id}';

  static final Map<String, Future<Uint8List>> _cache = {};
  static Future<Uint8List> png(String? id) {
    final s = byId(id);
    return _cache.putIfAbsent(s.id, () => render(s));
  }

  /// صورة العلامة: دائرة ملوّنة فيها الشكل + ذيل صغير يشير للموقع (الذيل بآخر الصورة)
  static Future<Uint8List> render(PinShape s) async {
    const px = 2.0, w = 96.0, h = 108.0;
    final rec = ui.PictureRecorder();
    final cv = Canvas(rec);
    cv.scale(px);
    const cx = 48.0, cy = 46.0;

    cv.drawOval(Rect.fromCenter(center: const Offset(cx, h - 3), width: 22, height: 6),
        Paint()..color = Colors.black.withOpacity(.28));

    final tail = Path()
      ..moveTo(cx - 17, cy + 28)
      ..lineTo(cx + 17, cy + 28)
      ..lineTo(cx, h - 4)
      ..close();
    cv.drawPath(tail, Paint()..color = Colors.white);
    final tailIn = Path()
      ..moveTo(cx - 11, cy + 29)
      ..lineTo(cx + 11, cy + 29)
      ..lineTo(cx, h - 11)
      ..close();
    cv.drawPath(tailIn, Paint()..color = s.color);

    cv.drawCircle(const Offset(cx, cy), 40, Paint()..color = Colors.white);
    cv.drawCircle(const Offset(cx, cy), 34, Paint()..color = s.color);

    if (s.icon != null) {
      final ic = s.icon!;
      final tp = TextPainter(
        text: TextSpan(
            text: String.fromCharCode(ic.codePoint),
            style: TextStyle(fontFamily: ic.fontFamily, package: ic.fontPackage, fontSize: 46, color: Colors.white)),
        textDirection: TextDirection.ltr,
      )..layout();
      tp.paint(cv, Offset(cx - tp.width / 2, cy - tp.height / 2));
    } else {
      // خيمة
      final tent = Path()
        ..moveTo(cx, cy - 20)
        ..lineTo(cx + 22, cy + 16)
        ..lineTo(cx - 22, cy + 16)
        ..close();
      cv.drawPath(tent, Paint()..color = Colors.white);
      final door = Path()
        ..moveTo(cx, cy - 2)
        ..lineTo(cx + 7, cy + 16)
        ..lineTo(cx - 7, cy + 16)
        ..close();
      cv.drawPath(door, Paint()..color = s.color);
      cv.drawLine(const Offset(cx - 26, cy + 17), const Offset(cx + 26, cy + 17),
          Paint()
            ..color = Colors.white
            ..strokeWidth = 3
            ..strokeCap = StrokeCap.round);
    }

    final img = await rec.endRecording().toImage((w * px).round(), (h * px).round());
    final bd = await img.toByteData(format: ui.ImageByteFormat.png);
    return bd!.buffer.asUint8List();
  }

  /// معاينة صغيرة للقوائم
  static Widget preview(String? id, {double size = 40}) => FutureBuilder<Uint8List>(
        future: png(id),
        builder: (_, snap) => snap.hasData
            ? Image.memory(snap.data!, width: size, height: size * 1.125, fit: BoxFit.contain, gaplessPlayback: true)
            : SizedBox(width: size, height: size * 1.125),
      );

  /// نافذة اختيار الشكل (ترجع id، وإذا أغلقها بدون اختيار ترجع الحالي أو الدبوس)
  static Future<String> pick(BuildContext context, {String? current}) async {
    final r = await showModalBottomSheet<String>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Text('اختر شكل المكان', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
            const SizedBox(height: 12),
            Wrap(spacing: 10, runSpacing: 10, alignment: WrapAlignment.center, children: [
              for (final s in shapes)
                InkWell(
                  onTap: () => Navigator.pop(ctx, s.id),
                  borderRadius: BorderRadius.circular(14),
                  child: Container(
                    width: 88,
                    padding: const EdgeInsets.all(8),
                    decoration: BoxDecoration(
                      border: Border.all(color: s.id == current ? s.color : Colors.transparent, width: 2),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Column(children: [
                      preview(s.id, size: 48),
                      const SizedBox(height: 4),
                      Text(s.name, style: const TextStyle(fontSize: 13), textAlign: TextAlign.center),
                    ]),
                  ),
                ),
            ]),
          ]),
        ),
      ),
    );
    return r ?? current ?? 'pin';
  }
}
