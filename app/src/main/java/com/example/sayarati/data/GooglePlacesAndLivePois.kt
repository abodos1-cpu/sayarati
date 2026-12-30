package com.example.sayarati.data

import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.LiveViewportPoi
import com.example.sayarati.model.NamedPlace
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Place
import com.example.sayarati.model.kNearbyCats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.floor
import kotlin.math.pow

/**
 * Smart Saudi Arabic dialect synonym dictionary mapping colloquial everyday search terms
 * directly to exact OSM Overpass tags AND Google Places (New) included types.
 */
object SaudiSearchSynonyms {

    data class SynonymMatch(
        val cat: NearbyCat,
        val googleTypes: List<String>,
        val fallbackTerms: List<String>
    )

    private val TASHKEEL_RE = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val PUNCT_RE = Regex("[^\\p{L}\\p{N}\\s]")
    private val MULTI_SPACE_RE = Regex("\\s+")

    /** Normalizes Arabic letters (أ/إ/آ→ا, ة→ه, ى→ي) so colloquial spelling differences always match. */
    fun normalizeArabic(raw: String): String {
        return raw.trim()
            .replace(TASHKEEL_RE, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(PUNCT_RE, " ")
            .replace(MULTI_SPACE_RE, " ")
            .trim()
            .lowercase(Locale.US)
    }

    private val marketKeywords = setOf(
        "بقاله", "بقالات", "تموينات", "تموين", "سوبرماركت", "سوبر ماركت",
        "ميني ماركت", "هايبر", "هايبرماركت", "مقاضي", "مواد غذائيه",
        "grocery", "supermarket", "convenience", "market"
    )
    private val pharmacyKeywords = setOf(
        "صيدليه", "صيدليات", "دواء", "ادويه", "علاج",
        "pharmacy", "drugstore"
    )
    private val fuelKeywords = setOf(
        "محطه", "محطات", "بنزين", "وقود", "محطه بنزين", "محطه وقود",
        "ديزل", "بانزين", "تعبئه وقود", "fuel", "gas", "gas station", "petrol"
    )
    private val hospitalKeywords = setOf(
        "مستشفي", "مستشفيات", "مستوصف", "مستوصفات", "عياده", "عيادات",
        "طوارئ", "طواري", "مركز صحي", "مجمع طبي", "hospital", "clinic"
    )
    private val mosqueKeywords = setOf(
        "مسجد", "مساجد", "جامع", "جوامع", "مصلي", "مصلى", "mosque"
    )
    private val cafeKeywords = setOf(
        "كوفي", "قهوه", "كافيه", "مقهي", "كافيهات", "مقاهي", "كوفي شوب",
        "cafe", "coffee", "coffee shop"
    )
    private val restaurantKeywords = setOf(
        "مطعم", "مطاعم", "بوفيه", "بوفيات", "كافتيريا", "اكل", "غداء", "عشاء", "فطور",
        "وجبات سريعه", "بروست", "شاورما", "مندي", "مضغوط", "بخاري",
        "restaurant", "fast food", "food"
    )
    private val carRepairKeywords = setOf(
        "بنشر", "بنشري", "ورشه", "ورش", "ورشه سيارات", "غيار زيت", "تغيير زيت",
        "كفرات", "اطارات", "ميكانيكي", "صيانه سيارات", "كهربائي سيارات", "ميزان",
        "car repair", "tyres", "tires", "oil change", "mechanic"
    )
    private val atmKeywords = setOf("صراف", "صرافه", "بنك", "مصرف", "atm", "bank")
    private val hotelKeywords = setOf("فندق", "فنادق", "شقق", "شقق مفروشه", "استراحه", "hotel")
    private val mallKeywords = setOf("مول", "مولات", "مجمع تجاري", "سوق", "mall")
    private val landmarkKeywords = setOf("معالم", "سياحه", "منتزه", "حديقه", "landmark", "park")

    /**
     * Resolves a user search query (including colloquial Saudi phrases like "أقرب بقالة",
     * "بنشر", "غيار زيت", "صيدليه", "بوفيه", "مستوصف") into a structured category match.
     */
    fun match(rawQuery: String): SynonymMatch? {
        val norm = normalizeArabic(rawQuery)
            .removePrefix("اقرب ")
            .removePrefix("قريب ")
            .removePrefix("ابغى ")
            .removePrefix("ابي ")
            .removePrefix("وين ")
            .trim()
        if (norm.isEmpty()) return null

        val catId = when {
            norm in marketKeywords -> "market"
            norm in pharmacyKeywords -> "pharmacy"
            norm in fuelKeywords -> "fuel"
            norm in hospitalKeywords -> "hospital"
            norm in mosqueKeywords -> "mosque"
            norm in cafeKeywords -> "cafe"
            norm in restaurantKeywords -> "restaurant"
            norm in carRepairKeywords -> "car_repair"
            norm in atmKeywords -> "atm"
            norm in hotelKeywords -> "hotel"
            norm in mallKeywords -> "mall"
            norm in landmarkKeywords -> "landmark"
            else -> null
        } ?: return null

        val cat = kNearbyCats.firstOrNull { it.id == catId } ?: return null
        return SynonymMatch(
            cat = cat,
            googleTypes = googleTypesForCategory(catId),
            fallbackTerms = fallbackTermsForCategory(catId, cat.label)
        )
    }

    fun googleTypesForCategory(catId: String): List<String> = when (catId) {
        "market" -> listOf("grocery_store", "supermarket", "convenience_store")
        "pharmacy" -> listOf("pharmacy", "drugstore")
        "fuel" -> listOf("gas_station")
        "hospital" -> listOf("hospital", "medical_clinic", "doctor")
        "mosque" -> listOf("mosque")
        "cafe" -> listOf("cafe", "coffee_shop")
        "restaurant" -> listOf("restaurant", "fast_food_restaurant", "cafe")
        "car_repair" -> listOf("car_repair", "auto_parts_store")
        "atm" -> listOf("atm", "bank")
        "hotel" -> listOf("hotel", "lodging")
        "mall" -> listOf("shopping_mall")
        "landmark" -> listOf("tourist_attraction", "park")
        else -> emptyList()
    }

    fun fallbackTermsForCategory(catId: String, defaultLabel: String): List<String> = when (catId) {
        "market" -> listOf("تموينات", "بقالة", "سوبرماركت", "supermarket")
        "pharmacy" -> listOf("صيدلية", "pharmacy")
        "fuel" -> listOf("محطة بنزين", "fuel")
        "hospital" -> listOf("مستشفى", "مستوصف", "hospital")
        "mosque" -> listOf("مسجد", "جامع", "mosque")
        "cafe" -> listOf("كوفي", "مقهى", "cafe")
        "restaurant" -> listOf("مطعم", "بوفيه", "restaurant")
        "car_repair" -> listOf("ورشة سيارات", "بنشر", "car repair")
        "atm" -> listOf("بنك", "صراف", "bank")
        "hotel" -> listOf("فندق", "hotel")
        "mall" -> listOf("مول", "mall")
        else -> listOf(defaultLabel)
    }
}

/**
 * Optional Google Places API (New) client — activates automatically ONLY when the user configures
 * their own optional `google_places` API key in Settings.
 * Uses `rankPreference = "DISTANCE"`, `languageCode = "ar"`, `regionCode = "SA"`, and strict field masks.
 */
object GooglePlacesClient {
    private const val SEARCH_TEXT_URL = "https://places.googleapis.com/v1/places:searchText"
    private const val SEARCH_NEARBY_URL = "https://places.googleapis.com/v1/places:searchNearby"
    private const val FIELD_MASK =
        "places.id,places.displayName,places.formattedAddress,places.shortFormattedAddress," +
            "places.location,places.rating,places.userRatingCount,places.primaryType,places.types," +
            "places.currentOpeningHours.openNow,places.nationalPhoneNumber,places.websiteUri"

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client by lazy {
        HttpShared.client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun isAvailable(): Boolean = Keys.hasGooglePlacesKey()

    /**
     * Text search (`places:searchText`) ranked strictly by DISTANCE around `(lat, lng)` when coordinates are available.
     */
    suspend fun searchText(
        query: String,
        lat: Double?,
        lng: Double?,
        radiusMeters: Double = 15_000.0,
        maxResults: Int = 18
    ): List<Place> = withContext(Dispatchers.IO) {
        val key = Keys.googlePlaces
        if (!Keys.isSet(key) || query.isBlank()) return@withContext emptyList()
        val body = JSONObject().apply {
            put("textQuery", query.trim())
            put("languageCode", "ar")
            put("regionCode", "SA")
            put("maxResultCount", maxResults.coerceIn(1, 20))
            if (lat != null && lng != null) {
                put("rankPreference", "DISTANCE")
                put("locationBias", JSONObject().put("circle", JSONObject().apply {
                    put("center", JSONObject().put("latitude", lat).put("longitude", lng))
                    put("radius", radiusMeters.coerceIn(500.0, 50_000.0))
                }))
            }
        }
        val responseText = executePost(SEARCH_TEXT_URL, key, body) ?: return@withContext emptyList()
        parsePlacesResponse(responseText, lat, lng, fallbackCat = null)
    }

    /**
     * Nearby category search (`places:searchNearby`) strictly ranked by DISTANCE within `radiusMeters`.
     */
    suspend fun searchNearby(
        cat: NearbyCat,
        lat: Double,
        lng: Double,
        radiusMeters: Double = 10_000.0,
        maxResults: Int = 20
    ): List<Place> = withContext(Dispatchers.IO) {
        val key = Keys.googlePlaces
        if (!Keys.isSet(key)) return@withContext emptyList()
        val types = SaudiSearchSynonyms.googleTypesForCategory(cat.id)
        if (types.isEmpty()) {
            return@withContext searchText(cat.label, lat, lng, radiusMeters, maxResults)
        }
        val body = JSONObject().apply {
            put("includedTypes", JSONArray(types))
            put("languageCode", "ar")
            put("regionCode", "SA")
            put("rankPreference", "DISTANCE")
            put("maxResultCount", maxResults.coerceIn(1, 20))
            put("locationRestriction", JSONObject().put("circle", JSONObject().apply {
                put("center", JSONObject().put("latitude", lat).put("longitude", lng))
                put("radius", radiusMeters.coerceIn(500.0, 50_000.0))
            }))
        }
        val responseText = executePost(SEARCH_NEARBY_URL, key, body) ?: return@withContext emptyList()
        parsePlacesResponse(responseText, lat, lng, fallbackCat = cat)
    }

    private fun executePost(url: String, apiKey: String, payload: JSONObject): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMedia))
            .header("X-Goog-Api-Key", apiKey)
            .header("X-Goog-FieldMask", FIELD_MASK)
            .header("Accept-Language", "ar")
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.string() else null
        }
    }.getOrNull()

    /** Parses Google Places API (New) JSON response into app `Place` models sorted strictly closest-first. */
    internal fun parsePlacesResponse(
        jsonBody: String,
        originLat: Double?,
        originLng: Double?,
        fallbackCat: NearbyCat? = null
    ): List<Place> {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("places") ?: return emptyList()
        val out = mutableListOf<Place>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val loc = p.optJSONObject("location") ?: continue
            val la = loc.optDouble("latitude", Double.NaN)
            val lo = loc.optDouble("longitude", Double.NaN)
            if (la.isNaN() || lo.isNaN()) continue
            val name = p.optJSONObject("displayName")?.optString("text")?.trim().orEmpty()
                .ifBlank { fallbackCat?.label ?: continue }
            val sub = p.optString("shortFormattedAddress")
                .ifBlank { p.optString("formattedAddress") }
                .trim()
            val primaryType = p.optString("primaryType").lowercase(Locale.US)
            val (catId, catLabel, icon) = mapGoogleType(primaryType, fallbackCat)
            val rating = p.optDouble("rating", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val ratingCount = p.optInt("userRatingCount", 0)
            val openObj = p.optJSONObject("currentOpeningHours")
            val isOpenNow = if (openObj != null && openObj.has("openNow")) openObj.optBoolean("openNow") else null
            val distM = if (originLat != null && originLng != null) {
                GeoMath.meters(originLat, originLng, la, lo)
            } else null

            val popPct = when {
                rating != null && ratingCount >= 100 -> ((rating / 5.0) * 100).toInt().coerceIn(60, 99)
                rating != null -> ((rating / 5.0) * 90).toInt().coerceIn(50, 95)
                else -> 72
            }
            val popLabel = when {
                rating != null && ratingCount > 0 -> "★ ${"%.1f".format(Locale.US, rating)} ($ratingCount تقييم)"
                rating != null -> "★ ${"%.1f".format(Locale.US, rating)}"
                else -> "Google Places"
            }

            out.add(
                Place(
                    name = name,
                    sub = sub,
                    lat = la,
                    lng = lo,
                    dist = distM,
                    icon = icon,
                    categoryId = catId,
                    categoryLabel = catLabel,
                    openingHours = when (isOpenNow) {
                        true -> "مفتوح الآن"
                        false -> "مغلق حالياً"
                        null -> ""
                    },
                    phone = p.optString("nationalPhoneNumber").trim(),
                    website = p.optString("websiteUri").trim(),
                    address = sub,
                    popularityPct = popPct,
                    popularityLabel = popLabel,
                    peakStatus = if (isOpenNow == true) "مفتوح الآن" else if (isOpenNow == false) "مغلق حالياً" else "",
                    osmId = "gplaces/${p.optString("id")}",
                    communityRating = rating,
                    communityCount = ratingCount
                )
            )
        }
        if (originLat != null && originLng != null) {
            out.sortBy { it.dist ?: Double.POSITIVE_INFINITY }
        }
        return out
    }

    private fun mapGoogleType(primaryType: String, fallbackCat: NearbyCat?): Triple<String, String, String> {
        if (fallbackCat != null) return Triple(fallbackCat.id, fallbackCat.label, fallbackCat.icon)
        return when {
            primaryType in setOf("gas_station", "electric_vehicle_charging_station") -> Triple("fuel", "محطة بنزين", "⛽")
            primaryType in setOf("pharmacy", "drugstore") -> Triple("pharmacy", "صيدلية", "💊")
            primaryType in setOf("grocery_store", "supermarket", "convenience_store", "market") -> Triple("market", "بقالة / تموينات", "🛒")
            primaryType in setOf("hospital", "medical_clinic", "doctor", "dentist") -> Triple("hospital", "مستشفى / عيادة", "🏥")
            primaryType == "mosque" || primaryType == "place_of_worship" -> Triple("mosque", "مسجد", "🕌")
            primaryType in setOf("cafe", "coffee_shop", "bakery") -> Triple("cafe", "كوفي / مقهى", "☕")
            primaryType in setOf("restaurant", "fast_food_restaurant", "meal_takeaway") -> Triple("restaurant", "مطعم", "🍽️")
            primaryType in setOf("car_repair", "auto_parts_store", "tire_shop") -> Triple("car_repair", "بنشر / ورشة", "🔧")
            primaryType in setOf("bank", "atm") -> Triple("atm", "بنك / صراف", "🏧")
            primaryType in setOf("hotel", "lodging", "motel") -> Triple("hotel", "فندق", "🏨")
            primaryType in setOf("shopping_mall", "department_store") -> Triple("mall", "مول", "🛍️")
            else -> Triple("landmark", "محل / معلم", "📍")
        }
    }
}

