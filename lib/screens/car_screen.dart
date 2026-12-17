import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:maplibre_gl/maplibre_gl.dart' show LatLng;
import 'package:flutter_background_service/flutter_background_service.dart';
import 'package:flutter_ble_peripheral/flutter_ble_peripheral.dart';
import 'package:qr_flutter/qr_flutter.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../services/awake.dart';
import '../services/beacon.dart';
import '../services/car_service.dart';
import '../config.dart';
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

/// شاشة جهاز السيارة (وتشتغل كذلك على جوال أندرويد في وضع «جهاز تتبع»)
class CarScreen extends StatefulWidget {
  const CarScreen({super.key});
  @override
  State<CarScreen> createState() => _CarScreenState();
}

class _CarScreenState extends State<CarScreen> {
  final layers = MapLayers();
  final cfg = MapConfig();
  late final NavController nav = NavController(layers);
  late SharedPreferences prefs;
  Map<String, dynamic> status = {};
  Pt? me;
  late final FollowCtl fol = FollowCtl(layers);
  final idc = IdentifyCtl();
  bool weak = false; // نعتمد على موقع متوقّع لأن الـ GPS انقطع
  Timer? _drTimer;
  bool backMode = false;
  bool statusOpen = false;
  bool ready = false;
  Pt? tripStart;
  List<Pt> trail = [];
  List<Map<String, dynamic>> pins = [];
  StreamSubscription? sub;
  Timer? trailTimer, idleTimer;
  String _ovKey = '';
  String? _lastMsg;
  bool _towerAsked = false;
  int _tick = 0;

  Cloud? _cloud() {
    final id = prefs.getString('car_id');
    if (id == null || id.isEmpty || !Keys.isSet(Keys.firebaseUrl)) return null;
    return Cloud(Keys.firebaseUrl, id);
  }

  /// يحفظ الكشتات ويرسمها ويزامنها مع الجوال
  Future<void> _commitPins({bool showLayer = true}) async {
    await PinStore.save(prefs, pins);
    if (showLayer) cfg.setOverlay('pins', true);
    await layers.setPins(pins);
    if (mounted) setState(() {});
    _syncAll();
  }

