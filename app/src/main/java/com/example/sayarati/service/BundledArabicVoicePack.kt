package com.example.sayarati.service

import android.content.Context
import android.content.res.AssetFileDescriptor
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * 100% offline bundled human Arabic navigation voice pack (`app/src/main/assets/voice_pack/`).
 *
 * Uses the 144 studio-recorded human Ogg Vorbis voice clips embedded directly in the APK so
 * navigation guidance, distances, roundabouts, speed cameras, speeding warnings, and road alerts
 * work instantly with 0ms latency, zero internet, zero API keys, and ZERO robotic TTS.
 */
object BundledArabicVoicePack {
    const val ASSET_DIR = "voice_pack"
    const val CLIP_COUNT = 144

    private val availableClips: Set<String> = setOf(
        "1.ogg", "2.ogg", "3.ogg", "4.ogg", "5.ogg", "6.ogg", "7.ogg", "8.ogg", "9.ogg", "10.ogg",
        "11.ogg", "12.ogg", "13.ogg", "14.ogg", "15.ogg", "16.ogg", "17.ogg", "18.ogg", "19.ogg",
        "20.ogg", "20_acc.ogg", "25.ogg", "30.ogg", "35.ogg", "40.ogg", "45.ogg", "50.ogg",
        "55.ogg", "60.ogg", "65.ogg", "70.ogg", "75.ogg", "80.ogg", "85.ogg", "90.ogg", "95.ogg",
        "100.ogg", "150.ogg", "200.ogg", "250.ogg", "300.ogg", "350.ogg", "400.ogg", "450.ogg",
        "500.ogg", "550.ogg", "600.ogg", "650.ogg", "700.ogg", "750.ogg", "800.ogg", "850.ogg",
        "900.ogg", "1000.ogg", "2000.ogg", "3000.ogg", "4000.ogg", "5000.ogg", "6000.ogg",
        "7000.ogg", "8000.ogg", "9000.ogg",
        "1st.ogg", "2nd.ogg", "3rd.ogg", "4th.ogg", "5th.ogg", "6th.ogg", "7th.ogg", "8th.ogg",
        "9th.ogg", "10th.ogg", "11th.ogg", "12th.ogg", "13th.ogg", "14th.ogg", "15th.ogg",
        "16th.ogg", "17th.ogg",
        "1_hour.ogg", "1_minute.ogg", "1_tenth_of_a_mile.ogg",
        "after.ogg", "and.ogg", "and_arrive_destination.ogg", "and_arrive_intermediate.ogg",
        "and_arrive_waypoint.ogg", "around.ogg", "around_1_kilometer.ogg", "around_1_mile.ogg",
        "attention.ogg", "back_on_route.ogg", "border_control.ogg", "distance.ogg",
        "exceed_limit.ogg", "exit.ogg", "feet.ogg", "follow.ogg", "go_ahead.ogg", "hours.ogg",
        "kilometers.ogg", "left.ogg", "left_keep.ogg", "left_sh.ogg", "left_sl.ogg",
        "less_a_minute.ogg", "less_than.ogg", "location_lost.ogg", "location_recovered.ogg",
        "make_uturn.ogg", "make_uturn_wp.ogg", "meter.ogg", "miles.ogg", "minutes.ogg",
        "more_than.ogg", "off_route.ogg", "on.ogg", "onto.ogg", "pedestrian_crosswalk.ogg",
        "prepare.ogg", "prepare_roundabout.ogg", "railroad_crossing.ogg",
        "reached_destination.ogg", "reached_intermediate.ogg", "reached_waypoint.ogg",
        "right.ogg", "right_keep.ogg", "right_sh.ogg", "right_sl.ogg", "roundabout.ogg",
        "route_calculate.ogg", "route_is.ogg", "speed_camera.ogg", "stop.ogg", "take.ogg",
        "tenths_of_a_mile.ogg", "then.ogg", "time.ogg", "to.ogg", "toll_booth.ogg",
        "toward.ogg", "traffic_calming.ogg", "tunnel.ogg", "yards.ogg"
    )

    fun hasClip(fileName: String): Boolean = fileName in availableClips

    fun assetPath(fileName: String): String = "$ASSET_DIR/$fileName"

    fun openAssetFd(context: Context, fileName: String): AssetFileDescriptor? {
        if (fileName !in availableClips) return null
        return runCatching { context.assets.openFd(assetPath(fileName)) }.getOrNull()
    }

