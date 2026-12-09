/// ⚙️ القيم الافتراضية. الأسهل: تدخل المفاتيح من داخل التطبيق
/// (المزيد ← المفاتيح والإعدادات) بدل ما تعدّل هذا الملف.
class Config {
  static const firebaseUrl = 'https://YOUR-PROJECT-default-rtdb.firebaseio.com';
  static const openCellIdToken = 'YOUR-OPENCELLID-TOKEN';
  static const mapTilerKey = 'YOUR-MAPTILER-KEY';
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
