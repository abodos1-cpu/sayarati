import 'package:flutter/material.dart';

import '../services/map_config.dart';
import '../services/theme_engine.dart';
import 'ui.dart';
import 'update_flow.dart';

/// نافذة «الخرائط»: الثيمات، صور الأقمار، والطبقات
class LayersSheet extends StatelessWidget {
  final MapConfig cfg;
  final List<String> overlays; // الطبقات المتاحة في هذي الشاشة
  final VoidCallback onOffline;
  final VoidCallback onKeys;
  const LayersSheet(
      {super.key, required this.cfg, required this.overlays, required this.onOffline, required this.onKeys});

  static const _info = <String, (String, String)>{
    'trail': ('مساري', 'الخط البرتقالي لطلعتك'),
    'pins': ('كشتاتي', 'الأماكن اللي ثبّتها'),
    'names': ('أسماء البر', 'وديان • فياض • رباض • طعوس • نفود'),
    'towers': ('أبراج الاتصالات', 'تحتاج مفتاح OpenCelliD'),
    'tracks': ('الدروب الترابية', 'تبرز الدروب والخطوط في البر'),
  };

  Widget _h(String t) => Padding(
        padding: const EdgeInsets.only(top: 18, bottom: 10),
        child: Text(t, style: const TextStyle(color: Color(0xFF94A3B8), fontSize: 14, fontWeight: FontWeight.w700)),
      );

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: cfg,
      builder: (_, __) => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        _h('الثيمات'),
        SizedBox(
          height: 118,
          child: ListView(scrollDirection: Axis.horizontal, children: [
            for (final t in ThemeEngine.themes)
              _ThemeCard(t, cfg.baseId == 'theme' && cfg.themeId == t.id, () => cfg.setTheme(t.id)),
          ]),
        ),
        _h('صور الأقمار الصناعية'),
        Wrap(spacing: 10, runSpacing: 10, children: [
          for (final b in BaseMaps.list)
            ChoiceChip(
              selected: cfg.baseId == b.id,
              label: Text(BaseMaps.available(b) ? b.name : '${b.name} 🔒'),
              onSelected: (_) {
                if (BaseMaps.available(b)) {
                  cfg.setBase(b.id);
                } else {
                  toast(context, '${b.hint} — أضفه من «المزيد ← المفاتيح والإعدادات»', long: true);
                }
              },
            ),
        ]),
        _h('الطبقات'),
        for (final o in overlays)
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            activeColor: kAccent,
            title: Text(_info[o]!.$1, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600)),
            subtitle: Text(_info[o]!.$2, style: const TextStyle(color: Colors.white54, fontSize: 13)),
            value: cfg.has(o),
            onChanged: (v) => cfg.setOverlay(o, v),
          ),
        if (overlays.contains('names')) ...[
          const SizedBox(height: 4),
          const Wrap(spacing: 14, runSpacing: 6, children: [
            _Dot('#0369A1', 'وادي'),
            _Dot('#0E7490', 'فياض'),
            _Dot('#15803D', 'روضة / رباض'),
            _Dot('#B45309', 'طعس'),
            _Dot('#C2410C', 'نفود'),
          ]),
        ],
        const SizedBox(height: 18),
        Row(children: [
          Expanded(
            child: FilledButton.tonalIcon(
              onPressed: onOffline,
              icon: const Icon(Icons.download_for_offline),
              label: const Text('تنزيل المنطقة بدون نت'),
            ),
          ),
          const SizedBox(width: 10),
          IconButton.filledTonal(onPressed: onKeys, icon: const Icon(Icons.key), tooltip: 'المفاتيح'),
          const SizedBox(width: 6),
          IconButton.filledTonal(onPressed: () => showUpdateFlow(context), icon: const Icon(Icons.system_update), tooltip: 'تحديث التطبيق'),
        ]),
      ]),
    );
  }
}

class _Dot extends StatelessWidget {
  final String color, label;
  const _Dot(this.color, this.label);
  @override
  Widget build(BuildContext context) => Row(mainAxisSize: MainAxisSize.min, children: [
        Container(width: 11, height: 11, decoration: BoxDecoration(color: hexColor(color), shape: BoxShape.circle)),
        const SizedBox(width: 6),
        Text(label, style: const TextStyle(color: Colors.white70, fontSize: 13)),
      ]);
}

class _ThemeCard extends StatelessWidget {
  final SayTheme t;
  final bool selected;
  final VoidCallback onTap;
  const _ThemeCard(this.t, this.selected, this.onTap);

  @override
  Widget build(BuildContext context) {
    final p = t.p;
    return Padding(
      padding: const EdgeInsetsDirectional.only(end: 12),
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: onTap,
        child: Column(children: [
          Container(
            width: 104,
            height: 76,
            decoration: BoxDecoration(
              color: hexColor(p.land),
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: selected ? kAccent : Colors.white24, width: selected ? 3 : 1),
            ),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(13),
              child: Stack(children: [
                Positioned(
                    left: -10,
                    bottom: -10,
                    child: Container(
                        width: 58,
                        height: 38,
                        decoration: BoxDecoration(color: hexColor(p.water), borderRadius: BorderRadius.circular(20)))),
                Positioned(
                    right: 8,
                    top: 8,
                    child: Container(
                        width: 34,
                        height: 22,
                        decoration: BoxDecoration(color: hexColor(p.wood), borderRadius: BorderRadius.circular(9)))),
                Positioned(
                    left: 6,
                    top: 34,
                    child: Transform.rotate(angle: -0.35, child: Container(width: 100, height: 6, color: hexColor(p.roadMajor)))),
                Positioned(
                    left: 24,
                    top: 12,
                    child: Text('وادي',
                        style: TextStyle(color: hexColor(p.label), fontSize: 12, fontWeight: FontWeight.w800))),
              ]),
            ),
          ),
          const SizedBox(height: 6),
          Text(t.name,
              style: TextStyle(
                  color: selected ? kAccent : Colors.white, fontSize: 14, fontWeight: selected ? FontWeight.w800 : FontWeight.w500)),
        ]),
      ),
    );
  }
}
