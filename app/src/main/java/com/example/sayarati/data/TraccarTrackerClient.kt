package com.example.sayarati.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Live telemetry returned from an external OBD-II / GPS tracker connected to a Traccar server.
 */
data class TraccarTrackerFix(
    val deviceId: Long,
    val deviceName: String,
    val uniqueId: String,
    val onlineStatus: String,        // "online", "offline", "unknown"
    val lat: Double,
    val lng: Double,
    val speedKmh: Int,
    val courseDeg: Int,
    val accuracyM: Int,
    val fixTimeMs: Long,
    val ignition: String,            // "on", "off", "unknown"
    val motion: Boolean?,
    val batteryLevelPct: Int?,       // 0..100 when reported
    val batteryVolts: Double?,       // internal backup battery volts when reported
    val powerVolts: Double?          // vehicle 12V OBD-II power when reported
) {
    val batterySummary: String
        get() = buildList {
            batteryLevelPct?.let { add("$it%") }
            powerVolts?.takeIf { it > 0.5 }?.let { add(String.format(Locale.US, "%.1fV", it)) }
                ?: batteryVolts?.takeIf { it > 0.5 }?.let { add(String.format(Locale.US, "%.1fV", it)) }
        }.joinToString(" • ")
}

/**
 * Lightweight Traccar REST API client (/api/devices + /api/positions) for hidden OBD-II / GPS trackers.
 * Supports Bearer Token OR Email/Password (HTTP Basic Auth) and strict URL validation.
 */
object TraccarTrackerClient {