    /**
     * Fallback extractor if a packaging environment ever compressed an `.ogg` asset.
     */
    fun extractToCacheIfNeeded(context: Context, fileName: String): File? {
        if (fileName !in availableClips) return null
        val dir = File(context.cacheDir, "sayarati_bundled_voice").apply { mkdirs() }
        val out = File(dir, fileName)
        if (out.exists() && out.length() > 256L) return out
        return runCatching {
            context.assets.open(assetPath(fileName)).use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
            if (out.exists() && out.length() > 256L) out else null
        }.getOrNull()
    }

    /**
     * Maps any Arabic navigation or road-alert phrase (colloquial Saudi or standard Arabic)
     * into a natural sequence of bundled human `.ogg` clips.
     *
     * Examples:
     * - "بعد ثلاثمية متر خذ يمين" -> ["after.ogg", "300.ogg", "meter.ogg", "right.ogg"]
     * - "انتبه، قدامك كاميرا ساهر، هدّ السرعة" -> ["attention.ogg", "speed_camera.ogg"]
     * - "تجاوزت السرعة يا الغالي" -> ["attention.ogg", "exceed_limit.ogg"]
     * - "ادخل الدوار وخذ المخرج الثاني" -> ["roundabout.ogg", "take.ogg", "exit.ogg", "2nd.ogg"]
     */
    fun resolveClipSequence(rawText: String): List<String> {
        val text = normalizeArabic(rawText)
        if (text.isBlank()) return emptyList()

        val clips = mutableListOf<String>()
        val distanceClips = extractDistancePrefix(text)

        // 1. High-priority road safety & GPS alerts
        when {
            containsAny(text, "ساهر", "رادار", "كاميرا السرعة", "مراقبة السرعة") -> {
                if (distanceClips.isNotEmpty()) {
                    clips += "attention.ogg"
                    clips += distanceClips
                    clips += "speed_camera.ogg"
                } else {
                    clips += listOf("attention.ogg", "speed_camera.ogg")
                }
                return clips.filter(::hasClip)
            }

            containsAny(text, "تجاوزت السرعة", "الحد الاقصى للسرعة", "لا تسرع", "هدي السرعة", "سرعة زائدة", "هد يا الغالي") -> {
                return listOf("attention.ogg", "exceed_limit.ogg").filter(::hasClip)
            }

            containsAny(text, "نقطة تفتيش", "مراقبة الحدود", "منفذ حدودي") -> {
                return listOf("attention.ogg", "border_control.ogg").filter(::hasClip)
            }

            containsAny(text, "قطار", "سكة حديد") -> {
                return listOf("attention.ogg", "railroad_crossing.ogg").filter(::hasClip)
            }

            containsAny(text, "معبر مشاة", "عبور مشاة", "مشاة") -> {
                return listOf("attention.ogg", "pedestrian_crosswalk.ogg").filter(::hasClip)
            }

            containsAny(text, "رسوم", "كشك تحصيل", "بوابة رسوم") -> {
                return listOf("attention.ogg", "toll_booth.ogg").filter(::hasClip)
            }

            containsAny(text, "نفق") -> {
                if (distanceClips.isNotEmpty()) {
                    clips += "attention.ogg"
                    clips += distanceClips
                    clips += "tunnel.ogg"
                    return clips.filter(::hasClip)
                }
                return listOf("attention.ogg", "tunnel.ogg").filter(::hasClip)
            }

            containsAny(text, "مطب", "حفرة", "حفره", "زحمة", "زحمه", "ازدحام", "تهدئة", "تخفيف") -> {
                if (distanceClips.isNotEmpty()) {
                    clips += "attention.ogg"
                    clips += distanceClips
                    clips += "traffic_calming.ogg"
                } else {
                    clips += listOf("attention.ogg", "traffic_calming.ogg")
                }
                return clips.filter(::hasClip)
            }

            containsAny(text, "اشارة", "اشاره", "قف", "لافتة توقف") -> {
                return listOf("attention.ogg", "stop.ogg").filter(::hasClip)
            }

            containsAny(text, "جي بي اس", "اشارة الموقع", "gps") && containsAny(text, "فقد", "انقطع", "متوقف") -> {
                return listOf("location_lost.ogg").filter(::hasClip)
            }

            containsAny(text, "جي بي اس", "اشارة الموقع", "gps") && containsAny(text, "استعاد", "تعاف", "عاد") -> {
                return listOf("location_recovered.ogg").filter(::hasClip)
            }

            containsAny(text, "انحرفت", "ابتعدت عن", "خرجت عن المسار", "خارج المسار") -> {
                return listOf("attention.ogg", "off_route.ogg").filter(::hasClip)
            }

            containsAny(text, "عدت الى الطريق", "رجعت للمسار", "العودة للمسار") -> {
                return listOf("back_on_route.ogg").filter(::hasClip)
            }

            containsAny(text, "اعادة المسار", "نعيد لك المسار", "اعادة حساب", "يعاد حساب") -> {
                return listOf("route_calculate.ogg").filter(::hasClip)
            }

            containsAny(text, "وصلنا", "وصلت الى وجهتك", "وصلت لوجهتك", "الحمد لله على السلامة") -> {
                return listOf("reached_destination.ogg").filter(::hasClip)
            }
        }

        // 2. Turn-by-turn navigation maneuvers (with optional natural distance prefix!)
        val maneuverClips = resolveManeuverClips(text, hasDistancePrefix = distanceClips.isNotEmpty())
        if (maneuverClips.isNotEmpty()) {
            if (distanceClips.isNotEmpty()) {
                clips += distanceClips
            }
            clips += maneuverClips
            return clips.filter(::hasClip)
        }

        // 3. Route start / convoy / general road alert fallbacks (always human, never robotic)
        if (containsAny(text, "توكلنا", "بدات الملاحة", "بدأت الملاحة", "درب السلامة")) {
            return listOf("go_ahead.ogg").filter(::hasClip)
        }

        if (containsAny(text, "انتبه", "تحذير", "خطر", "قافلة", "غراز", "طوارئ", "حادث")) {
            return listOf("attention.ogg").filter(::hasClip)
        }

        return listOf("attention.ogg").filter(::hasClip)
    }

