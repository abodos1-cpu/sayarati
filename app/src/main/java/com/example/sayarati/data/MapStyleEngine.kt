package com.example.sayarati.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
    val themeId: String = "kashta",
    val baseId: String = "google_hybrid",
    val overlays: Set<String> = setOf("trail", "pins", "names", "tracks", "hazards"),
    val customMaps: List<BaseMapDef> = emptyList(),
    val nightDim: Boolean = false
) {
    fun has(overlay: String): Boolean = overlay in overlays
    val styleOpts: Set<String> get() = overlays.intersect(setOf("relief", "contours", "borders", "nolabels", "rain"))
    val styleKey: String get() = "$baseId/$themeId/${if (nightDim) "n" else "d"}/${styleOpts.sorted().joinToString(",")}"
    val offlineOk: Boolean get() = baseId == "theme"
    val offlineUrl: String get() = MapStyleEngine.BASE_URL
    val isDarkBase: Boolean
        get() = nightDim || (baseId == "theme" && themeId == "night") ||
            baseId in setOf("google_hybrid", "google_sat", "esrimax", "esri", "clarity", "eox", "nasa", "nasamodis", "nasa_veg", "maptiler", "hybrid", "sentinel")
}

object MapStyleEngine {
    const val BASE_URL = "https://tiles.openfreemap.org/styles/liberty"
    private const val GLYPHS = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"

    @Volatile private var cachedRadarPath: String? = null
    @Volatile private var cachedRadarAt: Long = 0L

    val themes = listOf(
        SayTheme(
            "sahara", "ثيم الصحراء (البر)",
            Palette("#F2E5C9", "#72B4D4", "#A9CF92", "#B9DAA4", "#E4C796", "#D9C8AC", "#FFFDF6", "#EAB354", "#B59564", "#111827", "#FFFFFF"),
            relief = true, wadi = "#1E88E5", peaks = true
        ),
        SayTheme(
            "rahal", "ثيم رحال للبر",
            Palette("#FBF6EC", "#7CC3E6", "#C2E2AD", "#D4EBC3", "#F2D2B0", "#E5D8C3", "#FFFFFF", "#F4C266", "#CBB38D", "#1E293B", "#FFFFFF"),
            relief = true, wadi = "#0EA5E9", peaks = true
        ),
        SayTheme(
            "kashta", "البر الشامل",
            Palette("#F3E8D2", "#79B8D1", "#B8D5A3", "#C7E2B8", "#E5C99B", "#D9C9AF", "#FFFDF8", "#EAB354", "#B89A6A", "#1E1B18", "#FFFFFF"),
            relief = true, wadi = "#2B8CBE", peaks = true
        ),
        SayTheme(
            "desert", "صحراء سعودية",
            Palette("#F5F2EB", "#8FC1D4", "#CFD6A8", "#DDE3BF", "#E6D5B8", "#D9CDB5", "#FFFFFF", "#F2C879", "#C9B58E", "#3E2F1C", "#FFFFFF"),
            relief = true, wadi = "#4DB8D1", peaks = true
        ),
        SayTheme(
            "sand", "رمال",
            Palette("#F3E6C8", "#8FC1D4", "#B9C98C", "#CFDBA4", "#EAD7A5", "#E2CFA3", "#FFF9EA", "#F6C26B", "#C9A66B", "#5B3A1A", "#FFF3D6")
        ),
        SayTheme(
            "night", "ليلي",
            Palette("#111A24", "#0B3954", "#14301F", "#173524", "#2A2A22", "#1C2733", "#3B4A5A", "#5B7089", "#1B2530", "#E5E7EB", "#0F1720")
        ),
        SayTheme(
            "oasis", "واحة",
            Palette("#EAF2DF", "#7BB8D6", "#6FAF6A", "#A8D08D", "#E6DDB5", "#D9E4C8", "#FFFFFF", "#F4D77B", "#BFCFA6", "#1F3D1F", "#F4FAEC")
        ),
        SayTheme(
            "topo", "طبوغرافي",
            Palette("#E9E1CF", "#9CC3D5", "#A9B98B", "#C5CFA1", "#E0CF9F", "#D8CDB4", "#F7EBD2", "#E3A857", "#B07A3A", "#4A3B2A", "#F3EBDA"),
            relief = true, peaks = true
        ),
        SayTheme(
            "osmand", "بر وجبال",
            Palette("#F4F1E8", "#8DB9E0", "#C8D7A8", "#D9E4B8", "#EFE3C0", "#E0D8C8", "#FFFFFF", "#F2D16B", "#BDB39A", "#3B2F6B", "#FFFFFF"),
            relief = true, peaks = true
        ),
        SayTheme(
            "relief", "تضاريس",
            Palette("#EFE9DA", "#8DB9E0", "#C3D3A0", "#D5E0B2", "#EADDB4", "#DDD3BE", "#FFFFFF", "#EFC96A", "#B8AC90", "#3A2B5C", "#FFFFFF"),
            relief = true
        ),
        SayTheme(
            "bar", "البر والمسميات",
            Palette("#EFE9DA", "#8DB9E0", "#C3D3A0", "#D5E0B2", "#EADDB4", "#DDD3BE", "#FFFFFF", "#EFC96A", "#B8AC90", "#3A2B5C", "#FFFFFF"),
            relief = true, wadi = "#2B8CBE", peaks = true
        ),
        SayTheme(
            "clear", "طريق واضح",
            Palette("#F4F4EE", "#5BA3E0", "#9BCB7A", "#BFE0A0", "#F0E2A8", "#E4E0D6", "#FFFFFF", "#FFB300", "#7A6A3A", "#000000", "#FFFFFF")
        )
    )