/**
 * Live viewport fetcher + local disk cache for everyday city services
 * (groceries, pharmacies, fuel stations, mosques, and restaurants) displayed at zoom >= 14.5
 * on BOTH street & satellite maps with distinct icons and clickable upright Arabic labels.
 */
object LiveServicesRepo {
    private const val FILE = "live_pois_cache.jsonl"
    private const val CELL = 0.025 // ~2.5 km grid cell
    private const val CELL_TTL_MS = 6L * 3600L * 1000L

    private val seen = mutableSetOf<String>()
    private var allCache: MutableList<LiveViewportPoi>? = null
    private val grid = HashMap<Long, MutableList<LiveViewportPoi>>(256)
    private val fetchedCells = ConcurrentHashMap<String, Long>()
    private val inFlightCells = ConcurrentHashMap<String, Boolean>()

    private fun cellKey(lat: Double, lng: Double): Long {
        val i = floor(lat / CELL).toInt()
        val j = floor(lng / CELL).toInt()
        return (i.toLong() shl 32) or (j.toLong() and 0xFFFFFFFFL)
    }

    private fun indexPoi(p: LiveViewportPoi) {
        grid.getOrPut(cellKey(p.lat, p.lng)) { mutableListOf() }.add(p)
    }

    @Synchronized
    private fun load(): MutableList<LiveViewportPoi> {
        allCache?.let { return it }
        val list = mutableListOf<LiveViewportPoi>()
        grid.clear()
        for (r in FileStore.readAll(FILE)) {
            runCatching {
                val p = LiveViewportPoi.fromJson(r)
                val k = "${p.name.lowercase(Locale.US)}|${"%.4f".format(Locale.US, p.lat)}|${"%.4f".format(Locale.US, p.lng)}"
                if (seen.add(k)) {
                    list.add(p)
                    indexPoi(p)
                }
            }
        }
        allCache = list
        return list
    }

