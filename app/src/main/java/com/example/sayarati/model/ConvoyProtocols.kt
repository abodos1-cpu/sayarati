package com.example.sayarati.model

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/**
 * Rich Convoy Emergency & Status types for both City & Desert ("القافلة").
 *
 * Every type maps cleanly onto one of the 4 Firestore security-rule validated statuses
 * (`ok`, `stop`, `stuck`, `gather`) plus a compact ASCII tag inside `statusNote` (<= 80 chars),
 * guaranteeing 100% zero-permission-error compatibility with deployed Firestore rules.
 */
enum class ConvoyEmergencyType(
    val id: String,
    val firestoreStatus: String,
    val tag: String,
    val label: String,
    val shortMapTag: String,
    val colorHex: String,
    val color: Color,
    val isUrgentSos: Boolean
) {
    OK(
        id = "ok",
        firestoreStatus = "ok",
        tag = "",
        label = "✅ الوضع تمام",
        shortMapTag = "",
        colorHex = "#10B981",
        color = Color(0xFF10B981),
        isUrgentSos = false
    ),
    STUCK(
        id = "stuck",
        firestoreStatus = "stuck",
        tag = "[STUCK]",
        label = "🏜️ غرزت",
        shortMapTag = "غرزت!",
        colorHex = "#EF4444",
        color = Color(0xFFEF4444),
        isUrgentSos = true
    ),
    BROKEN(
        id = "broken",
        firestoreStatus = "stuck",
        tag = "[BROKEN]",
        label = "🔧 تعطلت",
        shortMapTag = "تعطلت!",
        colorHex = "#F97316",
        color = Color(0xFFF97316),
        isUrgentSos = true
    ),
    LOST(
        id = "lost",
        firestoreStatus = "stuck",
        tag = "[LOST]",
        label = "🧭 ضيعت",
        shortMapTag = "ضيعت!",
        colorHex = "#EAB308",
        color = Color(0xFFEAB308),
        isUrgentSos = true
    ),
    CRASH(
        id = "crash",
        firestoreStatus = "stuck",
        tag = "[CRASH]",
        label = "🚨 صدمت / حادث",
        shortMapTag = "حادث!",
        colorHex = "#DC2626",
        color = Color(0xFFDC2626),
        isUrgentSos = true
    ),
    TOW(
        id = "tow",
        firestoreStatus = "stuck",
        tag = "[TOW]",
        label = "🪝 أحتاج سحب / ونش",
        shortMapTag = "ونش!",
        colorHex = "#EA580C",
        color = Color(0xFFEA580C),
        isUrgentSos = true
    ),
    FUEL(
        id = "fuel",
        firestoreStatus = "stop",
        tag = "[FUEL]",
        label = "⛽ نقص بنزين",
        shortMapTag = "بنزين",
        colorHex = "#F59E0B",
        color = Color(0xFFF59E0B),
        isUrgentSos = false
    ),
    COFFEE(
        id = "coffee",
        firestoreStatus = "stop",
        tag = "[COFFEE]",
        label = "☕ فنجان قهوة / استراحة",
        shortMapTag = "استراحة",
        colorHex = "#D97706",
        color = Color(0xFFD97706),
        isUrgentSos = false
    ),
    STOP(
        id = "stop",
        firestoreStatus = "stop",
        tag = "[STOP]",
        label = "🛑 توقف مؤقت",
        shortMapTag = "متوقف",
        colorHex = "#F59E0B",
        color = Color(0xFFF59E0B),
        isUrgentSos = false
    ),
    CAMP(
        id = "camp",
        firestoreStatus = "gather",
        tag = "[CAMP]",
        label = "⛺ موقع التخييم",
        shortMapTag = "المخيم ⛺",
        colorHex = "#3B82F6",
        color = Color(0xFF3B82F6),
        isUrgentSos = false
    );

    companion object {
        fun byId(id: String): ConvoyEmergencyType =
            entries.firstOrNull { it.id == id } ?: OK
    }
}

data class DecodedConvoyStatus(
    val type: ConvoyEmergencyType,
    val cleanNote: String,
    val isUrgentSos: Boolean = type.isUrgentSos,
    val isCampSpot: Boolean = type == ConvoyEmergencyType.CAMP
)

data class ConvoyQuickMessagePreset(
    val id: String,
    val emoji: String,
    val text: String,
    val type: ConvoyEmergencyType = ConvoyEmergencyType.OK,
    val isCustom: Boolean = false
)

