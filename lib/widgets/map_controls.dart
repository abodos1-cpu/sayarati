import 'dart:async';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:maplibre_gl/maplibre_gl.dart';

import '../services/map_config.dart';
import '../services/theme_engine.dart';
import 'map_layers.dart';
import 'ui.dart';

/// الخريطة نفسها: تتغير تلقائياً مع الثيم، وتعيد رسم الطبقات بعد كل تغيير
class SayMap extends StatefulWidget {
  final MapConfig cfg;
  final MapLayers layers;
  final Future<void> Function() onStyleReady;
  final VoidCallback? onUserMove;
  final VoidCallback? onIdle;
  final bool myLocation;
  const SayMap(
      {super.key,
      required this.cfg,
      required this.layers,
      required this.onStyleReady,
      this.onUserMove,
      this.onIdle,
      this.myLocation = false});

  @override
  State<SayMap> createState() => _SayMapState();
}

class _SayMapState extends State<SayMap> {
  String? style;
  String key = '';
  bool loaded = false;
  Timer? guard;

  String _k() => '${widget.cfg.baseId}/${widget.cfg.themeId}';

  @override
  void initState() {
    super.initState();
    widget.cfg.addListener(_changed);
    _resolve();
  }

  @override
  void dispose() {
    widget.cfg.removeListener(_changed);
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
    return Listener(
      behavior: HitTestBehavior.translucent,
      onPointerMove: (_) => widget.onUserMove?.call(),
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
        onCameraIdle: widget.onIdle,
      ),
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
          color: kCard,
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
      ]);
}