    private fun resolveManeuverClips(text: String, hasDistancePrefix: Boolean): List<String> {
        // U-turn
        if (containsAny(text, "فوق تحت", "يوتيرن", "التفاف", "التف الى الوراء", "ارجع عكس")) {
            return listOf("make_uturn.ogg")
        }

        // Roundabout (+ optional exit ordinal) — NEVER match bare "الدائري" (Saudi Ring Roads like الطريق الدائري الشرقي!)
        if (containsAny(text, "دوار", "الدوار", "مسار دائري")) {
            val exitOrdinal = extractOrdinalClip(text)
            return when {
                exitOrdinal != null -> listOf("roundabout.ogg", "take.ogg", "exit.ogg", exitOrdinal)
                hasDistancePrefix || containsAny(text, "استعد", "قرب") -> listOf("prepare_roundabout.ogg")
                else -> listOf("roundabout.ogg")
            }
        }

        // Right turns
        if (containsAny(text, "يمين")) {
            return when {
                containsAny(text, "بشكل حاد", "حاد") -> listOf("right_sh.ogg")
                containsAny(text, "قليلا", "خفيف") -> listOf("right_sl.ogg")
                containsAny(text, "الزم اليمين", "خلك يمين", "امسك اليمين") -> listOf("right_keep.ogg")
                else -> listOf("right.ogg")
            }
        }

        // Left turns
        if (containsAny(text, "يسار")) {
            return when {
                containsAny(text, "بشكل حاد", "حاد") -> listOf("left_sh.ogg")
                containsAny(text, "قليلا", "خفيف") -> listOf("left_sl.ogg")
                containsAny(text, "الزم اليسار", "خلك يسار", "امسك اليسار") -> listOf("left_keep.ogg")
                else -> listOf("left.ogg")
            }
        }

        // Straight / continue
        if (containsAny(text, "سيده", "سيدة", "للامام", "الامام", "مباشرة", "استمر", "كمل")) {
            return listOf("go_ahead.ogg")
        }

        // Highway exit
        if (containsAny(text, "مخرج", "المخرج")) {
            val exitOrdinal = extractOrdinalClip(text)
            return if (exitOrdinal != null) {
                listOf("take.ogg", "exit.ogg", exitOrdinal)
            } else {
                listOf("take.ogg", "exit.ogg")
            }
        }

        return emptyList()
    }

