import 'dart:convert';

import 'package:http/http.dart' as http;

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
  const SayTheme(this.id, this.name, this.p);
}

/// ثيمات «سيارتي»: نفس بيانات الخريطة المفتوحة (OpenStreetMap) بألوان مختلفة.
/// كلها على نفس الأساس، فتنزيل المنطقة بدون نت مرة وحدة يخدم كل الثيمات.
class ThemeEngine {
  static const baseUrl = 'https://tiles.openfreemap.org/styles/liberty';

  static const themes = <SayTheme>[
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
    SayTheme('clear', 'طريق واضح',
        Palette('#F4F4EE', '#5BA3E0', '#9BCB7A', '#BFE0A0', '#F0E2A8', '#E4E0D6', '#FFFFFF', '#FFB300', '#7A6A3A', '#000000', '#FFFFFF')),
  ];

  static SayTheme byId(String id) => themes.firstWhere((t) => t.id == id, orElse: () => themes.first);

  /// يرجّع ستايل الخريطة (JSON) بألوان الثيم.
  /// إذا ما فيه نت يستخدم آخر نسخة محفوظة، وإذا ما فيه شي يرجع للثيم الأصلي.
  static Future<String> style(String themeId) async {
    final t = byId(themeId);
    final cache = 'style_${t.id}.json';
    try {
      final r = await http.get(Uri.parse(baseUrl)).timeout(const Duration(seconds: 10));
      if (r.statusCode == 200) {
        final map = jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
        final out = jsonEncode(_apply(map, t.p));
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

  static Map<String, dynamic> _apply(Map<String, dynamic> style, Palette p) {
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
          if (_has(id, ['waterway', 'river', 'stream', 'canal'])) {
            paint['line-color'] = p.water;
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
          // الأسماء بالعربي أولاً (شعاب، جبال، طرق…) وإلا الاسم المحلي
          if (!_has(id, ['housenumber', 'shield', 'ref'])) {
            layout['text-field'] = [
              'coalesce',
              ['get', 'name:ar'],
              ['get', 'name']
            ];
          }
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
  const BaseMap(this.id, this.name, this.hint, [this.keyName]);
}

class BaseMaps {
  static const list = <BaseMap>[
    BaseMap('esri', 'ستلايت', 'بدون مفتاح'),
    BaseMap('maptiler', 'ستلايت دقيق', 'يحتاج مفتاح MapTiler', 'maptiler'),
    BaseMap('hybrid', 'ستلايت + أسماء', 'يحتاج مفتاح MapTiler', 'maptiler'),
    BaseMap('sentinel', 'ستلايت آخر 30 يوم', 'يحتاج مفتاح Copernicus', 'sentinel'),
  ];

  static bool available(BaseMap b) {
    if (b.keyName == null) return true;
    return Keys.isSet(b.keyName == 'maptiler' ? Keys.mapTiler : Keys.sentinel);
  }

  static const _glyphs = 'https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf';

  static String _raster(String id, String tiles, String attribution, {int maxzoom = 19}) => jsonEncode({
        'version': 8,
        'glyphs': _glyphs,
        'sources': {
          id: {'type': 'raster', 'tiles': [tiles], 'tileSize': 256, 'maxzoom': maxzoom, 'attribution': attribution}
        },
        'layers': [
          {'id': id, 'type': 'raster', 'source': id}
        ],
      });

  static Future<String> style(String id) async {
    switch (id) {
      case 'maptiler':
        return 'https://api.maptiler.com/maps/satellite/style.json?key=${Keys.mapTiler}';
      case 'hybrid':
        return 'https://api.maptiler.com/maps/hybrid/style.json?key=${Keys.mapTiler}';
      case 'sentinel':
        final to = DateTime.now();
        final from = to.subtract(const Duration(days: 30));
        String d(DateTime x) => x.toIso8601String().substring(0, 10);
        final tiles = 'https://sh.dataspace.copernicus.eu/ogc/wmts/${Keys.sentinel}'
            '?REQUEST=GetTile&SERVICE=WMTS&VERSION=1.0.0&LAYER=TRUE_COLOR&STYLE=default'
            '&FORMAT=image/jpeg&TILEMATRIXSET=PopularWebMercator256'
            '&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&MAXCC=20&TIME=${d(from)}/${d(to)}';
        return _raster('s2', tiles, 'Copernicus Sentinel-2 ${d(from)} → ${d(to)}', maxzoom: 16);
      case 'esri':
      default:
        return _raster(
            'esri',
            'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
            'Esri, Maxar, Earthstar Geographics',
            maxzoom: 15); // بعد هذا المستوى يكبّر الصورة بدل رسالة «لا توجد بيانات»
    }
  }
}
