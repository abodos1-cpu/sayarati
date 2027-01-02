package com.example.sayarati.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.json.JSONObject
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class AppMode { PICKER, CAR, PHONE }

enum class FollowMode(val label: String, val icon: ImageVector) {
    FREE("بدون متابعة — اضغط ترجع المتابعة", Icons.Filled.LocationSearching),
    FIXED("متابعة المؤشر (زوم ثابت)", Icons.Filled.MyLocation),
    AUTO("متابعة + زوم تلقائي", Icons.Filled.ZoomOutMap),
    HEADING("متابعة + الخريطة تدور مع اتجاهك", Icons.Filled.Navigation)
}

data class Pt(
    val lat: Double,
    val lng: Double,
    val t: Long,
    val spd: Int = 0,
    val acc: Int = 0,
    val hdg: Int = -1
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("lat", lat)
        put("lng", lng)
        put("t", t)
        put("spd", spd)
        put("acc", acc)
        if (hdg >= 0) put("hdg", hdg)
    }

    fun distanceTo(other: Pt): Double = GeoMath.meters(lat, lng, other.lat, other.lng)

    companion object {
        fun fromJson(o: JSONObject): Pt = Pt(
            lat = o.optDouble("lat", 0.0),
            lng = o.optDouble("lng", 0.0),
            t = o.optLong("t", 0L),
            spd = o.optInt("spd", 0),
            acc = o.optInt("acc", 0),
            hdg = o.optInt("hdg", -1)
        )
    }
}

data class TripRecord(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val pts: List<Pt>,
    val distanceMeters: Double,
    val maxSpeedKmh: Int,
    val syncedToCloud: Boolean,
    val customName: String = ""
) {
    val durationMinutes: Long get() = ((endMs - startMs) / 60_000L).coerceAtLeast(1L)
}

object TripBuilder {
    private const val SPLIT_GAP_MS = 45L * 60L * 1000L // 45 min pause starts a new trip

    fun buildTrips(localPts: List<Pt>, cloudPts: List<Pt>): List<TripRecord> {
        val cloudTimes = cloudPts.mapTo(HashSet()) { it.t }
        val merged = LinkedHashMap<Long, Pt>()
        for (p in cloudPts) merged[p.t] = p
        for (p in localPts) merged.putIfAbsent(p.t, p)
        val sorted = merged.values.sortedBy { it.t }
        if (sorted.size < 2) return emptyList()

        val groups = mutableListOf<MutableList<Pt>>()
        var current = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val cur = sorted[i]
            if (cur.t - prev.t > SPLIT_GAP_MS) {
                if (current.size >= 2) groups.add(current)
                current = mutableListOf(cur)
            } else {
                current.add(cur)
            }
        }
        if (current.size >= 2) groups.add(current)

        return groups.mapNotNull { g ->
            var dist = 0.0
            var maxSpd = 0
            for (i in 1 until g.size) {
                dist += g[i - 1].distanceTo(g[i])
                if (g[i].spd > maxSpd) maxSpd = g[i].spd
            }
            if (g.first().spd > maxSpd) maxSpd = g.first().spd
            if (dist < 30.0 && g.size < 3) return@mapNotNull null
            val anySynced = g.any { it.t in cloudTimes }
            TripRecord(
                id = "trip_${g.first().t}",
                startMs = g.first().t,
                endMs = g.last().t,
                pts = g,
                distanceMeters = dist,
                maxSpeedKmh = maxSpd,
                syncedToCloud = anySynced
            )
        }.sortedByDescending { it.startMs }
    }
}

