import 'dart:convert';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';

/// شكل بث البلوتوث (14 بايت) — يوصل للجوال بدون اقتران وبدون نت:
/// [0..1] "SY" علامة سيارتي
/// [2..5] بصمة السيارة (أول 4 بايت من SHA-256 للرمز السري)
/// [6..9] خط العرض × 1,000,000
/// [10..13] خط الطول × 1,000,000
///
/// المرحلة 3 (شبكة سيارتي): يصير الموقع مشفّر بحيث ما يقراه إلا صاحب السيارة.
class Beacon {
  static Uint8List tagOf(String carId) =>
      Uint8List.fromList(sha256.convert(utf8.encode(carId)).bytes.sublist(0, 4));

  static Uint8List encode(String carId, double lat, double lng) {
    final b = ByteData(14);
    b.setUint8(0, 0x53); // S
    b.setUint8(1, 0x59); // Y
    final tag = tagOf(carId);
    for (var i = 0; i < 4; i++) {
      b.setUint8(2 + i, tag[i]);
    }
    b.setInt32(6, (lat * 1e6).round());
    b.setInt32(10, (lng * 1e6).round());
    return b.buffer.asUint8List();
  }

  /// يرجّع (lat, lng) إذا البث يخص هذي السيارة، وإلا null
  static (double, double)? decode(List<int> data, String carId) {
    if (data.length < 14 || data[0] != 0x53 || data[1] != 0x59) return null;
    final tag = tagOf(carId);
    for (var i = 0; i < 4; i++) {
      if (data[2 + i] != tag[i]) return null;
    }
    final b = ByteData.sublistView(Uint8List.fromList(data));
    return (b.getInt32(6) / 1e6, b.getInt32(10) / 1e6);
  }
}
