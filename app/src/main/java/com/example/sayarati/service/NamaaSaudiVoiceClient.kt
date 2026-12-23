package com.example.sayarati.service

/**
 * Converts standard Arabic (Fus'ha) navigation and road-alert phrases into natural,
 * everyday colloquial Saudi Arabic phrasing.
 */
object SaudiColloquialPhraser {

    fun toSaudiColloquial(raw: String): String {
        var s = raw
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[✅⚠🚨📍🔴🟢🟡🔵⭐•·|—–←→↑↓]+"), "، ")
            // Strip classical Arabic diacritics (tashkeel) so Saudi voice reads naturally
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace("كم/س", " كيلو ")
            .replace(Regex("(\\d+)\\s*كم\\b"), "$1 كيلو")
            .replace(Regex("(\\d+)\\s*م\\b"), "$1 متر")
            .replace("GPS", "الجي بي إس", ignoreCase = true)
            .replace("3D", "ثلاثي الأبعاد", ignoreCase = true)

        val replacements = listOf(
            "بدأت الملاحة، رافقتك السلامة" to "توكلنا على الله، بدأت الملاحة، درب السلامة",
            "بدأت الملاحة" to "توكلنا على الله، بدأت الملاحة",
            "وصلت إلى وجهتك، الحمد لله على السلامة" to "الحمد لله على السلامة، وصلنا لوجهتك",
            "وصلت إلى وجهتك" to "الحمد لله على السلامة، وصلنا",
            "جاري إعادة حساب المسار" to "لحظة، نعيد لك المسار",
            "تجاوزت حد السرعة، خفف سرعتك" to "تجاوزت السرعة يا الغالي، هدّ شوي",
            "تجاوزت حد السرعة" to "تجاوزت السرعة، هدّ شوي",
            "انتبه، أمامك كاميرا ساهر" to "انتبه، قدامك كاميرا ساهر، هدّ السرعة",
            "أمامك كاميرا ساهر" to "قدامك كاميرا ساهر",
            "انتبه، أمامك مطب صناعي" to "انتبه، قدامك مطب",
            "مطب صناعي" to "مطب",
            "انتبه، أمامك حفرة في الطريق" to "انتبه، قدامك حفرة في الخط",
            "أمامك" to "قدامك",
            "امامك" to "قدامك",
            "انعطف يميناً بحدة" to "لف يمين بقوة",
            "انعطف يساراً بحدة" to "لف يسار بقوة",
            "انعطف يميناً" to "خذ يمين",
            "انعطف يمينا" to "خذ يمين",
            "انعطف يساراً" to "خذ يسار",
            "انعطف يسارا" to "خذ يسار",
            "اتجه يميناً قليلاً" to "خلك شوي يمين",
            "اتجه يساراً قليلاً" to "خلك شوي يسار",
            "اتجه يميناً" to "خذ يمين",
            "اتجه يساراً" to "خذ يسار",
            "استمر مباشرة" to "كمّل سيده",
            "استمر للأمام" to "كمّل سيده",
            "استمر على الطريق" to "كمّل سيده على نفس الخط",
            "استدر للخلف" to "خذ فوق تحت",
            "ارجع للخلف" to "خذ فوق تحت",
            "ادخل الدوار" to "ادخل الدوار",
            "المخرج الأول" to "أول مخرج",
            "المخرج الثاني" to "ثاني مخرج",
            "المخرج الثالث" to "ثالث مخرج",
            "المخرج الرابع" to "رابع مخرج",
            "أهلاً بك في سيارتي" to "يا هلا والله في سيارتي",
            "رافقتك السلامة" to "درب السلامة إن شاء الله",
            "مئتي متر" to "ميتين متر",
            "مئتين وخمسين متراً" to "ميتين وخمسين متر",
            "مئة وخمسين متراً" to "مية وخمسين متر",
            "مئة متر" to "مية متر",
            "ثلاثمئة متر" to "ثلاثمية متر",
            "ثلاثمئة وخمسين متراً" to "ثلاثمية وخمسين متر",
            "أربعمئة متر" to "أربعمية متر",
            "خمسمئة متر" to "خمسمية متر",
            "ستمئة متر" to "ستمية متر",
            "سبعمئة متر" to "سبعمية متر",
            "ثمانمئة متر" to "ثمانمية متر",
            "تسعمئة متر" to "تسعمية متر",
            "ثلاثين متراً" to "ثلاثين متر",
            "خمسين متراً" to "خمسين متر",
            "ثمانين متراً" to "ثمانين متر",
            "كيلومتر واحد" to "كيلو واحد",
            "كيلومتر ونصف" to "كيلو ونص",
            "كيلومترين ونصف" to "كيلوين ونص",
            "كيلومترين" to "كيلوين",
            "كيلومتر" to "كيلو",
            "متراً" to "متر",
            "يميناً" to "يمين",
            "يساراً" to "يسار",
            "الآن" to "الحين"
        )
        for ((fusha, saudi) in replacements) {
            s = s.replace(fusha, saudi)
        }
        return s.replace(Regex("\\s+"), " ")
            .replace(Regex("(،\\s*){2,}"), "، ")
            .trim()
    }
}