data class Pin(
    val id: String,
    val name: String,
    val icon: String = "pin",
    val lat: Double,
    val lng: Double,
    val t: Long,
    val u: Long,
    val category: String = "",
    val notes: String = ""
) {
    fun resolvedCategory(): String {
        val explicit = category.trim().lowercase(Locale.ROOT)
        if (explicit in setOf("home", "work", "kashta", "camp", "general")) return explicit
        val ic = icon.trim().lowercase(Locale.ROOT)
        val n = name.trim().lowercase(Locale.ROOT)
        return when {
            ic == "home" || ic == "house" || n.contains("بيت") || n.contains("منزل") || n.contains("home") -> "home"
            ic == "work" || ic == "office" || n.contains("عمل") || n.contains("دوام") || n.contains("مكتب") || n.contains("work") -> "work"
            ic == "tent" || ic == "camp" || n.contains("مخيم") || n.contains("خيمة") -> "camp"
            ic in setOf("fire", "tree", "water", "flag") || n.contains("كشت") || n.contains("فيض") || n.contains("روض") || n.contains("شعيب") || n.contains("وادي") || n.contains("نفود") -> "kashta"
            else -> "general"
        }
    }

    fun categoryLabelAr(): String = when (resolvedCategory()) {
        "home" -> "بيتي"
        "work" -> "عملي"
        "camp" -> "مخيم"
        "kashta" -> "كشتة"
        else -> "عام"
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("icon", icon)
        put("lat", lat)
        put("lng", lng)
        put("t", t)
        put("u", u)
        if (category.isNotBlank()) put("category", category)
        if (notes.isNotBlank()) put("notes", notes)
    }

    companion object {
        fun fromJson(o: JSONObject): Pin {
            val t = o.optLong("t", 0L)
            return Pin(
                id = o.optString("id").ifEmpty { "p$t" },
                name = o.optString("name", "مكان"),
                icon = o.optString("icon", "pin").ifEmpty { "pin" },
                lat = o.optDouble("lat", 0.0),
                lng = o.optDouble("lng", 0.0),
                t = t,
                u = o.optLong("u", t),
                category = o.optString("category", ""),
                notes = o.optString("notes", "")
            )
        }
    }
}

data class Place(
    val name: String,
    val sub: String,
    val lat: Double,
    val lng: Double,
    val dist: Double? = null,
    val icon: String = "📍",
    val categoryId: String = "",
    val categoryLabel: String = "",
    val brand: String = "",
    val cuisine: String = "",
    val openingHours: String = "",
    val phone: String = "",
    val website: String = "",
    val address: String = "",
    val features: List<String> = emptyList(),
    val popularityPct: Int = 0,
    val popularityLabel: String = "",
    val peakStatus: String = "",
    val osmId: String = "",
    val detourMeters: Double? = null,
    val detourMinutes: Int? = null,
    val communityRating: Double? = null,
    val communityCount: Int = 0,
    val communityRecommends: Int = 0
)

data class NearbyCat(
    val id: String,
    val label: String,
    val icon: String,
    val filter: String
)

val kNearbyCats = listOf(
    NearbyCat("fuel", "محطة بنزين", "⛽", """["amenity"="fuel"]"""),
    NearbyCat("cafe", "كوفي", "☕", """["amenity"="cafe"]"""),
    NearbyCat("pharmacy", "صيدلية", "💊", """["amenity"="pharmacy"]"""),
    NearbyCat("mosque", "مسجد", "🕌", """["amenity"="place_of_worship"]"""),
    NearbyCat("restaurant", "مطعم", "🍽️", """["amenity"~"^(restaurant|fast_food|cafe)$"]"""),
    NearbyCat("hospital", "مستشفى", "🏥", """["amenity"~"^(hospital|clinic)$"]"""),
    NearbyCat("market", "بقالة / تموينات", "🛒", """["shop"~"^(supermarket|convenience|grocery)$"]"""),
    NearbyCat("car_repair", "بنشر / ورشة", "🔧", """["shop"~"^(car_repair|tyres)$"]"""),
    NearbyCat("atm", "صراف / بنك", "🏧", """["amenity"~"^(atm|bank)$"]"""),
    NearbyCat("hotel", "فندق", "🏨", """["tourism"~"^(hotel|motel|guest_house)$"]"""),
    NearbyCat("mall", "مول", "🛍️", """["shop"="mall"]"""),
    NearbyCat("landmark", "معالم", "🏛️", """["tourism"~"^(attraction|viewpoint|museum)$"]""")
)

enum class RoutePreference(val id: String, val label: String) {
    FASTEST("fastest", "الأسرع"),
    NO_HIGHWAYS("no_highway", "بدون طرق سريعة"),
    SHORTEST("shortest", "الأقصر")
}

enum class DisplayMode(val id: String, val label: String) {
    AUTO("auto", "تلقائي (شروق/غروب)"),
    DAY("day", "نهاري دائماً"),
    NIGHT("night", "ليلي دائماً")
}

data class LaneInfo(
    val indications: List<String>,
    val valid: Boolean
)

data class NavStep(
    val text: String,
    val icon: String,
    val lat: Double,
    val lng: Double,
    var vi: Int = 0,
    val roadName: String = "",
    val roadRef: String = "",
    val destinations: String = "",
    val exitNum: Int? = null,
    val lanes: List<LaneInfo> = emptyList()
)

