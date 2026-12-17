import 'dart:async';
import 'dart:convert';
import 'dart:math' show Point;

import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';
import 'package:maplibre_gl/maplibre_gl.dart' show LatLng;
import 'package:flutter_blue_plus/flutter_blue_plus.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:url_launcher/url_launcher.dart';

import '../config.dart';
import '../services/awake.dart';
import '../services/beacon.dart';
import '../services/cloud.dart';
import '../services/follow.dart';
import '../services/gps_prefs.dart';
import '../services/identify.dart';
import '../services/keys.dart';
import '../services/map_config.dart';
import '../services/pin_icon.dart';
import '../services/pin_sync.dart';
import '../services/store.dart';
import '../services/tabs_prefs.dart';
import '../services/towers.dart';
import '../widgets/gnss_sheet.dart';
import '../widgets/gps_source.dart';
import '../widgets/identify_bubble.dart';
import '../widgets/layers_sheet.dart';
import '../widgets/look_sheet.dart';
import '../widgets/map_controls.dart';
import '../widgets/map_layers.dart';
import '../services/routing.dart';
import '../widgets/nav.dart';
import '../widgets/place_sheet.dart';
import '../widgets/search_sheet.dart';
import '../widgets/ui.dart';
import '../widgets/update_flow.dart';
import '../services/updater.dart';
import 'settings_screen.dart';