enum class SaudiHumorCategory {
    TURN_RIGHT,
    TURN_LEFT,
    STRAIGHT,
    UTURN,
    ROUNDABOUT,
    REROUTE,
    SPEEDING,
    SAHER,
    BUMP,
    POTHOLE,
    TRAFFIC_SIGNAL,
    NAV_START,
    ARRIVAL,
    LONG_DRIVE,
    OFF_TRAIL
}

/**
 * Adds light, authentic Saudi colloquial humor occasionally during navigation & alerts.
 * Strictly rate-limited (cooldown + low probability) so >80% of guidance remains crisp and direct.
 */
object SaudiHumorEngine {
    const val COOLDOWN_MS = 8L * 60_000L // At most one witty phrase every 8 minutes
    private const val TRIGGER_PROBABILITY = 0.22f

    private val phrasesByCategory: Map<SaudiHumorCategory, List<String>> = mapOf(
        SaudiHumorCategory.TURN_RIGHT to listOf(
            "خذ يمين، درب الغانمين",
            "ميل يمين شوي، الوجهة قريبة"
        ),
        SaudiHumorCategory.TURN_LEFT to listOf(
            "خذ يسار يا بطل، خلك مصحصح",
            "يسار الحين، لا تروح علينا بعيد"
        ),
        SaudiHumorCategory.STRAIGHT to listOf(
            "كمّل سيده، الطريق مفتوح لك يا كابتن"
        ),
        SaudiHumorCategory.UTURN to listOf(
            "خذ فوق تحت، الظاهر نسينا شي ورا",
            "ارجع فوق تحت، لفة شرفية ونكمل"
        ),
        SaudiHumorCategory.ROUNDABOUT to listOf(
            "ادخل الدوار بهداوة، لا تاخذها لفتين"
        ),
        SaudiHumorCategory.REROUTE to listOf(
            "طلعت عن المسار، ما عليك نضبط لك طريق ثاني الحين",
            "شكلك أدرى بالطريق مني، لحظة أعيد لك المسار"
        ),
        SaudiHumorCategory.SPEEDING to listOf(
            "هدّ يا الغالي، لا تسرع فالموت أسرع وأنت تحب الحياة",
            "خفف شوي يا كابتن، ما حنا في سباق فورمولا",
            "رجلك عن البنزين شوي، الراتب يبغاك"
        ),
        SaudiHumorCategory.SAHER to listOf(
            "قدامك ساهر، خفف ولا تبتسم للكاميرا",
            "انتبه ساهر قدامك، لا تهديهم مخالفة اليوم"
        ),
        SaudiHumorCategory.BUMP to listOf(
            "قدامك مطب، فتّح عيونك لا يطير الشاهي",
            "انتبه مطب قدامك، ارحم مساعدات الموتر"
        ),
        SaudiHumorCategory.POTHOLE to listOf(
            "قدامك حفرة في الخط، تفاداها لا تروح الجنوط"
        ),
        SaudiHumorCategory.TRAFFIC_SIGNAL to listOf(
            "على مهلك، لا تتهور وتقطع الإشارة وتجيب العيد",
            "الزحمة قدامك، وسّع صدرك وخذ نفس"
        ),
        SaudiHumorCategory.NAV_START to listOf(
            "توكلنا على الله، اربط الحزام ودرب السلامة",
            "يا الله مشينا، وعسى طريقك كله تساهيل"
        ),
        SaudiHumorCategory.ARRIVAL to listOf(
            "الحمد لله على السلامة، وصلنا يا بطل",
            "وصلنا بالسلامة، وأنا سويت اللي علي والباقي عليك"
        ),
        SaudiHumorCategory.LONG_DRIVE to listOf(
            "لك وقت طويل تسوق يا الغالي، وقف خذ لك كوب قهوة وريّح شوي"
        ),
        SaudiHumorCategory.OFF_TRAIL to listOf(
            "ابتعدت عن أثرك شوي، ارجع لمسارك لا نضيع المعاميل"
        )
    )

    val signatureOfflineHumorPhrases: List<String> = listOf(
        "خذ يمين، درب الغانمين",
        "قدامك مطب، فتّح عيونك لا يطير الشاهي",
        "قدامك ساهر، خفف ولا تبتسم للكاميرا",
        "هدّ يا الغالي، لا تسرع فالموت أسرع وأنت تحب الحياة",
        "على مهلك، لا تتهور وتقطع الإشارة وتجيب العيد",
        "الحمد لله على السلامة، وصلنا يا بطل"
    )

