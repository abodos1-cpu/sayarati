package com.example.sayarati.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class Palette(
    val land: String,
    val water: String,
    val wood: String,
    val grass: String,
    val sand: String,
    val building: String,
    val road: String,
    val roadMajor: String,
    val casing: String,
    val label: String,
    val halo: String
)

data class SayTheme(
    val id: String,
    val name: String,
    val p: Palette,
    val relief: Boolean = false,
    val wadi: String? = null,
    val peaks: Boolean = false
)

data class BaseMapDef(
    val id: String,
    val name: String,
    val hint: String,
    val keyName: String? = null,
    val url: String? = null,
    val maxzoom: Int = 19
) {
    val isCustom: Boolean get() = url != null
}

data class MapConfigState(
    val themeId: String = "desert_reserves",
    val baseId: String = "openfreemap_vector",
    val overlays: Set<String> = setOf("trail", "pins", "names", "tracks", "hazards"),
    val customMaps: List<BaseMapDef> = emptyList(),
    val nightDim: Boolean = false,
    val googleRoadDirect: Boolean = true,
    val courseUpActive: Boolean = false
) {
    fun has(overlay: String): Boolean = overlay in overlays
    val styleOpts: Set<String> get() = overlays.intersect(setOf("relief", "contours", "borders", "nolabels", "rain"))
    val styleKey: String
        get() = "$baseId/$themeId/${if (nightDim) "n" else "d"}/${if (googleRoadDirect) "gd" else "gv"}/${if (courseUpActive) "cu" else "nu"}/${styleOpts.sorted().joinToString(",")}"
    val offlineOk: Boolean get() = baseId == "theme" || baseId == "openfreemap_vector"
    val offlineUrl: String get() = MapStyleEngine.BASE_URL
    val isDarkBase: Boolean
        get() = nightDim || (baseId == "theme" && themeId == "night") ||
            baseId in setOf(
                "google_hybrid", "google_sat", "esrimax", "esri", "esri_latest", "bing_aerial",
                "clarity", "carto_dark", "night_streets", "eox", "nasa", "nasamodis", "nasa_veg",
                "maptiler", "hybrid", "sentinel"
            )
}

object MapStyleEngine {
    const val BASE_URL = "https://tiles.openfreemap.org/styles/liberty"
    internal const val GOOGLE_ROAD_PRIMARY_TILE = "https://mt1.google.com/vt/lyrs=m&hl=ar&x={x}&y={y}&z={z}"
    internal const val GOOGLE_HYBRID_PRIMARY_TILE = "https://mt1.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}"
    internal const val GOOGLE_LABELS_OVERLAY_PRIMARY_TILE = "https://mt1.google.com/vt/lyrs=h&hl=ar&x={x}&y={y}&z={z}"
    internal const val ESRI_STREET_TILE = "https://services.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}"
    internal const val ESRI_DARK_BASE_TILE = "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/{z}/{y}/{x}"
    internal const val ESRI_DARK_REF_TILE = "https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/{z}/{y}/{x}"

    private val GOOGLE_ROAD_AR_TILES = listOf(
        GOOGLE_ROAD_PRIMARY_TILE,
        "https://mt0.google.com/vt/lyrs=m&hl=ar&x={x}&y={y}&z={z}",
        "https://mt2.google.com/vt/lyrs=m&hl=ar&x={x}&y={y}&z={z}",
        "https://mt3.google.com/vt/lyrs=m&hl=ar&x={x}&y={y}&z={z}"
    )
    private val GOOGLE_HYBRID_AR_TILES = listOf(
        GOOGLE_HYBRID_PRIMARY_TILE,
        "https://mt0.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}",
        "https://mt2.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}",
        "https://mt3.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}"
    )
    private val GOOGLE_LABELS_OVERLAY_AR_TILES = listOf(
        GOOGLE_LABELS_OVERLAY_PRIMARY_TILE,
        "https://mt0.google.com/vt/lyrs=h&hl=ar&x={x}&y={y}&z={z}",
        "https://mt2.google.com/vt/lyrs=h&hl=ar&x={x}&y={y}&z={z}",
        "https://mt3.google.com/vt/lyrs=h&hl=ar&x={x}&y={y}&z={z}"
    )
    private val GOOGLE_TERRAIN_AR_TILES = listOf(
        "https://mt1.google.com/vt/lyrs=p&hl=ar&x={x}&y={y}&z={z}",
        "https://mt0.google.com/vt/lyrs=p&hl=ar&x={x}&y={y}&z={z}",
        "https://mt2.google.com/vt/lyrs=p&hl=ar&x={x}&y={y}&z={z}",
        "https://mt3.google.com/vt/lyrs=p&hl=ar&x={x}&y={y}&z={z}"
    )
    private const val GLYPHS = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"
    private const val PLANET_TILEJSON_URL = "https://tiles.openfreemap.org/planet"
    private const val LIBERTY_CACHE_FILE = "style_liberty_raw_v2.json"
    private const val LIBERTY_REFRESH_MS = 24L * 3600L * 1000L
    private const val PLANET_VERIFY_TTL_MS = 6L * 3600L * 1000L
    private const val LIBERTY_FETCH_TIMEOUT_MS = 3_000L

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fastHttpClient by lazy {
        HttpShared.client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }
    private val libertyHttpClient by lazy {
        HttpShared.client.newBuilder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(LIBERTY_FETCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    @Volatile internal var disableLibertyNetworkForTest: Boolean = false
    @Volatile private var libertyMemoryJson: String? = null
    @Volatile private var libertyRefreshedAt: Long = 0L
    @Volatile private var verifiedPlanetTiles: List<String>? = null
    @Volatile private var planetCheckedAt: Long = 0L
    @Volatile private var planetLastFailedAt: Long = 0L
    @Volatile private var cachedRadarPath: String? = null
    @Volatile private var cachedRadarAt: Long = 0L
    private val resolvedStyleCache = ConcurrentHashMap<String, String>()

    /** Clean, deduplicated catalog of 5 distinct high-craft themes */
    val themes = listOf(
        SayTheme(
            "desert_reserves", "الصحراء والمحميات",
            Palette("#EFE8D8", "#63B3ED", "#B8DFAA", "#D4E8C5", "#C8A464", "#CFC3AE", "#FFFFFF", "#E68A2E", "#9C8462", "#1A1A1A", "#FFFFFF"),
            relief = false, wadi = "#1565C0", peaks = true
        ),
        SayTheme(
            "topo_contour_3d", "التضاريس والكنتور 3D",
            Palette("#EAE5DA", "#1E88E5", "#229A2E", "#A8DDA8", "#E0CFA8", "#CCC3B4", "#FFFFFF", "#F2A93B", "#8A8275", "#1A1A1A", "#FFFFFF"),
            relief = true, wadi = "#1E88E5", peaks = true
        ),
        SayTheme(
            "rahal", "رحال الذهبي",
            Palette("#F6F2E4", "#63B3ED", "#B8DFAA", "#C6E6B5", "#F2D2A9", "#E3D6BF", "#FFFFFF", "#E65100", "#B89A6A", "#1E1E1E", "#FFFFFF"),
            relief = true, wadi = "#1565C0", peaks = true
        ),
        SayTheme(
            "clear", "طريق واضح (مدن)",
            Palette("#F4F4EE", "#5BA3E0", "#9BCB7A", "#BFE0A0", "#F0E2A8", "#E4E0D6", "#FFFFFF", "#FFB300", "#7A6A3A", "#000000", "#FFFFFF")
        ),
        SayTheme(
            "night", "ليلي تكتيكي",
            Palette("#0F1722", "#0B3954", "#14301F", "#173524", "#262822", "#1B2634", "#475569", "#60A5FA", "#1E293B", "#F1F5F9", "#090F17")
        )
    )

    /** Complete, verified catalog of keyless satellite, street, terrain, night, flood/spring & optional-key base maps */
    val builtinBaseMaps = listOf(
        BaseMapDef("openfreemap_vector", "خريطة الشوارع العربية (فيكتور)", "أسماء شوارع عربية معتدلة دائماً مع دوران 360°", maxzoom = 19),
        BaseMapDef("google_hybrid", "ستلايت Google + أسماء عربية", "أعلى دقة (زوم 20) مع شوارع وأحياء عربية كاملة", maxzoom = 20),
        BaseMapDef("google_sat", "ستلايت Google (صافي)", "أقمار صناعية عالية الدقة بدون كتابات (زوم 20)", maxzoom = 20),
        BaseMapDef("clarity", "ستلايت Esri Maxar Clarity", "أرشيف صور فضائية نقي بدون غيوم للصحراء والمدن", maxzoom = 18),
        BaseMapDef("esri_latest", "ستلايت Esri World Imagery (الأحدث)", "أحدث صور الأقمار الصناعية العالمية عالية التغطية", maxzoom = 19),
        BaseMapDef("bing_aerial", "ستلايت Bing Aerial", "تصوير جوي واضح وبديل ممتاز للمدن والطرق والبر", maxzoom = 19),
        BaseMapDef("google_road", "خريطة الشوارع العربية (قوقل)", "شوارع وأحياء ومخططات مدن عربية بدقة 100% ومبانٍ واضحة", maxzoom = 20),
        BaseMapDef("google_terrain", "خريطة التضاريس والجبال العربية", "تضاريس وارتفاعات وجبال مع شوارع المدن والمسميات العربية", maxzoom = 17),
        BaseMapDef("opentopo", "طبوغرافي جبلي (تضاريس وارتفاعات)", "عرض طبوغرافي للوديان والجبال مع مخططات المدن العربية", maxzoom = 17),
        BaseMapDef("esri_streets", "خريطة الشوارع العالمية (Esri)", "تصميم نهاري مريح للعين بمخططات شوارع ومبانٍ كاملة بدون مفتاح", maxzoom = 19),
        BaseMapDef("night_streets", "خريطة الشوارع الليلية (داكنة)", "خريطة ليلية داكنة فائقة الوضوح لشاشة السيارة بدون مفتاح", maxzoom = 20),
        BaseMapDef("eox", "سنتينل-2 الصافي (كشف الربيع)", "تجميع سنوي صافي لإظهار الغطاء الأخضر والفياض", maxzoom = 14),
        BaseMapDef("nasa_veg", "كشف الربيع والمياه (ناسا VIIRS)", "يبرز الغطاء النباتي بالأخضر والسيول والمياه بالأزرق", maxzoom = 9),
        BaseMapDef("nasa", "ناسا مباشر يومي (السيول والسحب)", "تحديث قمر صناعي يومي لمتابعة السيول والسحب والربيع", maxzoom = 9),
        BaseMapDef("maptiler", "ستلايت MapTiler فائق الدقة", "صور MapTiler الفضائية (يتطلب مفتاح MapTiler اختياري)", keyName = "maptiler", maxzoom = 20),
        BaseMapDef("hybrid", "ستلايت MapTiler هجين + شوارع", "ستلايت MapTiler مع شبكة الطرق (يتطلب مفتاح MapTiler اختياري)", keyName = "maptiler", maxzoom = 20),
        BaseMapDef("sentinel", "سنتينل-2 مباشر (كوبرنيكوس)", "صور كوبرنيكوس الحديثة كل 5 أيام (يتطلب مفتاح Sentinel اختياري)", keyName = "sentinel", maxzoom = 16)
    )

    internal fun normalizeThemeId(id: String): String = when (id) {
        "sahara", "kashta", "desert", "sand", "bar" -> "desert_reserves"
        "topo", "relief", "oasis", "osmand" -> "topo_contour_3d"
        else -> if (themes.any { it.id == id }) id else "desert_reserves"
    }

    internal fun normalizeBaseId(id: String): String = when (id) {
        "nasamodis" -> "nasa"
        "esrimax", "esri" -> "esri_latest"
        "esri_topo" -> "google_terrain"
        "carto_voyager" -> "esri_streets"
        "carto_dark" -> "night_streets"
        else -> id
    }

    /** Pre-warms resolved styles in memory so first theme/base render is instant (0ms). */
    fun prewarmAsync() {
        bgScope.launch {
            runCatching { resolveStyle(_config.value) }
        }
    }

    private val _config = MutableStateFlow(loadInitial())
    val config: StateFlow<MapConfigState> = _config.asStateFlow()

    private fun loadInitial(): MapConfigState {
        return runCatching {
            val custom = loadCustomMaps()
            val rawBase = normalizeBaseId(AppPrefs.mapBase)
            val safeBase = when {
                rawBase == "theme" -> "theme"
                custom.any { it.id == rawBase } -> rawBase
                else -> {
                    val def = builtinBaseMaps.firstOrNull { it.id == rawBase }
                    if (def != null && isAvailable(def)) rawBase else "openfreemap_vector"
                }
            }
            MapConfigState(
                themeId = normalizeThemeId(AppPrefs.mapTheme),
                baseId = safeBase,
                overlays = AppPrefs.mapOverlays,
                customMaps = custom,
                googleRoadDirect = AppPrefs.googleRoadDirectTiles
            )
        }.getOrElse { MapConfigState() }
    }

    fun reload() {
        _config.value = loadInitial()
    }

    fun setGoogleRoadDirect(enabled: Boolean) {
        val cur = _config.value
        AppPrefs.googleRoadDirectTiles = enabled
        resolvedStyleCache.clear()
        _config.value = cur.copy(googleRoadDirect = enabled)
    }

    fun setCourseUpActive(active: Boolean) {
        val cur = _config.value
        if (cur.courseUpActive == active) return
        _config.value = cur.copy(courseUpActive = active)
    }

    fun supportsCourseUpVector(cfg: MapConfigState = _config.value): Boolean =
        cfg.baseId in setOf("theme", "google_road", "esri_streets", "night_streets")

    /**
     * Returns true when the currently displayed map relies on static raster PNG/JPEG tiles
     * (where text is baked into pixels and would invert upside-down if the map bearing rotates).
     * Pure vector maps (`openfreemap_vector`) always return false and support 360° Course-Up rotation.
     */
    fun isRasterBakedTextStyle(cfg: MapConfigState = _config.value): Boolean {
        if (cfg.baseId == "openfreemap_vector") return false
        val usingVectorForCourseUp = cfg.courseUpActive && !AppPrefs.lockNorthUpOnRaster.value && supportsCourseUpVector(cfg)
        if (usingVectorForCourseUp) return false
        return cfg.baseId in setOf(
            "theme", "google_road", "google_hybrid", "google_sat", "google_terrain",
            "esri_streets", "esri_latest", "clarity", "bing_aerial",
            "night_streets", "opentopo", "eox", "nasa", "nasa_veg"
        )
    }

    internal fun clearLibertyCacheForTest() {
        libertyMemoryJson = null
        libertyRefreshedAt = 0L
        verifiedPlanetTiles = null
        planetCheckedAt = 0L
        planetLastFailedAt = 0L
        resolvedStyleCache.clear()
    }

    internal fun seedLibertyForTest(json: JSONObject?) {
        libertyMemoryJson = json?.toString()
        libertyRefreshedAt = if (json != null) System.currentTimeMillis() else 0L
        verifiedPlanetTiles = if (json != null) listOf("https://tiles.openfreemap.org/planet/{z}/{x}/{y}.pbf") else null
        planetCheckedAt = if (json != null) System.currentTimeMillis() else 0L
        planetLastFailedAt = 0L
        resolvedStyleCache.clear()
    }

    private val SAFE_SENTINEL_ID_REGEX = Regex("^[A-Za-z0-9_-]{8,80}$")

    /** Validates user-supplied custom tile/style URLs: public HTTPS only, no credentials, no private/local hosts. */
    fun validateCustomMapUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 500) return null
        // Temporarily replace XYZ placeholders so HttpUrl parser validates scheme & host strictly
        val probe = trimmed
            .replace("{z}", "0")
            .replace("{x}", "0")
            .replace("{y}", "0")
            .replace("{s}", "a")
        val validated = com.example.sayarati.service.CustomSaudiVoicePack.validatePublicHttpsUrl(probe, resolveDns = false)
            ?: return null
        if (!validated.isHttps) return null
        return trimmed
    }