data class ConvoyCampSpot(
    val name: String,
    val lat: Double,
    val lng: Double,
    val setBy: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("lat", lat)
        put("lng", lng)
        put("setBy", setBy)
        put("updatedAt", updatedAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): ConvoyCampSpot? {
            val lat = obj.optDouble("lat", Double.NaN)
            val lng = obj.optDouble("lng", Double.NaN)
            if (!lat.isFinite() || !lng.isFinite() || (lat == 0.0 && lng == 0.0)) return null
            return ConvoyCampSpot(
                name = obj.optString("name", "موقع التخييم").ifBlank { "موقع التخييم" },
                lat = lat,
                lng = lng,
                setBy = obj.optString("setBy", ""),
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }
}

object ConvoyProtocolCodec {
    private const val MAX_NOTE_LEN = 80
    private const val MSG_PREFIX = "[MSG]"

    val defaultQuickMessages: List<ConvoyQuickMessagePreset> = listOf(
        ConvoyQuickMessagePreset("deflate", "💨", "توقفوا ننسّم الكفرات", ConvoyEmergencyType.STOP),
        ConvoyQuickMessagePreset("bump", "⚠️", "انتبهوا مطب / حفرة", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("rabada", "🏜️", "رباضة قوية انتبهوا!", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("steep", "⛰️", "منحدر خطر انتبهوا!", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("coffee", "☕", "فنجان قهوة — وقفة استراحة", ConvoyEmergencyType.COFFEE),
        ConvoyQuickMessagePreset("camp_great", "⛺", "المكان ممتاز للتخييم", ConvoyEmergencyType.CAMP),
        ConvoyQuickMessagePreset("continue", "🚙", "أكملوا بلحقكم", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("camels", "🐪", "إبل أو حيوانات على الطريق", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("wadi", "🌊", "تجمع سيول / شعيب يجري", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("curve", "↪️", "خففوا السرعة — منعطف حاد", ConvoyEmergencyType.OK),
        ConvoyQuickMessagePreset("fuel_near", "⛽", "نحتاج أقرب محطة بنزين", ConvoyEmergencyType.FUEL),
        ConvoyQuickMessagePreset("arrived", "✅", "وصلت بالسلامة", ConvoyEmergencyType.OK)
    )

    /**
     * Encodes a rich emergency type + note into a Firestore-safe (status, statusNote <= 80 chars) pair.
     */
    fun encode(type: ConvoyEmergencyType, note: String = ""): Pair<String, String> {
        val cleaned = note.trim().replace("\n", " ")
        val tagged = when {
            type.tag.isNotEmpty() && cleaned.isNotEmpty() -> "${type.tag} $cleaned"
            type.tag.isNotEmpty() -> type.tag
            cleaned.isNotEmpty() -> "$MSG_PREFIX $cleaned"
            else -> ""
        }
        return type.firestoreStatus to tagged.take(MAX_NOTE_LEN)
    }

    /**
     * Decodes a Firestore (status, statusNote) pair back into the rich ConvoyEmergencyType + display text.
     */
    fun decode(firestoreStatus: String, rawNote: String): DecodedConvoyStatus {
        val trimmed = rawNote.trim()
        val matchedByTag = ConvoyEmergencyType.entries
            .firstOrNull { it.tag.isNotEmpty() && trimmed.startsWith(it.tag) }
        if (matchedByTag != null) {
            val clean = trimmed.removePrefix(matchedByTag.tag).trim()
            return DecodedConvoyStatus(type = matchedByTag, cleanNote = clean)
        }
        val cleanMsg = if (trimmed.startsWith(MSG_PREFIX)) {
            trimmed.removePrefix(MSG_PREFIX).trim()
        } else {
            trimmed
        }
        val fallbackType = when (firestoreStatus) {
            "stuck" -> ConvoyEmergencyType.STUCK
            "stop" -> ConvoyEmergencyType.STOP
            "gather" -> ConvoyEmergencyType.CAMP
            else -> ConvoyEmergencyType.OK
        }
        return DecodedConvoyStatus(type = fallbackType, cleanNote = cleanMsg)
    }

    /**
     * Builds a clear Saudi Arabic spoken announcement for incoming convoy alerts & quick messages.
     */
    fun buildSpokenAnnouncement(
        memberName: String,
        decoded: DecodedConvoyStatus,
        distanceMeters: Double? = null,
        bearingDeg: Double? = null
    ): String? {
        val locSuffix = if (distanceMeters != null && bearingDeg != null && distanceMeters >= 30.0) {
            " على بُعد ${GeoMath.fmtDist(distanceMeters)} باتجاه ${GeoMath.dirName(bearingDeg)}"
        } else {
            ""
        }
        return when (decoded.type) {
            ConvoyEmergencyType.STUCK -> "تنبيه عاجل من القافلة، $memberName غرز ويطلب فزعة$locSuffix"
            ConvoyEmergencyType.BROKEN -> "تنبيه عاجل من القافلة، $memberName تعطلت سيارته ويحتاج مساعدة$locSuffix"
            ConvoyEmergencyType.LOST -> "تنبيه عاجل من القافلة، $memberName ضيع الطريق$locSuffix"
            ConvoyEmergencyType.CRASH -> "تنبيه طارئ جداً من القافلة، $memberName يبلغ عن حادث$locSuffix"
            ConvoyEmergencyType.TOW -> "تنبيه عاجل من القافلة، $memberName يحتاج سحب أو ونش$locSuffix"
            ConvoyEmergencyType.FUEL -> "تنبيه من القافلة، $memberName عنده نقص بنزين$locSuffix"
            ConvoyEmergencyType.COFFEE -> "رسالة من القافلة، $memberName يدعوكم لفنجان قهوة واستراحة$locSuffix"
            ConvoyEmergencyType.STOP -> {
                if (decoded.cleanNote.isNotBlank()) "تنبيه من القافلة، $memberName يقول: ${decoded.cleanNote}"
                else "تنبيه من القافلة، $memberName متوقف الآن$locSuffix"
            }
            ConvoyEmergencyType.CAMP -> {
                val campLabel = decoded.cleanNote.ifBlank { "موقع التخييم" }
                "تحديث من القافلة، $memberName حدّد $campLabel$locSuffix"
            }
            ConvoyEmergencyType.OK -> {
                if (decoded.cleanNote.isNotBlank()) "رسالة من القافلة، $memberName يقول: ${decoded.cleanNote}"
                else null
            }
        }
    }

    fun serializeCustomMessages(list: List<String>): String {
        val arr = JSONArray()
        list.map { it.trim().take(64) }.filter { it.isNotEmpty() }.distinct().take(24).forEach { arr.put(it) }
        return arr.toString()
    }

    fun parseCustomMessages(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim().take(64)
                if (s.isNotEmpty()) out.add(s)
            }
        }
        return out
    }
}
