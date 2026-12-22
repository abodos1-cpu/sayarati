package com.example.sayarati.data

import android.content.Intent
import android.net.Uri
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit

object LocationLinkParser {
    private val ALLOWED_REDIRECT_HOSTS = setOf(
        "maps.app.goo.gl",
        "goo.gl",
        "maps.google.com",
        "www.google.com",
        "google.com"
    )

    internal fun isAllowedRedirectHost(host: String?): Boolean {
        val h = host?.trim()?.lowercase(Locale.US) ?: return false
        return h in ALLOWED_REDIRECT_HOSTS || h.endsWith(".google.com")
    }

    private val redirectClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /** Extract a Place from an incoming Android Intent (geo:, Google Maps URL, or WhatsApp ACTION_SEND text). */
    suspend fun parseIntent(intent: Intent?): Place? {
        if (intent == null) return null
        val candidates = buildList {
            intent.dataString?.takeIf { it.isNotBlank() }?.let { add(it) }
            intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { add(it) }
            intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        for (raw in candidates) {
            val parsed = parseTextOrUrl(raw)
            if (parsed != null) return parsed
        }
        return null
    }

    /** Synchronously parse coordinates from geo:, Google Maps URL, DMS, or raw lat,lng text. */
    fun parseSync(rawInput: String): Place? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null

        // 1. geo:lat,lng?q=lat,lng(Label)
        if (text.startsWith("geo:", ignoreCase = true)) {
            val uri = runCatching { Uri.parse(text) }.getOrNull()
            val ssp = uri?.schemeSpecificPart ?: ""
            val queryPart = ssp.substringAfter("?", "")
            val coordPart = ssp.substringBefore("?")
            val label = Regex("""\(([^)]+)\)""").find(queryPart)?.groupValues?.getOrNull(1)?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }?.take(80)
            extractLatLng(coordPart)?.let { (la, lo) ->
                if (la != 0.0 || lo != 0.0) {
                    return Place(label?.ifBlank { null } ?: "موقع مشترك", "رابط خريطة", la, lo)
                }
            }
            extractLatLng(queryPart)?.let { (la, lo) ->
                return Place(label?.ifBlank { null } ?: "موقع مشترك", "رابط خريطة", la, lo)
            }
        }

