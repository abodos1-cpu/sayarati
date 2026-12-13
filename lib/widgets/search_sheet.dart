import 'dart:async';

import 'package:flutter/material.dart';

import '../services/routing.dart';
import 'ui.dart';

/// بحث بالاسم + اختصارات لأقرب خدمة
Future<void> showSearchSheet(
  BuildContext context, {
  required Future<(double, double)?> Function() origin,
  required void Function(Place) onPick,
}) =>
    openSheet(context, 'بحث', _SearchBody(origin: origin, onPick: onPick));

class _SearchBody extends StatefulWidget {
  final Future<(double, double)?> Function() origin;
  final void Function(Place) onPick;
  const _SearchBody({required this.origin, required this.onPick});
  @override
  State<_SearchBody> createState() => _SearchBodyState();
}

class _SearchBodyState extends State<_SearchBody> {
  final ctl = TextEditingController();
  List<Place> results = [];
  bool loading = false;
  String? msg;

  Timer? _deb;
  int _seq = 0;

  @override
  void dispose() {
    _deb?.cancel();
    ctl.dispose();
    super.dispose();
  }

  void _typing(String _) {
    _deb?.cancel();
    _deb = Timer(const Duration(milliseconds: 700), () => _text(hide: false));
  }

  Future<void> _text({bool hide = true}) async {
    final q = ctl.text.trim();
    if (q.length < 2) return;
    final my = ++_seq;
    if (hide) FocusScope.of(context).unfocus();
    setState(() {
      loading = true;
      msg = null;
    });
    try {
      final o = await widget.origin();
      final r = await Geo.search(q, lat: o?.$1, lng: o?.$2);
      if (!mounted || my != _seq) return;
      setState(() {
        results = r;
        msg = r.isEmpty ? 'ما لقينا «$q». جرب اسم ثاني أو اسم الحي/المدينة معه' : null;
      });
    } catch (_) {
      if (mounted) setState(() => msg = 'تعذّر البحث — تأكد من النت');
    }
    if (mounted && my == _seq) setState(() => loading = false);
  }

  Future<void> _cat(Cat c) async {
    FocusScope.of(context).unfocus();
    setState(() {
      loading = true;
      msg = null;
      results = [];
    });
    try {
      final o = await widget.origin();
      if (o == null) {
        if (mounted) setState(() => msg = 'ما قدرنا نحدد موقعك — فعّل الـ GPS');
      } else {
        final r = await Nearby.find(c, o.$1, o.$2);
        if (!mounted) return;
        setState(() {
          results = r;
          msg = r.isEmpty ? 'ما لقينا ${c.label} قريبة (الخريطة المفتوحة ممكن ناقصة هنا)' : null;
        });
      }
    } catch (_) {
      if (mounted) setState(() => msg = 'تعذّر البحث — تأكد من النت');
    }
    if (mounted) setState(() => loading = false);
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.of(context).viewInsets.bottom),
      child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
        TextField(
          controller: ctl,
          textInputAction: TextInputAction.search,
          onChanged: _typing,
          onSubmitted: (_) => _text(),
          decoration: InputDecoration(
            hintText: 'ابحث عن مكان أو حي أو مدينة…',
            suffixIcon: IconButton(icon: const Icon(Icons.search), onPressed: _text),
          ),
        ),
        const SizedBox(height: 12),
        Wrap(spacing: 8, runSpacing: 8, children: [
          for (final c in kCats)
            ActionChip(label: Text('${c.icon} ${c.label}'), onPressed: () => _cat(c)),
        ]),
        const SizedBox(height: 10),
        if (loading) const Padding(padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator())),
        if (msg != null) Padding(padding: const EdgeInsets.all(8), child: Text(msg!, style: const TextStyle(color: Colors.white70))),
        for (final p in results)
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Text(p.icon, style: const TextStyle(fontSize: 26)),
            title: Text(p.name, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600)),
            subtitle: Text(p.dist != null ? fmtDist(p.dist!) : p.sub, style: const TextStyle(color: Colors.white60)),
            onTap: () {
              Navigator.pop(context);
              widget.onPick(p);
            },
          ),
      ]),
    );
  }
}
