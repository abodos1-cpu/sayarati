package com.example.sayarati.service

import android.util.Log
import com.example.sayarati.data.Keys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private const val PREMIUM_VOICE_TAG = "PremiumSaudiVoice"

data class ElevenLabsVoicePreset(
    val id: String,
    val label: String,
    val note: String
)

/**
 * Direct, official REST clients for true human Saudi Arabic voices:
 * - **ElevenLabs Multilingual v2** (free tier 10,000 chars/month with user's personal API key)
 * - **Lahajati (لهجتي)** Saudi dialect specialist API (Najdi / Hejazi / Saudi colloquial)
 *
 * Every generated clip is permanently cached on device (`filesDir/sayarati_saudi_voice/`)
 * so repeated navigation phrases consume ZERO quota and play offline instantaneously.
 */
object PremiumSaudiVoiceClients {

    val elevenLabsPresets: List<ElevenLabsVoicePreset> = listOf(
        ElevenLabsVoicePreset("pNInz6obpgDQGcFmaJgB", "آدم • صوت رجالي رخيم", "واضح وممتاز للعامية السعودية"),
        ElevenLabsVoicePreset("ErXwobaYiN019PkySvjV", "سلطان • صوت رجالي دافئ", "نبرة طبيعية هادئة للرحلات"),
        ElevenLabsVoicePreset("N2lVS1w4EtoT3dr4eOWO", "فهد • صوت ملاح حازم", "سريع الوضوح للطرق السريعة"),
        ElevenLabsVoicePreset("EXAVITQu4vr4xnSDxMaL", "نورة • صوت نسائي طبيعي", "نطق بشري نقي ومريح")
    )

    @Volatile var lastElevenLabsError: String? = null
        private set
    @Volatile var lastLahajatiError: String? = null
        private set

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun hasElevenLabsKey(): Boolean = Keys.isSet(Keys.elevenLabs)
    fun hasLahajatiKey(): Boolean = Keys.isSet(Keys.lahajati)