enum class TrafficSeverity(val colorHex: String, val label: String, val emoji: String) {
    FREE("#2563EB", "طريق سالك", "🔵"),
    MODERATE("#FACC15", "زحام متوسط", "🟡"),
    HEAVY("#EF4444", "زحام كثيف", "🔴"),
    SEVERE("#991B1B", "زحام شديد", "🛑")
}

data class TrafficSegment(
    val startIdx: Int,
    val endIdx: Int,
    val severity: TrafficSeverity
)

data class NavRoute(
    val pts: List<Pair<Double, Double>>,
    val cum: List<Double>,
    val steps: List<NavStep>,
    val distance: Double,
    val duration: Double,
    val summary: String = "",
    val preference: RoutePreference = RoutePreference.FASTEST,
    val trafficDelaySeconds: Double = 0.0,
    val trafficSegments: List<TrafficSegment> = emptyList(),
    val trafficSource: String = "smart" // "google", "tomtom", "smart"
) {
    val trafficDelayMinutes: Int
        get() = (trafficDelaySeconds / 60.0).roundToInt().coerceAtLeast(0)

    val freeFlowDuration: Double
        get() = (duration - trafficDelaySeconds).coerceAtLeast(30.0)

    val overallTrafficSeverity: TrafficSeverity
        get() {
            val ratio = if (freeFlowDuration > 30.0) duration / freeFlowDuration else 1.0
            val delayMin = trafficDelayMinutes
            return when {
                delayMin >= 15 || ratio >= 1.65 -> TrafficSeverity.SEVERE
                delayMin >= 7 || ratio >= 1.32 -> TrafficSeverity.HEAVY
                delayMin >= 2 || ratio >= 1.12 -> TrafficSeverity.MODERATE
                else -> TrafficSeverity.FREE
            }
        }
}

data class FasterRouteSuggestion(
    val route: NavRoute,
    val savedMinutes: Int,
    val reason: String = "مسار بديل أسرع بدون زحام"
)

data class CommuteEstimate(
    val kind: String, // "home" | "work"
    val title: String,
    val pin: Pin,
    val durationSeconds: Double,
    val distanceMeters: Double,
    val trafficDelaySeconds: Double,
    val severity: TrafficSeverity,
    val trafficSource: String
)

data class Tower(
    val lat: Double,
    val lng: Double,
    val net: Int,
    val radio: String,
    val range: Int,
    val source: String = ""
) {
    val isOsm: Boolean get() = source == "OSM" || radio == "OSM"
    val operator: String
        get() = when (net) {
            1 -> "STC"
            3 -> "موبايلي"
            4 -> "زين"
            5 -> "فيرجن"
            6 -> "ليبارا"
            else -> "برج اتصال"
        }
    val gen: String
        get() = when (radio.uppercase()) {
            "NR", "5G" -> "5G"
            "LTE", "4G" -> "4G"
            "UMTS", "3G" -> "3G"
            "GSM", "2G" -> "2G"
            "OSM", "WIKI", "" -> ""
            else -> radio
        }
    val displayLabel: String
        get() = if (gen.isNotEmpty()) "$operator $gen" else operator
    val colorHex: String
        get() = when (net) {
            1 -> "#A855F7" // STC vivid violet
            3 -> "#0EA5E9" // Mobily vivid sky cyan
            4 -> "#10B981" // Zain vivid emerald
            5 -> "#EF4444" // Virgin vivid red
            6 -> "#F59E0B" // Lebara vivid amber
            else -> "#F97316" // High-contrast signal orange (visible on Satellite & Desert)
        }
}