    private val rotationCursor = java.util.concurrent.ConcurrentHashMap<SaudiHumorCategory, Int>()
    private var previewIndex = 0

    @Volatile
    private var lastHumorAtMs: Long = 0L

    fun resetCooldownForTest() {
        lastHumorAtMs = 0L
        rotationCursor.clear()
    }

    fun nextPreviewPhrase(): String {
        val all = signatureOfflineHumorPhrases + listOf(
            "خذ فوق تحت، الظاهر نسينا شي ورا",
            "ادخل الدوار بهداوة، لا تاخذها لفتين",
            "شكلك أدرى بالطريق مني، لحظة أعيد لك المسار",
            "رجلك عن البنزين شوي، الراتب يبغاك",
            "ابتعدت عن أثرك شوي، ارجع لمسارك لا نضيع المعاميل"
        )
        val pick = all[previewIndex % all.size]
        previewIndex++
        return pick
    }

    fun detectCategory(saudiText: String): SaudiHumorCategory? {
        val t = saudiText.trim()
        return when {
            "ساهر" in t || "رادار" in t -> SaudiHumorCategory.SAHER
            "مطب" in t -> SaudiHumorCategory.BUMP
            "حفرة" in t -> SaudiHumorCategory.POTHOLE
            "تجاوزت السرعة" in t || "خفف سرعتك" in t -> SaudiHumorCategory.SPEEDING
            "زحمة" in t || "زحام" in t || "إشارة" in t -> SaudiHumorCategory.TRAFFIC_SIGNAL
            "فوق تحت" in t || "يوتيرن" in t -> SaudiHumorCategory.UTURN
            "الدوار" in t -> SaudiHumorCategory.ROUNDABOUT
            "نعيد لك المسار" in t || "إعادة حساب" in t -> SaudiHumorCategory.REROUTE
            "بدأت الملاحة" in t -> SaudiHumorCategory.NAV_START
            "وصلنا" in t || "وصلت" in t -> SaudiHumorCategory.ARRIVAL
            "استراحة" in t || "وقت طويل" in t -> SaudiHumorCategory.LONG_DRIVE
            "ابتعدت عن مسار العودة" in t || "انحراف" in t -> SaudiHumorCategory.OFF_TRAIL
            "خذ يمين" in t || "لف يمين" in t -> SaudiHumorCategory.TURN_RIGHT
            "خذ يسار" in t || "لف يسار" in t -> SaudiHumorCategory.TURN_LEFT
            "كمّل سيده" in t -> SaudiHumorCategory.STRAIGHT
            else -> null
        }
    }

    fun isHumorousLine(text: String): Boolean =
        "درب الغانمين" in text || "فتّح عيونك" in text || "تبتسم للكاميرا" in text ||
            "فالموت أسرع" in text || "وتجيب العيد" in text || "نسينا شي" in text ||
            "تروح الجنوط" in text || "نضيع المعاميل" in text || "الراتب يبغاك" in text

    /**
     * Occasionally replaces a standard Saudi navigation/alert line with a matching light-hearted
     * Saudi phrase while preserving any leading distance prefix (e.g. "بعد ميتين متر، ...").
     */
    fun maybeApplyHumor(
        saudiText: String,
        enabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        forceTrigger: Boolean = false
    ): String {
        if (!enabled) return saudiText
        val category = detectCategory(saudiText) ?: return saudiText
        val candidates = phrasesByCategory[category].orEmpty()
        if (candidates.isEmpty()) return saudiText

        if (!forceTrigger) {
            if (lastHumorAtMs > 0L && (nowMs - lastHumorAtMs) < COOLDOWN_MS) {
                return saudiText
            }
            if (kotlin.random.Random.nextFloat() >= TRIGGER_PROBABILITY) {
                return saudiText
            }
        }

        val idx = rotationCursor[category] ?: 0
        rotationCursor[category] = idx + 1
        val witty = candidates[idx % candidates.size]
        lastHumorAtMs = nowMs

        val distPrefix = Regex("^(بعد\\s+[^،]+)،\\s*").find(saudiText)?.groupValues?.getOrNull(1)
        val keepPrefix = distPrefix != null && category in setOf(
            SaudiHumorCategory.TURN_RIGHT,
            SaudiHumorCategory.TURN_LEFT,
            SaudiHumorCategory.UTURN,
            SaudiHumorCategory.ROUNDABOUT,
            SaudiHumorCategory.SAHER,
            SaudiHumorCategory.BUMP,
            SaudiHumorCategory.POTHOLE
        )
        return if (keepPrefix) "$distPrefix، $witty" else witty
    }
}
