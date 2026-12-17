import 'dart:convert';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:http/http.dart' as http;

import 'places_osm.dart';
import 'routing.dart';
import 'store.dart';
import 'tower_icon.dart';
import 'towers.dart';

/// شي تعرّفنا عليه بالضغطة
class Hit {
  final String title;
  final String? sub;
  final IconData icon;
  final Color color;
  final double score; // أقل = أقرب وأهم
  final double? lat, lng; // موقع الشي نفسه (إذا نقطة)
  Hit(this.title, this.icon, this.color, {this.sub, this.score = 0, this.lat, this.lng});
}

const _kPower = {
  'tower': 'برج كهرباء',
  'pole': 'عمود كهرباء',
  'line': 'خط كهرباء ضغط عالي',
  'minor_line': 'خط كهرباء توزيع',
  'cable': 'كيبل كهرباء',
  'substation': 'محطة كهرباء',
  'transformer': 'محوّل كهرباء',
  'generator': 'محطة توليد كهرباء',
  'plant': 'محطة طاقة',
  'portal': 'بوابة خط كهرباء',
  'switch': 'قاطع كهرباء',
  'terminal': 'نقطة توصيل كهرباء',
  'insulator': 'عازل كهرباء',
};

const _kManMade = {
  'mast': 'سارية / برج',
  'tower': 'برج',
  'communications_tower': 'برج اتصالات',
  'antenna': 'هوائي',
  'water_tower': 'خزان مياه مرتفع',
  'water_well': 'بئر ماء',
  'water_tap': 'حنفية ماء',
  'storage_tank': 'خزان',
  'pipeline': 'أنبوب',
  'pumping_station': 'محطة ضخ',
  'surveillance': 'كاميرا مراقبة',
  'chimney': 'مدخنة',
  'lighthouse': 'منارة',
  'silo': 'صومعة',
  'works': 'مصنع',
  'wastewater_plant': 'محطة معالجة مياه',
  'water_works': 'محطة مياه',
  'survey_point': 'نقطة مساحية',
  'cairn': 'كومة حجارة (علامة)',
  'beacon': 'علامة إرشاد',
  'flagpole': 'سارية علم',
  'street_cabinet': 'صندوق خدمات',
  'monitoring_station': 'محطة رصد',
  'observatory': 'مرصد',
  'telescope': 'تلسكوب',
  'windmill': 'طاحونة',
  'crane': 'رافعة',
  'adit': 'مدخل منجم',
  'mineshaft': 'بئر منجم',
  'embankment': 'جسر ترابي',
  'dyke': 'سد ترابي',
  'groyne': 'حاجز مائي',
  'bunker_silo': 'مخزن',
  'petroleum_well': 'بئر نفط',
  'gas_well': 'بئر غاز',
};

const _kAmenity = {
  'mosque': 'مسجد',
  'place_of_worship': 'دار عبادة',
  'fuel': 'محطة وقود',
  'restaurant': 'مطعم',
  'cafe': 'مقهى',
  'fast_food': 'وجبات سريعة',
  'hospital': 'مستشفى',
  'clinic': 'مركز صحي / عيادة',
  'pharmacy': 'صيدلية',
  'doctors': 'عيادة',
  'dentist': 'عيادة أسنان',
  'school': 'مدرسة',
  'kindergarten': 'روضة أطفال',
  'college': 'كلية',
  'university': 'جامعة',
  'library': 'مكتبة',
  'bank': 'بنك',
  'atm': 'صراف آلي',
  'police': 'مركز شرطة',
  'fire_station': 'محطة إطفاء',
  'post_office': 'مكتب بريد',
  'townhall': 'مبنى بلدية',
  'courthouse': 'محكمة',
  'parking': 'موقف سيارات',
  'parking_space': 'موقف سيارة',
  'toilets': 'دورات مياه',
  'drinking_water': 'ماء شرب',
  'water_point': 'نقطة تعبئة ماء',
  'shelter': 'مظلة / استراحة',
  'bench': 'مقعد',
  'waste_basket': 'سلة نفايات',
  'waste_disposal': 'حاوية نفايات',
  'recycling': 'نقطة تدوير',
  'car_wash': 'مغسلة سيارات',
  'charging_station': 'شاحن سيارات كهربائية',
  'bus_station': 'محطة باصات',
  'marketplace': 'سوق',
  'community_centre': 'مركز مجتمعي',
  'vehicle_inspection': 'فحص دوري للسيارات',
  'car_rental': 'تأجير سيارات',
  'taxi': 'موقف تاكسي',
  'bureau_de_change': 'صرافة',
  'cinema': 'سينما',
  'events_venue': 'قاعة مناسبات',
  'veterinary': 'عيادة بيطرية',
  'social_facility': 'مرفق اجتماعي',
  'public_bath': 'حمّام عام',
  'fountain': 'نافورة',
  'grave_yard': 'مقبرة',
  'prison': 'سجن',
  'embassy': 'سفارة',
};

