import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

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