  Future<void> _syncAll() async {
    final c = _cloud();
    if (c == null) return;
    final changed = await PinStore.sync(prefs, pins, c);
    final look = await LookSync.pull();
    if (changed && layers.c != null) await layers.setPins(cfg.has('pins') ? pins : []);
    if ((changed || look) && mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    prefs = await SharedPreferences.getInstance();
    await prefs.setString('db', Keys.firebaseUrl);
    await cfg.load();
    await TabsPrefs.load();
    await fol.load();
    await GpsPrefs.load(defaultRaw: true);
    await Awake.load();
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
    pins = PinStore.load(prefs);
    await CarService.start();
    await LookSync.start(prefs, _cloud);
    _syncAll();
    sub = FlutterBackgroundService().on('status').listen((e) {
      if (e == null) return;
      final pos = e['pos'];
      setState(() {
        status = Map<String, dynamic>.from(e);
        if (pos is Map) me = Pt.fromJson(pos);
      });
      if (me != null) {
        _ble(me!);
        final fresh = DateTime.now().millisecondsSinceEpoch - me!.t < 3000;
        // القراءة القديمة ما نرسمها (يتولاها التوقّع)، إلا أول مرة عشان تظهر السيارة
        if (fresh || layers.carLat == null) _applyFix(me!.lat, me!.lng, me!);
        if (fresh && weak) {
          weak = false;
          nav.setWeak(false);
        }
      }
    });
    // إذا انقطع الـ GPS ثواني (نفق، جسر…) نكمل نتوقع مكانك على اتجاهك وسرعتك بدل ما تقف الملاحة
    _drTimer = Timer.periodic(const Duration(seconds: 1), (_) => _deadReckon());
    trailTimer = Timer.periodic(const Duration(seconds: 10), (_) {
      _loadTrail();
      if (++_tick % 3 == 0) _syncAll(); // كل 30 ثانية: مزامنة الكشتات والمظهر مع الجوال
    });
    if (mounted) setState(() => ready = true);
    // فحص هادي للتحديثات
    Updater.check().then((u) {
      if (u != null && mounted) toast(context, '🔔 فيه نسخة جديدة (${u.name}) — المزيد ← تحديث التطبيق', long: true);
    }).catchError((_) {});
  }

  /// موقع جديد (حقيقي أو متوقّع): السيارة + الملاحة + متابعة الكاميرا
  void _applyFix(double lat, double lng, Pt src) {
    final moving = src.spd >= 3;
    layers.setCar(lat, lng, '#2563EB', hdg: src.hdg, moving: moving);
    if (nav.active) nav.update(lat, lng, acc: src.acc);
    fol.update(lat, lng,
        heading: src.hdg >= 0 ? src.hdg.toDouble() : layers.heading,
        speed: src.spd,
        toNext: nav.active ? nav.toNext : null);
  }

  (double, double) _move(double lat, double lng, double brg, double d) {
    const r = 6371000.0;
    final b = brg * pi / 180, la = lat * pi / 180, lo = lng * pi / 180, dr = d / r;
    final la2 = asin(sin(la) * cos(dr) + cos(la) * sin(dr) * cos(b));
    final lo2 = lo + atan2(sin(b) * sin(dr) * cos(la), cos(dr) - sin(la) * sin(la2));
    return (la2 * 180 / pi, lo2 * 180 / pi);
  }

  void _deadReckon() {
    final p = me;
    if (p == null || !mounted) return;
    final age = (DateTime.now().millisecondsSinceEpoch - p.t) / 1000.0;
    if (age < 3.5) return;
    // نتوقع بس إذا كنا نتحرك بسرعة معقولة وما مرّ وقت طويل
    if (age > 25 || p.spd < 12) {
      if (weak && age > 25) {
        weak = false;
        nav.setWeak(false);
        setState(() {});
      }
      return;
    }
    final h = p.hdg >= 0 ? p.hdg.toDouble() : layers.heading;
    final (la, lo) = _move(p.lat, p.lng, h, p.spd / 3.6 * age);
    if (!weak) {
      weak = true;
      nav.setWeak(true);
      setState(() {});
    }
    _applyFix(la, lo, p);
  }

  // بث البلوتوث من الواجهة (أضمن من الخدمة بالخلفية)
  final _bleP = FlutterBlePeripheral();
  int _bleAt = 0;
  bool _bleBusy = false, _bleDead = false;
  String? _btUi;

  Future<void> _ble(Pt p) async {
    final id = prefs.getString('car_id') ?? '';
    final now = DateTime.now().millisecondsSinceEpoch;
    if (_bleDead || _bleBusy || id.isEmpty || now - _bleAt < 5000) return;
    _bleBusy = true;
    _bleAt = now;
    try {
      if (!await _bleP.isSupported) {
        _bleDead = true;
        _btUi = 'الشاشة ما تدعم البث';
      } else {
        if (await _bleP.isAdvertising) await _bleP.stop();
        await _bleP.start(
          advertiseData: AdvertiseData(
            manufacturerId: Config.bleManufacturerId,
            manufacturerData: Beacon.encode(id, p.lat, p.lng),
            includeDeviceName: false,
          ),
        );
        _btUi = 'يبث';
      }
    } catch (_) {
      _btUi = 'البلوتوث مقفل — شغّله وأعطِ صلاحية «أجهزة قريبة»';
    }
    _bleBusy = false;
    if (mounted) setState(() {});
  }

  @override
  void dispose() {
    try { _bleP.stop(); } catch (_) {}
    sub?.cancel();
    trailTimer?.cancel();
    idleTimer?.cancel();
    _drTimer?.cancel();
    idc.dispose();
    fol.dispose();
    Awake.nav(false);
    cfg.removeListener(_onCfg);
    super.dispose();
  }

  String _key() => (cfg.overlays.toList()..sort()).join(',');

  // ---------------------------------------------------------------- الطبقات
  void _onCfg() {
    final k = _key();
    if (k == _ovKey) return; // تغيّر الثيم فقط: الخريطة تعيد الرسم بنفسها
    final wasTowers = _ovKey.split(',').contains('towers');
    _ovKey = k;
    if (cfg.has('towers') && !wasTowers) {
      _ensureTowers().then((_) => _redrawAll());
    } else {
      _redrawAll();
    }
  }

  Future<void> _redrawAll() async {
    if (layers.c == null) return;
    await _loadTrail();
    await layers.setPins(cfg.has('pins') ? pins : []);
    if (me != null) await layers.setCar(me!.lat, me!.lng, '#2563EB');
    if (backMode) await layers.setStart(tripStart);
    await layers.setTracks(cfg.has('tracks'));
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
  }

  Future<void> _loadTrail() async {
    final startT = prefs.getInt('trip_start') ??
        DateTime.now().subtract(const Duration(hours: 12)).millisecondsSinceEpoch;
    final all = await FileStore.readAll(CarService.trailFile);
    trail = [for (final r in all) Pt.fromJson(r)].where((p) => p.t >= startT).toList();
    tripStart = trail.isEmpty ? null : trail.first;
    if (cfg.has('trail')) {
      await layers.setTrail(trail);
    } else {
      await layers.clearTrail();
    }
    if (mounted) setState(() {});
  }

  void _onIdle() {
    idleTimer?.cancel();
    idleTimer = Timer(const Duration(milliseconds: 800), () async {
      if (!mounted) return;
      if (cfg.has('towers')) await refreshTowers(layers);
      if (!cfg.has('nolabels')) await refreshMajor(layers, fetch: true);
      if (cfg.has('names')) {
        final m = await refreshNames(layers, fetch: true);
        if (m != null && m != _lastMsg && mounted) {
          _lastMsg = m;
          toast(context, m);
        }
      }
    });
  }

  // ---------------------------------------------------------------- الأبراج (بدون نوافذ متكررة)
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
    if (me == null) return toast(context, 'ننتظر إشارة الـ GPS');
    if (!await Towers.downloaded()) {
      cfg.setOverlay('towers', true); // يطلع سؤال التنزيل أو طلب المفتاح
      return;
    }
    final t = await Towers.nearest(me!.lat, me!.lng);
    if (!mounted) return;
    if (t == null) return toast(context, 'ما فيه أبراج معروفة قريبة');
    final d = meters(me!.lat, me!.lng, t.lat, t.lng);
    final b = bearing(me!.lat, me!.lng, t.lat, t.lng);
    fol.pause();
    cfg.setOverlay('towers', true);
    await layers.goTo(t.lat, t.lng, zoom: 13);
    if (!mounted) return;
    toast(context, '📡 أقرب برج: ${t.operator} ${t.gen} — ${fmtDist(d)} باتجاه ${dirName(b)} (الموقع تقديري)', long: true);
  }

