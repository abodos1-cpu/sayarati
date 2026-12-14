import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

const kBg = Color(0xFF0F1720);
const kCard = Color(0xF0162130);
const kAccent = Color(0xFFF97316); // برتقالي رملي

/// مظهر خلفيات الأزرار والبطاقات: الشفافية ودرجة الغمقان (تنحفظ)
class UiPrefs {
  static double opacity = 0.94; // 0.15 شفاف … 1.0 صلب
  static double tone = 0.0; // 0 غامق جداً … 1 رمادي فاتح
  static final rev = ValueNotifier<int>(0);

  static Color get card {
    final base = Color.lerp(const Color(0xFF0A0F16), const Color(0xFF5B6B80), tone)!;
    return base.withOpacity(opacity);
  }

  static Future<void> load() async {
    try {
      final p = await SharedPreferences.getInstance();
      opacity = p.getDouble('ui_opacity') ?? opacity;
      tone = p.getDouble('ui_tone') ?? tone;
    } catch (_) {}
  }

  static Future<void> save() async {
    try {
      final p = await SharedPreferences.getInstance();
      await p.setDouble('ui_opacity', opacity);
      await p.setDouble('ui_tone', tone);
    } catch (_) {}
  }

  static void apply() => rev.value++;
}

/// يعيد بناء الأزرار لما يتغير المظهر
class UiPrefsBuilder extends StatelessWidget {
  final Widget Function(BuildContext, Color) builder;
  const UiPrefsBuilder(this.builder, {super.key});
  @override
  Widget build(BuildContext context) =>
      ValueListenableBuilder<int>(valueListenable: UiPrefs.rev, builder: (c, _, __) => builder(c, UiPrefs.card));
}

Color hexColor(String h) => Color(0xFF000000 | int.parse(h.substring(1), radix: 16));

class GlassCard extends StatelessWidget {
  final Widget child;
  final double? width;
  final EdgeInsets padding;
  const GlassCard({super.key, required this.child, this.width, this.padding = const EdgeInsets.fromLTRB(14, 10, 14, 10)});
  @override
  Widget build(BuildContext context) => UiPrefsBuilder((ctx, card) => Container(
        width: width,
        padding: padding,
        decoration: BoxDecoration(
          color: card,
          borderRadius: BorderRadius.circular(20),
          border: Border.all(color: Colors.white12),
          boxShadow: const [BoxShadow(color: Colors.black45, blurRadius: 24, offset: Offset(0, 8))],
        ),
        child: DefaultTextStyle(style: const TextStyle(color: Colors.white, fontSize: 15), child: child),
      ));
}

class StatusLine extends StatelessWidget {
  final String icon, text;
  const StatusLine(this.icon, this.text, {super.key});
  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 3),
        child: Row(children: [
          Text(icon, style: const TextStyle(fontSize: 16)),
          const SizedBox(width: 8),
          Expanded(child: Text(text, style: const TextStyle(color: Color(0xFFCBD5E1)))),
        ]),
      );
}

/// شريحة صغيرة للحالة
class Chip2 extends StatelessWidget {
  final String text;
  final Color? color;
  const Chip2(this.text, {super.key, this.color});
  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        decoration: BoxDecoration(
            color: (color ?? Colors.white).withOpacity(color == null ? .08 : .25), borderRadius: BorderRadius.circular(20)),
        child: Text(text, style: const TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
      );
}

/// زر دائري جانبي (زوم، موقعي، الطبقات)
class SideBtn extends StatelessWidget {
  final IconData icon;
  final VoidCallback onTap;
  final bool active;
  final String? tip;
  const SideBtn({super.key, required this.icon, required this.onTap, this.active = false, this.tip});
  @override
  Widget build(BuildContext context) {
    final big = MediaQuery.of(context).size.shortestSide >= 500;
    final d = big ? 60.0 : 50.0;
    return UiPrefsBuilder((ctx, card) => Tooltip(
      message: tip ?? '',
      child: Material(
        color: active ? kAccent : card,
        shape: CircleBorder(side: BorderSide(color: Colors.white.withOpacity(.14))),
        elevation: 6,
        child: InkWell(
          customBorder: const CircleBorder(),
          onTap: onTap,
          child: SizedBox(width: d, height: d, child: Icon(icon, color: Colors.white, size: big ? 30 : 25)),
        ),
      ),
    ));
  }
}

/// بلاطة إجراء داخل النوافذ السفلية
class ActionTile extends StatelessWidget {
  final IconData icon;
  final String label;
  final String? sub;
  final VoidCallback onTap;
  final bool active;
  final Color? color;
  const ActionTile(
      {super.key, required this.icon, required this.label, required this.onTap, this.sub, this.active = false, this.color});