    val builtinBaseMaps = listOf(
        BaseMapDef("google_hybrid", "ستلايت فائق الدقة + أسماء عربية", "أعلى دقة (زوم 20) مع شوارع ومسميات بالعربي", maxzoom = 20),
        BaseMapDef("google_sat", "ستلايت فائق الدقة (صافي)", "أقمار صناعية عالية الدقة جداً (زوم 20)", maxzoom = 20),
        BaseMapDef("esrimax", "ستلايت Esri أقصى دقة + أسماء", "صور Maxar عالية الوضوح مع أسماء البر", maxzoom = 19),
        BaseMapDef("clarity", "ستلايت Clarity (أوضح أرشيف)", "صور نقية بدون غيوم للبر والصحراء", maxzoom = 18),
        BaseMapDef("google_terrain", "تضاريس وجبال عربية", "جبال ومرتفعات وخطوط كنتور بالعربي", maxzoom = 17),
        BaseMapDef("esri_topo", "طوبوغرافي Esri الشامل", "تضاريس ووديان وطرق دقيقة", maxzoom = 19),
        BaseMapDef("opentopo", "طبوغرافي بخطوط كنتور", "خطوط الارتفاعات للرحلات الجبلية", maxzoom = 17),
        BaseMapDef("eox", "سنتينل-2 الصافي (كشف الربيع)", "تجميع سنوي صافي لإظهار الغطاء الأخضر", maxzoom = 14),
        BaseMapDef("nasa_veg", "كشف الربيع والمياه (ناسا VIIRS)", "يبرز الغطاء النباتي بالأخضر والمياه بالأزرق", maxzoom = 9),
        BaseMapDef("nasa", "ناسا آخر يوم (NOAA-21)", "تحديث يومي لمتابعة السيول والسحب والربيع", maxzoom = 9),
        BaseMapDef("nasamodis", "ناسا آخر يوم (NOAA-20)", "قمر صناعي يومي بديل لمتابعة الطقس والأرض", maxzoom = 9)
    )

    private val _config = MutableStateFlow(loadInitial())
    val config: StateFlow<MapConfigState> = _config.asStateFlow()

