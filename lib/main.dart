import 'dart:math';

import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'services/keys.dart';
import 'screens/car_screen.dart';
import 'screens/phone_screen.dart';
import 'services/car_service.dart';
import 'widgets/ui.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Keys.load();
  await UiPrefs.load();
  final prefs = await SharedPreferences.getInstance();
  final mode = prefs.getString('mode');
  if (mode == 'car') await CarService.configure();
  runApp(SayaratiApp(mode: mode));
}

class SayaratiApp extends StatelessWidget {
  final String? mode;
  const SayaratiApp({super.key, this.mode});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'سيارتي',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        colorSchemeSeed: kAccent,
        scaffoldBackgroundColor: kBg,
        useMaterial3: true,
      ),
      builder: (context, child) => Directionality(textDirection: TextDirection.rtl, child: child!),
      home: switch (mode) {
        'car' => const CarScreen(),
        'phone' => const PhoneScreen(),
        _ => const ModePicker(),
      },
    );
  }
}

/// أول مرة: هذا الجهاز وش هو؟
class ModePicker extends StatelessWidget {
  const ModePicker({super.key});

  Future<void> _pick(BuildContext context, String mode) async {
    final prefs = await SharedPreferences.getInstance();
    if (mode == 'car') {
      if (prefs.getString('car_id') == null) {
        final r = Random.secure();
        final id = List.generate(40, (_) => '0123456789abcdef'[r.nextInt(16)]).join();
        await prefs.setString('car_id', id);
      }
      await prefs.setString('db', Keys.firebaseUrl);
      if (!context.mounted) return;
      final name = await ask(context, 'اسم السيارة', 'مثلاً: هافال H9');
      await prefs.setString('car_name', (name == null || name.trim().isEmpty) ? 'سيارتي' : name.trim());

      // الصلاحيات مرة وحدة
      await [
        Permission.locationWhenInUse,
        Permission.notification,
        Permission.bluetoothAdvertise,
        Permission.bluetoothConnect,
        Permission.bluetoothScan,
      ].request();
      await Permission.locationAlways.request(); // «السماح طوال الوقت»
      await Permission.ignoreBatteryOptimizations.request();
      await CarService.configure();
    }
    await prefs.setString('mode', mode);
    if (!context.mounted) return;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => mode == 'car' ? const CarScreen() : const PhoneScreen()),
    );
  }

  @override
  Widget build(BuildContext context) {
    final wide = MediaQuery.of(context).size.width > 700;
    final cards = [
      _ModeCard(
        icon: Icons.directions_car_filled,
        title: 'هذا جهاز السيارة',
        body: 'شاشة السيارة (أو جوال أندرويد احتياطي داخل السيارة).\nيتتبع، ويسجل المسار، ويبث الموقع.',
        onTap: () => _pick(context, 'car'),
      ),
      _ModeCard(
        icon: Icons.phone_iphone,
        title: 'هذا جوالي',
        body: 'تشوف فيه وين سيارتك، وتوصل لها، وتنبيه لو تحركت.',
        onTap: () => _pick(context, 'phone'),
      ),
    ];
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              const Icon(Icons.explore, size: 72, color: kAccent),
              const SizedBox(height: 8),
              const Text('سيارتي', style: TextStyle(fontSize: 34, fontWeight: FontWeight.bold)),
              const Text('تتبع • بر وكشتات • شبكة سيارتي', style: TextStyle(color: Color(0xFF94A3B8))),
              const SizedBox(height: 28),
              wide
                  ? Row(mainAxisSize: MainAxisSize.min, children: [cards[0], const SizedBox(width: 16), cards[1]])
                  : Column(children: [cards[0], const SizedBox(height: 14), cards[1]]),
            ]),
          ),
        ),
      ),
    );
  }
}

class _ModeCard extends StatelessWidget {
  final IconData icon;
  final String title, body;
  final VoidCallback onTap;
  const _ModeCard({required this.icon, required this.title, required this.body, required this.onTap});

  @override
  Widget build(BuildContext context) => Material(
        color: kCard,
        borderRadius: BorderRadius.circular(22),
        child: InkWell(
          borderRadius: BorderRadius.circular(22),
          onTap: onTap,
          child: Container(
            width: 320,
            padding: const EdgeInsets.all(22),
            child: Column(children: [
              Icon(icon, size: 56, color: kAccent),
              const SizedBox(height: 10),
              Text(title, style: const TextStyle(fontSize: 21, fontWeight: FontWeight.bold)),
              const SizedBox(height: 8),
              Text(body, textAlign: TextAlign.center, style: const TextStyle(color: Color(0xFFCBD5E1), height: 1.6)),
            ]),
          ),
        ),
      );
}