  // ---------------------------------------------------------------- الكشتات
  Future<void> _pin() async {
    if (me == null) return toast(context, 'ننتظر إشارة الـ GPS');
    final name = await ask(context, 'ثبّت الموقع', 'اسم المكان (مخيم، روضة، بئر…)');
    if (name == null || name.trim().isEmpty || !mounted) return;
    final icon = await PinIcon.pick(context);
    pins.add(PinStore.make(name.trim(), me!.lat, me!.lng, icon));
    await _commitPins();
    if (mounted) toast(context, 'انحفظ «${name.trim()}» ✅');
  }

  Future<void> _longPress(LatLng ll) async {
    await layers.setPicked(ll.latitude, ll.longitude);
    if (!mounted) return;
    await showPlaceSheet(context, ll.latitude, ll.longitude,
        from: me,
        onNavigate: () => _startNav(ll.latitude, ll.longitude, 'الوجهة'),
        onSave: (name) async {
      final icon = mounted ? await PinIcon.pick(context) : 'pin';
      pins.add(PinStore.make(name, ll.latitude, ll.longitude, icon));
      await _commitPins();
    });
    await layers.setPicked(null, null);
  }

  Future<(double, double)?> _origin() async {
    if (me != null) return (me!.lat, me!.lng);
    final t = layers.c?.cameraPosition?.target;
    return t == null ? null : (t.latitude, t.longitude);
  }

  Future<void> _startNav(double lat, double lng, String name) async {
    if (me == null) return toast(context, 'ننتظر إشارة الـ GPS عشان نبدأ الملاحة');
    final ok = await nav.start(me!.lat, me!.lng, Place(name, '', lat, lng));
    if (!mounted) return;
    if (!ok) {
      toast(context, nav.error ?? 'تعذّر بدء الملاحة', long: true);
    } else {
      // الكاميرا تتابعك طول الملاحة
      fol.navActive = true;
      fol.engage();
      _applyFix(me!.lat, me!.lng, me!);
    }
  }

