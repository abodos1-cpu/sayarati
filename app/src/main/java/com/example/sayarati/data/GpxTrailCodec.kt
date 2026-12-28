package com.example.sayarati.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.sayarati.model.ConvoyCampSpot
import com.example.sayarati.model.Pt
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class GpxImportResult(
    val name: String,
    val points: List<Pt>,
    val campSpot: ConvoyCampSpot?
)

/**
 * Pure Kotlin GPX 1.1 encoder/decoder for offline desert safe-trail sharing among convoy members.
 * Works 100% offline with zero extra dependencies and uses Android FileProvider (zero storage permissions).
 */
object GpxTrailCodec {

    private const val MAX_IMPORT_POINTS = 10_000

    private fun xmlEscape(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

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
     * Parses a GPX 1.1/1.0 XML document (tracks `<trkpt>`, routes `<rtept>`, and optional `<wpt>` camp pin).
     */
    fun parseGpx(xml: String): GpxImportResult {
        if (xml.isBlank()) return GpxImportResult("مسار مستورد", emptyList(), null)

        val nameMatch = Regex("""<trk>[\s\S]*?<name>(.*?)</name>""", RegexOption.IGNORE_CASE).find(xml)
            ?: Regex("""<name>(.*?)</name>""", RegexOption.IGNORE_CASE).find(xml)
        val rawName = nameMatch?.groupValues?.getOrNull(1)
            ?.replace("&amp;", "&")
            ?.replace("&lt;", "<")
            ?.replace("&gt;", ">")
            ?.replace("&quot;", "\"")
            ?.replace("&apos;", "'")
            ?.trim()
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

        // Parse optional camp waypoint (<wpt>)
        val wptRegex = Regex(
            """<wpt\b[^>]*\blat=["'](-?\d+(?:\.\d+)?)["'][^>]*\blon=["'](-?\d+(?:\.\d+)?)["'][^>]*>([\s\S]*?)</wpt>""",
            RegexOption.IGNORE_CASE
        )
        val wptMatch = wptRegex.find(xml)
        val campSpot = wptMatch?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            val body = m.groupValues[3]
            val wptName = Regex("""<name>(.*?)</name>""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "موقع المخيم" }
            if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
                ConvoyCampSpot(name = wptName, lat = lat, lng = lng, setBy = "GPX")
            } else null
        }

        return GpxImportResult(name = rawName, points = points, campSpot = campSpot)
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
