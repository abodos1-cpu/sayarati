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
  final settings = AndroidSettings(
    accuracy: LocationAccuracy.best,
    distanceFilter: 0,
    intervalDuration: const Duration(seconds: 2),
  );
  Geolocator.getPositionStream(locationSettings: settings).listen((pos) async {
    final p = Pt(pos.latitude, pos.longitude, DateTime.now().millisecondsSinceEpoch,
        spd: (pos.speed * 3.6).round().clamp(0, 400), acc: pos.accuracy.round());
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
  }, onError: (_) {
    gps = 'ما فيه صلاحية الموقع أو الـ GPS مطفي';
    report();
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
