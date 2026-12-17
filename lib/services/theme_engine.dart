import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import 'keys.dart';
import 'store.dart';

/// ألوان ثيم
class Palette {
  final String land, water, wood, grass, sand, building, road, roadMajor, casing, label, halo;
  const Palette(this.land, this.water, this.wood, this.grass, this.sand, this.building, this.road,
      this.roadMajor, this.casing, this.label, this.halo);
}

class SayTheme {
  final String id, name;
  final Palette p;
  final bool relief; // تظليل تضاريس (جبال ووديان) من بيانات ارتفاعات مجانية
  final String? wadi; // لون الشعاب والأودية (خطوط أوضح) — للثيم الصحراوي
  final bool peaks; // رمز ▲ قبل أسماء الجبال
  const SayTheme(this.id, this.name, this.p, {this.relief = false, this.wadi, this.peaks = false});
}

/// ثيمات «سيارتي»: نفس بيانات الخريطة المفتوحة (OpenStreetMap) بألوان مختلفة.
/// كلها على نفس الأساس، فتنزيل المنطقة بدون نت مرة وحدة يخدم كل الثيمات.
class ThemeEngine {
  static const baseUrl = 'https://tiles.openfreemap.org/styles/liberty';

  static const themes = <SayTheme>[
    SayTheme('desert', 'صحراء سعودية',
        Palette('#F5F2EB', '#8FC1D4', '#CFD6A8', '#DDE3BF', '#E6D5B8', '#D9CDB5', '#FFFFFF', '#F2C879', '#C9B58E', '#3E2F1C', '#FFFFFF'),
        relief: true, wadi: '#4DB8D1', peaks: true),
    SayTheme('sand', 'رمال',
        Palette('#F3E6C8', '#8FC1D4', '#B9C98C', '#CFDBA4', '#EAD7A5', '#E2CFA3', '#FFF9EA', '#F6C26B', '#C9A66B', '#5B3A1A', '#FFF3D6')),
    SayTheme('night', 'ليلي',
        Palette('#111A24', '#0B3954', '#14301F', '#173524', '#2A2A22', '#1C2733', '#3B4A5A', '#5B7089', '#1B2530', '#E5E7EB', '#0F1720')),
    SayTheme('oasis', 'واحة',
        Palette('#EAF2DF', '#7BB8D6', '#6FAF6A', '#A8D08D', '#E6DDB5', '#D9E4C8', '#FFFFFF', '#F4D77B', '#BFCFA6', '#1F3D1F', '#F4FAEC')),
    SayTheme('topo', 'طبوغرافي',
        Palette('#E9E1CF', '#9CC3D5', '#A9B98B', '#C5CFA1', '#E0CF9F', '#D8CDB4', '#F7EBD2', '#E3A857', '#B07A3A', '#4A3B2A', '#F3EBDA')),
    SayTheme('osmand', 'بر وجبال',
        Palette('#F4F1E8', '#8DB9E0', '#C8D7A8', '#D9E4B8', '#EFE3C0', '#E0D8C8', '#FFFFFF', '#F2D16B', '#BDB39A', '#3B2F6B', '#FFFFFF')),
    SayTheme('relief', 'تضاريس',
        Palette('#EFE9DA', '#8DB9E0', '#C3D3A0', '#D5E0B2', '#EADDB4', '#DDD3BE', '#FFFFFF', '#EFC96A', '#B8AC90', '#3A2B5C', '#FFFFFF'),
        relief: true),
    SayTheme('bar', 'البر والمسميات',
        Palette('#EFE9DA', '#8DB9E0', '#C3D3A0', '#D5E0B2', '#EADDB4', '#DDD3BE', '#FFFFFF', '#EFC96A', '#B8AC90', '#3A2B5C', '#FFFFFF'),
        relief: true),
    SayTheme('clear', 'طريق واضح',
        Palette('#F4F4EE', '#5BA3E0', '#9BCB7A', '#BFE0A0', '#F0E2A8', '#E4E0D6', '#FFFFFF', '#FFB300', '#7A6A3A', '#000000', '#FFFFFF')),
  ];

