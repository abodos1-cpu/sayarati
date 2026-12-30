package com.example.sayarati.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import com.example.sayarati.model.Place
import org.json.JSONObject

private const val AI_TAG = "SayaratiAiAdvisor"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|500|502|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "internal error"
)

enum class AdvisorActionType {
    NONE,
    SEARCH_PLACE,
    SEARCH_NEARBY_CATEGORY,
    OPEN_KASHTA,
    OPEN_SOS,
    OPEN_PLANNER,
    OPEN_OFFLINE_MAPS,
    OPEN_CONVOY
}

data class AdvisorDrivingReply(
    val title: String,
    val spokenSummary: String,
    val detailText: String,
    val actionType: AdvisorActionType = AdvisorActionType.NONE,
    val actionQuery: String = "",
    val actionLabel: String = "",
    val followUps: List<String> = emptyList(),
    val userTranscript: String = "",
    val suggestedPlaces: List<Place> = emptyList(),
    val searchingPlaces: Boolean = false
)

data class AiKashtaBriefing(
    val readinessLevel: String, // "ممتاز" | "انتبه" | "حذر شديد"
    val headline: String,
    val spokenSummary: String,
    val coverageAdvice: String,
    val timingAdvice: String,
    val checklist: List<String>
)

data class AiPlacePick(
    val placeName: String,
    val badge: String,
    val reason: String
)

data class AiPlaceComparison(
    val spokenSummary: String,
    val picks: List<AiPlacePick>
)

data class AiCarIssueAdvice(
    val severity: String, // "آمن للمتابعة" | "توقف قريباً" | "توقف فوراً!"
    val title: String,
    val spokenSummary: String,
    val explanation: String,
    val steps: List<String>
)

data class AiConvoyAdvice(
    val spokenSummary: String,
    val statusHeadline: String,
    val regroupAdvice: String,
    val alerts: List<String>
)

data class AdvisorChatMessage(
    val id: Long = System.currentTimeMillis(),
    val isUser: Boolean,
    val text: String,
    val actionType: AdvisorActionType = AdvisorActionType.NONE,
    val actionQuery: String = "",
    val actionLabel: String = "",
    val hasPhoto: Boolean = false,
    val suggestedPlaces: List<Place> = emptyList(),
    val searchingPlaces: Boolean = false
)

/**
 * Central Firebase AI Logic engine for «مستشار سيارتي الذكي».
 *
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with split-timeout automatic failover to
 * `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`) on transient overload/timeout errors only.
 */
object SayaratiAiAdvisor {

    private val systemPromptText = """
        أنت «مستشار سيارتي الذكي» — مساعد قيادة وكشتات سعودي/خليجي احترافي داخل تطبيق «سيارتي».
        أسلوبك: عربي واضح، فصيح مبسط ومباشر، عملي وآمن للقيادة، بدون مقدمات طويلة أو حشو.
        تراعي دائماً سلامة السائق، طرق المملكة والخليج، الكشتات والبر، تغطية الأبراج، الطقس، والغروب.
        تفهم اللهجة السعودية والخليجية والفصحى للبحث عن الأماكن والخدمات والمعالم البرية مثل: «أقرب بنشر»، «بنشري»، «ورشة سيارات»، «غيار زيت»، «بقالة / تموينات»، «أقرب صيدلية»، «مطعم قريب»، «كوفي»، «محطة بنزين»، «مستشفى / مستوصف»، «مسجد»، «وين روضة خريم»، «شعيب»، «فيضة»، «نفود»، «دحل»، «بئر».
        عندما يطلب السائق مكاناً أو خدمة قريبة أو معلماً برياً، ضع دائماً actionType = SEARCH_PLACE وضع اسم المكان أو الخدمة النظيف بدون كلمات زائدة في actionQuery (مثلاً: "بنشر" أو "مطعم" أو "ورشة سيارات" أو "روضة خريم" أو "صيدلية") ليقوم التطبيق فوراً بجلب أقرب 5 نتائج حقيقية على الخريطة.
    """.trimIndent()

    private val systemPrompt = content { text(systemPromptText) }