data class NamedPlace(
    val name: String,
    val kind: String,
    val lat: Double,
    val lng: Double,
    val rank: Int = 3
) {
    /** Clean Arabic cartographic label (mountain peak triangle ▲ is rendered via procedural peak_tri bitmap icon) */
    val displayName: String
        get() = name

    /** Procedural bitmap icon key for distinct desert cartographic rendering */
    val iconBadgeKey: String
        get() = when (kind) {
            "hijra" -> "town_dot_red"
            "jabal", "dahl", "laba" -> "peak_tri"
            "water" -> "well_drop_blue"
            else -> ""
        }

    /** Normalized category group ID for map settings filter toggles & summary counts */
    val categoryGroup: String
        get() = when (kind) {
            "wadi", "sabkha" -> "wadi"
            "jabal", "dahl", "laba" -> "jabal"
            "fayad", "rawda", "reserve" -> "fayad"
            "nafud", "ta3s" -> "nafud"
            "water" -> "water"
            "hijra" -> "hijra"
            else -> "other"
        }

    /** Theme-aware high-contrast desert cartographic label color (paired with crisp #FFFFFF 2.8px halo) */
    fun colorForTheme(themeId: String, darkBase: Boolean): String = when (kind) {
        "hijra" -> "#C62828"                                                // هجر وقرى ومراكز — أحمر قرمزي
        "reserve" -> "#2E7D32"                                              // محميات ملكية وطبيعية — أخضر غامق
        "jabal", "dahl", "laba" -> if (themeId == "topo_contour_3d") "#1B7A26" else "#3E2723" // جبال — أخضر بالتضاريس / بني-فحمي بالصحراء
        "wadi", "sabkha", "fayad", "rawda", "nafud", "ta3s" -> "#1A1A1A"    // أودية وفياض ونفود وطعوس — أسود فحمي
        "water" -> "#1565C0"                                                // آبار وموارد مياه — أزرق
        else -> "#1A1A1A"
    }

    /** Default desert label colors per category (desert_reserves palette) */
    val colorHex: String
        get() = colorForTheme("desert_reserves", darkBase = false)

    /** High-contrast variant retained for dark-only badges */
    val satelliteColorHex: String
        get() = when (kind) {
            "hijra" -> "#EF5350"
            "reserve" -> "#66BB6A"
            "jabal", "dahl", "laba" -> "#66BB6A"
            "water" -> "#42A5F5"
            else -> "#F8FAFC"
        }

    /** Dot / marker accent color aligned with category colors */
    val dotColorHex: String
        get() = colorHex

    fun toJson(): JSONObject = JSONObject().apply {
        put("n", name)
        put("k", kind)
        put("la", lat)
        put("lo", lng)
        put("r", rank)
    }

    companion object {
        fun fromJson(o: JSONObject): NamedPlace = NamedPlace(
            name = o.getString("n"),
            kind = o.getString("k"),
            lat = o.getDouble("la"),
            lng = o.getDouble("lo"),
            rank = o.optInt("r", 3)
        )
    }
}

data class MajorPoi(
    val name: String,
    val kind: String,
    val lat: Double,
    val lng: Double
) {
    val colorHex: String
        get() = when (kind) {
            "fuel" -> "#D97706"
            "hospital" -> "#DC2626"
            "university" -> "#7C3AED"
            "mall" -> "#DB2777"
            "airport" -> "#0369A1"
            else -> "#475569"
        }

    val rank: Int
        get() = when (kind) {
            "airport" -> 0
            "university" -> 1
            "hospital" -> 2
            "mall" -> 3
            else -> 4
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("n", name)
        put("k", kind)
        put("la", lat)
        put("lo", lng)
    }

    companion object {
        fun fromJson(o: JSONObject): MajorPoi = MajorPoi(
            name = o.getString("n"),
            kind = o.getString("k"),
            lat = o.getDouble("la"),
            lng = o.getDouble("lo")
        )
    }
}

/** Live everyday city service POI rendered on the map at zoom >= 14.5 with distinct badge & clickable Arabic label */
data class LiveViewportPoi(
    val name: String,
    val kind: String, // "grocery", "pharmacy", "fuel", "mosque", "restaurant"
    val lat: Double,
    val lng: Double,
    val sub: String = ""
) {
    val labelAr: String
        get() = when (kind) {
            "grocery" -> "تموينات / بقالة"
            "pharmacy" -> "صيدلية"
            "fuel" -> "محطة بنزين"
            "mosque" -> "مسجد"
            "restaurant" -> "مطعم / كوفي"
            else -> "خدمة"
        }

    val iconKey: String
        get() = "live-poi-$kind"

    val colorHex: String
        get() = when (kind) {
            "grocery" -> "#16A34A"
            "pharmacy" -> "#DC2626"
            "fuel" -> "#EA580C"
            "mosque" -> "#0D9488"
            "restaurant" -> "#D97706"
            else -> "#2563EB"
        }

    val satelliteColorHex: String
        get() = when (kind) {
            "grocery" -> "#86EFAC"
            "pharmacy" -> "#FCA5A5"
            "fuel" -> "#FDBA74"
            "mosque" -> "#5EEAD4"
            "restaurant" -> "#FCD34D"
            else -> "#93C5FD"
        }

    val sortRank: Int
        get() = when (kind) {
            "fuel" -> 1
            "pharmacy" -> 2
            "grocery" -> 3
            "mosque" -> 4
            "restaurant" -> 5
            else -> 6
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("n", name)
        put("k", kind)
        put("la", lat)
        put("lo", lng)
        if (sub.isNotBlank()) put("s", sub)
    }

    companion object {
        fun fromJson(o: JSONObject): LiveViewportPoi = LiveViewportPoi(
            name = o.getString("n"),
            kind = o.getString("k"),
            lat = o.getDouble("la"),
            lng = o.getDouble("lo"),
            sub = o.optString("s", "")
        )
    }
}

