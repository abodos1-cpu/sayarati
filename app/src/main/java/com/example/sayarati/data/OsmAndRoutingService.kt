package com.example.sayarati.data

import android.content.Context
import android.location.Geocoder
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.Attractions
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Fence
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HolidayVillage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wc
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.IdentifyHit
import com.example.sayarati.model.LaneInfo
import com.example.sayarati.model.MajorPoi
import com.example.sayarati.model.NamedPlace
import com.example.sayarati.model.NavRoute
import com.example.sayarati.model.NavStep
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Pin
import com.example.sayarati.model.Place
import com.example.sayarati.model.RoutePreference
import com.example.sayarati.model.Tower
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

private val fastSearchClient: OkHttpClient by lazy {
    HttpShared.client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()
}

private fun httpGet(url: String): String? = runCatching {
    val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
    HttpShared.client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
}.getOrNull()

private fun httpGetFast(url: String): String? = runCatching {
    val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
    fastSearchClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
}.getOrNull()

private fun httpPostOverpass(query: String, endpoints: List<String> = listOf(
    "https://overpass-api.de/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
)): JSONObject? {
    for (ep in endpoints) {
        val body = FormBody.Builder().add("data", query).build()
        val req = Request.Builder().url(ep).post(body).header("User-Agent", HttpShared.USER_AGENT).build()
        val json = runCatching {
            fastSearchClient.newCall(req).execute().use { r ->
                if (r.isSuccessful) r.body?.string()?.let { JSONObject(it) } else null
            }
        }.getOrNull()
        if (json != null) return json
    }
    return null
}

/**
 * Fires Overpass queries across multiple public mirrors in parallel and returns the FIRST
 * valid JSON response immediately, cancelling slow/rate-limited stragglers.
 */
private suspend fun raceOverpassFast(
    query: String,
    timeoutMs: Long = 6_500L
): JSONObject? = withTimeoutOrNull(timeoutMs) {
    val endpoints = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    )
    coroutineScope {
        val winner = CompletableDeferred<JSONObject?>()
        val remaining = java.util.concurrent.atomic.AtomicInteger(endpoints.size)
        val jobs = endpoints.map { ep ->
            launch(Dispatchers.IO) {
                val body = FormBody.Builder().add("data", query).build()
                val req = Request.Builder().url(ep).post(body).header("User-Agent", HttpShared.USER_AGENT).build()
                val call = fastSearchClient.newCall(req)
                val parsed = runCatching {
                    call.execute().use { r ->
                        if (r.isSuccessful) {
                            r.body?.string()?.takeIf { it.trimStart().startsWith("{") }?.let { JSONObject(it) }
                        } else null
                    }
                }.getOrNull()
                if (parsed != null) {
                    winner.complete(parsed)
                } else if (remaining.decrementAndGet() == 0) {
                    winner.complete(null)
                }
            }
        }
        val res = winner.await()
        jobs.forEach { it.cancel() }
        res
    }
}

/** Fast parallel Geocoding search (Photon + Nominatim + Overpass) + Instant Nearby Map Explorer + OSRM routing */
object GeoAndRouting {
    private data class NearbyCacheEntry(
        val lat: Double,
        val lng: Double,
        val savedAtMs: Long,
        val places: List<Place>
    )

    private val nearbyCache = ConcurrentHashMap<String, NearbyCacheEntry>()
    private const val NEARBY_CACHE_TTL_MS = 120_000L

    private fun translateCuisineAr(raw: String): String {
        if (raw.isBlank()) return ""
        val map = mapOf(
            "coffee_shop" to "قهوة مختصة",
            "coffee" to "قهوة",
            "cafe" to "كوفي",
            "arab" to "مأكولات عربية",
            "arabic" to "مأكولات عربية",
            "middle_eastern" to "شرقي وعربي",
            "saudi" to "أكلات سعودية شعبية",
            "kabsa" to "كبسة وشعبي",
            "burger" to "برجر",
            "shawarma" to "شاورما",
            "pizza" to "بيتزا",
            "italian" to "إيطالي",
            "chicken" to "دجاج وبروستد",
            "seafood" to "مأكولات بحرية",
            "fish" to "أسماك وبحريات",
            "indian" to "هندي",
            "pakistani" to "باكستاني",
            "turkish" to "تركي ومشويات",
            "grill" to "مشويات",
            "kebab" to "مشويات وكباب",
            "lebanese" to "لبناني",
            "yemeni" to "يمني ومندي",
            "egyptian" to "مصري",
            "syrian" to "شامي",
            "asian" to "آسيوي",
            "japanese" to "ياباني وسوشي",
            "sushi" to "سوشي",
            "chinese" to "صيني",
            "american" to "أمريكي",
            "mexican" to "مكسيكي",
            "bakery" to "مخبوزات",
            "pastry" to "معجنات وحلويات",
            "dessert" to "حلويات",
            "ice_cream" to "آيس كريم",
            "juice" to "عصائر طازجة",
            "tea" to "شاي وكرك",
            "breakfast" to "فطور",
            "sandwich" to "ساندويتشات",
            "steak_house" to "ستيك هاوس",
            "fast_food" to "وجبات سريعة",
            "regional" to "أكلات شعبية"
        )
        return raw.split(";", ",")
            .map { it.trim().lowercase(Locale.US) }
            .mapNotNull { token -> map[token] }
            .distinct()
            .take(3)
            .joinToString(" • ")
    }

    private fun extractFeatures(tags: JSONObject, catId: String): List<String> {
        val out = mutableListOf<String>()
        val hours = tags.optString("opening_hours").trim()
        if (hours.equals("24/7", ignoreCase = true)) out.add("مفتوح 24 ساعة")
        if (tags.optString("drive_through").equals("yes", true)) out.add("درايف ثرو 🚗")
        if (tags.optString("outdoor_seating").equals("yes", true)) out.add("جلسات خارجية")
        if (tags.optString("takeaway").equals("yes", true)) out.add("سفري")
        if (tags.optString("delivery").equals("yes", true)) out.add("توصيل")
        val wifi = tags.optString("internet_access").lowercase(Locale.US)
        if (wifi == "wlan" || wifi == "yes" || wifi == "free") out.add("واي فاي")
        if (tags.optString("air_conditioning").equals("yes", true)) out.add("مكيّف")
        if (tags.optString("wheelchair").equals("yes", true)) out.add("مناسب لذوي الإعاقة")
        if (tags.optString("smoking").equals("no", true)) out.add("ممنوع التدخين")
        if (tags.optString("toilets").equals("yes", true)) out.add("دورات مياه")
        if (catId == "fuel") {
            if (tags.optString("fuel:octane_91").equals("yes", true)) out.add("بنزين 91")
            if (tags.optString("fuel:octane_95").equals("yes", true)) out.add("بنزين 95")
            if (tags.optString("fuel:diesel").equals("yes", true)) out.add("ديزل")
            if (tags.optString("shop").isNotEmpty()) out.add("بقالة")
            if (tags.optString("car_wash").equals("yes", true)) out.add("مغسلة")
        }
        val stars = tags.optString("stars").toIntOrNull()
        if (stars != null && stars in 1..7) out.add("$stars نجوم ⭐")
        return out.distinct().take(5)
    }

    /**
     * Computes a transparent popularity & live demand percentage (45..96%) from REAL venue signals:
     * 1. Verified OSM richness & brand/chain/landmark prominence (brand, wikidata, website, hours, cuisine, services)
     * 2. Commercial hub density (how active the surrounding cluster is)
     * 3. Real local Saudi time-of-day demand curve for the venue's category
     */
    private fun computeDemandMetrics(
        tags: JSONObject,
        catId: String,
        clusterCount: Int
    ): Triple<Int, String, String> {
        var score = 52

        // 1. Real venue prominence signals from OSM
        if (tags.optString("brand").isNotBlank() || tags.optString("brand:wikidata").isNotBlank()) score += 12
        if (tags.optString("wikidata").isNotBlank() || tags.optString("wikipedia").isNotBlank()) score += 12
        if (tags.optString("opening_hours").isNotBlank()) score += 5
        if (tags.optString("phone").isNotBlank() || tags.optString("contact:phone").isNotBlank()) score += 4
        if (tags.optString("website").isNotBlank() || tags.optString("contact:instagram").isNotBlank() || tags.optString("contact:website").isNotBlank()) score += 6
        if (tags.optString("cuisine").isNotBlank()) score += 4
        if (tags.optString("drive_through").equals("yes", true)) score += 5
        if (tags.optString("outdoor_seating").equals("yes", true)) score += 4
        if (tags.optString("name:ar").isNotBlank() && tags.optString("name:en").isNotBlank()) score += 3

        // 2. Active district / commercial hub vitality
        score += when {
            clusterCount >= 12 -> 6
            clusterCount >= 6 -> 4
            clusterCount >= 3 -> 2
            else -> 0
        }

        // 3. Real local time-of-day activity curve
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val (timeBoost, peakNote) = when (catId) {
            "cafe" -> when (hour) {
                in 16..23 -> 10 to "وقت ذروة الكوفيهات الآن"
                in 7..10 -> 8 to "نشاط صباحي مرتفع للقهوة"
                in 11..15 -> 2 to "إقبال متوسط الآن"
                else -> -6 to "وقت هادئ حالياً"
            }
            "restaurant" -> when (hour) {
                in 20..23 -> 11 to "ذروة العشاء الآن"
                in 13..15 -> 9 to "ذروة الغداء الآن"
                in 7..10 -> 5 to "نشاط وجبة الفطور"
                else -> 0 to "ازدحام خفيف ومناسب"
            }
            "mall" -> when (hour) {
                in 17..22 -> 10 to "ذروة التسوق المسائية"
                in 13..16 -> 4 to "إقبال متوسط الآن"
                else -> -8 to "وقت هادئ"
            }
            "fuel" -> when (hour) {
                in 7..9, in 16..21 -> 6 to "حركة نشطة على المحطة"
                else -> 2 to "خدمة سريعة وبدون زحمة"
            }
            "mosque" -> when (hour) {
                4, 5, 12, 15, 17, 18, 19 -> 8 to "قريب من وقت الصلاة"
                else -> 2 to "هادئ ومتاح"
            }
            "landmark" -> when (hour) {
                in 16..22 -> 9 to "وقت مناسب ومزدحم للزيارة"
                else -> 3 to "وقت مريح للزيارة"
            }
            else -> when (hour) {
                in 16..22 -> 6 to "نشاط مسائي جيد"
                in 9..15 -> 4 to "نشاط نهاري جيد"
                else -> -2 to "وقت هادئ"
            }
        }
        score = (score + timeBoost).coerceIn(42, 96)

        val label = when {
            score >= 82 -> "إقبال مرتفع جداً"
            score >= 70 -> "إقبال قوي ومفضّل"
            score >= 58 -> "إقبال جيد"
            else -> "هادئ ومريح"
        }
        return Triple(score, label, peakNote)
    }

    private fun inferCategoryFromTags(tags: JSONObject): Triple<String, String, String> {
        val amenity = tags.optString("amenity").lowercase(Locale.US)
        val shop = tags.optString("shop").lowercase(Locale.US)
        val tourism = tags.optString("tourism").lowercase(Locale.US)
        return when {
            amenity == "cafe" -> Triple("cafe", "كوفي", "☕")
            amenity == "restaurant" || amenity == "fast_food" -> Triple("restaurant", "مطعم", "🍽️")
            amenity == "fuel" -> Triple("fuel", "محطة بنزين", "⛽")
            amenity == "pharmacy" -> Triple("pharmacy", "صيدلية", "💊")
            amenity == "place_of_worship" -> Triple("mosque", "مسجد", "🕌")
            amenity == "hospital" || amenity == "clinic" -> Triple("hospital", "مستشفى / عيادة", "🏥")
            amenity == "atm" || amenity == "bank" -> Triple("atm", "صراف / بنك", "🏧")
            shop == "mall" -> Triple("mall", "مول", "🛍️")
            shop == "supermarket" || shop == "convenience" -> Triple("market", "سوبرماركت", "🛒")
            tourism == "hotel" || tourism == "motel" || tourism == "guest_house" -> Triple("hotel", "فندق", "🏨")
            tourism == "attraction" || tourism == "viewpoint" || tourism == "museum" -> Triple("landmark", "معلم", "🏛️")
            else -> Triple("", "", "📍")
        }
    }

    private fun buildRichPlace(
        name: String,
        lat: Double,
        lng: Double,
        originLat: Double?,
        originLng: Double?,
        tags: JSONObject,
        fallbackCat: NearbyCat? = null,
        osmId: String = "",
        clusterCount: Int = 1,
        fallbackSub: String = ""
    ): Place {
        val (inferredId, inferredLabel, inferredIcon) = inferCategoryFromTags(tags)
        val catId = fallbackCat?.id ?: inferredId
        val catLabel = fallbackCat?.label ?: inferredLabel
        val icon = fallbackCat?.icon ?: inferredIcon
        val brand = tags.optString("brand:ar").ifBlank { tags.optString("brand") }
        val cuisine = translateCuisineAr(tags.optString("cuisine"))
        val openingHours = tags.optString("opening_hours").trim()
        val phone = tags.optString("phone").ifBlank { tags.optString("contact:phone") }.trim()
        val website = tags.optString("website")
            .ifBlank { tags.optString("contact:website") }
            .ifBlank { tags.optString("contact:instagram") }
            .trim()
        val addrParts = listOf(
            tags.optString("addr:street"),
            tags.optString("addr:suburb").ifBlank { tags.optString("addr:district") },
            tags.optString("addr:city")
        ).filter { it.isNotBlank() }
        val address = addrParts.joinToString("، ").ifBlank { fallbackSub }
        val features = extractFeatures(tags, catId)
        val (popPct, popLabel, peakStatus) = computeDemandMetrics(tags, catId, clusterCount)
        val sub = buildList {
            if (cuisine.isNotBlank()) add(cuisine)
            else if (catLabel.isNotBlank() && !name.contains(catLabel)) add(catLabel)
            if (address.isNotBlank()) add(address)
        }.joinToString(" • ")
        val dist = if (originLat != null && originLng != null) GeoMath.meters(originLat, originLng, lat, lng) else null

        return Place(
            name = name,
            sub = sub,
            lat = lat,
            lng = lng,
            dist = dist,
            icon = icon,
            categoryId = catId,
            categoryLabel = catLabel,
            brand = brand,
            cuisine = cuisine,
            openingHours = openingHours,
            phone = phone,
            website = website,
            address = address,
            features = features,
            popularityPct = popPct,
            popularityLabel = popLabel,
            peakStatus = peakStatus,
            osmId = osmId
        )
    }

    private const val SEARCH_CACHE_MAX_ENTRIES = 80
    private const val SEARCH_CACHE_TTL_MS = 15L * 60_000L

    private data class SearchCacheEntry(
        val tsMs: Long,
        val results: List<Place>
    )