  static SayTheme byId(String id) => themes.firstWhere((t) => t.id == id, orElse: () => themes.first);

  /// يرجّع ستايل الخريطة (JSON) بألوان الثيم.
  /// إذا ما فيه نت يستخدم آخر نسخة محفوظة، وإذا ما فيه شي يرجع للثيم الأصلي.
  static Future<String> style(String themeId, {Set<String> opts = const {}}) async {
    final t = byId(themeId);
    final tag = (opts.toList()..sort()).join('-');
    final cache = 'style_${t.id}${tag.isEmpty ? '' : '_$tag'}.json';
    try {
      final r = await http.get(Uri.parse(baseUrl)).timeout(const Duration(seconds: 10));
      if (r.statusCode == 200) {
        final map = jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
        final styled = _apply(map, t.p, borders: opts.contains('borders'), wadi: t.wadi, peaks: t.peaks);
        if (t.relief || opts.contains('relief')) _addRelief(styled);
        if (opts.contains('contours')) _addContours(styled);
        final out = jsonEncode(styled);
        try {
          await (await FileStore.file(cache)).writeAsString(out);
        } catch (_) {}
        return out;
      }
    } catch (_) {}
    try {
      final f = await FileStore.file(cache);
      if (await f.exists()) {
        final s = await f.readAsString();
        if (s.isNotEmpty) return s;
      }
    } catch (_) {}
    return baseUrl;
  }

  static bool _has(String id, List<String> words) => words.any(id.contains);

  /// يكبّر قيم عرض الخط (رقم أو interpolate/step) بمعامل
  static dynamic _scaleWidth(dynamic w, double k) {
    try {
      if (w is num) return w * k;
      if (w is List && w.isNotEmpty && (w[0] == 'interpolate' || w[0] == 'interpolate-hcl' || w[0] == 'interpolate-lab')) {
        final out = List<dynamic>.from(w);
        for (var i = 4; i < out.length; i += 2) {
          if (out[i] is num) out[i] = (out[i] as num) * k;
        }
        return out;
      }
      if (w is List && w.isNotEmpty && w[0] == 'step') {
        final out = List<dynamic>.from(w);
        if (out.length > 2 && out[2] is num) out[2] = (out[2] as num) * k;
        for (var i = 4; i < out.length; i += 2) {
          if (out[i] is num) out[i] = (out[i] as num) * k;
        }
        return out;
      }
    } catch (_) {}
    return w;
  }

  /// الشوارع تظهر من زوم أبعد وأوضح
  static void _tuneRoad(Map<String, dynamic> l, Map<String, dynamic> paint, String id) {
    try {
      if (!_has(id, ['road_', 'bridge_', 'tunnel_', 'highway'])) return;
      if (_has(id, ['rail', 'aeroway', 'ferry', 'cablecar', 'boundary'])) return;
      final cap = _has(id, ['motorway', 'trunk', 'primary'])
          ? 5.0
          : _has(id, ['secondary', 'tertiary'])
              ? 8.5
              : 11.0;
      final mz = l['minzoom'];
      if (mz is num && mz > cap) l['minzoom'] = cap;
      if (paint['line-width'] != null) paint['line-width'] = _scaleWidth(paint['line-width'], 1.25);
    } catch (_) {}
  }