data class IdentifyHit(
    val title: String,
    val sub: String? = null,
    val icon: ImageVector,
    val color: Color,
    val score: Double = 0.0,
    val lat: Double? = null,
    val lng: Double? = null
)

enum class RoadHazardType(
    val id: String,
    val label: String,
    val shortLabel: String,
    val voicePhrase: String,
    val colorHex: String,
    val isTransient: Boolean = false
) {
    BUMP("bump", "مطب قوي", "مطب", "مطب قوي", "#F59E0B"),
    POTHOLE("pothole", "حفرة / طريق وعر", "حفرة", "حفرة في الطريق", "#EA580C"),
    RADAR("radar", "رادار / ساهر", "رادار", "رادار ساهر", "#EF4444"),
    AVG_SPEED_CAM("avg_radar", "ساهر متوسط السرعة", "متوسط سرعة", "منطقة ساهر قياس متوسط السرعة أمامك", "#B91C1C"),
    SAND("sand", "تغريز / رمل ناعم", "تغريز", "منطقة تغريز ورمل ناعم", "#CA8A04"),
    DUST_STORM("dust", "عجاج / سافي", "عجاج", "انتبه، عجاج أو سافي وانعدام رؤية أمامك", "#D97706", isTransient = true),
    CAMEL("camel", "إبل / حيوانات", "إبل", "انتبه، إبل أو حيوانات على الطريق", "#9333EA", isTransient = true),
    FLOOD("flood", "سيل / تجمّع مياه", "سيل", "سيل أو تجمّع مياه أمامك", "#0284C7", isTransient = true),
    POLICE("police", "نقطة تفتيش", "تفتيش", "نقطة تفتيش أمامك", "#2563EB", isTransient = true),
    TRAFFIC("traffic", "زحام / حادث مروري", "زحام", "انتبه، زحام مروري أو حادث أمامك", "#DC2626", isTransient = true);

    companion object {
        fun fromId(id: String): RoadHazardType =
            entries.firstOrNull { it.id == id } ?: BUMP
    }
}

enum class DrivingEnvMode(val id: String, val label: String) {
    CITY("city", "المدينة"),
    DESERT("desert", "البر");

    companion object {
        fun fromId(id: String?): DrivingEnvMode =
            entries.firstOrNull { it.id == id } ?: CITY
    }
}

data class ParkingSpotRecord(
    val lat: Double,
    val lng: Double,
    val savedAtMs: Long = System.currentTimeMillis(),
    val floorLabel: String = "",
    val pillarCode: String = "",
    val note: String = "",
    val photoPath: String = "",
    val btDeviceName: String = "",
    val autoSaved: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("lat", lat)
        put("lng", lng)
        put("t", savedAtMs)
        put("fl", floorLabel)
        put("pl", pillarCode)
        put("nt", note)
        put("ph", photoPath)
        put("bt", btDeviceName)
        put("au", autoSaved)
    }

    companion object {
        fun fromJson(o: JSONObject): ParkingSpotRecord? {
            val la = o.optDouble("lat", Double.NaN)
            val lo = o.optDouble("lng", Double.NaN)
            if (la.isNaN() || lo.isNaN()) return null
            return ParkingSpotRecord(
                lat = la,
                lng = lo,
                savedAtMs = o.optLong("t", System.currentTimeMillis()),
                floorLabel = o.optString("fl", ""),
                pillarCode = o.optString("pl", ""),
                note = o.optString("nt", ""),
                photoPath = o.optString("ph", ""),
                btDeviceName = o.optString("bt", ""),
                autoSaved = o.optBoolean("au", false)
            )
        }
    }
}

