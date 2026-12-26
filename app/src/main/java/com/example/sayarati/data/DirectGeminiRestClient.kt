package com.example.sayarati.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val DIRECT_AI_TAG = "DirectGeminiRest"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/**
 * Direct Gemini Developer REST API client used ONLY when the user explicitly enters
 * their own Gemini API key in Sayarati Settings (for sideloaded phone / car head-unit APKs
 * where Google Play / App Check attestation is unavailable).
 *
 * Security:
 * - Sends the user-supplied key exclusively via the `x-goog-api-key` HTTP header (never in URLs).
 * - Never logs the API key.
 * - Automatically falls back across supported Gemini Flash models and discovers an available
 *   Flash model via `/v1beta/models` if a model returns 404 on the user's tier.
 */
object DirectGeminiRestClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(18, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val preferredModels = listOf(
        "gemini-4-hydrogen",
        "gemini-3.8-flash",
        "gemini-3.5-flash",
        "gemini-3.5-flash-lite",
        "gemini-2.5-flash"
    )

    @Volatile
    private var cachedDiscoveredModel: String? = null

    sealed interface RestPart {
        data class Text(val text: String) : RestPart
        data class InlineData(val mimeType: String, val base64: String) : RestPart
    }

    fun bitmapToPart(bitmap: Bitmap): RestPart.InlineData {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        return RestPart.InlineData("image/jpeg", b64)
    }

    fun audioToPart(bytes: ByteArray, mimeType: String = "audio/mp4"): RestPart.InlineData {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return RestPart.InlineData(mimeType, b64)
    }

    /**
     * Tests a user-entered Gemini API key and returns the working model name on success.
     */
    suspend fun verifyApiKey(rawKey: String): Result<String> = withContext(Dispatchers.IO) {
        val key = rawKey.trim().replace(Regex("\\s+"), "")
        if (key.length < 15) {
            return@withContext Result.failure(IllegalArgumentException("مفتاح API قصير جداً أو غير مكتمل"))
        }
        try {
            val models = discoverGenerateContentModels(key)
            val picked = pickBestModel(models)
                ?: return@withContext Result.failure(IllegalStateException("المفتاح صحيح لكن لا توجد نماذج Gemini مفعّلة عليه"))
            cachedDiscoveredModel = picked
            Result.success(picked)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun generateText(
        apiKey: String,
        systemPrompt: String,
        parts: List<RestPart>,
        maxOutputTokens: Int = 2048,
        jsonSchema: JSONObject? = null
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim().replace(Regex("\\s+"), "")
        if (key.isBlank()) throw IllegalStateException("مفتاح Gemini API غير موجود")

        val candidates = buildList {
            cachedDiscoveredModel?.let { add(it) }
            preferredModels.forEach { if (it !in this) add(it) }
        }.toMutableList()

        var lastError: Throwable? = null
        var discoveredOnce = false

        var idx = 0
        while (idx < candidates.size) {
            val model = candidates[idx]
            idx++
            try {
                val text = executeGenerateContent(
                    apiKey = key,
                    model = model,
                    systemPrompt = systemPrompt,
                    parts = parts,
                    maxOutputTokens = maxOutputTokens,
                    jsonSchema = jsonSchema
                )
                cachedDiscoveredModel = model
                return@withContext text
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpStatusException) {
                lastError = e
                val code = e.code
                val low = e.serverMessage.lowercase()
                // Invalid key / permission error -> fail fast with actionable message
                if ((code == 400 || code == 401 || code == 403) &&
                    ("api key" in low || "api_key" in low || "invalid" in low && "key" in low)
                ) {
                    throw IllegalStateException("API_KEY_INVALID: ${e.serverMessage}", e)
                }
                // Model not found (404) -> discover models supported by this exact key once
                if (code == 404 && !discoveredOnce) {
                    discoveredOnce = true
                    runCatching { discoverGenerateContentModels(key) }
                        .getOrNull()
                        ?.let { available ->
                            val best = pickBestModel(available)
                            if (best != null && best !in candidates) {
                                candidates.add(idx, best)
                            }
                            available.take(3).forEach { m ->
                                if (m !in candidates) candidates.add(m)
                            }
                        }
                    continue
                }
                // Transient quota/overload/not-found -> try next fallback model
                if (code in setOf(404, 429, 500, 502, 503, 504)) {
                    Log.w(DIRECT_AI_TAG, "Model $model failed with HTTP $code; trying next candidate")
                    continue
                }
                // If responseSchema or thinkingConfig rejected with 400 on a specific model, retry once without schema/thinking on next
                if (code == 400 && idx < candidates.size) {
                    Log.w(DIRECT_AI_TAG, "Model $model returned 400 (${e.serverMessage.take(80)}); trying next candidate")
                    continue
                }
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(DIRECT_AI_TAG, "Model $model threw ${e.javaClass.simpleName}; trying next candidate")
            }
        }

        throw lastError ?: IllegalStateException("تعذّر الاتصال بخدمة Gemini بمفتاحك الحالي")
    }

    private fun executeGenerateContent(
        apiKey: String,
        model: String,
        systemPrompt: String,
        parts: List<RestPart>,
        maxOutputTokens: Int,
        jsonSchema: JSONObject?
    ): String {
        val url = "$GEMINI_API_BASE/models/$model:generateContent"

        val partsJson = JSONArray()
        for (p in parts) {
            when (p) {
                is RestPart.Text -> partsJson.put(JSONObject().put("text", p.text))
                is RestPart.InlineData -> partsJson.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", p.mimeType)
                            .put("data", p.base64)
                    )
                )
            }
        }

        val genCfg = JSONObject().put("maxOutputTokens", maxOutputTokens)
        if (jsonSchema != null) {
            genCfg.put("responseMimeType", "application/json")
            genCfg.put("responseSchema", jsonSchema)
        }

        val bodyJson = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", partsJson)
                )
            )
            .put("generationConfig", genCfg)

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").ifBlank { "HTTP ${resp.code}" }
                throw HttpStatusException(resp.code, errMsg)
            }
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("لم يرجع النموذج أي إجابة")
            val sb = StringBuilder()
            if (candidates.length() > 0) {
                val content = candidates.getJSONObject(0).optJSONObject("content")
                val outParts = content?.optJSONArray("parts")
                if (outParts != null) {
                    for (i in 0 until outParts.length()) {
                        val partObj = outParts.optJSONObject(i) ?: continue
                        if (partObj.optBoolean("thought", false)) continue
                        val t = partObj.optString("text", "")
                        if (t.isNotEmpty()) sb.append(t)
                    }
                }
            }
            val result = sb.toString().trim()
            if (result.isBlank()) throw IllegalStateException("لم يصل رد نصي من المستشار الذكي")
            return result
        }
    }

    private fun discoverGenerateContentModels(apiKey: String): List<String> {
        val request = Request.Builder()
            .url("$GEMINI_API_BASE/models?pageSize=100")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()

        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").ifBlank { "HTTP ${resp.code}" }
                if (resp.code in setOf(400, 401, 403)) {
                    throw IllegalStateException("API_KEY_INVALID: $errMsg")
                }
                throw HttpStatusException(resp.code, errMsg)
            }
            val arr = JSONObject(raw).optJSONArray("models") ?: return emptyList()
            val valid = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").removePrefix("models/").trim()
                if (name.isBlank() || !name.startsWith("gemini")) continue
                val low = name.lowercase()
                if ("embedding" in low || "tts" in low || "image" in low || "aqa" in low || "live" in low || "robotics" in low) continue
                val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                var supportsGenerate = false
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") {
                        supportsGenerate = true
                        break
                    }
                }
                if (supportsGenerate) valid.add(name)
            }
            return valid
        }
    }

    internal fun pickBestModel(available: List<String>): String? {
        if (available.isEmpty()) return null
        for (pref in preferredModels) {
            if (pref in available) return pref
        }
        // Prefer newest flash model available on the user's key
        val flashModels = available.filter { "flash" in it.lowercase() && "1.5" !in it && "1.0" !in it && "2.0" !in it }
        if (flashModels.isNotEmpty()) {
            return flashModels.sortedDescending().first()
        }
        return available.firstOrNull { "flash" in it.lowercase() } ?: available.first()
    }

    // ---- Shared JSON schemas matching SayaratiAiAdvisor ----

    val drivingReplyJsonSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("transcript", JSONObject().put("type", "STRING"))
                    .put("title", JSONObject().put("type", "STRING"))
                    .put("spokenSummary", JSONObject().put("type", "STRING"))
                    .put("detailText", JSONObject().put("type", "STRING"))
                    .put(
                        "actionType",
                        JSONObject()
                            .put("type", "STRING")
                            .put(
                                "enum",
                                JSONArray(
                                    listOf(
                                        "NONE", "SEARCH_PLACE", "SEARCH_NEARBY_CATEGORY",
                                        "OPEN_KASHTA", "OPEN_SOS", "OPEN_PLANNER",
                                        "OPEN_OFFLINE_MAPS", "OPEN_CONVOY"
                                    )
                                )
                            )
                    )
                    .put("actionQuery", JSONObject().put("type", "STRING"))
                    .put("actionLabel", JSONObject().put("type", "STRING"))
                    .put(
                        "followUps",
                        JSONObject()
                            .put("type", "ARRAY")
                            .put("items", JSONObject().put("type", "STRING"))
                    )
            )
            .put("required", JSONArray(listOf("title", "spokenSummary", "detailText", "actionType")))
    }

    val kashtaJsonSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "readinessLevel",
                        JSONObject()
                            .put("type", "STRING")
                            .put("enum", JSONArray(listOf("ممتاز", "انتبه", "حذر شديد")))
                    )
                    .put("headline", JSONObject().put("type", "STRING"))
                    .put("spokenSummary", JSONObject().put("type", "STRING"))
                    .put("coverageAdvice", JSONObject().put("type", "STRING"))
                    .put("timingAdvice", JSONObject().put("type", "STRING"))
                    .put(
                        "checklist",
                        JSONObject()
                            .put("type", "ARRAY")
                            .put("items", JSONObject().put("type", "STRING"))
                    )
            )
            .put(
                "required",
                JSONArray(listOf("readinessLevel", "headline", "spokenSummary", "coverageAdvice", "timingAdvice", "checklist"))
            )
    }

    val placeCompareJsonSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("spokenSummary", JSONObject().put("type", "STRING"))
                    .put(
                        "picks",
                        JSONObject()
                            .put("type", "ARRAY")
                            .put(
                                "items",
                                JSONObject()
                                    .put("type", "OBJECT")
                                    .put(
                                        "properties",
                                        JSONObject()
                                            .put("placeName", JSONObject().put("type", "STRING"))
                                            .put("badge", JSONObject().put("type", "STRING"))
                                            .put("reason", JSONObject().put("type", "STRING"))
                                    )
                                    .put("required", JSONArray(listOf("placeName", "badge", "reason")))
                            )
                    )
            )
            .put("required", JSONArray(listOf("spokenSummary", "picks")))
    }

    val carIssueJsonSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "severity",
                        JSONObject()
                            .put("type", "STRING")
                            .put("enum", JSONArray(listOf("آمن للمتابعة", "توقف قريباً", "توقف فوراً!")))
                    )
                    .put("title", JSONObject().put("type", "STRING"))
                    .put("spokenSummary", JSONObject().put("type", "STRING"))
                    .put("explanation", JSONObject().put("type", "STRING"))
                    .put(
                        "steps",
                        JSONObject()
                            .put("type", "ARRAY")
                            .put("items", JSONObject().put("type", "STRING"))
                    )
            )
            .put("required", JSONArray(listOf("severity", "title", "spokenSummary", "explanation", "steps")))
    }

    val convoyJsonSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("spokenSummary", JSONObject().put("type", "STRING"))
                    .put("statusHeadline", JSONObject().put("type", "STRING"))
                    .put("regroupAdvice", JSONObject().put("type", "STRING"))
                    .put(
                        "alerts",
                        JSONObject()
                            .put("type", "ARRAY")
                            .put("items", JSONObject().put("type", "STRING"))
                    )
            )
            .put("required", JSONArray(listOf("spokenSummary", "statusHeadline", "regroupAdvice", "alerts")))
    }

    private class HttpStatusException(val code: Int, val serverMessage: String) :
        RuntimeException("HTTP $code: $serverMessage")
}
