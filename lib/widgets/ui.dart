import 'package:flutter/material.dart';

const kBg = Color(0xFF0F1720);
const kCard = Color(0xF0162130);
const kAccent = Color(0xFFF97316); // برتقالي رملي

class GlassCard extends StatelessWidget {
  final Widget child;
  final double? width;
  const GlassCard({super.key, required this.child, this.width});
  @override
  Widget build(BuildContext context) => Container(
        width: width,
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
        decoration: BoxDecoration(
          color: kCard,
          borderRadius: BorderRadius.circular(20),
          border: Border.all(color: Colors.white12),
          boxShadow: const [BoxShadow(color: Colors.black45, blurRadius: 24, offset: Offset(0, 8))],
        ),
        child: DefaultTextStyle(style: const TextStyle(color: Colors.white, fontSize: 15), child: child),
      );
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

/// زر كبير يناسب اللمس في شاشة السيارة
class BigButton extends StatelessWidget {
  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool active;
  final Color? color;
  const BigButton(
      {super.key, required this.icon, required this.label, required this.onTap, this.active = false, this.color});

  @override
  Widget build(BuildContext context) {
    final big = MediaQuery.of(context).size.shortestSide >= 500;
    final bg = active ? (color ?? kAccent) : kCard;
    return Material(
      color: bg,
      borderRadius: BorderRadius.circular(18),
      elevation: 6,
      child: InkWell(
        borderRadius: BorderRadius.circular(18),
        onTap: onTap,
        child: Container(
          width: big ? 118 : 96,
          height: big ? 92 : 78,
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(18),
            border: Border.all(color: Colors.white12),
          ),
          child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
            Icon(icon, color: Colors.white, size: big ? 32 : 26),
            const SizedBox(height: 6),
            Text(label,
                textAlign: TextAlign.center,
                style: TextStyle(color: Colors.white, fontSize: big ? 15 : 13, fontWeight: FontWeight.w600)),
          ]),
        ),
      ),
    );
  }
}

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