    private val searchCacheLock = Any()
    private val searchLruCache = object : LinkedHashMap<String, SearchCacheEntry>(SEARCH_CACHE_MAX_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SearchCacheEntry>?): Boolean =
            size > SEARCH_CACHE_MAX_ENTRIES
    }

    internal fun buildSearchCacheKey(query: String, lat: Double?, lng: Double?): String {
        val normQ = SaudiSearchSynonyms.normalizeArabic(query.trim())
        // ~500m spatial bucket so small GPS drift hits cache and preserves daily TomTom quota
        val latBucket = lat?.let { kotlin.math.round(it * 200.0).toInt() } ?: Int.MIN_VALUE
        val lngBucket = lng?.let { kotlin.math.round(it * 200.0).toInt() } ?: Int.MIN_VALUE
        return "$normQ|$latBucket|$lngBucket"
    }

    internal fun getCachedSearch(key: String, nowMs: Long = System.currentTimeMillis()): List<Place>? =
        synchronized(searchCacheLock) {
            val entry = searchLruCache[key] ?: return null
            if (nowMs - entry.tsMs > SEARCH_CACHE_TTL_MS) {
                searchLruCache.remove(key)
                return null
            }
            entry.results
        }

    internal fun putCachedSearch(key: String, results: List<Place>, nowMs: Long = System.currentTimeMillis()) {
        if (results.isEmpty()) return
        synchronized(searchCacheLock) {
            searchLruCache[key] = SearchCacheEntry(nowMs, results)
        }
    }

    internal fun clearSearchCacheForTest() {
        synchronized(searchCacheLock) {
            searchLruCache.clear()
        }
    }

    suspend fun search(q: String, lat: Double? = null, lng: Double? = null): List<Place> = withContext(Dispatchers.IO) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val cacheKey = buildSearchCacheKey(trimmed, lat, lng)
        getCachedSearch(cacheKey)?.let { cached ->
            return@withContext cached
        }

        val queries = linkedSetOf(trimmed)
        val stripped = trimmed.replaceFirst(Regex("^\\s*(حي|حى|مدينة|شارع|اقرب|أقرب|وين|أين|اين|ابغى|أبغى|ابي|أبي)\\s+"), "").trim()
        if (stripped != trimmed && stripped.isNotEmpty()) queries.add(stripped)

        // Check if query matches our Saudi dialect synonym dictionary (e.g. "بقالة", "تموينات", "صيدلية", "بنشر", "غيار زيت", "بوفيه", "مستوصف")
        val synonymMatch = SaudiSearchSynonyms.match(trimmed)
        val tomTomQuery = stripped.ifBlank { trimmed }

        // Run in parallel:
        // 1) TomTom Fuzzy Search API v2 (priority for Saudi cities, groceries, pharmacies, fuel, restaurants, cafes, workshops, tire shops, streets)
        // 2) Local Saudi Desert Gazetteer + imported GPX/KML desert packs (instant offline hits for rawdat/sha'ib/nafud/dahl/wells)
        // 3) Saudi dialect synonym nearby search + Google Places (if configured)
        // 4) Photon + Nominatim + MapTiler + Progressive Overpass (fallback)
        val (remotePlaces, localDesert) = coroutineScope {
            val remoteTasks = mutableListOf<kotlinx.coroutines.Deferred<List<Place>>>()

            if (Keys.isSet(Keys.tomTom)) {
                remoteTasks.add(async {
                    withTimeoutOrNull(4_800L) {
                        runCatching { searchTomTom(tomTomQuery, lat, lng) }.getOrDefault(emptyList())
                    }.orEmpty()
                })
            }

            if (synonymMatch != null && lat != null && lng != null) {
                remoteTasks.add(async {
                    withTimeoutOrNull(4_800L) {
                        runCatching { findNearby(synonymMatch.cat, lat, lng) }.getOrDefault(emptyList())
                    }.orEmpty()
                })
            }

            if (GooglePlacesClient.isAvailable()) {
                remoteTasks.add(async {
                    withTimeoutOrNull(4_800L) {
                        runCatching { GooglePlacesClient.searchText(tomTomQuery, lat, lng, radiusMeters = 20_000.0) }
                            .getOrDefault(emptyList())
                    }.orEmpty()
                })
            }

            for (term in queries) {
                remoteTasks.add(async { withTimeoutOrNull(4_500L) { runCatching { searchPhoton(term, lat, lng) }.getOrDefault(emptyList()) }.orEmpty() })
                remoteTasks.add(async { withTimeoutOrNull(4_500L) { runCatching { searchNominatim(term, lat, lng) }.getOrDefault(emptyList()) }.orEmpty() })
                if (Keys.isSet(Keys.mapTiler)) {
                    remoteTasks.add(async { withTimeoutOrNull(4_500L) { runCatching { searchMapTiler(term, lat, lng) }.getOrDefault(emptyList()) }.orEmpty() })
                }
            }

            if (lat != null && lng != null && tomTomQuery.length >= 2) {
                remoteTasks.add(async { searchOverpassByNameProgressive(tomTomQuery, lat, lng) })
            }

            val desertTask = async {
                val primaryHits = OsmNamesRepo.searchByName(trimmed, originLat = lat, originLng = lng)
                val extraHits = if (stripped != trimmed && stripped.length >= 2) {
                    OsmNamesRepo.searchByName(stripped, originLat = lat, originLng = lng)
                } else emptyList()
                (primaryHits + extraHits)
                    .distinctBy { "${it.name}|${"%.4f".format(Locale.US, it.lat)}|${"%.4f".format(Locale.US, it.lng)}" }
                    .map { n ->
                        Place(
                            name = n.name,
                            sub = OsmNamesRepo.kindLabelAr(n.kind),
                            lat = n.lat,
                            lng = n.lng,
                            dist = if (lat != null && lng != null) GeoMath.meters(lat, lng, n.lat, n.lng) else null,
                            icon = when (n.kind) {
                                "jabal", "laba" -> "⛰️"
                                "dahl" -> "🕳️"
                                "wadi", "sabkha" -> "🏜️"
                                "fayad", "rawda" -> "🌿"
                                "reserve" -> "🌳"
                                "water" -> "💧"
                                "hijra" -> "🏘️"
                                "ta3s", "nafud" -> "🐪"
                                else -> "🧭"
                            },
                            categoryId = "landmark",
                            categoryLabel = OsmNamesRepo.kindLabelAr(n.kind),
                            popularityPct = 74,
                            popularityLabel = "معلم بري معروف",
                            peakStatus = "مناسب للرحلات والكشتات"
                        )
                    }
            }

            remoteTasks.awaitAll().flatten() to desertTask.await()
        }

        val merged = deduplicateAndSortClosestFirst(remotePlaces + localDesert, lat, lng, limit = 28)
        if (merged.isNotEmpty()) {
            putCachedSearch(cacheKey, merged)
        }
        merged
    }

    /**
     * TomTom Fuzzy Search API v2 tuned for Saudi Arabia (`countrySet=SA`, `language=ar`).
     * Searches within 50 km around user first; if fewer than 3 hits return, widens to kingdom-wide automatically.
     */
    private fun searchTomTom(q: String, lat: Double?, lng: Double?): List<Place> {
        val key = Keys.tomTom
        if (!Keys.isSet(key) || q.isBlank()) return emptyList()
        val base = "https://api.tomtom.com/search/2/search/${enc(q)}.json" +
            "?key=${enc(key)}&language=ar&countrySet=SA&limit=15&typeahead=true&idxSet=POI,Str,Geo,PAD"
        val nearResults = if (lat != null && lng != null) {
            val rawNear = httpGetFast("$base&lat=$lat&lon=$lng&radius=50000")
            if (rawNear != null) parseTomTomSearchResponse(rawNear, lat, lng) else emptyList()
        } else {
            emptyList()
        }
        if (lat != null && lng != null && nearResults.size >= 3) {
            return nearResults
        }
        val wideUrl = if (lat != null && lng != null) "$base&lat=$lat&lon=$lng" else base
        val rawWide = httpGetFast(wideUrl) ?: return nearResults
        val wideResults = parseTomTomSearchResponse(rawWide, lat, lng)
        return if (nearResults.isEmpty()) wideResults else (nearResults + wideResults)
    }

    internal fun parseTomTomSearchResponse(raw: String, originLat: Double?, originLng: Double?): List<Place> {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val results = root.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<Place>()
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val pos = item.optJSONObject("position") ?: continue
            val la = pos.optDouble("lat", Double.NaN)
            val lo = pos.optDouble("lon", Double.NaN)
            if (!la.isFinite() || !lo.isFinite()) continue

            val poi = item.optJSONObject("poi")
            val addr = item.optJSONObject("address")
            val freeform = addr?.optString("freeformAddress").orEmpty().trim()
            val poiName = poi?.optString("name").orEmpty().trim()
            val name = poiName.ifBlank {
                freeform.ifBlank {
                    listOf(
                        addr?.optString("streetName").orEmpty().trim(),
                        addr?.optString("municipalitySubdivision").orEmpty().trim(),
                        addr?.optString("municipality").orEmpty().trim()
                    ).filter { it.isNotBlank() }.joinToString("، ")
                }
            }
            if (name.isBlank()) continue

            val rawCats = mutableListOf<String>()
            val catsArr = poi?.optJSONArray("categories")
            if (catsArr != null) {
                for (cIdx in 0 until catsArr.length()) {
                    catsArr.optString(cIdx).trim().takeIf { it.isNotBlank() }?.let(rawCats::add)
                }
            }
            val resultType = item.optString("type").trim()
            val (catId, catLabel, icon) = mapTomTomCategory(rawCats, resultType)

            val subParts = mutableListOf<String>()
            if (catLabel.isNotBlank() && !name.contains(catLabel, ignoreCase = true)) {
                subParts.add(catLabel)
            }
            if (freeform.isNotBlank() && freeform != name) {
                subParts.add(freeform)
            }
            val sub = subParts.joinToString(" • ").ifBlank {
                listOf(
                    addr?.optString("municipalitySubdivision").orEmpty().trim(),
                    addr?.optString("municipality").orEmpty().trim(),
                    addr?.optString("countrySubdivision").orEmpty().trim()
                ).filter { it.isNotBlank() && it != name }.joinToString("، ")
            }

            val dist = if (originLat != null && originLng != null) {
                GeoMath.meters(originLat, originLng, la, lo)
            } else {
                item.optDouble("dist", Double.NaN).takeIf { it.isFinite() }
            }

            val phone = poi?.optString("phone").orEmpty().trim()
            val website = poi?.optString("url").orEmpty().trim()
            val itemId = item.optString("id").trim()

            out.add(
                Place(
                    name = name,
                    sub = sub,
                    lat = la,
                    lng = lo,
                    dist = dist,
                    icon = icon,
                    categoryId = catId,
                    categoryLabel = catLabel,
                    phone = phone,
                    website = website,
                    address = freeform.ifBlank { sub },
                    popularityPct = if (poi != null) 78 else 65,
                    popularityLabel = if (poi != null) "بيانات TomTom الموثّقة" else "موقع وعنوان TomTom",
                    peakStatus = if (catLabel.isNotBlank()) catLabel else "متاح الآن",
                    osmId = if (itemId.isNotBlank()) "tomtom/$itemId" else "tomtom/$i"
                )
            )
        }
        return out
    }

    private fun mapTomTomCategory(categories: List<String>, resultType: String): Triple<String, String, String> {
        val joined = categories.joinToString(" ").lowercase(Locale.ROOT)
        return when {
            "petrol" in joined || "gas" in joined || "fuel" in joined || "بنزين" in joined || "وقود" in joined ->
                Triple("fuel", "محطة وقود", "⛽")
            "pharmacy" in joined || "drug" in joined || "صيدل" in joined ->
                Triple("pharmacy", "صيدلية", "💊")
            "supermarket" in joined || "grocery" in joined || "convenience" in joined || "market" in joined || "بقال" in joined || "تموين" in joined ->
                Triple("market", "تموينات / بقالة", "🛒")
            "coffee" in joined || "cafe" in joined || "café" in joined || "قهو" in joined || "مقهى" in joined ->
                Triple("cafe", "كوفي / مقهى", "☕")
            "restaurant" in joined || "fast food" in joined || "food" in joined || "مطعم" in joined ->
                Triple("restaurant", "مطعم", "🍽️")
            "repair" in joined || "tire" in joined || "tyre" in joined || "garage" in joined || "auto" in joined || "mechanic" in joined || "ورش" in joined || "بنشر" in joined ->
                Triple("car_repair", "ورشة / بنشر", "🔧")
            "hospital" in joined || "clinic" in joined || "medical" in joined || "doctor" in joined || "مستشف" in joined || "عياد" in joined ->
                Triple("hospital", "مستشفى / عيادة", "🏥")
            "mosque" in joined || "place of worship" in joined || "مسجد" in joined || "جامع" in joined ->
                Triple("mosque", "مسجد", "🕌")
            "hotel" in joined || "motel" in joined || "resort" in joined || "فندق" in joined ->
                Triple("hotel", "فندق / شقق", "🏨")
            "bank" in joined || "atm" in joined || "بنك" in joined || "صراف" in joined ->
                Triple("bank", "بنك / صراف", "🏧")
            "park" in joined || "garden" in joined || "حديق" in joined || "منتزه" in joined ->
                Triple("park", "منتزه / حديقة", "🌳")
            resultType.equals("Street", ignoreCase = true) || resultType.equals("Cross Street", ignoreCase = true) ->
                Triple("street", "شارع / طريق", "🛣️")
            resultType.equals("Geography", ignoreCase = true) ->
                Triple("place", "حي / منطقة", "🏙️")
            categories.isNotEmpty() ->
                Triple("poi", categories.first(), "📍")
            else ->
                Triple("place", "موقع", "📍")
        }
    }

    private fun placePriorityScore(p: Place): Int {
        var score = 0
        if (p.osmId.startsWith("tomtom/")) score += 40
        if (p.osmId.startsWith("gplaces/")) score += 35
        if (p.address.isNotBlank()) score += 10
        if (p.categoryLabel.isNotBlank()) score += 8
        if (p.phone.isNotBlank()) score += 5
        if (p.categoryId == "landmark") score += 12
        return score
    }

    /** Deduplicates places within 80 meters (keeping richest TomTom/Google/local metadata) and strictly sorts closest-first by real meters. */
    internal fun deduplicateAndSortClosestFirst(
        raw: List<Place>,
        originLat: Double?,
        originLng: Double?,
        limit: Int = 28
    ): List<Place> {
        val enriched = raw.map { p ->
            val d = if (originLat != null && originLng != null) {
                GeoMath.meters(originLat, originLng, p.lat, p.lng)
            } else p.dist
            if (d != p.dist) p.copy(dist = d) else p
        }
        val sorted = if (originLat != null && originLng != null) {
            enriched.sortedWith(
                compareBy<Place> { it.dist ?: Double.POSITIVE_INFINITY }
                    .thenByDescending { placePriorityScore(it) }
            )
        } else {
            enriched.sortedByDescending { placePriorityScore(it) }
        }

        val out = mutableListOf<Place>()
        for (candidate in sorted) {
            val normCand = SaudiSearchSynonyms.normalizeArabic(candidate.name)
            val dupIndex = out.indexOfFirst { existing ->
                val distApart = GeoMath.meters(existing.lat, existing.lng, candidate.lat, candidate.lng)
                if (distApart >= 80.0) return@indexOfFirst false
                val normExist = SaudiSearchSynonyms.normalizeArabic(existing.name)
                val similarName = normExist == normCand ||
                    (normExist.length >= 3 && normCand.contains(normExist)) ||
                    (normCand.length >= 3 && normExist.contains(normCand))
                val sameCat = existing.categoryId.isNotBlank() && existing.categoryId == candidate.categoryId
                similarName || sameCat || distApart < 25.0
            }
            if (dupIndex == -1) {
                out.add(candidate)
                if (out.size >= limit) break
            } else {
                // Upgrade existing duplicate if candidate has noticeably richer metadata (e.g., TomTom over bare OSM)
                val existing = out[dupIndex]
                if (placePriorityScore(candidate) > placePriorityScore(existing) + 10) {
                    val keepDist = minOf(
                        existing.dist ?: Double.POSITIVE_INFINITY,
                        candidate.dist ?: Double.POSITIVE_INFINITY
                    ).takeIf { it.isFinite() }
                    out[dupIndex] = candidate.copy(dist = keepDist)
                }
            }
        }
        return if (originLat != null && originLng != null) {
            out.sortedBy { it.dist ?: Double.POSITIVE_INFINITY }
        } else out
    }

    internal suspend fun queryOverpassFastPublic(query: String, timeoutMs: Long = 5_500L): JSONObject? =
        raceOverpassFast(query, timeoutMs = timeoutMs)

    /** Progressive circular name search around user: 3 km -> 10 km -> 30 km (stops as soon as enough close hits are found). */
    private suspend fun searchOverpassByNameProgressive(term: String, lat: Double, lng: Double): List<Place> {
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            return emptyList()
        }
        // Strict allowlist sanitization prevents Overpass QL regex injection & backtracking DoS
        val safe = term
            .replace(Regex("[^\\p{L}\\p{N}\\s\\-]"), "")
            .trim()
            .take(48)
        if (safe.length < 2) return emptyList()

        val collected = mutableListOf<Place>()
        val radii = listOf(3_000, 10_000, 30_000)
        for (radius in radii) {
            val q = "[out:json][timeout:6];nwr(around:$radius,$lat,$lng)[\"name\"~\"$safe\",i];out center tags 24;"
            val json = raceOverpassFast(q, timeoutMs = 3_800L) ?: continue
            val els = json.optJSONArray("elements") ?: continue
            for (i in 0 until els.length()) {
                val m = els.optJSONObject(i) ?: continue
                val tags = m.optJSONObject("tags") ?: continue
                val la: Double
                val lo: Double
                if (m.has("lat")) {
                    la = m.getDouble("lat"); lo = m.getDouble("lon")
                } else {
                    val ctr = m.optJSONObject("center") ?: continue
                    la = ctr.getDouble("lat"); lo = ctr.getDouble("lon")
                }
                val name = tags.optString("name:ar").ifEmpty { tags.optString("name") }
                if (name.isBlank()) continue
                val osmKey = "${m.optString("type")}/${m.optLong("id")}"
                collected.add(buildRichPlace(name, la, lo, lat, lng, tags, osmId = osmKey, clusterCount = els.length()))
            }
            if (collected.size >= 6) break
        }
        return collected
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun searchPhoton(q: String, lat: Double?, lng: Double?): List<Place> {
        val ll = if (lat != null && lng != null) "&lat=$lat&lon=$lng" else ""
        val txt = httpGetFast("https://photon.komoot.io/api/?q=${enc(q)}&limit=14&bbox=34.4,16.2,55.8,32.3$ll") ?: return emptyList()
        val feats = JSONObject(txt).optJSONArray("features") ?: return emptyList()
        val out = mutableListOf<Place>()
        for (i in 0 until feats.length()) {
            val f = feats.getJSONObject(i)
            val p = f.optJSONObject("properties") ?: continue
            val c = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (c.length() < 2) continue
            val name = p.optString("name").ifEmpty { p.optString("street") }
            if (name.isEmpty()) continue
            val sub = listOf("street", "district", "city", "state")
                .map { p.optString(it) }
                .filter { it.isNotEmpty() && it != name }
                .joinToString("، ")
            val syntheticTags = JSONObject().apply {
                val osmKey = p.optString("osm_key")
                val osmVal = p.optString("osm_value")
                if (osmKey.isNotBlank() && osmVal.isNotBlank()) put(osmKey, osmVal)
            }
            val osmId = "${p.optString("osm_type")}/${p.optLong("osm_id")}"
            out.add(buildRichPlace(name, c.getDouble(1), c.getDouble(0), lat, lng, syntheticTags, osmId = osmId, fallbackSub = sub))
        }
        return out
    }

    private fun searchNominatim(q: String, lat: Double? = null, lng: Double? = null): List<Place> {
        val viewbox = if (lat != null && lng != null) {
            val d = 0.25
            "&viewbox=${lng - d},${lat + d},${lng + d},${lat - d}"
        } else ""
        val txt = httpGetFast(
            "https://nominatim.openstreetmap.org/search?q=${enc(q)}&format=jsonv2&accept-language=ar&countrycodes=sa&addressdetails=1&extratags=1&limit=12$viewbox"
        ) ?: return emptyList()
        val arr = JSONArray(txt)
        val out = mutableListOf<Place>()
        for (i in 0 until arr.length()) {
            val m = arr.getJSONObject(i)
            val a = m.optJSONObject("address") ?: JSONObject()
            val extra = m.optJSONObject("extratags") ?: JSONObject()
            val cls = m.optString("class")
            val typ = m.optString("type")
            if (cls.isNotBlank() && typ.isNotBlank() && !extra.has(cls)) {
                extra.put(cls, typ)
            }
            val name = m.optString("name").ifEmpty { m.optString("display_name").substringBefore("،") }
            if (name.isEmpty()) continue
            val sub = listOf(
                a.optString("suburb").ifEmpty { a.optString("neighbourhood") },
                a.optString("city").ifEmpty { a.optString("town").ifEmpty { a.optString("village") } },
                a.optString("state")
            ).filter { it.isNotEmpty() && it != name }.joinToString("، ")
            val la = m.optString("lat").toDoubleOrNull() ?: continue
            val lo = m.optString("lon").toDoubleOrNull() ?: continue
            val osmId = "${m.optString("osm_type")}/${m.optLong("osm_id")}"
            out.add(buildRichPlace(name, la, lo, lat, lng, extra, osmId = osmId, fallbackSub = sub))
        }
        return out
    }

    private fun searchMapTiler(q: String, lat: Double?, lng: Double?): List<Place> {
        val prox = if (lat != null && lng != null) "&proximity=$lng,$lat" else ""
        val txt = httpGetFast("https://api.maptiler.com/geocoding/${enc(q)}.json?key=${Keys.mapTiler}&language=ar&country=sa&limit=8$prox")
            ?: return emptyList()
        val feats = JSONObject(txt).optJSONArray("features") ?: return emptyList()
        val out = mutableListOf<Place>()
        for (i in 0 until feats.length()) {
            val f = feats.getJSONObject(i)
            val c = f.optJSONArray("center") ?: f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (c.length() < 2) continue
            val name = f.optString("text")
            if (name.isEmpty()) continue
            val pn = f.optString("place_name")
            val sub = if (pn.startsWith(name)) pn.removePrefix(name).replaceFirst(Regex("^[,،\\s]+"), "") else pn
            val dist = if (lat != null && lng != null) GeoMath.meters(lat, lng, c.getDouble(1), c.getDouble(0)) else null
            out.add(Place(name, sub, c.getDouble(1), c.getDouble(0), dist = dist))
        }
        return out
    }

    /**
     * Ultra-fast nearby category search with:
     * - 2-minute spatial cache (0ms repeat taps)
     * - Parallel Overpass mirror racing (returns first winner in ~0.5–1.5s)
     * - Automatic Photon + Nominatim fallback if all Overpass mirrors are busy (no false "no internet" errors!)
     * - Rich OSM venue tags + live popularity & demand index
     */
    suspend fun findNearby(cat: NearbyCat, lat: Double, lng: Double): List<Place> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = nearbyCache[cat.id]
        if (cached != null && now - cached.savedAtMs < NEARBY_CACHE_TTL_MS &&
            GeoMath.meters(lat, lng, cached.lat, cached.lng) < 300.0
        ) {
            return@withContext cached.places.map { it.copy(dist = GeoMath.meters(lat, lng, it.lat, it.lng)) }
                .sortedBy { it.dist }
        }

        // Optional Google Places API (New) with rankPreference = DISTANCE (3 km -> 10 km -> 30 km)
        val googleResults = mutableListOf<Place>()
        if (GooglePlacesClient.isAvailable()) {
            for (r in listOf(3_000.0, 10_000.0, 30_000.0)) {
                val gp = runCatching { GooglePlacesClient.searchNearby(cat, lat, lng, radiusMeters = r, maxResults = 20) }
                    .getOrDefault(emptyList())
                if (gp.isNotEmpty()) {
                    googleResults.addAll(gp)
                    if (googleResults.size >= 8) break
                }
            }
            if (googleResults.size >= 6) {
                val merged = deduplicateAndSortClosestFirst(googleResults, lat, lng, limit = 24)
                nearbyCache[cat.id] = NearbyCacheEntry(lat, lng, now, merged)
                return@withContext merged
            }
        }

        // Progressive circular radii: 3 km -> 10 km -> 30 km (then Kingdom-wide Photon/Nominatim fallback if empty!)
        val radii = listOf(3_000, 10_000, 30_000)
        var overpassSucceeded = googleResults.isNotEmpty()
        val overpassOut = mutableListOf<Place>()
        for (radius in radii) {
            val q = "[out:json][timeout:8];nwr(around:$radius,$lat,$lng)${cat.filter};out center tags 65;"
            val json = raceOverpassFast(q, timeoutMs = 5_800L)
            if (json != null) {
                overpassSucceeded = true
                val els = json.optJSONArray("elements") ?: continue
                val totalCount = els.length()
                for (i in 0 until totalCount) {
                    val m = els.optJSONObject(i) ?: continue
                    val tags = m.optJSONObject("tags") ?: JSONObject()
                    val la: Double
                    val lo: Double
                    if (m.has("lat")) {
                        la = m.getDouble("lat")
                        lo = m.getDouble("lon")
                    } else {
                        val ctr = m.optJSONObject("center") ?: continue
                        la = ctr.getDouble("lat")
                        lo = ctr.getDouble("lon")
                    }
                    val name = tags.optString("name:ar")
                        .ifEmpty { tags.optString("name") }
                        .ifEmpty { tags.optString("brand:ar") }
                        .ifEmpty { tags.optString("brand") }
                        .ifEmpty { cat.label }
                    val osmKey = "${m.optString("type")}/${m.optLong("id")}"
                    overpassOut.add(
                        buildRichPlace(
                            name = name,
                            lat = la,
                            lng = lo,
                            originLat = lat,
                            originLng = lng,
                            tags = tags,
                            fallbackCat = cat,
                            osmId = osmKey,
                            clusterCount = totalCount
                        )
                    )
                }
                if (overpassOut.size >= 5) break
            }
        }

        val combinedNear = deduplicateAndSortClosestFirst(googleResults + overpassOut, lat, lng, limit = 24)
        if (combinedNear.isNotEmpty()) {
            nearbyCache[cat.id] = NearbyCacheEntry(lat, lng, now, combinedNear)
            return@withContext combinedNear
        }

        // Seamless Kingdom-wide fallback via Photon + Nominatim when local 30 km ring has no results or Overpass is busy
        val fallbackTerms = SaudiSearchSynonyms.fallbackTermsForCategory(cat.id, cat.label)
        val fb = coroutineScope {
            fallbackTerms.flatMap { term ->
                listOf(
                    async { withTimeoutOrNull(4_500L) { runCatching { searchPhoton(term, lat, lng) }.getOrDefault(emptyList()) }.orEmpty() },
                    async { withTimeoutOrNull(4_500L) { runCatching { searchNominatim(term, lat, lng) }.getOrDefault(emptyList()) }.orEmpty() }
                )
            }.awaitAll().flatten()
        }.map { p ->
            p.copy(
                icon = cat.icon,
                categoryId = cat.id,
                categoryLabel = cat.label,
                dist = GeoMath.meters(lat, lng, p.lat, p.lng)
            )
        }
        val mergedFb = deduplicateAndSortClosestFirst(fb, lat, lng, limit = 20)
        if (mergedFb.isNotEmpty()) {
            nearbyCache[cat.id] = NearbyCacheEntry(lat, lng, now, mergedFb)
            return@withContext mergedFb
        }
        if (!overpassSucceeded) {
            throw RuntimeException("search_network_busy")
        }
        emptyList()
    }

    /**
     * Searches strictly ALONG the remaining active navigation route ("على طريقي"):
     * - Samples 5 evenly spaced points ahead of the driver (up to 35 km ahead)
     * - Runs one ultra-fast parallel Overpass union query + Photon fallback
     * - Keeps only venues within 950m perpendicular distance of the route ahead
     * - Computes realistic extra detour meters and extra minutes ("يزيد +2 د على رحلتك")
     */
    suspend fun findAlongRoute(
        cat: NearbyCat,
        routePts: List<Pair<Double, Double>>,
        originLat: Double,
        originLng: Double
    ): List<Place> = withContext(Dispatchers.IO) {
        if (routePts.size < 2) return@withContext findNearby(cat, originLat, originLng)

        // Find closest vertex on route to user so we only search AHEAD
        var startIdx = 0
        var bestD = Double.POSITIVE_INFINITY
        for (i in routePts.indices) {
            val d = GeoMath.meters(originLat, originLng, routePts[i].first, routePts[i].second)
            if (d < bestD) {
                bestD = d
                startIdx = i
            }
        }
        val ahead = routePts.subList(startIdx, routePts.size)
        if (ahead.size < 2) return@withContext findNearby(cat, originLat, originLng)

        // Build cumulative distance along remaining route up to 35km ahead
        val cum = DoubleArray(ahead.size)
        var totalAheadM = 0.0
        for (i in 1 until ahead.size) {
            totalAheadM += GeoMath.meters(ahead[i - 1].first, ahead[i - 1].second, ahead[i].first, ahead[i].second)
            cum[i] = totalAheadM
        }
        val spanM = totalAheadM.coerceIn(1_200.0, 35_000.0)
        val sampleCount = when {
            spanM >= 15_000.0 -> 5
            spanM >= 5_000.0 -> 4
            else -> 3
        }
        val samplePts = mutableListOf<Pair<Double, Double>>()
        for (s in 1..sampleCount) {
            val targetDist = spanM * (s.toDouble() / (sampleCount + 0.35))
            var idx = ahead.lastIndex
            for (i in 1 until cum.size) {
                if (cum[i] >= targetDist) {
                    idx = i
                    break
                }
            }
            samplePts.add(ahead[idx])
        }
        val radiusM = (spanM / (sampleCount * 1.4)).roundToInt().coerceIn(1200, 3500)
        val unionClause = samplePts.joinToString("") { (la, lo) ->
            "nwr(around:$radiusM,$la,$lo)${cat.filter};"
        }
        val q = "[out:json][timeout:7];($unionClause);out center tags 70;"
        val json = raceOverpassFast(q, timeoutMs = 5_500L)

        // Pre-downsample route polyline (~every 150m) for super-fast perpendicular distance checks
        val sampledPoly = mutableListOf(ahead.first())
        var accM = 0.0
        for (i in 1 until ahead.size) {
            accM += GeoMath.meters(ahead[i - 1].first, ahead[i - 1].second, ahead[i].first, ahead[i].second)
            if (accM >= 140.0 || i == ahead.lastIndex) {
                sampledPoly.add(ahead[i])
                accM = 0.0
            }
            if (cum[i] > spanM + 1000.0) break
        }

        fun routeOffsetAndProgress(pLat: Double, pLng: Double): Pair<Double, Double> {
            var minOff = Double.POSITIVE_INFINITY
            var bestAlongM = 0.0
            var runningM = 0.0
            for (k in 0 until sampledPoly.size - 1) {
                val a = sampledPoly[k]
                val b = sampledPoly[k + 1]
                val segLen = GeoMath.meters(a.first, a.second, b.first, b.second)
                val d = GeoMath.segDist(pLat, pLng, a, b)
                if (d < minOff) {
                    minOff = d
                    bestAlongM = runningM + segLen * 0.5
                }
                runningM += segLen
            }
            return minOff to bestAlongM
        }

        val out = mutableListOf<Place>()
        if (json != null) {
            val els = json.optJSONArray("elements")
            val totalCount = els?.length() ?: 0
            val seen = mutableSetOf<String>()
            for (i in 0 until totalCount) {
                val m = els?.optJSONObject(i) ?: continue
                val tags = m.optJSONObject("tags") ?: JSONObject()
                val la: Double
                val lo: Double
                if (m.has("lat")) {
                    la = m.getDouble("lat")
                    lo = m.getDouble("lon")
                } else {
                    val ctr = m.optJSONObject("center") ?: continue
                    la = ctr.getDouble("lat")
                    lo = ctr.getDouble("lon")
                }
                val (offRouteM, alongM) = routeOffsetAndProgress(la, lo)
                if (offRouteM > 950.0) continue

                val name = tags.optString("name:ar")
                    .ifEmpty { tags.optString("name") }
                    .ifEmpty { tags.optString("brand:ar") }
                    .ifEmpty { tags.optString("brand") }
                    .ifEmpty { cat.label }
                val dedupKey = "${name.lowercase(Locale.US)}|${"%.4f".format(Locale.US, la)}|${"%.4f".format(Locale.US, lo)}"
                if (!seen.add(dedupKey)) continue

                // Realistic two-way detour estimate (off-route exit + turn + re-entry at ~35 km/h)
                val detourDistM = offRouteM * 2.2
                val extraMin = ((detourDistM / 550.0).roundToInt()).coerceIn(1, 15)
                val osmKey = "${m.optString("type")}/${m.optLong("id")}"
                out.add(
                    buildRichPlace(
                        name = name,
                        lat = la,
                        lng = lo,
                        originLat = originLat,
                        originLng = originLng,
                        tags = tags,
                        fallbackCat = cat,
                        osmId = osmKey,
                        clusterCount = totalCount
                    ).copy(
                        dist = alongM.coerceAtLeast(GeoMath.meters(originLat, originLng, la, lo)),
                        detourMeters = offRouteM,
                        detourMinutes = extraMin
                    )
                )
            }
        }

        if (out.isEmpty()) {
            // Seamless fallback: find nearby around midpoint ahead and filter by route offset
            val mid = samplePts.firstOrNull() ?: (originLat to originLng)
            val fb = runCatching { findNearby(cat, mid.first, mid.second) }.getOrDefault(emptyList())
            for (p in fb) {
                val (offM, alongM) = routeOffsetAndProgress(p.lat, p.lng)
                if (offM <= 1800.0) {
                    val extraMin = ((offM * 2.2 / 550.0).roundToInt()).coerceIn(1, 18)
                    out.add(p.copy(dist = alongM.coerceAtLeast(p.dist ?: 0.0), detourMeters = offM, detourMinutes = extraMin))
                }
            }
        }

        out.sortedWith(
            compareBy<Place> { (it.detourMinutes ?: 9) }
                .thenBy { it.dist ?: Double.POSITIVE_INFINITY }
        ).take(18)
    }

    /**
     * Fetches rich OSM metadata (hours, phone, cuisine, drive-through, popularity) on demand
     * when a user selects a text-search place that doesn't have full tags yet.
     */
    suspend fun enrichPlace(place: Place, originLat: Double? = null, originLng: Double? = null): Place =
        withContext(Dispatchers.IO) {
            if (place.openingHours.isNotBlank() && place.features.isNotEmpty() && place.popularityPct > 0) {
                return@withContext place
            }
            val q = "[out:json][timeout:6];nwr(around:75,${place.lat},${place.lng})[~\"^(amenity|shop|tourism|office|craft|healthcare|cuisine|opening_hours|phone|brand|name)$\"~\".\"];out center tags 12;"
            val json = raceOverpassFast(q, timeoutMs = 4_800L) ?: return@withContext place
            val els = json.optJSONArray("elements") ?: return@withContext place
            var bestTags: JSONObject? = null
            var bestDist = Double.POSITIVE_INFINITY
            val lowerTarget = place.name.lowercase(Locale.US)
            for (i in 0 until els.length()) {
                val m = els.optJSONObject(i) ?: continue
                val tags = m.optJSONObject("tags") ?: continue
                val la = if (m.has("lat")) m.getDouble("lat") else m.optJSONObject("center")?.optDouble("lat") ?: continue
                val lo = if (m.has("lon")) m.getDouble("lon") else m.optJSONObject("center")?.optDouble("lon") ?: continue
                var d = GeoMath.meters(place.lat, place.lng, la, lo)
                val nAr = tags.optString("name:ar").lowercase(Locale.US)
                val nEn = tags.optString("name").lowercase(Locale.US)
                if (nAr.isNotEmpty() && (nAr in lowerTarget || lowerTarget in nAr)) d -= 30.0
                else if (nEn.isNotEmpty() && (nEn in lowerTarget || lowerTarget in nEn)) d -= 30.0
                if (d < bestDist) {
                    bestDist = d
                    bestTags = tags
                }
            }
            val tags = bestTags ?: return@withContext place
            val rich = buildRichPlace(
                name = place.name,
                lat = place.lat,
                lng = place.lng,
                originLat = originLat,
                originLng = originLng,
                tags = tags,
                clusterCount = els.length().coerceAtLeast(1),
                fallbackSub = place.address.ifBlank { place.sub }
            )
            place.copy(
                sub = rich.sub.ifBlank { place.sub },
                icon = if (place.icon == "📍" && rich.icon != "📍") rich.icon else place.icon,
                categoryId = place.categoryId.ifBlank { rich.categoryId },
                categoryLabel = place.categoryLabel.ifBlank { rich.categoryLabel },
                brand = rich.brand.ifBlank { place.brand },
                cuisine = rich.cuisine.ifBlank { place.cuisine },
                openingHours = rich.openingHours.ifBlank { place.openingHours },
                phone = rich.phone.ifBlank { place.phone },
                website = rich.website.ifBlank { place.website },
                address = rich.address.ifBlank { place.address },
                features = if (rich.features.isNotEmpty()) rich.features else place.features,
                popularityPct = maxOf(place.popularityPct, rich.popularityPct),
                popularityLabel = rich.popularityLabel.ifBlank { place.popularityLabel },
                peakStatus = rich.peakStatus.ifBlank { place.peakStatus }
            )
        }

    suspend fun route(la1: Double, lo1: Double, la2: Double, lo2: Double): NavRoute? =
        routeAlternatives(listOf(la1 to lo1, la2 to lo2), RoutePreference.FASTEST).firstOrNull()

    suspend fun routeAlternatives(
        waypoints: List<Pair<Double, Double>>,
        preference: RoutePreference = RoutePreference.FASTEST,
        activeHazards: List<com.example.sayarati.model.RoadHazard> = emptyList()
    ): List<NavRoute> = TrafficRoutingEngine.routeWithTraffic(
        waypoints = waypoints,
        preference = preference,
        activeHazards = activeHazards,
        osrmFallback = { fetchOsrmAlternatives(waypoints, preference) }
    )

    private suspend fun fetchOsrmAlternatives(
        waypoints: List<Pair<Double, Double>>,
        preference: RoutePreference = RoutePreference.FASTEST
    ): List<NavRoute> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) return@withContext emptyList()
        val coordsParam = waypoints.joinToString(";") { (la, lo) -> "${lo},${la}" }
        val altParam = if (waypoints.size == 2) "3" else "true"
        val excludeParam = if (preference == RoutePreference.NO_HIGHWAYS) "&exclude=motorway" else ""

        val primaryUrl = "https://router.project-osrm.org/route/v1/driving/$coordsParam?overview=full&geometries=geojson&steps=true&alternatives=$altParam$excludeParam"
        var txt = httpGet(primaryUrl)
        // Graceful fallback if public OSRM instance rejects exclude=motorway
        if (txt == null && excludeParam.isNotEmpty()) {
            txt = httpGet("https://router.project-osrm.org/route/v1/driving/$coordsParam?overview=full&geometries=geojson&steps=true&alternatives=$altParam")
        }
        if (txt.isNullOrBlank()) return@withContext emptyList()

        val parsed = runCatching {
            val routesArr = JSONObject(txt).optJSONArray("routes") ?: return@runCatching emptyList()
            val out = mutableListOf<NavRoute>()
            for (ri in 0 until routesArr.length()) {
                parseOsrmRoute(routesArr.getJSONObject(ri), preference)?.let { out.add(it) }
            }
            out
        }.getOrDefault(emptyList())

        when (preference) {
            RoutePreference.SHORTEST -> parsed.sortedBy { it.distance }
            RoutePreference.FASTEST, RoutePreference.NO_HIGHWAYS -> parsed.sortedBy { it.duration }
        }
    }

    private fun parseOsrmRoute(rt: JSONObject, preference: RoutePreference): NavRoute? {
        val coords = rt.getJSONObject("geometry").getJSONArray("coordinates")
        val pts = ArrayList<Pair<Double, Double>>(coords.length())
        for (i in 0 until coords.length()) {
            val c = coords.getJSONArray(i)
            pts.add(c.getDouble(1) to c.getDouble(0))
        }
        if (pts.size < 2) return null
        val cum = ArrayList<Double>(pts.size).apply { add(0.0) }
        for (i in 1 until pts.size) {
            cum.add(cum.last() + GeoMath.meters(pts[i - 1].first, pts[i - 1].second, pts[i].first, pts[i].second))
        }
        val steps = mutableListOf<NavStep>()
        val legs = rt.optJSONArray("legs") ?: JSONArray()
        val summaries = mutableListOf<String>()
        for (li in 0 until legs.length()) {
            val leg = legs.getJSONObject(li)
            val sum = leg.optString("summary", "").trim()
            if (sum.isNotEmpty()) summaries.add(sum)
            val legSteps = leg.optJSONArray("steps") ?: continue
            for (si in 0 until legSteps.length()) {
                val s = legSteps.getJSONObject(si)
                val mv = s.getJSONObject("maneuver")
                val loc = mv.getJSONArray("location")
                val name = s.optString("name", "").trim()
                val ref = s.optString("ref", "").trim()
                val destinations = s.optString("destinations", "").trim()
                val exit = if (mv.has("exit")) mv.optInt("exit") else null
                val mvType = mv.optString("type", "")
                val mvMod = mv.optString("modifier", "")
                val (text, icon) = maneuverText(mvType, mvMod, name, exit)

                // Extract real lane guidance from OSRM step intersections
                val parsedLanes = extractStepLanes(s, mvType, mvMod)

                steps.add(
                    NavStep(
                        text = text,
                        icon = icon,
                        lat = loc.getDouble(1),
                        lng = loc.getDouble(0),
                        roadName = name,
                        roadRef = ref,
                        destinations = destinations,
                        exitNum = exit,
                        lanes = parsedLanes
                    )
                )
            }
        }
        var from = 0
        for (s in steps) {
            var best = Double.POSITIVE_INFINITY
            var bi = from
            for (i in from until pts.size) {
                val d = GeoMath.meters(s.lat, s.lng, pts[i].first, pts[i].second)
                if (d < best) {
                    best = d
                    bi = i
                    if (d < 1.0) break
                }
            }
            s.vi = bi
            from = bi
        }
        return NavRoute(
            pts = pts,
            cum = cum,
            steps = steps,
            distance = rt.getDouble("distance"),
            duration = rt.getDouble("duration"),
            summary = summaries.joinToString(" • ").take(70),
            preference = preference
        )
    }

    private fun extractStepLanes(step: JSONObject, mvType: String, mvMod: String): List<LaneInfo> {
        val intersections = step.optJSONArray("intersections")
        if (intersections != null) {
            // Check intersections starting from the last (approaching maneuver) or first with lanes
            for (idx in (intersections.length() - 1) downTo 0) {
                val inter = intersections.optJSONObject(idx) ?: continue
                val lanesArr = inter.optJSONArray("lanes") ?: continue
                if (lanesArr.length() == 0) continue
                val result = mutableListOf<LaneInfo>()
                for (li in 0 until lanesArr.length().coerceAtMost(6)) {
                    val laneObj = lanesArr.optJSONObject(li) ?: continue
                    val valid = laneObj.optBoolean("valid", false)
                    val indArr = laneObj.optJSONArray("indications")
                    val inds = mutableListOf<String>()
                    if (indArr != null) {
                        for (ii in 0 until indArr.length()) {
                            val v = indArr.optString(ii, "").trim()
                            if (v.isNotEmpty() && v != "none") inds.add(v)
                        }
                    }
                    if (inds.isEmpty()) inds.add("straight")
                    result.add(LaneInfo(indications = inds, valid = valid))
                }
                if (result.isNotEmpty()) return result
            }
        }
        // Smart synthesized lane guidance when OSM road lacks explicit turn:lanes tags on key maneuvers
        return when {
            mvType == "arrive" || mvType == "depart" -> emptyList()
            mvMod == "left" || mvMod == "sharp left" || mvMod == "uturn" -> listOf(
                LaneInfo(listOf(if (mvMod == "uturn") "uturn" else "left"), valid = true),
                LaneInfo(listOf("straight"), valid = false),
                LaneInfo(listOf("straight", "right"), valid = false)
            )
            mvMod == "right" || mvMod == "sharp right" || mvType == "off ramp" -> listOf(
                LaneInfo(listOf("straight"), valid = false),
                LaneInfo(listOf("straight"), valid = false),
                LaneInfo(listOf("right"), valid = true)
            )
            mvMod == "slight right" -> listOf(
                LaneInfo(listOf("straight"), valid = false),
                LaneInfo(listOf("slight right"), valid = true)
            )
            mvMod == "slight left" -> listOf(
                LaneInfo(listOf("slight left"), valid = true),
                LaneInfo(listOf("straight"), valid = false)
            )
            mvType == "roundabout" || mvType == "rotary" -> listOf(
                LaneInfo(listOf("straight"), valid = true),
                LaneInfo(listOf("straight", "right"), valid = true)
            )
            else -> emptyList()
        }
    }

    private fun maneuverText(type: String, mod: String, name: String, exit: Int?): Pair<String, String> {
        val on = if (name.isEmpty()) "" else " إلى $name"
        fun dir(m: String) = when (m) {
            "left" -> "يسار"
            "right" -> "يمين"
            "slight left" -> "يسار قليلاً"
            "slight right" -> "يمين قليلاً"
            "sharp left" -> "يسار بحدة"
            "sharp right" -> "يمين بحدة"
            else -> ""
        }
        fun icon(m: String) = when (m) {
            "left" -> "left"
            "right" -> "right"
            "slight left" -> "slight_left"
            "slight right" -> "slight_right"
            "sharp left" -> "sharp_left"
            "sharp right" -> "sharp_right"
            "uturn" -> "uturn"
            else -> "straight"
        }
        return when (type) {
            "depart" -> ("انطلق${if (name.isEmpty()) "" else " على $name"}") to "straight"
            "arrive" -> "وصلت إلى وجهتك" to "arrive"
            "roundabout", "rotary", "roundabout turn" ->
                ("ادخل الدوّار${if (exit != null) " وخذ المخرج $exit" else ""}$on") to "roundabout"
            "fork" -> ("عند التفرّع خذ ${dir(mod).ifEmpty { "الأمام" }}$on") to icon(mod)
            "merge" -> ("اندمج مع الطريق$on") to icon(mod)
            "on ramp", "off ramp" ->
                ("اخرج من المنحدر${if (dir(mod).isEmpty()) "" else " ${dir(mod)}"}$on") to icon(mod)
            else -> when {
                mod == "uturn" -> "استدر للخلف" to "uturn"
                mod == "straight" || mod.isEmpty() -> "استمر للأمام$on" to "straight"
                else -> "انعطف ${dir(mod)}$on" to icon(mod)
            }
        }
    }
}

