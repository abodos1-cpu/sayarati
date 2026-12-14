import 'package:flutter/material.dart';

import '../services/speed.dart';
import 'ui.dart';

/// لوحة السرعة: حد الطريق (لو معروف) + سرعتك الحالية. تحمر إذا تجاوزت.
class SpeedBadge extends StatelessWidget {
  final SpeedGuard g;
  const SpeedBadge({super.key, required this.g});

  Future<void> _edit(BuildContext context) async {
    final v = await ask(context, 'حد التنبيه العام (كم/س)',
        'يُستخدم لما ما يكون للطريق حد مسجل. الحالي: ${g.fallback}');
    final n = int.tryParse((v ?? '').trim());
    if (n != null) await g.setFallback(n);
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: g,
      builder: (_, __) {
        if (g.speed < 5 && g.camDist == null) return const SizedBox.shrink();
        final over = g.over;
        return GestureDetector(
          onTap: () => _edit(context),
          child: Row(mainAxisSize: MainAxisSize.min, children: [
            if (g.limit != null)
              Container(
                width: 46,
                height: 46,
                margin: const EdgeInsetsDirectional.only(end: 8),
                alignment: Alignment.center,
                decoration: BoxDecoration(
                    color: Colors.white, shape: BoxShape.circle, border: Border.all(color: const Color(0xFFDC2626), width: 5)),
                child: Text('${g.limit}',
                    style: const TextStyle(color: Colors.black, fontSize: 17, fontWeight: FontWeight.w900)),
              ),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
              decoration: BoxDecoration(
                  color: over ? const Color(0xFFDC2626) : UiPrefs.card, borderRadius: BorderRadius.circular(16)),
              child: Column(mainAxisSize: MainAxisSize.min, children: [
                Text('${g.speed}', style: const TextStyle(color: Colors.white, fontSize: 24, fontWeight: FontWeight.w900)),
                Text(g.camDist != null ? '📷 ${g.camDist!.round()} م' : 'كم/س',
                    style: const TextStyle(color: Colors.white70, fontSize: 12)),
              ]),
            ),
          ]),
        );
      },
    );
  }
}
