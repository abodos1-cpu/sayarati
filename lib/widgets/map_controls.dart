import 'dart:async';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:maplibre_gl/maplibre_gl.dart';

import '../services/map_config.dart';
import '../services/theme_engine.dart';
import 'map_layers.dart';
import 'speed_badge.dart';
import 'ui.dart';

/// الخريطة نفسها: تتغير تلقائياً مع الثيم، وتعيد رسم الطبقات بعد كل تغيير
class SayMap extends StatefulWidget {
  final MapConfig cfg;
  final MapLayers layers;
  final Future<void> Function() onStyleReady;
  final VoidCallback? onUserMove;
  final VoidCallback? onIdle;
  final void Function(LatLng)? onLongPress;
  /// ضغطة عادية: (مكان الإصبع على الشاشة، الإحداثيات، نقطة الخريطة)
  final void Function(Offset, LatLng, Point<double>)? onTap;
  final bool myLocation;
  const SayMap(
      {super.key,
      required this.cfg,
      required this.layers,
      required this.onStyleReady,
      this.onUserMove,
      this.onIdle,
      this.onLongPress,
      this.onTap,
      this.myLocation = false});

  @override
  State<SayMap> createState() => _SayMapState();
}

class _SayMapState extends State<SayMap> {
  String? style;
  String key = '';
  bool loaded = false;
  Timer? guard;
  Offset? _down, _lastUp;
  DateTime _upAt = DateTime.fromMillisecondsSinceEpoch(0);

  String _k() => '${widget.cfg.baseId}/${widget.cfg.themeId}/${widget.cfg.styleKey}';

  @override
  void initState() {
    super.initState();
    widget.cfg.addListener(_changed);
    widget.layers.speed.start();
    _resolve();
  }

  @override
  void dispose() {
    widget.cfg.removeListener(_changed);
    widget.layers.speed.stop();
    guard?.cancel();
    super.dispose();
  }

  void _changed() {
    if (_k() != key) _resolve();
  }

  Future<void> _resolve() async {
    key = _k();
    final s = await widget.cfg.style();
    if (!mounted) return;
    loaded = false;
    setState(() => style = s);
    // إذا الستايل ما انحمل خلال 15 ثانية نرجع للثيم الأصلي
    guard?.cancel();
    guard = Timer(const Duration(seconds: 15), () {
      if (!loaded && mounted && style != ThemeEngine.baseUrl) setState(() => style = ThemeEngine.baseUrl);
    });
  }

  @override
  Widget build(BuildContext context) {
    if (style == null) {
      return const ColoredBox(color: kBg, child: Center(child: CircularProgressIndicator()));
    }
    final pad = MediaQuery.of(context).padding;
    return Stack(children: [
      Positioned.fill(
        child: Listener(
          behavior: HitTestBehavior.translucent,
          onPointerDown: (e) => _down = e.position,
          onPointerUp: (e) {
            _lastUp = e.position;
            _upAt = DateTime.now();
          },
          onPointerMove: (e) {
            // حركة بسيطة (رجفة إصبع) ما تعتبر تحريك للخريطة
            final d = _down;
            if (d == null || (e.position - d).distance > 16) widget.onUserMove?.call();
          },
          child: MapLibreMap(
            styleString: style!,
            initialCameraPosition: const CameraPosition(target: LatLng(24.7136, 46.6753), zoom: 11),
            trackCameraPosition: true,
            compassEnabled: false,
            myLocationEnabled: widget.myLocation,
            onMapCreated: widget.layers.attach,
            onStyleLoadedCallback: () async {
              loaded = true;
              await widget.layers.clearAll();
              await widget.onStyleReady();
            },
            onMapLongClick: (_, ll) => widget.onLongPress?.call(ll),
            onMapClick: (pt, ll) {
              final fresh = _lastUp != null && DateTime.now().difference(_upAt).inMilliseconds < 900;
              widget.onTap?.call(fresh ? _lastUp! : Offset(pt.x.toDouble(), pt.y.toDouble()), ll, pt);
            },
            onCameraIdle: widget.onIdle,
          ),
        ),
      ),
      Positioned(left: 10, bottom: pad.bottom + 46 + 96, child: CoordsBadge(layers: widget.layers)),
      Positioned(left: 10, bottom: pad.bottom + 46 + 96 + 52, child: SpeedBadge(g: widget.layers.speed)),
    ]);
  }
}