    private fun loadCustomMaps(): List<BaseMapDef> {
        val out = mutableListOf<BaseMapDef>()
        runCatching {
            val arr = JSONArray(AppPrefs.customMapsJson)
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val safeUrl = validateCustomMapUrl(m.optString("url", "")) ?: continue
                out.add(
                    BaseMapDef(
                        id = m.getString("id"),
                        name = m.getString("name"),
                        hint = "خريطة أضفتها",
                        url = safeUrl,
                        maxzoom = m.optInt("maxzoom", 19).coerceIn(1, 22)
                    )
                )
            }
        }
        return out
    }

    private fun saveCustomMaps(list: List<BaseMapDef>) {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("name", b.name)
                put("url", b.url)
                put("maxzoom", b.maxzoom)
            })
        }
        AppPrefs.customMapsJson = arr.toString()
    }

    fun allBaseMaps(): List<BaseMapDef> = builtinBaseMaps + _config.value.customMaps

    /** Returns only maps ready to use immediately (free maps + custom maps + optional-key maps only if their key was manually entered). */
    fun visibleBaseMaps(): List<BaseMapDef> =
        builtinBaseMaps.filter { isAvailable(it) } + _config.value.customMaps

    fun isAvailable(b: BaseMapDef): Boolean = when (b.keyName) {
        null -> true
        "maptiler" -> Keys.isSet(Keys.mapTiler)
        "sentinel" -> Keys.isSet(Keys.sentinel)
        else -> true
    }

    fun setTheme(id: String) {
        val normId = normalizeThemeId(id)
        val cur = _config.value
        val nextOverlays = when (normId) {
            "desert_reserves" -> cur.overlays + setOf("names", "tracks", "borders")
            "topo_contour_3d", "rahal" -> cur.overlays + setOf("names", "tracks", "relief", "contours")
            else -> cur.overlays
        }
        AppPrefs.mapTheme = normId
        if (normId != "night") AppPrefs.dayMapTheme = normId
        AppPrefs.mapBase = "theme"
        AppPrefs.mapOverlays = nextOverlays
        _config.value = cur.copy(themeId = normId, baseId = "theme", overlays = nextOverlays)
    }

    /** Automatically applies night theme or night raster eye-comfort dimming without losing the user's daytime theme. */
    fun applyNightMode(isNight: Boolean) {
        val cur = _config.value
        val targetTheme = if (cur.baseId == "theme") {
            if (isNight) "night" else AppPrefs.dayMapTheme
        } else {
            cur.themeId
        }
        if (cur.nightDim == isNight && cur.themeId == targetTheme) return
        if (cur.baseId == "theme") {
            AppPrefs.mapTheme = targetTheme
        }
        _config.value = cur.copy(themeId = targetTheme, nightDim = isNight)
    }

    fun setBase(id: String) {
        val norm = normalizeBaseId(id)
        val cur = _config.value
        AppPrefs.mapBase = norm
        _config.value = cur.copy(baseId = norm)
    }

    fun setOverlay(id: String, on: Boolean) {
        val cur = _config.value
        val next = if (on) cur.overlays + id else cur.overlays - id
        AppPrefs.mapOverlays = next
        _config.value = cur.copy(overlays = next)
    }

    fun addCustomMap(name: String, url: String, maxzoom: Int = 19): BaseMapDef? {
        val safeUrl = validateCustomMapUrl(url) ?: return null
        val b = BaseMapDef(
            id = "c${System.currentTimeMillis()}",
            name = name.trim().take(48).ifBlank { "خريطتي" },
            hint = "خريطة أضفتها",
            keyName = null,
            url = safeUrl,
            maxzoom = maxzoom.coerceIn(1, 22)
        )
        val nextCustom = _config.value.customMaps + b
        saveCustomMaps(nextCustom)
        AppPrefs.mapBase = b.id
        _config.value = _config.value.copy(customMaps = nextCustom, baseId = b.id)
        return b
    }

    fun removeCustomMap(id: String) {
        val cur = _config.value
        val nextCustom = cur.customMaps.filterNot { it.id == id }
        saveCustomMaps(nextCustom)
        val nextBase = if (cur.baseId == id) "google_hybrid" else cur.baseId
        AppPrefs.mapBase = nextBase
        _config.value = cur.copy(customMaps = nextCustom, baseId = nextBase)
    }

    suspend fun resolveStyle(cfg: MapConfigState = _config.value): String {
        val lockNorth = AppPrefs.lockNorthUpOnRaster.value
        val useCourseUpVector = cfg.courseUpActive && !lockNorth && supportsCourseUpVector(cfg)
        val key = "${cfg.styleKey}/${if (useCourseUpVector) "vec" else "std"}"
        // Instant 0ms memory-cache hit for non-radar styles
        if ("rain" !in cfg.styleOpts) {
            resolvedStyleCache[key]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val result = if (useCourseUpVector) {
                val vec = buildCourseUpVectorStyle(isNight = cfg.isDarkBase || cfg.nightDim)
                if ("rain" in cfg.styleOpts && vec.trimStart().startsWith("{")) {
                    runCatching { JSONObject(vec).also { addRainRadar(it) }.toString() }.getOrDefault(vec)
                } else vec
            } else if (cfg.baseId == "theme") {
                buildThemeStyle(normalizeThemeId(cfg.themeId), cfg.styleOpts, nightDim = cfg.nightDim)
            } else {
                val base = buildBaseStyle(normalizeBaseId(cfg.baseId), labels = !cfg.has("nolabels"), nightDim = cfg.nightDim)
                if ("rain" in cfg.styleOpts && base.trimStart().startsWith("{")) {
                    runCatching {
                        val st = JSONObject(base)
                        addRainRadar(st)
                        st.toString()
                    }.getOrDefault(base)
                } else base
            }
            if ("rain" !in cfg.styleOpts && result.trimStart().startsWith("{")) {
                if (resolvedStyleCache.size >= 16) resolvedStyleCache.clear()
                resolvedStyleCache[key] = result
            }
            result
        }
    }

    /** Returns a MapLibre-compatible local style URI for OfflineManager (guaranteed Google Arabic streets or satellite with Arabic glyphs preserved). */
    fun prepareOfflineStyleUri(includeSatellite: Boolean): String {
        val baseId = if (includeSatellite) "google_hybrid" else "google_road"
        val tileUrl = if (includeSatellite) GOOGLE_HYBRID_PRIMARY_TILE else GOOGLE_ROAD_PRIMARY_TILE
        val attribution = if (includeSatellite) "Google Satellite Offline" else "Google Arabic Streets Offline"
        val offlineJson = JSONObject(
            rasterStyle(
                baseId,
                tileUrl,
                attribution,
                17
            )
        ).apply {
            // Embed a lightweight Arabic glyph-referencing layer so OfflineManager caches Arabic PBF fonts for offline desert names
            optJSONObject("sources")?.put("say-offline-glyph-seed", JSONObject().apply {
                put("type", "geojson")
                put("data", JSONObject().put("type", "FeatureCollection").put("features", JSONArray()))
            })
            optJSONArray("layers")?.put(JSONObject().apply {
                put("id", "say-offline-glyph-seed-layer")
                put("type", "symbol")
                put("source", "say-offline-glyph-seed")
                put("layout", JSONObject().apply {
                    put("text-field", "وادي شعيب جبل نفود فيضة روضة")
                    put("text-font", JSONArray().put("Noto Sans Bold").put("Noto Sans Regular"))
                    put("text-size", 12)
                })
            })
        }.toString()
        val fileName = if (includeSatellite) "offline_sat_hybrid_style.json" else "offline_street_ar_style.json"
        val file = FileStore.file(fileName)
        runCatching { file.writeText(offlineJson) }
        return android.net.Uri.fromFile(file).toString()
    }

    private fun httpGetString(url: String): String? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
        fastHttpClient.newCall(req).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()

    private const val BRIGHT_FALLBACK_URL = "https://tiles.openfreemap.org/styles/bright"

    private fun httpGetStringWithRetry(urls: List<String>, maxAttempts: Int = 3): String? {
        for (attempt in 0 until maxAttempts) {
            for (url in urls) {
                val res = httpGetString(url)
                if (!res.isNullOrBlank() && res.trimStart().startsWith("{")) return res
            }
            if (attempt < maxAttempts - 1) {
                runCatching { Thread.sleep(250L * (attempt + 1)) }
            }
        }
        return null
    }

    private const val SPRITE_URL = "https://tiles.openfreemap.org/sprites/liberty/sprite"
    private const val MIN_VALID_LIBERTY_LAYERS = 30

    private fun httpGetLibertyTimed(url: String): String? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
        libertyHttpClient.newCall(req).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()

    /**
     * Strictly validates any loaded or cached Liberty vector style JSON:
     * must contain `sources.openmaptiles` AND `layers.length() > 30`.
     * Prevents corrupted, truncated, or minimal JSON caches from hiding city layouts & Arabic labels.
     */
    internal fun isValidLibertyStyle(json: JSONObject?): Boolean {
        if (json == null) return false
        val sources = json.optJSONObject("sources") ?: return false
        if (!sources.has("openmaptiles")) return false
        val layers = json.optJSONArray("layers") ?: return false
        return layers.length() > MIN_VALID_LIBERTY_LAYERS
    }

    /** Verifies the style actually has visible city/highway road line layers so we never render an empty sandy sheet. */
    internal fun hasVisibleRoadLayers(json: JSONObject?): Boolean {
        if (json == null) return false
        val layers = json.optJSONArray("layers") ?: return false
        var visibleRoads = 0
        for (i in 0 until layers.length()) {
            val l = layers.optJSONObject(i) ?: continue
            if (l.optString("type") != "line") continue
            val layout = l.optJSONObject("layout")
            if (layout?.optString("visibility") == "none") continue
            val id = l.optString("id").lowercase(Locale.US)
            val srcLayer = l.optString("source-layer").lowercase(Locale.US)
            if (hasAny(id, listOf("rail", "aeroway", "ferry", "cablecar", "boundary", "waterway"))) continue
            val isRoad = srcLayer == "transportation" || hasAny(id, listOf("road_", "highway", "bridge_", "tunnel_"))
            if (isRoad) visibleRoads++
        }
        return visibleRoads >= 3
    }

    /** Guaranteed 100% Arabic Google Street Map raster tiles (instant load, full Saudi city blocks & streets). */
    internal fun googleRoadRasterStyle(nightDim: Boolean = false): String =
        if (nightDim) nightStreetStyle() else rasterStyle(
            id = "google_road",
            tileUrls = GOOGLE_ROAD_AR_TILES,
            attribution = "Google Maps Arabic Streets",
            maxzoom = 20,
            nightDim = false
        )

    /**
     * Guaranteed keyless, watermark-free Dark Night Street Map:
     * - Zoom 0..20: Esri World Dark Gray Canvas Base (true deep dark charcoal roads, blocks & water — ZERO API key, ZERO watermark)
     * - Zoom 0..12: Esri Dark Gray Reference for clean wide-area city names
     * - Zoom 0..20: Google Transparent Arabic Roads & Labels overlay (`lyrs=h&hl=ar`) for full Saudi streets, highways & Arabic names at every zoom!
     */
    internal fun nightStreetStyle(): String {
        val sources = JSONObject().apply {
            put("esri_dark_base", JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().put(ESRI_DARK_BASE_TILE))
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 16)
                put("attribution", "Tiles © Esri Dark Gray Canvas")
            })
            put("esri_dark_ref", JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().put(ESRI_DARK_REF_TILE))
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 16)
                put("attribution", "Tiles © Esri Dark Gray Reference")
            })
            put("google_labels_ar", JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().apply { GOOGLE_LABELS_OVERLAY_AR_TILES.forEach { put(it) } })
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 20)
                put("attribution", "Google Arabic Road Overlay")
            })
        }
        val layers = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "background")
                put("type", "background")
                put("paint", JSONObject().put("background-color", "#0F1722"))
            })
            put(JSONObject().apply {
                put("id", "esri_dark_base")
                put("type", "raster")
                put("source", "esri_dark_base")
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 120)
                })
            })
            put(JSONObject().apply {
                put("id", "esri_dark_ref")
                put("type", "raster")
                put("source", "esri_dark_ref")
                put("maxzoom", 13.0)
                put("paint", JSONObject().apply {
                    put("raster-opacity", JSONArray("""["interpolate",["linear"],["zoom"],0,0.85,11.5,0.70,13.0,0.0]"""))
                })
            })
            put(JSONObject().apply {
                put("id", "google_labels_ar")
                put("type", "raster")
                put("source", "google_labels_ar")
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 120)
                    put("raster-brightness-max", 0.90)
                    put("raster-opacity", 0.95)
                })
            })
        }
        return JSONObject().apply {
            put("version", 8)
            put("glyphs", GLYPHS)
            put("sources", sources)
            put("layers", layers)
        }.toString()
    }

    internal fun openMapTilesSourceJson(): JSONObject = JSONObject().apply {
        put("type", "vector")
        val verified = verifiedPlanetTiles
        if (!verified.isNullOrEmpty()) {
            put("tiles", JSONArray().apply { verified.forEach { put(it) } })
            put("minzoom", 0)
            put("maxzoom", 14)
            put("scheme", "xyz")
        } else {
            put("url", PLANET_TILEJSON_URL)
        }
    }

    /**
     * Dedicated cartographic builder for «الصحراء والمحميات» (`desert_reserves`) across ALL of Saudi Arabia:
     * - Warm parchment background `#EFE8D8` + guaranteed Google Arabic Streets base (`google_road`, z0..20)
     *   so Saudi city neighborhoods, commercial blocks, buildings, and streets stay 100% crisp on zoom-in.
     * - Nafud / Dahna / Empty Quarter dunes (`landcover` `class == "sand"`): `#DFC186` base + `sand_stipple` fill-pattern.
     * - Royal & Natural Reserves (`park` & `boundary`, `national_park`/`protected_area`/`nature_reserve`):
     *   `reserve_hatch` 45° green diagonal fill-pattern + `#2E7D32` 2.2px solid border from zoom 6.
     * - Asphalt highways (`#E68A2E` / `#9C6A32`), secondary roads (`#FFFFFF` / `#9C8462`), wadis (`#1565C0`),
     *   and dedicated dashed brown desert dirt tracks (`say-desert-tracks`, `#6B4F35`, `[2.2, 1.8]`, minzoom 9.5).
     */
    internal fun buildDesertReservesStyle(opts: Set<String>, nightDim: Boolean = false): String {
        if (nightDim) {
            val dark = nightStreetStyle()
            return if ("rain" in opts) runCatching { JSONObject(dark).also { addRainRadar(it) }.toString() }.getOrDefault(dark) else dark
        }
        val roadTiles = JSONArray().apply { GOOGLE_ROAD_AR_TILES.forEach { put(it) } }
        val sources = JSONObject().apply {
            put("google_road", JSONObject().apply {
                put("type", "raster")
                put("tiles", roadTiles)
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 20)
                put("attribution", "Google Maps Arabic Streets")
            })
            put("openmaptiles", openMapTilesSourceJson())
        }
        val reserveFilter = JSONArray("""["in","class","national_park","protected_area","nature_reserve"]""")
        val desertTracksFilter = JSONArray(
            """["any",["in","class","track","path"],["in","surface","unpaved","dirt","sand","gravel"]]"""
        )
        val layers = JSONArray().apply {
            // 1. Warm paper desert background
            put(JSONObject().apply {
                put("id", "background")
                put("type", "background")
                put("paint", JSONObject().put("background-color", "#EFE8D8"))
            })
            // 2. Guaranteed Saudi city streets, neighborhoods, buildings & Arabic labels underneath (zoom 0..20)
            put(JSONObject().apply {
                put("id", "google_road")
                put("type", "raster")
                put("source", "google_road")
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 120)
                    put("raster-hue-rotate", 354)
                    put("raster-saturation", 0.14)
                    put("raster-contrast", 0.08)
                    put("raster-brightness-max", 0.96)
                })
            })
            // 3. Sand Dunes & Nafud Belts (base #DFC186 + procedural sand_stipple overlay)
            put(JSONObject().apply {
                put("id", "say-sand-base")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["==","class","sand"]"""))
                put("paint", JSONObject().apply {
                    put("fill-color", "#DFC186")
                    put("fill-opacity", JSONArray("""["interpolate",["linear"],["zoom"],4,0.58,12,0.46,15,0.26]"""))
                })
            })
            put(JSONObject().apply {
                put("id", "say-sand-stipple")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["==","class","sand"]"""))
                put("paint", JSONObject().apply {
                    put("fill-pattern", "sand_stipple")
                    put("fill-opacity", 0.90)
                })
            })
            // 4. Royal & Natural Reserves (diagonal green hatch fill-pattern + solid #2E7D32 outer border from zoom 6)
            put(JSONObject().apply {
                put("id", "say-reserves-hatch")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "park")
                put("minzoom", 6)
                put("filter", reserveFilter)
                put("paint", JSONObject().apply {
                    put("fill-pattern", "reserve_hatch")
                    put("fill-opacity", 0.95)
                })
            })
            put(JSONObject().apply {
                put("id", "say-reserves-boundary-hatch")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "boundary")
                put("minzoom", 6)
                put("filter", reserveFilter)
                put("paint", JSONObject().apply {
                    put("fill-pattern", "reserve_hatch")
                    put("fill-opacity", 0.95)
                })
            })
            put(JSONObject().apply {
                put("id", "say-reserves-border")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "park")
                put("minzoom", 6)
                put("filter", reserveFilter)
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#2E7D32")
                    put("line-width", 2.2)
                    put("line-opacity", 0.92)
                })
            })
            put(JSONObject().apply {
                put("id", "say-reserves-boundary-border")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "boundary")
                put("minzoom", 6)
                put("filter", reserveFilter)
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#2E7D32")
                    put("line-width", 2.2)
                    put("line-opacity", 0.92)
                })
            })
            // 5. Wadis & Dry Watercourses
            put(JSONObject().apply {
                put("id", "say-desert-wadi")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "waterway")
                put("minzoom", 7)
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#1565C0")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],7,1.0,12,2.0,16,3.2]"""))
                    put("line-opacity", 0.85)
                })
            })
            // 6. Desert Dirt Tracks & Off-Road Trails (dashed brown #6B4F35 from zoom 9.5)
            put(JSONObject().apply {
                put("id", "say-desert-tracks")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 9.5)
                put("filter", desertTracksFilter)
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#6B4F35")
                    put("line-dasharray", JSONArray(listOf(2.2, 1.8)))
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],9.5,1.0,12,1.8,15,2.8,17,3.6]"""))
                    put("line-opacity", 0.92)
                })
            })
            // 7. Asphalt Road Hierarchy (major #E68A2E with #9C6A32 casing; secondary #FFFFFF with #9C8462 casing)
            put(JSONObject().apply {
                put("id", "say-road-minor-casing")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 11)
                put("filter", JSONArray("""["in","class","secondary","tertiary"]"""))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#9C8462")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],11,2.2,14,4.8,17,8.5]"""))
                    put("line-opacity", JSONArray("""["interpolate",["linear"],["zoom"],11,0.58,14.5,0.28]"""))
                })
            })
            put(JSONObject().apply {
                put("id", "say-road-minor")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 11)
                put("filter", JSONArray("""["in","class","secondary","tertiary"]"""))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#FFFFFF")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],11,1.2,14,3.2,17,6.2]"""))
                    put("line-opacity", JSONArray("""["interpolate",["linear"],["zoom"],11,0.68,14.5,0.32]"""))
                })
            })
            put(JSONObject().apply {
                put("id", "say-road-major-casing")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 5.5)
                put("filter", JSONArray("""["in","class","motorway","trunk","primary"]"""))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#9C6A32")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],5.5,2.2,11,5.2,15,9.5]"""))
                    put("line-opacity", JSONArray("""["interpolate",["linear"],["zoom"],5.5,0.72,14.5,0.34]"""))
                })
            })
            put(JSONObject().apply {
                put("id", "say-road-major")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 5.5)
                put("filter", JSONArray("""["in","class","motorway","trunk","primary"]"""))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#E68A2E")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],5.5,1.3,11,3.4,15,6.8]"""))
                    put("line-opacity", JSONArray("""["interpolate",["linear"],["zoom"],5.5,0.78,14.5,0.36]"""))
                })
            })
        }
        val st = JSONObject().apply {
            put("version", 8)
            put("glyphs", GLYPHS)
            put("sources", sources)
            put("layers", layers)
        }
        appendUprightArabicVectorLabelsLayer(st, isDark = false)
        if ("rain" in opts) addRainRadar(st)
        return st.toString()
    }

    /**
     * Dedicated cartographic builder for «التضاريس والكنتور 3D» (`topo_contour_3d`) across ALL of Saudi Arabia:
     * - Light stone background `#EAE5DA` + guaranteed Google Arabic Streets base (`google_road`, z0..20)
     *   so Saudi city layouts and buildings stay 100% crisp.
     * - Real 3D AWS Terrarium DEM hillshade (`say-dem`, `exaggeration: 0.42`, `shadow: #7F7A6E`,
     *   `highlight: #FFFFFF`, `accent: #8B8472`, `maxzoom: 14.5`) placed strictly BELOW buildings, roads, tracks & symbols.
     * - Real elevation contour lines (`say-opentopo-contours` via OpenTopoMap, `raster-saturation: -0.45`,
     *   `raster-opacity: 8->0.18, 12->0.34, 15->0.22`) placed strictly BELOW buildings, roads, tracks & symbols.
     * - Vegetation (`wood` `#58A85C`, `grass` `#9BD18B`), winding blue wadis (`#1E88E5`), amber mountain highways (`#F2A93B`),
     *   and dashed dirt tracks (`say-desert-tracks`, `#5C4A3A`, `[2.2, 1.8]`, minzoom 9.5).
     */
    internal fun buildTopoContour3dStyle(opts: Set<String>, nightDim: Boolean = false): String {
        if (nightDim) {
            val dark = nightStreetStyle()
            return if ("rain" in opts) runCatching { JSONObject(dark).also { addRainRadar(it) }.toString() }.getOrDefault(dark) else dark
        }
        val roadTiles = JSONArray().apply { GOOGLE_ROAD_AR_TILES.forEach { put(it) } }
        val sources = JSONObject().apply {
            put("google_road", JSONObject().apply {
                put("type", "raster")
                put("tiles", roadTiles)
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 20)
                put("attribution", "Google Maps Arabic Streets")
            })
            put("say-dem", JSONObject().apply {
                put("type", "raster-dem")
                put("tiles", JSONArray().put("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"))
                put("tileSize", 256)
                put("maxzoom", 14)
                put("encoding", "terrarium")
                put("attribution", "Terrain: Mapzen / AWS Terrain Tiles")
            })
            put("say-opentopo-contours", JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().apply {
                    put("https://a.tile.opentopomap.org/{z}/{x}/{y}.png")
                    put("https://b.tile.opentopomap.org/{z}/{x}/{y}.png")
                    put("https://c.tile.opentopomap.org/{z}/{x}/{y}.png")
                })
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 17)
                put("attribution", "Contours © OpenTopoMap (CC-BY-SA)")
            })
            put("openmaptiles", openMapTilesSourceJson())
        }
        val desertTracksFilter = JSONArray(
            """["any",["in","class","track","path"],["in","surface","unpaved","dirt","sand","gravel"]]"""
        )
        val layers = JSONArray().apply {
            // 1. Light stone paper background
            put(JSONObject().apply {
                put("id", "background")
                put("type", "background")
                put("paint", JSONObject().put("background-color", "#EAE5DA"))
            })
            // 2. Guaranteed Saudi city streets, neighborhoods, buildings & Arabic labels underneath (zoom 0..20)
            put(JSONObject().apply {
                put("id", "google_road")
                put("type", "raster")
                put("source", "google_road")
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 120)
                    put("raster-saturation", 0.06)
                    put("raster-contrast", 0.08)
                    put("raster-brightness-max", 0.98)
                })
            })
            // 3. 3D Mountain Hillshade (AWS Terrarium DEM — strictly BELOW vegetation, buildings, roads, tracks & symbols)
            put(JSONObject().apply {
                put("id", "say-hillshade")
                put("type", "hillshade")
                put("source", "say-dem")
                put("maxzoom", 14.5)
                put("paint", JSONObject().apply {
                    put("hillshade-exaggeration", 0.42)
                    put("hillshade-shadow-color", "#7F7A6E")
                    put("hillshade-highlight-color", "#FFFFFF")
                    put("hillshade-accent-color", "#8B8472")
                })
            })
            // 4. Real Elevation Contour Lines (OpenTopoMap desaturated overlay — strictly BELOW buildings, roads & symbols)
            put(JSONObject().apply {
                put("id", "say-opentopo-contours")
                put("type", "raster")
                put("source", "say-opentopo-contours")
                put("minzoom", 8)
                put("maxzoom", 17)
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 150)
                    put("raster-opacity", JSONArray("""["interpolate",["linear"],["zoom"],8,0.18,12,0.34,15,0.22]"""))
                    put("raster-saturation", -0.45)
                    put("raster-contrast", 0.10)
                })
            })
            // 5. Vegetation & Spring Cover (wood #58A85C, grass #9BD18B — semi-transparent to preserve street clarity)
            put(JSONObject().apply {
                put("id", "say-topo-wood")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["in","class","wood","forest"]"""))
                put("paint", JSONObject().apply {
                    put("fill-color", "#58A85C")
                    put("fill-opacity", 0.36)
                })
            })
            put(JSONObject().apply {
                put("id", "say-topo-grass")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["in","class","grass","scrub","wetland"]"""))
                put("paint", JSONObject().apply {
                    put("fill-color", "#9BD18B")
                    put("fill-opacity", 0.30)
                })
            })
            // 6. City Buildings above hillshade/contours so urban footprints remain crisp
            put(JSONObject().apply {
                put("id", "say-topo-building")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "building")
                put("minzoom", 13)
                put("paint", JSONObject().apply {
                    put("fill-color", "#CCC3B4")
                    put("fill-outline-color", "#9E9484")
                    put("fill-opacity", 0.68)
                })
            })
            // 7. Winding Blue Wadis & Watercourses (#1E88E5)
            put(JSONObject().apply {
                put("id", "say-topo-waterway")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "waterway")
                put("minzoom", 7)
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#1E88E5")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],7,1.1,12,2.2,16,3.6]"""))
                    put("line-opacity", 0.92)
                })
            })
            // 8. Mountain & Desert Dirt Tracks (dashed #5C4A3A from zoom 9.5)
            put(JSONObject().apply {
                put("id", "say-desert-tracks")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 9.5)
                put("filter", desertTracksFilter)
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#5C4A3A")
                    put("line-dasharray", JSONArray(listOf(2.2, 1.8)))
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],9.5,1.0,12,1.8,15,2.8,17,3.6]"""))
                    put("line-opacity", 0.92)
                })
            })
            // 9. Amber Mountain Highways (#F2A93B with #8A8275 casing)
            put(JSONObject().apply {
                put("id", "say-road-major-casing")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 5.5)
                put("filter", JSONArray("""["in","class","motorway","trunk","primary"]"""))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#8A8275")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],5.5,2.2,11,5.2,15,9.5]"""))
                    put("line-opacity", JSONArray("""["interpolate",["linear"],["zoom"],5.5,0.72,14.5,0.34]"""))
                })
            })
            put(JSONObject().apply {
                put("id", "say-road-major")
                put("type", "line")
                put("source", "openmaptiles")
                put("source-layer", "transportation")
                put("minzoom", 5.5)
                put("filter", JSONArray("""["in","class","motorway","trunk","primary"]"""))
                put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                put("paint", JSONObject().apply {
                    put("line-color", "#F2A93B")
                    put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],5.5,1.3,11,3.4,15,6.8]"""))
                    put("line-opacity", JSONArray("""["interpolate",["linear"],["zoom"],5.5,0.78,14.5,0.36]"""))
                })
            })
        }
        val st = JSONObject().apply {
            put("version", 8)
            put("glyphs", GLYPHS)
            put("sources", sources)
            put("layers", layers)
        }
        if (Keys.isSet(Keys.mapTiler)) {
            addContours(st, opacity = 0.55, lineColor = "#8B7D6B")
        }
        appendUprightArabicVectorLabelsLayer(st, isDark = false)
        if ("rain" in opts) addRainRadar(st)
        return st.toString()
    }

    /**
     * Appends a transparent Labels-Only Vector Symbol Layer stack at the VERY TOP of [style]
     * (strictly above roads, routes, contours & fills) with guaranteed upright Arabic orientation.
     */
    internal fun appendUprightArabicVectorLabelsLayer(style: JSONObject, isDark: Boolean) {
        val sources = style.optJSONObject("sources") ?: return
        if (!sources.has("openmaptiles")) {
            sources.put("openmaptiles", openMapTilesSourceJson())
        }
        val layers = style.optJSONArray("layers") ?: return
        val arabicExpr = JSONArray("""["coalesce",["get","name:ar"],["get","name_ar"],["get","name"],["get","name:latin"],["get","name:en"]]""")
        val notoFonts = JSONArray().put("Noto Sans Bold").put("Noto Sans Regular")
        val textColor = if (isDark) "#F8FAFC" else "#111827"
        val haloColor = if (isDark) "#0B1220" else "#FFFFFF"

        layers.put(JSONObject().apply {
            put("id", "say-vec-road-labels-minor")
            put("type", "symbol")
            put("source", "openmaptiles")
            put("source-layer", "transportation_name")
            put("minzoom", 13.0)
            put("filter", JSONArray("""["in","class","minor","residential","secondary","tertiary"]"""))
            put("layout", JSONObject().apply {
                put("symbol-placement", "line")
                put("text-field", arabicExpr)
                put("text-font", notoFonts)
                put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],13,10.5,16,12.5,19,14.5]"""))
                put("text-keep-upright", true)
                put("text-rotation-alignment", "auto")
                put("text-pitch-alignment", "viewport")
                put("text-letter-spacing", 0.0)
                put("text-max-angle", 30)
                put("symbol-spacing", 320)
                put("text-padding", 4)
            })
            put("paint", JSONObject().apply {
                put("text-color", textColor)
                put("text-halo-color", haloColor)
                put("text-halo-width", 2.2)
            })
        })
        layers.put(JSONObject().apply {
            put("id", "say-vec-road-labels-major")
            put("type", "symbol")
            put("source", "openmaptiles")
            put("source-layer", "transportation_name")
            put("minzoom", 10.5)
            put("filter", JSONArray("""["in","class","motorway","trunk","primary"]"""))
            put("layout", JSONObject().apply {
                put("symbol-placement", "line")
                put("text-field", arabicExpr)
                put("text-font", notoFonts)
                put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],10.5,11.0,14,13.0,18,15.2]"""))
                put("text-keep-upright", true)
                put("text-rotation-alignment", "auto")
                put("text-pitch-alignment", "viewport")
                put("text-letter-spacing", 0.0)
                put("text-max-angle", 30)
                put("symbol-spacing", 320)
                put("text-padding", 4)
            })
            put("paint", JSONObject().apply {
                put("text-color", textColor)
                put("text-halo-color", haloColor)
                put("text-halo-width", 2.2)
            })
        })
    }

    /**
     * Pure OpenFreeMap vector style for Course-Up navigation mode (free heading rotation):
     * every street name and place label is rendered as a vector SymbolLayer with `text-keep-upright = true`,
     * `text-rotation-alignment = "auto"`, and a 2.2px halo so Arabic street names NEVER invert upside-down!
     */
    internal fun buildCourseUpVectorStyle(isNight: Boolean, labels: Boolean = true): String {
        val raw = loadLibertyRawOrNull(allowBackgroundRefresh = true) ?: buildFallbackVectorStyle()
        val st = JSONObject(raw.toString())
        verifiedPlanetTiles?.let { inlinePlanetTiles(st, it) }
        val layers = st.optJSONArray("layers") ?: return st.toString()
        val textColor = if (isNight) "#F1F5F9" else "#111827"
        val haloColor = if (isNight) "#0B1220" else "#FFFFFF"
        val arabicExpr = JSONArray("""["coalesce",["get","name:ar"],["get","name"]]""")
        val nonSymbolLayers = mutableListOf<JSONObject>()
        val symbolLayers = mutableListOf<JSONObject>()
        for (i in 0 until layers.length()) {
            val l = layers.optJSONObject(i) ?: continue
            val id = l.optString("id")
            val type = l.optString("type")
            val paint = l.optJSONObject("paint") ?: JSONObject().also { l.put("paint", it) }
            val layout = l.optJSONObject("layout") ?: JSONObject().also { l.put("layout", it) }
            when (type) {
                "background" -> {
                    if (isNight) paint.put("background-color", "#0F1722")
                    nonSymbolLayers.add(l)
                }
                "fill" -> {
                    if (isNight) {
                        val lower = id.lowercase(Locale.US)
                        when {
                            lower.contains("water") -> paint.put("fill-color", "#0B3954")
                            lower.contains("park") || lower.contains("grass") || lower.contains("wood") -> paint.put("fill-color", "#14301F")
                            lower.contains("building") -> paint.put("fill-color", "#1B2634")
                            else -> paint.put("fill-color", "#162130")
                        }
                    }
                    nonSymbolLayers.add(l)
                }
                "line" -> {
                    val lower = id.lowercase(Locale.US)
                    if (isNight && hasAny(lower, listOf("road", "highway", "bridge", "tunnel"))) {
                        if (hasAny(lower, listOf("casing"))) {
                            paint.put("line-color", "#1E293B")
                        } else if (hasAny(lower, listOf("motorway", "trunk", "primary"))) {
                            paint.put("line-color", "#60A5FA")
                        } else {
                            paint.put("line-color", "#475569")
                        }
                    }
                    nonSymbolLayers.add(l)
                }
                "symbol" -> {
                    if (labels) {
                        layout.put("text-field", arabicExpr)
                        tuneSymbol(l, layout, id)
                        layout.put("text-keep-upright", true)
                        paint.put("text-color", textColor)
                        paint.put("text-halo-color", haloColor)
                        paint.put("text-halo-width", 2.0)
                        symbolLayers.add(l)
                    }
                }
                else -> nonSymbolLayers.add(l)
            }
        }
        // Guarantee ALL road/line/fill layers render strictly BELOW ALL symbol label layers
        // so orange/blue roads never cover upright Arabic street names.
        val orderedLayers = JSONArray()
        nonSymbolLayers.forEach { orderedLayers.put(it) }
        symbolLayers.forEach { orderedLayers.put(it) }
        st.put("layers", orderedLayers)
        return st.toString()
    }

    /**
     * Guaranteed, zero-key, zero-watermark street, building, and terrain style for `rahal`, `clear`, and `night`,
     * while `desert_reserves` and `topo_contour_3d` use their dedicated full-KSA cartographic builders.
     */
    internal fun themeGuaranteedRasterStyle(themeId: String, nightDim: Boolean = false): String {
        val norm = normalizeThemeId(themeId)
        val isNight = norm == "night" || nightDim
        if (isNight) {
            return nightStreetStyle()
        }
        if (norm == "desert_reserves") return buildDesertReservesStyle(emptySet(), nightDim = false)
        if (norm == "topo_contour_3d") return buildTopoContour3dStyle(emptySet(), nightDim = false)
        val t = themes.firstOrNull { it.id == norm } ?: themes.first()
        val useDesertTerrain = norm == "rahal"
        val roadTiles = JSONArray().apply { GOOGLE_ROAD_AR_TILES.forEach { put(it) } }
        val sources = JSONObject().apply {
            put("google_road", JSONObject().apply {
                put("type", "raster")
                put("tiles", roadTiles)
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 20)
                put("attribution", "Google Maps Arabic Streets")
            })
            if (useDesertTerrain) {
                put("google_terrain_ar", JSONObject().apply {
                    put("type", "raster")
                    put("tiles", JSONArray().apply { GOOGLE_TERRAIN_AR_TILES.forEach { put(it) } })
                    put("tileSize", 256)
                    put("minzoom", 0)
                    put("maxzoom", 15)
                    put("attribution", "Google Maps Arabic Terrain")
                })
            }
        }
        val layers = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "background")
                put("type", "background")
                put("paint", JSONObject().put("background-color", t.p.land))
            })
            // Base: 100% crisp Google Arabic streets, city blocks, neighborhoods & buildings (zoom 0..20)
            put(JSONObject().apply {
                put("id", "google_road")
                put("type", "raster")
                put("source", "google_road")
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 120)
                    when (norm) {
                        "desert_reserves" -> {
                            put("raster-hue-rotate", 352)
                            put("raster-saturation", 0.16)
                            put("raster-contrast", 0.10)
                            put("raster-brightness-max", 0.97)
                        }
                        "topo_contour_3d" -> {
                            put("raster-saturation", 0.14)
                            put("raster-contrast", 0.12)
                        }
                        "rahal" -> {
                            put("raster-saturation", 0.14)
                            put("raster-contrast", 0.10)
                            put("raster-brightness-max", 0.98)
                        }
                        "clear" -> {
                            put("raster-contrast", 0.12)
                            put("raster-saturation", 0.05)
                        }
                    }
                })
            })
            // For Desert Reserves / Topo Contour 3D / Rahal: blend Google Arabic Terrain at desert zooms,
            // fading cleanly to 0 inside cities so city blocks & buildings stay 100% razor-sharp!
            if (useDesertTerrain) {
                val terrainFadeExpr = if (norm == "topo_contour_3d") {
                    """["interpolate",["linear"],["zoom"],4,0.96,13.0,0.88,14.2,0.0]"""
                } else {
                    """["interpolate",["linear"],["zoom"],5,0.92,11.5,0.84,12.8,0.0]"""
                }
                put(JSONObject().apply {
                    put("id", "google_terrain_ar")
                    put("type", "raster")
                    put("source", "google_terrain_ar")
                    put("maxzoom", if (norm == "topo_contour_3d") 14.5 else 13.0)
                    put("paint", JSONObject().apply {
                        put("raster-resampling", "linear")
                        put("raster-fade-duration", 140)
                        put("raster-opacity", JSONArray(terrainFadeExpr))
                    })
                })
            }
        }
        return JSONObject().apply {
            put("version", 8)
            put("glyphs", GLYPHS)
            put("sources", sources)
            put("layers", layers)
        }.toString()
    }

    /**
     * Resolves OpenFreeMap's `/planet` TileJSON AND live-probes one real Riyadh `.pbf` tile (z=10, x=644, y=439).
     */
    internal fun resolveAndVerifyOpenFreeMapTiles(): List<String>? {
        val now = System.currentTimeMillis()
        verifiedPlanetTiles?.let { cached ->
            if (now - planetCheckedAt < PLANET_VERIFY_TTL_MS) return cached
        }
        if (disableLibertyNetworkForTest) return null
        if (planetLastFailedAt > 0L && now - planetLastFailedAt < 45_000L) return null

        val tileJsonStr = httpGetLibertyTimed(PLANET_TILEJSON_URL)
        val templates = runCatching {
            if (tileJsonStr.isNullOrBlank()) return@runCatching null
            val obj = JSONObject(tileJsonStr)
            val arr = obj.optJSONArray("tiles") ?: return@runCatching null
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val u = arr.optString(i).trim()
                if (u.startsWith("https://") && u.contains("{z}")) list.add(u)
            }
            list.ifEmpty { null }
        }.getOrNull()

        if (templates.isNullOrEmpty()) {
            planetLastFailedAt = now
            return null
        }

        val probeUrl = templates.first()
            .replace("{z}", "10")
            .replace("{x}", "644")
            .replace("{y}", "439")
        val tileOk = runCatching {
            val req = Request.Builder().url(probeUrl).header("User-Agent", HttpShared.USER_AGENT).build()
            libertyHttpClient.newCall(req).execute().use { r ->
                val bytes = if (r.isSuccessful) r.body?.bytes() else null
                bytes != null && bytes.size > 100
            }
        }.getOrDefault(false)

        if (!tileOk) {
            planetLastFailedAt = now
            return null
        }
        verifiedPlanetTiles = templates
        planetCheckedAt = now
        planetLastFailedAt = 0L
        return templates
    }

    /** Inlines verified `.pbf` tile templates directly into `sources.openmaptiles` (bypassing MapLibre's extra TileJSON fetch). */
    private fun inlinePlanetTiles(style: JSONObject, tiles: List<String>) {
        val sources = style.optJSONObject("sources") ?: return
        val omt = sources.optJSONObject("openmaptiles") ?: return
        omt.remove("url")
        omt.put("type", "vector")
        omt.put("tiles", JSONArray().apply { tiles.forEach { put(it) } })
        omt.put("minzoom", 0)
        omt.put("maxzoom", 14)
        omt.put("scheme", "xyz")
    }

    /**
     * Complete built-in OpenFreeMap vector style (> 35 layers) linking directly to
     * `https://tiles.openfreemap.org/planet`, `glyphs`, and `sprite`, covering landcover,
     * parks, water, 2D+3D buildings, all road classes (motorway to residential/service/bridges/tunnels),
     * road names, full place hierarchy (cities, suburbs, neighborhoods, villages), and core POIs.
     * Guarantees city layouts & upright Arabic labels NEVER disappear even when Liberty JSON download fails.
     */
    internal fun buildFallbackVectorStyle(): JSONObject {
        val arabicNameExpr = JSONArray("""["coalesce",["get","name:ar"],["get","name_ar"],["get","name"],["get","name:latin"],["get","name:en"]]""")
        val notoFonts = JSONArray().put("Noto Sans Bold").put("Noto Sans Regular")

        fun lineLayer(
            id: String,
            sourceLayer: String,
            minzoom: Double,
            filter: String?,
            color: String,
            widthExpr: Any,
            opacity: Double = 1.0
        ): JSONObject = JSONObject().apply {
            put("id", id)
            put("type", "line")
            put("source", "openmaptiles")
            put("source-layer", sourceLayer)
            put("minzoom", minzoom)
            if (filter != null) put("filter", JSONArray(filter))
            put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
            put("paint", JSONObject().apply {
                put("line-color", color)
                put("line-width", widthExpr)
                if (opacity < 1.0) put("line-opacity", opacity)
            })
        }

        fun symbolLayer(
            id: String,
            sourceLayer: String,
            minzoom: Double,
            filter: String?,
            sizeExpr: Any,
            color: String = "#0F172A",
            haloColor: String = "#FFFFFF",
            haloWidth: Double = 2.2,
            linePlacement: Boolean = false,
            textOptional: Boolean = false
        ): JSONObject = JSONObject().apply {
            put("id", id)
            put("type", "symbol")
            put("source", "openmaptiles")
            put("source-layer", sourceLayer)
            put("minzoom", minzoom)
            if (filter != null) put("filter", JSONArray(filter))
            put("layout", JSONObject().apply {
                if (linePlacement) {
                    put("symbol-placement", "line")
                    put("text-rotation-alignment", "auto")
                    put("text-max-angle", 30)
                    put("symbol-spacing", 320)
                } else {
                    put("text-rotation-alignment", "viewport")
                    put("icon-rotation-alignment", "viewport")
                    put("icon-pitch-alignment", "viewport")
                    put("text-max-width", 9)
                    put("text-optional", textOptional)
                }
                put("text-pitch-alignment", "viewport")
                put("text-field", arabicNameExpr)
                put("text-font", notoFonts)
                put("text-size", sizeExpr)
                put("text-keep-upright", true)
                put("text-letter-spacing", 0.0)
                put("text-padding", 4)
            })
            put("paint", JSONObject().apply {
                put("text-color", color)
                put("text-halo-color", haloColor)
                put("text-halo-width", haloWidth)
            })
        }

        val layers = JSONArray().apply {
            // 1. Background & Landuse / Landcover
            put(JSONObject().apply {
                put("id", "background")
                put("type", "background")
                put("paint", JSONObject().put("background-color", "#F5F4F0"))
            })
            put(JSONObject().apply {
                put("id", "landuse_residential")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landuse")
                put("minzoom", 8)
                put("filter", JSONArray("""["in","class","residential","suburb","neighbourhood"]"""))
                put("paint", JSONObject().put("fill-color", "#E9E2D2"))
            })
            put(JSONObject().apply {
                put("id", "landuse_commercial")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landuse")
                put("minzoom", 10)
                put("filter", JSONArray("""["in","class","commercial","retail"]"""))
                put("paint", JSONObject().put("fill-color", "#EBD6D0"))
            })
            put(JSONObject().apply {
                put("id", "landuse_industrial")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landuse")
                put("minzoom", 10)
                put("filter", JSONArray("""["==","class","industrial"]"""))
                put("paint", JSONObject().put("fill-color", "#DDD6C7"))
            })
            put(JSONObject().apply {
                put("id", "landuse_hospital")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landuse")
                put("minzoom", 11)
                put("filter", JSONArray("""["==","class","hospital"]"""))
                put("paint", JSONObject().put("fill-color", "#F2D6D6"))
            })
            put(JSONObject().apply {
                put("id", "landuse_school")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landuse")
                put("minzoom", 11)
                put("filter", JSONArray("""["in","class","school","university","college"]"""))
                put("paint", JSONObject().put("fill-color", "#E8E3C8"))
            })
            put(JSONObject().apply {
                put("id", "aeroway_area")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "aeroway")
                put("minzoom", 10)
                put("paint", JSONObject().put("fill-color", "#DFD9CE"))
            })
            put(JSONObject().apply {
                put("id", "landcover_sand")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["in","class","sand"]"""))
                put("paint", JSONObject().put("fill-color", "#EFE6D5"))
            })
            put(JSONObject().apply {
                put("id", "landcover_wood")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["in","class","wood"]"""))
                put("paint", JSONObject().put("fill-color", "#B7DFB9"))
            })
            put(JSONObject().apply {
                put("id", "landcover_grass")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "landcover")
                put("filter", JSONArray("""["in","class","grass","farmland","wetland"]"""))
                put("paint", JSONObject().put("fill-color", "#CBE8C8"))
            })
            put(JSONObject().apply {
                put("id", "park")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "park")
                put("paint", JSONObject().put("fill-color", "#BFE0B2"))
            })
            // 2. Water & Waterways
            put(JSONObject().apply {
                put("id", "water")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "water")
                put("paint", JSONObject().put("fill-color", "#93C5FD"))
            })
            put(lineLayer("waterway", "waterway", 6.0, null, "#38BDF8", JSONArray("""["interpolate",["linear"],["zoom"],6,0.8,12,1.8,16,3.2]""")))
            // 3. Buildings (2D footprints with crisp outline + 3D extrusions)
            put(JSONObject().apply {
                put("id", "building")
                put("type", "fill")
                put("source", "openmaptiles")
                put("source-layer", "building")
                put("minzoom", 13)
                put("paint", JSONObject().put("fill-color", "#CFC3AE").put("fill-outline-color", "#B3A48B"))
            })
            put(JSONObject().apply {
                put("id", "building_3d")
                put("type", "fill-extrusion")
                put("source", "openmaptiles")
                put("source-layer", "building")
                put("minzoom", 13.5)
                put("paint", JSONObject().apply {
                    put("fill-extrusion-color", "#D6D1C7")
                    put("fill-extrusion-height", JSONArray("""["coalesce",["to-number",["get","render_height"]],["to-number",["get","height"]],6]"""))
                    put("fill-extrusion-base", JSONArray("""["coalesce",["to-number",["get","render_min_height"]],0]"""))
                    put("fill-extrusion-opacity", 0.85)
                })
            })
            // 4. Aeroway & Boundaries
            put(lineLayer("aeroway_runway", "aeroway", 10.0, """["==","class","runway"]""", "#CBD5E1", 5.0))
            put(lineLayer("boundary_country", "boundary", 2.0, """["==","admin_level",2]""", "#7E22CE", 1.8, 0.85))
            put(lineLayer("boundary_state", "boundary", 4.0, """["==","admin_level",4]""", "#94A3B8", 1.1, 0.7))
            // 5. Full City & Highway Road Network (Tunnels, High-Contrast Casings, Crisp White Fills, Bridges)
            put(lineLayer("tunnel_minor", "transportation", 11.0, """["all",["==","brunnel","tunnel"],["in","class","minor","service","tertiary","secondary"]]""", "#E2E8F0", JSONArray("""["interpolate",["linear"],["zoom"],11,1.4,16,4.2]"""), 0.85))
            put(lineLayer("tunnel_major", "transportation", 8.0, """["all",["==","brunnel","tunnel"],["in","class","motorway","trunk","primary"]]""", "#FCD34D", JSONArray("""["interpolate",["linear"],["zoom"],8,1.5,14,5.0,18,10.0]"""), 0.85))
            put(lineLayer("road_track", "transportation", 11.0, """["==","class","track"]""", "#B45309", JSONArray("""["interpolate",["linear"],["zoom"],11,0.9,16,2.2]""")))
            put(lineLayer("road_service_casing", "transportation", 11.0, """["all",["!=","brunnel","tunnel"],["==","class","service"]]""", "#8C7A62", JSONArray("""["interpolate",["linear"],["zoom"],11,2.2,14,4.2,16,6.0,19,9.5]""")))
            put(lineLayer("road_service", "transportation", 11.0, """["all",["!=","brunnel","tunnel"],["==","class","service"]]""", "#FFFFFF", JSONArray("""["interpolate",["linear"],["zoom"],11,1.1,14,2.6,16,4.2,19,7.0]""")))
            put(lineLayer("road_minor_casing", "transportation", 11.0, """["all",["!=","brunnel","tunnel"],["in","class","minor","residential"]]""", "#8C7A62", JSONArray("""["interpolate",["linear"],["zoom"],11,2.6,14,5.4,17,10.8,19,16.0]""")))
            put(lineLayer("road_minor", "transportation", 11.0, """["all",["!=","brunnel","tunnel"],["in","class","minor","residential"]]""", "#FFFFFF", JSONArray("""["interpolate",["linear"],["zoom"],11,1.3,14,3.4,17,8.0,19,12.5]""")))
            put(lineLayer("road_tertiary_casing", "transportation", 8.5, """["all",["!=","brunnel","tunnel"],["==","class","tertiary"]]""", "#8C7A62", JSONArray("""["interpolate",["linear"],["zoom"],8.5,2.2,14,6.4,17,12.8]""")))
            put(lineLayer("road_tertiary", "transportation", 8.5, """["all",["!=","brunnel","tunnel"],["==","class","tertiary"]]""", "#FFFFFF", JSONArray("""["interpolate",["linear"],["zoom"],8.5,1.1,14,4.4,17,10.0]""")))
            put(lineLayer("road_secondary_casing", "transportation", 8.5, """["all",["!=","brunnel","tunnel"],["==","class","secondary"]]""", "#8C7A62", JSONArray("""["interpolate",["linear"],["zoom"],8.5,2.4,13,7.0,17,14.2]""")))
            put(lineLayer("road_secondary", "transportation", 8.5, """["all",["!=","brunnel","tunnel"],["==","class","secondary"]]""", "#FFFFFF", JSONArray("""["interpolate",["linear"],["zoom"],8.5,1.2,13,5.0,17,11.2]""")))
            put(lineLayer("road_primary_casing", "transportation", 6.0, """["all",["!=","brunnel","tunnel"],["==","class","primary"]]""", "#8C7A62", JSONArray("""["interpolate",["linear"],["zoom"],6,2.0,12,7.2,17,15.5]""")))
            put(lineLayer("road_primary", "transportation", 6.0, """["all",["!=","brunnel","tunnel"],["==","class","primary"]]""", "#FDE68A", JSONArray("""["interpolate",["linear"],["zoom"],6,1.1,12,5.2,17,12.5]""")))
            put(lineLayer("road_trunk_casing", "transportation", 5.0, """["all",["!=","brunnel","tunnel"],["==","class","trunk"]]""", "#8C7A62", JSONArray("""["interpolate",["linear"],["zoom"],5,2.2,12,8.0,17,17.0]""")))
            put(lineLayer("road_trunk", "transportation", 5.0, """["all",["!=","brunnel","tunnel"],["==","class","trunk"]]""", "#F5B041", JSONArray("""["interpolate",["linear"],["zoom"],5,1.2,12,5.8,17,13.8]""")))
            put(lineLayer("road_motorway_casing", "transportation", 4.0, """["all",["!=","brunnel","tunnel"],["==","class","motorway"]]""", "#7C2D12", JSONArray("""["interpolate",["linear"],["zoom"],4,2.4,12,8.8,17,19.0]""")))
            put(lineLayer("road_motorway", "transportation", 4.0, """["all",["!=","brunnel","tunnel"],["==","class","motorway"]]""", "#F59E0B", JSONArray("""["interpolate",["linear"],["zoom"],4,1.3,12,6.4,17,15.8]""")))
            put(lineLayer("bridge_minor", "transportation", 11.0, """["all",["==","brunnel","bridge"],["in","class","minor","service","tertiary","secondary"]]""", "#FFFFFF", JSONArray("""["interpolate",["linear"],["zoom"],11,1.6,16,5.2]""")))
            put(lineLayer("bridge_major", "transportation", 7.0, """["all",["==","brunnel","bridge"],["in","class","motorway","trunk","primary"]]""", "#F59E0B", JSONArray("""["interpolate",["linear"],["zoom"],7,1.8,14,6.5,18,14.0]""")))
            // 6. Road Names (Major + Minor Streets)
            put(symbolLayer("highway-name-minor", "transportation_name", 12.5, """["in","class","minor","residential","service","tertiary","secondary"]""", JSONArray("""["interpolate",["linear"],["zoom"],12.5,10.2,15,12.2,18,14.2]"""), linePlacement = true))
            put(symbolLayer("highway-name-major", "transportation_name", 10.5, """["in","class","motorway","trunk","primary"]""", JSONArray("""["interpolate",["linear"],["zoom"],10.5,11.0,14,13.2,18,15.5]"""), linePlacement = true))
            // 7. Full Place Hierarchy (Cities, Towns, Villages, Suburbs, Neighborhoods)
            put(symbolLayer("place_neighbourhood", "place", 12.0, """["in","class","neighbourhood","quarter","isolated_dwelling"]""", JSONArray("""["interpolate",["linear"],["zoom"],12,11.2,15,13.5,18,15.0]"""), "#334155", "#FFFFFF", 2.4))
            put(symbolLayer("place_suburb", "place", 10.0, """["==","class","suburb"]""", JSONArray("""["interpolate",["linear"],["zoom"],10,12.0,13,14.5,16,16.5]"""), "#1E293B", "#FFFFFF", 2.6))
            put(symbolLayer("place_village", "place", 9.0, """["in","class","village","hamlet"]""", JSONArray("""["interpolate",["linear"],["zoom"],9,11.5,13,13.8,16,15.5]"""), "#1E293B", "#FFFFFF", 2.4))
            put(symbolLayer("place_town", "place", 6.5, """["==","class","town"]""", JSONArray("""["interpolate",["linear"],["zoom"],6.5,12.2,11,15.2,15,17.5]"""), "#0F172A", "#FFFFFF", 2.6))
            put(symbolLayer("place_city", "place", 4.0, """["==","class","city"]""", JSONArray("""["interpolate",["linear"],["zoom"],4,13.0,9,17.0,14,20.0]"""), "#0F172A", "#FFFFFF", 2.8))
            put(symbolLayer("place_country", "place", 2.0, """["==","class","country"]""", JSONArray("""["interpolate",["linear"],["zoom"],2,13.0,6,18.0]"""), "#0F172A", "#FFFFFF", 2.8))
            // 8. Core & Local POIs (Always upright, minzoom <= 12.5, text-optional: false)
            put(symbolLayer("poi_transit", "poi", 11.5, """["in","class","railway","bus","aerodrome"]""", JSONArray("""["interpolate",["linear"],["zoom"],11.5,10.8,15,13.0,18,14.8]"""), "#1D4ED8", "#FFFFFF", 2.4, textOptional = false))
            put(symbolLayer("poi_r1", "poi", 11.5, """["<=",["coalesce",["to-number",["get","rank"]],20],3]""", JSONArray("""["interpolate",["linear"],["zoom"],11.5,11.0,15,13.2,18,15.0]"""), "#0F172A", "#FFFFFF", 2.4, textOptional = false))
            put(symbolLayer("poi_r7", "poi", 12.0, """["in","class","fuel","pharmacy","hospital","clinic","grocery","shop","place_of_worship","restaurant","fast_food","cafe","bank","college","school","lodging"]""", JSONArray("""["interpolate",["linear"],["zoom"],12.0,10.8,15,13.0,18,14.8]"""), "#0F172A", "#FFFFFF", 2.4, textOptional = false))
            put(symbolLayer("poi_r20", "poi", 12.5, null, JSONArray("""["interpolate",["linear"],["zoom"],12.5,10.4,15,12.5,18,14.2]"""), "#1E293B", "#FFFFFF", 2.3, textOptional = false))
        }
        return JSONObject().apply {
            put("version", 8)
            put("name", "Sayarati Fallback Vector")
            put("sprite", SPRITE_URL)
            put("glyphs", GLYPHS)
            put("sources", JSONObject().put("openmaptiles", JSONObject().apply {
                put("type", "vector")
                put("url", "https://tiles.openfreemap.org/planet")
            }))
            put("layers", layers)
        }
    }

    /**
     * Cache-first loader for OpenFreeMap Liberty base vector style with Strict JSON Validation,
     * Visible-Road Check, and a hard 3-second network timeout.
     * Returns `null` when OpenFreeMap cannot be loaded within 3s or lacks visible roads, allowing
     * vector themes and street maps to fall back immediately to guaranteed Arabic Google Street tiles
     * instead of showing a blank sandy background!
     */
    internal fun loadLibertyRawOrNull(allowBackgroundRefresh: Boolean = true): JSONObject? {
        val now = System.currentTimeMillis()
        val mem = libertyMemoryJson
        if (!mem.isNullOrBlank()) {
            val parsedMem = runCatching { JSONObject(mem) }.getOrNull()
            if (isValidLibertyStyle(parsedMem) && hasVisibleRoadLayers(parsedMem)) {
                if (allowBackgroundRefresh && now - libertyRefreshedAt > LIBERTY_REFRESH_MS) {
                    refreshLibertyInBackground()
                }
                return parsedMem
            } else {
                libertyMemoryJson = null
            }
        }
        val cache = FileStore.file(LIBERTY_CACHE_FILE)
        if (cache.exists()) {
            val cachedText = runCatching { cache.readText() }.getOrNull()
            val parsedCache = if (!cachedText.isNullOrBlank()) runCatching { JSONObject(cachedText) }.getOrNull() else null
            if (isValidLibertyStyle(parsedCache) && hasVisibleRoadLayers(parsedCache)) {
                libertyMemoryJson = cachedText
                val ageMs = now - cache.lastModified()
                if (allowBackgroundRefresh && ageMs > LIBERTY_REFRESH_MS) {
                    refreshLibertyInBackground()
                }
                return parsedCache
            } else {
                libertyMemoryJson = null
                resolvedStyleCache.clear()
                runCatching { cache.delete() }
            }
        }
        if (disableLibertyNetworkForTest) return null
        val t0 = System.currentTimeMillis()
        for (url in listOf(BASE_URL, BRIGHT_FALLBACK_URL)) {
            if (System.currentTimeMillis() - t0 >= LIBERTY_FETCH_TIMEOUT_MS) break
            val fresh = httpGetLibertyTimed(url)
            if (!fresh.isNullOrBlank() && fresh.trimStart().startsWith("{")) {
                val parsed = runCatching { JSONObject(fresh) }.getOrNull()
                if (isValidLibertyStyle(parsed) && hasVisibleRoadLayers(parsed)) {
                    libertyMemoryJson = fresh
                    libertyRefreshedAt = System.currentTimeMillis()
                    runCatching { cache.writeText(fresh) }
                    return parsed
                }
            }
        }
        if (allowBackgroundRefresh) refreshLibertyInBackground()
        return null
    }

    /** Used by satellite label overlays where raster imagery is already guaranteed and vector labels are additive. */
    private fun loadLibertyRaw(allowBackgroundRefresh: Boolean = true): JSONObject =
        loadLibertyRawOrNull(allowBackgroundRefresh) ?: buildFallbackVectorStyle()

    private fun refreshLibertyInBackground() {
        if (disableLibertyNetworkForTest) return
        libertyRefreshedAt = System.currentTimeMillis()
        bgScope.launch {
            val fresh = httpGetStringWithRetry(listOf(BASE_URL, BRIGHT_FALLBACK_URL), maxAttempts = 2)
            if (!fresh.isNullOrBlank()) {
                val parsed = runCatching { JSONObject(fresh) }.getOrNull()
                if (isValidLibertyStyle(parsed) && hasVisibleRoadLayers(parsed)) {
                    libertyMemoryJson = fresh
                    resolvedStyleCache.clear()
                    runCatching { FileStore.file(LIBERTY_CACHE_FILE).writeText(fresh) }
                }
            }
        }
    }

    /**
     * Builds a guaranteed, zero-key, zero-watermark cartographic style for ALL 5 themes:
     * - `desert_reserves`: dedicated full-KSA sand dunes + royal reserves hatch/border + dashed desert tracks + crisp cities
     * - `topo_contour_3d`: dedicated full-KSA AWS Terrarium 3D hillshade + OpenTopoMap contours + wadis + dirt tracks + crisp cities
     * - `rahal`, `clear`, `night`: guaranteed Google Arabic Streets / Terrain / Esri Dark Gray Canvas
     */
    internal fun buildThemeStyle(themeId: String, opts: Set<String>, nightDim: Boolean = false): String {
        val norm = normalizeThemeId(themeId)
        return when (norm) {
            "desert_reserves" -> buildDesertReservesStyle(opts, nightDim = nightDim)
            "topo_contour_3d" -> buildTopoContour3dStyle(opts, nightDim = nightDim)
            else -> {
                val guaranteed = themeGuaranteedRasterStyle(norm, nightDim = nightDim)
                if ("rain" in opts) {
                    runCatching {
                        JSONObject(guaranteed).also { addRainRadar(it) }.toString()
                    }.getOrDefault(guaranteed)
                } else guaranteed
            }
        }
    }

    private fun hasAny(id: String, words: List<String>): Boolean = words.any { id.contains(it) }

    private fun scaleWidth(w: Any?, k: Double): Any? {
        if (w is Number) return w.toDouble() * k
        if (w is JSONArray && w.length() > 0) {
            val op = w.optString(0)
            val out = JSONArray(w.toString())
            if (op == "interpolate" || op == "interpolate-hcl" || op == "interpolate-lab") {
                var i = 4
                while (i < out.length()) {
                    val v = out.opt(i)
                    if (v is Number) out.put(i, v.toDouble() * k)
                    i += 2
                }
                return out
            } else if (op == "step") {
                if (out.length() > 2 && out.opt(2) is Number) {
                    out.put(2, (out.opt(2) as Number).toDouble() * k)
                }
                var i = 4
                while (i < out.length()) {
                    val v = out.opt(i)
                    if (v is Number) out.put(i, v.toDouble() * k)
                    i += 2
                }
                return out
            }
        }
        return w
    }

    private fun tuneRoad(l: JSONObject, paint: JSONObject, id: String) {
        if (!hasAny(id, listOf("road_", "bridge_", "tunnel_", "highway"))) return
        if (hasAny(id, listOf("rail", "aeroway", "ferry", "cablecar", "boundary"))) return
        val cap = when {
            hasAny(id, listOf("motorway", "trunk", "primary")) -> 5.0
            hasAny(id, listOf("secondary", "tertiary")) -> 8.5
            else -> 11.0
        }
        val mz = l.optDouble("minzoom", Double.NaN)
        if (!mz.isNaN() && mz > cap) l.put("minzoom", cap)
        val isCasing = hasAny(id, listOf("casing"))
        val isTunnel = hasAny(id, listOf("tunnel"))
        if (paint.has("line-width")) {
            paint.put("line-width", scaleWidth(paint.opt("line-width"), if (isCasing) 1.38 else 1.25))
        } else if (isCasing) {
            paint.put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],11,2.6,14,5.6,17,11.0,19,16.0]"""))
        }
        if (!isTunnel) {
            paint.put("line-opacity", if (isCasing) 0.95 else 1.0)
        }
    }

    internal fun tuneSymbol(l: JSONObject, layout: JSONObject, id: String) {
        val sourceLayer = l.optString("source-layer").lowercase(Locale.US)
        val isShieldOrNumber = hasAny(id, listOf("housenumber", "shield", "ref"))
        val isRoadLabel = !isShieldOrNumber && (
            sourceLayer == "transportation_name" ||
                hasAny(
                    id,
                    listOf(
                        "road_label", "road-label", "highway-name", "road-name", "road_name",
                        "street", "motorway", "trunk", "primary", "secondary", "tertiary", "path"
                    )
                ) ||
                layout.optString("symbol-placement") == "line" ||
                layout.optString("symbol-placement") == "line-center"
            )

        // Always keep Arabic script connected (zero letter spacing) and 100% right-side-up at any heading/tilt!
        layout.put("text-keep-upright", true)
        layout.put("text-letter-spacing", 0.0)
        layout.put("text-font", JSONArray().put("Noto Sans Bold").put("Noto Sans Regular"))

        if (isRoadLabel) {
            val cap = if (hasAny(id, listOf("major", "motorway", "trunk", "primary"))) 10.5 else 12.5
            val mz = l.optDouble("minzoom", Double.NaN)
            if (mz.isNaN() || mz > cap) l.put("minzoom", cap)
            layout.put("symbol-placement", "line")
            layout.put("text-rotation-alignment", "auto")
            layout.put("text-pitch-alignment", "viewport")
            layout.put("text-max-angle", 30)
            layout.put("symbol-spacing", 320)
            layout.put("text-padding", 4)
            layout.put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],11,10.0,14,12.2,17,14.5,19,16.5]"""))
        } else {
            // Point symbols (POIs, shops, cafes, mosques, neighborhoods, cities, peaks, shields) ALWAYS face the driver upright!
            layout.put("text-rotation-alignment", "viewport")
            layout.put("text-pitch-alignment", "viewport")
            layout.put("icon-rotation-alignment", "viewport")
            layout.put("icon-pitch-alignment", "viewport")
            layout.put("text-padding", 5)
            layout.put("text-max-width", 9)

            if (hasAny(id, listOf("poi"))) {
                val cap = when {
                    hasAny(id, listOf("transit", "r1")) -> 11.5
                    hasAny(id, listOf("r7")) -> 12.0
                    else -> 12.5
                }
                val mz = l.optDouble("minzoom", Double.NaN)
                if (mz.isNaN() || mz > cap) l.put("minzoom", cap)
                layout.put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],11,10.5,14,12.5,17,14.4,19,16.0]"""))
                layout.put("icon-size", JSONArray("""["interpolate",["linear"],["zoom"],11,0.72,14,0.98,17,1.18,19,1.32]"""))
                // Never suppress core service names (fuel, pharmacy, grocery, hospital, mosque, restaurant) behind text-optional!
                layout.put("text-optional", false)
            }
        }
    }

    private fun addRelief(style: JSONObject, accentColor: String = "#8A7A5A") = runCatching {
        val sources = style.optJSONObject("sources") ?: return@runCatching
        sources.put("say-dem", JSONObject().apply {
            put("type", "raster-dem")
            put("tiles", JSONArray().put("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"))
            put("tileSize", 256)
            put("maxzoom", 14)
            put("encoding", "terrarium")
            put("attribution", "Terrain: Mapzen / AWS Terrain Tiles")
        })
        val layers = style.optJSONArray("layers") ?: return@runCatching
        val hillshade = JSONObject().apply {
            put("id", "say-hillshade")
            put("type", "hillshade")
            put("source", "say-dem")
            // Strictly cap at zoom 12.5 so NO sandy terrain blanket ever appears when zooming into cities!
            put("maxzoom", 12.5)
            put("paint", JSONObject().apply {
                put("hillshade-exaggeration", 0.22)
                put("hillshade-shadow-color", "#6B5B45")
                put("hillshade-highlight-color", "#FFFFFF")
                put("hillshade-accent-color", accentColor)
            })
        }
        // Insert immediately after `background` and strictly BELOW ALL fill, line, fill-extrusion & symbol layers
        // so terrain relief appears in mountains/desert and disappears cleanly beneath city neighborhoods!
        insertLayerBeforeLayer(style, layers, hillshade) { l ->
            l.optString("type") != "background"
        }
    }

    private fun latestRainRadarPath(): String? {
        val now = System.currentTimeMillis()
        if (cachedRadarPath != null && now - cachedRadarAt < 5 * 60_000L) return cachedRadarPath
        val body = httpGetString("https://api.rainviewer.com/public/weather-maps.json") ?: return cachedRadarPath
        return runCatching {
            val obj = JSONObject(body)
            val host = obj.optString("host", "https://tilecache.rainviewer.com")
            val past = obj.optJSONObject("radar")?.optJSONArray("past") ?: return@runCatching cachedRadarPath
            if (past.length() == 0) return@runCatching cachedRadarPath
            val path = past.getJSONObject(past.length() - 1).optString("path")
            if (path.isNotBlank()) {
                // Scheme 1 (Original clean blue-green) avoids RainViewer scheme 2's jarring neon pink/magenta smudges
                val url = "$host$path/256/{z}/{x}/{y}/1/1_1.png"
                cachedRadarPath = url
                cachedRadarAt = now
                url
            } else cachedRadarPath
        }.getOrDefault(cachedRadarPath)
    }

    private fun addRainRadar(style: JSONObject) = runCatching {
        val tileUrl = latestRainRadarPath() ?: return@runCatching
        val sources = style.optJSONObject("sources") ?: return@runCatching
        sources.put("say-rain", JSONObject().apply {
            put("type", "raster")
            put("tiles", JSONArray().put(tileUrl))
            put("tileSize", 256)
            // RainViewer free tier caps tiles strictly at zoom 7; requesting z>=8 returns "Zoom Level Not Supported" grey tiles!
            put("maxzoom", 7)
            put("attribution", "RainViewer Live Radar")
        })
        val layers = style.optJSONArray("layers") ?: return@runCatching
        val radar = JSONObject().apply {
            put("id", "say-rain-layer")
            put("type", "raster")
            put("source", "say-rain")
            put("maxzoom", 12.0)
            // Fade smoothly out before street navigation zooms so radar never obscures city streets
            put(
                "paint",
                JSONObject().put(
                    "raster-opacity",
                    JSONArray("""["interpolate",["linear"],["zoom"],4,0.52,8,0.38,11.5,0.0]""")
                )
            )
        }
        insertLayerBefore(style, layers, radar) { it == "symbol" }
    }

    /**
     * Pure vector / DEM topographic contour & relief layer — NEVER overlays baked-text raster tiles
     * (like OpenTopoMap) so Arabic labels remain 100% upright when navigating in any direction.
     */
    private fun addContours(style: JSONObject, opacity: Double = 0.55, lineColor: String = "#B89B72") = runCatching {
        val sources = style.optJSONObject("sources") ?: return@runCatching
        val layers = style.optJSONArray("layers") ?: return@runCatching

        // 1. Always ensure crisp AWS Terrarium DEM hillshade relief exists beneath roads & symbols
        if (!sources.has("say-dem")) {
            addRelief(style, accentColor = lineColor)
        } else {
            // Accentuate hillshade slightly when contour/topo mode is active
            val curLayers = style.optJSONArray("layers") ?: layers
            for (i in 0 until curLayers.length()) {
                val l = curLayers.getJSONObject(i)
                if (l.optString("id") == "say-hillshade") {
                    l.put("maxzoom", 12.5)
                    l.optJSONObject("paint")?.put("hillshade-exaggeration", 0.22)
                    l.optJSONObject("paint")?.put("hillshade-accent-color", lineColor)
                }
            }
        }

        // 2. If MapTiler key is configured, inject crisp native vector contour lines + upright elevation labels
        if (Keys.isSet(Keys.mapTiler)) {
            sources.put("say-vector-contours", JSONObject().apply {
                put("type", "vector")
                put("url", "https://api.maptiler.com/tiles/contours-v2/tiles.json?key=${Keys.mapTiler}")
            })
            val contourLine = JSONObject().apply {
                put("id", "say-contours-line")
                put("type", "line")
                put("source", "say-vector-contours")
                put("source-layer", "contour")
                put("minzoom", 9)
                put("paint", JSONObject().apply {
                    put("line-color", lineColor)
                    put("line-opacity", opacity.coerceIn(0.25, 0.75))
                    put("line-width", JSONArray("""["case",[">=",["%",["to-number",["get","height"]],100],0],1.2,0.65]"""))
                })
            }
            val contourLabel = JSONObject().apply {
                put("id", "say-contours-label")
                put("type", "symbol")
                put("source", "say-vector-contours")
                put("source-layer", "contour")
                put("minzoom", 11)
                put("layout", JSONObject().apply {
                    put("symbol-placement", "line")
                    put("text-field", JSONArray("""["concat",["to-string",["get","height"]]," م"]"""))
                    put("text-font", JSONArray().put("Noto Sans Bold").put("Noto Sans Regular"))
                    put("text-size", 10.5)
                    put("text-keep-upright", true)
                    put("text-letter-spacing", 0.0)
                    put("text-rotation-alignment", "auto")
                    put("text-pitch-alignment", "viewport")
                })
                put("paint", JSONObject().apply {
                    put("text-color", "#5C3A21")
                    put("text-halo-color", "#F7EBD2")
                    put("text-halo-width", 1.8)
                })
            }
            val latestLayers = style.optJSONArray("layers") ?: return@runCatching
            insertLayerBefore(style, latestLayers, contourLine) { it == "symbol" }
            insertLayerBefore(style, style.optJSONArray("layers") ?: return@runCatching, contourLabel) { it == "symbol" }
        }

        // 3. Inject upright vector mountain peak & elevation markers directly from OpenFreeMap openmaptiles
        if (sources.has("openmaptiles")) {
            val peakLayer = JSONObject().apply {
                put("id", "say-topo-peaks")
                put("type", "symbol")
                put("source", "openmaptiles")
                put("source-layer", "mountain_peak")
                put("minzoom", 8)
                put("layout", JSONObject().apply {
                    put(
                        "text-field",
                        JSONArray("""["case",["has","ele"],["concat",["coalesce",["get","name:ar"],["get","name"],""],"\n▲ ",["to-string",["get","ele"]]," م"],["coalesce",["get","name:ar"],["get","name"],""]]""")
                    )
                    put("text-font", JSONArray().put("Noto Sans Bold").put("Noto Sans Regular"))
                    put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],8,10.0,12,12.2,16,14.0]"""))
                    put("text-keep-upright", true)
                    put("text-letter-spacing", 0.0)
                    put("text-rotation-alignment", "viewport")
                    put("text-pitch-alignment", "viewport")
                    put("text-max-width", 9)
                })
                put("paint", JSONObject().apply {
                    put("text-color", "#5C3A21")
                    put("text-halo-color", "#FFFBF0")
                    put("text-halo-width", 2.2)
                })
            }
            val latestLayers = style.optJSONArray("layers") ?: return@runCatching
            latestLayers.put(peakLayer)
            style.put("layers", latestLayers)
        }
    }

    private fun insertLayerBefore(
        style: JSONObject,
        layers: JSONArray,
        newLayer: JSONObject,
        predicate: (String) -> Boolean
    ) {
        insertLayerBeforeLayer(style, layers, newLayer) { predicate(it.optString("type")) }
    }

    private fun insertLayerBeforeLayer(
        style: JSONObject,
        layers: JSONArray,
        newLayer: JSONObject,
        predicate: (JSONObject) -> Boolean
    ) {
        val next = JSONArray()
        var inserted = false
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            if (!inserted && predicate(l)) {
                next.put(newLayer)
                inserted = true
            }
            next.put(l)
        }
        if (!inserted) next.put(newLayer)
        style.put("layers", next)
    }

    private fun applyPalette(
        style: JSONObject,
        p: Palette,
        borders: Boolean,
        wadi: String?,
        peaks: Boolean,
        dashedDesertTracks: Boolean = false
    ): JSONObject {
        runCatching {
            val isDarkPalette = p.land.startsWith("#0") || p.land.startsWith("#1") || p.land.startsWith("#2")
            // Directional viewport light so tall towers & low villas show realistic architectural facets
            style.put("light", JSONObject().apply {
                put("anchor", "viewport")
                put("color", if (isDarkPalette) "#CBD5E1" else "#FFF8EB")
                put("intensity", if (isDarkPalette) 0.42 else 0.55)
                put("position", JSONArray(listOf(1.15, 210, 38)))
            })
            val naturalHeightExpr = JSONArray(
                """["interpolate",["linear"],["zoom"],13.2,0,14.5,["coalesce",["to-number",["get","render_height"]],["to-number",["get","height"]],["*",["to-number",["get","levels"]],3.2],6.0]]"""
            )
            val naturalBaseExpr = JSONArray(
                """["coalesce",["to-number",["get","render_min_height"]],["to-number",["get","min_height"]],0]"""
            )
            val architecturalColorExpr = if (isDarkPalette) {
                JSONArray(
                    """["interpolate",["linear"],["coalesce",["to-number",["get","render_height"]],["to-number",["get","height"]],6],0,"#283548",10,"#334155",26,"#475569",60,"#3B82F6",140,"#38BDF8"]"""
                )
            } else {
                JSONArray(
                    """["interpolate",["linear"],["coalesce",["to-number",["get","render_height"]],["to-number",["get","height"]],6],0,"#D6D1C7",10,"#C4CDD8",26,"#9EB2C9",60,"#7DA4D4",140,"#5B8EC9"]"""
                )
            }

            val layers = style.optJSONArray("layers") ?: return style
            var buildingSource: String? = null
            var buildingSourceLayer: String? = null
            var has3dBuildings = false
            for (i in 0 until layers.length()) {
                val l = layers.getJSONObject(i)
                val id = l.optString("id").lowercase(Locale.US)
                val type = l.optString("type")
                val paint = l.optJSONObject("paint") ?: JSONObject()
                val layout = l.optJSONObject("layout") ?: JSONObject()
                if (hasAny(id, listOf("peak"))) l.put("minzoom", 9)

                when (type) {
                    "fill-extrusion" -> {
                        has3dBuildings = true
                        l.put("minzoom", 13.2)
                        paint.put("fill-extrusion-color", architecturalColorExpr)
                        paint.put("fill-extrusion-height", naturalHeightExpr)
                        paint.put("fill-extrusion-base", naturalBaseExpr)
                        paint.put("fill-extrusion-opacity", 0.86)
                        paint.put("fill-extrusion-vertical-gradient", true)
                    }
                    "background" -> paint.put("background-color", p.land)
                    "fill" -> when {
                        hasAny(id, listOf("water")) -> paint.put("fill-color", p.water)
                        hasAny(id, listOf("building")) -> {
                            if (isDarkPalette) {
                                paint.put("fill-color", p.building)
                                paint.put("fill-outline-color", "#334155")
                            } else {
                                paint.put("fill-color", "#CFC3AE")
                                paint.put("fill-outline-color", "#B3A48B")
                            }
                            if (buildingSource == null && l.has("source") && l.has("source-layer")) {
                                buildingSource = l.optString("source")
                                buildingSourceLayer = l.optString("source-layer")
                            }
                        }
                        hasAny(id, listOf("wood", "forest")) -> paint.put("fill-color", p.wood)
                        hasAny(id, listOf("park", "grass", "scrub", "farm", "garden", "pitch", "wetland")) ->
                            paint.put("fill-color", p.grass)
                        hasAny(id, listOf("sand", "desert", "beach")) -> paint.put("fill-color", p.sand)
                        // High-contrast city zoning colors (NEVER painted with p.land so neighborhoods & blocks always stand out!)
                        hasAny(id, listOf("residential", "suburb", "neighbourhood")) ->
                            paint.put("fill-color", if (isDarkPalette) "#182334" else "#E9E2D2")
                        hasAny(id, listOf("commercial", "retail")) ->
                            paint.put("fill-color", if (isDarkPalette) "#261F2D" else "#EBD6D0")
                        hasAny(id, listOf("industrial")) ->
                            paint.put("fill-color", if (isDarkPalette) "#1F2530" else "#DDD6C7")
                        hasAny(id, listOf("hospital")) ->
                            paint.put("fill-color", if (isDarkPalette) "#2D1D24" else "#F2D6D6")
                        hasAny(id, listOf("school", "university", "college")) ->
                            paint.put("fill-color", if (isDarkPalette) "#242923" else "#E8E3C8")
                        hasAny(id, listOf("aeroway")) ->
                            paint.put("fill-color", if (isDarkPalette) "#222938" else "#DFD9CE")
                        hasAny(id, listOf("landuse", "cemetery", "stadium")) -> {
                            if (isDarkPalette) {
                                paint.put("fill-color", "#182334")
                            } else {
                                paint.put(
                                    "fill-color",
                                    JSONArray(
                                        """["match",["coalesce",["get","class"],""],"residential","#E9E2D2","suburb","#E9E2D2","neighbourhood","#E9E2D2","commercial","#EBD6D0","retail","#EBD6D0","industrial","#DDD6C7","hospital","#F2D6D6","school","#E8E3C8","university","#E8E3C8","college","#E8E3C8","#E9E2D2"]"""
                                    )
                                )
                            }
                        }
                    }
                    "line" -> {
                        tuneRoad(l, paint, id)
                        when {
                            borders && hasAny(id, listOf("boundary")) -> {
                                paint.put("line-color", "#7E22CE")
                                paint.put("line-width", 1.8)
                                paint.put("line-opacity", 0.9)
                            }
                            hasAny(id, listOf("waterway", "river", "stream", "canal")) -> {
                                paint.put("line-color", wadi ?: p.water)
                                if (wadi != null) {
                                    paint.put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],8,1.4,12,2.4,16,4]"""))
                                    paint.put("line-opacity", 0.95)
                                }
                            }
                            hasAny(id, listOf("rail", "aeroway", "boundary", "ferry", "cablecar")) -> Unit
                            hasAny(id, listOf("casing")) -> {
                                paint.put("line-color", if (isDarkPalette) p.casing else "#8C7A62")
                            }
                            hasAny(id, listOf("track")) -> {
                                if (dashedDesertTracks) {
                                    paint.put("line-color", "#4A3B2C")
                                    paint.put("line-dasharray", JSONArray(listOf(3.0, 2.0)))
                                    paint.put("line-opacity", 0.90)
                                } else {
                                    paint.put("line-color", "#B45309")
                                }
                            }
                            hasAny(id, listOf("motorway", "trunk", "primary")) -> paint.put("line-color", p.roadMajor)
                            hasAny(id, listOf("road", "highway", "secondary", "tertiary", "minor", "residential", "service", "path", "bridge", "tunnel")) ->
                                paint.put("line-color", if (isDarkPalette) p.road else "#FFFFFF")
                        }
                    }
                    "symbol" -> {
                        if (layout.has("text-field")) {
                            paint.put("text-color", p.label)
                            paint.put("text-halo-color", p.halo)
                            paint.put("text-halo-width", 2.2)
                            paint.put("text-halo-blur", 0.35)
                            if (!hasAny(id, listOf("housenumber", "shield", "ref"))) {
                                val nameExpr = JSONArray("""["coalesce",["get","name:ar"],["get","name_ar"],["get","name"],["get","name:latin"],["get","name:en"]]""")
                                layout.put("text-field", nameExpr)
                            }
                        }
                        if (layout.has("text-field") || layout.has("icon-image")) {
                            tuneSymbol(l, layout, id)
                        }
                    }
                }
                l.put("paint", paint)
                l.put("layout", layout)
            }
            // Inject crisp dashed desert dirt tracks layer (#4A3B2C) for Rahhal Pro & Sahara Classic themes
            if (dashedDesertTracks && style.optJSONObject("sources")?.has("openmaptiles") == true) {
                val desertTracksLayer = JSONObject().apply {
                    put("id", "say-desert-tracks")
                    put("type", "line")
                    put("source", "openmaptiles")
                    put("source-layer", "transportation")
                    put("minzoom", 8.5)
                    put("filter", JSONArray("""["in","class","track","path"]"""))
                    put("layout", JSONObject().put("line-cap", "round").put("line-join", "round"))
                    put("paint", JSONObject().apply {
                        put("line-color", "#4A3B2C")
                        put("line-dasharray", JSONArray(listOf(3.0, 2.0)))
                        put("line-opacity", 0.88)
                        put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],8.5,1.0,12,1.8,16,3.0]"""))
                    })
                }
                insertLayerBefore(style, style.optJSONArray("layers") ?: layers, desertTracksLayer) { it == "symbol" }
            }
            // Inject real MapLibre 3D extruded buildings (natural proportions: villas low, towers tall) beneath labels
            if (!has3dBuildings && !buildingSource.isNullOrBlank() && !buildingSourceLayer.isNullOrBlank()) {
                val extrudeLayer = JSONObject().apply {
                    put("id", "say-buildings-3d")
                    put("type", "fill-extrusion")
                    put("source", buildingSource)
                    put("source-layer", buildingSourceLayer)
                    put("minzoom", 13.2)
                    put("paint", JSONObject().apply {
                        put("fill-extrusion-color", architecturalColorExpr)
                        put("fill-extrusion-height", naturalHeightExpr)
                        put("fill-extrusion-base", naturalBaseExpr)
                        put("fill-extrusion-opacity", 0.86)
                        put("fill-extrusion-vertical-gradient", true)
                    })
                }
                insertLayerBefore(style, style.optJSONArray("layers") ?: layers, extrudeLayer) { it == "symbol" }
            }
        }
        return style
    }

    private fun rasterStyle(
        id: String,
        tiles: String,
        attribution: String,
        maxzoom: Int = 19,
        nightDim: Boolean = false
    ): String = rasterStyle(id, listOf(tiles), attribution, maxzoom, nightDim)

    private fun rasterStyle(
        id: String,
        tileUrls: List<String>,
        attribution: String,
        maxzoom: Int = 19,
        nightDim: Boolean = false
    ): String {
        val tilesArr = JSONArray().apply { tileUrls.forEach { put(it) } }
        return JSONObject().apply {
            put("version", 8)
            put("glyphs", GLYPHS)
            put("sources", JSONObject().put(id, JSONObject().apply {
                put("type", "raster")
                put("tiles", tilesArr)
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", maxzoom)
                put("attribution", attribution)
            }))
            put("layers", JSONArray().put(JSONObject().apply {
                put("id", id)
                put("type", "raster")
                put("source", id)
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 150)
                    if (nightDim) {
                        put("raster-brightness-max", 0.72)
                        put("raster-contrast", 0.12)
                    }
                })
            }))
        }.toString()
    }

    /**
     * Overlays 100% upright, connected Arabic vector street names, highway lines, and shop/POI labels
     * onto any satellite or clean nolabels raster base map — eliminating upside-down baked raster text
     * when driving South or tilting in 3D, and enabling instant Smart Tap on every visible shop/street.
     */
    private fun withLabels(
        styleJson: String,
        poiOnly: Boolean = false,
        isDarkBase: Boolean = true,
        includeRoads: Boolean = true
    ): String {
        return runCatching {
            val lib = loadLibertyRaw()
            val st = JSONObject(styleJson)
            val openMapTilesRaw = lib.optJSONObject("sources")?.optJSONObject("openmaptiles") ?: return styleJson
            val openMapTiles = JSONObject(openMapTilesRaw.toString())
            st.optJSONObject("sources")?.put("openmaptiles", openMapTiles)
            resolveAndVerifyOpenFreeMapTiles()?.let { tiles ->
                inlinePlanetTiles(st, tiles)
            }
            if (lib.has("sprite") && !st.has("sprite")) st.put("sprite", lib.get("sprite"))
            if (!st.has("glyphs") && lib.has("glyphs")) st.put("glyphs", lib.get("glyphs"))
            val layers = st.optJSONArray("layers") ?: JSONArray()

            // Also enforce upright viewport alignment on any pre-existing symbol layers (e.g., MapTiler Hybrid styles)
            for (j in 0 until layers.length()) {
                val existing = layers.optJSONObject(j) ?: continue
                if (existing.optString("type") == "symbol") {
                    val exLayout = existing.optJSONObject("layout") ?: JSONObject()
                    if (exLayout.has("text-field") || exLayout.has("icon-image")) {
                        tuneSymbol(existing, exLayout, existing.optString("id").lowercase(Locale.US))
                        existing.put("layout", exLayout)
                    }
                }
            }

            val libLayers = lib.optJSONArray("layers") ?: return st.toString()

            val textColor = if (isDarkBase) "#FFFFFF" else "#0F172A"
            val haloColor = if (isDarkBase) "#0B1220" else "#FFFFFF"
            val haloWidth = 2.2

            val roadLayers = mutableListOf<JSONObject>()
            val symbolLayers = mutableListOf<JSONObject>()

            for (i in 0 until libLayers.length()) {
                val l = JSONObject(libLayers.getJSONObject(i).toString())
                val id = l.optString("id").lowercase(Locale.US)
                val type = l.optString("type")
                val sourceLayer = l.optString("source-layer").lowercase(Locale.US)
                val paint = l.optJSONObject("paint") ?: JSONObject()
                val layout = l.optJSONObject("layout") ?: JSONObject()
                if (type == "symbol") {
                    if (hasAny(id, listOf("housenumber", "shield", "ref"))) continue
                    val isPoiLayer = hasAny(id, listOf("poi")) || sourceLayer == "poi"
                    val isPlaceLayer = hasAny(id, listOf("place", "label", "city", "town", "village", "suburb", "neighbourhood", "country", "state")) || sourceLayer == "place"
                    if (poiOnly && !isPoiLayer) continue
                    if (!layout.has("text-field") && !layout.has("icon-image") && !isPlaceLayer && !isPoiLayer) continue
                    if (layout.has("text-field") || isPlaceLayer || isPoiLayer) {
                        layout.put(
                            "text-field",
                            JSONArray("""["coalesce",["get","name:ar"],["get","name_ar"],["get","name"],["get","name:latin"],["get","name:en"]]""")
                        )
                        paint.put("text-color", textColor)
                        paint.put("text-halo-color", haloColor)
                        paint.put("text-halo-width", haloWidth)
                        paint.put("text-halo-blur", 0.35)
                    }
                    tuneSymbol(l, layout, id)
                    l.put("id", "say-${l.optString("id")}")
                    l.put("paint", paint)
                    l.put("layout", layout)
                    symbolLayers.add(l)
                } else if (type == "line" && !poiOnly && includeRoads) {
                    val isRoad = sourceLayer == "transportation" ||
                        hasAny(id, listOf("road_", "bridge_", "tunnel_", "highway"))
                    if (!isRoad) continue
                    if (hasAny(id, listOf("casing", "rail", "aeroway", "ferry", "cablecar", "boundary", "pedestrian"))) continue
                    val isMajor = hasAny(id, listOf("motorway", "trunk", "primary"))
                    val isSecondary = hasAny(id, listOf("secondary", "tertiary"))
                    val isTrack = hasAny(id, listOf("track"))
                    val isTunnel = hasAny(id, listOf("tunnel"))
                    val newPaint = JSONObject().apply {
                        put("line-color", when {
                            isTrack -> "#FBBF24"
                            isMajor -> "#FDE047"
                            isSecondary -> "#FEF08A"
                            else -> "#FFFFFF"
                        })
                        put("line-opacity", when {
                            isTunnel -> 0.30
                            isMajor -> 0.62
                            isSecondary -> 0.48
                            else -> 0.38
                        })
                        put("line-width", when {
                            isMajor -> JSONArray("""["interpolate",["linear"],["zoom"],5,1.0,10,2.2,14,4.2,18,7.5]""")
                            isSecondary -> JSONArray("""["interpolate",["linear"],["zoom"],8,0.8,12,1.8,16,3.8,19,6.2]""")
                            else -> JSONArray("""["interpolate",["linear"],["zoom"],11,0.7,14,1.6,17,3.2,19,5.0]""")
                        })
                    }
                    tuneRoad(l, newPaint, id)
                    l.put("id", "say-${l.optString("id")}")
                    l.put("paint", newPaint)
                    l.put("layout", layout)
                    roadLayers.add(l)
                }
            }
            // Add ALL city/highway road lines first, then ALL place, street, and POI labels cleanly above them!
            roadLayers.forEach { layers.put(it) }
            symbolLayers.forEach { layers.put(it) }
            st.put("layers", layers)
            st.toString()
        }.getOrDefault(styleJson)
    }

    /**
     * Overlays guaranteed transparent Google Arabic Roads & Place Labels (`lyrs=h&hl=ar`) onto
     * Esri Clarity, Esri Latest, Bing Aerial, EOX, or NASA satellite imagery so city streets,
     * highways, neighborhoods, and Arabic names NEVER disappear on satellite views.
     */
    private fun withArabicRoadsOverlay(styleJson: String, nightDim: Boolean = false): String = runCatching {
        val st = JSONObject(styleJson)
        val sources = st.optJSONObject("sources") ?: return styleJson
        val layers = st.optJSONArray("layers") ?: return styleJson
        if (!sources.has("google_labels_ar")) {
            sources.put("google_labels_ar", JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().apply { GOOGLE_LABELS_OVERLAY_AR_TILES.forEach { put(it) } })
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", 20)
                put("attribution", "Google Arabic Roads & Labels")
            })
            layers.put(JSONObject().apply {
                put("id", "google_labels_ar")
                put("type", "raster")
                put("source", "google_labels_ar")
                put("paint", JSONObject().apply {
                    put("raster-resampling", "linear")
                    put("raster-fade-duration", 120)
                    if (nightDim) {
                        put("raster-brightness-max", 0.84)
                    }
                })
            })
        }
        st.toString()
    }.getOrDefault(styleJson)

    /** Guaranteed Crisp Arabic Street Style (direct Google Arabic Streets by day, Esri Dark Gray + Google Arabic by night). */
    internal fun buildCrispArabicStreetStyle(nightDim: Boolean): String =
        googleRoadRasterStyle(nightDim)

    private fun sentinelLayer(): String {
        val sid = Keys.sentinel.trim()
        if (!SAFE_SENTINEL_ID_REGEX.matches(sid)) return "TRUE_COLOR"
        val xml = httpGetString("https://sh.dataspace.copernicus.eu/ogc/wmts/$sid?REQUEST=GetCapabilities&SERVICE=WMTS")
            ?: return "TRUE_COLOR"
        val layerRegex = Regex("<Layer>[\\s\\S]*?</Layer>")
        val idRegex = Regex("<ows:Identifier>([^<]+)</ows:Identifier>")
        val names = layerRegex.findAll(xml).mapNotNull { idRegex.find(it.value)?.groupValues?.getOrNull(1)?.trim() }.toList()
        names.firstOrNull { n ->
            val l = n.lowercase(Locale.US)
            Regex("true[-_ ]?colou?r").containsMatchIn(l) && !l.contains("false")
        }?.let { return it }
        return names.firstOrNull() ?: "TRUE_COLOR"
    }

    private fun utcDateDaysAgo(days: Int): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return sdf.format(Date(System.currentTimeMillis() - days * 86_400_000L))
    }

    internal fun buildBaseStyle(id: String, labels: Boolean, nightDim: Boolean = false): String {
        val normId = normalizeBaseId(id)
        val custom = _config.value.customMaps.firstOrNull { it.id == normId }
        if (custom != null && custom.url != null) {
            return if (custom.url.contains("{z}")) {
                rasterStyle(custom.id, custom.url.replace("{s}", "a"), custom.name, custom.maxzoom, nightDim)
            } else custom.url
        }

        if (normId == "openfreemap_vector") {
            return buildCourseUpVectorStyle(isNight = nightDim, labels = labels)
        }
        if (normId == "google_road") {
            return if (_config.value.googleRoadDirect) {
                googleRoadRasterStyle(nightDim)
            } else {
                if (nightDim) nightStreetStyle() else rasterStyle(
                    "esri_streets",
                    ESRI_STREET_TILE,
                    "Tiles © Esri World Street Map",
                    19,
                    nightDim = false
                )
            }
        }
        if (normId == "google_terrain") {
            return buildThemeStyle("topo_contour_3d", setOf("relief", "contours"), nightDim = nightDim)
        }
        if (normId == "opentopo") {
            return buildThemeStyle("topo_contour_3d", setOf("relief", "contours", "borders"), nightDim = nightDim)
        }
        if (normId == "esri_streets") {
            return if (nightDim) nightStreetStyle() else rasterStyle(
                "esri_streets",
                ESRI_STREET_TILE,
                "Tiles © Esri World Street Map",
                19,
                nightDim = false
            )
        }
        if (normId == "night_streets") {
            return nightStreetStyle()
        }

        val googleSatTiles = listOf(
            "https://mt0.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
            "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
            "https://mt2.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
            "https://mt3.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"
        )

        val raw = when (normId) {
            "google_hybrid" -> rasterStyle(
                "google_hybrid",
                if (labels) GOOGLE_HYBRID_AR_TILES else googleSatTiles,
                "Google Satellite Hybrid (Arabic)", 20, nightDim
            )
            "google_sat" -> rasterStyle(
                "google_sat",
                googleSatTiles,
                "Google Satellite", 20, nightDim
            )
            "clarity" -> rasterStyle(
                "clarity",
                "https://clarity.maptiles.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                "Esri, Maxar, Earthstar Geographics", 18, nightDim
            )
            "esri_latest" -> rasterStyle(
                "esri_latest",
                "https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                "Esri World Imagery, Maxar, Earthstar Geographics", 19, nightDim
            )
            "bing_aerial" -> rasterStyle(
                "bing_aerial",
                listOf(
                    "https://ecn.t0.tiles.virtualearth.net/tiles/a{quadkey}.jpeg?g=14608",
                    "https://ecn.t1.tiles.virtualearth.net/tiles/a{quadkey}.jpeg?g=14608",
                    "https://ecn.t2.tiles.virtualearth.net/tiles/a{quadkey}.jpeg?g=14608",
                    "https://ecn.t3.tiles.virtualearth.net/tiles/a{quadkey}.jpeg?g=14608"
                ),
                "Microsoft Bing Maps Aerial", 19, nightDim
            )
            "eox" -> rasterStyle(
                "eox",
                "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg",
                "Sentinel-2 cloudless by EOX", 14, nightDim
            )
            "nasa_veg" -> {
                val day = utcDateDaysAgo(2)
                rasterStyle(
                    "nasa_veg",
                    "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/VIIRS_SNPP_CorrectedReflectance_BandsM11-I2-I1/default/$day/GoogleMapsCompatible_Level9/{z}/{y}/{x}.jpg",
                    "NASA GIBS Vegetation/Water $day", 9, nightDim
                )
            }
            "nasa", "nasamodis" -> {
                val day = utcDateDaysAgo(2)
                rasterStyle(
                    "nasa",
                    "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/VIIRS_NOAA21_CorrectedReflectance_TrueColor/default/$day/GoogleMapsCompatible_Level9/{z}/{y}/{x}.jpg",
                    "NASA GIBS $day", 9, nightDim
                )
            }
            "maptiler" -> if (Keys.isSet(Keys.mapTiler)) {
                "https://api.maptiler.com/maps/satellite/style.json?key=${Keys.mapTiler}"
            } else {
                rasterStyle("google_sat", googleSatTiles, "Satellite Max", 20, nightDim)
            }
            "hybrid" -> if (Keys.isSet(Keys.mapTiler)) {
                "https://api.maptiler.com/maps/hybrid/style.json?key=${Keys.mapTiler}"
            } else {
                rasterStyle("google_hybrid", if (labels) GOOGLE_HYBRID_AR_TILES else googleSatTiles, "Satellite Hybrid", 20, nightDim)
            }
            "sentinel" -> if (Keys.isSet(Keys.sentinel) && SAFE_SENTINEL_ID_REGEX.matches(Keys.sentinel.trim())) {
                val sid = Keys.sentinel.trim()
                val layerName = sentinelLayer()
                val from = utcDateDaysAgo(30)
                val to = utcDateDaysAgo(0)
                val tiles = "https://sh.dataspace.copernicus.eu/ogc/wmts/$sid" +
                    "?REQUEST=GetTile&SERVICE=WMTS&VERSION=1.0.0&LAYER=$layerName&STYLE=default" +
                    "&FORMAT=image/jpeg&TILEMATRIXSET=PopularWebMercator256" +
                    "&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&MAXCC=20&TIME=$from/$to"
                rasterStyle("s2", tiles, "Copernicus Sentinel-2 $from → $to", 16, nightDim)
            } else {
                rasterStyle("eox", "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg", "Sentinel-2 cloudless", 14, nightDim)
            }
            else -> rasterStyle(
                "clarity",
                "https://clarity.maptiles.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                "Esri, Maxar, Earthstar Geographics", 18, nightDim
            )
        }

        // Pure satellite (google_sat) stays clean without labels; google_hybrid already has Arabic roads/labels baked in via lyrs=y&hl=ar.
        // All other satellite/imagery bases receive the guaranteed transparent Google Arabic Roads & Labels overlay (lyrs=h&hl=ar)!
        if (!labels || normId == "google_sat" || normId == "google_hybrid") return raw
        if (raw.trimStart().startsWith("{")) {
            return withArabicRoadsOverlay(raw, nightDim = nightDim)
        }
        if (raw.startsWith("http") && (normId == "hybrid" || normId == "maptiler")) {
            val body = httpGetStringWithRetry(listOf(raw), maxAttempts = 2)
            if (!body.isNullOrBlank()) {
                return if (normId == "hybrid") body else withArabicRoadsOverlay(body, nightDim = nightDim)
            }
            return rasterStyle("google_hybrid", GOOGLE_HYBRID_AR_TILES, "Satellite Hybrid Fallback", 20, nightDim)
        }
        return raw
    }
}