const _kShop = {
  'supermarket': 'سوبرماركت',
  'convenience': 'بقالة',
  'car_repair': 'ورشة سيارات',
  'car': 'معرض سيارات',
  'car_parts': 'قطع غيار سيارات',
  'tyres': 'محل إطارات',
  'bakery': 'مخبز',
  'butcher': 'ملحمة',
  'clothes': 'محل ملابس',
  'hairdresser': 'صالون حلاقة',
  'mall': 'مجمع تجاري',
  'department_store': 'متجر كبير',
  'hardware': 'محل أدوات',
  'electronics': 'محل إلكترونيات',
  'mobile_phone': 'محل جوالات',
  'jewelry': 'محل مجوهرات',
  'furniture': 'محل أثاث',
  'florist': 'محل ورد',
  'laundry': 'مغسلة ملابس',
  'pet': 'محل حيوانات أليفة',
  'sports': 'محل رياضة',
  'outdoor': 'محل مستلزمات رحلات',
  'kiosk': 'كشك',
  'greengrocer': 'محل خضار',
  'gift': 'محل هدايا',
};

const _kTourism = {
  'camp_site': 'مخيم / مكان تخييم',
  'caravan_site': 'موقف كرفانات',
  'picnic_site': 'موقع نزهة',
  'viewpoint': 'مطلّ',
  'hotel': 'فندق',
  'motel': 'موتيل',
  'guest_house': 'بيت ضيافة',
  'hostel': 'نزل',
  'resort': 'منتجع',
  'chalet': 'شاليه',
  'attraction': 'معلم سياحي',
  'information': 'لوحة معلومات',
  'museum': 'متحف',
  'zoo': 'حديقة حيوان',
  'artwork': 'عمل فني',
  'apartment': 'شقق مفروشة',
};

const _kHistoric = {
  'ruins': 'أطلال',
  'archaeological_site': 'موقع أثري',
  'monument': 'نصب تذكاري',
  'memorial': 'نصب تذكاري',
  'castle': 'قلعة',
  'fort': 'حصن',
  'tower': 'برج تاريخي',
  'wayside_cross': 'علامة',
  'boundary_stone': 'حجر حدود',
  'tomb': 'قبر',
  'wreck': 'حطام',
  'building': 'مبنى تاريخي',
  'city_gate': 'بوابة تاريخية',
};

const _kNatural = {
  'peak': 'قمة جبل',
  'hill': 'تل',
  'cliff': 'جرف',
  'ridge': 'حافة جبلية',
  'saddle': 'ممر جبلي',
  'valley': 'وادي',
  'wadi': 'وادي',
  'spring': 'نبع / عين ماء',
  'water': 'مسطح مائي',
  'wetland': 'أرض رطبة',
  'sand': 'رمال',
  'dune': 'كثيب رملي',
  'rock': 'صخرة',
  'stone': 'صخرة',
  'bare_rock': 'صخور مكشوفة',
  'scree': 'منحدر حجري',
  'cave_entrance': 'مدخل كهف',
  'tree': 'شجرة',
  'tree_row': 'صف أشجار',
  'scrub': 'شجيرات',
  'grassland': 'أرض عشبية',
  'heath': 'أرض شجيرات',
  'wood': 'غابة / أشجار',
  'desert': 'صحراء',
  'plateau': 'هضبة',
  'escarpment': 'جرف / حافة',
  'ravine': 'خانق',
  'gully': 'مجرى سيل',
  'beach': 'شاطئ',
  'bay': 'خليج',
  'coastline': 'ساحل',
  'volcano': 'بركان',
  'mud': 'طين',
  'shingle': 'حصى',
  'arch': 'قوس صخري',
  'geyser': 'نبع حار',
  'hot_spring': 'نبع حار',
  'sinkhole': 'حفرة هبوط',
};