  @override
  Widget build(BuildContext context) {
    final bg = active ? (color ?? kAccent) : const Color(0xFF1B2836);
    return Material(
      color: bg,
      borderRadius: BorderRadius.circular(18),
      child: InkWell(
        borderRadius: BorderRadius.circular(18),
        onTap: onTap,
        child: Container(
          width: 150,
          padding: const EdgeInsets.fromLTRB(10, 14, 10, 12),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            Icon(icon, color: Colors.white, size: 30),
            const SizedBox(height: 8),
            Text(label,
                textAlign: TextAlign.center,
                style: const TextStyle(color: Colors.white, fontSize: 15, fontWeight: FontWeight.w700)),
            if (sub != null) ...[
              const SizedBox(height: 3),
              Text(sub!, textAlign: TextAlign.center, style: const TextStyle(color: Colors.white60, fontSize: 12)),
            ],
          ]),
        ),
      ),
    );
  }
}

class NavItem {
  final IconData icon;
  final String label;
  final VoidCallback onTap;
  const NavItem(this.icon, this.label, this.onTap);
}

/// شريط التبويبات السفلي
class SayNavBar extends StatelessWidget {
  final List<NavItem> items;
  const SayNavBar({super.key, required this.items});
  @override
  Widget build(BuildContext context) {
    final big = MediaQuery.of(context).size.shortestSide >= 500;
    return UiPrefsBuilder((ctx, card) => ConstrainedBox(
      constraints: BoxConstraints(maxWidth: big ? 640 : 520),
      child: Container(
        decoration: BoxDecoration(
          color: card,
          borderRadius: BorderRadius.circular(26),
          border: Border.all(color: Colors.white12),
          boxShadow: const [BoxShadow(color: Colors.black54, blurRadius: 26, offset: Offset(0, 8))],
        ),
        padding: const EdgeInsets.symmetric(vertical: 6, horizontal: 6),
        child: Row(children: [
          for (final i in items)
            Expanded(
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: i.onTap,
                child: Padding(
                  padding: EdgeInsets.symmetric(vertical: big ? 12 : 8),
                  child: Column(mainAxisSize: MainAxisSize.min, children: [
                    Icon(i.icon, color: Colors.white, size: big ? 30 : 26),
                    const SizedBox(height: 4),
                    Text(i.label,
                        style: TextStyle(color: Colors.white, fontSize: big ? 15 : 13, fontWeight: FontWeight.w600)),
                  ]),
                ),
              ),
            ),
        ]),
      ),
    ));
  }
}

/// نافذة سفلية موحّدة
Future<void> openSheet(BuildContext context, String title, Widget body) => showModalBottomSheet(
      context: context,
      backgroundColor: kBg,
      isScrollControlled: true,
      useSafeArea: true,
      constraints: const BoxConstraints(maxWidth: 700),
      shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(26))),
      builder: (ctx) => SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(18, 10, 18, 22),
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Center(
              child: Container(
                  width: 44, height: 5, decoration: BoxDecoration(color: Colors.white24, borderRadius: BorderRadius.circular(3))),
            ),
            const SizedBox(height: 12),
            Text(title, style: const TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.bold)),
            const SizedBox(height: 14),
            body,
          ]),
        ),
      ),
    );

void toast(BuildContext context, String msg, {bool long = false}) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(msg), duration: Duration(seconds: long ? 8 : 3)));
}

Future<bool> confirm(BuildContext context, String title, String body) async {
  final r = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: Text(title),
      content: Text(body),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('لا')),
        FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('نعم')),
      ],
    ),
  );
  return r ?? false;
}

Future<String?> ask(BuildContext context, String title, String hint) {
  final c = TextEditingController();
  return showDialog<String>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: Text(title),
      content: TextField(controller: c, autofocus: true, decoration: InputDecoration(hintText: hint)),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('إلغاء')),
        FilledButton(onPressed: () => Navigator.pop(ctx, c.text), child: const Text('حفظ')),
      ],
    ),
  );
}

String fmtDist(double m) => m < 1000 ? '${m.round()} م' : '${(m / 1000).toStringAsFixed(m < 10000 ? 1 : 0)} كم';

String dirName(double b) {
  const names = ['الشمال', 'الشمال الشرقي', 'الشرق', 'الجنوب الشرقي', 'الجنوب', 'الجنوب الغربي', 'الغرب', 'الشمال الغربي'];
  return names[((b + 22.5) % 360 ~/ 45)];
}
