import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter_background_service/flutter_background_service.dart';
import 'package:maplibre_gl/maplibre_gl.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../config.dart';
import '../services/car_service.dart';
import '../services/store.dart';
import '../services/towers.dart';
import '../widgets/gnss_sheet.dart';
import '../widgets/map_layers.dart';
import '../widgets/ui.dart';

/// شاشة جهاز السيارة (وتشتغل كذلك على جوال أندرويد في وضع «جهاز تتبع»)
class CarScreen extends StatefulWidget {
  const CarScreen({super.key});
  @override
  State<CarScreen> createState() => _CarScreenState();
}

class _CarScreenState extends State<CarScreen> {
  final layers = MapLayers();
  String style = MapThemes.defaultUrl;
  Map<String, dynamic> status = {};
  Pt? me;
  bool follow = true;
  bool showTowers = false;
  bool backMode = false;
  Pt? tripStart;
  List<Pt> trail = [];
  List<Map<String, dynamic>> pins = [];
  StreamSubscription? sub;
  Timer? trailTimer;
  late SharedPreferences prefs;

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    prefs = await SharedPreferences.getInstance();
    style = prefs.getString('style') ?? style;
    pins = (jsonDecode(prefs.getString('pins') ?? '[]') as List).cast<Map<String, dynamic>>();
    await CarService.start();
    sub = FlutterBackgroundService().on('status').listen((e) {
      if (e == null) return;
      final pos = e['pos'];
      setState(() {
        status = e;
        if (pos is Map) me = Pt.fromJson(pos);
      });
      if (me != null) {
        layers.setCar(me!.lat, me!.lng, '#2563EB');
        if (follow) layers.goTo(me!.lat, me!.lng, zoom: 16);
      }
    });
    trailTimer = Timer.periodic(const Duration(seconds: 10), (_) => _loadTrail());
    if (mounted) setState(() {});
  }

  @override
  void dispose() {
    sub?.cancel();
    trailTimer?.cancel();
    super.dispose();
  }

  Future<void> _loadTrail() async {
    final startT = prefs.getInt('trip_start') ??
        DateTime.now().subtract(const Duration(hours: 12)).millisecondsSinceEpoch;
    final all = await FileStore.readAll(CarService.trailFile);
    trail = [for (final r in all) Pt.fromJson(r)].where((p) => p.t >= startT).toList();
    tripStart = trail.isEmpty ? null : trail.first;
    await layers.setTrail(trail);
    if (backMode) await layers.setStart(tripStart);
    if (mounted) setState(() {});
  }

  Future<void> _redrawAll() async {
    await _loadTrail();
    await layers.setPins(pins);
    if (me != null) await layers.setCar(me!.lat, me!.lng, '#2563EB');
    if (showTowers) await _drawTowers();
  }

  Future<void> _drawTowers() async {
    final m = layers.c;
    if (m == null) return;
    final center = m.cameraPosition?.target ?? (me != null ? LatLng(me!.lat, me!.lng) : null);
    if (center == null) return;
    if (!await Towers.downloaded()) {
      if (!mounted) return;
      final ok = await confirm(context, 'تنزيل أبراج الاتصالات',
          'أول مرة نحتاج ننزّل مواقع أبراج السعودية (يحتاج نت مرة وحدة). نبدأ؟');
      if (!ok) return;
      if (mounted) toast(context, 'جاري التنزيل…');
      final r = await Towers.download();
      if (mounted) toast(context, r);
    }
    await layers.setTowers(await Towers.around(center.latitude, center.longitude, 25));
  }

  Future<void> _nearestTower() async {
    if (me == null) return toast(context, 'ننتظر إشارة الـ GPS');
    if (!await Towers.downloaded()) {
      setState(() => showTowers = true);
      return _drawTowers();
    }
    final t = await Towers.nearest(me!.lat, me!.lng);
    if (!mounted) return;
    if (t == null) return toast(context, 'ما فيه أبراج معروفة قريبة');
    final d = meters(me!.lat, me!.lng, t.lat, t.lng);
    final b = bearing(me!.lat, me!.lng, t.lat, t.lng);
    follow = false;
    setState(() => showTowers = true);
    await _drawTowers();
    await layers.goTo(t.lat, t.lng, zoom: 13);
    if (!mounted) return;
    toast(context,
        '📡 أقرب برج: ${t.operator} ${t.gen} — ${fmtDist(d)} باتجاه ${dirName(b)} (الموقع تقديري)',
        long: true);
  }

  Future<void> _pin() async {
    if (me == null) return toast(context, 'ننتظر إشارة الـ GPS');
    final name = await ask(context, 'ثبّت الموقع', 'اسم المكان (مخيم، روضة، بئر…)');
    if (name == null || name.trim().isEmpty) return;
    pins.add({'name': name.trim(), 'lat': me!.lat, 'lng': me!.lng, 't': DateTime.now().millisecondsSinceEpoch});
    await prefs.setString('pins', jsonEncode(pins));
    await layers.setPins(pins);
    if (mounted) toast(context, 'انحفظ «${name.trim()}» ✅');
  }

  Future<void> _newTrip() async {
    final ok = await confirm(context, 'بداية طلعة جديدة', 'نبدأ تسجيل مسار جديد من هنا؟ (المسار القديم يبقى محفوظ)');
    if (!ok) return;
    await prefs.setInt('trip_start', DateTime.now().millisecondsSinceEpoch);
    await _loadTrail();
  }

  void _showPairing() {
    final data = jsonEncode({
      'db': prefs.getString('db') ?? Config.firebaseUrl,
      'id': prefs.getString('car_id'),
      'n': prefs.getString('car_name') ?? 'سيارتي',
    });
    showDialog(
      context: context,
      builder: (_) => AlertDialog(
        title: const Text('ربط جوالك'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          const Text('افتح «سيارتي» في جوالك واختر «جوالي» ثم امسح الرمز'),
          const SizedBox(height: 12),
          Container(
            color: Colors.white,
            padding: const EdgeInsets.all(8),
            child: QrImageView(data: data, size: 260),
          ),
          const SizedBox(height: 8),
          const Text('⚠️ لا تشارك هذا الرمز إلا مع اللي تثق فيهم', style: TextStyle(fontSize: 12)),
        ]),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final big = MediaQuery.of(context).size.shortestSide >= 500; // شاشة سيارة/تابلت
    Pt? back = backMode ? tripStart : null;
    return Scaffold(
      body: Stack(children: [
        MapLibreMap(
          styleString: style,
          initialCameraPosition: const CameraPosition(target: LatLng(24.7136, 46.6753), zoom: 11),
          onMapCreated: layers.attach,
          onStyleLoadedCallback: _redrawAll,
          onCameraIdle: () {
            if (showTowers) _drawTowers();
          },
          onMapClick: (_, __) => setState(() => follow = false),
          compassEnabled: true,
          attributionButtonPosition: AttributionButtonPosition.bottomLeft,
        ),

        // ---------- بطاقة الحالة
        Positioned(
          top: MediaQuery.of(context).padding.top + 12,
          right: 12,
          left: big ? null : 12,
          child: GlassCard(
            width: big ? 380 : null,
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                const Expanded(
                    child: Text('سيارتي', style: TextStyle(fontSize: 22, fontWeight: FontWeight.bold))),
                ThemeButton(
                    current: style,
                    onPick: (s) {
                      setState(() => style = s);
                      prefs.setString('style', s);
                    }),
                IconButton(onPressed: _showPairing, icon: const Icon(Icons.qr_code_2, color: Colors.white)),
              ]),
              StatusLine('🛰️', status['gps'] ?? 'ينتظر إشارة القمر الصناعي…'),
              StatusLine('🌐', 'النت: ${status['net'] ?? '—'}'),
              StatusLine('📶', 'بلوتوث: ${status['bt'] ?? '—'}'),
              if (me != null) StatusLine('🚗', 'السرعة: ${me!.spd} كم/س'),
              if (back != null && me != null) ...[
                const Divider(color: Colors.white24),
                BackGuide(from: me!, to: back),
              ],
            ]),
          ),
        ),

        // ---------- الأزرار
        Positioned(
          bottom: MediaQuery.of(context).padding.bottom + 16,
          left: 12,
          right: 12,
          child: Wrap(
            alignment: WrapAlignment.center,
            spacing: 10,
            runSpacing: 10,
            children: [
              BigButton(
                icon: Icons.my_location,
                label: 'موقعي',
                active: follow,
                onTap: () {
                  setState(() => follow = true);
                  if (me != null) layers.goTo(me!.lat, me!.lng, zoom: 16);
                },
              ),
              BigButton(
                icon: Icons.u_turn_left,
                label: 'رجّعني',
                active: backMode,
                color: const Color(0xFF16A34A),
                onTap: () async {
                  setState(() => backMode = !backMode);
                  await layers.setStart(backMode ? tripStart : null);
                  if (backMode && tripStart == null && mounted) {
                    toast(context, 'ما فيه مسار مسجل للحين — امشِ شوي وبيتسجل تلقائياً');
                  }
                },
              ),
              BigButton(icon: Icons.add_location_alt, label: 'ثبّت كشتة', onTap: _pin),
              BigButton(
                icon: Icons.cell_tower,
                label: 'الأبراج',
                active: showTowers,
                onTap: () async {
                  setState(() => showTowers = !showTowers);
                  if (showTowers) {
                    await _drawTowers();
                  } else {
                    await layers.setTowers([]);
                  }
                },
              ),
              BigButton(icon: Icons.near_me, label: 'أقرب برج', onTap: _nearestTower),
              BigButton(
                icon: Icons.download_for_offline,
                label: 'خريطة بدون نت',
                onTap: () {
                  final c = layers.c;
                  if (c != null) downloadOfflineArea(context, c, style);
                },
              ),
              BigButton(icon: Icons.satellite_alt, label: 'الأقمار', onTap: () => GnssSheet.show(context, me?.acc)),
              BigButton(icon: Icons.flag, label: 'طلعة جديدة', onTap: _newTrip),
            ],
          ),
        ),
      ]),
    );
  }
}

/// دليل الرجوع: المسافة والاتجاه لنقطة البداية
class BackGuide extends StatelessWidget {
  final Pt from, to;
  const BackGuide({super.key, required this.from, required this.to});
  @override
  Widget build(BuildContext context) {
    final d = meters(from.lat, from.lng, to.lat, to.lng);
    final b = bearing(from.lat, from.lng, to.lat, to.lng);
    return Row(children: [
      Transform.rotate(
        angle: b * pi / 180,
        child: const Icon(Icons.navigation, color: Color(0xFF22C55E), size: 40),
      ),
      const SizedBox(width: 12),
      Expanded(
        child: Text('نقطة البداية: ${fmtDist(d)}\nباتجاه ${dirName(b)} — اتبع الخط البرتقالي',
            style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
      ),
    ]);
  }
}
