package com.example.sayarati.service

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

private const val NAMAA_TAG = "NamaaSaudiVoice"

/**
 * Converts standard Arabic (Fus'ha) navigation and road-alert phrases into natural,
 * everyday colloquial Saudi Arabic phrasing suited for NAMAA-Saudi-TTS.
 */
object SaudiColloquialPhraser {

    fun toSaudiColloquial(raw: String): String {
        var s = raw
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[✅⚠🚨📍🔴🟢🟡🔵⭐•·|—–←→↑↓]+"), "، ")
            // Strip classical Arabic diacritics (tashkeel) so Saudi TTS reads naturally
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
            // Respect cooldown so humor never repeats frequently or annoys the driver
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

        // Keep leading distance prefix (e.g. "بعد ميتين متر، ...") intact so driving directions stay accurate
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

data class GradioEndpointSpec(
    val apiName: String,
    val dataPayload: JSONArray
)

/**
 * Free, open-source Saudi colloquial voice synthesis client powered by the
 * `omarelshehy/NAMAA-Saudi-Voice` Hugging Face Gradio Space (NAMAA-Saudi-TTS).
 *
 * Supports both Gradio 5 (`/gradio_api/...`) and Gradio 4 (`/info`, `/call/...`) API paths,
 * uses OkHttp for reliable mobile TLS/HTTP2, and applies a brief cooldown when the free
 * ZeroGPU Space is sleeping or rate-limited so driving guidance stays instant.
 */
object NamaaSaudiVoiceClient {
    const val DEFAULT_SPACE_URL = "https://omarelshehy-namaa-saudi-voice.hf.space"
    private const val SPACE_COOLDOWN_MS = 3L * 60_000L

    @Volatile
    private var cachedInfoJson: String? = null

    @Volatile
    private var cachedInfoBaseUrl: String? = null

    @Volatile
    private var cachedApiPrefix: String = "/gradio_api"

    @Volatile
    private var cachedInfoAtMs: Long = 0L

    @Volatile
    private var spaceCooldownUntilMs: Long = 0L

    @Volatile
    var lastError: String? = null
        private set

    private val httpClient: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(28, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    fun clearCooldown() {
        spaceCooldownUntilMs = 0L
    }

    /**
     * Synthesizes colloquial Saudi Arabic speech via NAMAA-Saudi-TTS Gradio API
     * and writes the resulting audio file (.wav / .mp3 / .flac) atomically to [targetFile].
     */
    suspend fun synthesizeToFile(
        saudiText: String,
        targetFile: File,
        baseUrl: String = DEFAULT_SPACE_URL,
        timeoutMs: Long = 22_000L,
        bypassCooldown: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now < spaceCooldownUntilMs) {
            return@withContext null
        }
        val cleanBase = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_SPACE_URL }
        try {
            val infoPair = fetchOrCacheGradioInfo(cleanBase)
            val prefix = infoPair?.first ?: cachedApiPrefix
            val spec = if (!infoPair?.second.isNullOrBlank()) {
                resolveEndpointAndPayload(infoPair!!.second, saudiText)
            } else {
                GradioEndpointSpec(
                    apiName = "predict",
                    dataPayload = JSONArray().put(saudiText).put(JSONObject.NULL)
                )
            }

            val callUrl = "$cleanBase$prefix/call/${spec.apiName.trimStart('/')}"
            val reqBody = JSONObject().put("data", spec.dataPayload).toString()
            val eventId = postGradioCall(callUrl, reqBody)
            if (eventId == null) {
                spaceCooldownUntilMs = System.currentTimeMillis() + SPACE_COOLDOWN_MS
                return@withContext null
            }

            val sseUrl = "$callUrl/$eventId"
            val audioUrl = readGradioSseAudioUrl(sseUrl, cleanBase, prefix, timeoutMs)
            if (audioUrl == null) {
                spaceCooldownUntilMs = System.currentTimeMillis() + SPACE_COOLDOWN_MS
                return@withContext null
            }

            val audioBytes = downloadBytes(audioUrl)
            if (audioBytes == null || audioBytes.size < 256) {
                lastError = "NAMAA audio empty"
                return@withContext null
            }

            targetFile.parentFile?.mkdirs()
            val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
            FileOutputStream(tmp).use { it.write(audioBytes) }
            if (targetFile.exists()) targetFile.delete()
            tmp.renameTo(targetFile)
            lastError = null
            spaceCooldownUntilMs = 0L
            targetFile
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e.message ?: e.javaClass.simpleName
            spaceCooldownUntilMs = System.currentTimeMillis() + SPACE_COOLDOWN_MS
            Log.w(NAMAA_TAG, "NAMAA Saudi TTS call failed: ${e.message}")
            null
        }
    }

    /**
     * Parses Gradio `/gradio_api/info` (or `/info`) JSON to locate the primary TTS endpoint and build
     * a matching `data` array with [text] placed into the text input slot and defaults preserved.
     */
    internal fun resolveEndpointAndPayload(infoJsonStr: String, text: String): GradioEndpointSpec {
        val root = JSONObject(infoJsonStr)
        val named = root.optJSONObject("named_endpoints")
        if (named != null) {
            val keys = named.keys()
            var bestEndpoint: String? = null
            var bestObj: JSONObject? = null
            var bestScore = Int.MIN_VALUE

            while (keys.hasNext()) {
                val epName = keys.next()
                val epObj = named.optJSONObject(epName) ?: continue
                val params = epObj.optJSONArray("parameters") ?: continue
                val returns = epObj.optJSONArray("returns")
                var score = 0
                val lowerEp = epName.lowercase()
                if ("tts" in lowerEp || "synth" in lowerEp || "gen" in lowerEp || "speak" in lowerEp || "predict" in lowerEp) {
                    score += 30
                }
                var hasStringParam = false
                for (i in 0 until params.length()) {
                    val p = params.optJSONObject(i) ?: continue
                    val comp = p.optString("component", "").lowercase()
                    val pname = p.optString("parameter_name", "").lowercase()
                    val label = p.optString("label", "").lowercase()
                    if (comp.contains("text") || pname.contains("text") || label.contains("text") || label.contains("نص")) {
                        hasStringParam = true
                        score += 25
                    }
                }
                if (returns != null) {
                    for (i in 0 until returns.length()) {
                        val r = returns.optJSONObject(i) ?: continue
                        val comp = r.optString("component", "").lowercase()
                        val type = r.optJSONObject("type")?.optString("type", "")?.lowercase().orEmpty()
                        if ("audio" in comp || "file" in type || "audio" in r.optString("label", "").lowercase()) {
                            score += 50
                        }
                    }
                }
                if (hasStringParam && score > bestScore) {
                    bestScore = score
                    bestEndpoint = epName
                    bestObj = epObj
                }
            }

            if (bestEndpoint != null && bestObj != null) {
                val params = bestObj.optJSONArray("parameters") ?: JSONArray()
                val data = JSONArray()
                var injectedText = false
                for (i in 0 until params.length()) {
                    val p = params.optJSONObject(i)
                    if (p == null) {
                        data.put(JSONObject.NULL)
                        continue
                    }
                    val comp = p.optString("component", "").lowercase()
                    val pname = p.optString("parameter_name", "").lowercase()
                    val label = p.optString("label", "").lowercase()
                    val pyType = p.optString("python_type", "").lowercase()
                    val isTextSlot = !injectedText && (
                        comp.contains("textbox") ||
                            pname.contains("text") ||
                            pname.contains("prompt") ||
                            label.contains("text") ||
                            label.contains("نص") ||
                            (i == 0 && pyType.contains("str"))
                        )
                    if (isTextSlot) {
                        data.put(text)
                        injectedText = true
                    } else if (comp.contains("audio") || comp.contains("file")) {
                        if (p.has("parameter_default") && !p.isNull("parameter_default")) {
                            data.put(p.get("parameter_default"))
                        } else {
                            data.put(JSONObject.NULL)
                        }
                    } else if (p.has("parameter_default") && !p.isNull("parameter_default")) {
                        data.put(p.get("parameter_default"))
                    } else if (p.has("example_value") && !p.isNull("example_value")) {
                        data.put(p.get("example_value"))
                    } else if (pname.contains("lang")) {
                        data.put("ar")
                    } else if (comp.contains("slider") || comp.contains("number")) {
                        data.put(0.5)
                    } else if (comp.contains("checkbox")) {
                        data.put(false)
                    } else {
                        data.put(JSONObject.NULL)
                    }
                }
                return GradioEndpointSpec(apiName = bestEndpoint.trimStart('/'), dataPayload = data)
            }
        }
        return GradioEndpointSpec(
            apiName = "predict",
            dataPayload = JSONArray().put(text).put(JSONObject.NULL)
        )
    }

    /** Extracts the downloadable audio URL from a Gradio 4/5 `data: [...]` SSE line. */
    internal fun extractAudioUrlFromSseData(
        dataLineJson: String,
        baseUrl: String,
        apiPrefix: String = "/gradio_api"
    ): String? {
        val cleanBase = baseUrl.trimEnd('/')
        val arr = runCatching { JSONArray(dataLineJson) }.getOrNull() ?: return null
        for (i in 0 until arr.length()) {
            val item = arr.opt(i) ?: continue
            when (item) {
                is JSONObject -> {
                    val directUrl = item.optString("url", "").trim()
                    if (directUrl.startsWith("http://") || directUrl.startsWith("https://")) {
                        return directUrl
                    }
                    val path = item.optString("path", "").trim()
                    if (path.isNotBlank()) {
                        return "$cleanBase$apiPrefix/file=$path"
                    }
                }
                is String -> {
                    val s = item.trim()
                    if (s.startsWith("http://") || s.startsWith("https://")) return s
                    if (s.endsWith(".wav", true) || s.endsWith(".mp3", true) || s.endsWith(".flac", true) || s.endsWith(".ogg", true)) {
                        return "$cleanBase$apiPrefix/file=$s"
                    }
                }
            }
        }
        return null
    }

    private fun fetchOrCacheGradioInfo(baseUrl: String): Pair<String, String>? {
        val now = System.currentTimeMillis()
        if (cachedInfoBaseUrl == baseUrl && cachedInfoJson != null && (now - cachedInfoAtMs) < 30 * 60_000L) {
            return cachedApiPrefix to cachedInfoJson!!
        }
        for (prefix in listOf("/gradio_api", "")) {
            val req = okhttp3.Request.Builder()
                .url("$baseUrl$prefix/info")
                .header("Accept", "application/json")
                .header("User-Agent", "SayaratiAndroid/1.0")
                .build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.startsWith("{") && body.contains("named_endpoints")) {
                            cachedInfoJson = body
                            cachedInfoBaseUrl = baseUrl
                            cachedApiPrefix = prefix
                            cachedInfoAtMs = now
                            return prefix to body
                        }
                    } else {
                        lastError = "NAMAA info HTTP ${resp.code}"
                    }
                }
            }
        }
        return null
    }

    private fun postGradioCall(callUrl: String, jsonBody: String): String? {
        val body = jsonBody.toRequestBody("application/json; charset=UTF-8".toMediaType())
        val req = okhttp3.Request.Builder()
            .url(callUrl)
            .post(body)
            .header("Accept", "application/json")
            .header("User-Agent", "SayaratiAndroid/1.0")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                lastError = "NAMAA POST HTTP ${resp.code}"
                Log.w(NAMAA_TAG, "Gradio POST failed HTTP ${resp.code}")
                return null
            }
            val text = resp.body?.string().orEmpty()
            JSONObject(text).optString("event_id", "").takeIf { it.isNotBlank() }
        }
    }

    private fun readGradioSseAudioUrl(
        sseUrl: String,
        baseUrl: String,
        apiPrefix: String,
        timeoutMs: Long
    ): String? {
        val sseClient = httpClient.newBuilder()
            .readTimeout(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
        val req = okhttp3.Request.Builder()
            .url(sseUrl)
            .header("Accept", "text/event-stream")
            .header("User-Agent", "SayaratiAndroid/1.0")
            .build()
        return sseClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                lastError = "NAMAA SSE HTTP ${resp.code}"
                Log.w(NAMAA_TAG, "Gradio SSE failed HTTP ${resp.code}")
                return null
            }
            val stream = resp.body?.byteStream() ?: return null
            var currentEvent = ""
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed.startsWith("event:")) {
                        currentEvent = trimmed.removePrefix("event:").trim()
                    } else if (trimmed.startsWith("data:")) {
                        val payload = trimmed.removePrefix("data:").trim()
                        if (currentEvent == "error") {
                            lastError = "NAMAA ZeroGPU busy"
                            Log.w(NAMAA_TAG, "Gradio SSE error event: $payload")
                            return null
                        }
                        if (currentEvent == "complete" || payload.startsWith("[")) {
                            val url = extractAudioUrlFromSseData(payload, baseUrl, apiPrefix)
                            if (url != null) return url
                        }
                    }
                }
            }
            null
        }
    }

    private fun downloadBytes(fileUrl: String): ByteArray? {
        val req = okhttp3.Request.Builder()
            .url(fileUrl)
            .header("User-Agent", "SayaratiAndroid/1.0")
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                lastError = "NAMAA audio HTTP ${resp.code}"
                return null
            }
            resp.body?.bytes()
        }
    }
}
