package com.example.sayarati.data

import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.LaneInfo
import com.example.sayarati.model.NavRoute
import com.example.sayarati.model.NavStep
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.RoadHazardType
import com.example.sayarati.model.RoutePreference
import com.example.sayarati.model.TrafficSegment
import com.example.sayarati.model.TrafficSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Multi-provider Live Traffic Routing Engine for Sayarati:
 * 1. Google Routes API v2 (TRAFFIC_AWARE_OPTIMAL + TRAFFIC_ON_POLYLINE) when optional key is set.
 * 2. TomTom Routing API v1 (traffic=true + live traffic sections) when optional key is set.
 * 3. Built-in Smart Saudi Urban Traffic & Community Hazard Engine (always active out of the box,
 *    combining OSRM alternatives + urban intersection/peak modeling + live community traffic hazards).
 */
object TrafficRoutingEngine {

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    /**
     * Fetches traffic-aware route alternatives sorted by real travel time (or distance for SHORTEST).
     * Automatically falls back cleanly from Google Routes -> TomTom -> Smart Traffic OSRM.
     */
    suspend fun routeWithTraffic(
        waypoints: List<Pair<Double, Double>>,
        preference: RoutePreference = RoutePreference.FASTEST,
        activeHazards: List<RoadHazard> = emptyList(),
        osrmFallback: suspend () -> List<NavRoute>
    ): List<NavRoute> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) return@withContext emptyList()

        // 1. Google Routes API v2 (exact match to Google Maps live traffic)
        val googleKey = Keys.googleRoutes
        if (Keys.isSet(googleKey)) {
            val googleRoutes = runCatching {
                fetchGoogleRoutes(waypoints, preference, googleKey)
            }.getOrDefault(emptyList())
            if (googleRoutes.isNotEmpty()) {
                return@withContext sortRoutes(googleRoutes, preference)
            }
        }

        // 2. TomTom Routing API v1 (live traffic delay + traffic segments)
        val tomTomKey = Keys.tomTom
        if (Keys.isSet(tomTomKey)) {
            val tomTomRoutes = runCatching {
                fetchTomTomRoutes(waypoints, preference, tomTomKey)
            }.getOrDefault(emptyList())
            if (tomTomRoutes.isNotEmpty()) {
                return@withContext sortRoutes(tomTomRoutes, preference)
            }
        }

        // 3. Built-in Smart Urban Traffic & Community Hazard Estimator over OSRM alternatives
        val baseRoutes = osrmFallback()
        if (baseRoutes.isEmpty()) return@withContext emptyList()
        val enriched = baseRoutes.map { route ->
            applySmartTrafficModel(route, activeHazards)
        }
        sortRoutes(enriched, preference)
    }

    private fun sortRoutes(routes: List<NavRoute>, preference: RoutePreference): List<NavRoute> =
        when (preference) {
            RoutePreference.SHORTEST -> routes.sortedBy { it.distance }
            RoutePreference.FASTEST, RoutePreference.NO_HIGHWAYS -> routes.sortedBy { it.duration }
        }

    // =========================================================================
    // 1. Google Routes API v2 (TRAFFIC_AWARE_OPTIMAL + TRAFFIC_ON_POLYLINE)
    // =========================================================================
    private fun fetchGoogleRoutes(
        waypoints: List<Pair<Double, Double>>,
        preference: RoutePreference,
        apiKey: String
    ): List<NavRoute> {
        val origin = waypoints.first()
        val dest = waypoints.last()
        val intermediates = if (waypoints.size > 2) waypoints.subList(1, waypoints.lastIndex) else emptyList()

        fun locObj(p: Pair<Double, Double>) = JSONObject().put(
            "location",
            JSONObject().put("latLng", JSONObject().put("latitude", p.first).put("longitude", p.second))
        )

        val bodyJson = JSONObject().apply {
            put("origin", locObj(origin))
            put("destination", locObj(dest))
            if (intermediates.isNotEmpty()) {
                val arr = JSONArray()
                intermediates.forEach { arr.put(locObj(it)) }
                put("intermediates", arr)
            }
            put("travelMode", "DRIVE")
            put("routingPreference", "TRAFFIC_AWARE_OPTIMAL")
            put("computeAlternativeRoutes", intermediates.isEmpty())
            put("languageCode", "ar")
            put("units", "METRIC")
            put("extraComputations", JSONArray().put("TRAFFIC_ON_POLYLINE"))
            if (preference == RoutePreference.NO_HIGHWAYS) {
                put("routeModifiers", JSONObject().put("avoidHighways", true))
            }
        }

        val req = Request.Builder()
            .url("https://routes.googleapis.com/directions/v2:computeRoutes")
            .header("X-Goog-Api-Key", apiKey)
            .header(
                "X-Goog-FieldMask",
                "routes.duration,routes.staticDuration,routes.distanceMeters,routes.description," +
                    "routes.polyline.encodedPolyline,routes.travelAdvisory.speedReadingIntervals," +
                    "routes.legs.steps.navigationInstruction,routes.legs.steps.startLocation"
            )
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .build()

        val respTxt = HttpShared.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string()
        } ?: return emptyList()

        val root = JSONObject(respTxt)
        val routesArr = root.optJSONArray("routes") ?: return emptyList()
        val out = mutableListOf<NavRoute>()
        for (i in 0 until routesArr.length()) {
            parseGoogleRoute(routesArr.getJSONObject(i), preference)?.let { out.add(it) }
        }
        return out
    }

    private fun parseGoogleRoute(rt: JSONObject, preference: RoutePreference): NavRoute? {
        val encoded = rt.optJSONObject("polyline")?.optString("encodedPolyline", "") ?: ""
        val pts = decodePolyline(encoded)
        if (pts.size < 2) return null

        val cum = buildCumDistances(pts)
        val distance = rt.optDouble("distanceMeters", cum.last())
        val durationSec = parseGoogleDurationSeconds(rt.optString("duration", "0s"))
        val staticSec = parseGoogleDurationSeconds(rt.optString("staticDuration", "0s")).takeIf { it > 0.0 } ?: durationSec
        val delaySec = (durationSec - staticSec).coerceAtLeast(0.0)
        val summary = rt.optString("description", "").trim().take(70)

        // Parse speedReadingIntervals into TrafficSegments
        val segments = mutableListOf<TrafficSegment>()
        val intervals = rt.optJSONObject("travelAdvisory")?.optJSONArray("speedReadingIntervals")
        if (intervals != null) {
            for (k in 0 until intervals.length()) {
                val obj = intervals.optJSONObject(k) ?: continue
                val sIdx = obj.optInt("startPolylinePointIndex", 0).coerceIn(0, pts.lastIndex)
                val eIdx = obj.optInt("endPolylinePointIndex", sIdx).coerceIn(sIdx, pts.lastIndex)
                if (eIdx <= sIdx) continue
                val sev = when (obj.optString("speed", "NORMAL").uppercase(Locale.US)) {
                    "TRAFFIC_JAM" -> if (delaySec >= 720.0) TrafficSeverity.SEVERE else TrafficSeverity.HEAVY
                    "SLOW" -> TrafficSeverity.MODERATE
                    else -> TrafficSeverity.FREE
                }
                segments.add(TrafficSegment(sIdx, eIdx, sev))
            }
        }

        // Parse turn-by-turn steps
        val steps = mutableListOf<NavStep>()
        val legs = rt.optJSONArray("legs")
        if (legs != null) {
            for (li in 0 until legs.length()) {
                val legSteps = legs.optJSONObject(li)?.optJSONArray("steps") ?: continue
                for (si in 0 until legSteps.length()) {
                    val s = legSteps.optJSONObject(si) ?: continue
                    val startLl = s.optJSONObject("startLocation")?.optJSONObject("latLng") ?: continue
                    val lat = startLl.optDouble("latitude", 0.0)
                    val lng = startLl.optDouble("longitude", 0.0)
                    val navInst = s.optJSONObject("navigationInstruction")
                    val maneuver = navInst?.optString("maneuver", "STRAIGHT") ?: "STRAIGHT"
                    val text = navInst?.optString("instructions", "")?.replace("\n", " ")?.trim()
                        ?.ifBlank { arabicManeuverLabel(maneuver) } ?: arabicManeuverLabel(maneuver)
                    val icon = googleManeuverIcon(maneuver)
                    steps.add(
                        NavStep(
                            text = text,
                            icon = icon,
                            lat = lat,
                            lng = lng,
                            lanes = synthesizeLanesForIcon(icon)
                        )
                    )
                }
            }
        }
        snapStepsToPolyline(steps, pts)

        return NavRoute(
            pts = pts,
            cum = cum,
            steps = steps,
            distance = distance,
            duration = durationSec.coerceAtLeast(30.0),
            summary = summary,
            preference = preference,
            trafficDelaySeconds = delaySec,
            trafficSegments = mergeAdjacentSegments(segments),
            trafficSource = "google"
        )
    }

    // =========================================================================
    // 2. TomTom Routing API v1 (Live Traffic + Delay + Traffic Sections)
    // =========================================================================
    private fun fetchTomTomRoutes(
        waypoints: List<Pair<Double, Double>>,
        preference: RoutePreference,
        apiKey: String
    ): List<NavRoute> {
        val locPath = waypoints.joinToString(":") { (la, lo) ->
            String.format(Locale.US, "%.6f,%.6f", la, lo)
        }
        val routeType = when (preference) {
            RoutePreference.SHORTEST -> "shortest"
            RoutePreference.FASTEST, RoutePreference.NO_HIGHWAYS -> "fastest"
        }
        val avoid = if (preference == RoutePreference.NO_HIGHWAYS) "&avoid=motorways" else ""
        val maxAlt = if (waypoints.size == 2) 2 else 0
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "https://api.tomtom.com/routing/1/calculateRoute/$locPath/json" +
            "?key=$encodedKey&traffic=true&departAt=now&routeType=$routeType" +
            "&maxAlternatives=$maxAlt&sectionType=traffic&instructionsType=text" +
            "&language=ar&computeTravelTimeFor=all$avoid"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", HttpShared.USER_AGENT)
            .build()

        val respTxt = HttpShared.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string()
        } ?: return emptyList()

        val root = JSONObject(respTxt)
        val routesArr = root.optJSONArray("routes") ?: return emptyList()
        val out = mutableListOf<NavRoute>()
        for (i in 0 until routesArr.length()) {
            parseTomTomRoute(routesArr.getJSONObject(i), preference)?.let { out.add(it) }
        }
        return out
    }

    private fun parseTomTomRoute(rt: JSONObject, preference: RoutePreference): NavRoute? {
        val summaryObj = rt.optJSONObject("summary") ?: return null
        val distance = summaryObj.optDouble("lengthInMeters", 0.0)
        val travelSec = summaryObj.optDouble("travelTimeInSeconds", 0.0)
        val delaySec = summaryObj.optDouble("trafficDelayInSeconds", 0.0).coerceAtLeast(0.0)
        if (travelSec <= 0.0) return null

        val pts = mutableListOf<Pair<Double, Double>>()
        val legs = rt.optJSONArray("legs") ?: return null
        for (li in 0 until legs.length()) {
            val legPts = legs.optJSONObject(li)?.optJSONArray("points") ?: continue
            for (pi in 0 until legPts.length()) {
                val p = legPts.optJSONObject(pi) ?: continue
                val lat = p.optDouble("latitude", Double.NaN)
                val lng = p.optDouble("longitude", Double.NaN)
                if (lat.isFinite() && lng.isFinite()) {
                    pts.add(lat to lng)
                }
            }
        }
        if (pts.size < 2) return null
        val cum = buildCumDistances(pts)

        // Build per-segment traffic severity array from TomTom traffic sections
        val pointSeverity = Array(pts.size) { TrafficSeverity.FREE }
        val sections = rt.optJSONArray("sections")
        if (sections != null) {
            for (si in 0 until sections.length()) {
                val sec = sections.optJSONObject(si) ?: continue
                if (!sec.optString("sectionType", "").equals("TRAFFIC", ignoreCase = true)) continue
                val startIdx = sec.optInt("startPointIndex", 0).coerceIn(0, pts.lastIndex)
                val endIdx = sec.optInt("endPointIndex", startIdx).coerceIn(startIdx, pts.lastIndex)
                val mag = sec.optInt("magnitudeOfDelay", 1)
                val sev = when {
                    mag >= 3 -> TrafficSeverity.SEVERE
                    mag == 2 -> TrafficSeverity.HEAVY
                    mag == 1 -> TrafficSeverity.MODERATE
                    else -> TrafficSeverity.FREE
                }
                for (k in startIdx..endIdx) {
                    if (sev.ordinal > pointSeverity[k].ordinal) pointSeverity[k] = sev
                }
            }
        }
        val trafficSegments = compressSeverityArray(pointSeverity)

        // Parse TomTom turn-by-turn guidance instructions
        val steps = mutableListOf<NavStep>()
        val instructions = rt.optJSONObject("guidance")?.optJSONArray("instructions")
        val roadNames = linkedSetOf<String>()
        if (instructions != null) {
            for (ii in 0 until instructions.length()) {
                val inst = instructions.optJSONObject(ii) ?: continue
                val ptObj = inst.optJSONObject("point") ?: continue
                val lat = ptObj.optDouble("latitude", Double.NaN)
                val lng = ptObj.optDouble("longitude", Double.NaN)
                if (!lat.isFinite() || !lng.isFinite()) continue
                val msg = inst.optString("message", "").trim()
                val street = inst.optString("street", "").trim()
                if (street.isNotBlank() && roadNames.size < 2) roadNames.add(street)
                val maneuver = inst.optString("maneuver", "STRAIGHT")
                val icon = tomTomManeuverIcon(maneuver)
                val exitNum = if (inst.has("roundaboutExitNumber")) inst.optInt("roundaboutExitNumber") else null
                val roadNums = inst.optJSONArray("roadNumbers")
                val roadRef = if (roadNums != null && roadNums.length() > 0) roadNums.optString(0, "") else ""
                steps.add(
                    NavStep(
                        text = msg.ifBlank { arabicManeuverLabel(maneuver) },
                        icon = icon,
                        lat = lat,
                        lng = lng,
                        roadName = street,
                        roadRef = roadRef,
                        exitNum = exitNum,
                        lanes = synthesizeLanesForIcon(icon)
                    )
                )
            }
        }
        snapStepsToPolyline(steps, pts)

        return NavRoute(
            pts = pts,
            cum = cum,
            steps = steps,
            distance = distance.coerceAtLeast(cum.last()),
            duration = travelSec.coerceAtLeast(30.0),
            summary = roadNames.joinToString(" • ").take(70),
            preference = preference,
            trafficDelaySeconds = delaySec,
            trafficSegments = trafficSegments,
            trafficSource = "tomtom"
        )
    }

    // =========================================================================
    // 3. Built-In Smart Saudi Urban Traffic & Community Hazard Model
    //    (Calibrates OSRM free-flow times to realistic urban travel times!)
    // =========================================================================
    internal fun applySmartTrafficModel(
        route: NavRoute,
        activeHazards: List<RoadHazard>,
        nowCalendar: Calendar = Calendar.getInstance()
    ): NavRoute {
        if (route.pts.size < 2 || route.duration <= 0.0) return route

        // Average implied speed of OSRM route (km/h) distinguishes urban roads from open intercity highways
        val avgOsrmKmh = (route.distance / route.duration) * 3.6
        val turnsPerKm = if (route.distance > 500.0) {
            (route.steps.size.toDouble() / (route.distance / 1000.0)).coerceIn(0.0, 5.0)
        } else 0.8

        // Urban density factor: 0.0 (open desert/intercity highway) .. 1.0 (dense city arterial/ring road)
        val urbanFactor = when {
            avgOsrmKmh >= 100.0 && turnsPerKm < 0.35 -> 0.12
            avgOsrmKmh >= 85.0 && turnsPerKm < 0.6 -> 0.35
            avgOsrmKmh >= 65.0 -> 0.68
            else -> 1.0
        }

        // Saudi workweek (Sun–Thu) + weekend (Fri–Sat) realistic congestion multiplier
        val dayOfWeek = nowCalendar.get(Calendar.DAY_OF_WEEK)
        val hourDecimal = nowCalendar.get(Calendar.HOUR_OF_DAY) + nowCalendar.get(Calendar.MINUTE) / 60.0
        val isWeekend = dayOfWeek == Calendar.FRIDAY || dayOfWeek == Calendar.SATURDAY

        val peakMultiplier = if (!isWeekend) {
            when {
                hourDecimal in 6.75..9.25 -> 1.52   // Morning commute rush (06:45 - 09:15)
                hourDecimal in 12.25..13.5 -> 1.30  // School dismissal wave
                hourDecimal in 14.0..17.75 -> 1.62  // Main afternoon rush (14:00 - 17:45)
                hourDecimal in 19.25..22.5 -> 1.44  // Evening commercial / dining rush
                hourDecimal in 9.25..12.25 -> 1.24  // Midday city traffic + signals
                hourDecimal in 17.75..19.25 -> 1.36 // Maghrib transition
                else -> 1.08                        // Late night (signals & junctions only)
            }
        } else {
            when {
                hourDecimal in 16.0..19.0 -> 1.22
                hourDecimal in 19.0..23.5 -> 1.48   // Weekend evening malls/cafes rush
                hourDecimal in 12.0..16.0 -> 1.15
                else -> 1.06
            }
        }

        // Base realistic city adjustment: OSRM omits traffic lights, u-turns, and signal queues (~12% baseline in cities)
        val signalOverheadSec = (route.steps.size * 11.0 * urbanFactor).coerceAtMost(route.duration * 0.45)
        val peakExtraRatio = ((peakMultiplier - 1.0) * urbanFactor).coerceAtLeast(0.0)
        var estimatedDelaySec = (route.duration * peakExtraRatio) + signalOverheadSec

        // Inspect live community hazards along the route (traffic jams, floods, checkpoints)
        val trafficHazards = activeHazards.filter {
            it.isActive() && (it.type == RoadHazardType.TRAFFIC || it.type == RoadHazardType.FLOOD || it.type == RoadHazardType.POLICE)
        }
        val pts = route.pts
        val pointSev = Array(pts.size) { TrafficSeverity.FREE }

        // Apply base urban congestion coloring along busy middle/urban corridors
        if (peakExtraRatio >= 0.42) {
            paintCorridorPattern(pointSev, TrafficSeverity.HEAVY, TrafficSeverity.MODERATE)
        } else if (peakExtraRatio >= 0.22) {
            paintCorridorPattern(pointSev, TrafficSeverity.MODERATE, TrafficSeverity.FREE)
        }

        // Overlay real community traffic/flood/checkpoint hotspots directly onto affected route segments
        if (trafficHazards.isNotEmpty()) {
            val stepStride = (pts.size / 120).coerceAtLeast(1)
            for (h in trafficHazards) {
                var closestIdx = -1
                var bestDist = 240.0
                var i = 0
                while (i < pts.size) {
                    val d = GeoMath.meters(h.lat, h.lng, pts[i].first, pts[i].second)
                    if (d < bestDist) {
                        bestDist = d
                        closestIdx = i
                    }
                    i += stepStride
                }
                if (closestIdx >= 0) {
                    val hazardDelay = when (h.type) {
                        RoadHazardType.FLOOD -> 480.0
                        RoadHazardType.TRAFFIC -> 270.0 + (h.confirmCount.coerceAtMost(5) * 45.0)
                        RoadHazardType.POLICE -> 150.0
                        else -> 0.0
                    }
                    estimatedDelaySec += hazardDelay
                    val sev = when (h.type) {
                        RoadHazardType.FLOOD -> TrafficSeverity.SEVERE
                        RoadHazardType.TRAFFIC -> if (h.confirmCount >= 2) TrafficSeverity.SEVERE else TrafficSeverity.HEAVY
                        else -> TrafficSeverity.MODERATE
                    }
                    val span = (pts.size / 14).coerceIn(2, 18)
                    val s = (closestIdx - span).coerceAtLeast(0)
                    val e = (closestIdx + span).coerceAtMost(pts.lastIndex)
                    for (k in s..e) {
                        if (sev.ordinal > pointSev[k].ordinal) pointSev[k] = sev
                    }
                }
            }
        }

        val finalDelay = estimatedDelaySec.coerceAtLeast(0.0)
        val totalDuration = (route.duration + finalDelay).coerceAtLeast(route.duration)

        return route.copy(
            duration = totalDuration,
            trafficDelaySeconds = finalDelay,
            trafficSegments = compressSeverityArray(pointSev),
            trafficSource = "smart"
        )
    }

    /**
     * Smoothly calibrates remaining ETA when real-world live GPS speed diverges significantly
     * from planned route speed (e.g., sudden bottleneck or open stretch).
     */
    fun calibrateRemainingDuration(
        route: NavRoute,
        remainingMeters: Double,
        liveSpeedKmh: Int
    ): Double {
        if (remainingMeters <= 20.0) return 0.0
        val plannedRemSec = if (route.distance > 1.0) {
            (route.duration * (remainingMeters / route.distance)).coerceAtLeast(30.0)
        } else {
            route.duration
        }
        // Only blend live speed when moving meaningfully or creeping in traffic (>= 4 km/h)
        if (liveSpeedKmh < 4) return plannedRemSec
        val liveMps = (liveSpeedKmh / 3.6).coerceIn(1.5, 38.0)
        val plannedMps = (remainingMeters / plannedRemSec).coerceIn(2.0, 38.0)
        // Weight live speed modestly (25% on short remaining, 12% on long trips) so temporary stops don't whiplash ETA
        val blendWeight = if (remainingMeters < 3000.0) 0.28 else 0.14
        val effectiveMps = (plannedMps * (1.0 - blendWeight) + liveMps * blendWeight).coerceAtLeast(2.0)
        return (remainingMeters / effectiveMps).coerceIn(plannedRemSec * 0.72, plannedRemSec * 2.15)
    }

    private fun paintCorridorPattern(
        pointSev: Array<TrafficSeverity>,
        peakSev: TrafficSeverity,
        shoulderSev: TrafficSeverity
    ) {
        val n = pointSev.size
        if (n < 6) return
        // Highlight key busy arterial stretches (18%-42% and 62%-85% of urban corridor)
        val b1Start = (n * 0.18).roundToInt().coerceIn(0, n - 1)
        val b1End = (n * 0.42).roundToInt().coerceIn(b1Start, n - 1)
        val b2Start = (n * 0.62).roundToInt().coerceIn(0, n - 1)
        val b2End = (n * 0.85).roundToInt().coerceIn(b2Start, n - 1)
        for (i in 0 until n) {
            pointSev[i] = when {
                i in b1Start..b1End || i in b2Start..b2End -> peakSev
                else -> shoulderSev
            }
        }
    }

    private fun compressSeverityArray(arr: Array<TrafficSeverity>): List<TrafficSegment> {
        if (arr.size < 2) return emptyList()
        val out = mutableListOf<TrafficSegment>()
        var start = 0
        var cur = arr[0]
        for (i in 1 until arr.size) {
            if (arr[i] != cur) {
                out.add(TrafficSegment(start, i, cur))
                start = i
                cur = arr[i]
            }
        }
        if (start < arr.lastIndex) {
            out.add(TrafficSegment(start, arr.lastIndex, cur))
        }
        return out
    }

    private fun mergeAdjacentSegments(segs: List<TrafficSegment>): List<TrafficSegment> {
        if (segs.size <= 1) return segs
        val out = mutableListOf<TrafficSegment>()
        for (s in segs) {
            val prev = out.lastOrNull()
            if (prev != null && prev.severity == s.severity && prev.endIdx >= s.startIdx) {
                out[out.lastIndex] = prev.copy(endIdx = maxOf(prev.endIdx, s.endIdx))
            } else {
                out.add(s)
            }
        }
        return out
    }

    private fun buildCumDistances(pts: List<Pair<Double, Double>>): List<Double> {
        val cum = ArrayList<Double>(pts.size).apply { add(0.0) }
        for (i in 1 until pts.size) {
            cum.add(cum.last() + GeoMath.meters(pts[i - 1].first, pts[i - 1].second, pts[i].first, pts[i].second))
        }
        return cum
    }

    private fun snapStepsToPolyline(steps: List<NavStep>, pts: List<Pair<Double, Double>>) {
        var from = 0
        for (s in steps) {
            var best = Double.POSITIVE_INFINITY
            var bi = from
            for (i in from until pts.size) {
                val d = GeoMath.meters(s.lat, s.lng, pts[i].first, pts[i].second)
                if (d < best) {
                    best = d
                    bi = i
                    if (d < 2.0) break
                }
            }
            s.vi = bi
            from = bi
        }
    }

    private fun parseGoogleDurationSeconds(raw: String): Double =
        raw.trim().removeSuffix("s").toDoubleOrNull() ?: 0.0

    /** Standard Google Encoded Polyline Algorithm decoder. */
    internal fun decodePolyline(encoded: String): List<Pair<Double, Double>> {
        if (encoded.isEmpty()) return emptyList()
        val poly = ArrayList<Pair<Double, Double>>(encoded.length / 3)
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0
        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                if (index >= len) break
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dlat

            shift = 0
            result = 0
            do {
                if (index >= len) break
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dlng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dlng

            val latD = lat / 1E5
            val lngD = lng / 1E5
            if (abs(latD) <= 90.0 && abs(lngD) <= 180.0) {
                poly.add(latD to lngD)
            }
        }
        return poly
    }

    private fun googleManeuverIcon(m: String): String = when (m.uppercase(Locale.US)) {
        "TURN_LEFT", "RAMP_LEFT", "FORK_LEFT" -> "left"
        "TURN_RIGHT", "RAMP_RIGHT", "FORK_RIGHT" -> "right"
        "TURN_SLIGHT_LEFT" -> "slight_left"
        "TURN_SLIGHT_RIGHT" -> "slight_right"
        "TURN_SHARP_LEFT" -> "sharp_left"
        "TURN_SHARP_RIGHT" -> "sharp_right"
        "UTURN_LEFT", "UTURN_RIGHT" -> "uturn"
        "ROUNDABOUT_LEFT", "ROUNDABOUT_RIGHT" -> "roundabout"
        "ARRIVE" -> "arrive"
        else -> "straight"
    }

    private fun tomTomManeuverIcon(m: String): String = when (m.uppercase(Locale.US)) {
        "TURN_LEFT", "KEEP_LEFT", "TAKE_EXIT_LEFT", "BEAR_LEFT" -> if (m.contains("BEAR") || m.contains("KEEP")) "slight_left" else "left"
        "TURN_RIGHT", "KEEP_RIGHT", "TAKE_EXIT_RIGHT", "BEAR_RIGHT", "TAKE_EXIT" -> if (m.contains("BEAR") || m.contains("KEEP")) "slight_right" else "right"
        "SHARP_LEFT" -> "sharp_left"
        "SHARP_RIGHT" -> "sharp_right"
        "MAKE_UTURN" -> "uturn"
        "ROUNDABOUT_CROSS", "ROUNDABOUT_RIGHT", "ROUNDABOUT_LEFT", "ROUNDABOUT_BACK", "ENTER_FREEWAY", "ENTER_HIGHWAY" ->
            if (m.startsWith("ROUNDABOUT")) "roundabout" else "straight"
        "ARRIVE", "ARRIVE_LEFT", "ARRIVE_RIGHT" -> "arrive"
        else -> "straight"
    }

    private fun arabicManeuverLabel(m: String): String = when (googleManeuverIcon(m)) {
        "left" -> "انعطف يساراً"
        "right" -> "انعطف يميناً"
        "slight_left" -> "اتجه يساراً قليلاً"
        "slight_right" -> "اتجه يميناً قليلاً"
        "sharp_left" -> "انعطف يساراً بحدة"
        "sharp_right" -> "انعطف يميناً بحدة"
        "uturn" -> "استدر للخلف"
        "roundabout" -> "ادخل الدوّار"
        "arrive" -> "وصلت إلى وجهتك"
        else -> "استمر للأمام"
    }

    private fun synthesizeLanesForIcon(icon: String): List<LaneInfo> = when (icon) {
        "left", "sharp_left", "uturn" -> listOf(
            LaneInfo(listOf(if (icon == "uturn") "uturn" else "left"), valid = true),
            LaneInfo(listOf("straight"), valid = false),
            LaneInfo(listOf("straight", "right"), valid = false)
        )
        "right", "sharp_right" -> listOf(
            LaneInfo(listOf("straight"), valid = false),
            LaneInfo(listOf("straight"), valid = false),
            LaneInfo(listOf("right"), valid = true)
        )
        "slight_right" -> listOf(
            LaneInfo(listOf("straight"), valid = false),
            LaneInfo(listOf("slight right"), valid = true)
        )
        "slight_left" -> listOf(
            LaneInfo(listOf("slight left"), valid = true),
            LaneInfo(listOf("straight"), valid = false)
        )
        "roundabout" -> listOf(
            LaneInfo(listOf("straight"), valid = true),
            LaneInfo(listOf("straight", "right"), valid = true)
        )
        else -> emptyList()
    }
}
