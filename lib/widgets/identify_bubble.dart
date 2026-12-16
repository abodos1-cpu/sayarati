import 'dart:async';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:maplibre_gl/maplibre_gl.dart' show MapLibreMapController;

import '../services/identify.dart';
import 'ui.dart';

/// حالة «الضغط الذكي»: وين ضغطت، وش تعرّفنا عليه
class IdentifyCtl extends ChangeNotifier {
  Offset? at; // مكان الضغطة على الشاشة
  double? lat, lng;
  List<Hit> hits = [];
  bool loading = false, failed = false;
  int _token = 0;
  Timer? _hide;
  VoidCallback? _onHide;

  bool get visible => at != null;

  void clear() {
    _token++;
    _hide?.cancel();
    final cb = _onHide;
    _onHide = null;
    if (at == null) return;
    at = null;
    hits = [];
    loading = false;
    failed = false;
    notifyListeners();
    cb?.call();
  }

  void _arm(int seconds) {
    _hide?.cancel();
    _hide = Timer(Duration(seconds: seconds), clear);
  }

  Future<void> tap(
    Offset p,
    double la,
    double lo,
    double zoom, {
    MapLibreMapController? mc,
    Point<double>? pt,
    List<Map<String, dynamic>> pins = const [],
    bool towers = false,
    double? carLat,
    double? carLng,
    bool following = false,
    VoidCallback? onHide,
  }) async {
    final prevHide = _onHide;
    final t = ++_token;
    _onHide = onHide;
    at = p;
    lat = la;
    lng = lo;
    hits = [];
    loading = true;
    failed = false;
    notifyListeners();
    final secs = following ? 7 : 12;
    _arm(secs + 8);
    if (prevHide != null && prevHide != onHide) prevHide();

    final local = await Identify.local(la, lo, zoom, pins: pins, towers: towers, carLat: carLat, carLng: carLng);
    if (t != _token) return;
    hits = local;
    notifyListeners();

    final remote = await Identify.remote(la, lo, zoom);
    if (t != _token) return;
    var all = <Hit>[...local];
    if (remote == null) {
      failed = true;
      // بدون نت: نقرأ من الخريطة نفسها
      if (mc != null && pt != null) {
        try {
          final f = await mc.queryRenderedFeatures(pt, [], null);
          if (t != _token) return;
          all.addAll(Identify.fromRendered(f, la, lo));
        } catch (_) {}
      }
    } else {
      all.addAll(remote);
    }
    all.sort((a, b) => a.score.compareTo(b.score));
    // نشيل المكرر (نفس العنوان والتفاصيل)
    final seen = <String>{};
    all = [
      for (final h in all)
        if (seen.add('${h.title}|${h.sub}')) h
    ];
    hits = all;
    loading = false;
    notifyListeners();
    _arm(secs);
  }

  @override
  void dispose() {
    _hide?.cancel();
    super.dispose();
  }
}

/// لافتة صغيرة فوق المكان اللي ضغطت عليه
class IdentifyBubble extends StatelessWidget {
  final IdentifyCtl ctl;
  final VoidCallback onDetails;
  const IdentifyBubble({super.key, required this.ctl, required this.onDetails});

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: ctl,
      builder: (ctx, _) {
        final at = ctl.at;
        if (at == null) return const SizedBox.shrink();
        final mq = MediaQuery.of(ctx);
        const w = 270.0;
        final left = (at.dx - w / 2).clamp(8.0, max(8.0, mq.size.width - w - 8)).toDouble();
        final below = at.dy < mq.padding.top + 150;
        final top = ctl.hits.isEmpty ? null : ctl.hits.first;
        final others = ctl.hits.length - 1;

        Widget body;
        if (top == null) {
          body = Row(mainAxisSize: MainAxisSize.min, children: [
            if (ctl.loading)
              const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2.4, color: Colors.white70))
            else
              const Icon(Icons.help_outline, color: Colors.white70, size: 22),
            const SizedBox(width: 10),
            Flexible(
              child: Text(
                ctl.loading
                    ? 'جاري التعرّف على المكان…'
                    : (ctl.failed ? 'ما قدرت أتعرّف (النت ضعيف) — اضغط للتفاصيل' : 'ما لقيت شي مسجّل هنا — اضغط للتفاصيل'),
                style: const TextStyle(color: Colors.white, fontSize: 14.5, fontWeight: FontWeight.w600),
              ),
            ),
          ]);
        } else {
          body = Row(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.center, children: [
            Container(
              width: 38,
              height: 38,
              decoration: BoxDecoration(color: top.color, shape: BoxShape.circle),
              child: Icon(top.icon, color: Colors.white, size: 22),
            ),
            const SizedBox(width: 10),
            Flexible(
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
                Text(top.title,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(color: Colors.white, fontSize: 16.5, fontWeight: FontWeight.w800)),
                if (top.sub != null)
                  Text(top.sub!,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(color: Colors.white70, fontSize: 12.5)),
                if (others > 0 || ctl.loading)
                  Text(ctl.loading ? 'جاري البحث عن المزيد…' : '+ $others أشياء ثانية هنا',
                      style: const TextStyle(color: Color(0xFF93C5FD), fontSize: 12)),
              ]),
            ),
          ]);
        }

        final card = Material(
          color: UiPrefs.card,
          elevation: 10,
          borderRadius: BorderRadius.circular(16),
          child: InkWell(
            borderRadius: BorderRadius.circular(16),
            onTap: onDetails,
            child: Padding(padding: const EdgeInsets.fromLTRB(10, 9, 10, 9), child: body),
          ),
        );
        final pointer = Icon(below ? Icons.arrow_drop_up : Icons.arrow_drop_down, color: UiPrefs.card, size: 34);
        final col = Column(
          mainAxisSize: MainAxisSize.min,
          children: below ? [pointer, card] : [card, pointer],
        );
        return Positioned(
          left: left,
          width: w,
          top: below ? at.dy + 2 : null,
          bottom: below ? null : mq.size.height - at.dy + 2,
          child: col,
        );
      },
    );
  }
}