    /** Verifies real audio file headers (MP3 ID3/MPEG, WAV RIFF, OGG, FLAC, M4A/MP4 ftyp). */
    fun isValidAudioBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 256) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // ID3 MP3 tag ("ID3")
        if (b0 == 'I'.code && b1 == 'D'.code && b2 == '3'.code) return true
        // Raw MPEG audio frame sync (0xFF 0xE0..0xFF)
        if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) return true
        // RIFF WAVE ("RIFF")
        if (b0 == 'R'.code && b1 == 'I'.code && b2 == 'F'.code && b3 == 'F'.code) return true
        // Ogg ("OggS")
        if (b0 == 'O'.code && b1 == 'g'.code && b2 == 'g'.code && b3 == 'S'.code) return true
        // FLAC ("fLaC")
        if (b0 == 'f'.code && b1 == 'L'.code && b2 == 'a'.code && b3 == 'C'.code) return true
        // MP4 / M4A ("....ftyp")
        if (bytes.size >= 8 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) return true
        return false
    }

    /**
     * Synthesizes studio-grade human Arabic/Saudi speech via ElevenLabs `eleven_multilingual_v2`.
     */
    suspend fun synthesizeViaElevenLabs(
        saudiText: String,
        targetFile: File,
        apiKey: String = Keys.elevenLabs,
        voiceId: String = Keys.elevenLabsVoiceId
    ): File? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val rawVoice = voiceId.trim()
        val cleanVoice = if (Regex("^[A-Za-z0-9_-]{8,64}$").matches(rawVoice)) rawVoice else "pNInz6obpgDQGcFmaJgB"
        val cleanText = saudiText.trim()
        if (cleanKey.isBlank() || cleanText.isBlank()) return@withContext null

        try {
            val payload = JSONObject()
                .put("text", cleanText)
                .put("model_id", "eleven_multilingual_v2")
                .put(
                    "voice_settings",
                    JSONObject()
                        .put("stability", 0.45)
                        .put("similarity_boost", 0.80)
                        .put("style", 0.28)
                        .put("use_speaker_boost", true)
                )
                .toString()

            val url = "https://api.elevenlabs.io/v1/text-to-speech/$cleanVoice?output_format=mp3_44100_128"
            val req = Request.Builder()
                .url(url)
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .header("xi-api-key", cleanKey)
                .header("Accept", "audio/mpeg")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    lastElevenLabsError = "ElevenLabs HTTP ${resp.code}"
                    Log.w(PREMIUM_VOICE_TAG, "ElevenLabs failed HTTP ${resp.code}")
                    return@withContext null
                }
                val bytes = resp.body?.bytes()
                if (bytes == null || !isValidAudioBytes(bytes)) {
                    lastElevenLabsError = "ElevenLabs invalid audio"
                    return@withContext null
                }
                writeAtomically(targetFile, bytes)
                lastElevenLabsError = null
                targetFile
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastElevenLabsError = e.message ?: "ElevenLabs error"
            Log.w(PREMIUM_VOICE_TAG, "ElevenLabs exception: ${e.message}")
            null
        }
    }

    /**
     * Synthesizes native Saudi colloquial speech via Lahajati (لهجتي) REST API.
     */
    suspend fun synthesizeViaLahajati(
        saudiText: String,
        targetFile: File,
        apiKey: String = Keys.lahajati,
        voiceId: String = Keys.lahajatiVoiceId
    ): File? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanText = saudiText.trim()
        if (cleanKey.isBlank() || cleanText.isBlank()) return@withContext null

        try {
            val payload = JSONObject()
                .put("text", cleanText)
                .put("input_mode", 0)
                .put("dialect_id", 1) // Saudi Najdi colloquial default
                .put("performance_id", 1)
                .apply {
                    if (voiceId.isNotBlank()) put("id_voice", voiceId.trim())
                }
                .toString()

            val req = Request.Builder()
                .url("https://lahajati.ai/api/v1/text-to-speech-absolute-control")
                .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .header("Authorization", "Bearer $cleanKey")
                .header("Accept", "audio/mpeg, application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    lastLahajatiError = "Lahajati HTTP ${resp.code}"
                    Log.w(PREMIUM_VOICE_TAG, "Lahajati failed HTTP ${resp.code}")
                    return@withContext null
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val rawBytes = resp.body?.bytes() ?: return@withContext null
                val audioBytes: ByteArray? = if (contentType.contains("json")) {
                    val json = runCatching { JSONObject(String(rawBytes, Charsets.UTF_8)) }.getOrNull()
                    val audioUrl = json?.optString("audio_url").orEmpty()
                        .ifBlank { json?.optString("url").orEmpty() }
                        .ifBlank { json?.optJSONObject("data")?.optString("audio_url").orEmpty() }
                    if (audioUrl.startsWith("http")) {
                        val dl = Request.Builder().url(audioUrl).build()
                        client.newCall(dl).execute().use { r2 -> if (r2.isSuccessful) r2.body?.bytes() else null }
                    } else null
                } else {
                    rawBytes
                }

                if (audioBytes == null || !isValidAudioBytes(audioBytes)) {
                    lastLahajatiError = "Lahajati invalid audio"
                    return@withContext null
                }
                writeAtomically(targetFile, audioBytes)
                lastLahajatiError = null
                targetFile
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastLahajatiError = e.message ?: "Lahajati error"
            Log.w(PREMIUM_VOICE_TAG, "Lahajati exception: ${e.message}")
            null
        }
    }

    private fun writeAtomically(targetFile: File, bytes: ByteArray) {
        targetFile.parentFile?.mkdirs()
        val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
        FileOutputStream(tmp).use { it.write(bytes) }
        if (targetFile.exists()) targetFile.delete()
        tmp.renameTo(targetFile)
    }
}
