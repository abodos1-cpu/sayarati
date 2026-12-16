import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../services/store.dart';
import 'ui.dart';

/// ضغطة مطولة على الخريطة: حفظ المكان أو الذهاب إليه
Future<void> showPlaceSheet(
  BuildContext context,
  double lat,
  double lng, {
  required Future<void> Function(String name) onSave,
  Pt? from,
  String? title,
  Future<void> Function()? onNavigate,
  String? details,
}) {
  final t = '${lat.toStringAsFixed(5)}, ${lng.toStringAsFixed(5)}';
  String? info;
  if (from != null) {
    final d = meters(from.lat, from.lng, lat, lng);
    info = '${fmtDist(d)} باتجاه ${dirName(bearing(from.lat, from.lng, lat, lng))} من موقعك';
  }
  return openSheet(
    context,
    title ?? 'المكان المحدد',
    Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
      Text('📍 $t', textDirection: TextDirection.ltr, style: const TextStyle(color: Colors.white, fontSize: 17, fontWeight: FontWeight.w700)),
      if (info != null) Padding(padding: const EdgeInsets.only(top: 4), child: Text(info, style: const TextStyle(color: Colors.white70, fontSize: 15))),
      if (details != null)
        Padding(
          padding: const EdgeInsets.only(top: 10),
          child: Text(details, style: const TextStyle(color: Colors.white, fontSize: 15, height: 1.5)),
        ),
      const SizedBox(height: 14),
      Wrap(spacing: 10, runSpacing: 10, children: [
      ActionTile(
          icon: Icons.add_location_alt,
          label: 'حفظ مكان جديد',
          sub: 'تثبّته على الخريطة باسم',
          onTap: () async {
            final name = await ask(context, 'حفظ المكان', 'اسم المكان (مخيم، روضة، بئر…)');
            if (name == null || name.trim().isEmpty) return;
            await onSave(name.trim());
            if (context.mounted) {
              Navigator.pop(context);
              toast(context, 'انحفظ «${name.trim()}» ✅');
            }
          }),
      if (onNavigate != null)
        ActionTile(
            icon: Icons.alt_route,
            label: 'ابدأ الملاحة',
            sub: 'مسار وتعليمات بالعربي',
            active: true,
            onTap: () {
              Navigator.pop(context);
              onNavigate();
            }),
      ActionTile(
          icon: Icons.navigation,
          label: onNavigate != null ? 'خرائط قوقل' : 'الذهاب إلى هنا',
          sub: 'يفتح الملاحة (خرائط قوقل) للمكان',
          onTap: () async {
            Navigator.pop(context);
            final ok = await launchUrl(Uri.parse('google.navigation:q=$lat,$lng'), mode: LaunchMode.externalApplication)
                .catchError((_) => false);
            if (!ok) {
              await launchUrl(Uri.parse('https://www.google.com/maps/dir/?api=1&destination=$lat,$lng'),
                  mode: LaunchMode.externalApplication);
            }
          }),
      ActionTile(
          icon: Icons.copy,
          label: 'نسخ الإحداثيات',
          sub: t,
          onTap: () {
            Clipboard.setData(ClipboardData(text: t));
            Navigator.pop(context);
            toast(context, 'اننسخت الإحداثيات');
          }),
      ]),
    ]),
  );
}
