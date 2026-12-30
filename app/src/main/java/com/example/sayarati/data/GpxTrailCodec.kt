package com.example.sayarati.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.sayarati.model.ConvoyCampSpot
import com.example.sayarati.model.NamedPlace
import com.example.sayarati.model.Pt
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class GpxWaypoint(
    val name: String,
    val lat: Double,
    val lng: Double,
    val type: String = "",
    val desc: String = ""
)

data class GpxImportResult(
    val name: String,
    val points: List<Pt>,
    val campSpot: ConvoyCampSpot?,
    val waypoints: List<GpxWaypoint> = emptyList()
)

/**
 * Pure Kotlin GPX 1.1 encoder/decoder for offline desert safe-trail sharing AND bulk desert
 * landmark packs (supporting tens of thousands of `<wpt>` tags with `<name>`, `<type>`, `<desc>`).
 * Works 100% offline with zero extra dependencies and uses Android FileProvider (zero storage permissions).
 */
object GpxTrailCodec {

    private const val MAX_IMPORT_POINTS = 10_000
    private const val MAX_IMPORT_WAYPOINTS = 50_000

    private val LAT_ATTR_RE = Regex("""\blat\s*=\s*["']([-+]?\d+(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
    private val LON_ATTR_RE = Regex("""\blon\s*=\s*["']([-+]?\d+(?:\.\d+)?)["']""", RegexOption.IGNORE_CASE)
    private val WPT_TAG_RE = Regex("""<wpt\b([^>]*)>([\s\S]*?)</wpt>""", RegexOption.IGNORE_CASE)
    private val RTEPT_TAG_RE = Regex("""<rtept\b([^>]*)>([\s\S]*?)</rtept>""", RegexOption.IGNORE_CASE)
    private val NAME_TAG_RE = Regex("""<name\b[^>]*>([\s\S]*?)</name>""", RegexOption.IGNORE_CASE)
    private val TYPE_TAG_RE = Regex("""<(?:type|sym)\b[^>]*>([\s\S]*?)</(?:type|sym)>""", RegexOption.IGNORE_CASE)
    private val DESC_TAG_RE = Regex("""<(?:desc|cmt)\b[^>]*>([\s\S]*?)</(?:desc|cmt)>""", RegexOption.IGNORE_CASE)
    private val CDATA_RE = Regex("""<!\[CDATA\[([\s\S]*?)]]>""")
    private val STRIP_TAGS_RE = Regex("""<[^>]+>""")

    private fun xmlEscape(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun cleanXmlText(raw: String, maxLen: Int = 80): String = raw
        .replace(CDATA_RE, "$1")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace(STRIP_TAGS_RE, "")
        .trim()
        .take(maxLen)

    private fun isoUtc(ms: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(ms))
    }

    /**
     * Serializes a desert trail and optional camp waypoint into standard GPX 1.1 XML.
     */
    fun exportToGpx(
        trailName: String,
        points: List<Pt>,
        campSpot: ConvoyCampSpot? = null
    ): String {
        val cleanName = xmlEscape(trailName.trim().ifBlank { "مسار كشتة - سيارتي" })
        val sb = StringBuilder(points.size * 84 + 512)
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<gpx version="1.1" creator="Sayarati" xmlns="http://www.topografix.com/GPX/1/1">""").append('\n')
        sb.append("  <metadata><name>").append(cleanName).append("</name></metadata>\n")

        if (campSpot != null && campSpot.lat.isFinite() && campSpot.lng.isFinite()) {
            sb.append(
                String.format(
                    Locale.US,
                    """  <wpt lat="%.6f" lon="%.6f"><name>%s</name><type>CAMP</type></wpt>""",
                    campSpot.lat,
                    campSpot.lng,
                    xmlEscape(campSpot.name.ifBlank { "موقع المخيم" })
                )
            ).append('\n')
        }

        sb.append("  <trk>\n")
        sb.append("    <name>").append(cleanName).append("</name>\n")
        sb.append("    <trkseg>\n")
        for (pt in points) {
            if (!pt.lat.isFinite() || !pt.lng.isFinite()) continue
            if (pt.lat !in -90.0..90.0 || pt.lng !in -180.0..180.0) continue
            sb.append(
                String.format(
                    Locale.US,
                    """      <trkpt lat="%.6f" lon="%.6f">""",
                    pt.lat,
                    pt.lng
                )
            )
            if (pt.t > 0L) {
                sb.append("<time>").append(isoUtc(pt.t)).append("</time>")
            }
            sb.append("</trkpt>\n")
        }
        sb.append("    </trkseg>\n")
        sb.append("  </trk>\n")
        sb.append("</gpx>\n")
        return sb.toString()
    }

    /**
     * Extracts ALL `<wpt>` waypoints (with `<name>`, `<type>`/`<sym>`, and `<desc>`/`<cmt>`)
     * from a GPX document, supporting any attribute order and up to 50,000 landmarks.
     */
    fun parseWaypoints(xml: String): Pair<List<GpxWaypoint>, Int> {
        if (xml.isBlank()) return emptyList<GpxWaypoint>() to 0
        val out = ArrayList<GpxWaypoint>(256)
        var skipped = 0

        fun scanTag(regex: Regex) {
            for (m in regex.findAll(xml)) {
                if (out.size >= MAX_IMPORT_WAYPOINTS) break
                val attrs = m.groupValues[1]
                val body = m.groupValues[2]
                val lat = LAT_ATTR_RE.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                val lng = LON_ATTR_RE.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite() ||
                    lat !in -90.0..90.0 || lng !in -180.0..180.0 || (lat == 0.0 && lng == 0.0)
                ) {
                    skipped++
                    continue
                }
                val rawName = NAME_TAG_RE.find(body)?.groupValues?.getOrNull(1)?.let { cleanXmlText(it, 80) }.orEmpty()
                val rawType = TYPE_TAG_RE.find(body)?.groupValues?.getOrNull(1)?.let { cleanXmlText(it, 48) }.orEmpty()
                val rawDesc = DESC_TAG_RE.find(body)?.groupValues?.getOrNull(1)?.let { cleanXmlText(it, 120) }.orEmpty()
                if (rawName.isBlank()) {
                    skipped++
                    continue
                }
                out.add(GpxWaypoint(name = rawName, lat = lat, lng = lng, type = rawType, desc = rawDesc))
            }
        }

        scanTag(WPT_TAG_RE)
        // Fallback to named <rtept> entries only if the GPX file contains zero <wpt> tags
        if (out.isEmpty()) {
            scanTag(RTEPT_TAG_RE)
        }
        return out to skipped
    }

    /**
     * Converts GPX waypoints directly into classified `NamedPlace` records aligned with Rahhal/Sayyari zoom tiers.
     */
    fun parseWaypointsToNamedPlaces(xml: String): Pair<List<NamedPlace>, Int> {
        val (wpts, skippedInitial) = parseWaypoints(xml)
        var skipped = skippedInitial
        val places = ArrayList<NamedPlace>(wpts.size)
        for (w in wpts) {
            if (w.name.length < 2) {
                skipped++
                continue
            }
            val kind = OsmNamesRepo.classifyCustomDesertKind(w.name, w.type, w.desc)
            val rank = when (kind) {
                "reserve", "nafud" -> 2
                "jabal", "wadi", "dahl", "laba" -> 3
                else -> 4
            }
            places.add(NamedPlace(name = w.name, kind = kind, lat = w.lat, lng = w.lng, rank = rank))
        }
        return places to skipped
    }

    /**
     * Parses a GPX 1.1/1.0 XML document (tracks `<trkpt>`, routes `<rtept>`, optional camp pin,
     * AND all `<wpt>` desert waypoints with `<name>`, `<type>`, `<desc>`).
     */
    fun parseGpx(xml: String): GpxImportResult {
        if (xml.isBlank()) return GpxImportResult("مسار مستورد", emptyList(), null, emptyList())

        val nameMatch = Regex("""<trk>[\s\S]*?<name>([\s\S]*?)</name>""", RegexOption.IGNORE_CASE).find(xml)
            ?: Regex("""<metadata>[\s\S]*?<name>([\s\S]*?)</name>""", RegexOption.IGNORE_CASE).find(xml)
            ?: Regex("""<name>([\s\S]*?)</name>""", RegexOption.IGNORE_CASE).find(xml)
        val rawName = nameMatch?.groupValues?.getOrNull(1)
            ?.let { cleanXmlText(it, 80) }
            .orEmpty()
            .ifBlank { "مسار كشتة مستورد" }

        // Parse track or route points
        val ptRegex = Regex(
            """<(?:trkpt|rtept)\b[^>]*\blat=["'](-?\d+(?:\.\d+)?)["'][^>]*\blon=["'](-?\d+(?:\.\d+)?)["'][^>]*>|<(?:\s*)(?:trkpt|rtept)\b[^>]*\blon=["'](-?\d+(?:\.\d+)?)["'][^>]*\blat=["'](-?\d+(?:\.\d+)?)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        val points = ArrayList<Pt>(128)
        val now = System.currentTimeMillis()
        var idx = 0
        for (m in ptRegex.findAll(xml)) {
            if (points.size >= MAX_IMPORT_POINTS) break
            val latStr = m.groupValues[1].ifBlank { m.groupValues[4] }
            val lngStr = m.groupValues[2].ifBlank { m.groupValues[3] }
            val lat = latStr.toDoubleOrNull() ?: continue
            val lng = lngStr.toDoubleOrNull() ?: continue
            if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                points.add(Pt(lat = lat, lng = lng, t = now + idx * 1000L))
                idx++
            }
        }

        // Parse ALL <wpt> waypoints (not just the first!)
        val (waypoints, _) = parseWaypoints(xml)
        val campWpt = waypoints.firstOrNull { it.type.equals("CAMP", ignoreCase = true) }
            ?: if (waypoints.size == 1 && points.size >= 2) waypoints.first() else null
        val campSpot = campWpt?.let { w ->
            ConvoyCampSpot(
                name = w.name.ifBlank { "موقع المخيم" },
                lat = w.lat,
                lng = w.lng,
                setBy = "GPX"
            )
        }

        return GpxImportResult(
            name = rawName,
            points = points,
            campSpot = campSpot,
            waypoints = waypoints
        )
    }

    /**
     * Writes the GPX trail to app cache and opens the Android share sheet via FileProvider.
     */
    fun writeAndShareGpx(
        context: Context,
        trailName: String,
        points: List<Pt>,
        campSpot: ConvoyCampSpot? = null
    ): Result<File> = runCatching {
        require(points.size >= 2) { "لا توجد نقاط كافية لتصدير المسار" }
        val dir = File(context.cacheDir, "gpx_trails").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(dir, "sayarati_trail_$stamp.gpx")
        file.writeText(exportToGpx(trailName, points, campSpot), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, trailName)
            putExtra(Intent.EXTRA_TEXT, "مسار كشتة آمن من تطبيق سيارتي ($trailName) — افتحه داخل تطبيق سيارتي للقيادة على نفس الأثر بدون إنترنت.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "مشاركة مسار الكشتة (GPX)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        file
    }
}
