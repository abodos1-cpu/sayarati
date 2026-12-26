package com.example.sayarati.service

import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import com.example.sayarati.model.GeoMath
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Stabilized, outlier-free GPS fix produced by [GpsStabilizer].
 */
data class StabilizedFix(
    val lat: Double,
    val lng: Double,
    val speedKmh: Int,
    val speedMps: Float,
    val accuracyM: Int,
    val headingDeg: Int,
    val moving: Boolean,
    val provider: String,
    val timestampMs: Long
)

/**
 * Production-grade 2D accuracy-weighted Kalman filter + physical kinematics anti-jump engine.
 *
 * Eliminates the three classic Android GPS flaws:
 * 1. Provider ping-pong (GPS vs Fused vs Network competing and teleporting the marker).
 * 2. Multipath / tunnel single-fix spikes (requires 2-fix confirmation for abnormal jumps).
 * 3. Stationary drift & heading wobble at red lights or when parked.
 */
class GpsStabilizer(
    private val coldStartMaxAccM: Float = 180f,
    private val lockedMaxAccM: Float = 75f
) {
    private var initialized = false
    private var estLat = 0.0
    private var estLng = 0.0
    private var varianceM2 = 100.0
    private var lastAcceptedElapsedNanos = 0L
    private var lastGpsOrFusedNanos = 0L
    private var lastRawGpsNanos = 0L
    private var lastRawGpsAcc = 999f
    private var lastProvider = ""
    private var lastSpeedMps = 0f
    private var lastHeadingDeg = -1.0
    private var lastMovedAnchorLat = 0.0
    private var lastMovedAnchorLng = 0.0

    // Two-fix confirmation buffer for sudden large jumps (e.g., exiting a tunnel)
    private var pendingOutlierLat: Double? = null
    private var pendingOutlierLng: Double? = null
    private var pendingOutlierNanos: Long = 0L
    private var pendingOutlierCount: Int = 0

    @Synchronized
    fun reset() {
        initialized = false
        estLat = 0.0
        estLng = 0.0
        varianceM2 = 100.0
        lastAcceptedElapsedNanos = 0L
        lastGpsOrFusedNanos = 0L
        lastRawGpsNanos = 0L
        lastRawGpsAcc = 999f
        lastProvider = ""
        lastSpeedMps = 0f
        lastHeadingDeg = -1.0
        lastMovedAnchorLat = 0.0
        lastMovedAnchorLng = 0.0
        clearPendingOutlier()
    }

    private fun clearPendingOutlier() {
        pendingOutlierLat = null
        pendingOutlierLng = null
        pendingOutlierNanos = 0L
        pendingOutlierCount = 0
    }

    /**
     * Process an incoming Android [Location]. Returns null if the fix is stale, coarse,
     * from an inferior competing provider, or an unconfirmed teleport spike.
     */
    @Synchronized
    fun process(loc: Location, allowCoarseColdStart: Boolean = true): StabilizedFix? {
        val lat = loc.latitude
        val lng = loc.longitude
        if (!lat.isFinite() || !lng.isFinite() || (abs(lat) < 1e-6 && abs(lng) < 1e-6)) return null

        // Some car head-units report accuracy == 0f when satellite lock is unstable
        val rawAcc = if (loc.hasAccuracy() && loc.accuracy > 0.1f) loc.accuracy else 22f
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val locNanos = if (loc.elapsedRealtimeNanos > 0L) loc.elapsedRealtimeNanos else nowNanos
        val ageSec = (nowNanos - locNanos) / 1_000_000_000.0
        val prov = loc.provider ?: ""

        val isNetwork = prov == LocationManager.NETWORK_PROVIDER
        val isRawGps = prov == LocationManager.GPS_PROVIDER
        val isFused = Build.VERSION.SDK_INT >= 31 && prov == LocationManager.FUSED_PROVIDER
        val isHighTier = isRawGps || (isFused && rawAcc <= 45f)

        // 1. Freshness & accuracy gate
        if (!initialized) {
            val maxAge = if (allowCoarseColdStart) 240.0 else 30.0
            val maxAcc = if (allowCoarseColdStart) coldStartMaxAccM else lockedMaxAccM
            if (ageSec < -3.0 || ageSec > maxAge || rawAcc > maxAcc) return null
            if (isNetwork && rawAcc > 120f && !allowCoarseColdStart) return null
            return acceptInitial(loc, lat, lng, rawAcc, locNanos, prov, isHighTier, isRawGps)
        }

        // Reject out-of-order / stale cached fixes
        if (ageSec > 25.0 || locNanos < lastAcceptedElapsedNanos - 800_000_000L) {
            return null
        }

        val sinceHighTierSec = (nowNanos - lastGpsOrFusedNanos) / 1_000_000_000.0
        val sinceRawGpsSec = (nowNanos - lastRawGpsNanos) / 1_000_000_000.0

        // 2. Provider Arbitration (GPS always preferred, Network seamlessly bridges tunnels/garages after 12s)
        if (isNetwork && lastGpsOrFusedNanos > 0L && sinceHighTierSec < 12.0) {
            return null
        }
        if (isFused && lastRawGpsNanos > 0L && sinceRawGpsSec < 3.5 && lastRawGpsAcc <= 28f) {
            if (rawAcc >= lastRawGpsAcc * 0.78f) return null
        }

        // Dynamic accuracy ceiling: tolerates tinted glass & under-dash car antennas without freezing
        val dtSec = ((locNanos - lastAcceptedElapsedNanos) / 1_000_000_000.0).coerceAtLeast(0.15)
        val curEstAcc = sqrt(varianceM2).toFloat().coerceIn(3f, 75f)
        val maxAllowedAcc = when {
            dtSec > 8.0 -> coldStartMaxAccM
            isHighTier -> lockedMaxAccM
            else -> min(lockedMaxAccM, curEstAcc * 2.0f + 22f)
        }
        if (rawAcc > maxAllowedAcc) return null

        // 3. Physical Kinematics Outlier / Teleport Rejection (never blocks real departure or highway motion)
        val jumpM = GeoMath.meters(estLat, estLng, lat, lng)
        val rawSpeedMps = if (loc.hasSpeed() && loc.speed.isFinite() && loc.speed >= 0f) loc.speed else -1f
        val effectiveSpeedMps = if (rawSpeedMps >= 0f) max(rawSpeedMps, lastSpeedMps) else lastSpeedMps

        val maxPlausibleSpeed = min(68.0, max(42.0, effectiveSpeedMps.toDouble() + 24.0))
        val allowedJumpM = maxPlausibleSpeed * dtSec + max(20.0, rawAcc * 1.1)

        // Only treat as suspicious stationary jump if the GPS explicitly reports near-zero speed
        val suspiciousStationaryJump =
            lastSpeedMps < 0.8f &&
            rawSpeedMps in 0f..0.5f &&
            dtSec < 5.0 &&
            jumpM > max(35.0, rawAcc * 1.6) &&
            rawAcc >= curEstAcc * 0.90f

        val isImpossibleJump = (dtSec < 18.0 && jumpM > allowedJumpM) || suspiciousStationaryJump

        if (isImpossibleJump) {
            val pLat = pendingOutlierLat
            val pLng = pendingOutlierLng
            val pAge = (locNanos - pendingOutlierNanos) / 1_000_000_000.0
            if (pLat != null && pLng != null && pAge in 0.1..10.0) {
                val consistentDist = GeoMath.meters(pLat, pLng, lat, lng)
                // Allow moving vehicle displacement between two confirmation fixes (up to ~140 km/h)
                val confirmRadius = max(45.0, rawAcc * 2.0 + 38.0 * pAge)
                if (consistentDist <= confirmRadius) {
                    clearPendingOutlier()
                    return acceptInitial(loc, lat, lng, rawAcc, locNanos, prov, isHighTier, isRawGps)
                }
            }
            pendingOutlierLat = lat
            pendingOutlierLng = lng
            pendingOutlierNanos = locNanos
            pendingOutlierCount = 1
            return null
        }
        clearPendingOutlier()

        // Track provider recency
        if (isHighTier) lastGpsOrFusedNanos = nowNanos
        if (isRawGps) {
            lastRawGpsNanos = nowNanos
            lastRawGpsAcc = rawAcc
        }
        lastAcceptedElapsedNanos = locNanos
        lastProvider = prov

        // 4. Stationary Jitter Lock (prevents cursor drifting/spinning while parked or at traffic lights)
        val derivedSpeedMps = if (dtSec in 0.3..6.0) (jumpM / dtSec).toFloat() else 0f
        val measuredSpeedMps = when {
            rawSpeedMps >= 0.4f -> rawSpeedMps
            jumpM > max(5.0, rawAcc * 0.55) -> derivedSpeedMps.coerceAtMost(60f)
            rawSpeedMps >= 0f -> rawSpeedMps
            else -> 0f
        }

        val isStationary = measuredSpeedMps < 0.72f && (rawSpeedMps < 0f || rawSpeedMps < 0.72f)
        if (isStationary) {
            val deadbandM = max(3.0, min(7.5, rawAcc * 0.45))
            if (jumpM < deadbandM) {
                if (rawAcc < curEstAcc * 0.85f) {
                    estLat += 0.40 * (lat - estLat)
                    estLng += 0.40 * (lng - estLng)
                    varianceM2 = (rawAcc * rawAcc).toDouble()
                }
                lastSpeedMps = 0f
                return StabilizedFix(
                    lat = estLat,
                    lng = estLng,
                    speedKmh = 0,
                    speedMps = 0f,
                    accuracyM = rawAcc.roundToInt(),
                    headingDeg = if (lastHeadingDeg >= 0.0) ((lastHeadingDeg.roundToInt() % 360) + 360) % 360 else -1,
                    moving = false,
                    provider = prov,
                    timestampMs = System.currentTimeMillis()
                )
            }
        }

        // 5. Speed-Adaptive 2D Kalman Filter (zero-lag highway glide + crisp city turns)
        val qMps = when {
            measuredSpeedMps >= 12f -> 7.6 // Highway: instant crisp tracking
            measuredSpeedMps >= 3.5f -> 4.8 // City driving: snappy turns
            else -> 2.3                     // Slow / parking: responsive without drift
        }
        varianceM2 += dtSec * qMps * qMps
        val clampedAcc = rawAcc.coerceIn(3.0f, 55.0f).toDouble()
        val measVar = clampedAcc * clampedAcc
        val gain = (varianceM2 / (varianceM2 + measVar)).coerceIn(0.42, 0.96)

        val prevEstLat = estLat
        val prevEstLng = estLng
        estLat += gain * (lat - estLat)
        estLng += gain * (lng - estLng)
        varianceM2 = ((1.0 - gain) * varianceM2).coerceIn(9.0, 2500.0)

        // Smooth speed slightly to stop ±2 km/h digital flicker without lag
        val smoothSpeedMps = if (measuredSpeedMps < 0.55f) {
            0f
        } else {
            lastSpeedMps * 0.18f + measuredSpeedMps * 0.82f
        }
        lastSpeedMps = smoothSpeedMps
        val speedKmh = (smoothSpeedMps * 3.6f).roundToInt().coerceIn(0, 350)
        val moving = smoothSpeedMps >= 0.9f // >= ~3.2 km/h

        // 6. Smooth Circular Heading Fusion
        val bearingAccurate = loc.hasBearing() && (
            Build.VERSION.SDK_INT < 26 ||
                !loc.hasBearingAccuracy() ||
                loc.bearingAccuracyDegrees <= 48f
            )
        val stepFromAnchor = GeoMath.meters(lastMovedAnchorLat, lastMovedAnchorLng, estLat, estLng)
        val rawHdg: Double? = when {
            moving && bearingAccurate && smoothSpeedMps >= 1.4f -> loc.bearing.toDouble()
            stepFromAnchor >= 4.5 -> {
                val b = GeoMath.bearing(lastMovedAnchorLat, lastMovedAnchorLng, estLat, estLng)
                lastMovedAnchorLat = estLat
                lastMovedAnchorLng = estLng
                b
            }
            moving && GeoMath.meters(prevEstLat, prevEstLng, estLat, estLng) >= 3.0 ->
                GeoMath.bearing(prevEstLat, prevEstLng, estLat, estLng)
            else -> null
        }
        if (stepFromAnchor >= 4.5) {
            lastMovedAnchorLat = estLat
            lastMovedAnchorLng = estLng
        }

        if (rawHdg != null && rawHdg.isFinite()) {
            val normRaw = ((rawHdg % 360.0) + 360.0) % 360.0
            lastHeadingDeg = if (lastHeadingDeg < 0.0) {
                normRaw
            } else {
                val delta = shortestAngleDelta(lastHeadingDeg, normRaw)
                // Fast turn response when turning sharply or driving fast, gentle smoothing on straightaways
                val alpha = if (abs(delta) > 30.0 || speedKmh >= 35) 0.66 else 0.48
                ((lastHeadingDeg + delta * alpha) % 360.0 + 360.0) % 360.0
            }
        }

        val finalHdg = if (lastHeadingDeg >= 0.0) ((lastHeadingDeg.roundToInt() % 360) + 360) % 360 else -1

        return StabilizedFix(
            lat = estLat,
            lng = estLng,
            speedKmh = speedKmh,
            speedMps = smoothSpeedMps,
            accuracyM = rawAcc.roundToInt(),
            headingDeg = finalHdg,
            moving = moving,
            provider = prov,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun acceptInitial(
        loc: Location,
        lat: Double,
        lng: Double,
        rawAcc: Float,
        locNanos: Long,
        prov: String,
        isHighTier: Boolean,
        isRawGps: Boolean
    ): StabilizedFix {
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        initialized = true
        estLat = lat
        estLng = lng
        lastMovedAnchorLat = lat
        lastMovedAnchorLng = lng
        val accD = rawAcc.coerceIn(4f, 80f).toDouble()
        varianceM2 = accD * accD
        lastAcceptedElapsedNanos = locNanos
        if (isHighTier) lastGpsOrFusedNanos = nowNanos
        if (isRawGps) {
            lastRawGpsNanos = nowNanos
            lastRawGpsAcc = rawAcc
        }
        lastProvider = prov
        val spdMps = if (loc.hasSpeed() && loc.speed.isFinite() && loc.speed >= 0.8f) loc.speed else 0f
        lastSpeedMps = spdMps
        if (spdMps >= 1.4f && loc.hasBearing()) {
            lastHeadingDeg = ((loc.bearing.toDouble() % 360.0) + 360.0) % 360.0
        }
        val spdKmh = (spdMps * 3.6f).roundToInt().coerceIn(0, 350)
        return StabilizedFix(
            lat = estLat,
            lng = estLng,
            speedKmh = spdKmh,
            speedMps = spdMps,
            accuracyM = rawAcc.roundToInt(),
            headingDeg = if (lastHeadingDeg >= 0.0) ((lastHeadingDeg.roundToInt() % 360) + 360) % 360 else -1,
            moving = spdMps >= 1.15f,
            provider = prov,
            timestampMs = System.currentTimeMillis()
        )
    }

    companion object {
        private fun shortestAngleDelta(fromDeg: Double, toDeg: Double): Double {
            var d = (toDeg - fromDeg) % 360.0
            if (d > 180.0) d -= 360.0
            if (d < -180.0) d += 360.0
            return d
        }

        private fun angleDiffDeg(a: Double, b: Double): Double =
            abs(((a - b) % 360.0 + 540.0) % 360.0 - 180.0)

        /**
         * Gentle road-corridor snapping during active turn-by-turn navigation:
         * If the vehicle is within [maxSnapDistM] of the active route polyline AND moving in the
         * same direction as that route segment (within 35°), blend 70% onto the road centerline
         * so the cursor glides accurately on the highway instead of drifting laterally.
         */
        fun snapToActiveRoute(
            lat: Double,
            lng: Double,
            headingDeg: Int,
            routePts: List<Pair<Double, Double>>,
            maxSnapDistM: Double = 16.0
        ): Pair<Double, Double> {
            if (routePts.size < 2) return lat to lng
            var bestDist = Double.POSITIVE_INFINITY
            var bestProjLat = lat
            var bestProjLng = lng
            var bestSegBearing = -1.0

            val cosLat = kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.1)
            val mPerDegLat = 111_320.0
            val mPerDegLng = 111_320.0 * cosLat

            for (i in 0 until routePts.size - 1) {
                val a = routePts[i]
                val b = routePts[i + 1]
                // Fast bounding-box pre-check (~50m)
                val minLa = min(a.first, b.first) - 0.0006
                val maxLa = max(a.first, b.first) + 0.0006
                val minLo = min(a.second, b.second) - 0.0006
                val maxLo = max(a.second, b.second) + 0.0006
                if (lat < minLa || lat > maxLa || lng < minLo || lng > maxLo) continue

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
                val dist = sqrt(px * px + py * py)
                if (dist < bestDist) {
                    bestDist = dist
                    bestProjLat = a.first + t * (b.first - a.first)
                    bestProjLng = a.second + t * (b.second - a.second)
                    bestSegBearing = GeoMath.bearing(a.first, a.second, b.first, b.second)
                }
            }

            if (bestDist > maxSnapDistM || bestSegBearing < 0.0) return lat to lng
            if (headingDeg >= 0) {
                val align = angleDiffDeg(headingDeg.toDouble(), bestSegBearing)
                if (align > 38.0) return lat to lng
            }
            val blend = 0.72
            return (lat + (bestProjLat - lat) * blend) to (lng + (bestProjLng - lng) * blend)
        }
    }
}
