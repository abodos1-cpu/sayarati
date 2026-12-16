import 'dart:async';
import 'dart:ui';

import 'package:flutter/widgets.dart';
import 'package:flutter_background_service/flutter_background_service.dart';
import 'package:flutter_ble_peripheral/flutter_ble_peripheral.dart';
import 'package:geolocator/geolocator.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../config.dart';
import 'beacon.dart';
import 'cloud.dart';
import 'gps_prefs.dart';
import 'store.dart';

/// خدمة جهاز السيارة: تشتغل بالخلفية دائماً، وتقوم تلقائياً مع تشغيل الشاشة.
/// - GPS ← يحفظ المسار في الجهاز (للبر و«رجّعني»)
/// - النت متوفر ← يرسل الموقع والمسار لجوالك
/// - النت مقطوع ← يحفظ ويرفع لاحقاً
/// - بلوتوث ← يبث الموقع للجوالات القريبة
class CarService {
  static const trailFile = 'trail.jsonl'; // كل المسار (محلي)
  static const queueFile = 'queue.jsonl'; // نقاط بانتظار الرفع

  static Future<void> configure() async {
    final service = FlutterBackgroundService();
    await service.configure(
      androidConfiguration: AndroidConfiguration(
        onStart: onStart,
        autoStart: true,
        autoStartOnBoot: true,
        isForegroundMode: true,
        initialNotificationTitle: 'سيارتي',
        initialNotificationContent: 'التتبع شغال',
        foregroundServiceNotificationId: 888,
        foregroundServiceTypes: [AndroidForegroundType.location],
      ),
      iosConfiguration: IosConfiguration(autoStart: false, onForeground: onStart),
    );
  }

  static Future<void> start() async {
    final s = FlutterBackgroundService();
    if (!await s.isRunning()) await s.startService();
  }

  static Future<void> stop() async => FlutterBackgroundService().invoke('stop');
}

