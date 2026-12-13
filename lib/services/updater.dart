import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:ota_update/ota_update.dart';
import 'package:package_info_plus/package_info_plus.dart';

class UpdateInfo {
  final int build;
  final String name, notes, url;
  UpdateInfo(this.build, this.name, this.notes, this.url);
}

/// تحديث من داخل التطبيق: يفحص آخر إصدار على GitHub، وينزّله ويثبّته فوق القديم
class Updater {
  static const repo = 'abodos1-cpu/sayarati';

  static Future<int> currentBuild() async =>
      int.tryParse((await PackageInfo.fromPlatform()).buildNumber) ?? 0;

  /// يرجّع null إذا عندك آخر نسخة. يرمي خطأ إذا ما قدر يفحص.
  static Future<UpdateInfo?> check() async {
    final r = await http
        .get(Uri.parse('https://api.github.com/repos/$repo/releases/latest'),
            headers: {'Accept': 'application/vnd.github+json'})
        .timeout(const Duration(seconds: 10));
    if (r.statusCode != 200) throw Exception('status ${r.statusCode}');
    final d = jsonDecode(utf8.decode(r.bodyBytes)) as Map;
    final tag = (d['tag_name'] ?? '').toString(); // مثل v12
    final build = int.tryParse(tag.replaceAll(RegExp(r'[^0-9]'), '')) ?? 0;
    if (build <= await currentBuild()) return null;
    String? url;
    for (final a in (d['assets'] as List? ?? [])) {
      final m = a as Map;
      if ((m['name'] ?? '').toString().endsWith('.apk')) url = m['browser_download_url'] as String?;
    }
    if (url == null) throw Exception('no apk');
    return UpdateInfo(build, tag, (d['body'] ?? '').toString().trim(), url);
  }

  /// اسم ملف فريد لكل نسخة: لا يعاد تثبيت ملف قديم محفوظ بالغلط
  static Stream<OtaEvent> install(String url, int build) =>
      OtaUpdate().execute(url, destinationFilename: 'sayarati-$build-${DateTime.now().millisecondsSinceEpoch}.apk');
}
