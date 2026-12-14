import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../services/car_icon.dart';
import '../services/keys.dart';
import '../widgets/ui.dart';

/// المفاتيح والإعدادات — تلصقها هنا بدل تعديل الكود
class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});
  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  final _c = {
    'firebase': TextEditingController(text: Keys.raw('firebase')),
    'opencellid': TextEditingController(text: Keys.raw('opencellid')),
    'maptiler': TextEditingController(text: Keys.raw('maptiler')),
    'sentinel': TextEditingController(text: Keys.raw('sentinel')),
  };

  @override
  void initState() {
    super.initState();
    CarIcon.ensureLoaded().then((_) {
      if (mounted) setState(() {});
    });
  }

  Widget _carPreview(CarModel m) {
    final body = CarIcon.bodyColor('#2563EB');
    return FutureBuilder<Uint8List>(
      key: ValueKey('${m.id}-${body.value}'),
      future: CarIcon.render(m, body, px: 1),
      builder: (_, snap) => snap.hasData
          ? Image.memory(snap.data!, height: 74, gaplessPlayback: true)
          : const SizedBox(height: 74, width: 40),
    );
  }

  Widget _carSection() => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('أيقونة السيارة', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
        const SizedBox(height: 4),
        const Text('اختر الشكل واللون والحجم، يتغير على الخريطة مباشرة',
            style: TextStyle(color: Colors.white54, fontSize: 13)),
        const SizedBox(height: 10),
        SizedBox(
          height: 118,
          child: ListView(scrollDirection: Axis.horizontal, children: [
            for (final m in CarIcon.models)
              GestureDetector(
                onTap: () async {
                  await CarIcon.setModel(m.id);
                  if (mounted) setState(() {});
                },
                child: Container(
                  width: 92,
                  margin: const EdgeInsets.only(left: 8),
                  padding: const EdgeInsets.symmetric(vertical: 6),
                  decoration: BoxDecoration(
                    color: Colors.white10,
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(
                        color: CarIcon.modelId == m.id ? Colors.lightBlueAccent : Colors.transparent, width: 2),
                  ),
                  child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
                    _carPreview(m),
                    const SizedBox(height: 4),
                    Text(m.name, style: const TextStyle(fontSize: 12)),
                  ]),
                ),
              ),
          ]),
        ),
        const SizedBox(height: 12),
        Wrap(spacing: 10, runSpacing: 8, children: [
          for (final c in CarIcon.colors)
            GestureDetector(
              onTap: () async {
                await CarIcon.setColor(c[0]);
                if (mounted) setState(() {});
              },
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                decoration: BoxDecoration(
                  color: Colors.white10,
                  borderRadius: BorderRadius.circular(20),
                  border: Border.all(
                      color: CarIcon.colorHex == c[0] ? Colors.lightBlueAccent : Colors.transparent, width: 2),
                ),
                child: Row(mainAxisSize: MainAxisSize.min, children: [
                  if (c[0] != 'auto')
                    Container(
                        width: 16,
                        height: 16,
                        margin: const EdgeInsets.only(left: 6),
                        decoration: BoxDecoration(color: CarIcon.parse(c[0]), shape: BoxShape.circle, border: Border.all(color: Colors.white54))),
                  Text(c[1], style: const TextStyle(fontSize: 13)),
                ]),
              ),
            ),
        ]),
        const SizedBox(height: 8),
        Row(children: [
          const Text('الحجم'),
          Expanded(
            child: Slider(
              value: CarIcon.size,
              min: 0.5,
              max: 2.0,
              divisions: 15,
              onChanged: (v) => setState(() => CarIcon.size = v),
              onChangeEnd: (v) => CarIcon.setSize(v),
            ),
          ),
        ]),
        const Divider(height: 32),
      ]);

  Widget _uiSection() => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('مظهر الأزرار والبطاقات', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
        const SizedBox(height: 4),
        const Text('تحكم بغمقان الخلفية وشفافيتها (يتغير مباشرة)',
            style: TextStyle(color: Colors.white54, fontSize: 13)),
        const SizedBox(height: 10),
        Container(
          height: 90,
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(16),
            gradient: const LinearGradient(colors: [Color(0xFFF59E0B), Color(0xFF16A34A), Color(0xFF2563EB)]),
          ),
          alignment: Alignment.center,
          child: const GlassCard(child: Text('معاينة الشكل', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700))),
        ),
        Row(children: [
          const SizedBox(width: 70, child: Text('الغمقان')),
          Expanded(
            child: Slider(
              value: UiPrefs.tone,
              onChanged: (v) {
                UiPrefs.tone = v;
                UiPrefs.apply();
                setState(() {});
              },
              onChangeEnd: (_) => UiPrefs.save(),
            ),
          ),
        ]),
        Row(children: [
          const SizedBox(width: 70, child: Text('الشفافية')),
          Expanded(
            child: Slider(
              value: UiPrefs.opacity,
              min: 0.15,
              max: 1.0,
              onChanged: (v) {
                UiPrefs.opacity = v;
                UiPrefs.apply();
                setState(() {});
              },
              onChangeEnd: (_) => UiPrefs.save(),
            ),
          ),
        ]),
        TextButton(
          onPressed: () {
            UiPrefs.opacity = 0.94;
            UiPrefs.tone = 0.0;
            UiPrefs.apply();
            UiPrefs.save();
            setState(() {});
          },
          child: const Text('الرجوع للافتراضي'),
        ),
        const Divider(height: 32),
      ]);

  Widget _field(String k, String title, String hint, String where) => Padding(
        padding: const EdgeInsets.only(bottom: 18),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(title, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
          const SizedBox(height: 4),
          Text(where, style: const TextStyle(color: Colors.white54, fontSize: 13)),
          const SizedBox(height: 8),
          TextField(
            controller: _c[k],
            textDirection: TextDirection.ltr,
            decoration: InputDecoration(
              hintText: hint,
              border: const OutlineInputBorder(),
              suffixIcon: IconButton(icon: const Icon(Icons.clear), onPressed: () => setState(() => _c[k]!.clear())),
            ),
          ),
        ]),
      );

  Future<void> _save() async {
    for (final e in _c.entries) {
      await Keys.set(e.key, e.value.text);
    }
    final p = await SharedPreferences.getInstance();
    await p.setString('db', Keys.firebaseUrl); // خدمة التتبع تقراه من هنا
    if (!mounted) return;
    toast(context, 'انحفظ ✅ — أغلق التطبيق وافتحه من جديد عشان يشتغل التتبع بالإعدادات الجديدة', long: true);
    Navigator.pop(context, true);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('المفاتيح والإعدادات')),
      body: ListView(padding: const EdgeInsets.all(18), children: [
        _carSection(),
        _uiSection(),
        const Text(
            'المفاتيح كلها مجانية، وكلها اختيارية ما عدا Firebase للتتبع عن بعد. الصق المفتاح وبس.',
            style: TextStyle(color: Colors.white70, height: 1.6)),
        const SizedBox(height: 18),
        _field('firebase', 'رابط Firebase (للتتبع عن بعد)', 'https://xxxx-default-rtdb.firebaseio.com',
            'console.firebase.google.com ← Realtime Database'),
        _field('opencellid', 'مفتاح OpenCelliD (أبراج الاتصالات)', 'pk.xxxxxxxx', 'opencellid.org ← Sign up ← Access Token'),
        _field('maptiler', 'مفتاح MapTiler (ستلايت دقيق)', 'xxxxxxxxxxxx', 'cloud.maptiler.com ← Account ← API keys'),
        _field('sentinel', 'رقم Sentinel Hub (ستلايت آخر 30 يوم)', 'xxxxxxxx-xxxx-xxxx-...',
            'dataspace.copernicus.eu ← Sentinel Hub ← Configuration Utility'),
        FilledButton.icon(onPressed: _save, icon: const Icon(Icons.save), label: const Text('حفظ')),
      ]),
    );
  }
}
