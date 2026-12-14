/// ⚙️ القيم الافتراضية. الأسهل: تدخل المفاتيح من داخل التطبيق
/// (المزيد ← المفاتيح والإعدادات) بدل ما تعدّل هذا الملف.
class Config {
  // تُحقن وقت البناء من أسرار GitHub (--dart-define) فتشتغل عند كل المستخدمين بدون إدخال
  static const firebaseUrl = String.fromEnvironment('FIREBASE_URL', defaultValue: 'https://sayarati-c2694-default-rtdb.firebaseio.com');
  static const openCellIdToken = String.fromEnvironment('OPENCELLID_TOKEN', defaultValue: 'pk.403289af568a523e8c51fa5e4ef4d06c');
  static const mapTilerKey = String.fromEnvironment('MAPTILER_KEY', defaultValue: 'FD9Ytk4f2beaajVvxo8N');
  static const sentinelInstanceId = String.fromEnvironment('SENTINEL_ID', defaultValue: 'e2d571c0-5564-4ab8-b3eb-0d489bfb498b');

  /// رمز دولة السعودية في شبكات الجوال
  static const saudiMcc = 420;

  // ---- التتبع ----
  static const movingUploadSeconds = 5;
  static const parkedHeartbeatSeconds = 60;
  static const trailMinMeters = 20.0;

  /// معرّف مؤقت لبث البلوتوث (0xFFFF مخصص للتجارب)
  static const bleManufacturerId = 0xFFFF;
}