@pragma('vm:entry-point')
Future<void> onStart(ServiceInstance service) async {
  DartPluginRegistrant.ensureInitialized();
  WidgetsFlutterBinding.ensureInitialized();

  final prefs = await SharedPreferences.getInstance();
  final carId = prefs.getString('car_id') ?? '';
  final db = prefs.getString('db') ?? Config.firebaseUrl;
  final name = prefs.getString('car_name') ?? 'سيارتي';
  final cloud = Cloud(db, carId);
  final ble = FlutterBlePeripheral();

  var net = '—', bt = '—', gps = 'ينتظر إشارة القمر الصناعي…';
  Pt? latest;
  Pt? lastTrail;
  var latestSent = true;
  var lastSentAt = 0;
  var busy = false;

  service.on('stop').listen((_) => service.stopSelf());

  void report() {
    service.invoke('status', {
      'gps': gps,
      'net': net,
      'bt': bt,
      if (latest != null) 'pos': latest!.toJson(),
    });
    if (service is AndroidServiceInstance) {
      service.setForegroundNotificationInfo(title: 'سيارتي', content: 'النت: $net • بلوتوث: $bt');
    }
  }

  // ---------------- بلوتوث: بث الموقع
  var bleSupported = false;
  try {
    bleSupported = await ble.isSupported;
    bt = bleSupported ? 'جاهز' : 'الشاشة ما تدعم البث';
  } catch (_) {
    bt = 'غير متاح';
  }

  var bleFailed = false; // الخدمة بالخلفية ما تقدر تبث على بعض الأجهزة، فتتولاها الواجهة
  Future<void> broadcast(Pt p) async {
    if (!bleSupported || carId.isEmpty || bleFailed) return;
    try {
      if (await ble.isAdvertising) await ble.stop();
      await ble.start(
        advertiseData: AdvertiseData(
          manufacturerId: Config.bleManufacturerId,
          manufacturerData: Beacon.encode(carId, p.lat, p.lng),
          includeDeviceName: false,
        ),
      );
      bt = 'يبث';
    } catch (e) {
      bleFailed = true;
      bt = 'يبث من الواجهة';
    }
  }

  // ---------------- GPS
  // «قمر مباشر» (افتراضي للسيارة): نقرأ من شريحة الـ GPS نفسها بدون دمج الشبكة، وهذا يمنع القفزات
  final rawGps = prefs.getBool('gps_raw') ?? true;
  StreamSubscription<Position>? gpsSub;
  var lastFixAt = DateTime.now();
  var lastAccepted = DateTime.fromMillisecondsSinceEpoch(0);
  var skipped = 0;

  Future<void> onFix(Position pos) async {
    lastFixAt = DateTime.now();
    final now = lastFixAt.millisecondsSinceEpoch;
    final prev = latest;
    // نتجاهل القراءات الضعيفة جداً أو القفزات المستحيلة (بس لا نتجاهل أكثر من 6 قراءات ورا بعض)
    if (prev != null && skipped < 6) {
      final dt = (now - prev.t) / 1000.0;
      final jump = meters(prev.lat, prev.lng, pos.latitude, pos.longitude);
      final weak = pos.accuracy > 80 && now - prev.t < 20000;
      final impossible = dt > 0 && dt < 30 && jump / dt > 90 && pos.accuracy > 15;
      if (weak || impossible) {
        skipped++;
        gps = 'إشارة ضعيفة (دقة ${pos.accuracy.round()} م) — نتجاهل القراءة';
        report();
        return;
      }
    }
    skipped = 0;
    lastAccepted = lastFixAt;
    final moving = pos.speed > 1.0;
    final h = (moving && pos.heading.isFinite && pos.heading >= 0) ? pos.heading.round() % 360 : -1;
    final p = Pt(pos.latitude, pos.longitude, now,
        spd: (pos.speed * 3.6).round().clamp(0, 400), acc: pos.accuracy.round(), hdg: h);
    final firstFix = latest == null;
    latest = p;
    latestSent = false;
    gps = 'متصل بالقمر الصناعي (دقة ${p.acc} م)';

    if (lastTrail == null || lastTrail!.distanceTo(p) >= Config.trailMinMeters) {
      lastTrail = p;
      await FileStore.append(CarService.trailFile, p.toJson());
      await FileStore.append(CarService.queueFile, p.toJson());
      await broadcast(p);
    } else if (firstFix) {
      await broadcast(p);
    }
    report();
  }

  void listenGps() {
    gpsSub?.cancel();
    gpsSub = Geolocator.getPositionStream(locationSettings: GpsPrefs.settings(distance: 0, seconds: 1, forceRaw: rawGps))
        .listen(onFix, onError: (_) {
      gps = 'ما فيه صلاحية الموقع أو الـ GPS مطفي';
      report();
    });
  }

  listenGps();

  // حارس: إذا انقطعت القراءات أكثر من 20 ثانية نعيد تشغيل الاستقبال (يعالج «يقطع وسط الطريق»)
  Timer.periodic(const Duration(seconds: 10), (_) {
    if (DateTime.now().difference(lastFixAt).inSeconds > 20) {
      lastFixAt = DateTime.now();
      gps = 'انقطع الاستقبال — نعيد تشغيل الـ GPS…';
      listenGps();
      report();
    }
  });

  // ---------------- الرفع للسحابة
  Timer.periodic(Duration(seconds: Config.movingUploadSeconds), (_) async {
    if (busy) return;
    busy = true;
    try {
      if (db.contains('YOUR-PROJECT') || carId.isEmpty) {
        net = 'Firebase غير مضبوط — ضيف الرابط من المزيد ← المفاتيح';
      } else if (latest != null) {
        final now = DateTime.now().millisecondsSinceEpoch;
        final due = !latestSent || now - lastSentAt >= Config.parkedHeartbeatSeconds * 1000;
        var ok = true;
        if (due) {
          ok = await cloud.putLast({...latest!.toJson(), 'up': now, 'name': name});
          if (ok) {
            latestSent = true;
            lastSentAt = now;
          }
        }
        if (ok) {
          final q = await FileStore.readAll(CarService.queueFile);
          var i = 0;
          while (ok && i < q.length) {
            final batch = q.sublist(i, (i + 200).clamp(0, q.length));
            ok = await cloud.patchTrail(batch);
            if (ok) i += batch.length;
          }
          if (i > 0) await FileStore.writeAll(CarService.queueFile, q.sublist(i));
          net = ok ? 'متصل' : 'مقطوع — يحفظ المسار (${q.length - i} نقطة)';
        } else {
          final q = await FileStore.readAll(CarService.queueFile);
          net = 'مقطوع — يحفظ المسار (${q.length} نقطة)';
        }
      }
    } catch (_) {
      net = 'خطأ مؤقت';
    }
    busy = false;
    report();
  });

  report();
}