    internal fun classifyTags(tags: JSONObject): String? {
        val shop = tags.optString("shop").lowercase(Locale.US)
        val amenity = tags.optString("amenity").lowercase(Locale.US)
        return when {
            shop in setOf("convenience", "supermarket", "grocery") -> "grocery"
            amenity == "pharmacy" -> "pharmacy"
            amenity == "fuel" -> "fuel"
            amenity == "place_of_worship" -> "mosque"
            amenity in setOf("restaurant", "fast_food", "cafe") -> "restaurant"
            else -> null
        }
    }

    suspend fun ensure(s: Double, w: Double, n: Double, e: Double): Int = withContext(Dispatchers.IO) {
        val i0 = floor(s / CELL).toInt()
        val i1 = floor(n / CELL).toInt()
        val j0 = floor(w / CELL).toInt()
        val j1 = floor(e / CELL).toInt()
        if ((i1 - i0 + 1) * (j1 - j0 + 1) > 6) return@withContext 0

        val now = System.currentTimeMillis()
        var totalAdded = 0
        var fetched = 0
        outer@ for (i in i0..i1) {
            for (j in j0..j1) {
                if (fetched >= 2) break@outer
                val key = "$i,$j"
                val prevAt = fetchedCells[key]
                if (prevAt != null && now - prevAt < CELL_TTL_MS) continue
                if (inFlightCells.putIfAbsent(key, true) != null) continue
                fetched++
                try {
                    val cs = i * CELL; val cw = j * CELL
                    val cn = cs + CELL; val ce = cw + CELL
                    val bb = "($cs,$cw,$cn,$ce)"
                    val q = "[out:json][timeout:8];(" +
                        """nwr["shop"~"^(convenience|supermarket|grocery)$"]$bb;""" +
                        """nwr["amenity"~"^(pharmacy|fuel|place_of_worship|restaurant|fast_food|cafe)$"]$bb;""" +
                        ");out center tags 140;"
                    val json = GeoAndRouting.queryOverpassFastPublic(q, timeoutMs = 5_500L)
                    if (json != null) {
                        val els = json.optJSONArray("elements")
                        if (els != null) {
                            val list = load()
                            val appendBuf = StringBuilder()
                            for (idx in 0 until els.length()) {
                                val m = els.optJSONObject(idx) ?: continue
                                val tags = m.optJSONObject("tags") ?: continue
                                val kind = classifyTags(tags) ?: continue
                                val la: Double
                                val lo: Double
                                if (m.has("lat")) {
                                    la = m.getDouble("lat"); lo = m.getDouble("lon")
                                } else {
                                    val ctr = m.optJSONObject("center") ?: continue
                                    la = ctr.getDouble("lat"); lo = ctr.getDouble("lon")
                                }
                                val name = tags.optString("name:ar")
                                    .ifBlank { tags.optString("name") }
                                    .ifBlank { tags.optString("brand:ar") }
                                    .ifBlank { tags.optString("brand") }
                                    .trim()
                                    .ifBlank {
                                        when (kind) {
                                            "fuel" -> "محطة بنزين"
                                            "pharmacy" -> "صيدلية"
                                            "grocery" -> "تموينات"
                                            "mosque" -> "مسجد"
                                            else -> ""
                                        }
                                    }
                                if (name.isBlank()) continue
                                val sub = tags.optString("addr:street").ifBlank { tags.optString("brand:ar") }
                                val k = "${name.lowercase(Locale.US)}|${"%.4f".format(Locale.US, la)}|${"%.4f".format(Locale.US, lo)}"
                                val added = synchronized(this@LiveServicesRepo) {
                                    if (seen.add(k)) {
                                        val poi = LiveViewportPoi(name, kind, la, lo, sub)
                                        list.add(poi)
                                        indexPoi(poi)
                                        appendBuf.append("${poi.toJson()}\n")
                                        true
                                    } else false
                                }
                                if (added) totalAdded++
                            }
                            if (appendBuf.isNotEmpty()) {
                                runCatching { FileStore.file(FILE).appendText(appendBuf.toString()) }
                            }
                        }
                        fetchedCells[key] = now
                    }
                } finally {
                    inFlightCells.remove(key)
                }
            }
        }
        totalAdded
    }