  /// المعالم (محطات، مدارس، مطاعم…) وأسماء الشوارع: تظهر من زوم أبعد، وحجمها يكبر ويصغر مع الزوم
  static void _tuneSymbol(Map<String, dynamic> l, Map<String, dynamic> layout, String id) {
    try {
      if (_has(id, ['poi'])) {
        final cap = _has(id, ['transit', 'r1']) ? 11.5 : _has(id, ['r7']) ? 12.5 : 13.0;
        final mz = l['minzoom'];
        if (mz is! num || mz > cap) l['minzoom'] = cap;
        layout['text-size'] = [
          'interpolate', ['linear'], ['zoom'], 11, 9.5, 14, 12.0, 17, 14.5, 19, 16.5
        ];
        layout['icon-size'] = [
          'interpolate', ['linear'], ['zoom'], 11, 0.6, 14, 0.9, 17, 1.1, 19, 1.3
        ];
        layout['text-optional'] = true; // إذا زحمة: الأيقونة تبقى والاسم يختفي
      } else if (_has(id, ['highway-name', 'road-name', 'road_name', 'street'])) {
        final cap = _has(id, ['major', 'motorway', 'trunk', 'primary']) ? 11.0 : 13.0;
        final mz = l['minzoom'];
        if (mz is! num || mz > cap) l['minzoom'] = cap;
        layout['text-size'] = [
          'interpolate', ['linear'], ['zoom'], 11, 9.0, 14, 11.5, 17, 14.0, 19, 16.0
        ];
      }
    } catch (_) {}
  }

  /// يضيف تظليل تضاريس (يبين الجبال والشعاب والوديان) من بيانات ارتفاعات مجانية
  static void _addRelief(Map<String, dynamic> style) {
    try {
      final sources = Map<String, dynamic>.from(style['sources'] as Map);
      sources['say-dem'] = {
        'type': 'raster-dem',
        'tiles': ['https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png'],
        'tileSize': 256,
        'maxzoom': 14,
        'encoding': 'terrarium',
        'attribution': 'Terrain: Mapzen / AWS Terrain Tiles',
      };
      style['sources'] = sources;
      final layers = style['layers'] as List;
      var idx = layers.indexWhere((l) => l['type'] == 'line' || l['type'] == 'symbol');
      if (idx < 0) idx = layers.length;
      layers.insert(idx, {
        'id': 'say-hillshade',
        'type': 'hillshade',
        'source': 'say-dem',
        'paint': {
          'hillshade-exaggeration': 0.65,
          'hillshade-shadow-color': '#5A4A32',
          'hillshade-highlight-color': '#FFFFFF',
          'hillshade-accent-color': '#8A7A5A',
        },
      });
    } catch (_) {}
  }

  /// خطوط الكنتور: نمزج خريطة OpenTopoMap (فيها كنتور وتظليل) بشفافية فوق الثيم، والأسماء تبقى فوقها
  static void _addContours(Map<String, dynamic> style) {
    try {
      final sources = Map<String, dynamic>.from(style['sources'] as Map);
      sources['say-topo'] = {
        'type': 'raster',
        'tiles': ['https://tile.opentopomap.org/{z}/{x}/{y}.png'],
        'tileSize': 256,
        'maxzoom': 17,
        'attribution': '© OpenStreetMap contributors, SRTM | OpenTopoMap (CC-BY-SA)',
      };
      style['sources'] = sources;
      final layers = style['layers'] as List;
      var idx = layers.indexWhere((l) => l['type'] == 'symbol');
      if (idx < 0) idx = layers.length;
      layers.insert(idx, {
        'id': 'say-contours',
        'type': 'raster',
        'source': 'say-topo',
        'paint': {'raster-opacity': 0.55},
      });
    } catch (_) {}
  }