/**
 * Multi-Source Continuous Cell Towers Engine:
 * 1. Global OpenCelliD PMTiles v3 Cloud Archive (UN Smart Maps / FOIL4G — tens of thousands of Saudi STC/Mobily/Zain towers, ZERO API key!)
 * 2. Live Device Cellular Modem Radar (TelephonyManager.getAllCellInfo + BeaconDB & Mylnikov free no-key geolocation)
 * 3. Expanded OpenStreetMap Overpass (nodes/ways/relations across 3 mirrors)
 * 4. OpenCelliD Full Saudi MCC 420 Bulk Dump + Live Area API (when user adds free key)
 * 5. Wikidata Telecom & Communications Towers
 */
object TowersRepo {
    private const val FILE = "towers_sa.csv"
    private const val LEGACY_OSM_FILE = "towers_osm.csv"
    private const val MULTI_FILE = "towers_multi_v2.csv"
    private const val OSM_TILE_DEG = 0.35
    private const val PM_TTL_MS = 7L * 24L * 3600L * 1000L   // Refresh PMTiles archive tiles every 7 days
    private const val OSM_TTL_MS = 24L * 3600L * 1000L       // Refresh OSM tiles every 24 hours
    private const val WIKI_TTL_MS = 7L * 24L * 3600L * 1000L // Refresh Wikidata regions every 7 days
    private const val OCID_TTL_MS = 7L * 24L * 3600L * 1000L // Refresh full OpenCelliD dump every 7 days
    private const val RETRY_BACKOFF_MS = 60_000L

    @Volatile private var ocidCache: List<Tower>? = null
    private val multiLock = Any()
    private val multiList = mutableListOf<Tower>()
    private val multiKeys = mutableMapOf<String, Int>() // key -> index in multiList
    private val tileSuccessAt = mutableMapOf<String, Long>()
    private val tileAttemptAt = mutableMapOf<String, Long>()
    @Volatile private var multiLoaded = false

    fun isDownloaded(): Boolean = FileStore.file(FILE).exists()

    fun totalCachedCount(): Int {
        loadMulti()
        val ocid = allOcid().size
        val multi = synchronized(multiLock) { multiList.size }
        return ocid + multi
    }

    fun lastSyncLabel(): String {
        val ts = AppPrefs.towersLastSyncMs
        if (ts <= 0L) return "تحديث تلقائي مستمر (PMTiles + Live + OSM)"
        val diffMin = ((System.currentTimeMillis() - ts).coerceAtLeast(0L) / 60_000L)
        return when {
            diffMin < 1L -> "آخر تحديث: الآن"
            diffMin < 60L -> "آخر تحديث: قبل $diffMin دقيقة"
            diffMin < 24L * 60L -> "آخر تحديث: قبل ${diffMin / 60L} ساعة"
            else -> "آخر تحديث: قبل ${diffMin / (24L * 60L)} يوم"
        }
    }