    /**
     * Validates and normalizes a user-supplied Traccar server base URL.
     * Allows http/https public/LAN servers while blocking non-HTTP schemes, loopback, and cloud metadata IPs.
     */
    fun validateServerUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "https" && scheme != "http") return null
        val rawHost = uri.host?.trim()?.lowercase(Locale.US) ?: return null
        val host = rawHost.removePrefix("[").removeSuffix("]")
        if (host.isBlank()) return null
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "::" || host == "0.0.0.0") return null
        if (host == "169.254.169.254" || host.endsWith(".internal") || host == "metadata.google.internal") return null
        if (host.startsWith("127.") || host.startsWith("169.254.") || host.startsWith("fe80:")) return null
        return trimmed
    }

    /**
     * Fetches the latest position, ignition/motion status, and battery telemetry for the configured OBD-II device.
     */
    suspend fun fetchLatest(config: AppPrefs.TraccarConfig): Result<TraccarTrackerFix> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = validateServerUrl(config.serverUrl)
                ?: throw IllegalArgumentException("رابط خادم Traccar غير صالح (استخدم https://...)")
            val targetId = config.deviceId.trim()
            if (targetId.isBlank()) {
                throw IllegalArgumentException("أدخل معرّف الجهاز (Device ID أو IMEI)")
            }
            val authHeader = buildAuthHeader(config)
                ?: throw IllegalArgumentException("أدخل التوكن أو البريد وكلمة المرور")

            // 1. Resolve device metadata (/api/devices) — matches numeric id OR uniqueId/IMEI
            val devicesJson = httpGetJsonArray("$baseUrl/api/devices", authHeader, config.token)
            val matchedDevice = findMatchingDevice(devicesJson, targetId)
            val resolvedNumericId = matchedDevice?.optLong("id", -1L)?.takeIf { it > 0L }
                ?: targetId.toLongOrNull()
                ?: throw IllegalStateException("لم يُعثر على الجهاز ($targetId) في خادم Traccar")

            val deviceName = matchedDevice?.optString("name", "")?.trim().orEmpty()
                .ifBlank { "قطعة OBD-II #$resolvedNumericId" }
            val uniqueId = matchedDevice?.optString("uniqueId", "")?.trim().orEmpty()
            val onlineStatus = matchedDevice?.optString("status", "unknown")?.lowercase(Locale.US) ?: "unknown"
            val lastPositionId = matchedDevice?.optLong("positionId", 0L) ?: 0L

            // 2. Fetch latest position (/api/positions?deviceId=...)
            val posUrl = "$baseUrl/api/positions?deviceId=$resolvedNumericId"
            var positionsJson = runCatching { httpGetJsonArray(posUrl, authHeader, config.token) }.getOrNull()
            if ((positionsJson == null || positionsJson.length() == 0) && lastPositionId > 0L) {
                positionsJson = runCatching {
                    httpGetJsonArray("$baseUrl/api/positions?id=$lastPositionId", authHeader, config.token)
                }.getOrNull()
            }
            if (positionsJson == null || positionsJson.length() == 0) {
                positionsJson = httpGetJsonArray("$baseUrl/api/positions", authHeader, config.token)
            }

            parsePositionFromArray(
                positions = positionsJson,
                deviceId = resolvedNumericId,
                deviceName = deviceName,
                uniqueId = uniqueId,
                onlineStatus = onlineStatus
            ) ?: throw IllegalStateException("الجهاز متصل لكن لا توجد إحداثيات مسجّلة بعد في /api/positions")
        }
    }

    suspend fun testConnection(config: AppPrefs.TraccarConfig): Result<TraccarTrackerFix> = fetchLatest(config)

    internal fun findMatchingDevice(devices: JSONArray, targetId: String): JSONObject? {
        val needle = targetId.trim()
        val numericNeedle = needle.toLongOrNull()
        for (i in 0 until devices.length()) {
            val obj = devices.optJSONObject(i) ?: continue
            val id = obj.optLong("id", -1L)
            val uniqueId = obj.optString("uniqueId", "").trim()
            if ((numericNeedle != null && id == numericNeedle) || uniqueId.equals(needle, ignoreCase = true)) {
                return obj
            }
        }
        return null
    }

    internal fun parsePositionFromArray(
        positions: JSONArray,
        deviceId: Long,
        deviceName: String,
        uniqueId: String,
        onlineStatus: String
    ): TraccarTrackerFix? {
        var bestObj: JSONObject? = null
        var bestTime = -1L
        for (i in 0 until positions.length()) {
            val obj = positions.optJSONObject(i) ?: continue
            val devId = obj.optLong("deviceId", -1L)
            if (deviceId > 0L && devId > 0L && devId != deviceId) continue
            val lat = obj.optDouble("latitude", Double.NaN)
            val lng = obj.optDouble("longitude", Double.NaN)
            if (lat.isNaN() || lng.isNaN() || lat !in -90.0..90.0 || lng !in -180.0..180.0) continue
            if (lat == 0.0 && lng == 0.0) continue
            val ts = parseIsoTimestampMs(
                obj.optString("fixTime", "")
                    .ifBlank { obj.optString("deviceTime", "") }
                    .ifBlank { obj.optString("serverTime", "") }
            )
            if (bestObj == null || ts >= bestTime) {
                bestObj = obj
                bestTime = ts
            }
        }
        val pos = bestObj ?: return null
        val attrs = pos.optJSONObject("attributes")
        val lat = pos.optDouble("latitude", 0.0)
        val lng = pos.optDouble("longitude", 0.0)
        // Traccar reports speed in knots (1 knot = 1.852 km/h)
        val speedKnots = pos.optDouble("speed", 0.0).coerceAtLeast(0.0)
        val speedKmh = (speedKnots * 1.852).roundToInt().coerceIn(0, 400)
        val courseDeg = if (pos.has("course") && !pos.isNull("course")) {
            pos.optDouble("course", -1.0).roundToInt().coerceIn(0, 360)
        } else {
            -1
        }
        val accuracyM = pos.optDouble("accuracy", 12.0).roundToInt().coerceIn(1, 5000)

        val motionAttr: Boolean? = if (attrs != null && attrs.has("motion") && !attrs.isNull("motion")) {
            attrs.optBoolean("motion")
        } else null

        val ignitionState = when {
            attrs != null && attrs.has("ignition") && !attrs.isNull("ignition") ->
                if (attrs.optBoolean("ignition")) "on" else "off"
            motionAttr == true || speedKmh >= 4 -> "on"
            motionAttr == false -> "off"
            else -> "unknown"
        }

        val batteryLevelPct: Int? = if (attrs != null && attrs.has("batteryLevel") && !attrs.isNull("batteryLevel")) {
            attrs.optDouble("batteryLevel", Double.NaN).takeIf { !it.isNaN() }?.roundToInt()?.coerceIn(0, 100)
        } else null

        val batteryVolts: Double? = if (attrs != null && attrs.has("battery") && !attrs.isNull("battery")) {
            attrs.optDouble("battery", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        } else null

        val powerVolts: Double? = if (attrs != null && attrs.has("power") && !attrs.isNull("power")) {
            attrs.optDouble("power", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        } else null

        val resolvedFixMs = bestTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        return TraccarTrackerFix(
            deviceId = deviceId,
            deviceName = deviceName,
            uniqueId = uniqueId,
            onlineStatus = onlineStatus,
            lat = lat,
            lng = lng,
            speedKmh = speedKmh,
            courseDeg = courseDeg,
            accuracyM = accuracyM,
            fixTimeMs = resolvedFixMs,
            ignition = ignitionState,
            motion = motionAttr,
            batteryLevelPct = batteryLevelPct,
            batteryVolts = batteryVolts,
            powerVolts = powerVolts
        )
    }

    internal fun parseIsoTimestampMs(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0L
        text.toLongOrNull()?.let { return it }
        // Normalize fractional seconds & Z / +00:00 offsets for SimpleDateFormat compatibility across API 24+
        val normalized = text
            .replace(Regex("\\.\\d+"), "")
            .replace("Z", "+0000")
            .replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in patterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { sdf.parse(normalized)?.time }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    private fun buildAuthHeader(config: AppPrefs.TraccarConfig): String? {
        val token = config.token.trim()
        if (token.isNotEmpty()) {
            return "Bearer $token"
        }
        val email = config.email.trim()
        val password = config.password
        if (email.isNotEmpty() && password.isNotEmpty()) {
            val encoded = Base64.encodeToString("$email:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            return "Basic $encoded"
        }
        return null
    }

    private fun httpGetJsonArray(urlStr: String, authHeader: String, rawToken: String): JSONArray {
        val firstAttempt = executeGet(urlStr, authHeader, cookie = null)
        if (firstAttempt.first in 200..299) {
            return JSONArray(firstAttempt.second.ifBlank { "[]" })
        }
        // Traccar older versions use /api/session?token=... cookie exchange instead of Authorization: Bearer
        if (firstAttempt.first == 401 && rawToken.isNotBlank()) {
            val base = urlStr.substringBefore("/api/")
            val sessionCookie = exchangeTokenForSessionCookie(base, rawToken.trim())
            if (!sessionCookie.isNullOrBlank()) {
                val retry = executeGet(urlStr, authHeader = null, cookie = sessionCookie)
                if (retry.first in 200..299) {
                    return JSONArray(retry.second.ifBlank { "[]" })
                }
            }
        }
        val errCode = firstAttempt.first
        when (errCode) {
            401, 403 -> throw IllegalStateException("بيانات الدخول (التوكن أو البريد/كلمة المرور) غير صحيحة ($errCode)")
            404 -> throw IllegalStateException("نقطة Traccar API غير موجودة على هذا الرابط (404)")
            else -> throw IllegalStateException("تعذّر الاتصال بخادم Traccar (HTTP $errCode)")
        }
    }

    private fun exchangeTokenForSessionCookie(baseUrl: String, token: String): String? {
        return runCatching {
            val encoded = URLEncoder.encode(token, "UTF-8")
            val conn = (URL("$baseUrl/api/session?token=$encoded").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.headerFields["Set-Cookie"]
                        ?.firstOrNull { it.contains("JSESSIONID", ignoreCase = true) }
                        ?.substringBefore(';')
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun executeGet(urlStr: String, authHeader: String?, cookie: String?): Pair<Int, String> {
        val url = URL(urlStr)
        // Guard against DNS rebinding to loopback or cloud metadata addresses
        val resolvedAddr = runCatching { InetAddress.getByName(url.host) }.getOrNull()
        if (resolvedAddr != null && (resolvedAddr.isLoopbackAddress || resolvedAddr.isLinkLocalAddress)) {
            throw SecurityException("تم حظر عنوان خادم محلي غير مسموح")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_500
            readTimeout = 7_500
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (!authHeader.isNullOrBlank()) {
                setRequestProperty("Authorization", authHeader)
            }
            if (!cookie.isNullOrBlank()) {
                setRequestProperty("Cookie", cookie)
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            code to body
        } finally {
            conn.disconnect()
        }
    }
}