  Future<void> _goPlace(Place p) async {
    fol.pause();
    await layers.goTo(p.lat, p.lng, zoom: 16);
    await layers.setPicked(p.lat, p.lng);
    if (!mounted) return;
    await showPlaceSheet(context, p.lat, p.lng,
        title: p.name,
        from: me,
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
                ? const Text('ما ثبّتت أي مكان للحين. اضغط «ثبّت كشتة» وأنت في المكان.')
                : ListView(shrinkWrap: true, children: [
                    for (var i = 0; i < pins.length; i++)
                      ListTile(
                        title: Text('${pins[i]['name']}'),
                        leading: PinIcon.preview(pins[i]['icon'] as String?, size: 36),
                        onTap: () {
                          Navigator.pop(ctx);
                          fol.pause();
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

  /// «موقعي»: يرجّع المتابعة ويروح لمكانك
  void _locate() {
    fol.engage();
    if (me != null) layers.goTo(me!.lat, me!.lng, zoom: 16);
  }

  /// زر المتابعة: إذا واقفة يرجّعها، وإذا شغالة يبدّل الوضع (ثابت ← زوم تلقائي ← اتجاه ← بدون)
  void _followTap() {
    if (!fol.following) {
      _locate();
      toast(context, '✅ ${fol.label}');
      return;
    }
    fol.cycle();
    toast(context, fol.following ? '✅ ${fol.label}' : '⏸️ بدون متابعة — الخريطة حرّة');
  }

  // ---------------------------------------------------------------- الضغط الذكي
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
        carLat: me?.lat,
        carLng: me?.lng,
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
        from: me,
        onNavigate: () => _startNav(tlat, tlng, top?.title ?? 'الوجهة'),
        onSave: (name) async {
      final icon = mounted ? await PinIcon.pick(context) : 'pin';
      pins.add(PinStore.make(name, tlat, tlng, icon));
      await _commitPins();
    });
    await layers.setPicked(null, null);
  }

  Future<void> _newTrip() async {
    final ok = await confirm(context, 'بداية طلعة جديدة', 'نبدأ تسجيل مسار جديد من هنا؟ (المسار القديم يبقى محفوظ)');
    if (!ok) return;
    await prefs.setInt('trip_start', DateTime.now().millisecondsSinceEpoch);
    await _loadTrail();
  }

  Future<void> _toggleBack() async {
    setState(() => backMode = !backMode);
    await layers.setStart(backMode ? tripStart : null);
    if (backMode && tripStart == null && mounted) {
      toast(context, 'ما فيه مسار مسجل للحين — امشِ شوي وبيتسجل تلقائياً');
    }
  }

  void _openSettings() async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => const SettingsScreen()));
    if (mounted) setState(() {});
  }

  void _showPairing() {
    final data = jsonEncode({'db': Keys.firebaseUrl, 'id': prefs.getString('car_id'), 'n': prefs.getString('car_name') ?? 'سيارتي'});
    showDialog(
      context: context,
      builder: (_) => AlertDialog(
        title: const Text('ربط جوالك'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          if (!Keys.isSet(Keys.firebaseUrl))
            const Padding(
              padding: EdgeInsets.only(bottom: 10),
              child: Text('⚠️ رابط Firebase غير مضبوط — أضفه أول من المفاتيح والإعدادات',
                  style: TextStyle(color: Colors.orangeAccent)),
            ),
          const Text('افتح «سيارتي» في جوالك واختر «هذا جوالي» ثم امسح الرمز'),
          const SizedBox(height: 12),
          Container(color: Colors.white, padding: const EdgeInsets.all(8), child: QrImageView(data: data, size: 260)),
          const SizedBox(height: 8),
          const Text('⚠️ لا تشارك هذا الرمز إلا مع اللي تثق فيهم', style: TextStyle(fontSize: 12)),
        ]),
      ),
    );
  }

