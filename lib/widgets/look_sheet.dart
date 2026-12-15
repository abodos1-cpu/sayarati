import 'dart:typed_data';

import 'package:flutter/material.dart';

import '../services/car_icon.dart';
import '../services/tabs_prefs.dart';
import 'ui.dart';

/// المظهر: أيقونة السيارة (شكل/لون/حجم/اتجاه) + غمقان وشفافية الأزرار
class LookSheet extends StatefulWidget {
  const LookSheet({super.key});
  @override
  State<LookSheet> createState() => _LookSheetState();
}

class _LookSheetState extends State<LookSheet> {
  double _hue = 210, _light = .5;
  bool _custom = false;

  @override
  void initState() {
    super.initState();
    CarIcon.ensureLoaded().then((_) {
      if (!mounted) return;
      if (!CarIcon.isPreset) {
        final h = HSLColor.fromColor(CarIcon.parse(CarIcon.colorHex));
        _hue = h.hue;
        _light = h.lightness.clamp(.15, .85).toDouble();
        _custom = true;
      }
      setState(() {});
    });
  }

  Widget _preview(CarModel m, {double h = 84}) {
    final body = CarIcon.bodyColor('#2563EB');
    return FutureBuilder<Uint8List>(
      key: ValueKey('${m.id}-${body.value}-${CarIcon.cone}'),
      future: CarIcon.render(m, body, px: 1),
      builder: (_, s) =>
          s.hasData ? Image.memory(s.data!, height: h, gaplessPlayback: true) : SizedBox(height: h, width: h),
    );
  }

  void _pickCustom() {
    final c = HSLColor.fromAHSL(1, _hue, .75, _light).toColor();
    CarIcon.update(color: CarIcon.toHex(c));
  }

  Widget _title(String t, [String? sub]) => Padding(
        padding: const EdgeInsets.only(top: 14, bottom: 6),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(t, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
          if (sub != null) Text(sub, style: const TextStyle(color: Colors.white54, fontSize: 13)),
        ]),
      );

  @override
  Widget build(BuildContext context) {
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      _title('شكل السيارة', 'اختر شكل يوضح لك نوعها: سيدان، جيب، بكب… أو سهم'),
      SizedBox(
        height: 128,
        child: ListView(scrollDirection: Axis.horizontal, children: [
          for (final m in CarIcon.models)
            GestureDetector(
              onTap: () async {
                await CarIcon.update(model: m.id);
                if (mounted) setState(() {});
              },
              child: Container(
                width: 104,
                margin: const EdgeInsetsDirectional.only(end: 8),
                padding: const EdgeInsets.symmetric(vertical: 6),
                decoration: BoxDecoration(
                  color: Colors.white10,
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(color: CarIcon.modelId == m.id ? Colors.lightBlueAccent : Colors.transparent, width: 2),
                ),
                child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
                  _preview(m),
                  const SizedBox(height: 4),
                  Text(m.name, style: const TextStyle(fontSize: 12)),
                ]),
              ),
            ),
        ]),
      ),
      _title('اللون'),
      Wrap(spacing: 8, runSpacing: 8, children: [
        for (final c in CarIcon.colors)
          GestureDetector(
            onTap: () async {
              _custom = false;
              await CarIcon.update(color: c[0]);
              if (mounted) setState(() {});
            },
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: Colors.white10,
                borderRadius: BorderRadius.circular(20),
                border: Border.all(color: CarIcon.colorHex == c[0] ? Colors.lightBlueAccent : Colors.transparent, width: 2),
              ),
              child: Row(mainAxisSize: MainAxisSize.min, children: [
                if (c[0] != 'auto')
                  Container(
                      width: 16,
                      height: 16,
                      margin: const EdgeInsetsDirectional.only(end: 6),
                      decoration: BoxDecoration(color: CarIcon.parse(c[0]), shape: BoxShape.circle, border: Border.all(color: Colors.white54))),
                Text(c[1], style: const TextStyle(fontSize: 13)),
              ]),
            ),
          ),
        GestureDetector(
          onTap: () {
            setState(() => _custom = true);
            _pickCustom();
          },
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
            decoration: BoxDecoration(
              color: Colors.white10,
              borderRadius: BorderRadius.circular(20),
              border: Border.all(color: _custom ? Colors.lightBlueAccent : Colors.transparent, width: 2),
            ),
            child: const Text('🎨 لون مخصص', style: TextStyle(fontSize: 13)),
          ),
        ),
      ]),
      if (_custom) ...[
        Row(children: [
          const SizedBox(width: 60, child: Text('الدرجة')),
          Expanded(
            child: Slider(
              value: _hue,
              min: 0,
              max: 360,
              onChanged: (v) {
                setState(() => _hue = v);
                _pickCustom();
              },
            ),
          ),
        ]),
        Row(children: [
          const SizedBox(width: 60, child: Text('الفتح')),
          Expanded(
            child: Slider(
              value: _light,
              min: .15,
              max: .85,
              onChanged: (v) {
                setState(() => _light = v);
                _pickCustom();
              },
            ),
          ),
        ]),
      ],
      _title('الحجم والاتجاه'),
      Row(children: [
        const SizedBox(width: 60, child: Text('الحجم')),
        Expanded(
          child: Slider(
            value: CarIcon.size,
            min: .5,
            max: 2.5,
            divisions: 20,
            onChanged: (v) => setState(() => CarIcon.size = v),
            onChangeEnd: (v) => CarIcon.update(sz: v),
          ),
        ),
      ]),
      SwitchListTile(
        contentPadding: EdgeInsets.zero,
        title: const Text('السيارة تدور مع اتجاه المشي'),
        subtitle: const Text('مقدمتها تشاور وين رايح', style: TextStyle(color: Colors.white54)),
        value: CarIcon.rotate,
        onChanged: (v) async {
          await CarIcon.update(rot: v);
          if (mounted) setState(() {});
        },
      ),
      SwitchListTile(
        contentPadding: EdgeInsets.zero,
        title: const Text('شعاع الاتجاه'),
        subtitle: const Text('مثلث ضوء قدّام السيارة يوضح الاتجاه', style: TextStyle(color: Colors.white54)),
        value: CarIcon.cone,
        onChanged: (v) async {
          await CarIcon.update(cn: v);
          if (mounted) setState(() {});
        },
      ),
      const Divider(height: 28),
      _title('غمقان وشفافية الأزرار', 'يتغير مباشرة على الأزرار والبطاقات'),
      Container(
        height: 84,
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
            min: .15,
            max: 1,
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
          UiPrefs.opacity = .94;
          UiPrefs.tone = 0;
          UiPrefs.apply();
          UiPrefs.save();
          setState(() {});
        },
        child: const Text('الرجوع للافتراضي'),
      ),
    ]);
  }
}

