import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';
import 'package:maplibre_gl/maplibre_gl.dart' show LatLng;
import 'package:flutter_blue_plus/flutter_blue_plus.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:url_launcher/url_launcher.dart';

import '../config.dart';
import '../services/beacon.dart';
import '../services/cloud.dart';
import '../services/keys.dart';
import '../services/map_config.dart';
import '../services/store.dart';
import '../widgets/layers_sheet.dart';
import '../widgets/map_controls.dart';
import '../widgets/map_layers.dart';
import '../services/routing.dart';
import '../widgets/nav.dart';
import '../widgets/place_sheet.dart';
import '../widgets/search_sheet.dart';
import '../widgets/ui.dart';
import 'settings_screen.dart';

/// شاشة الجوال: وين سيارتي؟
class PhoneScreen extends StatefulWidget {
  const PhoneScreen({super.key});
  @override
  State<PhoneScreen> createState() => _PhoneScreenState();
}

class _PhoneScreenState extends State<PhoneScreen> {
  late SharedPreferences prefs;
  bool ready = false;
  Cloud? cloud;
  String carId = '', carName = 'سيارتي';
  final layers = MapLayers();
  final cfg = MapConfig();
  late final NavController nav = NavController(layers);
  StreamSubscription<Position>? navSub;

  Pt? car;
  int up = 0;
  String source = 'net';
  bool first = true;
  Pt? guard;
  bool alarm = false;
  bool scanning = false;
  Timer? poll, idleTimer;
  StreamSubscription? scanSub;
  String _ovKey = '';
  String? _lastMsg;
  List<Map<String, dynamic>> pins = [];

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    prefs = await SharedPreferences.getInstance();
    await cfg.load();
    pins = (jsonDecode(prefs.getString('pins') ?? '[]') as List).cast<Map<String, dynamic>>();
    _ovKey = _key();
    cfg.addListener(_onCfg);
    nav.addListener(() {
      if (mounted) setState(() {});
    });
    final pair = prefs.getString('pair');
    if (pair != null) _applyPair(jsonDecode(pair) as Map);
    setState(() => ready = true);
    await Permission.locationWhenInUse.request();
  }

  String _key() => (cfg.overlays.toList()..sort()).join(',');

  void _onCfg() {
    final k = _key();
    if (k == _ovKey) return;
    _ovKey = k;
    _redraw();
  }

  void _applyPair(Map p) {
    carId = p['id'] as String;
    carName = (p['n'] as String?) ?? 'سيارتي';
    cloud = Cloud((p['db'] as String?) ?? Keys.firebaseUrl, carId);
    poll?.cancel();
    poll = Timer.periodic(const Duration(seconds: 5), (_) => _pollLast());
    _pollLast();
  }

  @override
  void dispose() {
    poll?.cancel();
    idleTimer?.cancel();
    scanSub?.cancel();
    navSub?.cancel();
    cfg.removeListener(_onCfg);
    super.dispose();
  }

  Future<void> _pollLast() async {
    final d = await cloud?.getLast();
    if (d == null || d['lat'] == null) return;
    final p = Pt.fromJson(d);
    if (car != null && source == 'bt' && car!.t > p.t) return;
    car = p;
    up = (d['up'] as num?)?.toInt() ?? p.t;
    source = 'net';
    _draw();
  }

  Future<void> _redraw() async {
    if (layers.c == null) return;
    if (cfg.has('trail')) {
      await layers.setTrail(await cloud?.getTrail(const Duration(hours: 24)) ?? [], color: '#3B82F6');
    } else {
      await layers.clearTrail();
    }
    await layers.setTracks(cfg.has('tracks'));
    await layers.setPins(cfg.has('pins') ? pins : []);
    if (cfg.has('names')) {
      await refreshNames(layers, fetch: false);
    } else {
      await layers.setNames([]);
    }
    _draw();
  }

  void _onIdle() {
    idleTimer?.cancel();
    idleTimer = Timer(const Duration(milliseconds: 800), () async {
      if (!mounted || !cfg.has('names')) return;
      final m = await refreshNames(layers, fetch: true);
      if (m != null && m != _lastMsg && mounted) {
        _lastMsg = m;
        toast(context, m);
      }
    });
  }

  void _draw() {
    if (car == null) return;
    final fresh = DateTime.now().millisecondsSinceEpoch - up < 3 * 60 * 1000;
    final moving = fresh && car!.spd > 3;
    final color = source == 'bt'
        ? '#3B82F6'
        : moving
            ? '#22C55E'
            : fresh
                ? '#F59E0B'
                : '#64748B';
    layers.setCar(car!.lat, car!.lng, color);
    if (first) {
      layers.goTo(car!.lat, car!.lng, zoom: 16);
      first = false;
    }
    if (guard != null && guard!.distanceTo(car!) > 100) alarm = true;
    if (mounted) setState(() {});
  }

  // ---------------- ربط بمسح رمز QR
  Future<void> _scanPair() async {
    await Permission.camera.request();
    if (!mounted) return;
    final raw = await Navigator.push<String>(
      context,
      MaterialPageRoute(
        builder: (ctx) => Scaffold(
          appBar: AppBar(title: const Text('امسح الرمز اللي على شاشة السيارة')),
          body: MobileScanner(onDetect: (cap) {
            final v = cap.barcodes.isEmpty ? null : cap.barcodes.first.rawValue;
            if (v != null && v.contains('"id"')) Navigator.pop(ctx, v);
          }),
        ),
      ),
    );
    if (raw == null) return;
    try {
      final m = jsonDecode(raw) as Map;
      await prefs.setString('pair', raw);
      _applyPair(m);
      if (mounted) toast(context, 'تم الربط بـ «$carName» ✅');
      setState(() {});
    } catch (_) {
      if (mounted) toast(context, 'الرمز غير صحيح');
    }
  }

  // ---------------- بلوتوث
  Future<void> _bluetooth() async {
    if (scanning) {
      await FlutterBluePlus.stopScan();
      setState(() => scanning = false);
      return;
    }
    await [Permission.bluetoothScan, Permission.bluetoothConnect, Permission.locationWhenInUse].request();
    if (await FlutterBluePlus.adapterState.first != BluetoothAdapterState.on) {
      if (mounted) toast(context, 'شغّل البلوتوث في جوالك');
      return;
    }
    setState(() => scanning = true);
    scanSub?.cancel();
    scanSub = FlutterBluePlus.scanResults.listen((results) {
      for (final r in results) {
        final data = r.advertisementData.manufacturerData[Config.bleManufacturerId];
        if (data == null) continue;
        final ll = Beacon.decode(data, carId);
        if (ll == null) continue;
        final now = DateTime.now().millisecondsSinceEpoch;
        car = Pt(ll.$1, ll.$2, now, spd: car?.spd ?? 0);
        up = now;
        source = 'bt';
        _draw();
        if (mounted) toast(context, '📶 لقينا سيارتك! قوة الإشارة ${r.rssi} — كل ما زادت قربت');
      }
    });
    await FlutterBluePlus.startScan(timeout: const Duration(seconds: 30));
    if (mounted) setState(() => scanning = false);
  }

  Future<void> _longPress(LatLng ll) async {
    await layers.setPicked(ll.latitude, ll.longitude);
    if (!mounted) return;
    await showPlaceSheet(context, ll.latitude, ll.longitude,
        onNavigate: () => _startNav(ll.latitude, ll.longitude, 'الوجهة'),
        onSave: (name) async {
      pins.add({'name': name, 'lat': ll.latitude, 'lng': ll.longitude, 't': DateTime.now().millisecondsSinceEpoch});
      await prefs.setString('pins', jsonEncode(pins));
      cfg.setOverlay('pins', true);
      await layers.setPins(pins);
    });
    await layers.setPicked(null, null);
  }

  Future<(double, double)?> _origin() async {
    try {
      final p = await Geolocator.getCurrentPosition(timeLimit: const Duration(seconds: 10));
      return (p.latitude, p.longitude);
    } catch (_) {
      final t = layers.c?.cameraPosition?.target;
      return t == null ? null : (t.latitude, t.longitude);
    }
  }

  Future<void> _startNav(double lat, double lng, String name) async {
    Position? p;
    try {
      p = await Geolocator.getCurrentPosition(timeLimit: const Duration(seconds: 10));
    } catch (_) {}
    if (p == null) {
      if (mounted) toast(context, 'ما قدرنا نحدد موقعك — فعّل الـ GPS وأعطِ التطبيق إذن الموقع');
      return;
    }
    final ok = await nav.start(p.latitude, p.longitude, Place(name, '', lat, lng));
    if (!mounted) return;
    if (!ok) {
      toast(context, nav.error ?? 'تعذّر بدء الملاحة', long: true);
      return;
    }
    navSub?.cancel();
    navSub = Geolocator.getPositionStream(
            locationSettings: const LocationSettings(accuracy: LocationAccuracy.high, distanceFilter: 10))
        .listen((q) => nav.update(q.latitude, q.longitude));
  }

  void _stopNav() {
    navSub?.cancel();
    nav.stop();
  }

  Future<void> _goPlace(Place p) async {
    await layers.goTo(p.lat, p.lng, zoom: 16);
    await layers.setPicked(p.lat, p.lng);
    if (!mounted) return;
    await showPlaceSheet(context, p.lat, p.lng,
        title: p.name,
        onNavigate: () => _startNav(p.lat, p.lng, p.name),
        onSave: (name) async {
          pins.add({'name': name, 'lat': p.lat, 'lng': p.lng, 't': DateTime.now().millisecondsSinceEpoch});
          await prefs.setString('pins', jsonEncode(pins));
          cfg.setOverlay('pins', true);
          await layers.setPins(pins);
        });
    await layers.setPicked(null, null);
  }

  void _search() => showSearchSheet(context, origin: _origin, onPick: _goPlace);

  Future<void> _goToCar() async {
    if (car == null) return;
    await launchUrl(Uri.parse('https://www.google.com/maps/dir/?api=1&destination=${car!.lat},${car!.lng}'),
        mode: LaunchMode.externalApplication);
  }

  String _ago() {
    if (car == null) return '—';
    final s = (DateTime.now().millisecondsSinceEpoch - car!.t) ~/ 1000;
    if (s < 60) return 'الحين';
    if (s < 3600) return 'قبل ${s ~/ 60} د';
    if (s < 172800) return 'قبل ${s ~/ 3600} ساعة';
    return 'قبل ${s ~/ 86400} يوم';
  }

  String _state() {
    if (car == null) return 'ينتظر أول موقع…';
    final fresh = DateTime.now().millisecondsSinceEpoch - up < 3 * 60 * 1000;
    if (source == 'bt') return 'قريبة منك (بلوتوث)';
    if (fresh && car!.spd > 3) return 'تمشي • ${car!.spd} كم/س';
    if (fresh) return 'واقفة';
    return 'الشاشة مطفية • آخر موقع';
  }

  void _mapSheet() => openSheet(
        context,
        'الخرائط والطبقات',
        LayersSheet(
          cfg: cfg,
          overlays: const ['trail', 'pins', 'names', 'tracks'],
          onOffline: () {
            final c = layers.c;
            if (c == null) return;
            if (!cfg.offlineOk) {
              toast(context, 'تنزيل الخرائط بدون نت يكون من الثيمات (مو الستلايت)');
              return;
            }
            Navigator.pop(context);
            downloadOfflineArea(context, c, cfg.offlineUrl);
          },
          onKeys: () {
            Navigator.pop(context);
            Navigator.push(context, MaterialPageRoute(builder: (_) => const SettingsScreen()));
          },
        ),
      );

  @override
  Widget build(BuildContext context) {
    if (!ready) return const Scaffold(backgroundColor: kBg, body: Center(child: CircularProgressIndicator()));
    final pad = MediaQuery.of(context).padding;
    if (cloud == null) {
      return Scaffold(
        backgroundColor: kBg,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(28),
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.qr_code_scanner, size: 90, color: kAccent),
              const SizedBox(height: 16),
              const Text('اربط جوالك بالسيارة',
                  style: TextStyle(color: Colors.white, fontSize: 24, fontWeight: FontWeight.bold)),
              const SizedBox(height: 10),
              const Text('افتح «سيارتي» على شاشة السيارة ← المزيد ← ربط الجوال، وبعدين امسح الرمز من هنا',
                  textAlign: TextAlign.center, style: TextStyle(color: Color(0xFF94A3B8), fontSize: 16)),
              const SizedBox(height: 24),
              FilledButton.icon(onPressed: _scanPair, icon: const Icon(Icons.camera_alt), label: const Text('امسح الرمز')),
            ]),
          ),
        ),
      );
    }

    return Scaffold(
      body: Stack(children: [
        SayMap(
          cfg: cfg,
          layers: layers,
          myLocation: true,
          onStyleReady: _redraw,
          onIdle: _onIdle,
          onLongPress: _longPress,
        ),
        Positioned(top: pad.top + 10, left: 10, child: CompassButton(layers: layers)),
        Positioned(
          top: pad.top + 10,
          left: 88,
          right: 10,
          child: (nav.active || nav.loading)
              ? NavBanner(nav: nav, onStop: _stopNav)
              : GlassCard(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
              Text(carName, style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
              StatusLine('🚗', _state()),
              StatusLine('🕒', 'آخر تحديث: ${_ago()}'),
              if (alarm)
                Container(
                  margin: const EdgeInsets.only(top: 8),
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(color: Colors.red, borderRadius: BorderRadius.circular(12)),
                  child: const Text('⚠️ السيارة تحركت من مكانها!', style: TextStyle(fontWeight: FontWeight.bold)),
                ),
            ]),
          ),
        ),
        Positioned(
          right: 10,
          top: 0,
          bottom: 0,
          child: Center(
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              ZoomButtons(layers: layers),
              const SizedBox(height: 22),
              SideBtn(icon: Icons.search, tip: 'بحث', onTap: _search),
              const SizedBox(height: 10),
              SideBtn(
                  icon: Icons.directions_car,
                  tip: 'وين سيارتي',
                  onTap: () {
                    if (car != null) layers.goTo(car!.lat, car!.lng, zoom: 17);
                  }),
              const SizedBox(height: 10),
              SideBtn(icon: Icons.layers, tip: 'الخرائط والطبقات', onTap: _mapSheet),
            ]),
          ),
        ),
        Positioned(
          left: 12,
          right: 12,
          bottom: pad.bottom + 46,
          child: Center(
            child: SayNavBar(items: [
              NavItem(Icons.directions_walk, 'ودّني لها', _goToCar),
              NavItem(scanning ? Icons.bluetooth_searching : Icons.bluetooth, scanning ? 'يدوّر…' : 'بلوتوث', _bluetooth),
              NavItem(guard == null ? Icons.shield_outlined : Icons.shield, guard == null ? 'تنبيه الحركة' : 'التنبيه شغال', () {
                setState(() {
                  guard = guard == null ? car : null;
                  alarm = false;
                });
              }),
              NavItem(Icons.layers, 'الخرائط', _mapSheet),
            ]),
          ),
        ),
      ]),
    );
  }
}
