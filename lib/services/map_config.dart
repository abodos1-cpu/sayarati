import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'keys.dart';
import 'theme_engine.dart';

/// اختيارات المستخدم للخريطة: الثيم، صورة القمر، والطبقات (تنحفظ)
class MapConfig extends ChangeNotifier {
  String themeId = 'desert';
  String baseId = 'theme'; // 'theme' = خريطة بثيم، غيره = ستلايت
  Set<String> overlays = {'trail', 'pins', 'names'};
  SharedPreferences? _p;

  Future<void> load() async {
    _p = await SharedPreferences.getInstance();
    await BaseMaps.loadCustom();
    themeId = _p!.getString('map_theme') ?? themeId;
    // الافتراضي: ستلايت عالي الدقة + أسماء (إذا مفتاح MapTiler موجود)، وإلا أقصى دقة من Esri
    baseId = _p!.getString('map_base') ?? (Keys.isSet(Keys.mapTiler) ? 'hybrid' : 'esrimax');
    final o = _p!.getStringList('map_overlays_v2');
    if (o != null) overlays = o.toSet();
    notifyListeners();
  }

  void _save() {
    _p?.setString('map_theme', themeId);
    _p?.setString('map_base', baseId);
    _p?.setStringList('map_overlays_v2', overlays.toList());
  }

  bool has(String o) => overlays.contains(o);

  void setTheme(String id) {
    themeId = id;
    baseId = 'theme';
    // مسميات البر (وديان/جبال/نفود) مربوطة بثيم «البر والمسميات» فقط
    overlays = id == 'bar' ? {...overlays, 'names'} : ({...overlays}..remove('names'));
    _save();
    notifyListeners();
  }

  void setBase(String id) {
    baseId = id;
    _save();
    notifyListeners();
  }

  void setOverlay(String id, bool on) {
    on ? overlays.add(id) : overlays.remove(id);
    overlays = {...overlays};
    _save();
    notifyListeners();
  }

  /// خيارات الستايل: تضاريس، كنتور، حدود
  Set<String> get styleOpts => overlays.intersection({'relief', 'contours', 'borders', 'nolabels'});
  String get styleKey => (styleOpts.toList()..sort()).join(',');

  Future<String> style() =>
      baseId == 'theme' ? ThemeEngine.style(themeId, opts: styleOpts) : BaseMaps.style(baseId, labels: !has('nolabels'));

  /// الخرائط بدون نت تنزل من الأساس المفتوح (كل الثيمات تستفيد منه)
  String get offlineUrl => ThemeEngine.baseUrl;
  bool get offlineOk => baseId == 'theme';
}