    suspend fun inBounds(
        s: Double,
        w: Double,
        n: Double,
        e: Double,
        limit: Int = 140
    ): List<LiveViewportPoi> = withContext(Dispatchers.IO) {
        load()
        val cy = (s + n) / 2.0
        val cx = (w + e) / 2.0
        val i0 = floor(s / CELL).toInt()
        val i1 = floor(n / CELL).toInt()
        val j0 = floor(w / CELL).toInt()
        val j1 = floor(e / CELL).toInt()
        val out = ArrayList<LiveViewportPoi>(96)
        synchronized(this@LiveServicesRepo) {
            for (i in i0..i1) {
                for (j in j0..j1) {
                    val bucket = grid[(i.toLong() shl 32) or (j.toLong() and 0xFFFFFFFFL)] ?: continue
                    for (p in bucket) {
                        if (p.lat in s..n && p.lng in w..e) out.add(p)
                    }
                }
            }
        }
        out.sortedWith(
            compareBy<LiveViewportPoi> { it.sortRank }
                .thenBy { (it.lat - cy).pow(2) + (it.lng - cx).pow(2) }
        ).take(limit)
    }

    suspend fun nearbyForIdentify(lat: Double, lng: Double, tolMeters: Double): List<LiveViewportPoi> {
        val dl = (tolMeters / 111_000.0).coerceAtLeast(0.0007)
        return inBounds(lat - dl, lng - dl, lat + dl, lng + dl, limit = 30)
            .filter { GeoMath.meters(lat, lng, it.lat, it.lng) <= tolMeters }
            .sortedBy { GeoMath.meters(lat, lng, it.lat, it.lng) }
    }
}