  static Map<String, dynamic> _apply(Map<String, dynamic> style, Palette p,
      {bool borders = false, String? wadi, bool peaks = false}) {
    try {
      final layers = style['layers'] as List;
      for (final raw in layers) {
        final l = raw as Map<String, dynamic>;
        final id = (l['id'] as String).toLowerCase();
        final type = l['type'] as String;
        final paint = Map<String, dynamic>.from((l['paint'] as Map?) ?? {});
        final layout = Map<String, dynamic>.from((l['layout'] as Map?) ?? {});
        if (_has(id, ['peak'])) l['minzoom'] = 9; // أسماء الجبال تظهر من بدري

        if (type == 'background') {
          paint['background-color'] = p.land;
        } else if (type == 'fill') {
          if (_has(id, ['water'])) {
            paint['fill-color'] = p.water;
          } else if (_has(id, ['building'])) {
            paint['fill-color'] = p.building;
          } else if (_has(id, ['wood', 'forest'])) {
            paint['fill-color'] = p.wood;
          } else if (_has(id, ['park', 'grass', 'scrub', 'farm', 'garden', 'pitch', 'wetland'])) {
            paint['fill-color'] = p.grass;
          } else if (_has(id, ['sand', 'desert', 'beach'])) {
            paint['fill-color'] = p.sand;
          }
        } else if (type == 'line') {
          _tuneRoad(l, paint, id);
          if (borders && _has(id, ['boundary'])) {
            paint['line-color'] = '#7E22CE'; // الحدود بلون بنفسجي بارز
            paint['line-width'] = 1.8;
            paint['line-opacity'] = 0.9;
          } else if (_has(id, ['waterway', 'river', 'stream', 'canal'])) {
            paint['line-color'] = wadi ?? p.water;
            if (wadi != null) {
              // الشعاب والأودية: خط أسمك وأوضح
              paint['line-width'] = [
                'interpolate',
                ['linear'],
                ['zoom'],
                8,
                1.4,
                12,
                2.4,
                16,
                4
              ];
              paint['line-opacity'] = 0.95;
            }
          } else if (_has(id, ['rail', 'aeroway', 'boundary', 'ferry', 'cablecar'])) {
            // نتركها
          } else if (_has(id, ['casing'])) {
            paint['line-color'] = p.casing;
          } else if (_has(id, ['track'])) {
            paint['line-color'] = '#B45309'; // الدروب الترابية بني واضح
          } else if (_has(id, ['motorway', 'trunk', 'primary'])) {
            paint['line-color'] = p.roadMajor;
          } else if (_has(id, ['road', 'highway', 'secondary', 'tertiary', 'minor', 'service', 'path', 'track', 'bridge', 'tunnel'])) {
            paint['line-color'] = p.road;
          }
        } else if (type == 'symbol' && layout['text-field'] != null) {
          paint['text-color'] = p.label;
          paint['text-halo-color'] = p.halo;
          paint['text-halo-width'] = 3; // هالة سميكة عشان الاسم يبين فوق التضاريس
          paint['text-halo-blur'] = 0.4;
          // الأسماء بالعربي أولاً (شعاب، جبال، طرق…) وإلا الاسم المحلي
          if (!_has(id, ['housenumber', 'shield', 'ref'])) {
            final name = [
              'coalesce',
              ['get', 'name:ar'],
              ['get', 'name']
            ];
            layout['text-field'] = (peaks && _has(id, ['peak'])) ? ['concat', '▲ ', name] : name;
          }
          _tuneSymbol(l, layout, id);
        }
        l['paint'] = paint;
        l['layout'] = layout;
      }
    } catch (_) {
      // أي مشكلة: نرجع الستايل زي ما هو
    }
    return style;
  }
}

/// خرائط الأقمار الصناعية (صور)
class BaseMap {
  final String id, name, hint;
  final String? keyName; // null = ما يحتاج مفتاح
  final String? url; // للخرائط اللي يضيفها المستخدم
  final int maxzoom;
  const BaseMap(this.id, this.name, this.hint, [this.keyName, this.url, this.maxzoom = 19]);
  bool get custom => url != null;
}