/// إحداثيات الموقع الحالي (اضغطها تنسخ)
class CoordsBadge extends StatelessWidget {
  final MapLayers layers;
  const CoordsBadge({super.key, required this.layers});

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: layers,
      builder: (_, __) {
        final la = layers.carLat, lo = layers.carLng;
        if (la == null || lo == null) return const SizedBox.shrink();
        final t = '${la.toStringAsFixed(5)}, ${lo.toStringAsFixed(5)}';
        return Material(
          color: UiPrefs.card,
          borderRadius: BorderRadius.circular(14),
          child: InkWell(
            borderRadius: BorderRadius.circular(14),
            onTap: () {
              Clipboard.setData(ClipboardData(text: t));
              toast(context, 'اننسخت الإحداثيات: $t');
            },
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              child: Text('📍 $t',
                  textDirection: TextDirection.ltr,
                  style: const TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
            ),
          ),
        );
      },
    );
  }
}

/// بوصلة في الأعلى: تدور مع الخريطة، واضغطها ترجّع الشمال فوق
class CompassButton extends StatelessWidget {
  final MapLayers layers;
  const CompassButton({super.key, required this.layers});

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: layers,
      builder: (_, __) {
        final b = layers.c?.cameraPosition?.bearing ?? 0;
        return Material(
          color: UiPrefs.card,
          elevation: 6,
          shape: CircleBorder(side: BorderSide(color: Colors.white.withOpacity(.16))),
          child: InkWell(
            customBorder: const CircleBorder(),
            onTap: () => layers.c?.animateCamera(CameraUpdate.bearingTo(0)),
            child: SizedBox(
              width: 66,
              height: 66,
              child: Stack(alignment: Alignment.center, children: [
                Transform.rotate(
                  angle: -b * pi / 180,
                  child: Stack(alignment: Alignment.center, children: [
                    CustomPaint(size: const Size(46, 46), painter: _Needle()),
                    const Align(
                      alignment: Alignment.topCenter,
                      child: Padding(
                        padding: EdgeInsets.only(top: 3),
                        child: Text('ش', style: TextStyle(color: Color(0xFFEF4444), fontSize: 13, fontWeight: FontWeight.w900)),
                      ),
                    ),
                  ]),
                ),
              ]),
            ),
          ),
        );
      },
    );
  }
}

class _Needle extends CustomPainter {
  @override
  void paint(Canvas canvas, Size s) {
    final cx = s.width / 2, cy = s.height / 2;
    final north = Path()
      ..moveTo(cx, cy - 17)
      ..lineTo(cx - 7, cy)
      ..lineTo(cx + 7, cy)
      ..close();
    final south = Path()
      ..moveTo(cx, cy + 17)
      ..lineTo(cx - 7, cy)
      ..lineTo(cx + 7, cy)
      ..close();
    canvas.drawPath(north, Paint()..color = const Color(0xFFEF4444));
    canvas.drawPath(south, Paint()..color = Colors.white70);
  }

  @override
  bool shouldRepaint(covariant CustomPainter old) => false;
}

/// أزرار الزوم + و −
class ZoomButtons extends StatelessWidget {
  final MapLayers layers;
  const ZoomButtons({super.key, required this.layers});
  @override
  Widget build(BuildContext context) => Column(mainAxisSize: MainAxisSize.min, children: [
        SideBtn(icon: Icons.add, tip: 'تقريب', onTap: () => layers.c?.animateCamera(CameraUpdate.zoomIn())),
        const SizedBox(height: 10),
        SideBtn(icon: Icons.remove, tip: 'تبعيد', onTap: () => layers.c?.animateCamera(CameraUpdate.zoomOut())),
        const SizedBox(height: 10),
        AnimatedBuilder(
          animation: layers,
          builder: (_, __) {
            final on = (layers.c?.cameraPosition?.tilt ?? 0) > 5;
            return SideBtn(
                icon: Icons.view_in_ar,
                tip: '3D',
                active: on,
                onTap: () => layers.c?.animateCamera(CameraUpdate.tiltTo(on ? 0 : 60)));
          },
        ),
      ]);
}
