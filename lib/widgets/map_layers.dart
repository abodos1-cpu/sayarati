import 'package:flutter/material.dart';
import 'package:maplibre_gl/maplibre_gl.dart';

import '../config.dart';
import '../services/store.dart';
import '../services/towers.dart';

/// يرسم طبقات «سيارتي» فوق الخريطة: المسار، السيارة، الأبراج، الكشتات
class MapLayers {
  MapLibreMapController? c;
  Line? _trail;
  Circle? _car;
  Circle? _start;
  final List<Circle> _towers = [];
  final List<Symbol> _pins = [];

  void attach(MapLibreMapController controller) {
    c = controller;
    _trail = null;
    _car = null;
    _start = null;
    _towers.clear();
    _pins.clear();
  }

  Future<void> setTrail(List<Pt> pts, {String color = '#F97316'}) async {
    final m = c;
    if (m == null) return;
    final geo = [for (final p in pts) LatLng(p.lat, p.lng)];
    if (geo.length < 2) return;
    if (_trail == null) {
      _trail = await m.addLine(LineOptions(geometry: geo, lineColor: color, lineWidth: 5, lineOpacity: .9));
    } else {
      await m.updateLine(_trail!, LineOptions(geometry: geo));
    }
  }

  Future<void> setStart(Pt? p) async {
    final m = c;
    if (m == null) return;
    if (_start != null) {
      await m.removeCircle(_start!);
      _start = null;
    }
    if (p == null) return;
    _start = await m.addCircle(CircleOptions(
        geometry: LatLng(p.lat, p.lng),
        circleRadius: 9,
        circleColor: '#22C55E',
        circleStrokeColor: '#FFFFFF',
        circleStrokeWidth: 3));
  }

  Future<void> setCar(double lat, double lng, String color) async {
    final m = c;
    if (m == null) return;
    if (_car == null) {
      _car = await m.addCircle(CircleOptions(
          geometry: LatLng(lat, lng),
          circleRadius: 11,
          circleColor: color,
          circleStrokeColor: '#FFFFFF',
          circleStrokeWidth: 4));
    } else {
      await m.updateCircle(_car!, CircleOptions(geometry: LatLng(lat, lng), circleColor: color));
    }
  }

  Future<void> setTowers(List<Tower> list) async {
    final m = c;
    if (m == null) return;
    if (_towers.isNotEmpty) {
      await m.removeCircles(List.of(_towers));
      _towers.clear();
    }
    if (list.isEmpty) return;
    final added = await m.addCircles([
      for (final t in list)
        CircleOptions(
            geometry: LatLng(t.lat, t.lng),
            circleRadius: 6,
            circleColor: t.color,
            circleStrokeColor: '#FFFFFF',
            circleStrokeWidth: 1.5,
            circleOpacity: .9),
    ]);
    _towers.addAll(added);
  }

  Future<void> setPins(List<Map<String, dynamic>> pins) async {
    final m = c;
    if (m == null) return;
    if (_pins.isNotEmpty) {
      await m.removeSymbols(List.of(_pins));
      _pins.clear();
    }
    for (final p in pins) {
      _pins.add(await m.addSymbol(SymbolOptions(
        geometry: LatLng((p['lat'] as num).toDouble(), (p['lng'] as num).toDouble()),
        textField: '⛺ ${p['name']}',
        textSize: 15,
        textColor: '#111827',
        textHaloColor: '#FFFFFF',
        textHaloWidth: 2,
        textOffset: const Offset(0, -1.2),
      )));
    }
  }

  Future<void> goTo(double lat, double lng, {double zoom = 15}) async =>
      c?.animateCamera(CameraUpdate.newLatLngZoom(LatLng(lat, lng), zoom));
}

/// زر اختيار ثيم الخريطة
class ThemeButton extends StatelessWidget {
  final String current;
  final ValueChanged<String> onPick;
  const ThemeButton({super.key, required this.current, required this.onPick});

  @override
  Widget build(BuildContext context) {
    return PopupMenuButton<String>(
      tooltip: 'ثيم الخريطة',
      icon: const Icon(Icons.layers, color: Colors.white),
      onSelected: onPick,
      itemBuilder: (_) => [
        for (final e in MapThemes.all.entries)
          CheckedPopupMenuItem(value: e.value, checked: e.value == current, child: Text(e.key)),
      ],
    );
  }
}

/// تنزيل منطقة للاستخدام بدون نت
Future<void> downloadOfflineArea(BuildContext context, MapLibreMapController c, String styleUrl) async {
  if (styleUrl.trimLeft().startsWith('{')) {
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
        content: Text('طبقة «ستلايت حديث» تحتاج نت. اختر ثيم ثاني عشان تنزّل المنطقة')));
    return;
  }
  final b = await c.getVisibleRegion();
  final zoom = c.cameraPosition?.zoom ?? 10;
  if (!context.mounted) return;
  if (zoom < 8) {
    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
        content: Text('قرّب الخريطة أكثر على المنطقة اللي تبي تنزلها (مثلاً منطقة الكشتة)')));
    return;
  }
  final progress = ValueNotifier<double>(0);
  final msg = ValueNotifier<String>('جاري التنزيل…');
  showDialog(
    context: context,
    barrierDismissible: false,
    builder: (ctx) => AlertDialog(
      title: const Text('تنزيل الخريطة بدون نت'),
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
        bounds: b,
        mapStyleUrl: styleUrl,
        minZoom: (zoom - 2).clamp(5, 12).toDouble(),
        maxZoom: 15,
      ),
      metadata: {'name': 'منطقة ${DateTime.now().toIso8601String().substring(0, 10)}'},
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
