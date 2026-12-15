import 'package:flutter/material.dart';
import 'package:maplibre_gl/maplibre_gl.dart';

import '../services/car_icon.dart';
import '../services/pin_icon.dart';
import '../services/places_osm.dart';
import '../services/speed.dart';
import '../services/store.dart';
import '../services/tower_icon.dart';
import '../services/towers.dart';

/// يرسم طبقات «سيارتي» فوق الخريطة: المسار، السيارة، الأبراج، الكشتات، الأسماء، الدروب
class MapLayers extends ChangeNotifier {
  MapLibreMapController? c;
  final SpeedGuard speed = SpeedGuard();
  Line? _trail, _route;
  List<List<double>>? _routePts;
  Symbol? _car;
  Circle? _start, _picked;
  String? _carImg;
  double? _pLat, _pLng;
  double heading = 0; // اتجاه الحركة بالدرجات (0 = شمال)
  String _lastCarColor = '#2563EB';
  Future<void> _carLock = Future.value();
  final List<Circle> _pinDots = [], _nameDots = [];
  final List<Symbol> _towerSyms = [];
  final Set<String> _towerImgs = {}, _pinImgs = {};
  final List<Symbol> _pins = [], _names = [];

  void attach(MapLibreMapController controller) {
    c?.removeListener(notifyListeners);
    c = controller;
    c!.addListener(notifyListeners); // عشان البوصلة تتحرك مع الخريطة
    CarIcon.rev.removeListener(_redrawCar);
    CarIcon.rev.addListener(_redrawCar);
    _forget();
    notifyListeners();
  }

  void _forget() {
    _trail = null;
    _route = null;
    _car = null;
    _carImg = null;
    _start = null;
    _picked = null;
    _towerSyms.clear();
    _towerImgs.clear();
    _pinImgs.clear();
    _pinDots.clear();
    _nameDots.clear();
    _pins.clear();
    _names.clear();
  }

  /// بعد تغيير ثيم الخريطة: نمسح كل شي قديم ونرسم من جديد
  Future<void> clearAll() async {
    final m = c;
    if (m != null) {
      try { await m.clearCircles(); } catch (_) {}
      try { await m.clearLines(); } catch (_) {}
      try { await m.clearSymbols(); } catch (_) {}
    }
    _forget();
    if (_routePts != null) await _drawRoute();
  }

  Future<void> _drawRoute() async {
    final m = c, p = _routePts;
    if (m == null || p == null) return;
    _route = await m.addLine(LineOptions(
        geometry: [for (final q in p) LatLng(q[0], q[1])], lineColor: '#2563EB', lineWidth: 7, lineOpacity: .9));
  }

  /// مسار الملاحة (null = يمسحه)
  Future<void> setRoute(List<List<double>>? pts) async {
    final m = c;
    if (m != null && _route != null) {
      try { await m.removeLine(_route!); } catch (_) {}
      _route = null;
    }
    _routePts = pts;
    if (pts != null) await _drawRoute();
  }

  Future<void> fitRoute(List<List<double>> pts) async {
    final m = c;
    if (m == null || pts.isEmpty) return;
    var s = 90.0, w = 180.0, n = -90.0, e = -180.0;
    for (final q in pts) {
      if (q[0] < s) s = q[0];
      if (q[0] > n) n = q[0];
      if (q[1] < w) w = q[1];
      if (q[1] > e) e = q[1];
    }
    try {
      await m.animateCamera(CameraUpdate.newLatLngBounds(
          LatLngBounds(southwest: LatLng(s, w), northeast: LatLng(n, e)),
          left: 60, right: 60, top: 150, bottom: 170));
    } catch (_) {}
  }

  Future<void> setTrail(List<Pt> pts, {String color = '#F97316'}) async {
    final m = c;
    if (m == null || pts.length < 2) return;
    final geo = [for (final p in pts) LatLng(p.lat, p.lng)];
    if (_trail == null) {
      _trail = await m.addLine(LineOptions(geometry: geo, lineColor: color, lineWidth: 5, lineOpacity: .9));
    } else {
      await m.updateLine(_trail!, LineOptions(geometry: geo));
    }
  }

  Future<void> clearTrail() async {
    final m = c;
    if (m == null || _trail == null) return;
    try { await m.removeLine(_trail!); } catch (_) {}
    _trail = null;
  }