  // ---------------------------------------------------------------- النوافذ (التبويبات)
  void _tripSheet() => openSheet(
        context,
        'الرحلة',
        Wrap(spacing: 12, runSpacing: 12, children: [
          ActionTile(
              icon: Icons.my_location,
              label: 'موقعي',
              sub: 'يتبعك على الخريطة',
              active: fol.following,
              onTap: () {
                Navigator.pop(context);
                _locate();
              }),
          ActionTile(
              icon: Icons.u_turn_left,
              label: 'رجّعني',
              sub: 'سهم لنقطة البداية',
              active: backMode,
              color: const Color(0xFF16A34A),
              onTap: () {
                Navigator.pop(context);
                _toggleBack();
              }),
          ActionTile(
              icon: Icons.flag,
              label: 'طلعة جديدة',
              sub: 'تبدأ مسار جديد',
              onTap: () {
                Navigator.pop(context);
                _newTrip();
              }),
        ]),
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
                _pin();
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
              icon: Icons.satellite_alt,
              label: 'الأقمار',
              sub: 'GPS • GLONASS • Galileo • BeiDou',
              onTap: () {
                Navigator.pop(context);
                GnssSheet.show(context, me?.acc);
              }),
          ActionTile(
              icon: Icons.gps_fixed,
              label: 'مصدر الـ GPS',
              sub: GpsPrefs.raw ? 'قمر مباشر (أدق)' : 'تلقائي (قوقل)',
              onTap: () {
                Navigator.pop(context);
                pickGpsSource(context, restartCar: true);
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
              icon: Icons.qr_code_2,
              label: 'ربط الجوال',
              sub: 'رمز QR',
              onTap: () {
                Navigator.pop(context);
                _showPairing();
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
    return NavItem(d.icon, d.label, switch (id) {
      'trip' => _tripSheet,
      'wild' => _wildSheet,
      'map' => _mapSheet,
      'search' => _search,
      'locate' => _locate,
      'pin' => _pin,
      'tower' => _nearestTower,
      'gnss' => () => GnssSheet.show(context, me?.acc),
      _ => _moreSheet,
    });
  }

  // ---------------------------------------------------------------- الواجهة
  Widget _statusCard(bool big) {
    final gps = me == null ? 'ينتظر GPS' : 'GPS ${me!.acc} م';
    final net = '${status['net'] ?? '—'}';
    final netOk = net.startsWith('متصل');
    final bt = _btUi ?? '${status['bt'] ?? '—'}';
    return GlassCard(
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
        InkWell(
          onTap: () => setState(() => statusOpen = !statusOpen),
          child: Row(children: [
            Expanded(
              child: Wrap(spacing: 8, runSpacing: 6, children: [
                Chip2('🛰️ $gps', color: me == null ? Colors.orange : Colors.green),
                Chip2(netOk ? '🌐 متصل' : '🌐 بدون نت', color: netOk ? Colors.green : Colors.grey),
                Chip2(bt.startsWith('يبث') ? '📶 يبث' : '📶 —'),
                if (me != null) Chip2('🚗 ${me!.spd} كم/س'),
              ]),
            ),
            Icon(statusOpen ? Icons.expand_less : Icons.expand_more, color: Colors.white54),
          ]),
        ),
        if (statusOpen) ...[
          const SizedBox(height: 6),
          StatusLine('🛰️', '${status['gps'] ?? 'ينتظر إشارة القمر الصناعي…'}'),
          StatusLine('🌐', 'النت: $net'),
          StatusLine('📶', 'بلوتوث: $bt'),
        ],
        if (backMode && me != null && tripStart != null) ...[
          const Divider(color: Colors.white24),
          BackGuide(from: me!, to: tripStart!),
        ],
      ]),
    );
  }

  @override
  Widget build(BuildContext context) {
    final pad = MediaQuery.of(context).padding;
    final big = MediaQuery.of(context).size.shortestSide >= 500;
    if (!ready) return const Scaffold(body: Center(child: CircularProgressIndicator()));
    return Scaffold(
      body: Stack(children: [
        SayMap(
          cfg: cfg,
          layers: layers,
          onStyleReady: _redrawAll,
          onUserMove: () {
            idc.clear();
            fol.pause();
          },
          onIdle: _onIdle,
          onLongPress: _longPress,
          onTap: _mapTap,
        ),
        IdentifyBubble(ctl: idc, onDetails: _identifyDetails),

        // ---- أعلى: البوصلة + الحالة
        Positioned(top: pad.top + 10, left: 10, child: CompassButton(layers: layers)),
        Positioned(
          top: pad.top + 10,
          left: 88,
          right: 10,
          child: Align(
            alignment: Alignment.topRight,
            child: ConstrainedBox(
                constraints: BoxConstraints(maxWidth: big ? 520 : 600),
                child: (nav.active || nav.loading)
                    ? NavBanner(nav: nav, onStop: nav.stop)
                    : _statusCard(big)),
          ),
        ),

        // ---- جنب: زوم + موقعي + الطبقات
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
              SideBtn(icon: fol.icon, active: fol.following, tip: 'متابعة المؤشر', onTap: _followTap),
              const SizedBox(height: 10),
              SideBtn(icon: Icons.layers, tip: 'الخرائط والطبقات', onTap: _mapSheet),
            ]),
          ),
        ),

        // ---- أسفل: التبويبات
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

/// دليل الرجوع: المسافة والاتجاه لنقطة البداية
class BackGuide extends StatelessWidget {
  final Pt from, to;
  const BackGuide({super.key, required this.from, required this.to});
  @override
  Widget build(BuildContext context) {
    final d = meters(from.lat, from.lng, to.lat, to.lng);
    final b = bearing(from.lat, from.lng, to.lat, to.lng);
    return Row(children: [
      Transform.rotate(angle: b * pi / 180, child: const Icon(Icons.navigation, color: Color(0xFF22C55E), size: 40)),
      const SizedBox(width: 12),
      Expanded(
        child: Text('نقطة البداية: ${fmtDist(d)}\nباتجاه ${dirName(b)} — اتبع الخط البرتقالي',
            style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
      ),
    ]);
  }
}