class BaseMaps {
  static const builtin = <BaseMap>[
    BaseMap('esri', 'ستلايت', 'بدون مفتاح'),
    BaseMap('esrimax', 'ستلايت أقصى دقة', 'بدون مفتاح'),
    BaseMap('clarity', 'ستلايت Clarity', 'بدون مفتاح'),
    BaseMap('eox', 'سنتينل-2 (أحدث تجميع)', 'بدون مفتاح'),
    BaseMap('opentopo', 'طبوغرافي بخطوط كنتور', 'بدون مفتاح'),
    BaseMap('nasa', 'ناسا آخر يوم (NOAA-21)', 'بدون مفتاح'),
    BaseMap('nasamodis', 'ناسا آخر يوم (NOAA-20)', 'بدون مفتاح'),
    BaseMap('maptiler', 'ستلايت دقيق', 'يحتاج مفتاح MapTiler', 'maptiler'),
    BaseMap('hybrid', 'ستلايت + أسماء', 'يحتاج مفتاح MapTiler', 'maptiler'),
    BaseMap('sentinel', 'ستلايت آخر 30 يوم', 'يحتاج مفتاح Copernicus', 'sentinel'),
  ];

  static List<BaseMap> custom = [];
  static List<BaseMap> get list => [...builtin, ...custom];

  static Future<void> loadCustom() async {
    try {
      final p = await SharedPreferences.getInstance();
      final raw = jsonDecode(p.getString('custom_maps') ?? '[]') as List;
      custom = [
        for (final m in raw)
          BaseMap('${m['id']}', '${m['name']}', 'خريطة أضفتها', null, '${m['url']}', (m['maxzoom'] as num?)?.toInt() ?? 19)
      ];
    } catch (_) {
      custom = [];
    }
  }

  static Future<void> _saveCustom() async {
    final p = await SharedPreferences.getInstance();
    await p.setString(
        'custom_maps',
        jsonEncode([
          for (final b in custom) {'id': b.id, 'name': b.name, 'url': b.url, 'maxzoom': b.maxzoom}
        ]));
  }

  /// يضيف خريطة: رابط صور فيه {z}/{x}/{y} أو رابط ستايل vector (style.json)
  static Future<BaseMap> addCustom(String name, String url, {int maxzoom = 19}) async {
    final b = BaseMap('c${DateTime.now().millisecondsSinceEpoch}', name, 'خريطة أضفتها', null, url, maxzoom);
    custom = [...custom, b];
    await _saveCustom();
    return b;
  }

  static Future<void> removeCustom(String id) async {
    custom = custom.where((b) => b.id != id).toList();
    await _saveCustom();
  }

  static bool available(BaseMap b) {
    if (b.keyName == null) return true;
    return Keys.isSet(b.keyName == 'maptiler' ? Keys.mapTiler : Keys.sentinel);
  }

  /// يسأل خدمة Copernicus عن أسماء الطبقات ويختار طبقة الألوان الطبيعية (الاسم يختلف حسب القالب)
  static Future<String> _sentinelLayer() async {
    try {
      final r = await http
          .get(Uri.parse('https://sh.dataspace.copernicus.eu/ogc/wmts/${Keys.sentinel}?REQUEST=GetCapabilities&SERVICE=WMTS'))
          .timeout(const Duration(seconds: 10));
      if (r.statusCode == 200) {
        final names = <String>[];
        for (final m in RegExp(r'<Layer>[\s\S]*?</Layer>').allMatches(utf8.decode(r.bodyBytes))) {
          final id = RegExp(r'<ows:Identifier>([^<]+)</ows:Identifier>').firstMatch(m.group(0)!)?.group(1);
          if (id != null) names.add(id.trim());
        }
        for (final n in names) {
          final l = n.toLowerCase();
          if (RegExp(r'true[-_ ]?colou?r').hasMatch(l) && !l.contains('false')) return n;
        }
        if (names.isNotEmpty) return names.first;
      }
    } catch (_) {}
    return 'TRUE_COLOR';
  }

  static const _glyphs = 'https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf';

  static String _raster(String id, String tiles, String attribution, {int maxzoom = 19, int minzoom = 0}) => jsonEncode({
        'version': 8,
        'glyphs': _glyphs,
        'sources': {
          id: {'type': 'raster', 'tiles': [tiles], 'tileSize': 256, 'minzoom': minzoom, 'maxzoom': maxzoom, 'attribution': attribution}
        },
        'layers': [
          {
            'id': id,
            'type': 'raster',
            'source': id,
            'paint': {'raster-resampling': 'linear', 'raster-fade-duration': 150}
          }
        ],
      });