  Future<void> setStart(Pt? p) async {
    final m = c;
    if (m == null) return;
    if (_start != null) {
      try { await m.removeCircle(_start!); } catch (_) {}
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

  /// علامة مؤقتة للمكان اللي ضغطت عليه ضغطة طويلة
  Future<void> setPicked(double? lat, double? lng) async {
    final m = c;
    if (m == null) return;
    if (_picked != null) {
      try { await m.removeCircle(_picked!); } catch (_) {}
      _picked = null;
    }
    if (lat == null || lng == null) return;
    _picked = await m.addCircle(CircleOptions(
        geometry: LatLng(lat, lng),
        circleRadius: 10,
        circleColor: '#EF4444',
        circleStrokeColor: '#FFFFFF',
        circleStrokeWidth: 3));
  }

  double? carLat, carLng; // آخر موقع للسيارة (يظهر كإحداثيات على الخريطة)

  Future<void> setCar(double lat, double lng, String color) {
    carLat = lat;
    carLng = lng;
    _lastCarColor = color;
    if (_pLat == null) {
      _pLat = lat;
      _pLng = lng;
    } else if (meters(_pLat!, _pLng!, lat, lng) > 6) {
      heading = bearing(_pLat!, _pLng!, lat, lng);
      _pLat = lat;
      _pLng = lng;
    }
    notifyListeners();
    _carLock = _carLock.then((_) => _drawCar(lat, lng, color)).catchError((_) {});
    return _carLock;
  }

  void _redrawCar() {
    if (carLat != null && carLng != null) setCar(carLat!, carLng!, _lastCarColor);
  }

  Future<void> _drawCar(double lat, double lng, String color) async {
    final m = c;
    if (m == null) return;
    await CarIcon.ensureLoaded();
    final body = CarIcon.bodyColor(color);
    final key = CarIcon.imageKey(body);
    try {
      if (_carImg != key) {
        await m.addImage(key, await CarIcon.render(CarIcon.model, body));
        _carImg = key;
      }
      final rot = CarIcon.rotate ? (heading - (m.cameraPosition?.bearing ?? 0)) : 0.0;
      final opt = SymbolOptions(
          geometry: LatLng(lat, lng),
          iconImage: key,
          iconSize: 0.3 * CarIcon.size,
          iconRotate: rot,
          iconAnchor: 'center');
      if (_car == null) {
        _car = await m.addSymbol(opt);
      } else {
        await m.updateSymbol(_car!, opt);
      }
    } catch (_) {}
  }

  @override
  void dispose() {
    CarIcon.rev.removeListener(_redrawCar);
    super.dispose();
  }

  Future<void> setTowers(List<Tower> list) async {
    final m = c;
    if (m == null) return;
    if (_towerSyms.isNotEmpty) {
      try { await m.removeSymbols(List.of(_towerSyms)); } catch (_) {}
      _towerSyms.clear();
    }
    if (list.isEmpty) return;
    // الاسم يظهر على اللوحة لما تقرّب (وإلا نكتفي بشكل البرج بدون ازدحام)
    final withLabel = (m.cameraPosition?.zoom ?? 0) >= 12.5;
    final keys = <String>[];
    for (final t in list) {
      final key = 'tw-${t.net}-${t.gen}-${withLabel ? 1 : 0}';
      keys.add(key);
      if (_towerImgs.contains(key)) continue;
      try {
        await m.addImage(
            key, await TowerIcon.render(TowerIcon.parse(t.color), '${t.operator} ${t.gen}', withLabel: withLabel));
        _towerImgs.add(key);
      } catch (_) {}
    }
    try {
      _towerSyms.addAll(await m.addSymbols([
        for (var i = 0; i < list.length; i++)
          SymbolOptions(
              geometry: LatLng(list[i].lat, list[i].lng),
              iconImage: keys[i],
              iconSize: 0.3,
              iconAnchor: 'center'),
      ]));
    } catch (_) {}
  }

  Future<void> setPins(List<Map<String, dynamic>> pins) async {
    final m = c;
    if (m == null) return;
    if (_pins.isNotEmpty) {
      try { await m.removeSymbols(List.of(_pins)); } catch (_) {}
      _pins.clear();
    }
    if (_pinDots.isNotEmpty) {
      try { await m.removeCircles(List.of(_pinDots)); } catch (_) {}
      _pinDots.clear();
    }
    if (pins.isEmpty) return;
    LatLng ll(Map<String, dynamic> p) => LatLng((p['lat'] as num).toDouble(), (p['lng'] as num).toDouble());
    // صورة لكل شكل مستخدم (تنضاف مرة وحدة)
    final ok = <String>{};
    for (final p in pins) {
      final id = PinIcon.byId(p['icon'] as String?).id;
      final key = PinIcon.key(id);
      if (_pinImgs.contains(key)) {
        ok.add(key);
        continue;
      }
      try {
        await m.addImage(key, await PinIcon.png(id));
        _pinImgs.add(key);
        ok.add(key);
      } catch (_) {}
    }
    _pins.addAll(await m.addSymbols([
      for (final p in pins)
        SymbolOptions(
          geometry: ll(p),
          iconImage: ok.contains(PinIcon.key(p['icon'] as String?)) ? PinIcon.key(p['icon'] as String?) : null,
          iconSize: 0.34,
          iconAnchor: 'bottom',
          textField: '${p['name']}',
          textSize: 16,
          textColor: '#7C2D12',
          textHaloColor: '#FFFFFF',
          textHaloWidth: 2,
          textOffset: const Offset(0, 0.3),
          textAnchor: 'top',
          fontNames: const ['Noto Sans Bold'],
        ),
    ]));
  }

  /// أسماء الوديان والفياض والرباض والطعوس والنفود
  Future<void> setNames(List<NamedPlace> list) async {
    final m = c;
    if (m == null) return;
    if (_names.isNotEmpty) {
      try { await m.removeSymbols(List.of(_names)); } catch (_) {}
      _names.clear();
    }
    if (_nameDots.isNotEmpty) {
      try { await m.removeCircles(List.of(_nameDots)); } catch (_) {}
      _nameDots.clear();
    }
    if (list.isEmpty) return;
    _nameDots.addAll(await m.addCircles([
      for (final p in list)
        CircleOptions(
            geometry: LatLng(p.lat, p.lng),
            circleRadius: 4,
            circleColor: p.color,
            circleStrokeColor: '#FFFFFF',
            circleStrokeWidth: 1),
    ]));
    _names.addAll(await m.addSymbols([
      for (final p in list)
        SymbolOptions(
          geometry: LatLng(p.lat, p.lng),
          textField: p.name,
          textSize: 14,
          textColor: p.color,
          textHaloColor: '#FFFFFF',
          textHaloWidth: 2,
          textOffset: const Offset(0, 0.8),
          textAnchor: 'top',
          fontNames: const ['Noto Sans Regular'],
        ),
    ]));
  }

  /// تبرز الدروب الترابية (من بيانات الخريطة نفسها)
  Future<void> setTracks(bool on) async {
    final m = c;
    if (m == null) return;
    try { await m.removeLayer('say-tracks'); } catch (_) {}
    if (!on) return;
    try {
      await m.addLineLayer(
        'openmaptiles',
        'say-tracks',
        const LineLayerProperties(lineColor: '#B45309', lineWidth: 2.8, lineOpacity: .95, lineDasharray: [2, 1.2]),
        sourceLayer: 'transportation',
        filter: ['==', 'class', 'track'],
        minzoom: 7,
      );
    } catch (_) {
      // الستلايت ما فيه بيانات طرق — عادي
    }
  }

  Future<void> goTo(double lat, double lng, {double zoom = 15}) async =>
      c?.animateCamera(CameraUpdate.newLatLngZoom(LatLng(lat, lng), zoom));

  /// يحرك الكاميرا بدون ما يغيّر الزوم (للتتبع)
  Future<void> pan(double lat, double lng) async => c?.animateCamera(CameraUpdate.newLatLng(LatLng(lat, lng)));
}

/// يحدّث أسماء البر الظاهرة. [fetch] = يحمّل الناقص من الإنترنت.
Future<String?> refreshNames(MapLayers l, {bool fetch = false}) async {
  final m = l.c;
  if (m == null) return null;
  final zoom = m.cameraPosition?.zoom ?? 0;
  if (zoom < 8.5) {
    await l.setNames([]);
    return 'قرّب الخريطة أكثر عشان تظهر أسماء الوديان والطعوس';
  }
  final b = await m.getVisibleRegion();
  final s = b.southwest.latitude, w = b.southwest.longitude, n = b.northeast.latitude, e = b.northeast.longitude;
  String? msg;
  if (fetch) msg = await OsmNames.ensure(s, w, n, e);
  await l.setNames(await OsmNames.inBounds(s, w, n, e));
  return msg;
}

/// يحدّث الأبراج القريبة (بدون أي أسئلة؛ يشتغل بس إذا تنزلت)
Future<void> refreshTowers(MapLayers l) async {
  final m = l.c;
  if (m == null || !await Towers.downloaded()) return;
  final t = m.cameraPosition?.target;
  if (t == null) return;
  await l.setTowers(await Towers.around(t.latitude, t.longitude, 25));
}

/// تنزيل منطقة للاستخدام بدون نت
Future<void> downloadOfflineArea(BuildContext context, MapLibreMapController c, String styleUrl) async {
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
          msg.value = 'تم ✅ — هذي المنطقة تشتغل الحين بدون نت (كل الثيمات)';
        } else if (e is Error) {
          msg.value = 'صار خطأ — تأكد من النت وجرب منطقة أصغر';
        }
      },
    );
  } catch (_) {
    msg.value = 'صار خطأ — تأكد من النت وجرب منطقة أصغر';
  }
}
