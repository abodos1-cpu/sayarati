/// ⚙️ الإعدادات العامة لتطبيق «سيارتي»
class Config {
  /// رابط قاعدة بيانات Firebase (Realtime Database) — بدون "/" في الآخر.
  /// الجوال ياخذه تلقائياً من رمز QR، فتغيّره هنا بس.
  static const firebaseUrl = 'https://YOUR-PROJECT-default-rtdb.firebaseio.com';

  /// مفتاح OpenCelliD المجاني (لتنزيل أبراج الاتصالات) — من opencellid.org
  static const openCellIdToken = 'YOUR-OPENCELLID-TOKEN';

  /// مفتاح MapTiler المجاني (ستلايت عالي الدقة) — من cloud.maptiler.com
  static const mapTilerKey = 'YOUR-MAPTILER-KEY';

  /// رقم Instance من Copernicus Sentinel Hub (صور Sentinel-2 الحديثة)
  /// من shapps.dataspace.copernicus.eu/dashboard ← Configuration Utility
  static const sentinelInstanceId = 'YOUR-SENTINEL-INSTANCE-ID';

  /// رمز دولة السعودية في شبكات الجوال
  static const saudiMcc = 420;

  // ---- التتبع ----
  static const movingUploadSeconds = 5;
  static const parkedHeartbeatSeconds = 60;
  static const trailMinMeters = 20.0;

  /// معرّف مؤقت لبث البلوتوث (0xFFFF مخصص للتجارب)
  static const bleManufacturerId = 0xFFFF;
}

/// ثيمات الخريطة
class MapThemes {
  static const day = 'https://tiles.openfreemap.org/styles/liberty';

  static Map<String, String> get all => {
        'نهاري': day,
        'واضح': 'https://tiles.openfreemap.org/styles/bright',
        'هادئ': 'https://tiles.openfreemap.org/styles/positron',
        if (!Config.mapTilerKey.startsWith('YOUR')) ...{
          'ستلايت دقيق':
              'https://api.maptiler.com/maps/satellite/style.json?key=${Config.mapTilerKey}',
          'ستلايت + أسماء':
              'https://api.maptiler.com/maps/hybrid/style.json?key=${Config.mapTilerKey}',
        },
        if (!Config.sentinelInstanceId.startsWith('YOUR')) 'ستلايت حديث (آخر 30 يوم)': sentinelStyle(),
      };

  static String get defaultUrl => day;

  /// صور Sentinel-2 لآخر 30 يوم (أقل غيوم) — تبين الطرق والدروب الجديدة
  static String sentinelStyle() {
    final to = DateTime.now();
    final from = to.subtract(const Duration(days: 30));
    String d(DateTime x) => x.toIso8601String().substring(0, 10);
    final tiles = 'https://sh.dataspace.copernicus.eu/ogc/wmts/${Config.sentinelInstanceId}'
        '?REQUEST=GetTile&SERVICE=WMTS&VERSION=1.0.0&LAYER=TRUE_COLOR&STYLE=default'
        '&FORMAT=image/jpeg&TILEMATRIXSET=PopularWebMercator256'
        '&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&MAXCC=20&TIME=${d(from)}/${d(to)}';
    return '{"version":8,"sources":{"s2":{"type":"raster","tiles":["$tiles"],"tileSize":256,'
        '"maxzoom":16,"attribution":"Copernicus Sentinel-2 ${d(from)} → ${d(to)}"}},'
        '"layers":[{"id":"s2","type":"raster","source":"s2"}]}';
  }
}