const _kBarrier = {
  'gate': 'بوابة',
  'fence': 'سياج',
  'wall': 'جدار',
  'bollard': 'حاجز عمودي',
  'cattle_grid': 'حاجز مواشي',
  'lift_gate': 'بوابة رافعة',
  'toll_booth': 'نقطة رسوم',
  'checkpoint': 'نقطة تفتيش',
  'block': 'حاجز',
  'kerb': 'رصيف',
  'retaining_wall': 'جدار استنادي',
  'guard_rail': 'حاجز أمان',
  'hedge': 'سياج نباتي',
};

const _kBuilding = {
  'yes': 'مبنى',
  'house': 'منزل',
  'detached': 'منزل',
  'semidetached_house': 'منزل',
  'terrace': 'منزل',
  'villa': 'فيلا',
  'residential': 'مبنى سكني',
  'apartments': 'عمارة سكنية',
  'dormitory': 'سكن',
  'commercial': 'مبنى تجاري',
  'office': 'مبنى مكاتب',
  'retail': 'مبنى تجاري',
  'industrial': 'مبنى صناعي',
  'warehouse': 'مستودع',
  'farm': 'مبنى مزرعة',
  'farm_auxiliary': 'مبنى مزرعة',
  'barn': 'حظيرة',
  'greenhouse': 'بيت زجاجي (محمي)',
  'garage': 'كراج',
  'garages': 'كراجات',
  'carport': 'مظلة سيارات',
  'roof': 'مظلة',
  'shed': 'مستودع صغير',
  'hut': 'كوخ',
  'cabin': 'كوخ',
  'static_caravan': 'كرفان',
  'container': 'حاوية',
  'school': 'مبنى مدرسة',
  'hospital': 'مبنى مستشفى',
  'mosque': 'مسجد',
  'religious': 'مبنى ديني',
  'service': 'مبنى خدمات',
  'public': 'مبنى حكومي',
  'civic': 'مبنى حكومي',
  'government': 'مبنى حكومي',
  'construction': 'مبنى تحت الإنشاء',
  'ruins': 'مبنى مهدّم (أطلال)',
  'tower': 'برج',
  'hotel': 'فندق',
  'kiosk': 'كشك',
  'toilets': 'دورات مياه',
  'bunker': 'مخبأ',
  'tent': 'خيمة',
  'stable': 'إسطبل',
};

const _kHighway = {
  'motorway': 'طريق سريع',
  'motorway_link': 'مدخل / مخرج طريق سريع',
  'trunk': 'طريق رئيسي',
  'trunk_link': 'مدخل / مخرج طريق رئيسي',
  'primary': 'طريق رئيسي',
  'primary_link': 'مدخل / مخرج',
  'secondary': 'طريق ثانوي',
  'secondary_link': 'مدخل / مخرج',
  'tertiary': 'طريق فرعي',
  'tertiary_link': 'مدخل / مخرج',
  'unclassified': 'طريق فرعي',
  'residential': 'شارع سكني',
  'living_street': 'شارع هادئ',
  'service': 'طريق خدمة',
  'track': 'درب ترابي',
  'path': 'ممر / درب',
  'footway': 'ممشى',
  'pedestrian': 'شارع مشاة',
  'cycleway': 'مسار دراجات',
  'bridleway': 'درب مواشي',
  'steps': 'درج',
  'construction': 'طريق تحت الإنشاء',
  'raceway': 'مضمار',
  'speed_camera': 'كاميرا مراقبة سرعة (ساهر)',
  'bus_stop': 'موقف باص',
  'traffic_signals': 'إشارة مرور',
  'crossing': 'معبر مشاة',
  'stop': 'علامة قف',
  'give_way': 'علامة أفسح الطريق',
  'turning_circle': 'دوّار نهاية طريق',
  'motorway_junction': 'مخرج طريق سريع',
  'street_lamp': 'عمود إنارة',
  'milestone': 'علامة مسافة',
};

const _kWater = {
  'wadi': 'وادي',
  'stream': 'مجرى مائي',
  'river': 'نهر',
  'canal': 'قناة',
  'drain': 'مصرف',
  'ditch': 'خندق',
  'dam': 'سد',
  'weir': 'هدّار',
  'waterfall': 'شلال',
  'dock': 'رصيف بحري',
};

