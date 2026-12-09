import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'ui.dart';

/// لوحة «الأقمار»: كم قمر متصل من كل نظام
class GnssSheet extends StatelessWidget {
  final int? accuracy;
  const GnssSheet({super.key, this.accuracy});

  static const _channel = EventChannel('sayarati/gnss');
  static const _names = {
    'GPS': '🇺🇸 GPS',
    'GLONASS': '🇷🇺 GLONASS',
    'Galileo': '🇪🇺 Galileo',
    'BeiDou': '🇨🇳 BeiDou',
    'QZSS': '🇯🇵 QZSS',
    'SBAS': '📡 SBAS (تصحيح)',
  };

  static void show(BuildContext context, int? accuracy) => showModalBottomSheet(
        context: context,
        backgroundColor: kBg,
        builder: (_) => GnssSheet(accuracy: accuracy),
      );

  @override
  Widget build(BuildContext context) {
    return StreamBuilder(
      stream: _channel.receiveBroadcastStream(),
      builder: (context, snap) {
        final d = snap.data is Map ? snap.data as Map : const {};
        final seen = (d['seen'] as Map?) ?? const {};
        final used = (d['used'] as Map?) ?? const {};
        final totalUsed = used.values.fold<int>(0, (a, b) => a + (b as int));
        return Padding(
          padding: const EdgeInsets.all(20),
          child: DefaultTextStyle(
            style: const TextStyle(color: Colors.white, fontSize: 16),
            child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
              const Text('🛰️ الأقمار الصناعية', style: TextStyle(fontSize: 22, fontWeight: FontWeight.bold)),
              const SizedBox(height: 6),
              Text(
                d['error'] ??
                    (seen.isEmpty
                        ? 'يدوّر على الأقمار… (اطلع لمكان مكشوف)'
                        : 'مستخدم $totalUsed قمر${accuracy != null ? ' • الدقة: $accuracy م' : ''}'
                            '${d['dual'] == true ? ' • تردد مزدوج ✅' : ''}'),
                style: const TextStyle(color: Color(0xFFCBD5E1)),
              ),
              const SizedBox(height: 14),
              for (final k in _names.keys)
                if (seen.containsKey(k))
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 5),
                    child: Row(children: [
                      SizedBox(width: 170, child: Text(_names[k]!)),
                      Expanded(
                        child: LinearProgressIndicator(
                          value: ((used[k] ?? 0) as int) / ((seen[k] as int).clamp(1, 99)),
                          minHeight: 10,
                          borderRadius: BorderRadius.circular(6),
                          color: kAccent,
                          backgroundColor: Colors.white12,
                        ),
                      ),
                      const SizedBox(width: 10),
                      Text('${used[k] ?? 0}/${seen[k]}'),
                    ]),
                  ),
              if (seen.isNotEmpty && seen.length <= 2)
                const Padding(
                  padding: EdgeInsets.only(top: 10),
                  child: Text('شريحة GPS في هذا الجهاز تدعم أنظمة محدودة — هذا حد الجهاز نفسه',
                      style: TextStyle(color: Color(0xFF94A3B8), fontSize: 13)),
                ),
            ]),
          ),
        );
      },
    );
  }
}