data class RoadHazard(
    val id: String,
    val userId: String,
    val reporterName: String,
    val type: RoadHazardType,
    val note: String = "",
    val lat: Double,
    val lng: Double,
    val hdg: Int = -1,
    val convoyCode: String = "",
    val confirmCount: Int = 1,
    val goneCount: Int = 0,
    val recordedAt: Long = System.currentTimeMillis()
) {
    /** Hide debunked hazards (gone votes clearly outnumber confirmations) or stale transient hazards (>24h) */
    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (goneCount >= confirmCount + 2) return false
        if (type.isTransient && nowMs - recordedAt > 24L * 3600L * 1000L && confirmCount < 3) return false
        return true
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("u", userId)
        put("rn", reporterName)
        put("t", type.id)
        put("n", note)
        put("la", lat)
        put("lo", lng)
        put("h", hdg)
        put("cc", convoyCode)
        put("cf", confirmCount)
        put("gn", goneCount)
        put("at", recordedAt)
    }

    companion object {
        fun fromJson(o: JSONObject): RoadHazard = RoadHazard(
            id = o.getString("id"),
            userId = o.optString("u", ""),
            reporterName = o.optString("rn", "سائق"),
            type = RoadHazardType.fromId(o.optString("t", "bump")),
            note = o.optString("n", ""),
            lat = o.getDouble("la"),
            lng = o.getDouble("lo"),
            hdg = o.optInt("h", -1),
            convoyCode = o.optString("cc", ""),
            confirmCount = o.optInt("cf", 1),
            goneCount = o.optInt("gn", 0),
            recordedAt = o.optLong("at", 0L)
        )
    }
}

data class ActiveHazardWarning(
    val hazard: RoadHazard,
    val distanceM: Int,
    val fromConvoy: Boolean = false
)

object GeoMath {
    private const val EARTH_RADIUS_M = 6371000.0

    fun meters(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val dLa = Math.toRadians(la2 - la1)
        val dLo = Math.toRadians(lo2 - lo1)
        val s = sin(dLa / 2).pow(2) + cos(Math.toRadians(la1)) * cos(Math.toRadians(la2)) * sin(dLo / 2).pow(2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(s.coerceIn(0.0, 1.0)))
    }

    fun bearing(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val rLa1 = Math.toRadians(la1)
        val rLa2 = Math.toRadians(la2)
        val dLo = Math.toRadians(lo2 - lo1)
        val y = sin(dLo) * cos(rLa2)
        val x = cos(rLa1) * sin(rLa2) - sin(rLa1) * cos(rLa2) * cos(dLo)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun movePoint(lat: Double, lng: Double, brg: Double, distM: Double): Pair<Double, Double> {
        val b = Math.toRadians(brg)
        val la = Math.toRadians(lat)
        val lo = Math.toRadians(lng)
        val dr = distM / EARTH_RADIUS_M
        val la2 = asin(sin(la) * cos(dr) + cos(la) * sin(dr) * cos(b))
        val lo2 = lo + atan2(sin(b) * sin(dr) * cos(la), cos(dr) - sin(la) * sin(la2))
        return Math.toDegrees(la2) to Math.toDegrees(lo2)
    }

    fun segDist(lat: Double, lng: Double, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val k = cos(lat * PI / 180.0)
        fun x(lo: Double) = lo * 111320.0 * k
        fun y(la: Double) = la * 110540.0
        val px = x(lng); val py = y(lat)
        val ax = x(a.second); val ay = y(a.first)
        val bx = x(b.second); val by = y(b.first)
        val dx = bx - ax; val dy = by - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
        val cx = ax + t * dx; val cy = ay + t * dy
        return sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy))
    }

    fun fmtDist(m: Double): String = if (m < 1000.0) {
        "${m.roundToInt()} م"
    } else if (m < 10000.0) {
        String.format(java.util.Locale.US, "%.1f كم", m / 1000.0)
    } else {
        "${(m / 1000.0).roundToInt()} كم"
    }

    fun dirName(b: Double): String {
        val names = arrayOf(
            "الشمال", "الشمال الشرقي", "الشرق", "الجنوب الشرقي",
            "الجنوب", "الجنوب الغربي", "الغرب", "الشمال الغربي"
        )
        return names[(((b + 22.5) % 360.0) / 45.0).toInt().coerceIn(0, 7)]
    }
}