const _kLanduse = {
  'residential': 'حي سكني',
  'commercial': 'منطقة تجارية',
  'industrial': 'منطقة صناعية',
  'retail': 'منطقة تجارية',
  'farmland': 'أرض زراعية',
  'farmyard': 'مزرعة',
  'orchard': 'بستان',
  'vineyard': 'كرم عنب',
  'plant_nursery': 'مشتل',
  'greenhouse_horticulture': 'بيوت محمية',
  'meadow': 'مرعى',
  'grass': 'عشب',
  'forest': 'غابة',
  'military': 'منطقة عسكرية',
  'cemetery': 'مقبرة',
  'quarry': 'محجر',
  'construction': 'موقع إنشاء',
  'brownfield': 'أرض فضاء',
  'greenfield': 'أرض فضاء',
  'landfill': 'مكب نفايات',
  'religious': 'منطقة دينية',
  'education': 'منطقة تعليمية',
  'recreation_ground': 'منطقة ترفيه',
  'salt_pond': 'حوض ملح',
  'basin': 'حوض',
  'reservoir': 'خزان مياه',
  'depot': 'مستودعات',
  'garages': 'كراجات',
  'allotments': 'مزارع صغيرة',
  'village_green': 'ساحة خضراء',
  'railway': 'أرض سكة حديد',
};

const _kLeisure = {
  'park': 'حديقة',
  'garden': 'حديقة',
  'pitch': 'ملعب',
  'stadium': 'استاد',
  'playground': 'ملعب أطفال',
  'sports_centre': 'مركز رياضي',
  'golf_course': 'ملعب جولف',
  'nature_reserve': 'محمية طبيعية',
  'swimming_pool': 'مسبح',
  'fitness_station': 'محطة رياضة',
  'track': 'مضمار',
  'marina': 'مرسى',
  'common': 'ساحة عامة',
  'dog_park': 'حديقة كلاب',
  'firepit': 'مشب / موقد نار',
  'picnic_table': 'طاولة نزهة',
  'bbq': 'شوّاية',
  'horse_riding': 'مضمار خيل',
};

const _kAero = {
  'aerodrome': 'مطار',
  'runway': 'مدرج طائرات',
  'taxiway': 'ممر طائرات',
  'apron': 'ساحة مطار',
  'terminal': 'صالة مطار',
  'helipad': 'مهبط مروحيات',
  'hangar': 'حظيرة طائرات',
  'navigationaid': 'جهاز ملاحة جوية',
  'windsock': 'مؤشر رياح',
};

const _kRail = {
  'rail': 'سكة حديد',
  'light_rail': 'سكة قطار خفيف',
  'subway': 'مترو',
  'tram': 'ترام',
  'station': 'محطة قطار',
  'halt': 'محطة قطار',
  'level_crossing': 'تقاطع سكة حديد',
  'crossing': 'معبر سكة حديد',
  'abandoned': 'سكة مهجورة',
  'disused': 'سكة غير مستخدمة',
  'platform': 'رصيف قطار',
  'signal': 'إشارة قطار',
};

/// يتعرف على المكان اللي ضغطت عليه
class Identify {
  /// كم متر يمثل البكسل الواحد عند هالزوم
  static double mpp(double lat, double zoom) => 78271.5 * cos(lat * pi / 180) / pow(2, zoom);

  static const _pxPerRank = 6.0;