    suspend fun download(): String = withContext(Dispatchers.IO) {
        if (!Keys.isSet(Keys.openCellId)) {
            return@withContext "أضف مفتاح OpenCelliD من «المزيد ← المفاتيح والإعدادات» لتفعيل قاعدة OpenCelliD الكاملة"
        }
        val url = "https://opencellid.org/ocid/downloads?token=${Keys.openCellId}&type=mcc&file=${Keys.SAUDI_MCC}.csv.gz"
        runCatching {
            val req = Request.Builder().url(url).header("User-Agent", HttpShared.USER_AGENT).build()
            HttpShared.client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext "فشل التنزيل (${r.code})"
                val bytes = r.body?.bytes() ?: return@withContext "فشل التنزيل"
                if (bytes.size < 100) return@withContext "فشل التنزيل (${r.code})"
                val out = StringBuilder()
                var n = 0
                GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val c = line.split(",")
                        if (c.size >= 9 && c[0] != "radio") {
                            out.append("${c[7]},${c[6]},${c[2]},${c[0]},${c[8]}\n")
                            n++
                        }
                    }
                }
                FileStore.file(FILE).writeText(out.toString())
                ocidCache = null
                val now = System.currentTimeMillis()
                AppPrefs.towersOcidSyncMs = now
                AppPrefs.towersLastSyncMs = now
                "تم تنزيل وتحديث $n برج من OpenCelliD ✅"
            }
        }.getOrElse { "فشل التنزيل — تأكد من النت" }
    }

    private fun allOcid(): List<Tower> {
        ocidCache?.let { return it }
        val f = FileStore.file(FILE)
        if (!f.exists()) return emptyList<Tower>().also { ocidCache = it }
        val list = mutableListOf<Tower>()
        runCatching {
            f.forEachLine { line ->
                val c = line.split(",")
                if (c.size >= 5) {
                    val lat = c[0].toDoubleOrNull()
                    val lng = c[1].toDoubleOrNull()
                    if (lat != null && lng != null) {
                        list.add(Tower(lat, lng, c[2].toIntOrNull() ?: 0, c[3], c[4].toIntOrNull() ?: 0, "OCID"))
                    }
                }
            }
        }
        ocidCache = list
        return list
    }

    private fun opNet(s: String): Int {
        val l = s.lowercase(Locale.US)
        return when {
            "stc" in l || "الاتصالات السعودية" in l || "saudi telecom" in l || "الجوال" in l || "al jawal" in l -> 1
            "mobily" in l || "موبايلي" in l || "etihad etisalat" in l || "اتحاد اتصالات" in l -> 3
            "zain" in l || "زين" in l -> 4
            "virgin" in l || "فيرجن" in l -> 5
            "lebara" in l || "ليبارا" in l -> 6
            else -> 0
        }
    }

    private fun parseRadioFromTags(tags: JSONObject): String {
        val allText = buildString {
            append(tags.optString("communication:mobile_phone")).append(' ')
            append(tags.optString("radio")).append(' ')
            append(tags.optString("technology")).append(' ')
            append(tags.optString("name")).append(' ')
            append(tags.optString("description"))
        }.lowercase(Locale.US)
        return when {
            tags.optString("communication:5g").equals("yes", true) ||
                tags.optString("communication:nr").equals("yes", true) ||
                "5g" in allText -> "NR"
            tags.optString("communication:lte").equals("yes", true) ||
                tags.optString("communication:4g").equals("yes", true) ||
                "lte" in allText || "4g" in allText -> "LTE"
            tags.optString("communication:umts").equals("yes", true) ||
                tags.optString("communication:3g").equals("yes", true) ||
                "umts" in allText || "3g" in allText -> "UMTS"
            tags.optString("communication:gsm").equals("yes", true) ||
                tags.optString("communication:2g").equals("yes", true) ||
                "gsm" in allText || "2g" in allText -> "GSM"
            else -> "OSM"
        }
    }

    private fun towerKey(lat: Double, lng: Double): String =
        "${"%.4f".format(Locale.US, lat)},${"%.4f".format(Locale.US, lng)}"

    private fun towerRichness(t: Tower): Int {
        var score = 0
        if (t.net != 0) score += 2
        if (t.gen.isNotEmpty()) score += 2
        if (t.source == "BEACONDB" || t.source == "MYLNIKOV") score += 2
        if (t.source == "PM_OCID" || t.source == "OCID" || t.source == "OCID_LIVE") score += 1
        return score
    }

    private fun upsertMultiLocked(t: Tower): Boolean {
        val k = towerKey(t.lat, t.lng)
        val existingIdx = multiKeys[k]
        if (existingIdx == null) {
            multiKeys[k] = multiList.size
            multiList.add(t)
            return true
        }
        val old = multiList[existingIdx]
        if (towerRichness(t) > towerRichness(old)) {
            multiList[existingIdx] = t
            return true
        }
        return false
    }

    private fun loadMulti() {
        if (multiLoaded) return
        synchronized(multiLock) {
            if (multiLoaded) return
            multiLoaded = true
            val tsJson = AppPrefs.towersTileTimestampsJson
            if (tsJson.isNotBlank()) {
                runCatching {
                    val obj = JSONObject(tsJson)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        tileSuccessAt[k] = obj.optLong(k, 0L)
                    }
                }
            }
            val f = FileStore.file(MULTI_FILE)
            if (f.exists()) {
                runCatching {
                    f.forEachLine { line ->
                        val c = line.split(",")
                        if (c.size >= 4) {
                            val lat = c[0].toDoubleOrNull()
                            val lng = c[1].toDoubleOrNull()
                            if (lat != null && lng != null) {
                                upsertMultiLocked(
                                    Tower(
                                        lat = lat,
                                        lng = lng,
                                        net = c[2].toIntOrNull() ?: 0,
                                        radio = c[3],
                                        range = c.getOrNull(4)?.toIntOrNull() ?: 0,
                                        source = c.getOrNull(5) ?: "OSM"
                                    )
                                )
                            }
                        }
                    }
                }
            }
            val legacy = FileStore.file(LEGACY_OSM_FILE)
            if (legacy.exists()) {
                runCatching {
                    legacy.forEachLine { line ->
                        val c = line.split(",")
                        if (c.size >= 3) {
                            val lat = c[0].toDoubleOrNull()
                            val lng = c[1].toDoubleOrNull()
                            if (lat != null && lng != null) {
                                upsertMultiLocked(Tower(lat, lng, c[2].toIntOrNull() ?: 0, "OSM", 0, "OSM"))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun saveMultiSnapshot() {
        val snap = synchronized(multiLock) { multiList.toList() }
        runCatching {
            val sb = StringBuilder(snap.size * 38)
            for (t in snap) {
                sb.append(t.lat).append(',')
                    .append(t.lng).append(',')
                    .append(t.net).append(',')
                    .append(t.radio).append(',')
                    .append(t.range).append(',')
                    .append(t.source).append('\n')
            }
            FileStore.file(MULTI_FILE).writeText(sb.toString())
        }
    }

    private fun saveTileTimestamps() {
        val snap = synchronized(multiLock) { tileSuccessAt.toMap() }
        runCatching {
            val obj = JSONObject()
            snap.entries.sortedByDescending { it.value }.take(320).forEach { (k, v) -> obj.put(k, v) }
            AppPrefs.towersTileTimestampsJson = obj.toString()
        }
    }

    /** Source 1 (PRIMARY): Stream real global OpenCelliD towers on-demand from UN Smart Maps PMTiles v3 (ZERO API key!) */
    private fun fetchPmTilesBounds(s: Double, w: Double, n: Double, e: Double, force: Boolean = false): Int {
        val z = PmTilesCellReader.preferredZoom()
        val (xMinRaw, yMinRaw) = PmTilesCellReader.latLngToTile(n, w, z)
        val (xMaxRaw, yMaxRaw) = PmTilesCellReader.latLngToTile(s, e, z)
        val xMin = minOf(xMinRaw, xMaxRaw)
        val xMax = maxOf(xMinRaw, xMaxRaw)
        val yMin = minOf(yMinRaw, yMaxRaw)
        val yMax = maxOf(yMinRaw, yMaxRaw)

        // Cap to max 4 tiles centered on viewport so panning zoomed-out stays super fast (~15-60 KB)
        val tiles = mutableListOf<Pair<Int, Int>>()
        val cx = (xMin + xMax) / 2
        val cy = (yMin + yMax) / 2
        for (tx in xMin..xMax) {
            for (ty in yMin..yMax) {
                tiles.add(tx to ty)
            }
        }
        tiles.sortBy { (tx, ty) -> (tx - cx) * (tx - cx) + (ty - cy) * (ty - cy) }

        val now = System.currentTimeMillis()
        var totalAdded = 0
        var anyFetched = false

        for ((tx, ty) in tiles.take(4)) {
            val key = "pm:$z:$tx,$ty"
            val skip = synchronized(multiLock) {
                val lastOk = tileSuccessAt[key] ?: 0L
                val lastTry = tileAttemptAt[key] ?: 0L
                if (!force && (now - lastOk < PM_TTL_MS || now - lastTry < RETRY_BACKOFF_MS)) {
                    true
                } else {
                    tileAttemptAt[key] = now
                    false
                }
            }
            if (skip) continue

            val decoded = PmTilesCellReader.fetchTile(z, tx, ty) ?: continue
            anyFetched = true
            synchronized(multiLock) {
                for (t in decoded) {
                    if (upsertMultiLocked(t)) totalAdded++
                }
                tileSuccessAt[key] = now
            }
        }
        if (anyFetched) {
            AppPrefs.towersLastSyncMs = now
            saveTileTimestamps()
            if (totalAdded > 0) saveMultiSnapshot()
        }
        return totalAdded
    }

    /** Source 2: Merge real-time resolved serving & neighboring towers from Android cellular modem (BeaconDB + Mylnikov) */
    suspend fun scanLiveModemTowers(context: Context): Int = withContext(Dispatchers.IO) {
        loadMulti()
        val live = LiveCellScanner.scanAndResolve(context)
        if (live.isEmpty()) return@withContext 0
        var added = 0
        synchronized(multiLock) {
            for (t in live) {
                if (upsertMultiLocked(t)) added++
            }
        }
        if (added > 0) {
            AppPrefs.towersLastSyncMs = System.currentTimeMillis()
            saveMultiSnapshot()
        }
        added
    }

    /** Source 3: Expanded OpenStreetMap Overpass query (nodes + ways + relations) across 3 mirrors */
    private fun fetchOsmTile(lat: Double, lng: Double, force: Boolean = false): Int {
        val i = floor(lat / OSM_TILE_DEG).toInt()
        val j = floor(lng / OSM_TILE_DEG).toInt()
        val key = "osm:$i,$j"
        val now = System.currentTimeMillis()
        synchronized(multiLock) {
            val lastOk = tileSuccessAt[key] ?: 0L
            val lastTry = tileAttemptAt[key] ?: 0L
            if (!force && (now - lastOk < OSM_TTL_MS || now - lastTry < RETRY_BACKOFF_MS)) return 0
            tileAttemptAt[key] = now
        }
        val s = i * OSM_TILE_DEG; val w = j * OSM_TILE_DEG
        val n = s + OSM_TILE_DEG; val e = w + OSM_TILE_DEG
        val bb = "${"%.4f".format(Locale.US, s)},${"%.4f".format(Locale.US, w)},${"%.4f".format(Locale.US, n)},${"%.4f".format(Locale.US, e)}"
        val q = "[out:json][timeout:28];(" +
            """nwr["man_made"~"^(mast|tower|communications_tower)$"]["tower:type"~"^(communication|cellular|radio|telecommunication)$"]($bb);""" +
            """nwr["man_made"="communications_tower"]($bb);""" +
            """nwr["man_made"~"^(mast|tower)$"]["communication:mobile_phone"="yes"]($bb);""" +
            """nwr["telecom"~"^(antenna|base_station|mast|tower)$"]($bb);""" +
            """nwr["communication:mobile_phone"="yes"]($bb);""" +
            ");out center;"
        val data = httpPostOverpass(q) ?: return 0
        val els = data.optJSONArray("elements") ?: return 0
        var addedOrUpdated = 0
        synchronized(multiLock) {
            for (idx in 0 until els.length()) {
                val el = els.optJSONObject(idx) ?: continue
                val center = el.optJSONObject("center")
                val la = when {
                    el.has("lat") -> el.optDouble("lat", Double.NaN)
                    center != null -> center.optDouble("lat", Double.NaN)
                    else -> Double.NaN
                }
                val lo = when {
                    el.has("lon") -> el.optDouble("lon", Double.NaN)
                    center != null -> center.optDouble("lon", Double.NaN)
                    else -> Double.NaN
                }
                if (la.isNaN() || lo.isNaN()) continue
                val tags = el.optJSONObject("tags") ?: JSONObject()
                val opHint = listOf(
                    tags.optString("operator"),
                    tags.optString("operator:ar"),
                    tags.optString("operator:en"),
                    tags.optString("brand"),
                    tags.optString("network"),
                    tags.optString("name")
                ).joinToString(" ")
                val net = opNet(opHint)
                val radio = parseRadioFromTags(tags)
                if (upsertMultiLocked(Tower(la, lo, net, radio, 0, "OSM"))) {
                    addedOrUpdated++
                }
            }
            tileSuccessAt[key] = now
        }
        AppPrefs.towersLastSyncMs = now
        saveTileTimestamps()
        if (addedOrUpdated > 0) saveMultiSnapshot()
        return addedOrUpdated
    }

    /** Source 4: OpenCelliD Live Area API (when user adds optional free key) */
    private fun fetchOpenCellIdArea(lat: Double, lng: Double, force: Boolean = false): Int {
        if (!Keys.isSet(Keys.openCellId)) return 0
        val cs = 0.25
        val i = floor(lat / cs).toInt()
        val j = floor(lng / cs).toInt()
        val key = "ocid:$i,$j"
        val now = System.currentTimeMillis()
        synchronized(multiLock) {
            val lastOk = tileSuccessAt[key] ?: 0L
            val lastTry = tileAttemptAt[key] ?: 0L
            if (!force && (now - lastOk < OSM_TTL_MS || now - lastTry < RETRY_BACKOFF_MS)) return 0
            tileAttemptAt[key] = now
        }
        val latMin = i * cs; val lonMin = j * cs
        val latMax = latMin + cs; val lonMax = lonMin + cs
        val url = "https://opencellid.org/cell/getInArea?key=${Keys.openCellId}" +
            "&BBOX=${"%.4f".format(Locale.US, latMin)},${"%.4f".format(Locale.US, lonMin)},${"%.4f".format(Locale.US, latMax)},${"%.4f".format(Locale.US, lonMax)}" +
            "&mcc=${Keys.SAUDI_MCC}&format=json&limit=250"
        val raw = httpGet(url) ?: return 0
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return 0
        val cells = obj.optJSONArray("cells") ?: return 0
        var addedOrUpdated = 0
        synchronized(multiLock) {
            for (idx in 0 until cells.length()) {
                val c = cells.optJSONObject(idx) ?: continue
                val la = c.optDouble("lat", Double.NaN)
                val lo = c.optDouble("lon", Double.NaN)
                if (la.isNaN() || lo.isNaN()) continue
                val mnc = c.optInt("mnc", 0)
                val radio = c.optString("radio", "LTE").uppercase(Locale.US)
                val range = c.optInt("range", 1000)
                if (upsertMultiLocked(Tower(la, lo, mnc, radio, range, "OCID_LIVE"))) {
                    addedOrUpdated++
                }
            }
            tileSuccessAt[key] = now
        }
        AppPrefs.towersLastSyncMs = now
        saveTileTimestamps()
        if (addedOrUpdated > 0) saveMultiSnapshot()
        return addedOrUpdated
    }

    /** Source 5: Wikidata SPARQL Telecom Towers around current region (no API key needed) */
    private fun fetchWikidataTowers(lat: Double, lng: Double, force: Boolean = false): Int {
        val cs = 1.0
        val i = floor(lat / cs).toInt()
        val j = floor(lng / cs).toInt()
        val key = "wiki:$i,$j"
        val now = System.currentTimeMillis()
        synchronized(multiLock) {
            val lastOk = tileSuccessAt[key] ?: 0L
            val lastTry = tileAttemptAt[key] ?: 0L
            if (!force && (now - lastOk < WIKI_TTL_MS || now - lastTry < RETRY_BACKOFF_MS)) return 0
            tileAttemptAt[key] = now
        }
        val cLat = (i + 0.5) * cs
        val cLng = (j + 0.5) * cs
        val sparql = """
            SELECT ?item ?itemLabel ?coord WHERE {
              SERVICE wikibase:around {
                ?item wdt:P625 ?coord .
                bd:serviceParam wikibase:center "Point(${"%.3f".format(Locale.US, cLng)} ${"%.3f".format(Locale.US, cLat)})"^^geo:wktLiteral .
                bd:serviceParam wikibase:radius "85" .
              }
              { ?item wdt:P31/wdt:P279* wd:Q179700 . } UNION { ?item wdt:P31/wdt:P279* wd:Q1116368 . }
              SERVICE wikibase:label { bd:serviceParam wikibase:language "ar,en" . }
            } LIMIT 120
        """.trimIndent()
        val encoded = runCatching { URLEncoder.encode(sparql, "UTF-8") }.getOrNull() ?: return 0
        val req = Request.Builder()
            .url("https://query.wikidata.org/sparql?format=json&query=$encoded")
            .header("Accept", "application/sparql-results+json")
            .header("User-Agent", HttpShared.USER_AGENT)
            .build()
        val body = runCatching {
            HttpShared.client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        }.getOrNull() ?: return 0
        val bindings = runCatching { JSONObject(body).getJSONObject("results").getJSONArray("bindings") }.getOrNull() ?: return 0
        val ptRegex = Regex("""Point\(\s*([-0-9.]+)\s+([-0-9.]+)\s*\)""")
        var addedOrUpdated = 0
        synchronized(multiLock) {
            for (idx in 0 until bindings.length()) {
                val row = bindings.optJSONObject(idx) ?: continue
                val coordVal = row.optJSONObject("coord")?.optString("value").orEmpty()
                val m = ptRegex.find(coordVal) ?: continue
                val lo = m.groupValues[1].toDoubleOrNull() ?: continue
                val la = m.groupValues[2].toDoubleOrNull() ?: continue
                val label = row.optJSONObject("itemLabel")?.optString("value").orEmpty()
                val net = opNet(label)
                if (upsertMultiLocked(Tower(la, lo, net, "WIKI", 0, "WIKI"))) {
                    addedOrUpdated++
                }
            }
            tileSuccessAt[key] = now
        }
        saveTileTimestamps()
        if (addedOrUpdated > 0) saveMultiSnapshot()
        return addedOrUpdated
    }

    /** Periodic automatic background refresh of ALL 5 sources */
    suspend fun periodicAutoRefresh(lat: Double, lng: Double, context: Context? = null): Int = withContext(Dispatchers.IO) {
        loadMulti()
        var updates = 0
        updates += fetchPmTilesBounds(lat - 0.18, lng - 0.18, lat + 0.18, lng + 0.18, force = false)
        if (context != null) updates += scanLiveModemTowers(context)
        updates += fetchOsmTile(lat, lng, force = false)
        updates += fetchOpenCellIdArea(lat, lng, force = false)
        updates += fetchWikidataTowers(lat, lng, force = false)
        val now = System.currentTimeMillis()
        if (Keys.isSet(Keys.openCellId) && now - AppPrefs.towersOcidSyncMs >= OCID_TTL_MS) {
            download()
        }
        updates
    }

    /** Explicit 1-tap full refresh from ALL 5 sources around the given coordinates (4s per-source cap for snappy response) */
    suspend fun forceRefreshAround(lat: Double, lng: Double, context: Context? = null): Pair<Int, String> = withContext(Dispatchers.IO) {
        loadMulti()
        val (pmNew, liveNew, osmNew, ocidAreaNew, wikiNew) = coroutineScope {
            val a = async { withTimeoutOrNull(4_500L) { runCatching { fetchPmTilesBounds(lat - 0.22, lng - 0.22, lat + 0.22, lng + 0.22, force = true) }.getOrDefault(0) } ?: 0 }
            val b = async { withTimeoutOrNull(3_500L) { if (context != null) runCatching { scanLiveModemTowers(context) }.getOrDefault(0) else 0 } ?: 0 }
            val c = async { withTimeoutOrNull(4_500L) { runCatching { fetchOsmTile(lat, lng, force = true) }.getOrDefault(0) } ?: 0 }
            val d = async { withTimeoutOrNull(4_000L) { runCatching { fetchOpenCellIdArea(lat, lng, force = true) }.getOrDefault(0) } ?: 0 }
            val e = async { withTimeoutOrNull(4_000L) { runCatching { fetchWikidataTowers(lat, lng, force = true) }.getOrDefault(0) } ?: 0 }
            listOf(a.await(), b.await(), c.await(), d.await(), e.await())
        }
        var ocidMsg = ""
        if (Keys.isSet(Keys.openCellId) && System.currentTimeMillis() - AppPrefs.towersOcidSyncMs >= 12L * 3600L * 1000L) {
            ocidMsg = withTimeoutOrNull(6_000L) { download() }.orEmpty()
        }
        val nearbyCount = around(lat, lng, 35.0, limit = 600, fetchRemote = false).size
        val totalNew = pmNew + liveNew + osmNew + ocidAreaNew + wikiNew
        AppPrefs.towersLastSyncMs = System.currentTimeMillis()
        val msg = buildString {
            append("📡 تم تحديث الأبراج من جميع المصادر — $nearbyCount برج في محيطك")
            if (totalNew > 0) append(" (+$totalNew جديد)")
            if (ocidMsg.contains("✅")) append(" • OpenCelliD محدّث")
        }
        nearbyCount to msg
    }

    private fun matchesOperator(t: Tower, operatorFilter: Int): Boolean = when (operatorFilter) {
        0 -> true
        -1 -> t.net !in listOf(1, 3, 4)
        else -> t.net == operatorFilter
    }

    /** Loads & merges towers covering the EXACT visible map viewport from all 5 sources */
    suspend fun inBounds(
        s: Double,
        w: Double,
        n: Double,
        e: Double,
        centerLat: Double,
        centerLng: Double,
        operatorFilter: Int = 0,
        limit: Int = 550,
        fetchRemote: Boolean = true
    ): List<Tower> = withContext(Dispatchers.IO) {
        loadMulti()
        if (fetchRemote) {
            coroutineScope {
                val j1 = async { withTimeoutOrNull(4_000L) { runCatching { fetchPmTilesBounds(s, w, n, e, force = false) } } }
                val j2 = async { withTimeoutOrNull(4_000L) { runCatching { fetchOsmTile(centerLat, centerLng, force = false) } } }
                val j3 = async { withTimeoutOrNull(3_500L) { runCatching { fetchOpenCellIdArea(centerLat, centerLng, force = false) } } }
                val j4 = async { withTimeoutOrNull(3_500L) { runCatching { fetchWikidataTowers(centerLat, centerLng, force = false) } } }
                j1.await(); j2.await(); j3.await(); j4.await()
            }
        }
        fun inBox(t: Tower) = t.lat in s..n && t.lng in w..e && matchesOperator(t, operatorFilter)
        val res = allOcid().filter(::inBox).toMutableList()
        val multiSnap = synchronized(multiLock) { multiList.filter(::inBox) }
        for (m in multiSnap) {
            val dupIdx = res.indexOfFirst {
                abs(it.lat - m.lat) < 0.0007 && abs(it.lng - m.lng) < 0.0007 &&
                    GeoMath.meters(it.lat, it.lng, m.lat, m.lng) < 60.0
            }
            if (dupIdx < 0) {
                res.add(m)
            } else if (towerRichness(m) > towerRichness(res[dupIdx])) {
                res[dupIdx] = m
            }
        }
        res.sortBy { GeoMath.meters(centerLat, centerLng, it.lat, it.lng) }
        res.take(limit)
    }

    suspend fun around(
        lat: Double,
        lng: Double,
        km: Double,
        operatorFilter: Int = 0,
        limit: Int = 450,
        fetchRemote: Boolean = true
    ): List<Tower> {
        val dLat = km / 111.0
        val dLng = km / (111.0 * abs(cos(Math.toRadians(lat))).coerceIn(0.1, 1.0))
        return inBounds(
            s = lat - dLat,
            w = lng - dLng,
            n = lat + dLat,
            e = lng + dLng,
            centerLat = lat,
            centerLng = lng,
            operatorFilter = operatorFilter,
            limit = limit,
            fetchRemote = fetchRemote
        )
    }

    /** Instant 0ms local lookup of the nearest cached tower so UI never lags on tap */
    suspend fun nearestCached(lat: Double, lng: Double, operatorFilter: Int = 0): Tower? = withContext(Dispatchers.IO) {
        loadMulti()
        findNearestFromLocal(lat, lng, operatorFilter)
    }

    private fun findNearestFromLocal(lat: Double, lng: Double, operatorFilter: Int): Tower? {
        var best: Tower? = null
        var bd = Double.POSITIVE_INFINITY
        val multiSnap = synchronized(multiLock) { multiList.toList() }
        val combined = allOcid() + multiSnap
        for (t in combined) {
            if (!matchesOperator(t, operatorFilter)) continue
            if (abs(t.lat - lat) > 1.5 || abs(t.lng - lng) > 1.5) continue
            val d = GeoMath.meters(lat, lng, t.lat, t.lng)
            if (d < bd) {
                bd = d
                best = t
            }
        }
        return best
    }

    suspend fun nearest(lat: Double, lng: Double, operatorFilter: Int = 0, context: Context? = null): Tower? = withContext(Dispatchers.IO) {
        loadMulti()
        coroutineScope {
            val j1 = async { withTimeoutOrNull(4_000L) { runCatching { fetchPmTilesBounds(lat - 0.18, lng - 0.18, lat + 0.18, lng + 0.18, force = false) } } }
            val j2 = async { withTimeoutOrNull(3_000L) { if (context != null) runCatching { scanLiveModemTowers(context) } } }
            val j3 = async { withTimeoutOrNull(4_000L) { runCatching { fetchOsmTile(lat, lng, force = false) } } }
            val j4 = async { withTimeoutOrNull(3_500L) { runCatching { fetchOpenCellIdArea(lat, lng, force = false) } } }
            val j5 = async { withTimeoutOrNull(3_500L) { runCatching { fetchWikidataTowers(lat, lng, force = false) } } }
            j1.await(); j2.await(); j3.await(); j4.await(); j5.await()
        }
        findNearestFromLocal(lat, lng, operatorFilter)
    }
}

/** Desert place names (10,600+ offline Saudi gazetteer + 33 Saudi desert terms + live Overpass/Wikidata cache + custom GPX/KML/GeoJSON/CSV packs) */
object OsmNamesRepo {
    private const val FILE = "names_cache3.jsonl"
    private const val CUSTOM_PACK_FILE = "custom_desert_pack.jsonl"
    private const val CELL = 0.5
    // Covers ALL 33 Saudi desert terms + plural/colloquial forms
    internal const val RE =
        "^(ال)?(وادي|شعيب|شعبان|شعيبات|تلعة|تلاع|سبخة|سبخه|سبخات|فياض|فيضة|فيضه|روضة|روضه|رباض|رياض|رديفة|ردايف|" +
            "خبرا|خبراء|خبة|طعس|طعوس|نفود|عرق|عريق|عروق|عريقات|نقا|نقيان|نازية|نوازي|" +
            "جبل|جبال|قويرة|قارة|قاره|أبرق|ابرق|برقاء|ضلع|أضلاع|اضلاع|شعفة|لابة|قاع|جو|بطن|قري|" +
            "قدير|غدير|دحل|دحول|غار|غيران|كهف|ثنية|هضبة|حرة|خشم|ريع|حزم|حزوم|رجم|رجوم|نقرة|نقره|سحاة|سحاه|" +
            "بئر|بير|قليب|قلبان|عد|عدود|عين|عيون|قلتة|قلته|مورد|موارد|محمية|منتزه|متنزه|هجرة|هجره|قرية|مركز)"
    private val ARABIC_CHAR_RE = Regex("[\\u0600-\\u06FF]")

    private val seen = mutableSetOf<String>()
    private var allCache: MutableList<NamedPlace>? = null
    private val grid = HashMap<Long, MutableList<NamedPlace>>(1024)
    private val majorList = mutableListOf<NamedPlace>()
    private val customList = mutableListOf<NamedPlace>()
    @Volatile private var customCountCache: Int = 0

    private fun cellKey(lat: Double, lng: Double): Long {
        val i = floor(lat / CELL).toInt()
        val j = floor(lng / CELL).toInt()
        return (i.toLong() shl 32) or (j.toLong() and 0xFFFFFFFFL)
    }

    private fun indexPlace(p: NamedPlace) {
        val k = cellKey(p.lat, p.lng)
        grid.getOrPut(k) { mutableListOf() }.add(p)
        if (p.rank <= 2) majorList.add(p)
    }

    fun totalCount(): Int = load().size

    fun customPackCount(): Int {
        load()
        return customCountCache
    }

    fun categoryCounts(onlyCustom: Boolean = false): Map<String, Int> {
        val list = load()
        val src = if (onlyCustom) customList else list
        val counts = linkedMapOf(
            "wadi" to 0,
            "jabal" to 0,
            "fayad" to 0,
            "nafud" to 0,
            "water" to 0,
            "hijra" to 0
        )
        synchronized(this) {
            for (p in src) {
                val g = p.categoryGroup
                if (g in counts) {
                    counts[g] = (counts[g] ?: 0) + 1
                }
            }
        }
        return counts
    }

    private fun containsArabic(s: String): Boolean = ARABIC_CHAR_RE.containsMatchIn(s)

    fun kindLabelAr(kind: String): String = when (kind) {
        "wadi" -> "وادي / شعيب"
        "sabkha" -> "سبخة / قاع ملحي"
        "fayad" -> "فيضة / خبرا / نقرة / سحاة"
        "rawda" -> "روضة / رباض"
        "ta3s" -> "طعس / طعوس / نقا"
        "nafud" -> "نفود / عرق / عريق"
        "jabal" -> "جبل / ضلع / قارة / خشم / حزم / ريع / رجم"
        "dahl" -> "دحل / غار / كهف"
        "laba" -> "حرة / لابة"
        "reserve" -> "محمية / متنزه بري"
        "hijra" -> "هجرة / قرية / مركز"
        "water" -> "بئر / قليب / عد / عين / غدير / مورد"
        else -> "معلم بري"
    }

    /** Classifies any Arabic desert landmark name (and optional OSM tags / pack hint) into one of the desert categories. */
    internal fun kindOf(n: String, tags: JSONObject = JSONObject()): String {
        val trimmed = n.trim()
        val s = trimmed
            .removePrefix("ال")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .trim()
        val firstWord = s.substringBefore(' ').trim()

        if (tags.optString("boundary") == "protected_area" || tags.optString("leisure") == "nature_reserve") return "reserve"
        if (s.startsWith("محميه") || s.startsWith("منتزه") || s.startsWith("متنزه")) return "reserve"
        if (s.startsWith("دحل") || s.startsWith("دحول") || s.startsWith("غار") || s.startsWith("غيران") ||
            s.startsWith("كهف") || tags.optString("natural") == "cave_entrance"
        ) return "dahl"
        if (s.startsWith("هجره") || s.startsWith("قريه") || s.startsWith("مركز")) return "hijra"
        val pl = tags.optString("place")
        if (pl in setOf("village", "hamlet", "isolated_dwelling")) return "hijra"

        // Water sources: بئر، بير، قليب، عد، عين، غدير، مورد، قلتة
        if (s.startsWith("بئر") || s.startsWith("بير") || s.startsWith("قليب") || s.startsWith("قلبان") ||
            firstWord == "عد" || s.startsWith("عدود") ||
            s.startsWith("عين") || s.startsWith("عيون") || s.startsWith("غدير") ||
            s.startsWith("مورد") || s.startsWith("موارد") || s.startsWith("قلته") ||
            s.startsWith("بحيره") || s.startsWith("شلال")
        ) return "water"
        if (tags.optString("man_made") == "water_well" || tags.optString("natural") == "spring") return "water"

        // Sabkha (salt flats): سبخة، سبخات
        if (s.startsWith("سبخه") || s.startsWith("سبخات")) return "sabkha"

        // Wadis & Sha'ibs: وادي، شعيب، شعبان، تلعة
        if (s.startsWith("وادي") || s.startsWith("شعيب") || s.startsWith("شعبان") ||
            s.startsWith("تلعه") || s.startsWith("تلاع") || s.startsWith("دعب")
        ) return "wadi"

        // Fayads, Khabras, Rawdas, Nuqra, Saha: فيضة، فياض، روضة، رباض، خبراء، خبرا، نقرة، سحاة
        if (s.startsWith("روضه") || s.startsWith("رباض") || s.startsWith("رياض")) return "rawda"
        if (s.startsWith("فياض") || s.startsWith("فيضه") || s.startsWith("قاع") || s.startsWith("قدير") ||
            s.startsWith("رديفه") || s.startsWith("ردايف") || s.startsWith("خبرا") || s.startsWith("خبراء") ||
            s.startsWith("نقره") || s.startsWith("سحاه") ||
            s.startsWith("جو ") || s.startsWith("قري ") || s.startsWith("بطن ")
        ) return "fayad"

        if (s.startsWith("لابه") || s.startsWith("حره")) return "laba"

        // Mountains, Ridges, Peaks, Escarpments: جبل، ضلع، أبرق، خشم، ريع، حزم، قارة، رجم
        if (s.startsWith("جبل") || s.startsWith("جبال") || s.startsWith("هضبه") || s.startsWith("خشم") ||
            s.startsWith("ريع") || s.startsWith("حزم") || s.startsWith("حزوم") ||
            s.startsWith("رجم") || s.startsWith("رجوم") ||
            s.startsWith("ثنيه") || s.startsWith("قويره") || s.startsWith("قاره") || s.startsWith("ابرق") ||
            s.startsWith("برقاء") || s.startsWith("ضلع") || s.startsWith("اضلاع") ||
            s.startsWith("جال") || s.startsWith("شعفه")
        ) return "jabal"

        // Dunes & Sands: طعس، طعوس، نفود، عرق، عريق، نقا، نازية
        if (s.startsWith("طعس") || s.startsWith("طعوس") || s.startsWith("نقا") || s.startsWith("نقيان") ||
            s.startsWith("نازيه") || s.startsWith("نوازي") || s.startsWith("خبه") || s.startsWith("زباره")
        ) return "ta3s"
        if (s.startsWith("نفود") || s.startsWith("عرق") || s.startsWith("عريق") || s.startsWith("عروق")) return "nafud"

        // OSM Tag fallback (captures ALL Arabic natural features even without prefix, e.g. "الصمان", "التنهات", "خريم")
        val nat = tags.optString("natural")
        val ww = tags.optString("waterway")
        if (ww in setOf("wadi", "stream") || nat == "valley") return "wadi"
        if (nat in setOf("wetland", "heath")) return "fayad"
        if (nat in setOf("peak", "ridge", "saddle", "plateau", "cliff", "rock", "escarpment")) return "jabal"
        if (nat in setOf("sand", "dune_field", "dune")) return "nafud"
        if (pl == "locality" && containsArabic(trimmed)) return "fayad"
        return "other"
    }

    internal fun classifyCustomDesertKind(name: String, hintKind: String = "", descHint: String = ""): String {
        val h = hintKind.trim().lowercase(Locale.US)
        if (h in setOf("wadi", "sabkha", "fayad", "rawda", "ta3s", "nafud", "jabal", "dahl", "laba", "reserve", "hijra", "water")) {
            return h
        }
        // Recognize common English/Garmin GPX <type>/<sym> strings
        when {
            h.contains("wadi") || h.contains("valley") || h.contains("stream") || h.contains("shaib") -> return "wadi"
            h.contains("sabkha") || h.contains("salt") -> return "sabkha"
            h.contains("well") || h.contains("water") || h.contains("spring") -> return "water"
            h.contains("dune") || h.contains("sand") || h.contains("nafud") -> return "nafud"
            h.contains("mountain") || h.contains("peak") || h.contains("summit") || h.contains("jabal") -> return "jabal"
            h.contains("cave") || h.contains("dahl") -> return "dahl"
            h.contains("oasis") || h.contains("meadow") || h.contains("fayad") || h.contains("rawda") -> return "fayad"
            h.contains("park") || h.contains("reserve") -> return "reserve"
            h.contains("village") || h.contains("town") || h.contains("hijra") -> return "hijra"
        }
        // Check Arabic name first, then Arabic <type>, then <desc>
        val fromName = kindOf(name, JSONObject())
        if (fromName != "other") return fromName
        if (hintKind.isNotBlank()) {
            val fromHint = kindOf(hintKind, JSONObject())
            if (fromHint != "other") return fromHint
        }
        if (descHint.isNotBlank()) {
            val fromDesc = kindOf(descHint, JSONObject())
            if (fromDesc != "other") return fromDesc
        }
        return "fayad"
    }

    private fun rankForOsm(kind: String, tags: JSONObject): Int = when (kind) {
        "reserve", "nafud" -> 2
        "hijra" -> if (tags.optString("place") == "village") 3 else 4
        "wadi", "jabal", "dahl", "laba" -> 3
        "fayad", "rawda", "water", "ta3s", "sabkha" -> 4
        else -> 4
    }

    private fun isBad(tags: JSONObject): Boolean {
        val badKeys = listOf("highway", "building", "amenity", "shop", "railway", "tourism", "office", "public_transport", "aeroway")
        if (badKeys.any { tags.has(it) }) return true
        val pl = tags.optString("place")
        return pl.isNotEmpty() && pl !in setOf("locality", "village", "hamlet", "isolated_dwelling")
    }

    @Synchronized
    private fun load(): MutableList<NamedPlace> {
        allCache?.let { return it }
        val list = mutableListOf<NamedPlace>()
        grid.clear()
        majorList.clear()
        customList.clear()
        customCountCache = 0
        // 1. Load curated iconic Saudi desert landmarks FIRST (highest-priority wadis, sha'ibs, nafuds, jibals, fayads)
        FileStore.appContext?.let { ctx ->
            runCatching {
                val raw = ctx.assets.open("saudi_desert_names.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val p = NamedPlace.fromJson(arr.getJSONObject(i))
                    val k = "${p.name}|${"%.2f".format(Locale.US, p.lat)}|${"%.2f".format(Locale.US, p.lng)}"
                    if (seen.add(k)) {
                        list.add(p)
                        indexPlace(p)
                    }
                }
            }
            // 2. Merge full compressed offline Saudi Arabic gazetteer (10,600+ GeoNames SA desert places)
            runCatching {
                GZIPInputStream(ctx.assets.open("saudi_gazetteer.tsv.gz")).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        val c = line.split('\t')
                        if (c.size >= 5) {
                            val la = c[2].toDoubleOrNull() ?: return@forEach
                            val lo = c[3].toDoubleOrNull() ?: return@forEach
                            val r = c[4].toIntOrNull() ?: 4
                            val p = NamedPlace(c[0], c[1], la, lo, r)
                            val k = "${p.name}|${"%.2f".format(Locale.US, p.lat)}|${"%.2f".format(Locale.US, p.lng)}"
                            if (seen.add(k)) {
                                list.add(p)
                                indexPlace(p)
                            }
                        }
                    }
                }
            }
        }
        // 3. Load user-imported custom desert packs (GPX / KML / GeoJSON / CSV) saved offline
        for (r in FileStore.readAll(CUSTOM_PACK_FILE)) {
            runCatching {
                val p = NamedPlace.fromJson(r)
                val k = "${p.name}|${"%.2f".format(Locale.US, p.lat)}|${"%.2f".format(Locale.US, p.lng)}"
                if (seen.add(k)) {
                    list.add(p)
                    indexPlace(p)
                    customList.add(p)
                    customCountCache++
                }
            }
        }
        // 4. Load locally cached Overpass + Wikidata discoveries
        for (r in FileStore.readAll(FILE)) {
            runCatching {
                val p = NamedPlace.fromJson(r)
                val k = "${p.name}|${"%.1f".format(Locale.US, p.lat)}|${"%.1f".format(Locale.US, p.lng)}"
                if (seen.add(k)) {
                    list.add(p)
                    indexPlace(p)
                }
            }
        }
        allCache = list
        return list
    }

    /** Appends imported desert landmarks permanently to offline storage and merges immediately into RAM index. */
    @Synchronized
    fun appendCustomPack(places: List<NamedPlace>): Int {
        val list = load()
        val buf = StringBuilder(places.size * 64)
        var added = 0
        for (p in places) {
            val k = "${p.name}|${"%.2f".format(Locale.US, p.lat)}|${"%.2f".format(Locale.US, p.lng)}"
            if (seen.add(k)) {
                list.add(p)
                indexPlace(p)
                customList.add(p)
                buf.append("${p.toJson()}\n")
                customCountCache++
                added++
            }
        }
        if (added > 0) {
            runCatching { FileStore.file(CUSTOM_PACK_FILE).appendText(buf.toString()) }
        }
        return added
    }

    /** Clears imported custom desert pack file and reloads clean built-in + Overpass index. */
    @Synchronized
    fun clearCustomPack() {
        runCatching { FileStore.file(CUSTOM_PACK_FILE).delete() }
        allCache = null
        seen.clear()
        grid.clear()
        majorList.clear()
        customList.clear()
        customCountCache = 0
        load()
    }

    fun searchByName(
        query: String,
        originLat: Double? = null,
        originLng: Double? = null,
        limit: Int = 25
    ): List<NamedPlace> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val normQ = SaudiSearchSynonyms.normalizeArabic(q)
        val matches = synchronized(this) {
            load().filter { p ->
                p.name.contains(q, ignoreCase = true) ||
                    SaudiSearchSynonyms.normalizeArabic(p.name).contains(normQ)
            }
        }
        val sorted = if (originLat != null && originLng != null && originLat.isFinite() && originLng.isFinite()) {
            // Strict closest-first sorting by real geodesic meters
            matches.sortedBy { GeoMath.meters(originLat, originLng, it.lat, it.lng) }
        } else {
            matches.sortedWith(compareBy<NamedPlace> { !it.name.startsWith(q) }.thenBy { it.rank }.thenBy { it.name.length })
        }
        return sorted.take(limit)
    }

    /** Optional Wikidata SPARQL nearby Arabic desert features lookup for extra Rahal-grade coverage. */
    private fun queryWikidataDesertCell(s: Double, w: Double, n: Double, e: Double): List<NamedPlace> {
        return runCatching {
            val sparql = """
                SELECT ?itemLabel ?coord WHERE {
                  SERVICE wikibase:box {
                    ?item wdt:P625 ?coord .
                    bd:serviceParam wikibase:cornerSouthWest "Point($w $s)"^^geo:wktLiteral .
                    bd:serviceParam wikibase:cornerNorthEast "Point($e $n)"^^geo:wktLiteral .
                  }
                  ?item wdt:P31/wdt:P279* ?type .
                  VALUES ?type { wd:Q8502 wd:Q39816 wd:Q187956 wd:Q25391 wd:Q43483 wd:Q124714 wd:Q35509 wd:Q1681353 wd:Q532 }
                  SERVICE wikibase:label { bd:serviceParam wikibase:language "ar" . }
                } LIMIT 80
            """.trimIndent()
            val url = "https://query.wikidata.org/sparql?format=json&query=${URLEncoder.encode(sparql, "UTF-8")}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", HttpShared.USER_AGENT)
                .header("Accept", "application/sparql-results+json")
                .build()
            val body = HttpShared.client.newBuilder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
                .newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
                ?: return emptyList()
            val bindings = JSONObject(body).optJSONObject("results")?.optJSONArray("bindings") ?: return emptyList()
            val pointRe = Regex("""Point\(\s*([-+]?\d+(?:\.\d+)?)\s+([-+]?\d+(?:\.\d+)?)\s*\)""", RegexOption.IGNORE_CASE)
            val out = mutableListOf<NamedPlace>()
            for (i in 0 until bindings.length()) {
                val row = bindings.optJSONObject(i) ?: continue
                val label = row.optJSONObject("itemLabel")?.optString("value")?.trim().orEmpty()
                if (label.length < 2 || !containsArabic(label)) continue
                val wkt = row.optJSONObject("coord")?.optString("value").orEmpty()
                val m = pointRe.find(wkt) ?: continue
                val lo = m.groupValues[1].toDoubleOrNull() ?: continue
                val la = m.groupValues[2].toDoubleOrNull() ?: continue
                val kind = kindOf(label, JSONObject()).let { if (it == "other") "fayad" else it }
                out.add(NamedPlace(label, kind, la, lo, rank = 3))
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun fetchCell(i: Int, j: Int): Int? {
        val s = i * CELL; val w = j * CELL; val n = s + CELL; val e = w + CELL
        val bb = "($s,$w,$n,$e)"
        val q = "[out:json][timeout:40];(" +
            """nwr["waterway"~"^(wadi|stream)$"]["name"]$bb;""" +
            """nwr["natural"~"^(valley|sand|dune|dune_field|peak|ridge|cave_entrance|saddle|plateau|rock|cliff|escarpment|spring|heath|wetland)$"]["name"]$bb;""" +
            """nwr["boundary"="protected_area"]["name"]$bb;""" +
            """nwr["leisure"="nature_reserve"]["name"]$bb;""" +
            """node["place"~"^(locality|village|hamlet|isolated_dwelling)$"]["name"]$bb;""" +
            """nwr["place"="locality"]["name"~"$RE"]$bb;""" +
            """nwr["natural"]["name"~"$RE"]$bb;""" +
            """node["man_made"="water_well"]["name"]$bb;""" +
            ");out center 2200;"
        val data = httpPostOverpass(q) ?: return null
        val els = data.optJSONArray("elements") ?: return 0
        val list = load()
        val out = StringBuilder()
        var added = 0
        for (idx in 0 until els.length()) {
            val m = els.getJSONObject(idx)
            val tags = m.optJSONObject("tags") ?: continue
            val name = tags.optString("name:ar").ifEmpty { tags.optString("name") }.trim()
            if (name.isEmpty() || isBad(tags)) continue
            val la: Double
            val lo: Double
            if (m.has("lat")) {
                la = m.getDouble("lat"); lo = m.getDouble("lon")
            } else {
                val c = m.optJSONObject("center") ?: continue
                la = c.getDouble("lat"); lo = c.getDouble("lon")
            }
            val kind = kindOf(name, tags)
            if (kind == "other") continue
            val p = NamedPlace(name, kind, la, lo, rank = rankForOsm(kind, tags))
            val k = "${p.name}|${"%.1f".format(Locale.US, la)}|${"%.1f".format(Locale.US, lo)}"
            if (!seen.add(k)) continue
            synchronized(this) {
                list.add(p)
                indexPlace(p)
            }
            out.append("${p.toJson()}\n")
            added++
        }
        // Enrich with Wikidata Arabic desert features in this cell and persist permanently offline
        val wikiPlaces = queryWikidataDesertCell(s, w, n, e)
        for (p in wikiPlaces) {
            val k = "${p.name}|${"%.1f".format(Locale.US, p.lat)}|${"%.1f".format(Locale.US, p.lng)}"
            if (!seen.add(k)) continue
            synchronized(this) {
                list.add(p)
                indexPlace(p)
            }
            out.append("${p.toJson()}\n")
            added++
        }
        if (added > 0) runCatching { FileStore.file(FILE).appendText(out.toString()) }
        return added
    }

    suspend fun ensure(s: Double, w: Double, n: Double, e: Double): String? = withContext(Dispatchers.IO) {
        val i0 = floor(s / CELL).toInt(); val i1 = floor(n / CELL).toInt()
        val j0 = floor(w / CELL).toInt(); val j1 = floor(e / CELL).toInt()
        if ((i1 - i0 + 1) * (j1 - j0 + 1) > 9) return@withContext null
        val done = AppPrefs.namesCells.toMutableSet()
        var fetched = 0; var added = 0; var failed = false
        outer@ for (i in i0..i1) {
            for (j in j0..j1) {
                if (fetched >= 4) break@outer
                val key = "$i,$j"
                if (key in done) continue
                fetched++
                val r = fetchCell(i, j)
                if (r == null) failed = true else { added += r; done.add(key) }
            }
        }
        AppPrefs.namesCells = done
        when {
            failed -> null
            added > 0 -> "تم حفظ $added معلم إضافي (أودية، فياض، جبال، هجر، محميات) ✅"
            else -> null
        }
    }

    suspend fun inBounds(
        s: Double,
        w: Double,
        n: Double,
        e: Double,
        zoom: Double = 12.0,
        limit: Int = 500,
        hiddenGroups: Set<String> = emptySet()
    ): List<NamedPlace> = withContext(Dispatchers.IO) {
        load()
        // Smart Rahhal/Sayyari zoom tiers:
        // < 6.0 -> hidden (avoids continental clutter)
        // 6.0 ..< 9.0 -> Tier A major landmarks (rank <= 2)
        // 9.0 ..< 11.5 -> Tier B mountains, nafuds, major wadis (rank <= 3)
        // >= 11.5 -> Tier C fayads, sha'ibs, wells, ta's, sabkhas (all ranks <= 5)
        val maxRank = when {
            zoom < 6.0 -> return@withContext emptyList()
            zoom < 9.0 -> 2
            zoom < 11.5 -> 3
            else -> 5
        }
        val cy = (s + n) / 2.0
        val cx = (w + e) / 2.0
        val hasHidden = hiddenGroups.isNotEmpty()
        val candidates: List<NamedPlace> = synchronized(this@OsmNamesRepo) {
            if (maxRank <= 2) {
                majorList.filter { p ->
                    p.rank <= maxRank &&
                        p.lat in s..n &&
                        p.lng in w..e &&
                        (!hasHidden || p.categoryGroup !in hiddenGroups)
                }
            } else {
                val i0 = floor(s / CELL).toInt()
                val i1 = floor(n / CELL).toInt()
                val j0 = floor(w / CELL).toInt()
                val j1 = floor(e / CELL).toInt()
                val totalCells = (i1 - i0 + 1) * (j1 - j0 + 1)
                if (totalCells > 225) {
                    // Wide regional view — scan allCache directly with rank & category filter
                    allCache?.filter { p ->
                        p.kind != "other" &&
                            p.rank <= maxRank &&
                            p.lat in s..n &&
                            p.lng in w..e &&
                            (!hasHidden || p.categoryGroup !in hiddenGroups)
                    }.orEmpty()
                } else {
                    val out = ArrayList<NamedPlace>(256)
                    for (i in i0..i1) {
                        for (j in j0..j1) {
                            val cellKey = (i.toLong() shl 32) or (j.toLong() and 0xFFFFFFFFL)
                            val bucket = grid[cellKey] ?: continue
                            for (p in bucket) {
                                if (p.kind != "other" &&
                                    p.rank <= maxRank &&
                                    p.lat in s..n &&
                                    p.lng in w..e &&
                                    (!hasHidden || p.categoryGroup !in hiddenGroups)
                                ) {
                                    out.add(p)
                                }
                            }
                        }
                    }
                    out
                }
            }
        }
        fun distSq(p: NamedPlace): Double = (p.lat - cy).pow(2) + (p.lng - cx).pow(2)
        if (candidates.size <= limit || maxRank <= 2) {
            return@withContext candidates.sortedWith(
                compareBy<NamedPlace> { it.rank }.thenBy { distSq(it) }
            ).take(limit)
        }
        // Balanced tier-quota allocation so high-density 15k+ GPX packs never starve nearby mountains/wadis/fayads
        val tierA = ArrayList<NamedPlace>()
        val tierB = ArrayList<NamedPlace>()
        val tierC = ArrayList<NamedPlace>()
        for (p in candidates) {
            when {
                p.rank <= 2 -> tierA.add(p)
                p.rank == 3 -> tierB.add(p)
                else -> tierC.add(p)
            }
        }
        tierA.sortBy { distSq(it) }
        tierB.sortBy { distSq(it) }
        tierC.sortBy { distSq(it) }

        val out = ArrayList<NamedPlace>(limit)
        val capA = if (maxRank >= 4) (limit * 0.25).toInt() else (limit * 0.40).toInt()
        val capB = if (maxRank >= 4) (limit * 0.35).toInt() else (limit - capA)
        val takeA = minOf(tierA.size, capA)
        val takeB = minOf(tierB.size, capB)
        val takeC = if (maxRank >= 4) minOf(tierC.size, limit - takeA - takeB) else 0
        for (i in 0 until takeA) out.add(tierA[i])
        for (i in 0 until takeB) out.add(tierB[i])
        for (i in 0 until takeC) out.add(tierC[i])
        // Roll over any remaining unused budget from closest remaining items across tiers
        if (out.size < limit) {
            val leftovers = ArrayList<NamedPlace>()
            for (i in takeA until tierA.size) leftovers.add(tierA[i])
            for (i in takeB until tierB.size) leftovers.add(tierB[i])
            for (i in takeC until tierC.size) leftovers.add(tierC[i])
            leftovers.sortBy { distSq(it) }
            val need = limit - out.size
            for (i in 0 until minOf(need, leftovers.size)) out.add(leftovers[i])
        }
        out
    }
}

/** Major POIs (fuel, hospitals, universities, malls, airports) for low zooms */
object MajorPoisRepo {
    private const val FILE = "pois_major1.jsonl"
    private val seen = mutableSetOf<String>()
    private var allCache: MutableList<MajorPoi>? = null

    private fun kindOf(t: JSONObject): String = when {
        t.optString("aeroway") == "aerodrome" -> "airport"
        t.optString("amenity") == "fuel" -> "fuel"
        t.optString("amenity") == "hospital" -> "hospital"
        t.optString("amenity") == "university" -> "university"
        t.optString("shop") == "mall" -> "mall"
        else -> "other"
    }

    @Synchronized
    private fun load(): MutableList<MajorPoi> {
        allCache?.let { return it }
        val list = mutableListOf<MajorPoi>()
        for (r in FileStore.readAll(FILE)) {
            runCatching {
                val p = MajorPoi.fromJson(r)
                val k = "${p.name}|${"%.4f".format(Locale.US, p.lat)}|${"%.4f".format(Locale.US, p.lng)}"
                if (seen.add(k)) list.add(p)
            }
        }
        allCache = list
        return list
    }

    suspend fun ensure(s: Double, w: Double, n: Double, e: Double) = withContext(Dispatchers.IO) {
        val i0 = floor(s).toInt(); val i1 = floor(n).toInt()
        val j0 = floor(w).toInt(); val j1 = floor(e).toInt()
        if ((i1 - i0 + 1) * (j1 - j0 + 1) > 12) return@withContext
        val done = AppPrefs.majorPoiCells.toMutableSet()
        var fetched = 0
        outer@ for (i in i0..i1) {
            for (j in j0..j1) {
                if (fetched >= 3) break@outer
                val key = "$i,$j"
                if (key in done) continue
                fetched++
                val bb = "($i,$j,${i + 1},${j + 1})"
                val q = "[out:json][timeout:40];(" +
                    """nwr["amenity"="fuel"]["name"]$bb;""" +
                    """nwr["amenity"="hospital"]["name"]$bb;""" +
                    """nwr["amenity"="university"]["name"]$bb;""" +
                    """nwr["shop"="mall"]["name"]$bb;""" +
                    """nwr["aeroway"="aerodrome"]["name"]$bb;""" +
                    ");out center 2500;"
                val data = httpPostOverpass(q) ?: continue
                val els = data.optJSONArray("elements") ?: continue
                val list = load()
                val out = StringBuilder()
                for (idx in 0 until els.length()) {
                    val m = els.getJSONObject(idx)
                    val tags = m.optJSONObject("tags") ?: continue
                    val name = tags.optString("name:ar").ifEmpty { tags.optString("name") }.trim()
                    if (name.isEmpty()) continue
                    val kind = kindOf(tags)
                    if (kind == "other") continue
                    val la: Double; val lo: Double
                    if (m.has("lat")) { la = m.getDouble("lat"); lo = m.getDouble("lon") }
                    else { val c = m.optJSONObject("center") ?: continue; la = c.getDouble("lat"); lo = c.getDouble("lon") }
                    val k = "$name|${"%.4f".format(Locale.US, la)}|${"%.4f".format(Locale.US, lo)}"
                    if (!seen.add(k)) continue
                    val p = MajorPoi(name, kind, la, lo)
                    list.add(p)
                    out.append("${p.toJson()}\n")
                }
                if (out.isNotEmpty()) runCatching { FileStore.file(FILE).appendText(out.toString()) }
                done.add(key)
            }
        }
        if (fetched > 0) AppPrefs.majorPoiCells = done
    }

    suspend fun inBounds(s: Double, w: Double, n: Double, e: Double, limit: Int = 500): List<MajorPoi> = withContext(Dispatchers.IO) {
        val res = load().filter { it.lat in s..n && it.lng in w..e }
        if (res.size > limit) res.sortedBy { it.rank }.take(limit) else res
    }
}

/** Smart tap Identify (offline pins/convoy/towers/POIs/Saudi landmarks + fast parallel Nominatim/Photon/Overpass/Geocoder) */
object SmartIdentify {
    data class RemoteIdentifyResult(
        val hits: List<IdentifyHit>,
        val anySourceSucceeded: Boolean
    )

    data class ConvoyPinInput(
        val name: String,
        val statusLabel: String,
        val lat: Double,
        val lng: Double
    )

    private data class CacheEntry(
        val timeMs: Long,
        val result: RemoteIdentifyResult
    )

    private val fastClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val remoteCache = object : LinkedHashMap<String, CacheEntry>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean = size > 40
    }

    private fun fastGet(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", HttpShared.USER_AGENT)
            .header("Accept-Language", "ar,en;q=0.5")
            .build()
        fastClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    }.getOrNull()

    private suspend fun fastPostOverpass(query: String): JSONObject? = coroutineScope {
        val endpoints = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter"
        )
        val winner = kotlinx.coroutines.CompletableDeferred<JSONObject?>()
        val jobs = endpoints.map { ep ->
            launch(Dispatchers.IO) {
                val body = FormBody.Builder().add("data", query).build()
                val req = Request.Builder()
                    .url(ep)
                    .post(body)
                    .header("User-Agent", HttpShared.USER_AGENT)
                    .build()
                val json = runCatching {
                    fastClient.newCall(req).execute().use { r ->
                        if (r.isSuccessful) r.body?.string()?.let { JSONObject(it) } else null
                    }
                }.getOrNull()
                if (json != null) winner.complete(json)
            }
        }
        launch(Dispatchers.IO) {
            jobs.forEach { it.join() }
            if (!winner.isCompleted) winner.complete(null)
        }
        val res = kotlinx.coroutines.withTimeoutOrNull(5_500L) { winner.await() }
        jobs.forEach { it.cancel() }
        res
    }

    private fun mpp(lat: Double, zoom: Double): Double = 78271.5 * cos(lat * PI / 180.0) / 2.0.pow(zoom)

    private val powerLabels = mapOf(
        "tower" to "برج كهرباء", "pole" to "عمود كهرباء", "line" to "خط كهرباء ضغط عالي",
        "minor_line" to "خط كهرباء توزيع", "substation" to "محطة كهرباء", "transformer" to "محوّل كهرباء",
        "generator" to "محطة توليد كهرباء", "plant" to "محطة طاقة"
    )
    private val manMadeLabels = mapOf(
        "mast" to "سارية / برج", "tower" to "برج", "communications_tower" to "برج اتصالات",
        "water_tower" to "خزان مياه مرتفع", "water_well" to "بئر ماء", "storage_tank" to "خزان",
        "pipeline" to "أنبوب", "pumping_station" to "محطة ضخ", "surveillance" to "كاميرا مراقبة",
        "works" to "مصنع", "petroleum_well" to "بئر نفط", "gas_well" to "بئر غاز"
    )
    private val amenityLabels = mapOf(
        "mosque" to "مسجد", "place_of_worship" to "مسجد / دار عبادة", "fuel" to "محطة وقود",
        "restaurant" to "مطعم", "cafe" to "مقهى", "fast_food" to "وجبات سريعة",
        "ice_cream" to "آيس كريم", "juice" to "عصائر", "food_court" to "ساحة مطاعم",
        "hospital" to "مستشفى", "clinic" to "مركز صحي / عيادة", "pharmacy" to "صيدلية",
        "dentist" to "عيادة أسنان", "doctors" to "عيادة طبية", "veterinary" to "عيادة بيطرية",
        "school" to "مدرسة", "university" to "جامعة", "college" to "كلية", "kindergarten" to "روضة أطفال",
        "bank" to "بنك", "atm" to "صراف آلي", "bureau_de_change" to "صرافة عملات",
        "police" to "مركز شرطة", "fire_station" to "الدفاع المدني", "post_office" to "مكتب بريد",
        "library" to "مكتبة", "marketplace" to "سوق شعبي", "cinema" to "سينما",
        "parking" to "موقف سيارات", "toilets" to "دورات مياه", "bus_station" to "محطة حافلات",
        "drinking_water" to "ماء شرب", "shelter" to "مظلة / استراحة", "car_wash" to "مغسلة سيارات",
        "car_rental" to "تأجير سيارات", "charging_station" to "شاحن سيارات كهربائية"
    )
    private val shopLabels = mapOf(
        "supermarket" to "سوبرماركت", "convenience" to "تموينات / بقالة", "grocery" to "تموينات",
        "car_repair" to "ورشة سيارات", "car_parts" to "قطع غيار سيارات", "car" to "معرض سيارات",
        "tyres" to "محل إطارات", "bakery" to "مخبز", "pastry" to "معجنات", "confectionery" to "حلويات",
        "coffee" to "محمصة قهوة", "tea" to "محل شاي", "mall" to "مجمع تجاري",
        "department_store" to "متجر شامل", "wholesale" to "محل جملة", "kiosk" to "كشك",
        "outdoor" to "مستلزمات رحلات", "clothes" to "محل ملابس", "shoes" to "محل أحذية",
        "tailor" to "خياط", "fabric" to "محل أقمشة", "perfumery" to "محل عطور", "beauty" to "تجميل",
        "jewelry" to "مجوهرات", "watches" to "ساعات", "optician" to "محل نظارات",
        "hairdresser" to "حلاق / صالون", "barber" to "حلاق", "electronics" to "إلكترونيات",
        "mobile_phone" to "محل جوالات", "computer" to "حاسب آلي", "furniture" to "أثاث ومفروشات",
        "hardware" to "مواد بناء وصحية", "doityourself" to "عدد وأدوات", "paint" to "دهانات",
        "electrical" to "كهرباء وإضاءة", "greengrocer" to "خضار وفواكه", "butcher" to "ملحمة",
        "stationery" to "قرطاسية", "books" to "مكتبة", "laundry" to "مغسلة ملابس",
        "dry_cleaning" to "مغسلة ملابس", "florist" to "محل ورد", "sports" to "أدوات رياضية",
        "travel_agency" to "سفر وسياحة", "pet" to "مستلزمات حيوانات"
    )
    private val naturalLabels = mapOf(
        "peak" to "قمة جبل", "hill" to "تل", "cliff" to "جرف", "ridge" to "حافة جبلية",
        "valley" to "وادي", "wadi" to "وادي", "spring" to "نبع / عين ماء", "water" to "مسطح مائي",
        "sand" to "رمال", "dune" to "كثيب رملي", "rock" to "صخرة", "cave_entrance" to "مدخل كهف",
        "tree" to "شجرة", "wood" to "غابة / أشجار", "desert" to "صحراء", "plateau" to "هضبة"
    )
    private val highwayLabels = mapOf(
        "motorway" to "طريق سريع", "trunk" to "طريق رئيسي", "primary" to "طريق رئيسي",
        "secondary" to "طريق ثانوي", "tertiary" to "طريق فرعي", "residential" to "شارع سكني",
        "service" to "طريق خدمة", "track" to "درب ترابي", "path" to "ممر / درب",
        "speed_camera" to "كاميرا مراقبة سرعة (ساهر)", "traffic_signals" to "إشارة مرور"
    )
    private val buildingLabels = mapOf(
        "house" to "منزل", "villa" to "فيلا", "apartments" to "عمارة سكنية",
        "commercial" to "مبنى تجاري", "warehouse" to "مستودع", "mosque" to "مسجد",
        "school" to "مبنى مدرسة", "hospital" to "مبنى مستشفى", "hotel" to "فندق", "tent" to "خيمة"
    )

    suspend fun identifyLocal(
        lat: Double,
        lng: Double,
        zoom: Double,
        pins: List<Pin>,
        towers: Boolean,
        carLat: Double?,
        carLng: Double?,
        convoyMembers: List<ConvoyPinInput> = emptyList()
    ): List<IdentifyHit> = withContext(Dispatchers.IO) {
        val m = mpp(lat, zoom)
        val out = mutableListOf<IdentifyHit>()

        if (carLat != null && carLng != null) {
            val d = GeoMath.meters(lat, lng, carLat, carLng)
            if (d <= max(30.0, 38.0 * m)) {
                out.add(IdentifyHit("سيارتي", "موقع السيارة الحالي", Icons.Filled.DirectionsCar, Color(0xFF2563EB), d / m - 25, carLat, carLng))
            }
        }
        for (cm in convoyMembers) {
            val d = GeoMath.meters(lat, lng, cm.lat, cm.lng)
            if (d <= max(35.0, 44.0 * m)) {
                out.add(IdentifyHit(cm.name, "عضو في القافلة • ${cm.statusLabel}", Icons.Filled.Groups, Color(0xFF16A34A), d / m - 22, cm.lat, cm.lng))
            }
        }
        for (p in pins) {
            val d = GeoMath.meters(lat, lng, p.lat, p.lng)
            if (d <= max(35.0, 44.0 * m)) {
                out.add(IdentifyHit(p.name, "مكان محفوظ عندك", Icons.Filled.Place, Color(0xFFF97316), d / m - 14, p.lat, p.lng))
            }
        }
        if (towers && TowersRepo.isDownloaded()) {
            val tol = max(45.0, 50.0 * m)
            val list = TowersRepo.around(lat, lng, tol / 1000.0 * 1.5, limit = 40)
            for (t in list) {
                val d = GeoMath.meters(lat, lng, t.lat, t.lng)
                if (d > tol) continue
                val c = Color(android.graphics.Color.parseColor(t.colorHex))
                val sub = if (t.isOsm) "برج اتصالات مرسوم بدقة"
                else "${t.gen} • الموقع تقديري${if (t.range > 0) " (±${t.range} م)" else ""}"
                out.add(IdentifyHit("برج اتصالات ${t.operator}", sub, Icons.Filled.CellTower, c, d / m - 16, t.lat, t.lng))
            }
        }
        // Cached Major POIs (fuel, hospitals, malls, universities, airports)
        val poiTol = max(55.0, 46.0 * m)
        val poiDl = max(0.0008, poiTol / 111000.0)
        for (mp in MajorPoisRepo.inBounds(lat - poiDl, lng - poiDl, lat + poiDl, lng + poiDl, limit = 40)) {
            val d = GeoMath.meters(lat, lng, mp.lat, mp.lng)
            if (d > poiTol) continue
            val (kindAr, ic, col) = when (mp.kind) {
                "fuel" -> Triple("محطة وقود", Icons.Filled.LocalGasStation, 0xFFEA580CL)
                "hospital" -> Triple("مستشفى", Icons.Filled.LocalHospital, 0xFFDC2626L)
                "university" -> Triple("جامعة", Icons.Filled.School, 0xFF2563EBL)
                "mall" -> Triple("مجمع تجاري", Icons.Filled.Storefront, 0xFFDB2777L)
                "airport" -> Triple("مطار", Icons.Filled.Flight, 0xFF4F46E5L)
                else -> Triple("معلم رئيسي", Icons.Filled.Place, 0xFF2563EBL)
            }
            out.add(IdentifyHit(mp.name, "$kindAr • محفوظ بدون نت", ic, Color(col), d / m - 10, mp.lat, mp.lng))
        }

        // Cached Live Viewport Services (groceries, pharmacies, fuel, mosques, restaurants)
        for (lp in LiveServicesRepo.nearbyForIdentify(lat, lng, poiTol)) {
            val d = GeoMath.meters(lat, lng, lp.lat, lp.lng)
            val (ic, col) = when (lp.kind) {
                "grocery" -> Icons.Filled.Storefront to 0xFF16A34AL
                "pharmacy" -> Icons.Filled.LocalHospital to 0xFFDC2626L
                "fuel" -> Icons.Filled.LocalGasStation to 0xFFEA580CL
                "mosque" -> Icons.Filled.Mosque to 0xFF0D9488L
                "restaurant" -> Icons.Filled.Restaurant to 0xFFD97706L
                else -> Icons.Filled.Place to 0xFF2563EBL
            }
            val sub = listOf(lp.labelAr, lp.sub).filter { it.isNotBlank() }.joinToString(" • ")
            out.add(IdentifyHit(lp.name, sub, ic, Color(col), d / m - 12, lp.lat, lp.lng))
        }

        // Exact tap match against 10,643 bundled offline Saudi desert landmarks + imported custom packs
        val dl = max(0.0012, 50.0 * m / 111000.0)
        var exactLandmarkFound = false
        for (n in OsmNamesRepo.inBounds(lat - dl, lng - dl, lat + dl, lng + dl, zoom = 15.0)) {
            val d = GeoMath.meters(lat, lng, n.lat, n.lng)
            if (d > max(60.0, 50.0 * m)) continue
            exactLandmarkFound = true
            out.add(IdentifyHit(n.name, "معلم محلي (${OsmNamesRepo.kindLabelAr(n.kind)})", Icons.Filled.Terrain, Color(0xFF15803D), d / m - 6, n.lat, n.lng))
        }

        // Offline Saudi regional context fallback (always gives a helpful nearby landmark within 25 km)
        if (!exactLandmarkFound) {
            val wide = 0.22 // ~24 km box
            val nearby = OsmNamesRepo.inBounds(lat - wide, lng - wide, lat + wide, lng + wide, zoom = 15.0, limit = 120)
            val closest = nearby.minByOrNull { GeoMath.meters(lat, lng, it.lat, it.lng) }
            if (closest != null) {
                val distM = GeoMath.meters(lat, lng, closest.lat, closest.lng)
                if (distM <= 25_000.0) {
                    val brgFromLandmark = GeoMath.bearing(closest.lat, closest.lng, lat, lng)
                    val dirAr = GeoMath.dirName(brgFromLandmark)
                    val title = if (distM < 250.0) closest.name else "قرب ${closest.name}"
                    val sub = "${GeoMath.fmtDist(distM)} $dirAr ${closest.name} • ${OsmNamesRepo.kindLabelAr(closest.kind)}"
                    out.add(
                        IdentifyHit(
                            title = title,
                            sub = sub,
                            icon = Icons.Filled.Terrain,
                            color = Color(0xFF15803D),
                            score = 48.0, // Ranks below exact street/POI hits, above nothing
                            lat = lat,
                            lng = lng
                        )
                    )
                }
            }
        }

        out.sortBy { it.score }
        out
    }

    suspend fun identifyRemote(
        context: Context,
        lat: Double,
        lng: Double,
        zoom: Double
    ): RemoteIdentifyResult = withContext(Dispatchers.IO) {
        val cacheKey = "${"%.4f".format(Locale.US, lat)}|${"%.4f".format(Locale.US, lng)}|${zoom.roundToInt().coerceIn(8, 17)}"
        val now = System.currentTimeMillis()
        synchronized(remoteCache) {
            val cached = remoteCache[cacheKey]
            if (cached != null && now - cached.timeMs < 10 * 60_000L) {
                return@withContext cached.result
            }
        }

        val (nominatimRes, photonRes, overpassRes) = coroutineScope {
            val dNom = async { queryNominatimReverse(lat, lng) }
            val dPho = async { queryPhotonReverse(lat, lng) }
            val dOvp = async { queryOverpassFast(lat, lng, zoom) }
            Triple(dNom.await(), dPho.await(), dOvp.await())
        }

        var anyOk = nominatimRes != null || photonRes != null || overpassRes != null
        val combined = mutableListOf<IdentifyHit>()
        if (overpassRes != null) combined.addAll(overpassRes)
        if (photonRes != null) combined.addAll(photonRes)
        if (nominatimRes != null) combined.addAll(nominatimRes)

        // 4th fallback: On-device Android Geocoder (Google Play Services) if all web APIs failed
        if (!anyOk || combined.isEmpty()) {
            val geoHits = queryAndroidGeocoder(context, lat, lng)
            if (geoHits != null) {
                anyOk = true
                combined.addAll(geoHits)
            }
        }

        val cleaned = combined
            .sortedBy { it.score }
            .distinctBy { it.title.trim().lowercase() }
            .take(10)

        val result = RemoteIdentifyResult(hits = cleaned, anySourceSucceeded = anyOk)
        if (anyOk) {
            synchronized(remoteCache) {
                remoteCache[cacheKey] = CacheEntry(now, result)
            }
        }
        result
    }

    private fun queryNominatimReverse(lat: Double, lng: Double): List<IdentifyHit>? {
        val url = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lng&format=jsonv2&accept-language=ar&addressdetails=1&extratags=1&namedetails=1&zoom=18"
        val txt = fastGet(url) ?: return null
        return runCatching {
            val obj = JSONObject(txt)
            if (obj.has("error")) return@runCatching emptyList()
            val out = mutableListOf<IdentifyHit>()
            val addr = obj.optJSONObject("address") ?: JSONObject()
            val extra = obj.optJSONObject("extratags") ?: JSONObject()
            val names = obj.optJSONObject("namedetails") ?: JSONObject()

            val placeName = names.optString("name:ar").trim()
                .ifBlank { obj.optString("name").trim() }
                .ifBlank { extra.optString("brand:ar").trim() }
                .ifBlank { extra.optString("brand").trim() }
            val road = addr.optString("road").ifBlank { addr.optString("pedestrian") }.ifBlank { addr.optString("track") }.trim()
            val neighbourhood = addr.optString("neighbourhood")
                .ifBlank { addr.optString("suburb") }
                .ifBlank { addr.optString("quarter") }
                .ifBlank { addr.optString("city_district") }
                .trim()
            val city = addr.optString("city")
                .ifBlank { addr.optString("town") }
                .ifBlank { addr.optString("village") }
                .ifBlank { addr.optString("county") }
                .trim()
            val state = addr.optString("state").trim()
            val category = obj.optString("category").lowercase()
            val type = obj.optString("type").lowercase()

            val areaSub = listOf(neighbourhood, city, state)
                .filter { it.isNotBlank() && it != placeName && it != road }
                .distinct()
                .joinToString("، ")

            if (placeName.isNotBlank() && placeName != road) {
                val (ic, col) = when {
                    type == "mosque" || (category == "amenity" && type == "place_of_worship") -> Icons.Filled.Mosque to 0xFF0D9488L
                    type == "fuel" -> Icons.Filled.LocalGasStation to 0xFFEA580CL
                    type in setOf("hospital", "clinic", "pharmacy", "dentist") -> Icons.Filled.LocalHospital to 0xFFDC2626L
                    type in setOf("cafe", "coffee", "bakery") -> Icons.Filled.LocalCafe to 0xFF92400EL
                    type in setOf("restaurant", "fast_food") -> Icons.Filled.Restaurant to 0xFFD97706L
                    category == "shop" -> Icons.Filled.Storefront to 0xFFDB2777L
                    category == "natural" -> Icons.Filled.Terrain to 0xFF15803DL
                    else -> Icons.Filled.Place to 0xFF2563EBL
                }
                val kindAr = shopLabels[type] ?: amenityLabels[type]
                val hours = extra.optString("opening_hours").trim().takeIf { it.isNotBlank() }?.let { "⏰ $it" }
                val phone = extra.optString("phone").ifBlank { extra.optString("contact:phone") }.trim().takeIf { it.isNotBlank() }?.let { "📞 $it" }
                val sub = joinNonEmpty(kindAr, road.takeIf { it.isNotBlank() }, areaSub.takeIf { it.isNotBlank() }, hours, phone)
                val poiBoost = if (category in setOf("shop", "amenity", "tourism", "office", "craft", "healthcare")) 4.0 else 8.0
                out.add(IdentifyHit(placeName, sub, ic, Color(col), poiBoost, lat, lng))
            }

            if (road.isNotBlank()) {
                val roadSub = areaSub.ifBlank { "طريق / شارع" }
                out.add(IdentifyHit(road, roadSub, Icons.Filled.AddRoad, Color(0xFF475569), 15.0, lat, lng))
            }

            val regionTitle = when {
                neighbourhood.isNotBlank() && city.isNotBlank() -> "$neighbourhood، $city"
                neighbourhood.isNotBlank() -> neighbourhood
                city.isNotBlank() -> city
                state.isNotBlank() -> state
                else -> obj.optString("display_name").substringBefore("،").substringBefore(",").trim()
            }
            if (regionTitle.isNotBlank()) {
                val sub = listOf(city, state).filter { it.isNotBlank() && it !in regionTitle }.joinToString("، ")
                    .ifBlank { "العنوان الجغرافي" }
                out.add(IdentifyHit(regionTitle, sub, Icons.Filled.LocationCity, Color(0xFF3B82F6), 24.0, lat, lng))
            }
            out
        }.getOrNull()
    }

    private fun queryPhotonReverse(lat: Double, lng: Double): List<IdentifyHit>? {
        val url = "https://photon.komoot.io/reverse?lat=$lat&lon=$lng&limit=6"
        val txt = fastGet(url) ?: return null
        return runCatching {
            val feats = JSONObject(txt).optJSONArray("features") ?: return@runCatching emptyList()
            val out = mutableListOf<IdentifyHit>()
            for (i in 0 until feats.length()) {
                val f = feats.getJSONObject(i)
                val p = f.optJSONObject("properties") ?: continue
                val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates")
                val hl = if (coords != null && coords.length() >= 2) coords.getDouble(1) else lat
                val hg = if (coords != null && coords.length() >= 2) coords.getDouble(0) else lng
                val dist = GeoMath.meters(lat, lng, hl, hg)
                if (dist > 280.0 && i > 0) continue

                val name = p.optString("name").trim()
                val street = p.optString("street").trim()
                val district = p.optString("district").ifBlank { p.optString("locality") }.trim()
                val city = p.optString("city").ifBlank { p.optString("county") }.trim()
                val state = p.optString("state").trim()
                val osmKey = p.optString("osm_key").lowercase()
                val osmVal = p.optString("osm_value").lowercase()

                val title = name.ifBlank { street }.ifBlank { district }.ifBlank { city }
                if (title.isBlank()) continue
                val kindAr = shopLabels[osmVal] ?: amenityLabels[osmVal] ?: highwayLabels[osmVal]
                val sub = listOfNotNull(
                    kindAr,
                    street.takeIf { it.isNotBlank() && it != title },
                    district.takeIf { it.isNotBlank() && it != title },
                    city.takeIf { it.isNotBlank() && it != title }
                ).distinct().joinToString(" • ").ifBlank { "موقع على الخريطة" }

                val (ic, col, rank) = when {
                    osmVal == "mosque" -> Triple(Icons.Filled.Mosque, 0xFF0D9488L, 0)
                    osmVal == "fuel" -> Triple(Icons.Filled.LocalGasStation, 0xFFEA580CL, 0)
                    osmVal in setOf("cafe", "coffee", "bakery") -> Triple(Icons.Filled.LocalCafe, 0xFF92400EL, 0)
                    osmVal in setOf("restaurant", "fast_food") -> Triple(Icons.Filled.Restaurant, 0xFFD97706L, 0)
                    osmKey == "shop" -> Triple(Icons.Filled.Storefront, 0xFFDB2777L, 0)
                    osmKey in setOf("amenity", "office", "craft", "healthcare", "tourism") -> Triple(Icons.Filled.Place, 0xFF2563EBL, 0)
                    osmKey == "highway" -> Triple(Icons.Filled.AddRoad, 0xFF475569L, 3)
                    osmKey == "natural" -> Triple(Icons.Filled.Terrain, 0xFF15803DL, 2)
                    else -> Triple(Icons.Filled.LocationCity, 0xFF3B82F6L, 4)
                }
                val base = if (rank == 0 && name.isNotBlank()) 5.0 else 10.0
                out.add(IdentifyHit(title, sub, ic, Color(col), base + rank * 4.0 + (dist / 35.0).coerceAtMost(8.0), hl, hg))
            }
            out
        }.getOrNull()
    }

    private suspend fun queryOverpassFast(lat: Double, lng: Double, zoom: Double): List<IdentifyHit>? {
        val m = mpp(lat, zoom)
        // Minimum 45m radius ensures set-back Saudi shops/cafes along wide boulevards & Ring Road frontage are always found
        val r = (32.0 * m).coerceIn(45.0, 180.0).roundToInt()
        val q = "[out:json][timeout:6];(" +
            "nwr(around:$r,$lat,$lng)[\"shop\"];" +
            "nwr(around:$r,$lat,$lng)[\"amenity\"];" +
            "nwr(around:$r,$lat,$lng)[\"office\"];" +
            "nwr(around:$r,$lat,$lng)[\"craft\"];" +
            "nwr(around:$r,$lat,$lng)[\"healthcare\"];" +
            "nwr(around:$r,$lat,$lng)[\"tourism\"];" +
            "nwr(around:$r,$lat,$lng)[\"name\"];" +
            "nwr(around:$r,$lat,$lng)[\"power\"];" +
            "nwr(around:$r,$lat,$lng)[\"man_made\"];" +
            "nwr(around:$r,$lat,$lng)[\"natural\"];" +
            "node(around:$r,$lat,$lng)[\"highway\"=\"speed_camera\"];" +
            "way(around:$r,$lat,$lng)[\"highway\"][\"name\"];" +
            ");out center tags 35;"

        val data = fastPostOverpass(q) ?: return null
        val els = data.optJSONArray("elements") ?: return emptyList()
        val best = mutableMapOf<String, IdentifyHit>()
        for (idx in 0 until els.length()) {
            val e = els.getJSONObject(idx)
            val tags = e.optJSONObject("tags") ?: continue
            val type = e.optString("type")
            var hl: Double? = null
            var hg: Double? = null
            val d: Double = when {
                type == "node" && e.has("lat") -> {
                    hl = e.getDouble("lat"); hg = e.getDouble("lon")
                    GeoMath.meters(lat, lng, hl, hg)
                }
                e.has("center") -> {
                    val ctr = e.getJSONObject("center")
                    hl = ctr.getDouble("lat"); hg = ctr.getDouble("lon")
                    GeoMath.meters(lat, lng, hl, hg)
                }
                else -> continue
            }
            // Score in meters-normalized units so closer shop beats farther shop even at high zoom
            val distScore = (d / 12.0).coerceAtMost(14.0)
            val hit = classify(tags, type == "node", distScore, hl, hg) ?: continue
            val id = "$type${e.optLong("id")}"
            val old = best[id]
            if (old == null || hit.score < old.score) best[id] = hit
        }
        return best.values.sortedBy { it.score }
    }

    @Suppress("DEPRECATION")
    private fun queryAndroidGeocoder(context: Context, lat: Double, lng: Double): List<IdentifyHit>? {
        if (!Geocoder.isPresent()) return null
        return runCatching {
            val geocoder = Geocoder(context.applicationContext, Locale("ar"))
            val list = geocoder.getFromLocation(lat, lng, 2) ?: return@runCatching null
            if (list.isEmpty()) return@runCatching emptyList()
            val out = mutableListOf<IdentifyHit>()
            for (a in list) {
                val feature = a.featureName?.trim().orEmpty()
                val road = a.thoroughfare?.trim().orEmpty()
                val subLoc = a.subLocality?.trim().orEmpty()
                val loc = a.locality?.trim().orEmpty()
                val admin = a.adminArea?.trim().orEmpty()

                val isRawNumber = feature.all { it.isDigit() || it == '-' || it == '+' || it == '.' }
                val title = when {
                    feature.isNotBlank() && !isRawNumber && feature != loc -> feature
                    road.isNotBlank() -> road
                    subLoc.isNotBlank() -> subLoc
                    loc.isNotBlank() -> loc
                    admin.isNotBlank() -> admin
                    else -> continue
                }
                val sub = listOf(road, subLoc, loc, admin)
                    .filter { it.isNotBlank() && it != title }
                    .distinct()
                    .joinToString("، ")
                    .ifBlank { "العنوان من النظام" }
                out.add(IdentifyHit(title, sub, Icons.Filled.LocationCity, Color(0xFF3B82F6), 20.0, lat, lng))
            }
            out
        }.getOrNull()
    }

    private fun joinNonEmpty(vararg parts: String?): String? =
        parts.filter { !it.isNullOrBlank() }.joinToString(" • ").ifEmpty { null }

    private fun classify(t: JSONObject, isNode: Boolean, baseScore: Double, lat: Double?, lng: Double?): IdentifyHit? {
        fun v(k: String): String? = t.optString(k).trim().takeIf { it.isNotBlank() }
        val name = v("name:ar") ?: v("name_ar") ?: v("name") ?: v("brand:ar") ?: v("brand") ?: v("name:en")
        val brand = (v("brand:ar") ?: v("brand"))?.takeIf { !it.equals(name, ignoreCase = true) }
        val phone = (v("phone") ?: v("contact:phone"))?.let { "📞 $it" }
        val hours = v("opening_hours")?.let { "⏰ $it" }
        val street = v("addr:street") ?: v("addr:district")

        fun hit(title: String, sub: String?, icon: ImageVector, color: Long, rank: Int, namedBonus: Double = 0.0) =
            IdentifyHit(title, sub, icon, Color(color), baseScore + 5.5 * rank - namedBonus, lat, lng)

        v("power")?.let { pw ->
            val kind = powerLabels[pw] ?: "منشأة كهرباء"
            return hit(name ?: kind, joinNonEmpty(if (name != null) kind else null, v("operator")), Icons.Filled.Bolt, 0xFFF59E0B, if (isNode) 1 else 2)
        }
        v("man_made")?.let { mm ->
            val telecom = mm == "communications_tower" ||
                ((mm == "mast" || mm == "tower") && (v("tower:type") == "communication" || v("communication:mobile_phone") == "yes"))
            if (telecom) {
                val op = v("operator") ?: v("brand")
                return hit(if (op == null) "برج اتصالات" else "برج اتصالات $op", name, Icons.Filled.CellTower, 0xFF7C3AED, 0)
            }
            val kind = manMadeLabels[mm] ?: "منشأة"
            val icon = if ("water" in mm || mm == "storage_tank") Icons.Filled.WaterDrop else Icons.Filled.Construction
            return hit(name ?: kind, joinNonEmpty(if (name != null) kind else null, v("operator")), icon, 0xFF475569, if (isNode) 1 else 2)
        }
        v("amenity")?.let { am ->
            val kind = amenityLabels[am] ?: "خدمة"
            val (icon, col) = when (am) {
                "mosque", "place_of_worship" -> Icons.Filled.Mosque to 0xFF0D9488L
                "fuel" -> Icons.Filled.LocalGasStation to 0xFFEA580CL
                "restaurant", "fast_food", "food_court" -> Icons.Filled.Restaurant to 0xFFD97706L
                "cafe", "ice_cream", "juice" -> Icons.Filled.LocalCafe to 0xFF92400EL
                "hospital", "clinic", "dentist", "doctors" -> Icons.Filled.LocalHospital to 0xFFDC2626L
                "pharmacy" -> Icons.Filled.LocalPharmacy to 0xFF16A34AL
                "school", "university", "college", "kindergarten" -> Icons.Filled.School to 0xFF2563EBL
                "bank" -> Icons.Filled.AccountBalance to 0xFF1D4ED8L
                "atm" -> Icons.Filled.Atm to 0xFF2563EBL
                "parking" -> Icons.Filled.LocalParking to 0xFF2563EBL
                "police" -> Icons.Filled.LocalPolice to 0xFF1E3A8AL
                "drinking_water" -> Icons.Filled.WaterDrop to 0xFF0284C7L
                "toilets" -> Icons.Filled.Wc to 0xFF475569L
                "charging_station" -> Icons.Filled.EvStation to 0xFF16A34AL
                else -> Icons.Filled.Place to 0xFF2563EBL
            }
            val title = name ?: kind
            val sub = joinNonEmpty(if (name != null) kind else null, brand, hours, phone, street)
            return hit(title, sub, icon, col, 0, namedBonus = if (name != null) 4.0 else 0.0)
        }
        v("shop")?.let { sh ->
            val kind = shopLabels[sh] ?: "محل تجاري"
            val title = name ?: kind
            val sub = joinNonEmpty(if (name != null) kind else null, brand, hours, phone, street)
            return hit(title, sub, Icons.Filled.Storefront, 0xFFDB2777L, 0, namedBonus = if (name != null) 4.5 else 0.0)
        }
        v("healthcare")?.let { hc ->
            val kind = amenityLabels[hc] ?: "مركز صحي"
            val title = name ?: kind
            val sub = joinNonEmpty(if (name != null) kind else null, hours, phone, street)
            return hit(title, sub, Icons.Filled.LocalHospital, 0xFFDC2626L, 0, namedBonus = if (name != null) 4.0 else 0.0)
        }
        v("office")?.let {
            val kind = "مكتب / شركة"
            val title = name ?: kind
            val sub = joinNonEmpty(if (name != null) kind else null, hours, phone, street)
            return hit(title, sub, Icons.Filled.Apartment, 0xFF2563EBL, 0, namedBonus = if (name != null) 3.5 else 0.0)
        }
        v("craft")?.let {
            val kind = "ورشة / حرفة"
            val title = name ?: kind
            val sub = joinNonEmpty(if (name != null) kind else null, hours, phone, street)
            return hit(title, sub, Icons.Filled.Construction, 0xFFD97706L, 0, namedBonus = if (name != null) 3.5 else 0.0)
        }
        v("tourism")?.let { to ->
            val kind = when (to) {
                "camp_site" -> "مخيم"
                "hotel", "motel" -> "فندق"
                "attraction" -> "معلم سياحي"
                "viewpoint" -> "إطلالة"
                else -> "معلم سياحي"
            }
            val icon = if (to == "camp_site" || to == "caravan_site") Icons.Filled.HolidayVillage else Icons.Filled.Attractions
            return hit(name ?: kind, joinNonEmpty(if (name != null) kind else null, hours, phone), icon, 0xFF0D9488, 0, namedBonus = if (name != null) 3.5 else 0.0)
        }
        v("natural")?.let { na ->
            val kind = naturalLabels[na] ?: "معلم طبيعي"
            val ele = v("ele")?.let { "ارتفاع $it م" }
            val icon = if (na == "water" || na == "spring") Icons.Filled.Water else Icons.Filled.Terrain
            return hit(name ?: kind, joinNonEmpty(if (name != null) kind else null, ele), icon, 0xFF15803D, if (isNode) 1 else 4, namedBonus = if (name != null) 2.0 else 0.0)
        }
        v("barrier")?.let { return hit(name ?: "حاجز", if (name != null) "حاجز" else null, Icons.Filled.Fence, 0xFF78716C, 2) }
        v("aeroway")?.let { return hit(name ?: "مطار / منشأة جوية", joinNonEmpty(if (name != null) "منشأة جوية" else null, v("iata")), Icons.Filled.Flight, 0xFF4F46E5, 1) }
        v("railway")?.let { return hit(name ?: "سكة حديد", if (name != null) "سكة حديد" else null, Icons.Filled.Train, 0xFF4F46E5, 2) }
        v("building")?.let { bu ->
            val kind = buildingLabels[bu] ?: "مبنى"
            val icon = if (bu in setOf("apartments", "commercial", "office")) Icons.Filled.Apartment else Icons.Filled.Home
            if (name == null) return null // Skip unnamed bare building footprints so shops/streets win
            return hit(name, joinNonEmpty(kind, street, hours, phone), icon, 0xFF64748B, 1, namedBonus = 2.0)
        }
        v("highway")?.let { hw ->
            val ms = v("maxspeed")?.let { "السرعة المسموحة $it" }
            val isCam = hw == "speed_camera"
            val kind = highwayLabels[hw] ?: "طريق"
            return hit(
                if (isCam) kind else (name ?: kind),
                joinNonEmpty(if (!isCam && name != null) kind else name, v("ref"), ms),
                if (isCam) Icons.Filled.Videocam else if (isNode) Icons.Filled.Traffic else Icons.Filled.AddRoad,
                if (isCam) 0xFFDC2626 else 0xFF475569,
                if (isCam) 0 else 3
            )
        }
        v("waterway")?.let { return hit(name ?: "وادي / مجرى مائي", if (name != null) "وادي / مجرى مائي" else null, Icons.Filled.Water, 0xFF0284C7, 3) }
        v("leisure")?.let { return hit(name ?: "حديقة / ترفيه", joinNonEmpty(if (name != null) "حديقة / ترفيه" else null, hours), Icons.Filled.Park, 0xFF65A30D, 2, namedBonus = if (name != null) 2.0 else 0.0) }
        v("landuse")?.let { return if (name != null) hit(name, "منطقة", Icons.Filled.Landscape, 0xFF84A04B, 4) else null }
        if (v("boundary") == "protected_area") return hit(name ?: "محمية", if (name != null) "محمية طبيعية" else null, Icons.Filled.Park, 0xFF16A34A, 4)
        // Catch-all for any named OSM feature not matching the specific keys above
        if (name != null) {
            return hit(name, joinNonEmpty(street, hours, phone) ?: "معلم على الخريطة", Icons.Filled.Place, 0xFF2563EBL, 1, namedBonus = 1.5)
        }
        return null
    }
}

/**
 * High-precision Road Speed Limit & Saher camera lookup via Overpass.
 * Matches the EXACT road segment the car is driving on using perpendicular distance,
 * travel heading alignment, one-way carriageway direction, road-class consistency
 * (prevents nearby 60 km/h frontage/service roads from overriding 80/100/120 km/h arteries),
 * directional maxspeed:forward/backward tags, and accurate Saudi statutory defaults.
 */
object SpeedLookup {
    data class SpeedData(
        val limit: Int?,
        val cameras: List<Pair<Double, Double>>,
        val roadName: String = "",
        val fromCache: Boolean = false,
        val snappedLat: Double? = null,
        val snappedLng: Double? = null,
        val snappedBearing: Double? = null,
        val snappedDistM: Double = Double.POSITIVE_INFINITY,
        val highway: String = ""
    )

    private data class CachedWay(
        val id: Long,
        val highway: String,
        val name: String,
        val ref: String,
        val oneway: String,
        val lanes: Int,
        val isDual: Boolean,
        val isBridgeOrTunnel: Boolean,
        val isServiceNamed: Boolean,
        val maxspeed: Int?,
        val maxspeedFwd: Int?,
        val maxspeedBwd: Int?,
        val advisory: Int?,
        val pts: List<Pair<Double, Double>>,
        val minLat: Double,
        val maxLat: Double,
        val minLng: Double,
        val maxLng: Double
    )

    private data class CorridorCache(
        val centerLat: Double,
        val centerLng: Double,
        val fetchedAtMs: Long,
        val ways: List<CachedWay>,
        val cameras: List<Pair<Double, Double>>
    )

    private val DRIVABLE_HIGHWAYS = setOf(
        "motorway", "motorway_link", "trunk", "trunk_link",
        "primary", "primary_link", "secondary", "secondary_link",
        "tertiary", "tertiary_link", "unclassified", "residential",
        "living_street", "service"
    )

    private val MAIN_ARTERIES = setOf("motorway", "trunk", "primary", "secondary")
    private val EXPRESSWAYS = setOf("motorway", "trunk")
    private val LINK_RAMPS = setOf("motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link")
    private val SIDE_OR_SERVICE = setOf("service", "living_street", "residential")

    private const val CACHE_RADIUS_M = 1100
    private const val CACHE_VALID_MOVE_M = 480.0
    private const val CACHE_TTL_MS = 240_000L

    @Volatile private var cache: CorridorCache? = null
    @Volatile private var fetchInFlight = false
    @Volatile private var lastFailedFetchAtMs = 0L

    private val lock = Any()
    private var lastWayId: Long = -1L
    private var lastRoadName: String = ""
    private var lastRoadRef: String = ""
    private var lastHighway: String = ""
    private var lastLimit: Int? = null
    private var lastMatchAtMs: Long = 0L
    private var lastHeadingDeg: Double = -1.0
    private var pendingSwitchLimit: Int? = null
    private var pendingSwitchCount: Int = 0
    private var consecutiveOffRoadCount: Int = 0

    private fun angleDiffDeg(a: Double, b: Double): Double =
        abs(((a - b) % 360.0 + 540.0) % 360.0 - 180.0)

    private fun isServiceRoadName(name: String): Boolean {
        if (name.isBlank()) return false
        val l = name.lowercase(Locale.US)
        return "الفرعي" in name || "فرعي" in name || "خدمة" in name || "الخدمة" in name ||
            "service" in l || "frontage" in l
    }

    private fun normalizeRoadKey(name: String): String =
        name.trim()
            .replace("طريق ", "")
            .replace("شارع ", "")
            .replace("الفرعي", "")
            .replace("فرعي", "")
            .replace("  ", " ")
            .trim()
            .lowercase(Locale.US)

    private fun parseSpeedVal(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().lowercase(Locale.US)
        when (s) {
            "sa:motorway", "motorway" -> return 120
            "sa:trunk", "trunk" -> return 100
            "sa:rural", "rural" -> return 100
            "sa:urban", "urban" -> return 80
            "none", "signals", "variable" -> return null
        }
        val n = Regex("\\d+").find(s)?.value?.toIntOrNull() ?: return null
        val kmh = if ("mph" in s) (n * 1.609).roundToInt() else n
        return kmh.takeIf { it in 20..160 }
    }

    /** Calibrated Saudi Traffic Directorate (المرور السعودي) statutory road defaults when OSM lacks explicit maxspeed. */
    private fun saudiDefaultLimit(w: CachedWay): Int? {
        if (w.isServiceNamed && w.highway !in EXPRESSWAYS) {
            return when (w.highway) {
                "primary", "secondary" -> 70
                else -> 60
            }
        }
        return when (w.highway) {
            "motorway" -> 120
            "motorway_link" -> 80
            "trunk" -> when {
                w.isServiceNamed -> 80
                w.lanes >= 4 && w.isDual -> 110
                else -> 100
            }
            "trunk_link" -> 70
            "primary" -> when {
                w.lanes >= 3 && w.isDual -> 90
                w.isDual || w.lanes >= 2 -> 80
                else -> 70
            }
            "primary_link" -> 60
            "secondary" -> when {
                w.lanes >= 3 && w.isDual -> 80
                w.lanes >= 2 || w.isDual -> 70
                else -> 60
            }
            "secondary_link" -> 60
            "tertiary" -> 60
            "tertiary_link" -> 50
            "unclassified" -> 60
            "residential" -> 45
            "service" -> 40
            "living_street" -> 30
            else -> null
        }
    }

    /** Returns true if our local 1,100m road corridor covers (lat, lng) cleanly without a network call. */
    fun hasFreshCacheFor(lat: Double, lng: Double): Boolean {
        val c = cache ?: return false
        val age = System.currentTimeMillis() - c.fetchedAtMs
        return age <= CACHE_TTL_MS && GeoMath.meters(lat, lng, c.centerLat, c.centerLng) <= CACHE_VALID_MOVE_M
    }

    /** Instant (< 1 ms) local road-corridor speed & road-centerline matching using cached OSM road geometries. */
    fun matchCached(
        lat: Double,
        lng: Double,
        headingDeg: Double? = null,
        speedKmh: Int = 0,
        activeRouteRoadName: String? = null
    ): SpeedData? {
        val c = cache ?: return null
        if (GeoMath.meters(lat, lng, c.centerLat, c.centerLng) > CACHE_RADIUS_M - 60.0) return null
        return matchAgainst(c, lat, lng, headingDeg, speedKmh, fromCache = true, activeRouteRoadName = activeRouteRoadName)
    }

    /**
     * Fetches the surrounding 1,100m road network (projected 350m ahead at highway speeds) + 2.5km speed cameras
     * via fast parallel Overpass mirror racing (< 1.5s), then runs directional + continuity speed-limit matching.
     */
    suspend fun query(
        lat: Double,
        lng: Double,
        headingDeg: Double? = null,
        speedKmh: Int = 0,
        activeRouteRoadName: String? = null
    ): SpeedData? = withContext(Dispatchers.IO) {
        val cur = cache
        val now = System.currentTimeMillis()
        val needsRefresh = cur == null ||
            now - cur.fetchedAtMs > CACHE_TTL_MS ||
            GeoMath.meters(lat, lng, cur.centerLat, cur.centerLng) > CACHE_VALID_MOVE_M

        if (needsRefresh && !fetchInFlight && now - lastFailedFetchAtMs > 3_500L) {
            fetchInFlight = true
            try {
                val (fetchLat, fetchLng) = if (headingDeg != null && headingDeg in 0.0..360.0 && speedKmh >= 40) {
                    GeoMath.movePoint(lat, lng, headingDeg, 350.0)
                } else {
                    lat to lng
                }
                val q = "[out:json][timeout:8];(" +
                    """way(around:$CACHE_RADIUS_M,$fetchLat,$fetchLng)["highway"~"^(motorway|motorway_link|trunk|trunk_link|primary|primary_link|secondary|secondary_link|tertiary|tertiary_link|unclassified|residential|living_street|service)$"];""" +
                    """node(around:2500,$fetchLat,$fetchLng)["highway"="speed_camera"];""" +
                    ");out body geom;"
                val data = raceOverpassFast(q, timeoutMs = 4_800L)
                if (data != null) {
                    val parsed = parseCorridor(fetchLat, fetchLng, data)
                    if (parsed != null) {
                        cache = parsed
                    }
                } else {
                    lastFailedFetchAtMs = System.currentTimeMillis()
                }
            } finally {
                fetchInFlight = false
            }
        }

        val activeCache = cache ?: return@withContext null
        if (GeoMath.meters(lat, lng, activeCache.centerLat, activeCache.centerLng) > CACHE_RADIUS_M + 80.0) {
            return@withContext null
        }
        matchAgainst(activeCache, lat, lng, headingDeg, speedKmh, fromCache = !needsRefresh, activeRouteRoadName = activeRouteRoadName)
    }

    private fun parseCorridor(centerLat: Double, centerLng: Double, data: JSONObject): CorridorCache? {
        val els = data.optJSONArray("elements") ?: return null
        val rawWays = ArrayList<CachedWay>(els.length())
        val cams = ArrayList<Pair<Double, Double>>()

        for (i in 0 until els.length()) {
            val m = els.optJSONObject(i) ?: continue
            val type = m.optString("type")
            val tags = m.optJSONObject("tags") ?: continue

            if (type == "node" && tags.optString("highway") == "speed_camera") {
                cams.add(m.getDouble("lat") to m.getDouble("lon"))
                continue
            }
            if (type != "way") continue
            val hw = tags.optString("highway").lowercase(Locale.US)
            if (hw !in DRIVABLE_HIGHWAYS) continue

            val geom = m.optJSONArray("geometry") ?: continue
            if (geom.length() < 2) continue

            val pts = ArrayList<Pair<Double, Double>>(geom.length())
            var minLa = Double.POSITIVE_INFINITY
            var maxLa = Double.NEGATIVE_INFINITY
            var minLo = Double.POSITIVE_INFINITY
            var maxLo = Double.NEGATIVE_INFINITY
            for (k in 0 until geom.length()) {
                val p = geom.getJSONObject(k)
                val la = p.getDouble("lat")
                val lo = p.getDouble("lon")
                pts.add(la to lo)
                if (la < minLa) minLa = la
                if (la > maxLa) maxLa = la
                if (lo < minLo) minLo = lo
                if (lo > maxLo) maxLo = lo
            }

            val oneway = tags.optString("oneway").lowercase(Locale.US)
            val lanes = tags.optString("lanes").toIntOrNull()
                ?: tags.optString("lanes:forward").toIntOrNull()
                ?: 0
            val isDual = tags.optString("dual_carriageway") == "yes" ||
                hw == "motorway" ||
                ((oneway == "yes" || oneway == "1") && (lanes >= 2 || hw in setOf("trunk", "primary")))
            val layerInt = tags.optString("layer").toIntOrNull() ?: 0
            val isBridgeOrTunnel = tags.optString("bridge").equals("yes", true) ||
                tags.optString("tunnel").equals("yes", true) ||
                layerInt != 0
            val roadName = tags.optString("name:ar").ifBlank { tags.optString("name") }

            rawWays.add(
                CachedWay(
                    id = m.optLong("id", -1L),
                    highway = hw,
                    name = roadName,
                    ref = tags.optString("ref").trim(),
                    oneway = oneway,
                    lanes = lanes,
                    isDual = isDual,
                    isBridgeOrTunnel = isBridgeOrTunnel,
                    isServiceNamed = isServiceRoadName(roadName),
                    maxspeed = parseSpeedVal(tags.optString("maxspeed")),
                    maxspeedFwd = parseSpeedVal(tags.optString("maxspeed:forward")),
                    maxspeedBwd = parseSpeedVal(tags.optString("maxspeed:backward")),
                    advisory = parseSpeedVal(tags.optString("maxspeed:advisory"))
                        ?: parseSpeedVal(tags.optString("maxspeed:variable")),
                    pts = pts,
                    minLat = minLa,
                    maxLat = maxLa,
                    minLng = minLo,
                    maxLng = maxLo
                )
            )
        }

        // Corridor consensus: propagate verified explicit maxspeed across untagged sibling segments
        // of the exact same (highway, isServiceNamed, name/ref) so an untagged 200m bridge segment
        // on a 100 km/h Ring Road doesn't drop to 80!
        val consensusByKey = HashMap<String, Int>()
        for (w in rawWays) {
            val sp = w.maxspeed ?: w.maxspeedFwd ?: w.maxspeedBwd ?: continue
            if (w.highway == "motorway" && sp < 80) continue
            if (w.highway == "trunk" && sp < 60) continue
            val keys = buildList {
                if (w.name.isNotBlank()) add("${w.highway}|${w.isServiceNamed}|n:${w.name}")
                if (w.ref.isNotBlank()) add("${w.highway}|${w.isServiceNamed}|r:${w.ref}")
            }
            for (k in keys) {
                val cur = consensusByKey[k]
                if (cur == null || sp > cur) consensusByKey[k] = sp
            }
        }
        val ways = if (consensusByKey.isEmpty()) {
            rawWays
        } else {
            rawWays.map { w ->
                if (w.maxspeed != null || w.maxspeedFwd != null || w.maxspeedBwd != null) {
                    w
                } else {
                    val inherited = (if (w.name.isNotBlank()) consensusByKey["${w.highway}|${w.isServiceNamed}|n:${w.name}"] else null)
                        ?: (if (w.ref.isNotBlank()) consensusByKey["${w.highway}|${w.isServiceNamed}|r:${w.ref}"] else null)
                    if (inherited != null) w.copy(maxspeed = inherited) else w
                }
            }
        }

        return CorridorCache(
            centerLat = centerLat,
            centerLng = centerLng,
            fetchedAtMs = System.currentTimeMillis(),
            ways = ways,
            cameras = cams
        )
    }

    private fun matchAgainst(
        corridor: CorridorCache,
        lat: Double,
        lng: Double,
        headingDeg: Double?,
        speedKmh: Int,
        fromCache: Boolean,
        activeRouteRoadName: String? = null
    ): SpeedData {
        val now = System.currentTimeMillis()
        val hasHeading = headingDeg != null && headingDeg in 0.0..360.0 && speedKmh >= 6
        val routeNameTrim = activeRouteRoadName?.trim().orEmpty()
        val routeIsService = isServiceRoadName(routeNameTrim)
        val routeNormKey = normalizeRoadKey(routeNameTrim)

        val prevWayId: Long
        val prevRoadName: String
        val prevRoadRef: String
        val prevHighway: String
        val prevLimit: Int?
        val prevFresh: Boolean
        val clearlyTurned: Boolean
        synchronized(lock) {
            prevWayId = lastWayId
            prevRoadName = lastRoadName
            prevRoadRef = lastRoadRef
            prevHighway = lastHighway
            prevLimit = lastLimit
            prevFresh = now - lastMatchAtMs <= 30_000L
            clearlyTurned = hasHeading && lastHeadingDeg >= 0.0 &&
                angleDiffDeg(headingDeg, lastHeadingDeg) >= 26.0
        }

        var hasAlignedExpresswayNearby = false
        var hasAlignedArteryNearby = false
        var prevRoadMinDist = Double.POSITIVE_INFINITY

        data class Candidate(
            val way: CachedWay,
            val distM: Double,
            val projLat: Double,
            val projLng: Double,
            val segBearing: Double,
            val travelingForward: Boolean,
            val alignDiff: Double,
            val wrongWay: Boolean
        )

        val candidates = ArrayList<Candidate>(12)
        val padDeg = 0.00055 // ~60m quick bounding-box pre-filter
        val cosLat = kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.1)
        val mPerDegLat = 111_320.0
        val mPerDegLng = 111_320.0 * cosLat

        for (w in corridor.ways) {
            if (lat < w.minLat - padDeg || lat > w.maxLat + padDeg ||
                lng < w.minLng - padDeg || lng > w.maxLng + padDeg
            ) continue

            var minDistM = Double.POSITIVE_INFINITY
            var projLat = lat
            var projLng = lng
            var segBearing = 0.0
            for (k in 0 until w.pts.size - 1) {
                val a = w.pts[k]
                val b = w.pts[k + 1]
                val ax = (a.second - lng) * mPerDegLng
                val ay = (a.first - lat) * mPerDegLat
                val bx = (b.second - lng) * mPerDegLng
                val by = (b.first - lat) * mPerDegLat
                val dx = bx - ax
                val dy = by - ay
                val len2 = dx * dx + dy * dy
                val t = if (len2 > 1e-6) (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0) else 0.0
                val px = ax + t * dx
                val py = ay + t * dy
                val d = kotlin.math.sqrt(px * px + py * py)
                if (d < minDistM) {
                    minDistM = d
                    projLat = a.first + t * (b.first - a.first)
                    projLng = a.second + t * (b.second - a.second)
                    segBearing = GeoMath.bearing(a.first, a.second, b.first, b.second)
                }
            }
            if (minDistM > 44.0) continue

            val isImplicitOneway = w.highway == "motorway" || w.highway == "motorway_link"
            val isFwdOneway = w.oneway == "yes" || w.oneway == "1" || (isImplicitOneway && w.oneway != "no" && w.oneway != "-1")
            val isRevOneway = w.oneway == "-1"

            var travelingForward = true
            var alignDiff = 0.0
            var wrongWay = false

            if (hasHeading) {
                val fwdDiff = angleDiffDeg(headingDeg, segBearing)
                val revDiff = angleDiffDeg(headingDeg, (segBearing + 180.0) % 360.0)
                travelingForward = fwdDiff <= revDiff
                when {
                    isFwdOneway -> {
                        alignDiff = fwdDiff
                        wrongWay = fwdDiff > 95.0
                    }
                    isRevOneway -> {
                        alignDiff = revDiff
                        wrongWay = revDiff > 95.0
                    }
                    else -> {
                        alignDiff = minOf(fwdDiff, revDiff)
                    }
                }
            }

            if (minDistM <= 30.0 && (!hasHeading || alignDiff <= 32.0)) {
                if (w.highway in EXPRESSWAYS && !w.isServiceNamed) hasAlignedExpresswayNearby = true
                if (w.highway in MAIN_ARTERIES && !w.isServiceNamed) hasAlignedArteryNearby = true
            }
            val isSamePrev = prevFresh && (
                w.id == prevWayId ||
                    (prevRoadRef.isNotEmpty() && w.ref == prevRoadRef) ||
                    (prevRoadName.isNotEmpty() && w.name == prevRoadName)
                )
            if (isSamePrev && minDistM < prevRoadMinDist) {
                prevRoadMinDist = minDistM
            }

            candidates.add(Candidate(w, minDistM, projLat, projLng, segBearing, travelingForward, alignDiff, wrongWay))
        }

        if (candidates.isEmpty()) {
            synchronized(lock) {
                consecutiveOffRoadCount++
                if (consecutiveOffRoadCount >= 2) {
                    lastLimit = null
                    lastWayId = -1L
                }
            }
            return SpeedData(null, corridor.cameras, "", fromCache)
        }
        synchronized(lock) { consecutiveOffRoadCount = 0 }

        var bestScore = Double.POSITIVE_INFINITY
        var bestCand: Candidate? = null
        var bestLimit: Int? = null

        for (c in candidates) {
            val w = c.way
            var score = c.distM

            // 1. Directional & Cross-Street Scoring
            if (hasHeading) {
                if (c.wrongWay) {
                    score += 110.0
                } else {
                    score += when {
                        c.alignDiff <= 16.0 -> -8.0
                        c.alignDiff <= 30.0 -> -2.0
                        c.alignDiff <= 48.0 -> 16.0
                        c.alignDiff <= 68.0 -> 46.0
                        else -> 85.0
                    }
                    if (w.isBridgeOrTunnel && c.alignDiff > 35.0) {
                        score += 40.0
                    }
                }
            }

            // 2. Active Navigation Route Name Lock (keeps Ring Road main carriageway locked even in 10 km/h traffic!)
            if (routeNormKey.isNotEmpty() && !c.wrongWay && c.distM <= 34.0) {
                val candNorm = normalizeRoadKey(w.name)
                val exactMatch = w.name.isNotBlank() && (w.name == routeNameTrim || (candNorm == routeNormKey && w.isServiceNamed == routeIsService))
                if (exactMatch) {
                    score -= 16.0
                } else if (!routeIsService && (w.isServiceNamed || w.highway in SIDE_OR_SERVICE)) {
                    score += 24.0
                }
            }

            // 3. Road-Continuity Hysteresis (prevents parallel service road from hijacking main Ring Road in slow traffic!)
            val isSameRoad = prevFresh && (
                w.id == prevWayId ||
                    (prevRoadRef.isNotEmpty() && w.ref == prevRoadRef) ||
                    (prevRoadName.isNotEmpty() && w.name == prevRoadName)
                )
            if (isSameRoad && !c.wrongWay && c.distM <= 26.0) {
                score -= if (speedKmh >= 55) 10.5 else 7.5
            } else if (prevFresh && !clearlyTurned && prevHighway in EXPRESSWAYS && prevRoadMinDist <= 28.0) {
                // Even at 10-40 km/h Ring Road congestion, don't jump off an expressway onto a parallel frontage/service road!
                if (w.isServiceNamed || w.highway in SIDE_OR_SERVICE || w.highway == "tertiary" || w.highway == "unclassified" || w.highway in LINK_RAMPS) {
                    score += 26.0
                }
            } else if (prevFresh && !clearlyTurned && prevHighway in MAIN_ARTERIES && prevRoadMinDist <= 22.0 && speedKmh >= 45) {
                if (w.isServiceNamed || w.highway in SIDE_OR_SERVICE || w.highway == "tertiary" || w.highway == "unclassified" || w.highway in LINK_RAMPS) {
                    score += 20.0
                }
            }

            // 4. Speed-Plausibility & Parallel Frontage/Service Road Rejection
            if (speedKmh >= 85) {
                if (w.highway in EXPRESSWAYS && !w.isServiceNamed && c.distM <= 30.0 && (!hasHeading || c.alignDiff <= 28.0)) {
                    score -= 12.0
                } else if (hasAlignedExpresswayNearby && (w.highway !in EXPRESSWAYS || w.isServiceNamed)) {
                    score += 30.0
                }
            }
            if (speedKmh >= 65) {
                if (w.highway in SIDE_OR_SERVICE || w.isServiceNamed) score += 45.0
                else if (w.highway in LINK_RAMPS && hasAlignedArteryNearby) score += 22.0
                else if (w.highway in setOf("tertiary", "unclassified") && hasAlignedArteryNearby) score += 26.0
                else if (w.highway in MAIN_ARTERIES && c.distM <= 26.0) score -= 7.5
            } else if (speedKmh >= 45) {
                if ((w.highway in SIDE_OR_SERVICE || w.isServiceNamed) && hasAlignedArteryNearby) score += 24.0
                else if (w.highway in MAIN_ARTERIES && !w.isServiceNamed && c.distM <= 22.0) score -= 4.5
            }

            // 5. Resolve explicit directional maxspeed -> maxspeed -> advisory -> Saudi statutory default
            val explicitDir = if (c.travelingForward) w.maxspeedFwd else w.maxspeedBwd
            val explicit = explicitDir ?: w.maxspeed
            val sanitizedExplicit = when {
                explicit == null -> null
                w.highway == "motorway" && explicit < 80 -> null
                w.highway == "trunk" && !w.isServiceNamed && explicit < 60 -> null
                else -> explicit
            }
            val resolvedLimit = sanitizedExplicit ?: w.advisory ?: saudiDefaultLimit(w) ?: continue

            if (score < bestScore) {
                bestScore = score
                bestCand = c
                bestLimit = resolvedLimit
            }
        }

        val winner = bestCand ?: return SpeedData(null, corridor.cameras, "", fromCache)
        val rawLimit = bestLimit ?: return SpeedData(null, corridor.cameras, "", fromCache)

        // 6. Temporal anti-glitch lock: confirm sudden straightaway limit jumps across 2 consecutive ticks
        val confirmedLimit: Int
        synchronized(lock) {
            val isSuddenStraightSwitch = prevFresh &&
                prevLimit != null &&
                rawLimit != prevLimit &&
                !clearlyTurned &&
                prevRoadMinDist <= 26.0 &&
                winner.way.id != prevWayId &&
                abs(rawLimit - prevLimit) >= 20

            if (isSuddenStraightSwitch) {
                if (pendingSwitchLimit == rawLimit) {
                    pendingSwitchCount++
                } else {
                    pendingSwitchLimit = rawLimit
                    pendingSwitchCount = 1
                }
                if (pendingSwitchCount >= 2) {
                    confirmedLimit = rawLimit
                    lastWayId = winner.way.id
                    lastRoadName = winner.way.name
                    lastRoadRef = winner.way.ref
                    lastHighway = winner.way.highway
                    lastLimit = rawLimit
                    lastMatchAtMs = now
                    if (hasHeading) lastHeadingDeg = headingDeg
                    pendingSwitchLimit = null
                    pendingSwitchCount = 0
                } else {
                    confirmedLimit = prevLimit!!
                }
            } else {
                confirmedLimit = rawLimit
                lastWayId = winner.way.id
                lastRoadName = winner.way.name
                lastRoadRef = winner.way.ref
                lastHighway = winner.way.highway
                lastLimit = rawLimit
                lastMatchAtMs = now
                if (hasHeading) lastHeadingDeg = headingDeg
                pendingSwitchLimit = null
                pendingSwitchCount = 0
            }
        }

        val orientedBearing = if (winner.travelingForward) winner.segBearing else (winner.segBearing + 180.0) % 360.0
        return SpeedData(
            limit = confirmedLimit,
            cameras = corridor.cameras,
            roadName = winner.way.name,
            fromCache = fromCache,
            snappedLat = winner.projLat,
            snappedLng = winner.projLng,
            snappedBearing = orientedBearing,
            snappedDistM = winner.distM,
            highway = winner.way.highway
        )
    }
}