    private fun buildTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun buildJsonModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                // Arabic text + thinking tokens need generous headroom to avoid ResponseStoppedException
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryChatModel by lazy { buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackChatModel by lazy { buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val drivingReplySchema = Schema.obj(
        properties = mapOf(
            "transcript" to Schema.string("النص العربي لما قاله السائق في الصوت إن وجد تسجيل صوتي"),
            "title" to Schema.string("عنوان مختصر جداً من 2 إلى 5 كلمات"),
            "spokenSummary" to Schema.string("ملخص منطوق واضح جداً من جملة إلى جملتين للنطق الصوتي أثناء القيادة بدون رموز أو إيموجي"),
            "detailText" to Schema.string("تفاصيل عملية مختصرة ومنظمة بالعربي"),
            "actionType" to Schema.enumeration(
                values = listOf("NONE", "SEARCH_PLACE", "SEARCH_NEARBY_CATEGORY", "OPEN_KASHTA", "OPEN_SOS", "OPEN_PLANNER", "OPEN_OFFLINE_MAPS", "OPEN_CONVOY"),
                description = "الإجراء الأنسب للتطبيق لتنفيذه بضغطة واحدة"
            ),
            "actionQuery" to Schema.string("نص البحث أو نوع المكان مثل: كوفي، مطعم، محطة بنزين، صيدلية، مسجد"),
            "actionLabel" to Schema.string("نص الزر المختصر مثل: ابحث على الخريطة أو افتح مخطط الرحلة"),
            "followUps" to Schema.array(items = Schema.string(), description = "2 إلى 3 أسئلة متابعة قصيرة")
        ),
        optionalProperties = listOf("transcript", "actionQuery", "actionLabel", "followUps")
    )

    private val primaryDrivingModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, drivingReplySchema) }
    private val fallbackDrivingModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, drivingReplySchema) }

    private val kashtaSchema = Schema.obj(
        properties = mapOf(
            "readinessLevel" to Schema.enumeration(listOf("ممتاز", "انتبه", "حذر شديد")),
            "headline" to Schema.string("عنوان سريع لحالة الكشتة والبر"),
            "spokenSummary" to Schema.string("ملخص صوتي واضح من جملتين للسائق بدون إيموجي"),
            "coverageAdvice" to Schema.string("نصيحة دقيقة حول تغطية الأبراج والخرائط بدون نت"),
            "timingAdvice" to Schema.string("نصيحة حول وقت الغروب والعودة والطقس والرياح"),
            "checklist" to Schema.array(items = Schema.string(), description = "3 إلى 4 نصائح عملية فورية للبر")
        )
    )

    private val primaryKashtaModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, kashtaSchema) }
    private val fallbackKashtaModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, kashtaSchema) }

    private val placeCompareSchema = Schema.obj(
        properties = mapOf(
            "spokenSummary" to Schema.string("خلاصة صوتية قصيرة لأفضل خيارين أو ثلاثة بدون إيموجي"),
            "picks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "placeName" to Schema.string("اسم المكان مطابق تماماً من القائمة"),
                        "badge" to Schema.string("وسم قصير مثل: الأعلى إقبالاً، الأهدأ، الأقرب لمسارك"),
                        "reason" to Schema.string("سبب واضح ومختصر للترشيح في سطر واحد")
                    )
                ),
                description = "أفضل 3 أماكن مرشحة بالترتيب"
            )
        )
    )

    private val primaryCompareModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, placeCompareSchema) }
    private val fallbackCompareModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, placeCompareSchema) }

    private val carIssueSchema = Schema.obj(
        properties = mapOf(
            "severity" to Schema.enumeration(listOf("آمن للمتابعة", "توقف قريباً", "توقف فوراً!")),
            "title" to Schema.string("اسم اللمبة أو المشكلة بالعربي"),
            "spokenSummary" to Schema.string("توجيه صوتي فوري ومطمئن وواضح من جملتين بدون إيموجي"),
            "explanation" to Schema.string("شرح مبسط وواضح لمعنى اللمبة أو سبب المشكلة"),
            "steps" to Schema.array(items = Schema.string(), description = "3 إلى 5 خطوات عملية مرتبة للتعامل الآمن الآن")
        )
    )

    private val primaryCarIssueModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, carIssueSchema) }
    private val fallbackCarIssueModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, carIssueSchema) }

    private val convoySchema = Schema.obj(
        properties = mapOf(
            "spokenSummary" to Schema.string("ملخص صوتي لحالة القافلة وأبعد عضو بدون إيموجي"),
            "statusHeadline" to Schema.string("عنوان مختصر لحالة المجموعة الآن"),
            "regroupAdvice" to Schema.string("اقتراح عملي لنقطة التجمع أو التنسيق بين السيارات"),
            "alerts" to Schema.array(items = Schema.string(), description = "ملاحظات سريعة عن الأعضاء المتأخرين أو الطوارئ")
        )
    )

    private val primaryConvoyModel by lazy { buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, convoySchema) }
    private val fallbackConvoyModel by lazy { buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, convoySchema) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || e is ResponseStoppedException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        com.example.sayarati.waitForAppCheckWarmupIfRunning()
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                val low = e.message.orEmpty().lowercase()
                if ("app check" in low || "403" in low) {
                    val probe = com.example.sayarati.awaitAppCheckDiagnostic()
                    if (probe.tokenValid) {
                        Log.i(AI_TAG, "App Check warmup completed (${probe.diagnostic}); retrying primary model once")
                        return try {
                            withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
                        } catch (retryErr: CancellationException) {
                            throw retryErr
                        } catch (retryErr: Exception) {
                            Log.e(AI_TAG, "Retry after App Check warmup still failed: ${retryErr.message}", retryErr)
                            throw IllegalStateException(
                                "${retryErr.message ?: e.message ?: "403"} (${probe.diagnostic})",
                                retryErr
                            )
                        }
                    } else {
                        Log.e(AI_TAG, "App Check failed: ${probe.diagnostic}", e)
                        throw IllegalStateException("App Check 403: ${probe.diagnostic}", e)
                    }
                }
                Log.e(AI_TAG, "Primary model non-transient error (${e::class.simpleName}): ${e.message}", e)
                throw e
            }
            Log.w(AI_TAG, "Primary model transient error (${e::class.simpleName}); failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamRawText(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String {
        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString().trim()
        }
        if (raw.isBlank()) throw IllegalStateException("لم يصل رد من المستشار الذكي")
        return raw
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): JSONObject {
        val raw = streamRawText(primary, fallback, prompt)
        return parseJsonLenient(raw)
    }

    internal fun parseJsonLenient(raw: String): JSONObject {
        val trimmed = raw.trim()
        runCatching { return JSONObject(trimmed) }
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching { return JSONObject(trimmed.substring(start, end + 1)) }
        }
        throw IllegalStateException("تعذّر قراءة رد المستشار بصيغة JSON")
    }

    internal fun parseDrivingReplyOrFallback(raw: String): AdvisorDrivingReply {
        val parsed = runCatching { parseDrivingReply(parseJsonLenient(raw)) }.getOrNull()
        if (parsed != null) return parsed
        val cleanText = raw.trim().take(1200)
        return AdvisorDrivingReply(
            title = "مستشار سيارتي",
            spokenSummary = cleanText.take(260),
            detailText = cleanText
        )
    }

    fun formatAdvisorError(err: Throwable): String {
        val msg = err.message.orEmpty()
        val low = msg.lowercase()
        return when {
            err is TimeoutCancellationException || "timeout" in low || "deadline" in low ->
                "استغرق المستشار وقتاً أطول من المعتاد — حاول مرة ثانية"
            "api_key_invalid" in low || "api key not valid" in low || ("api key" in low && ("invalid" in low || "400" in low || "403" in low)) ->
                "مفتاح Gemini API غير صحيح — تأكد من نسخه بالكامل في الإعدادات أو من زر المفتاح بالأعلى"
            "app check" in low || "403" in low -> {
                val hint = msg.replace(Regex("\\s+"), " ").trim().take(140)
                if (hint.isNotBlank()) {
                    "تعذّر التحقق من صلاحية التطبيق (403): $hint"
                } else {
                    "تعذّر التحقق من صلاحية التطبيق (App Check 403) — أضف مفتاح Gemini المجاني من الإعدادات"
                }
            }
            "429" in low || "quota" in low || "resource_exhausted" in low ->
                "تم الوصول للحد المؤقت لطلبات المستشار — انتظر لحظات وحاول مرة أخرى"
            "unable to resolve host" in low || "failed to connect" in low || "network" in low || "internet" in low ->
                "لا يوجد اتصال بالإنترنت — تأكد من الشبكة وحاول مرة ثانية"
            else ->
                "تعذّر إكمال رد المستشار (${msg.take(60).ifBlank { "خطأ غير متوقع" }})"
        }
    }

    private fun parseDrivingReply(j: JSONObject): AdvisorDrivingReply {
        val actStr = j.optString("actionType", "NONE")
        val actType = runCatching { AdvisorActionType.valueOf(actStr) }.getOrDefault(AdvisorActionType.NONE)
        val followArr = j.optJSONArray("followUps")
        val followUps = buildList {
            if (followArr != null) {
                for (i in 0 until followArr.length()) {
                    followArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        return AdvisorDrivingReply(
            title = j.optString("title", "مستشار سيارتي").ifBlank { "مستشار سيارتي" },
            spokenSummary = j.optString("spokenSummary", "").ifBlank { j.optString("detailText", "") },
            detailText = j.optString("detailText", ""),
            actionType = actType,
            actionQuery = j.optString("actionQuery", ""),
            actionLabel = j.optString("actionLabel", ""),
            followUps = followUps,
            userTranscript = j.optString("transcript", "").trim()
        )
    }

    suspend fun askDrivingAssistant(
        userQuery: String,
        contextSnapshot: String
    ): AdvisorDrivingReply {
        val textPrompt = """
            بيانات السيارة والرحلة الحالية:
            $contextSnapshot

            طلب السائق الآن:
            "$userQuery"

            أجب بدقة واختصار عملي يناسب القيادة.
            إذا كان السائق يبحث عن مكان أو خدمة أو معلم بري باللهجة السعودية أو الفصحى (مثل: «أقرب بنشر»، «ورشة سيارات»، «مطعم قريب»، «كوفي»، «بقالة»، «أقرب صيدلية»، «محطة بنزين»، «مسجد»، «فندق»، «مستشفى»، أو «وين روضة خريم» وأي روضة أو فيضة أو شعيب أو حي أو شارع) فاجعل actionType = SEARCH_PLACE وضع عبارة البحث النظيفة فقط في actionQuery (مثل: "بنشر" أو "مطعم" أو "ورشة سيارات" أو "روضة خريم" أو "صيدلية") واذكر في الرد أنك تجلب له أقرب النتائج الحقيقية الآن.
            إذا سأل عن الطوارئ في البر اجعلها OPEN_SOS، وإذا طلب تخطيط عدة محطات اجعلها OPEN_PLANNER، وإذا سأل عن الكشتة والبر والطقس والأبراج اجعلها OPEN_KASHTA، وإذا طلب خرائط بدون نت اجعلها OPEN_OFFLINE_MAPS، وإذا سأل عن القافلة اجعلها OPEN_CONVOY.
        """.trimIndent()
        val raw = if (Keys.hasGeminiKey()) {
            DirectGeminiRestClient.generateText(
                apiKey = Keys.gemini,
                systemPrompt = systemPromptText,
                parts = listOf(DirectGeminiRestClient.RestPart.Text(textPrompt)),
                maxOutputTokens = 4096,
                jsonSchema = DirectGeminiRestClient.drivingReplyJsonSchema
            )
        } else {
            streamRawText(primaryDrivingModel, fallbackDrivingModel, content { text(textPrompt) })
        }
        return parseDrivingReplyOrFallback(raw)
    }

    suspend fun askDrivingAssistantAudio(
        audioBytes: ByteArray,
        mimeType: String,
        contextSnapshot: String
    ): AdvisorDrivingReply {
        val textPrompt = """
            استمع للتسجيل الصوتي العربي المرفق من السائق (قد يكون باللهجة السعودية أو الخليجية أو الفصحى).
            1) اكتب ما قاله السائق بدقة في حقل transcript.
            2) أجب بدقة واختصار عملي يناسب القيادة بناءً على بيانات السيارة والرحلة الحالية:
            $contextSnapshot

            إذا لم يكن في الصوت كلام واضح، اطلب بلطف في spokenSummary و detailText إعادة السؤال بصوت أوضح.
            إذا كان السائق يبحث عن مكان أو خدمة أو معلم بري (مثل: «أقرب بنشر»، «ورشة سيارات»، «مطعم قريب»، «كوفي»، «بقالة»، «أقرب صيدلية»، «محطة بنزين»، «مسجد»، «فندق»، «مستشفى»، أو «وين روضة خريم» وأي روضة أو فيضة أو شعيب أو حي أو شارع) فاجعل actionType = SEARCH_PLACE وضع عبارة البحث النظيفة فقط في actionQuery واذكر في الرد أنك تجلب له أقرب النتائج الحقيقية الآن.
            إذا سأل عن الطوارئ في البر اجعلها OPEN_SOS، وإذا طلب تخطيط عدة محطات اجعلها OPEN_PLANNER، وإذا سأل عن الكشتة والبر والطقس والأبراج اجعلها OPEN_KASHTA، وإذا طلب خرائط بدون نت اجعلها OPEN_OFFLINE_MAPS، وإذا سأل عن القافلة اجعلها OPEN_CONVOY.
        """.trimIndent()
        val raw = if (Keys.hasGeminiKey()) {
            DirectGeminiRestClient.generateText(
                apiKey = Keys.gemini,
                systemPrompt = systemPromptText,
                parts = listOf(
                    DirectGeminiRestClient.audioToPart(audioBytes, mimeType),
                    DirectGeminiRestClient.RestPart.Text(textPrompt)
                ),
                maxOutputTokens = 4096,
                jsonSchema = DirectGeminiRestClient.drivingReplyJsonSchema
            )
        } else {
            val prompt = content {
                inlineData(audioBytes, mimeType)
                text(textPrompt)
            }
            streamRawText(primaryDrivingModel, fallbackDrivingModel, prompt)
        }
        return parseDrivingReplyOrFallback(raw)
    }

    suspend fun analyzeKashtaReadiness(desertContext: String): AiKashtaBriefing {
        val textPrompt = """
            حلّل جاهزية الكشتة والبر بناءً على البيانات الحية التالية:
            $desertContext

            أعط السائق تقييماً عملياً فورياً للطقس والرياح ووقت الغروب وتغطية أقرب برج اتصال وتوصية تحميل الخريطة بدون نت.
        """.trimIndent()
        val j = if (Keys.hasGeminiKey()) {
            parseJsonLenient(
                DirectGeminiRestClient.generateText(
                    apiKey = Keys.gemini,
                    systemPrompt = systemPromptText,
                    parts = listOf(DirectGeminiRestClient.RestPart.Text(textPrompt)),
                    maxOutputTokens = 4096,
                    jsonSchema = DirectGeminiRestClient.kashtaJsonSchema
                )
            )
        } else {
            streamJson(primaryKashtaModel, fallbackKashtaModel, content { text(textPrompt) })
        }
        val arr = j.optJSONArray("checklist")
        val list = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        return AiKashtaBriefing(
            readinessLevel = j.optString("readinessLevel", "انتبه"),
            headline = j.optString("headline", "تقييم الكشتة والبر"),
            spokenSummary = j.optString("spokenSummary", ""),
            coverageAdvice = j.optString("coverageAdvice", ""),
            timingAdvice = j.optString("timingAdvice", ""),
            checklist = list
        )
    }

    suspend fun compareSearchPlaces(
        query: String,
        placesSummary: String
    ): AiPlaceComparison {
        val textPrompt = """
            المستخدم يبحث عن: "$query"
            هذه نتائج الأماكن القريبة الفعلية من الخريطة:
            $placesSummary

            اختر أفضل 3 أماكن فقط بذكاء (مثلاً: الأعلى إقبالاً، الأهدأ والمريح، الأقرب أو الأنسب على الطريق) مع ذكر اسم المكان مطابقاً تماماً من القائمة وسبب مقنع ومختصر لكل خيار.
        """.trimIndent()
        val j = if (Keys.hasGeminiKey()) {
            parseJsonLenient(
                DirectGeminiRestClient.generateText(
                    apiKey = Keys.gemini,
                    systemPrompt = systemPromptText,
                    parts = listOf(DirectGeminiRestClient.RestPart.Text(textPrompt)),
                    maxOutputTokens = 4096,
                    jsonSchema = DirectGeminiRestClient.placeCompareJsonSchema
                )
            )
        } else {
            streamJson(primaryCompareModel, fallbackCompareModel, content { text(textPrompt) })
        }
        val arr = j.optJSONArray("picks")
        val picks = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("placeName", "").trim()
                    if (name.isNotBlank()) {
                        add(
                            AiPlacePick(
                                placeName = name,
                                badge = o.optString("badge", "مرشح لك"),
                                reason = o.optString("reason", "")
                            )
                        )
                    }
                }
            }
        }
        return AiPlaceComparison(
            spokenSummary = j.optString("spokenSummary", ""),
            picks = picks
        )
    }

    suspend fun analyzeCarIssueOrWarningLight(
        description: String,
        photo: Bitmap?
    ): AiCarIssueAdvice {
        val scaledBitmap = photo?.let { downscaleForAi(it, maxSidePx = 1024) }
        val textPrompt = """
            السائق يواجه مشكلة في السيارة أو لمبة طبلون أو غراز في البر:
            ${description.ifBlank { "حلّل الصورة المرفقة للمبة الطبلون أو مشكلة السيارة بدقة." }}

            حدد مستوى الخطورة بدقة (آمن للمتابعة / توقف قريباً / توقف فوراً!)، اشرح المعنى ببساطة، وأعط خطوات عملية فورية مرتبة للتصرف الصحيح والآمن.
        """.trimIndent()
        val j = if (Keys.hasGeminiKey()) {
            val parts = buildList {
                if (scaledBitmap != null) add(DirectGeminiRestClient.bitmapToPart(scaledBitmap))
                add(DirectGeminiRestClient.RestPart.Text(textPrompt))
            }
            parseJsonLenient(
                DirectGeminiRestClient.generateText(
                    apiKey = Keys.gemini,
                    systemPrompt = systemPromptText,
                    parts = parts,
                    maxOutputTokens = 4096,
                    jsonSchema = DirectGeminiRestClient.carIssueJsonSchema
                )
            )
        } else {
            val prompt = content {
                if (scaledBitmap != null) image(scaledBitmap)
                text(textPrompt)
            }
            streamJson(primaryCarIssueModel, fallbackCarIssueModel, prompt)
        }
        val arr = j.optJSONArray("steps")
        val steps = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        return AiCarIssueAdvice(
            severity = j.optString("severity", "توقف قريباً"),
            title = j.optString("title", "تشخيص المشكلة"),
            spokenSummary = j.optString("spokenSummary", ""),
            explanation = j.optString("explanation", ""),
            steps = steps
        )
    }

    suspend fun analyzeConvoyStatus(convoySnapshot: String): AiConvoyAdvice {
        val textPrompt = """
            بيانات القافلة الحية الآن:
            $convoySnapshot

            لخّص حالة القافلة للسائق، من هو المتأخر أو البعيد وكم المسافة بين السيارات، وهل يوجد أي تنبيه طارئ، واقترح نقطة تجمع أو نصيحة تنسيق عملية.
        """.trimIndent()
        val j = if (Keys.hasGeminiKey()) {
            parseJsonLenient(
                DirectGeminiRestClient.generateText(
                    apiKey = Keys.gemini,
                    systemPrompt = systemPromptText,
                    parts = listOf(DirectGeminiRestClient.RestPart.Text(textPrompt)),
                    maxOutputTokens = 4096,
                    jsonSchema = DirectGeminiRestClient.convoyJsonSchema
                )
            )
        } else {
            streamJson(primaryConvoyModel, fallbackConvoyModel, content { text(textPrompt) })
        }
        val arr = j.optJSONArray("alerts")
        val alerts = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        return AiConvoyAdvice(
            spokenSummary = j.optString("spokenSummary", ""),
            statusHeadline = j.optString("statusHeadline", "ملخص القافلة"),
            regroupAdvice = j.optString("regroupAdvice", ""),
            alerts = alerts
        )
    }

    suspend fun analyzeTripStream(
        tripSnapshot: String,
        onChunk: (String) -> Unit
    ): String {
        val textPrompt = """
            لخّص هذه الرحلة / الكشتة بأسلوب عربي لطيف واحترافي في 4 سطور قصيرة (أبرز الإحصائيات + ملاحظة سلامة أو قيادة مفيدة):
            $tripSnapshot
        """.trimIndent()
        if (Keys.hasGeminiKey()) {
            val reply = DirectGeminiRestClient.generateText(
                apiKey = Keys.gemini,
                systemPrompt = systemPromptText,
                parts = listOf(DirectGeminiRestClient.RestPart.Text(textPrompt)),
                maxOutputTokens = 1024,
                jsonSchema = null
            )
            onChunk(reply)
            return reply
        }
        val prompt = content { text(textPrompt) }
        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            sb.toString()
        }
    }

    private fun downscaleForAi(src: Bitmap, maxSidePx: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxSidePx && h <= maxSidePx) return src
        val scale = maxSidePx.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * scale).toInt().coerceAtLeast(1)
        val nh = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }
}