  // ------------------------------------------------------------------ محلي (بدون نت)
  /// أبراج الاتصالات (إذا منزّلة) + الكشتات المحفوظة + أسماء البر المخزّنة + السيارة
  static Future<List<Hit>> local(double lat, double lng, double zoom,
      {List<Map<String, dynamic>> pins = const [], bool towers = false, double? carLat, double? carLng}) async {
    final m = mpp(lat, zoom);
    final out = <Hit>[];

    // السيارة
    if (carLat != null && carLng != null) {
      final d = meters(lat, lng, carLat, carLng);
      if (d <= max(25, 34 * m)) {
        out.add(Hit('سيارتي', Icons.directions_car, const Color(0xFF2563EB),
            sub: 'موقعك الحالي', score: d / m - 20, lat: carLat, lng: carLng));
      }
    }

    // الكشتات
    for (final p in pins) {
      try {
        final pl = (p['lat'] as num).toDouble(), pg = (p['lng'] as num).toDouble();
        final d = meters(lat, lng, pl, pg);
        if (d <= max(30, 40 * m)) {
          out.add(Hit('${p['name']}', Icons.place, const Color(0xFFF97316),
              sub: 'مكان محفوظ عندك', score: d / m - 10, lat: pl, lng: pg));
        }
      } catch (_) {}
    }

    // أبراج الاتصالات
    if (towers) {
      try {
        if (await Towers.downloaded()) {
          final tol = max(40.0, 46 * m);
          final list = await Towers.around(lat, lng, tol / 1000 * 1.5, limit: 40);
          for (final t in list) {
            final d = meters(lat, lng, t.lat, t.lng);
            if (d > tol) continue;
            out.add(Hit('برج اتصالات ${t.operator}', Icons.cell_tower, TowerIcon.parse(t.color),
                sub: t.isOsm
                    ? 'موقع مرسوم في OpenStreetMap (دقيق)'
                    : '${t.gen} • الموقع تقديري${t.range > 0 ? ' (±${t.range} م)' : ''}',
                score: d / m - 15,
                lat: t.lat,
                lng: t.lng));
          }
        }
      } catch (_) {}
    }

    // أسماء البر المخزّنة (وديان، طعوس، جبال…)
    try {
      final dl = max(0.0006, 40 * m / 111000);
      final named = await OsmNames.inBounds(lat - dl, lng - dl, lat + dl, lng + dl);
      for (final n in named) {
        final d = meters(lat, lng, n.lat, n.lng);
        if (d > max(40, 44 * m)) continue;
        out.add(Hit(n.name, Icons.terrain, const Color(0xFF15803D),
            sub: 'اسم مكان في البر (${_kindName(n.kind)})', score: d / m - 5, lat: n.lat, lng: n.lng));
      }
    } catch (_) {}

    out.sort((a, b) => a.score.compareTo(b.score));
    return out;
  }

  static String _kindName(String k) => switch (k) {
        'wadi' => 'وادي / شعيب',
        'fayad' => 'فياض',
        'rawda' => 'روضة',
        'ta3s' => 'طعس',
        'nafud' => 'نفود / عرق',
        'jabal' => 'جبل',
        'laba' => 'لابة / حرّة',
        _ => 'معلم',
      };

  // ------------------------------------------------------------------ من الخريطة نفسها (احتياط بدون نت)
  static List<Hit> fromRendered(List feats, double lat, double lng) {
    final out = <Hit>[];
    final seen = <String>{};
    for (final f in feats) {
      if (f is! Map) continue;
      final props = f['properties'] is Map ? Map<String, dynamic>.from(f['properties'] as Map) : <String, dynamic>{};
      final gt = f['geometry'] is Map ? '${(f['geometry'] as Map)['type']}' : '';
      final name = '${props['name:ar'] ?? props['name'] ?? ''}';
      final cls = '${props['class'] ?? ''}';
      final sub = '${props['subclass'] ?? ''}';
      String? title;
      IconData icon = Icons.place;
      Color color = const Color(0xFF64748B);
      if (props.containsKey('ele') || cls == 'peak') {
        title = 'قمة جبل';
        icon = Icons.terrain;
        color = const Color(0xFF15803D);
      } else if (gt.contains('Point')) {
        title = _kAmenity[sub] ?? _kAmenity[cls] ?? _kShop[sub] ?? _kTourism[sub];
        if (title == null && cls.isNotEmpty) {
          title = switch (cls) {
            'city' => 'مدينة',
            'town' => 'بلدة',
            'village' => 'قرية',
            'hamlet' => 'قرية صغيرة',
            'suburb' => 'حي',
            'neighbourhood' => 'حي',
            _ => null,
          };
        }
        color = const Color(0xFF2563EB);
      } else if (props.containsKey('render_height') || props.containsKey('render_min_height')) {
        title = 'مبنى';
        icon = Icons.home;
      } else if (gt.contains('Line')) {
        title = _kHighway[cls] ?? _kWater[cls] ?? _kRail[cls];
        icon = _kWater.containsKey(cls) ? Icons.water : Icons.add_road;
      } else if (gt.contains('Polygon')) {
        title = switch (cls) {
          'lake' || 'river' || 'ocean' || 'water' => 'مسطح مائي',
          'sand' => 'رمال',
          'grass' => 'عشب',
          'wood' || 'forest' => 'أشجار',
          'rock' => 'صخور',
          'farmland' => 'أرض زراعية',
          'park' => 'حديقة',
          'residential' => 'حي سكني',
          'industrial' => 'منطقة صناعية',
          _ => null,
        };
        icon = Icons.landscape;
      }
      if (title == null) continue;
      final key = '$title|$name';
      if (!seen.add(key)) continue;
      final ele = props['ele'];
      out.add(Hit(title, icon, color,
          sub: _j([name.isEmpty ? null : name, if (ele != null) 'ارتفاع $ele م']), score: 50 + out.length.toDouble()));
    }
    return out;
  }