/// ترتيب وتفعيل التبويبات السفلية
class TabsSheet extends StatefulWidget {
  const TabsSheet({super.key});
  @override
  State<TabsSheet> createState() => _TabsSheetState();
}

class _TabsSheetState extends State<TabsSheet> {
  @override
  Widget build(BuildContext context) {
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      const Text('فعّل اللي تبيه (حد أقصى 5) ورتّبهم بسحب المقبض. «المزيد» ثابت.',
          style: TextStyle(color: Colors.white60, height: 1.5)),
      const SizedBox(height: 8),
      ReorderableListView(
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        buildDefaultDragHandles: false,
        onReorder: (a, b) async {
          await TabsPrefs.move(a, b);
          if (mounted) setState(() {});
        },
        children: [
          for (var i = 0; i < TabsPrefs.order.length; i++)
            Container(
              key: ValueKey(TabsPrefs.order[i]),
              margin: const EdgeInsets.only(bottom: 6),
              decoration: BoxDecoration(color: Colors.white10, borderRadius: BorderRadius.circular(14)),
              child: ListTile(
                leading: Icon(TabsPrefs.def(TabsPrefs.order[i]).icon),
                title: Text(TabsPrefs.def(TabsPrefs.order[i]).label),
                trailing: Row(mainAxisSize: MainAxisSize.min, children: [
                  Switch(
                    value: TabsPrefs.on.contains(TabsPrefs.order[i]),
                    onChanged: TabsPrefs.order[i] == 'more'
                        ? null
                        : (v) async {
                            final ok = await TabsPrefs.toggle(TabsPrefs.order[i], v);
                            if (!ok && context.mounted) toast(context, 'الحد الأقصى ${TabsPrefs.maxTabs} تبويبات — طفّ واحد أول');
                            if (mounted) setState(() {});
                          },
                  ),
                  ReorderableDragStartListener(index: i, child: const Icon(Icons.drag_handle, color: Colors.white54)),
                ]),
              ),
            ),
        ],
      ),
      TextButton(
        onPressed: () async {
          await TabsPrefs.reset();
          if (mounted) setState(() {});
        },
        child: const Text('الرجوع للترتيب الافتراضي'),
      ),
    ]);
  }
}