        // 2. Google Maps !3dLAT!4dLNG (most accurate pin location in Maps URLs)
        Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""").find(text)?.let { m ->
            val la = m.groupValues[1].toDoubleOrNull()
            val lo = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(la, lo)) {
                return Place(extractPlaceTitle(text), "رابط خرائط قوقل", la!!, lo!!)
            }
        }

        // 3. ?q=lat,lng or &query=lat,lng or ll=lat,lng or destination=lat,lng
        Regex("""(?:[?&](?:q|query|ll|destination|daddr|center)=)(-?\d{1,2}\.\d+)\s*[,+%2C]\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                val la = m.groupValues[1].toDoubleOrNull()
                val lo = m.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(la, lo)) {
                    return Place(extractPlaceTitle(text), "رابط موقع", la!!, lo!!)
                }
            }

        // 4. @lat,lng (Google Maps viewport / place URL)
        Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""").find(text)?.let { m ->
            val la = m.groupValues[1].toDoubleOrNull()
            val lo = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(la, lo)) {
                return Place(extractPlaceTitle(text), "رابط خرائط قوقل", la!!, lo!!)
            }
        }

        // 5. DMS format e.g. 24°42'49"N 46°40'31"E
        Regex("""(\d{1,2})°(\d{1,2})'(\d{1,2}(?:\.\d+)?)"?\s*([NSns])\s*,?\s*(\d{1,3})°(\d{1,2})'(\d{1,2}(?:\.\d+)?)"?\s*([EWew])""")
            .find(text)?.let { m ->
                val latD = dmsToDecimal(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
                val lngD = dmsToDecimal(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
                if (isValidLatLng(latD, lngD)) {
                    return Place("إحداثية مشتركة", "تنسيق درجات ودقائق", latD!!, lngD!!)
                }
            }

        // 6. Plain decimal coordinates anywhere in WhatsApp message text (e.g., "24.7136, 46.6753")
        extractLatLng(text)?.let { (la, lo) ->
            return Place(extractArabicCaption(text) ?: "إحداثية مشتركة", "موقع من رسالة", la, lo)
        }

        return null
    }

    internal fun validateRedirectTarget(url: String): okhttp3.HttpUrl? {
        val parsed = runCatching { with(okhttp3.HttpUrl.Companion) { url.toHttpUrlOrNull() } }.getOrNull() ?: return null
        if (!parsed.isHttps) return null
        if (!isAllowedRedirectHost(parsed.host)) return null
        return parsed
    }

    /** Full parser including safe HTTPS redirect resolution ONLY for allowlisted Google Maps short links. */
    suspend fun parseTextOrUrl(rawInput: String): Place? {
        parseSync(rawInput)?.let { return it }

        // Look for an allowlisted Google Maps shortened URL (e.g. https://maps.app.goo.gl/xxxx)
        val urlMatch = Regex("""https://[^\s<>"]+""", RegexOption.IGNORE_CASE).find(rawInput)?.value ?: return null
        var currentUrl = validateRedirectTarget(urlMatch) ?: return null

        val resolvedUrl = withContext(Dispatchers.IO) {
            runCatching {
                var hops = 0
                while (hops < 4) {
                    parseSync(currentUrl.toString())?.let { return@runCatching currentUrl.toString() }
                    val req = Request.Builder()
                        .url(currentUrl)
                        .header("User-Agent", HttpShared.USER_AGENT)
                        .build()
                    val nextUrl = redirectClient.newCall(req).execute().use { resp ->
                        if (resp.code in listOf(301, 302, 303, 307, 308)) {
                            val loc = resp.header("Location") ?: return@use null
                            currentUrl.resolve(loc)
                        } else {
                            null
                        }
                    } ?: break
                    if (!nextUrl.isHttps || !isAllowedRedirectHost(nextUrl.host)) {
                        return@runCatching null
                    }
                    currentUrl = nextUrl
                    hops++
                }
                currentUrl.toString()
            }.getOrNull()
        } ?: return null

        return parseSync(resolvedUrl)
    }

    /** Build a rich, clean Arabic share card for WhatsApp / SMS / Telegram. */
    fun buildShareCard(
        title: String,
        lat: Double,
        lng: Double,
        origin: Pair<Double, Double>? = null,
        subtitle: String? = null
    ): String {
        val latStr = String.format(Locale.US, "%.6f", lat)
        val lngStr = String.format(Locale.US, "%.6f", lng)
        val sb = StringBuilder()
        sb.append("📍 ").append(title.ifBlank { "موقع من تطبيق سيارتي" }).append('\n')
        if (!subtitle.isNullOrBlank()) {
            sb.append(subtitle).append('\n')
        }
        if (origin != null) {
            val d = GeoMath.meters(origin.first, origin.second, lat, lng)
            if (d > 25.0) {
                val b = GeoMath.bearing(origin.first, origin.second, lat, lng)
                sb.append("🧭 المسافة: ").append(GeoMath.fmtDist(d))
                    .append(" باتجاه ").append(GeoMath.dirName(b)).append('\n')
            }
        }
        sb.append("📌 الإحداثيات: ").append(latStr).append(", ").append(lngStr).append('\n')
        sb.append("🗺️ افتح على الخريطة: https://maps.google.com/?q=").append(latStr).append(',').append(lngStr)
        return sb.toString()
    }

    private fun extractLatLng(text: String): Pair<Double, Double>? {
        val m = Regex("""(-?\d{1,2}\.\d{3,})\s*[,،\s]\s*(-?\d{1,3}\.\d{3,})""").find(text) ?: return null
        val la = m.groupValues[1].toDoubleOrNull()
        val lo = m.groupValues[2].toDoubleOrNull()
        return if (isValidLatLng(la, lo)) la!! to lo!! else null
    }

    private fun isValidLatLng(la: Double?, lo: Double?): Boolean =
        la != null && lo != null && la in -90.0..90.0 && lo in -180.0..180.0 && (la != 0.0 || lo != 0.0)

    private fun dmsToDecimal(d: String, m: String, s: String, hemi: String): Double? {
        val deg = d.toDoubleOrNull() ?: return null
        val min = m.toDoubleOrNull() ?: return null
        val sec = s.toDoubleOrNull() ?: return null
        val v = deg + min / 60.0 + sec / 3600.0
        return if (hemi.equals("S", true) || hemi.equals("W", true)) -v else v
    }

    private fun extractPlaceTitle(url: String): String {
        val placeMatch = Regex("""/maps/place/([^/@?]+)""").find(url)?.groupValues?.getOrNull(1)
        if (!placeMatch.isNullOrBlank()) {
            val decoded = runCatching { URLDecoder.decode(placeMatch.replace('+', ' '), "UTF-8") }.getOrDefault(placeMatch)
            if (!decoded.matches(Regex("""^-?\d.*"""))) return decoded.take(60)
        }
        return "موقع مشترك"
    }

    private fun extractArabicCaption(text: String): String? {
        val firstLine = text.lineSequence().firstOrNull { line ->
            val t = line.trim()
            t.isNotEmpty() && !t.startsWith("http", true) && !t.matches(Regex("""^-?\d+\.\d+.*"""))
        }?.trim()?.removePrefix("📍")?.trim()
        return firstLine?.take(50)?.ifBlank { null }
    }
}