  // ------------------------------------------------------------------ من OpenStreetMap (نت)
  /// null = فشل الاتصال
  static Future<List<Hit>?> remote(double lat, double lng, double zoom) async {
    final m = mpp(lat, zoom);
    final r = (26 * m).clamp(12.0, 260.0).round();
    final at = '$r,$lat,$lng';
    final q = StringBuffer('[out:json][timeout:10];is_in($lat,$lng)->.a;(');
    for (final k in ['power', 'man_made', 'amenity', 'shop', 'tourism', 'historic', 'natural', 'barrier']) {
      q.write('node(around:$at)[$k];');
    }
    q.write('node(around:$at)[highway~"^(speed_camera|bus_stop|traffic_signals|crossing|stop|give_way|'
        'turning_circle|motorway_junction|street_lamp|milestone)\$"];');
    for (final k in ['power', 'building', 'highway', 'waterway', 'railway', 'aeroway', 'barrier']) {
      q.write('way(around:$at)[$k];');
    }
    q.write(')->.n;(');
    for (final k in ['building', 'amenity', 'landuse', 'natural', 'leisure', 'tourism', 'aeroway']) {
      q.write('way(pivot.a)[$k];');
    }
    q.write('rel(pivot.a)[natural];rel(pivot.a)[landuse];rel(pivot.a)[leisure];rel(pivot.a)[boundary=protected_area];');
    q.write(')->.i;.n out tags geom 60;.i out tags center 20;');

    Map? data;
    for (final ep in const ['https://overpass-api.de/api/interpreter', 'https://overpass.kumi.systems/api/interpreter']) {
      try {
        final res = await http
            .post(Uri.parse(ep), body: {'data': q.toString()}, headers: {'User-Agent': 'Sayarati/0.1'})
            .timeout(const Duration(seconds: 12));
        if (res.statusCode == 200) {
          data = jsonDecode(utf8.decode(res.bodyBytes)) as Map;
          break;
        }
      } catch (_) {}
    }
    if (data == null) return null;

    final best = <String, Hit>{};
    for (final e in (data['elements'] as List? ?? const [])) {
      if (e is! Map || e['tags'] is! Map) continue;
      try {
        final tags = Map<String, dynamic>.from(e['tags'] as Map);
        final type = '${e['type']}';
        double d;
        double? hl, hg;
        if (type == 'node') {
          hl = (e['lat'] as num).toDouble();
          hg = (e['lon'] as num).toDouble();
          d = meters(lat, lng, hl, hg);
        } else if (e['geometry'] is List) {
          final pts = <List<double>>[
            for (final g in (e['geometry'] as List))
              if (g is Map) [(g['lat'] as num).toDouble(), (g['lon'] as num).toDouble()]
          ];
          if (pts.length < 2) continue;
          final closed = pts.length > 3 && pts.first[0] == pts.last[0] && pts.first[1] == pts.last[1];
          if (closed && _inside(lat, lng, pts)) {
            d = 0;
          } else {
            d = double.infinity;
            for (var i = 0; i < pts.length - 1; i++) {
              final s = Osrm.segDist(lat, lng, pts[i], pts[i + 1]);
              if (s < d) d = s;
            }
          }
        } else if (e['center'] is Map) {
          d = 0;
        } else {
          continue;
        }
        final c = _classify(tags, type == 'node', e['geometry'] != null || e['center'] != null);
        if (c == null) continue;
        final h = Hit(c.$1, c.$3, c.$4,
            sub: c.$2, score: d / m + _pxPerRank * c.$5, lat: type == 'node' ? hl : null, lng: type == 'node' ? hg : null);
        final id = '$type${e['id']}';
        final old = best[id];
        if (old == null || h.score < old.score) best[id] = h;
      } catch (_) {}
    }
    final out = best.values.toList()..sort((a, b) => a.score.compareTo(b.score));
    return out;
  }

  static bool _inside(double lat, double lng, List<List<double>> p) {
    var c = false;
    for (var i = 0, j = p.length - 1; i < p.length; j = i++) {
      final yi = p[i][0], xi = p[i][1], yj = p[j][0], xj = p[j][1];
      if (((yi > lat) != (yj > lat)) && (lng < (xj - xi) * (lat - yi) / (yj - yi) + xi)) c = !c;
    }
    return c;
  }