  static Future<Map<String, dynamic>?> _libertyRaw() async {
    const cache = 'style_liberty_raw.json';
    try {
      final r = await http.get(Uri.parse(ThemeEngine.baseUrl)).timeout(const Duration(seconds: 8));
      if (r.statusCode == 200) {
        final s = utf8.decode(r.bodyBytes);
        try {
          await (await FileStore.file(cache)).writeAsString(s);
        } catch (_) {}
        return jsonDecode(s) as Map<String, dynamic>;
      }
    } catch (_) {}
    try {
      final f = await FileStore.file(cache);
      if (await f.exists()) return jsonDecode(await f.readAsString()) as Map<String, dynamic>;
    } catch (_) {}
    return null;
  }

  /// يضيف فوق صور القمر: أسماء الشوارع والمعالم (محطات، مدارس، مطاعم…) والمدن من بيانات OpenStreetMap
  static Future<String> _withLabels(String styleJson, {bool poiOnly = false}) async {
    try {
      final lib = await _libertyRaw();
      if (lib == null) return styleJson;
      final st = jsonDecode(styleJson) as Map<String, dynamic>;
      final src = (lib['sources'] as Map)['openmaptiles'];
      if (src == null) return styleJson;
      st['sources'] = {...(st['sources'] as Map), 'openmaptiles': src};
      if (lib['sprite'] != null) st['sprite'] = lib['sprite'];
      st['glyphs'] ??= lib['glyphs'];
      final layers = List<dynamic>.from(st['layers'] as List);
      for (final raw in (lib['layers'] as List)) {
        final l = Map<String, dynamic>.from(raw as Map);
        final id = (l['id'] as String).toLowerCase();
        final type = l['type'];
        final paint = Map<String, dynamic>.from((l['paint'] as Map?) ?? {});
        final layout = Map<String, dynamic>.from((l['layout'] as Map?) ?? {});
        if (type == 'symbol') {
          if (ThemeEngine._has(id, ['housenumber', 'shield', 'ref'])) continue;
          if (poiOnly && !ThemeEngine._has(id, ['poi'])) continue;
          if (layout['text-field'] == null && layout['icon-image'] == null) continue;
          if (layout['text-field'] != null) {
            layout['text-field'] = [
              'coalesce',
              ['get', 'name:ar'],
              ['get', 'name']
            ];
            paint['text-color'] = '#FFFFFF';
            paint['text-halo-color'] = '#101820';
            paint['text-halo-width'] = 1.8;
            paint['text-halo-blur'] = 0.3;
          }
          ThemeEngine._tuneSymbol(l, layout, id);
        } else if (type == 'line' && !poiOnly) {
          if (!ThemeEngine._has(id, ['road_', 'bridge_'])) continue;
          if (ThemeEngine._has(id, ['casing', 'rail', 'aeroway', 'ferry', 'cablecar', 'boundary', 'tunnel', 'path', 'pedestrian'])) continue;
          paint.clear();
          paint['line-color'] = ThemeEngine._has(id, ['track']) ? '#FBBF24' : '#FFFFFF';
          paint['line-opacity'] = 0.5;
          paint['line-width'] = ['interpolate', ['linear'], ['zoom'], 8, 0.5, 12, 1.2, 16, 3.0, 19, 6.0];
          ThemeEngine._tuneRoad(l, paint, id);
        } else {
          continue;
        }
        l['id'] = 'say-${l['id']}';
        l['paint'] = paint;
        l['layout'] = layout;
        layers.add(l);
      }
      st['layers'] = layers;
      return jsonEncode(st);
    } catch (_) {
      return styleJson;
    }
  }