    private fun loadInitial(): MapConfigState {
        return runCatching {
            MapConfigState(
                themeId = AppPrefs.mapTheme,
                baseId = AppPrefs.mapBase,
                overlays = AppPrefs.mapOverlays,
                customMaps = loadCustomMaps()
            )
        }.getOrElse { MapConfigState() }
    }

    fun reload() {
        _config.value = loadInitial()
    }

    private fun loadCustomMaps(): List<BaseMapDef> {
        val out = mutableListOf<BaseMapDef>()
        runCatching {
            val arr = JSONArray(AppPrefs.customMapsJson)
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                out.add(
                    BaseMapDef(
                        id = m.getString("id"),
                        name = m.getString("name"),
                        hint = "خريطة أضفتها",
                        url = m.getString("url"),
                        maxzoom = m.optInt("maxzoom", 19)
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

    fun isAvailable(b: BaseMapDef): Boolean = when (b.keyName) {
        null -> true
        "maptiler" -> Keys.isSet(Keys.mapTiler)
        "sentinel" -> Keys.isSet(Keys.sentinel)
        else -> true
    }

    fun setTheme(id: String) {
        val cur = _config.value
        val nextOverlays = when (id) {
            "sahara", "rahal", "kashta" -> cur.overlays + setOf("names", "tracks", "relief")
            "bar" -> cur.overlays + "names"
            else -> cur.overlays
        }
        AppPrefs.mapTheme = id
        if (id != "night") AppPrefs.dayMapTheme = id
        AppPrefs.mapBase = "theme"
        AppPrefs.mapOverlays = nextOverlays
        _config.value = cur.copy(themeId = id, baseId = "theme", overlays = nextOverlays)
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
        val cur = _config.value
        AppPrefs.mapBase = id
        _config.value = cur.copy(baseId = id)
    }

    fun setOverlay(id: String, on: Boolean) {
        val cur = _config.value
        val next = if (on) cur.overlays + id else cur.overlays - id
        AppPrefs.mapOverlays = next
        _config.value = cur.copy(overlays = next)
    }

    fun addCustomMap(name: String, url: String, maxzoom: Int = 19): BaseMapDef {
        val b = BaseMapDef("c${System.currentTimeMillis()}", name.ifBlank { "خريطتي" }, "خريطة أضفتها", null, url, maxzoom)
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
        val nextBase = if (cur.baseId == id) "theme" else cur.baseId
        AppPrefs.mapBase = nextBase
        _config.value = cur.copy(customMaps = nextCustom, baseId = nextBase)
    }

    suspend fun resolveStyle(cfg: MapConfigState = _config.value): String = withContext(Dispatchers.IO) {
        if (cfg.baseId == "theme") {
            buildThemeStyle(cfg.themeId, cfg.styleOpts)
        } else {
            val base = buildBaseStyle(cfg.baseId, labels = !cfg.has("nolabels"), nightDim = cfg.nightDim)
            if ("rain" in cfg.styleOpts && base.trimStart().startsWith("{")) {
                runCatching {
                    val st = JSONObject(base)
                    addRainRadar(st)
                    st.toString()
                }.getOrDefault(base)
            } else base
        }
    }

    /** Returns a MapLibre-compatible style URI for OfflineManager (vector theme or cached satellite file URI). */
    fun prepareOfflineStyleUri(includeSatellite: Boolean): String {
        if (!includeSatellite) return BASE_URL
        val satJson = rasterStyle(
            "google_hybrid",
            "https://mt1.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}",
            "Google Satellite Hybrid",
            17
        )
        val file = FileStore.file("offline_sat_hybrid_style.json")
        runCatching { file.writeText(satJson) }
        return android.net.Uri.fromFile(file).toString()
    }

    private fun httpGetString(url: String): String? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
        HttpShared.client.newCall(req).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()

    private fun loadLibertyRaw(): JSONObject? {
        val cache = FileStore.file("style_liberty_raw.json")
        val fresh = httpGetString(BASE_URL)
        if (!fresh.isNullOrBlank()) {
            runCatching { cache.writeText(fresh) }
            return runCatching { JSONObject(fresh) }.getOrNull()
        }
        if (cache.exists()) {
            return runCatching { JSONObject(cache.readText()) }.getOrNull()
        }
        return null
    }

    private fun buildThemeStyle(themeId: String, opts: Set<String>): String {
        val t = themes.firstOrNull { it.id == themeId } ?: themes.first()
        val tag = opts.sorted().joinToString("-")
        val cache = FileStore.file("style_${t.id}${if (tag.isEmpty()) "" else "_$tag"}.json")

        val raw = loadLibertyRaw()
        if (raw != null) {
            val isDesertFlagship = t.id in setOf("sahara", "rahal", "kashta")
            val styled = applyPalette(raw, t.p, borders = "borders" in opts || isDesertFlagship, wadi = t.wadi, peaks = t.peaks)
            if (t.relief || "relief" in opts) addRelief(styled)
            if ("contours" in opts || isDesertFlagship) {
                val op = when {
                    "contours" in opts -> 0.52
                    t.id == "rahal" -> 0.22
                    else -> 0.30
                }
                addContours(styled, opacity = op)
            }
            if ("rain" in opts) addRainRadar(styled)
            val out = styled.toString()
            runCatching { cache.writeText(out) }
            return out
        }
        if (cache.exists()) {
            val cached = runCatching { cache.readText() }.getOrNull()
            if (!cached.isNullOrBlank()) return cached
        }
        return BASE_URL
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
        if (paint.has("line-width")) {
            paint.put("line-width", scaleWidth(paint.opt("line-width"), 1.25))
        }
    }

    private fun tuneSymbol(l: JSONObject, layout: JSONObject, id: String) {
        if (hasAny(id, listOf("poi"))) {
            val cap = when {
                hasAny(id, listOf("transit", "r1")) -> 11.5
                hasAny(id, listOf("r7")) -> 12.5
                else -> 13.0
            }
            val mz = l.optDouble("minzoom", Double.NaN)
            if (mz.isNaN() || mz > cap) l.put("minzoom", cap)
            layout.put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],11,9.5,14,12.0,17,14.5,19,16.5]"""))
            layout.put("icon-size", JSONArray("""["interpolate",["linear"],["zoom"],11,0.6,14,0.9,17,1.1,19,1.3]"""))
            layout.put("text-optional", true)
        } else if (hasAny(id, listOf("highway-name", "road-name", "road_name", "street"))) {
            val cap = if (hasAny(id, listOf("major", "motorway", "trunk", "primary"))) 11.0 else 13.0
            val mz = l.optDouble("minzoom", Double.NaN)
            if (mz.isNaN() || mz > cap) l.put("minzoom", cap)
            layout.put("text-size", JSONArray("""["interpolate",["linear"],["zoom"],11,9.0,14,11.5,17,14.0,19,16.0]"""))
        }
    }

    private fun addRelief(style: JSONObject) = runCatching {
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
            put("paint", JSONObject().apply {
                put("hillshade-exaggeration", 0.65)
                put("hillshade-shadow-color", "#5A4A32")
                put("hillshade-highlight-color", "#FFFFFF")
                put("hillshade-accent-color", "#8A7A5A")
            })
        }
        insertLayerBefore(style, layers, hillshade) { it == "line" || it == "symbol" }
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
                val url = "$host$path/256/{z}/{x}/{y}/2/1_1.png"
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
            put("maxzoom", 12)
            put("attribution", "RainViewer Live Radar")
        })
        val layers = style.optJSONArray("layers") ?: return@runCatching
        val radar = JSONObject().apply {
            put("id", "say-rain-layer")
            put("type", "raster")
            put("source", "say-rain")
            put("paint", JSONObject().put("raster-opacity", 0.62))
        }
        insertLayerBefore(style, layers, radar) { it == "symbol" }
    }

    private fun addContours(style: JSONObject, opacity: Double = 0.55) = runCatching {
        val sources = style.optJSONObject("sources") ?: return@runCatching
        sources.put("say-topo", JSONObject().apply {
            put("type", "raster")
            put("tiles", JSONArray().put("https://tile.opentopomap.org/{z}/{x}/{y}.png"))
            put("tileSize", 256)
            put("maxzoom", 17)
            put("attribution", "© OpenStreetMap contributors, SRTM | OpenTopoMap (CC-BY-SA)")
        })
        val layers = style.optJSONArray("layers") ?: return@runCatching
        val contour = JSONObject().apply {
            put("id", "say-contours")
            put("type", "raster")
            put("source", "say-topo")
            put("paint", JSONObject().put("raster-opacity", opacity))
        }
        insertLayerBefore(style, layers, contour) { it == "symbol" }
    }

    private fun insertLayerBefore(
        style: JSONObject,
        layers: JSONArray,
        newLayer: JSONObject,
        predicate: (String) -> Boolean
    ) {
        val next = JSONArray()
        var inserted = false
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            if (!inserted && predicate(l.optString("type"))) {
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
        peaks: Boolean
    ): JSONObject {
        runCatching {
            val layers = style.optJSONArray("layers") ?: return style
            for (i in 0 until layers.length()) {
                val l = layers.getJSONObject(i)
                val id = l.optString("id").lowercase(Locale.US)
                val type = l.optString("type")
                val paint = l.optJSONObject("paint") ?: JSONObject()
                val layout = l.optJSONObject("layout") ?: JSONObject()
                if (hasAny(id, listOf("peak"))) l.put("minzoom", 9)

                when (type) {
                    "background" -> paint.put("background-color", p.land)
                    "fill" -> when {
                        hasAny(id, listOf("water")) -> paint.put("fill-color", p.water)
                        hasAny(id, listOf("building")) -> paint.put("fill-color", p.building)
                        hasAny(id, listOf("wood", "forest")) -> paint.put("fill-color", p.wood)
                        hasAny(id, listOf("park", "grass", "scrub", "farm", "garden", "pitch", "wetland")) ->
                            paint.put("fill-color", p.grass)
                        hasAny(id, listOf("sand", "desert", "beach")) -> paint.put("fill-color", p.sand)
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
                            hasAny(id, listOf("casing")) -> paint.put("line-color", p.casing)
                            hasAny(id, listOf("track")) -> paint.put("line-color", "#B45309")
                            hasAny(id, listOf("motorway", "trunk", "primary")) -> paint.put("line-color", p.roadMajor)
                            hasAny(id, listOf("road", "highway", "secondary", "tertiary", "minor", "service", "path", "bridge", "tunnel")) ->
                                paint.put("line-color", p.road)
                        }
                    }
                    "symbol" -> if (layout.has("text-field")) {
                        if (!layout.has("text-font")) {
                            layout.put("text-font", JSONArray().put("Noto Sans Regular"))
                        }
                        paint.put("text-color", p.label)
                        paint.put("text-halo-color", p.halo)
                        paint.put("text-halo-width", 3)
                        paint.put("text-halo-blur", 0.4)
                        if (!hasAny(id, listOf("housenumber", "shield", "ref"))) {
                            val nameExpr = JSONArray("""["coalesce",["get","name:ar"],["get","name"]]""")
                            layout.put("text-field", nameExpr)
                        }
                        tuneSymbol(l, layout, id)
                    }
                }
                l.put("paint", paint)
                l.put("layout", layout)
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
    ): String {
        return JSONObject().apply {
            put("version", 8)
            put("glyphs", GLYPHS)
            put("sources", JSONObject().put(id, JSONObject().apply {
                put("type", "raster")
                put("tiles", JSONArray().put(tiles))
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

    private fun withLabels(styleJson: String, poiOnly: Boolean = false): String {
        return runCatching {
            val lib = loadLibertyRaw() ?: return styleJson
            val st = JSONObject(styleJson)
            val openMapTiles = lib.optJSONObject("sources")?.optJSONObject("openmaptiles") ?: return styleJson
            st.optJSONObject("sources")?.put("openmaptiles", openMapTiles)
            if (lib.has("sprite")) st.put("sprite", lib.get("sprite"))
            if (!st.has("glyphs") && lib.has("glyphs")) st.put("glyphs", lib.get("glyphs"))
            val layers = st.optJSONArray("layers") ?: JSONArray()
            val libLayers = lib.optJSONArray("layers") ?: return styleJson
            for (i in 0 until libLayers.length()) {
                val l = JSONObject(libLayers.getJSONObject(i).toString())
                val id = l.optString("id").lowercase(Locale.US)
                val type = l.optString("type")
                val paint = l.optJSONObject("paint") ?: JSONObject()
                val layout = l.optJSONObject("layout") ?: JSONObject()
                if (type == "symbol") {
                    if (hasAny(id, listOf("housenumber", "shield", "ref"))) continue
                    if (poiOnly && !hasAny(id, listOf("poi"))) continue
                    if (!layout.has("text-field") && !layout.has("icon-image")) continue
                    if (layout.has("text-field")) {
                        if (!layout.has("text-font")) {
                            layout.put("text-font", JSONArray().put("Noto Sans Regular"))
                        }
                        layout.put("text-field", JSONArray("""["coalesce",["get","name:ar"],["get","name"]]"""))
                        paint.put("text-color", "#FFFFFF")
                        paint.put("text-halo-color", "#101820")
                        paint.put("text-halo-width", 1.8)
                        paint.put("text-halo-blur", 0.3)
                    }
                    tuneSymbol(l, layout, id)
                } else if (type == "line" && !poiOnly) {
                    if (!hasAny(id, listOf("road_", "bridge_"))) continue
                    if (hasAny(id, listOf("casing", "rail", "aeroway", "ferry", "cablecar", "boundary", "tunnel", "path", "pedestrian"))) continue
                    val newPaint = JSONObject().apply {
                        put("line-color", if (hasAny(id, listOf("track"))) "#FBBF24" else "#FFFFFF")
                        put("line-opacity", 0.5)
                        put("line-width", JSONArray("""["interpolate",["linear"],["zoom"],8,0.5,12,1.2,16,3.0,19,6.0]"""))
                    }
                    tuneRoad(l, newPaint, id)
                    l.put("id", "say-${l.optString("id")}")
                    l.put("paint", newPaint)
                    l.put("layout", layout)
                    layers.put(l)
                    continue
                } else continue
                l.put("id", "say-${l.optString("id")}")
                l.put("paint", paint)
                l.put("layout", layout)
                layers.put(l)
            }
            st.put("layers", layers)
            st.toString()
        }.getOrDefault(styleJson)
    }

    private fun sentinelLayer(): String {
        val xml = httpGetString("https://sh.dataspace.copernicus.eu/ogc/wmts/${Keys.sentinel}?REQUEST=GetCapabilities&SERVICE=WMTS")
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

    private fun buildBaseStyle(id: String, labels: Boolean, nightDim: Boolean = false): String {
        val custom = _config.value.customMaps.firstOrNull { it.id == id }
        if (custom != null && custom.url != null) {
            return if (custom.url.contains("{z}")) {
                rasterStyle(custom.id, custom.url.replace("{s}", "a"), custom.name, custom.maxzoom, nightDim)
            } else custom.url
        }

        val raw = when (id) {
            "google_hybrid" -> rasterStyle(
                "google_hybrid",
                "https://mt1.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}",
                "Google Satellite Hybrid", 20, nightDim
            )
            "google_sat" -> rasterStyle(
                "google_sat",
                "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}",
                "Google Satellite", 20, nightDim
            )
            "google_terrain" -> rasterStyle(
                "google_terrain",
                "https://mt1.google.com/vt/lyrs=p&hl=ar&x={x}&y={y}&z={z}",
                "Google Terrain", 17, nightDim
            )
            "esri_topo" -> rasterStyle(
                "esri_topo",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}",
                "Esri World Topo", 19, nightDim
            )
            "clarity" -> rasterStyle(
                "clarity",
                "https://clarity.maptiles.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                "Esri, Maxar, Earthstar Geographics", 18, nightDim
            )
            "eox" -> rasterStyle(
                "eox",
                "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg",
                "Sentinel-2 cloudless by EOX", 14, nightDim
            )
            "opentopo" -> rasterStyle(
                "opentopo",
                "https://tile.opentopomap.org/{z}/{x}/{y}.png",
                "© OpenStreetMap contributors, SRTM | OpenTopoMap", 17, nightDim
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
                val layer = if (id == "nasa") "VIIRS_NOAA21_CorrectedReflectance_TrueColor" else "VIIRS_NOAA20_CorrectedReflectance_TrueColor"
                rasterStyle(
                    id,
                    "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/$layer/default/$day/GoogleMapsCompatible_Level9/{z}/{y}/{x}.jpg",
                    "NASA GIBS $day", 9, nightDim
                )
            }
            "maptiler" -> if (Keys.isSet(Keys.mapTiler)) {
                "https://api.maptiler.com/maps/satellite/style.json?key=${Keys.mapTiler}"
            } else {
                rasterStyle("google_sat", "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}", "Satellite Max", 20, nightDim)
            }
            "hybrid" -> if (Keys.isSet(Keys.mapTiler)) {
                "https://api.maptiler.com/maps/hybrid/style.json?key=${Keys.mapTiler}"
            } else {
                rasterStyle("google_hybrid", "https://mt1.google.com/vt/lyrs=y&hl=ar&x={x}&y={y}&z={z}", "Satellite Hybrid", 20, nightDim)
            }
            "sentinel" -> if (Keys.isSet(Keys.sentinel)) {
                val layerName = sentinelLayer()
                val from = utcDateDaysAgo(30)
                val to = utcDateDaysAgo(0)
                val tiles = "https://sh.dataspace.copernicus.eu/ogc/wmts/${Keys.sentinel}" +
                    "?REQUEST=GetTile&SERVICE=WMTS&VERSION=1.0.0&LAYER=$layerName&STYLE=default" +
                    "&FORMAT=image/jpeg&TILEMATRIXSET=PopularWebMercator256" +
                    "&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&MAXCC=20&TIME=$from/$to"
                rasterStyle("s2", tiles, "Copernicus Sentinel-2 $from → $to", 16, nightDim)
            } else {
                rasterStyle("eox", "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2024_3857/default/g/{z}/{y}/{x}.jpg", "Sentinel-2 cloudless", 14, nightDim)
            }
            "esrimax" -> rasterStyle(
                "esrimax",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                "Esri, Maxar, Earthstar Geographics", 19, nightDim
            )
            else -> rasterStyle(
                "esri",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
                "Esri, Maxar, Earthstar Geographics", 18, nightDim
            )
        }

        // Google Hybrid & Google Terrain already include crisp native Arabic labels
        if (!labels || id in setOf("opentopo", "google_hybrid", "google_terrain", "esri_topo", "google_sat")) return raw
        if (raw.trimStart().startsWith("{")) return withLabels(raw)
        if (raw.startsWith("http") && (id == "hybrid" || id == "maptiler")) {
            val body = httpGetString(raw)
            if (!body.isNullOrBlank()) return withLabels(body, poiOnly = id == "hybrid")
        }
        return raw
    }
}