    /**
     * Parses spoken Arabic or numeric distances into `"after.ogg" + number + unit` clips.
     */
    internal fun extractDistancePrefix(text: String): List<String> {
        // Explicit kilometers
        if (containsAny(text, "كيلو واحد", "كيلومتر واحد", "1 كيلو", "1 كم")) {
            return listOf("after.ogg", "around_1_kilometer.ogg")
        }
        if (containsAny(text, "كيلوين", "كيلومترين", "2 كيلو", "2 كم")) {
            return listOf("after.ogg", "2.ogg", "kilometers.ogg")
        }
        val kmNumMatch = Regex("(\\d+)\\s*(?:كيلو|كيلومتر|كم)").find(text)
        if (kmNumMatch != null) {
            val km = kmNumMatch.groupValues[1].toIntOrNull()
            if (km != null && km in 1..20) {
                return if (km == 1) {
                    listOf("after.ogg", "around_1_kilometer.ogg")
                } else {
                    val numClip = "$km.ogg"
                    if (hasClip(numClip)) listOf("after.ogg", numClip, "kilometers.ogg") else emptyList()
                }
            }
        }

        // Numeric meters (e.g. "بعد 300 متر" or "200 م")
        val meterNumMatch = Regex("(\\d+)\\s*(?:متر|م\\b)").find(text)
        if (meterNumMatch != null) {
            val rawM = meterNumMatch.groupValues[1].toIntOrNull()
            if (rawM != null && rawM >= 10) {
                val clip = nearestMeterNumberClip(rawM)
                if (clip != null) return listOf("after.ogg", clip, "meter.ogg")
            }
        }

        // Spoken Saudi / Arabic meter words (matches VoiceEngine.formatArabicDistance)
        val wordMeters: List<Pair<List<String>, String>> = listOf(
            listOf("تسعمية", "تسعمائة", "تسعمئه") to "900.ogg",
            listOf("ثمانمية", "ثمانمائة", "ثمانمئه") to "800.ogg",
            listOf("سبعمية", "سبعمائة", "سبعمئه") to "700.ogg",
            listOf("ستمية", "ستمائة", "ستمئه") to "600.ogg",
            listOf("خمسمية", "خمسمائة", "خمسمئه") to "500.ogg",
            listOf("اربعمية", "اربعمائة", "اربعمئه") to "400.ogg",
            listOf("ثلاثمية وخمسين", "ثلاثمائة وخمسون", "ثلاثمئه وخمسين") to "350.ogg",
            listOf("ثلاثمية", "ثلاثمائة", "ثلاثمئه") to "300.ogg",
            listOf("ميتين وخمسين", "مئتين وخمسين", "مئتان وخمسون") to "250.ogg",
            listOf("ميتين", "مئتين", "مئتان") to "200.ogg",
            listOf("مية وخمسين", "مئة وخمسين", "مائة وخمسين") to "150.ogg",
            listOf("مية متر", "مئة متر", "مائة متر") to "100.ogg",
            listOf("ثمانين متر", "ثمانون متر") to "80.ogg",
            listOf("خمسين متر", "خمسون متر") to "50.ogg",
            listOf("ثلاثين متر", "ثلاثون متر") to "30.ogg"
        )
        for ((patterns, numClip) in wordMeters) {
            if (patterns.any { text.contains(it) }) {
                return listOf("after.ogg", numClip, "meter.ogg")
            }
        }
        return emptyList()
    }

    private fun nearestMeterNumberClip(meters: Int): String? {
        val candidates = intArrayOf(
            10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 95,
            100, 150, 200, 250, 300, 350, 400, 450, 500, 550, 600, 650, 700, 750, 800, 850, 900, 1000
        )
        val best = candidates.minByOrNull { kotlin.math.abs(it - meters) } ?: return null
        val name = "$best.ogg"
        return if (hasClip(name)) name else null
    }

    private fun extractOrdinalClip(text: String): String? = when {
        containsAny(text, "الاول", "المخرج 1", "مخرج 1") -> "1st.ogg"
        containsAny(text, "الثاني", "المخرج 2", "مخرج 2") -> "2nd.ogg"
        containsAny(text, "الثالث", "المخرج 3", "مخرج 3") -> "3rd.ogg"
        containsAny(text, "الرابع", "المخرج 4", "مخرج 4") -> "4th.ogg"
        containsAny(text, "الخامس", "المخرج 5", "مخرج 5") -> "5th.ogg"
        containsAny(text, "السادس", "المخرج 6", "مخرج 6") -> "6th.ogg"
        else -> null
    }

    private fun normalizeArabic(input: String): String =
        input
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "") // strip Arabic tashkeel diacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ة')
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }
}