  // ------------------------------------------------------------------ التصنيف بالعربي
  static String? _j(List<String?> parts) {
    final p = parts.where((e) => e != null && e.isNotEmpty).toList();
    return p.isEmpty ? null : p.join(' • ');
  }

  static String? _kv(String? v) {
    if (v == null) return null;
    final nums = v.split(RegExp(r'[;,]')).map((s) => int.tryParse(s.trim())).whereType<int>().toList();
    if (nums.isEmpty) return null;
    final mx = nums.reduce(max);
    return mx >= 1000 ? '${(mx / 1000).round()} ك.ف' : '$mx فولت';
  }

  static String? _telco(String? s) {
    if (s == null || s.isEmpty) return null;
    final l = s.toLowerCase();
    if (l.contains('stc') || l.contains('الاتصالات السعودية') || l.contains('saudi telecom')) return 'STC';
    if (l.contains('zain') || l.contains('زين')) return 'زين';
    if (l.contains('mobily') || l.contains('موبايلي')) return 'موبايلي';
    if (l.contains('virgin')) return 'فيرجن';
    if (l.contains('lebara') || l.contains('ليبارا')) return 'ليبارا';
    return s;
  }

  /// (العنوان، التفاصيل، الأيقونة، اللون، الأهمية)  — الأهمية: 0 الأهم
  static (String, String?, IconData, Color, int)? _classify(Map<String, dynamic> t, bool node, bool shape) {
    String? v(String k) => t[k] == null ? null : '${t[k]}';
    final name = v('name:ar') ?? v('name') ?? v('name:en') ?? '';
    String? nm() => name.isEmpty ? null : name;

    final pw = v('power');
    if (pw != null) {
      var title = _kPower[pw] ?? 'منشأة كهرباء';
      if (pw == 'generator') {
        final s = v('generator:source');
        if (s == 'wind') title = 'توربين رياح';
        if (s == 'solar') title = 'ألواح طاقة شمسية';
      }
      final kv = _kv(v('voltage'));
      if ((pw == 'tower' || pw == 'line') && kv != null && (int.tryParse(kv.split(' ').first) ?? 0) >= 100 && kv.contains('ك.ف')) {
        title = pw == 'tower' ? 'برج كهرباء ضغط عالي' : 'خط كهرباء ضغط عالي';
      }
      return (title, _j([nm(), kv == null ? null : 'جهد $kv', v('operator'), v('ref') == null ? null : 'رقم ${v('ref')}']),
          Icons.bolt, const Color(0xFFF59E0B), node ? 0 : 1);
    }

    final mm = v('man_made');
    if (mm != null) {
      final telecom = mm == 'communications_tower' ||
          ((mm == 'mast' || mm == 'tower' || mm == 'antenna') &&
              (v('tower:type') == 'communication' ||
                  v('communication:mobile_phone') == 'yes' ||
                  v('communication:radio') == 'yes' ||
                  v('communication:microwave') == 'yes'));
      if (telecom) {
        final op = _telco(v('operator') ?? v('brand') ?? v('network'));
        return (op == null ? 'برج اتصالات' : 'برج اتصالات $op', _j([nm(), v('height') == null ? null : 'ارتفاع ${v('height')} م']),
            Icons.cell_tower, const Color(0xFF7C3AED), 0);
      }
      return (_kManMade[mm] ?? 'منشأة', _j([nm(), v('height') == null ? null : 'ارتفاع ${v('height')} م', v('operator')]),
          mm.contains('water') || mm == 'storage_tank' ? Icons.water_drop : Icons.construction, const Color(0xFF475569), node ? 0 : 1);
    }

    final am = v('amenity');
    if (am != null) {
      final icon = switch (am) {
        'mosque' || 'place_of_worship' => Icons.mosque,
        'fuel' => Icons.local_gas_station,
        'restaurant' || 'fast_food' => Icons.restaurant,
        'cafe' => Icons.local_cafe,
        'hospital' || 'clinic' || 'doctors' || 'dentist' => Icons.local_hospital,
        'pharmacy' => Icons.local_pharmacy,
        'school' || 'kindergarten' || 'college' || 'university' => Icons.school,
        'bank' => Icons.account_balance,
        'atm' => Icons.atm,
        'parking' || 'parking_space' => Icons.local_parking,
        'police' => Icons.local_police,
        'drinking_water' || 'water_point' => Icons.water_drop,
        'toilets' => Icons.wc,
        'charging_station' => Icons.ev_station,
        _ => Icons.place,
      };
      return (_kAmenity[am] ?? 'خدمة', _j([nm(), v('operator'), v('brand')]), icon, const Color(0xFF2563EB), node ? 0 : 1);
    }

    final sh = v('shop');
    if (sh != null) {
      return (_kShop[sh] ?? 'محل', _j([nm(), v('brand')]), Icons.storefront, const Color(0xFFDB2777), node ? 0 : 1);
    }

    final to = v('tourism');
    if (to != null) {
      return (_kTourism[to] ?? 'معلم سياحي', _j([nm()]), to == 'camp_site' || to == 'caravan_site' ? Icons.holiday_village : Icons.attractions,
          const Color(0xFF0D9488), node ? 0 : 1);
    }

    final hi = v('historic');
    if (hi != null) {
      return (_kHistoric[hi] ?? 'معلم تاريخي', _j([nm()]), Icons.account_balance, const Color(0xFF92400E), node ? 0 : 1);
    }

    final na = v('natural');
    if (na != null && (node || !shape || na != 'wood')) {
      final ele = v('ele');
      return (_kNatural[na] ?? 'معلم طبيعي', _j([nm(), ele == null ? null : 'ارتفاع $ele م']),
          na == 'water' || na == 'spring' ? Icons.water : Icons.terrain, const Color(0xFF15803D), node ? 0 : 4);
    }

    final ba = v('barrier');
    if (ba != null) {
      return (_kBarrier[ba] ?? 'حاجز', _j([nm()]), Icons.fence, const Color(0xFF78716C), node ? 1 : 2);
    }

    final ae = v('aeroway');
    if (ae != null) {
      return (_kAero[ae] ?? 'منشأة مطار', _j([nm(), v('iata')]), Icons.flight, const Color(0xFF4F46E5), node ? 1 : 2);
    }

    final rw = v('railway');
    if (rw != null) {
      return (_kRail[rw] ?? 'سكة حديد', _j([nm()]), Icons.train, const Color(0xFF4F46E5), 2);
    }

    final bu = v('building');
    if (bu != null) {
      final lv = v('building:levels');
      return (_kBuilding[bu] ?? 'مبنى', _j([nm(), lv == null ? null : '$lv ${int.tryParse(lv) == 1 ? 'دور' : 'أدوار'}', v('addr:street')]),
          bu == 'apartments' || bu == 'commercial' || bu == 'office' || bu == 'retail' ? Icons.apartment : Icons.home, const Color(0xFF64748B), 2);
    }

    final hw = v('highway');
    if (hw != null) {
      final surf = switch (v('surface')) {
        'sand' => 'رملي',
        'unpaved' || 'dirt' || 'ground' || 'earth' || 'compacted' => 'ترابي',
        'gravel' || 'fine_gravel' => 'حصى',
        'asphalt' || 'paved' || 'concrete' => 'مسفلت',
        _ => null,
      };
      final ms = v('maxspeed');
      return (
        _kHighway[hw] ?? 'طريق',
        _j([nm(), v('ref'), ms == null ? null : 'السرعة المسموحة $ms', surf, v('lanes') == null ? null : '${v('lanes')} مسارات']),
        hw == 'speed_camera' ? Icons.videocam : (node ? Icons.traffic : Icons.add_road),
        hw == 'speed_camera' ? const Color(0xFFDC2626) : const Color(0xFF475569),
        node ? 0 : 3
      );
    }

    final ww = v('waterway');
    if (ww != null) {
      return (_kWater[ww] ?? 'مجرى مائي', _j([nm()]), Icons.water, const Color(0xFF0284C7), 3);
    }

    final le = v('leisure');
    if (le != null) {
      return (_kLeisure[le] ?? 'منطقة ترفيه', _j([nm()]), Icons.park, const Color(0xFF65A30D), node ? 1 : 4);
    }

    final lu = v('landuse');
    if (lu != null) {
      return (_kLanduse[lu] ?? 'منطقة', _j([nm()]), Icons.landscape, const Color(0xFF84A04B), 5);
    }

    if (v('boundary') == 'protected_area') {
      return ('محمية', _j([nm()]), Icons.park, const Color(0xFF16A34A), 5);
    }
    return null;
  }
}