/**
 * Imports custom offline desert landmark packs (GPX / KML / GeoJSON / CSV) without requiring any storage
 * permissions (fed via Android Storage Access Framework `OpenDocument`).
 */
object DesertPackImporter {
    private const val MAX_BYTES = 24 * 1024 * 1024 // 24 MB safety ceiling (supports 15,000+ landmark packs)

    data class ImportResult(
        val importedCount: Int,
        val skippedCount: Int,
        val totalCustomCount: Int,
        val formatLabel: String,
        val message: String,
        val wadiCount: Int = 0,
        val jabalCount: Int = 0,
        val fayadCount: Int = 0,
        val nafudCount: Int = 0,
        val waterCount: Int = 0,
        val hijraCount: Int = 0
    )

    fun importStream(stream: InputStream, fileNameHint: String = ""): ImportResult {
        val bytes = stream.use { input ->
            val buf = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(tmp)
                if (n <= 0) break
                total += n
                if (total > MAX_BYTES) {
                    return ImportResult(0, 0, OsmNamesRepo.customPackCount(), "غير مدعوم", "حجم الملف يتجاوز الحد الآمن (24 ميجابايت)")
                }
                buf.write(tmp, 0, n)
            }
            buf.toByteArray()
        }
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        return importText(text, fileNameHint)
    }

    fun importText(rawText: String, fileNameHint: String = ""): ImportResult {
        val trimmed = rawText.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) {
            return ImportResult(0, 0, OsmNamesRepo.customPackCount(), "فارغ", "الملف فارغ — لم يتم العثور على مواقع")
        }
        val hint = fileNameHint.lowercase(Locale.US)
        val (formatLabel, parsed) = when {
            hint.endsWith(".geojson") || hint.endsWith(".json") || trimmed.startsWith("{") ->
                "GeoJSON" to parseGeoJson(trimmed)
            hint.endsWith(".kml") || trimmed.contains("<kml", ignoreCase = true) || trimmed.contains("<Placemark", ignoreCase = true) ->
                "KML" to parseKml(trimmed)
            hint.endsWith(".gpx") || trimmed.contains("<gpx", ignoreCase = true) || trimmed.contains("<wpt", ignoreCase = true) ->
                "GPX" to parseGpx(trimmed)
            else -> "CSV" to parseCsv(trimmed)
        }
        val (places, skipped) = parsed
        if (places.isEmpty()) {
            return ImportResult(
                importedCount = 0,
                skippedCount = skipped,
                totalCustomCount = OsmNamesRepo.customPackCount(),
                formatLabel = formatLabel,
                message = "لم يتم العثور على إحداثيات صالحة داخل ملف $formatLabel"
            )
        }
        var wadiCount = 0
        var jabalCount = 0
        var fayadCount = 0
        var nafudCount = 0
        var waterCount = 0
        var hijraCount = 0
        for (p in places) {
            when (p.categoryGroup) {
                "wadi" -> wadiCount++
                "jabal" -> jabalCount++
                "fayad" -> fayadCount++
                "nafud" -> nafudCount++
                "water" -> waterCount++
                "hijra" -> hijraCount++
            }
        }
        val added = OsmNamesRepo.appendCustomPack(places)
        val totalCustom = OsmNamesRepo.customPackCount()
        val breakdown = buildList {
            if (wadiCount > 0) add("$wadiCount أودية")
            if (jabalCount > 0) add("$jabalCount جبال")
            if (fayadCount > 0) add("$fayadCount فياض")
            if (nafudCount > 0) add("$nafudCount نفود")
            if (waterCount > 0) add("$waterCount آبار")
            if (hijraCount > 0) add("$hijraCount هجر")
        }.joinToString(" • ")
        val msg = if (added > 0) {
            val detail = if (breakdown.isNotEmpty()) " ($breakdown)" else ""
            "تم استيراد $added معلم بري ($formatLabel)$detail للعمل بدون نت ✅"
        } else {
            "جميع المعالم في الملف ($formatLabel) محفوظة مسبقاً ($totalCustom معلم مخصص)"
        }
        return ImportResult(
            importedCount = added,
            skippedCount = skipped,
            totalCustomCount = totalCustom,
            formatLabel = formatLabel,
            message = msg,
            wadiCount = wadiCount,
            jabalCount = jabalCount,
            fayadCount = fayadCount,
            nafudCount = nafudCount,
            waterCount = waterCount,
            hijraCount = hijraCount
        )
    }

    private fun isValidCoord(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)

    private fun cleanXmlText(s: String): String = s
        .replace(Regex("<!\\[CDATA\\[(.*?)]]>", RegexOption.DOT_MATCHES_ALL), "$1")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(Regex("<[^>]+>"), "")
        .trim()
        .take(80)

    private fun makePlace(rawName: String, lat: Double, lng: Double, hintKind: String = "", descHint: String = ""): NamedPlace? {
        if (!isValidCoord(lat, lng)) return null
        val name = rawName.trim().take(80)
        if (name.length < 2) return null
        val kind = OsmNamesRepo.classifyCustomDesertKind(name, hintKind, descHint)
        val rank = when (kind) {
            "reserve", "nafud" -> 2
            "jabal", "wadi", "dahl", "laba" -> 3
            else -> 4
        }
        return NamedPlace(name = name, kind = kind, lat = lat, lng = lng, rank = rank)
    }

    private fun parseGpx(xml: String): Pair<List<NamedPlace>, Int> =
        GpxTrailCodec.parseWaypointsToNamedPlaces(xml)

    private fun parseKml(xml: String): Pair<List<NamedPlace>, Int> {
        val out = mutableListOf<NamedPlace>()
        var skipped = 0
        val pmRegex = Regex("""<Placemark\b[^>]*>(.*?)</Placemark>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val nameRe = Regex("""<name\b[^>]*>(.*?)</name>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val descRe = Regex("""<description\b[^>]*>(.*?)</description>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val coordRe = Regex("""<coordinates\b[^>]*>(.*?)</coordinates>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        for (m in pmRegex.findAll(xml)) {
            val body = m.groupValues[1]
            val rawName = nameRe.find(body)?.groupValues?.get(1)?.let { cleanXmlText(it) } ?: ""
            val rawDesc = descRe.find(body)?.groupValues?.get(1)?.let { cleanXmlText(it) } ?: ""
            val coordStr = coordRe.find(body)?.groupValues?.get(1)?.trim() ?: ""
            val firstTuple = coordStr.split(Regex("\\s+")).firstOrNull { it.contains(',') } ?: ""
            val parts = firstTuple.split(',')
            val lon = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
            val lat = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
            if (lat == null || lon == null || rawName.isBlank()) {
                skipped++
                continue
            }
            makePlace(rawName, lat, lon, descHint = rawDesc)?.let { out.add(it) } ?: skipped++
        }
        return out to skipped
    }

    private fun parseGeoJson(raw: String): Pair<List<NamedPlace>, Int> {
        val out = mutableListOf<NamedPlace>()
        var skipped = 0
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList<NamedPlace>() to 1
        val features = root.optJSONArray("features") ?: return emptyList<NamedPlace>() to 1
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            val props = f.optJSONObject("properties") ?: JSONObject()
            val geom = f.optJSONObject("geometry") ?: continue
            val gType = geom.optString("type")
            val coords = geom.optJSONArray("coordinates") ?: continue
            val pair: Pair<Double, Double>? = when (gType) {
                "Point" -> if (coords.length() >= 2) coords.optDouble(1) to coords.optDouble(0) else null
                "MultiPoint" -> coords.optJSONArray(0)?.takeIf { it.length() >= 2 }?.let { it.optDouble(1) to it.optDouble(0) }
                else -> null
            }
            val rawName = props.optString("name:ar")
                .ifBlank { props.optString("name") }
                .ifBlank { props.optString("title") }
                .ifBlank { props.optString("Name") }
            val hintKind = props.optString("kind").ifBlank { props.optString("category") }
            if (pair == null || rawName.isBlank()) {
                skipped++
                continue
            }
            makePlace(rawName, pair.first, pair.second, hintKind)?.let { out.add(it) } ?: skipped++
        }
        return out to skipped
    }

    private fun parseCsv(raw: String): Pair<List<NamedPlace>, Int> {
        val out = mutableListOf<NamedPlace>()
        var skipped = 0
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return emptyList<NamedPlace>() to 0
        val sep = if (lines.first().count { it == '\t' } > lines.first().count { it == ',' }) '\t' else ','

        var nameIdx = 0
        var latIdx = 1
        var lngIdx = 2
        var kindIdx = 3
        var startRow = 0

        val headerCols = splitCsvLine(lines.first(), sep).map { it.trim().lowercase(Locale.US) }
        val hasHeader = headerCols.any { it in setOf("name", "title", "الاسم", "اسم", "lat", "latitude", "lng", "lon", "longitude") }
        if (hasHeader) {
            startRow = 1
            headerCols.indexOfFirst { it in setOf("name", "title", "name:ar", "الاسم", "اسم") }.takeIf { it >= 0 }?.let { nameIdx = it }
            headerCols.indexOfFirst { it in setOf("lat", "latitude", "y", "خط العرض") }.takeIf { it >= 0 }?.let { latIdx = it }
            headerCols.indexOfFirst { it in setOf("lng", "lon", "longitude", "x", "خط الطول") }.takeIf { it >= 0 }?.let { lngIdx = it }
            headerCols.indexOfFirst { it in setOf("kind", "type", "category", "النوع", "التصنيف") }.takeIf { it >= 0 }?.let { kindIdx = it }
        }

        for (r in startRow until lines.size) {
            val cols = splitCsvLine(lines[r], sep)
            val rawName = cols.getOrNull(nameIdx)?.trim().orEmpty()
            val lat = cols.getOrNull(latIdx)?.trim()?.toDoubleOrNull()
            val lng = cols.getOrNull(lngIdx)?.trim()?.toDoubleOrNull()
            val kindHint = cols.getOrNull(kindIdx)?.trim().orEmpty()
            if (lat == null || lng == null || rawName.isBlank()) {
                skipped++
                continue
            }
            makePlace(rawName, lat, lng, kindHint)?.let { out.add(it) } ?: skipped++
        }
        return out to skipped
    }

    private fun splitCsvLine(line: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == sep && !inQuotes -> {
                    out.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        out.add(sb.toString())
        return out
    }
}