  /// ستايل الخريطة مع (اختيارياً) أسماء الشوارع والمعالم فوق الصور
  static Future<String> style(String id, {bool labels = true}) async {
    final s = await _styleRaw(id);
    if (!labels || id == 'opentopo') return s;
    if (custom.any((b) => b.id == id)) return s;
    try {
      if (s.trimLeft().startsWith('{')) return _withLabels(s);
      if (s.startsWith('http') && (id == 'hybrid' || id == 'maptiler')) {
        final r = await http.get(Uri.parse(s)).timeout(const Duration(seconds: 10));
        if (r.statusCode == 200) return _withLabels(utf8.decode(r.bodyBytes), poiOnly: id == 'hybrid');
      }
    } catch (_) {}
    return s;
  }

  static Future<String> _styleRaw(String id) async {
    for (final b in custom) {
      if (b.id == id) {
        final u = b.url!;
        if (u.contains('{z}')) return _raster(b.id, u.replaceAll('{s}', 'a'), b.name, maxzoom: b.maxzoom);
        return u;
      }
    }
    switch (id) {
      case 'clarity':
        return _raster('clarity', 'https://clarity.maptiles.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
            'Esri, Maxar, Earthstar Geographics', maxzoom: 17);
      case 'eox':
        return _raster('eox', 'https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg',
            'Sentinel-2 cloudless by EOX (contains modified Copernicus Sentinel data 2024)', maxzoom: 14);
      case 'opentopo':
        return _raster('opentopo', 'https://tile.opentopomap.org/{z}/{x}/{y}.png',
            '© OpenStreetMap contributors, SRTM | OpenTopoMap (CC-BY-SA)', maxzoom: 17);
      case 'nasa':
      case 'nasamodis':
        final day = DateTime.now().toUtc().subtract(const Duration(days: 1)).toIso8601String().substring(0, 10);
        // أقمار SNPP وTerra توقفت — نستخدم NOAA-21 وNOAA-20
        final layer = id == 'nasa' ? 'VIIRS_NOAA21_CorrectedReflectance_TrueColor' : 'VIIRS_NOAA20_CorrectedReflectance_TrueColor';
        return _raster(
            id,
            'https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/$layer/default/$day/GoogleMapsCompatible_Level9/{z}/{y}/{x}.jpg',
            'NASA GIBS $layer $day',
            maxzoom: 9);
      case 'maptiler':
        return 'https://api.maptiler.com/maps/satellite/style.json?key=${Keys.mapTiler}';
      case 'hybrid':
        return 'https://api.maptiler.com/maps/hybrid/style.json?key=${Keys.mapTiler}';
      case 'sentinel':
        final layerName = await _sentinelLayer();
        final to = DateTime.now();
        final from = to.subtract(const Duration(days: 30));
        String d(DateTime x) => x.toIso8601String().substring(0, 10);
        final tiles = 'https://sh.dataspace.copernicus.eu/ogc/wmts/${Keys.sentinel}'
            '?REQUEST=GetTile&SERVICE=WMTS&VERSION=1.0.0&LAYER=$layerName&STYLE=default'
            '&FORMAT=image/jpeg&TILEMATRIXSET=PopularWebMercator256'
            '&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&MAXCC=20&TIME=${d(from)}/${d(to)}';
        return _raster('s2', tiles, 'Copernicus Sentinel-2 ${d(from)} → ${d(to)}', maxzoom: 16);
      case 'esrimax':
        return _raster(
            'esrimax',
            'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
            'Esri, Maxar, Earthstar Geographics',
            maxzoom: 19); // أقصى دقة؛ بعض مناطق البر ما فيها صور بهالمستوى فتظهر «لا توجد بيانات»
      case 'esri':
      default:
        return _raster(
            'esri',
            'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
            'Esri, Maxar, Earthstar Geographics',
            maxzoom: 17); // بعده يكبّر الصورة بدل رسالة «لا توجد بيانات»
    }
  }
}
