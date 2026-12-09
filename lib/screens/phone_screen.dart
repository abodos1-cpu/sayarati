import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_blue_plus/flutter_blue_plus.dart';
import 'package:maplibre_gl/maplibre_gl.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:url_launcher/url_launcher.dart';

import '../config.dart';
import '../services/beacon.dart';
import '../services/cloud.dart';
import '../services/store.dart';
import '../widgets/map_layers.dart';
import '../widgets/ui.dart';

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
  String style = MapThemes.defaultUrl;

  Pt? car;
  int up = 0;
  String source = 'net';
  bool first = true;
  Pt? guard;
  bool alarm = false;
  bool scanning = false;
  Timer? poll;
  StreamSubscription? scanSub;

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    prefs = await SharedPreferences.getInstance();
    style = prefs.getString('style') ?? style;
    final pair = prefs.getString('pair');
    if (pair != null) _applyPair(jsonDecode(pair) as Map);
    setState(() => ready = true);
    await Permission.locationWhenInUse.request();
  }

  void _applyPair(Map p) {
    carId = p['id'] as String;
    carName = (p['n'] as String?) ?? 'سيارتي';
    cloud = Cloud((p['db'] as String?) ?? Config.firebaseUrl, carId);
    poll?.cancel();
    poll = Timer.periodic(const Duration(seconds: 5), (_) => _pollLast());
    _pollLast();
  }

  @override
  void dispose() {
    poll?.cancel();
    scanSub?.cancel();
    super.dispose();
  }

  Future<void> _pollLast() async {
    final d = await cloud?.getLast();
    if (d == null || d['lat'] == null) return;
    final p = Pt.fromJson(d);
    // لا نغطي على قراءة بلوتوث أحدث
    if (car != null && source == 'bt' && car!.t > p.t) return;
    car = p;
    up = (d['up'] as num?)?.toInt() ?? p.t;
    source = 'net';
    _draw();
  }

  Future<void> _loadTrail() async {
    final t = await cloud?.getTrail(const Duration(hours: 24)) ?? [];
    await layers.setTrail(t, color: '#3B82F6');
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

  // ---------------- بلوتوث: موقع السيارة وهي قريبة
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

  Future<void> _goToCar() async {
    if (car == null) return;
    final u = Uri.parse('https://www.google.com/maps/dir/?api=1&destination=${car!.lat},${car!.lng}');
    await launchUrl(u, mode: LaunchMode.externalApplication);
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

  @override
  Widget build(BuildContext context) {
    if (!ready) return const Scaffold(backgroundColor: kBg, body: Center(child: CircularProgressIndicator()));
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
              const Text('افتح «سيارتي» على شاشة السيارة واضغط أيقونة الرمز، بعدين امسحه من هنا',
                  textAlign: TextAlign.center, style: TextStyle(color: Color(0xFF94A3B8), fontSize: 16)),
              const SizedBox(height: 24),
              FilledButton.icon(
                  onPressed: _scanPair, icon: const Icon(Icons.camera_alt), label: const Text('امسح الرمز')),
            ]),
          ),
        ),
      );
    }

    return Scaffold(
      body: Stack(children: [
        MapLibreMap(
          styleString: style,
          initialCameraPosition: const CameraPosition(target: LatLng(24.7136, 46.6753), zoom: 11),
          onMapCreated: layers.attach,
          onStyleLoadedCallback: () async {
            await _loadTrail();
            _draw();
          },
          myLocationEnabled: true,
          compassEnabled: true,
        ),
        Positioned(
          top: MediaQuery.of(context).padding.top + 12,
          left: 12,
          right: 12,
          child: GlassCard(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                Expanded(
                    child: Text(carName, style: const TextStyle(fontSize: 22, fontWeight: FontWeight.bold))),
                ThemeButton(
                    current: style,
                    onPick: (s) {
                      setState(() => style = s);
                      prefs.setString('style', s);
                    }),
              ]),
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
          bottom: MediaQuery.of(context).padding.bottom + 16,
          left: 12,
          right: 12,
          child: Wrap(alignment: WrapAlignment.center, spacing: 10, runSpacing: 10, children: [
            BigButton(icon: Icons.directions_walk, label: 'ودّني لها', color: const Color(0xFF16A34A), active: true, onTap: _goToCar),
            BigButton(
                icon: Icons.center_focus_strong,
                label: 'وين هي؟',
                onTap: () {
                  if (car != null) layers.goTo(car!.lat, car!.lng, zoom: 17);
                }),
            BigButton(icon: Icons.bluetooth_searching, label: scanning ? 'يدوّر…' : 'بلوتوث', active: scanning, onTap: _bluetooth),
            BigButton(
              icon: Icons.shield,
              label: guard == null ? 'تنبيه الحركة' : 'التنبيه شغال',
              active: guard != null,
              color: Colors.red,
              onTap: () => setState(() {
                guard = guard == null ? car : null;
                alarm = false;
              }),
            ),
          ]),
        ),
      ]),
    );
  }
}
