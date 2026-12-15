import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';

/// أيقونة برج اتصالات: صاري شبكي + موجات، ولون المشغّل، واختياري لوحة فيها الاسم والجيل
/// (الصورة نصفها العلوي البرج ونصفها السفلي الاسم، وقاعدة البرج بالمنتصف تماماً = نقطة المرتكز)
class TowerIcon {
  static Color parse(String hex) => Color(int.parse(hex.substring(1), radix: 16) | 0xFF000000);

  static Future<Uint8List> render(Color color, String label, {bool withLabel = true}) async {
    const px = 2.0; // دقة مضاعفة
    const w = 200.0, t = 80.0; // العرض، ارتفاع نصف البرج
    final rec = ui.PictureRecorder();
    final cv = Canvas(rec);
    cv.scale(px);

    final cx = w / 2;
    const apex = 14.0;
    const baseY = t; // قاعدة البرج على خط المنتصف
    const half = 15.0;

    Paint stroke(Color c, double wd) => Paint()
      ..color = c
      ..style = PaintingStyle.stroke
      ..strokeWidth = wd
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;

    // ظل خفيف تحت القاعدة
    cv.drawOval(Rect.fromCenter(center: Offset(cx, baseY), width: 34, height: 8),
        Paint()..color = Colors.black.withOpacity(.28));

    // الصاري (إطار أبيض ثم لون المشغّل)
    final mast = Path()
      ..moveTo(cx, apex)
      ..lineTo(cx - half, baseY)
      ..moveTo(cx, apex)
      ..lineTo(cx + half, baseY)
      ..moveTo(cx - half, baseY)
      ..lineTo(cx + half, baseY);
    // قضبان أفقية + تعريجة (X) تعطي شكل الصاري الشبكي
    final bars = Path();
    const ys = [apex, 36.0, 56.0, baseY];
    double k(double y) => (y - apex) / (baseY - apex) * half;
    for (var i = 1; i < ys.length; i++) {
      final y0 = ys[i - 1], y1 = ys[i];
      bars
        ..moveTo(cx - k(y1), y1)
        ..lineTo(cx + k(y1), y1)
        ..moveTo(cx - k(y0), y0)
        ..lineTo(cx + k(y1), y1)
        ..moveTo(cx + k(y0), y0)
        ..lineTo(cx - k(y1), y1);
    }
    cv.drawPath(mast, stroke(Colors.white, 7));
    cv.drawPath(bars, stroke(Colors.white, 5));
    cv.drawPath(mast, stroke(color, 4));
    cv.drawPath(bars, stroke(color, 2.4));

    // موجات الإشارة
    for (final r in [11.0, 19.0]) {
      for (final side in [-1.0, 1.0]) {
        final rect = Rect.fromCircle(center: Offset(cx, apex), radius: r);
        final start = side < 0 ? 3.14159 * 0.80 : -3.14159 * 0.20;
        cv.drawArc(rect, start, 3.14159 * 0.40, false, stroke(Colors.white, 5.5));
        cv.drawArc(rect, start, 3.14159 * 0.40, false, stroke(color, 3));
      }
    }
    // رأس البرج
    cv.drawCircle(Offset(cx, apex), 5.5, Paint()..color = Colors.white);
    cv.drawCircle(Offset(cx, apex), 3.6, Paint()..color = color);

    if (withLabel && label.isNotEmpty) {
      final tp = TextPainter(
        text: TextSpan(
            text: label,
            style: const TextStyle(color: Colors.white, fontSize: 24, fontWeight: FontWeight.w800)),
        textDirection: TextDirection.ltr,
      )..layout();
      final pw = tp.width + 22, ph = tp.height + 6;
      final rr = RRect.fromRectAndRadius(
          Rect.fromLTWH(cx - pw / 2, baseY + 10, pw, ph), const Radius.circular(12));
      cv.drawRRect(rr, Paint()..color = Colors.white);
      cv.drawRRect(rr.deflate(2.5), Paint()..color = color);
      tp.paint(cv, Offset(cx - tp.width / 2, baseY + 10 + 3));
    }

    final img = await rec.endRecording().toImage((w * px).round(), (t * 2 * px).round());
    final bd = await img.toByteData(format: ui.ImageByteFormat.png);
    return bd!.buffer.asUint8List();
  }
}