/// شاشة الجوال: وين سيارتي؟ (نفس مزايا شاشة السيارة + ودّني لها وبلوتوث وتنبيه الحركة)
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
  late final FollowCtl fol = FollowCtl(layers);
  final idc = IdentifyCtl();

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
  bool _towerAsked = false;
  int _tick = 0;
  List<Map<String, dynamic>> pins = [];

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    prefs = await SharedPreferences.getInstance();
    await cfg.load();
    await TabsPrefs.load(phone: true);
    await fol.load();
    await GpsPrefs.load(defaultRaw: false);
    await Awake.load();
    pins = PinStore.load(prefs);
    _ovKey = _key();
    cfg.addListener(_onCfg);
    fol.addListener(() {
      if (mounted) setState(() {});
    });
    nav.addListener(() {
      fol.navActive = nav.active;
      Awake.nav(nav.active || nav.loading); // الشاشة ما تنطفي أثناء الملاحة
      if (mounted) setState(() {});
    });
    await LookSync.start(prefs, () => cloud);
    final pair = prefs.getString('pair');
    if (pair != null) _applyPair(jsonDecode(pair) as Map);
    setState(() => ready = true);
    await Permission.locationWhenInUse.request();
    Updater.check().then((u) {
      if (u != null && mounted) toast(context, '🔔 فيه نسخة جديدة (${u.name}) — المزيد ← تحديث التطبيق', long: true);
    }).catchError((_) {});
  }

  String _key() => (cfg.overlays.toList()..sort()).join(',');

  void _onCfg() {
    final k = _key();
    if (k == _ovKey) return;
    final wasTowers = _ovKey.split(',').contains('towers');
    _ovKey = k;
    if (cfg.has('towers') && !wasTowers) {
      _ensureTowers().then((_) => _redraw());
    } else {
      _redraw();
    }
  }

  void _applyPair(Map p) {
    carId = p['id'] as String;
    carName = (p['n'] as String?) ?? 'سيارتي';
    cloud = Cloud((p['db'] as String?) ?? Keys.firebaseUrl, carId);
    poll?.cancel();
    poll = Timer.periodic(const Duration(seconds: 5), (_) {
      _pollLast();
      if (++_tick % 4 == 0) _syncAll(); // كل 20 ثانية: كشتات + مظهر
    });
    _pollLast();
    _syncAll();
  }

  @override
  void dispose() {
    poll?.cancel();
    idleTimer?.cancel();
    scanSub?.cancel();
    navSub?.cancel();
    idc.dispose();
    fol.dispose();
    Awake.nav(false);
    cfg.removeListener(_onCfg);
    super.dispose();
  }

  // ---------------- المزامنة مع شاشة السيارة
  Future<void> _syncAll() async {
    final c = cloud;
    if (c == null) return;
    final changed = await PinStore.sync(prefs, pins, c);
    final look = await LookSync.pull();
    if (changed && layers.c != null) await layers.setPins(cfg.has('pins') ? pins : []);
    if ((changed || look) && mounted) setState(() {});
  }

  Future<void> _commitPins({bool showLayer = true}) async {
    await PinStore.save(prefs, pins);
    if (showLayer) cfg.setOverlay('pins', true);
    await layers.setPins(pins);
    if (mounted) setState(() {});
    _syncAll();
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
    if (cfg.has('towers')) {
      await refreshTowers(layers);
    } else {
      await layers.setTowers([]);
    }
    if (cfg.has('names')) {
      await refreshNames(layers, fetch: false);
    } else {
      await layers.setNames([]);
    }
    if (cfg.has('nolabels')) {
      await layers.setMajor([]);
    } else {
      await refreshMajor(layers);
    }
    _draw();
  }

  void _onIdle() {
    idleTimer?.cancel();
    idleTimer = Timer(const Duration(milliseconds: 800), () async {
      if (!mounted) return;
      if (cfg.has('towers')) await refreshTowers(layers);
      if (!cfg.has('nolabels')) await refreshMajor(layers, fetch: true);
      if (!cfg.has('names')) return;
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

  // ---------------- موقعي
  Future<Position?> _myPos() async {
    try {
      return await Geolocator.getCurrentPosition(timeLimit: const Duration(seconds: 10));
    } catch (_) {
      if (mounted) toast(context, 'ما قدرنا نحدد موقعك — فعّل الـ GPS وأعطِ التطبيق إذن الموقع');
      return null;
    }
  }

  Future<void> _locate() async {
    final p = await _myPos();
    if (p != null) await layers.goTo(p.latitude, p.longitude, zoom: 16);
  }

  // ---------------- الأبراج
  Future<void> _ensureTowers() async {
    if (await Towers.downloaded()) return;
    if (!mounted) return;
    if (!Keys.isSet(Keys.openCellId)) {
      cfg.setOverlay('towers', false);
      final go = await confirm(context, 'مفتاح الأبراج ناقص',
          'عشان تظهر أبراج الاتصالات نحتاج مفتاح OpenCelliD المجاني. تبي تضيفه الحين؟');
      if (go && mounted) _openSettings();
      return;
    }
    if (_towerAsked) return;
    _towerAsked = true;
    final ok = await confirm(context, 'تنزيل أبراج الاتصالات',
        'أول مرة نحتاج ننزّل مواقع أبراج السعودية (يحتاج نت مرة وحدة). نبدأ؟');
    if (!ok) {
      cfg.setOverlay('towers', false);
      _towerAsked = false;
      return;
    }
    if (mounted) toast(context, 'جاري تنزيل الأبراج… ممكن ياخذ دقيقة');
    final r = await Towers.download();
    if (mounted) toast(context, r);
    if (!await Towers.downloaded()) cfg.setOverlay('towers', false);
    _towerAsked = false;
  }

  Future<void> _nearestTower() async {
    if (!await Towers.downloaded()) {
      cfg.setOverlay('towers', true);
      return;
    }
    final p = await _myPos();
    if (p == null) return;
    final t = await Towers.nearest(p.latitude, p.longitude);
    if (!mounted) return;
    if (t == null) return toast(context, 'ما فيه أبراج معروفة قريبة');
    final d = meters(p.latitude, p.longitude, t.lat, t.lng);
    final b = bearing(p.latitude, p.longitude, t.lat, t.lng);
    cfg.setOverlay('towers', true);
    await layers.goTo(t.lat, t.lng, zoom: 13);
    if (!mounted) return;
    toast(context, '📡 أقرب برج: ${t.operator} ${t.gen} — ${fmtDist(d)} باتجاه ${dirName(b)} (الموقع تقديري)', long: true);
  }

  // ---------------- الكشتات
  Future<void> _pinHere() async {
    final p = await _myPos();
    if (p == null || !mounted) return;
    final name = await ask(context, 'ثبّت الموقع', 'اسم المكان (مخيم، روضة، بئر…)');
    if (name == null || name.trim().isEmpty || !mounted) return;
    final icon = await PinIcon.pick(context);
    pins.add(PinStore.make(name.trim(), p.latitude, p.longitude, icon));
    await _commitPins();
    if (mounted) toast(context, 'انحفظ «${name.trim()}» ✅');
  }

  Future<void> _longPress(LatLng ll) async {
    await layers.setPicked(ll.latitude, ll.longitude);
    if (!mounted) return;
    await showPlaceSheet(context, ll.latitude, ll.longitude,
        onNavigate: () => _startNav(ll.latitude, ll.longitude, 'الوجهة'),
        onSave: (name) async {
      final icon = mounted ? await PinIcon.pick(context) : 'pin';
      pins.add(PinStore.make(name, ll.latitude, ll.longitude, icon));
      await _commitPins();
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
    final p = await _myPos();
    if (p == null) return;
    final ok = await nav.start(p.latitude, p.longitude, Place(name, '', lat, lng));
    if (!mounted) return;
    if (!ok) {
      toast(context, nav.error ?? 'تعذّر بدء الملاحة', long: true);
      return;
    }
    navSub?.cancel();
    fol.navActive = true;
    fol.engage();
    navSub = Geolocator.getPositionStream(locationSettings: GpsPrefs.settings(distance: 2, seconds: 1)).listen((q) {
      final kmh = (q.speed * 3.6).round().clamp(0, 300);
      nav.update(q.latitude, q.longitude, acc: q.accuracy.round());
      fol.update(q.latitude, q.longitude,
          heading: (kmh >= 3 && q.heading.isFinite && q.heading >= 0) ? q.heading : null,
          speed: kmh,
          toNext: nav.toNext);
    }, onError: (_) {});
  }

  void _stopNav() {
    navSub?.cancel();
    nav.stop();
  }

  // ---------------- الضغط الذكي + المتابعة
  void _followTap() {
    if (!fol.following) {
      fol.engage();
      toast(context, '✅ ${fol.label}');
      return;
    }
    fol.cycle();
    toast(context, fol.following ? '✅ ${fol.label}' : '⏸️ بدون متابعة — الخريطة حرّة');
  }

  Future<void> _mapTap(Offset at, LatLng ll, Point<double> pt) async {
    final c = layers.c;
    if (c == null) return;
    final zoom = c.cameraPosition?.zoom ?? 14.0;
    layers.setPicked(ll.latitude, ll.longitude);
    idc.tap(at, ll.latitude, ll.longitude, zoom,
        mc: c,
        pt: pt,
        pins: cfg.has('pins') ? pins : const [],
        towers: cfg.has('towers'),
        carLat: car?.lat,
        carLng: car?.lng,
        following: fol.following,
        onHide: () {
          if (!idc.visible) layers.setPicked(null, null);
        });
  }

  Future<void> _identifyDetails() async {
    final lat = idc.lat, lng = idc.lng;
    if (lat == null || lng == null) return;
    final hits = List<Hit>.of(idc.hits);
    final top = hits.isEmpty ? null : hits.first;
    final tlat = top?.lat ?? lat, tlng = top?.lng ?? lng;
    final details = hits.isEmpty
        ? 'ما لقيت شي مسجّل في الخريطة هنا (ممكن المكان ما انرسم في OpenStreetMap).'
        : hits.take(8).map((h) => '• ${h.title}${h.sub == null ? '' : ' — ${h.sub}'}').join('\n');
    idc.clear();
    await showPlaceSheet(context, tlat, tlng,
        title: top?.title ?? 'المكان المحدد',
        details: details,
        onNavigate: () => _startNav(tlat, tlng, top?.title ?? 'الوجهة'),
        onSave: (name) async {
      final icon = mounted ? await PinIcon.pick(context) : 'pin';
      pins.add(PinStore.make(name, tlat, tlng, icon));
      await _commitPins();
    });
    await layers.setPicked(null, null);
  }

  Future<void> _goPlace(Place p) async {
    await layers.goTo(p.lat, p.lng, zoom: 16);
    await layers.setPicked(p.lat, p.lng);
    if (!mounted) return;
    await showPlaceSheet(context, p.lat, p.lng,
        title: p.name,
        onNavigate: () => _startNav(p.lat, p.lng, p.name),
        onSave: (name) async {
          final icon = mounted ? await PinIcon.pick(context) : 'pin';
          pins.add(PinStore.make(name, p.lat, p.lng, icon));
          await _commitPins();
        });
    await layers.setPicked(null, null);
  }

  void _search() => showSearchSheet(context, origin: _origin, onPick: _goPlace);

  void _pinsList() {
    showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('كشتاتي'),
          content: SizedBox(
            width: 380,
            child: pins.isEmpty
                ? const Text('ما ثبّتت أي مكان للحين. اضغط «ثبّت كشتة» وأنت في المكان، أو اضغط ضغطة طويلة على الخريطة.')
                : ListView(shrinkWrap: true, children: [
                    for (var i = 0; i < pins.length; i++)
                      ListTile(
                        title: Text('${pins[i]['name']}'),
                        leading: PinIcon.preview(pins[i]['icon'] as String?, size: 36),
                        onTap: () {
                          Navigator.pop(ctx);
                          layers.goTo((pins[i]['lat'] as num).toDouble(), (pins[i]['lng'] as num).toDouble(), zoom: 16);
                        },
                        trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                          IconButton(
                            tooltip: 'غيّر الشكل',
                            icon: const Icon(Icons.edit_outlined),
                            onPressed: () async {
                              final icon = await PinIcon.pick(ctx, current: pins[i]['icon'] as String?);
                              pins[i]['icon'] = icon;
                              PinStore.touch(pins[i]);
                              await _commitPins(showLayer: false);
                              setS(() {});
                            },
                          ),
                          IconButton(
                            icon: const Icon(Icons.delete_outline),
                            onPressed: () async {
                              await PinStore.removeAt(prefs, pins, i);
                              await _commitPins(showLayer: false);
                              setS(() {});
                            },
                          ),
                        ]),
                      ),
                  ]),
          ),
          actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('إغلاق'))],
        ),
      ),
    );
  }

  Future<void> _goToCar() async {
    if (car == null) return;
    await launchUrl(Uri.parse('https://www.google.com/maps/dir/?api=1&destination=${car!.lat},${car!.lng}'),
        mode: LaunchMode.externalApplication);
  }

  void _findCar() {
    if (car != null) layers.goTo(car!.lat, car!.lng, zoom: 17);
  }

  void _toggleGuard() {
    setState(() {
      guard = guard == null ? car : null;
      alarm = false;
    });
  }

  void _openSettings() async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => const SettingsScreen()));
    if (mounted) setState(() {});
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

  // ---------------- النوافذ
  void _mapSheet() => openSheet(
        context,
        'الخرائط والطبقات',
        LayersSheet(
          cfg: cfg,
          overlays: const ['trail', 'pins', 'names', 'towers', 'tracks'],
          onOffline: () {
            final c = layers.c;
            if (c == null) return;
            if (!cfg.offlineOk) {
              toast(context, 'تنزيل الخرائط بدون نت يكون من الثيمات (مو الستلايت). اختر ثيم ثم نزّل');
              return;
            }
            Navigator.pop(context);
            downloadOfflineArea(context, c, cfg.offlineUrl);
          },
          onKeys: () {
            Navigator.pop(context);
            _openSettings();
          },
        ),
      );

  void _wildSheet() => openSheet(
        context,
        'البر والكشتات',
        Wrap(spacing: 12, runSpacing: 12, children: [
          ActionTile(
              icon: Icons.add_location_alt,
              label: 'ثبّت كشتة',
              sub: 'احفظ مكانك الحين',
              onTap: () {
                Navigator.pop(context);
                _pinHere();
              }),
          ActionTile(
              icon: Icons.bookmarks,
              label: 'كشتاتي',
              sub: '${pins.length} مكان',
              onTap: () {
                Navigator.pop(context);
                _pinsList();
              }),
          ActionTile(
              icon: Icons.near_me,
              label: 'أقرب برج',
              sub: 'اتصالات وإنترنت',
              onTap: () {
                Navigator.pop(context);
                _nearestTower();
              }),
          ActionTile(
              icon: Icons.travel_explore,
              label: 'حدّث الأسماء هنا',
              sub: 'وديان • طعوس • رباض',
              onTap: () async {
                Navigator.pop(context);
                cfg.setOverlay('names', true);
                final m = await refreshNames(layers, fetch: true);
                if (m != null && mounted) toast(context, m, long: true);
              }),
        ]),
      );

  void _moreSheet() => openSheet(
        context,
        'المزيد',
        Wrap(spacing: 12, runSpacing: 12, children: [
          ActionTile(
              icon: Icons.directions_car,
              label: 'المظهر والأيقونة',
              sub: 'شكل السيارة • لون • غمقان الأزرار',
              onTap: () {
                Navigator.pop(context);
                openSheet(context, 'المظهر والأيقونة', const LookSheet());
              }),
          ActionTile(
              icon: Icons.tab,
              label: 'ترتيب الأزرار',
              sub: 'أضف أو الغِ أو رتّب التبويبات',
              onTap: () {
                Navigator.pop(context);
                openSheet(context, 'ترتيب الأزرار', const TabsSheet());
              }),
          ActionTile(
              icon: Icons.sync,
              label: 'مزامنة الآن',
              sub: 'كشتات + مظهر مع شاشة السيارة',
              onTap: () async {
                Navigator.pop(context);
                if (cloud == null) return toast(context, 'اربط الجوال بالسيارة أول');
                await _syncAll();
                if (mounted) toast(context, 'تمت المزامنة ✅');
              }),
          ActionTile(
              icon: Icons.gps_fixed,
              label: 'مصدر الـ GPS',
              sub: GpsPrefs.raw ? 'قمر مباشر (أدق)' : 'تلقائي (قوقل)',
              onTap: () {
                Navigator.pop(context);
                pickGpsSource(context);
              }),
          ActionTile(
              icon: Icons.brightness_high,
              label: 'الشاشة شغالة دائماً',
              sub: Awake.always ? 'مفعّل' : 'أثناء الملاحة بس',
              onTap: () {
                Navigator.pop(context);
                toggleAwake(context);
              }),
          ActionTile(
              icon: Icons.satellite_alt,
              label: 'الأقمار',
              sub: 'GPS • GLONASS • Galileo • BeiDou',
              onTap: () {
                Navigator.pop(context);
                GnssSheet.show(context, null);
              }),
          ActionTile(
              icon: Icons.qr_code_scanner,
              label: 'ربط بسيارة',
              sub: 'امسح رمز الشاشة',
              onTap: () {
                Navigator.pop(context);
                _scanPair();
              }),
          ActionTile(
              icon: Icons.key,
              label: 'المفاتيح والإعدادات',
              sub: 'Firebase • الأبراج • الستلايت',
              onTap: () {
                Navigator.pop(context);
                _openSettings();
              }),
          ActionTile(
              icon: Icons.system_update,
              label: 'تحديث التطبيق',
              sub: 'نزّل الجديد فوق القديم',
              onTap: () {
                Navigator.pop(context);
                showUpdateFlow(context);
              }),
          ActionTile(
              icon: Icons.info_outline,
              label: 'حول',
              sub: 'مصادر الخرائط',
              onTap: () {
                Navigator.pop(context);
                showAboutDialog(
                  context: context,
                  applicationName: 'سيارتي',
                  children: const [
                    Text('الخرائط: © OpenStreetMap contributors عبر OpenFreeMap.\n'
                        'الستلايت: Esri / MapTiler / Copernicus Sentinel.\n'
                        'الأبراج: OpenCelliD (CC BY-SA 4.0).\n'
                        'أسماء البر: OpenStreetMap (ODbL) عبر Overpass.'),
                  ],
                );
              }),
        ]),
      );

  NavItem _tabItem(String id) {
    final d = TabsPrefs.def(id);
    switch (id) {
      case 'gocar':
        return NavItem(d.icon, d.label, _goToCar);
      case 'bt':
        return NavItem(scanning ? Icons.bluetooth_searching : Icons.bluetooth, scanning ? 'يدوّر…' : 'بلوتوث', _bluetooth);
      case 'guard':
        return NavItem(guard == null ? Icons.shield_outlined : Icons.shield,
            guard == null ? 'تنبيه الحركة' : 'التنبيه شغال', _toggleGuard);
      case 'findcar':
        return NavItem(d.icon, d.label, _findCar);
      case 'map':
        return NavItem(d.icon, d.label, _mapSheet);
      case 'search':
        return NavItem(d.icon, d.label, _search);
      case 'locate':
        return NavItem(d.icon, d.label, _locate);
      case 'pin':
        return NavItem(d.icon, d.label, _pinHere);
      case 'wild':
        return NavItem(d.icon, d.label, _wildSheet);
      case 'tower':
        return NavItem(d.icon, d.label, _nearestTower);
      case 'gnss':
        return NavItem(d.icon, d.label, () => GnssSheet.show(context, null));
      default:
        return NavItem(d.icon, d.label, _moreSheet);
    }
  }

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
          onUserMove: () {
            idc.clear();
            fol.pause();
          },
          onTap: _mapTap,
        ),
        IdentifyBubble(ctl: idc, onDetails: _identifyDetails),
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
              if (nav.active) ...[
                SideBtn(icon: fol.icon, active: fol.following, tip: 'متابعة المؤشر', onTap: _followTap),
                const SizedBox(height: 10),
              ],
              SideBtn(icon: Icons.directions_car, tip: 'وين سيارتي', onTap: _findCar),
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
            child: ValueListenableBuilder<int>(
              valueListenable: TabsPrefs.rev,
              builder: (_, __, ___) => SayNavBar(items: [for (final id in TabsPrefs.visible) _tabItem(id)]),
            ),
          ),
        ),
      ]),
    );
  }
}
