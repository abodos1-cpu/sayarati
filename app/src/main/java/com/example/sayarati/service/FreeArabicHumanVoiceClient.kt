package com.example.sayarati.service

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val FREE_VOICE_TAG = "FreeArabicVoice"

/**
 * Reliable, zero-API-key, plain-HTTPS MP3 Arabic/Gulf human voice synthesizer.
 *
 * Uses zero WebSocket DRM and zero HuggingFace ZeroGPU quotas:
 * 1. StreamElements Amazon Polly Gulf Arabic Neural (`Zayd` Gulf male -> `Zeina` -> `Hala`)
 * 2. SoundOfText REST API (`api.soundoftext.com/sounds`, Google Arabic `ar` MP3)
 * 3. Direct Google Translate Arabic MP3 (`translate.google.com/translate_tts`)
 *
 * Validates magic audio headers (MP3/ID3/RIFF/OGG/FLAC) before saving so MediaPlayer never
 * receives HTML error pages.
 */
object FreeArabicHumanVoiceClient {
    private const val COOLDOWN_MS = 2L * 60_000L
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    @Volatile private var pollyCooldownUntilMs = 0L
    @Volatile private var soundOfTextCooldownUntilMs = 0L
    @Volatile private var googleMp3CooldownUntilMs = 0L

    @Volatile var lastPollyError: String? = null
        private set
    @Volatile var lastSoundOfTextError: String? = null
        private set
    @Volatile var lastGoogleMp3Error: String? = null
        private set

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(9, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    fun clearCooldowns() {
        pollyCooldownUntilMs = 0L
        soundOfTextCooldownUntilMs = 0L
        googleMp3CooldownUntilMs = 0L
    }

    /** Verifies real audio file headers (MP3 ID3 / MPEG frame sync, WAV RIFF, OGG, FLAC). */
    internal fun isValidAudioBytes(bytes: ByteArray): Boolean {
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
        return false
    }

    /** Splits longer Arabic text cleanly at commas/spaces so GET endpoints stay under 180 chars. */
    internal fun splitForShortTts(text: String, maxChars: Int = 170): List<String> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.length <= maxChars) return listOf(clean)
        val result = mutableListOf<String>()
        var remaining = clean
        while (remaining.length > maxChars) {
            val window = remaining.substring(0, maxChars)
            val breakIdx = listOf(
                window.lastIndexOf('،'),
                window.lastIndexOf('.'),
                window.lastIndexOf(' ')
            ).firstOrNull { it >= maxChars / 3 } ?: maxChars
            result.add(remaining.substring(0, breakIdx).trim())
            remaining = remaining.substring(breakIdx).trimStart(' ', '،', '.')
        }
        if (remaining.isNotBlank()) result.add(remaining)
        return result
    }

    /**
     * Synthesizes Arabic/Gulf male human voice via StreamElements Amazon Polly endpoint
     * (`Zayd` Gulf Arabic male -> `Zeina` -> `Hala`).
     */
    suspend fun synthesizeViaStreamElementsPolly(
        arabicText: String,
        targetFile: File,
        bypassCooldown: Boolean = false
    ): Pair<File, String>? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now < pollyCooldownUntilMs) return@withContext null
        val clean = arabicText.trim()
        if (clean.isEmpty()) return@withContext null

        val voices = listOf("Zayd" to "زيد الخليجي", "Zeina" to "صوت عربي بشري", "Hala" to "هلا الخليجي")
        var hadTransientError = false
        for ((voiceId, label) in voices) {
            try {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val url = "https://api.streamelements.com/kappa/v2/speech?voice=$voiceId&text=$encoded"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_UA)
                    .header("Accept", "audio/mpeg, audio/*;q=0.9, */*;q=0.5")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && isValidAudioBytes(bytes)) {
                            writeAtomically(targetFile, bytes)
                            lastPollyError = null
                            pollyCooldownUntilMs = 0L
                            return@withContext targetFile to label
                        }
                        lastPollyError = "Polly invalid audio"
                    } else {
                        lastPollyError = "Polly HTTP ${resp.code}"
                        if (resp.code == 403 || resp.code == 429 || resp.code >= 500) {
                            hadTransientError = true
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastPollyError = e.message ?: "Polly error"
                hadTransientError = true
                Log.w(FREE_VOICE_TAG, "Polly ($voiceId) failed: ${e.message}")
            }
        }
        if (hadTransientError) {
            pollyCooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
        }
        null
    }

    /**
     * Synthesizes Arabic MP3 via SoundOfText (`https://api.soundoftext.com/sounds`).
     */
    suspend fun synthesizeViaSoundOfText(
        arabicText: String,
        targetFile: File,
        bypassCooldown: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now < soundOfTextCooldownUntilMs) return@withContext null
        val chunks = splitForShortTts(arabicText, maxChars = 175)
        if (chunks.isEmpty()) return@withContext null

        try {
            val out = ByteArrayOutputStream(24 * 1024)
            for (chunk in chunks) {
                val payload = JSONObject()
                    .put("engine", "Google")
                    .put(
                        "data",
                        JSONObject()
                            .put("text", chunk)
                            .put("voice", "ar")
                    )
                    .toString()

                val postReq = Request.Builder()
                    .url("https://api.soundoftext.com/sounds")
                    .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .header("Accept", "application/json")
                    .header("User-Agent", BROWSER_UA)
                    .build()

                val soundId = client.newCall(postReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastSoundOfTextError = "SoundOfText POST ${resp.code}"
                        return@use null
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    if (json.optBoolean("success", false)) {
                        json.optString("id", "").takeIf { it.isNotBlank() }
                    } else {
                        lastSoundOfTextError = json.optString("message", "SoundOfText rejected")
                        null
                    }
                } ?: run {
                    soundOfTextCooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
                    return@withContext null
                }

                var mp3Url: String? = null
                for (poll in 0 until 8) {
                    if (poll > 0) delay(320L)
                    val getReq = Request.Builder()
                        .url("https://api.soundoftext.com/sounds/$soundId")
                        .header("Accept", "application/json")
                        .header("User-Agent", BROWSER_UA)
                        .build()
                    val statusPair = client.newCall(getReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use "Error" to null
                        val json = JSONObject(resp.body?.string().orEmpty())
                        json.optString("status", "") to json.optString("location", "").takeIf { it.isNotBlank() }
                    }
                    if (statusPair.first.equals("Done", ignoreCase = true) && statusPair.second != null) {
                        mp3Url = statusPair.second
                        break
                    } else if (statusPair.first.equals("Error", ignoreCase = true)) {
                        lastSoundOfTextError = "SoundOfText status Error"
                        break
                    }
                }

                if (mp3Url == null) {
                    soundOfTextCooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
                    return@withContext null
                }

                val dlReq = Request.Builder()
                    .url(mp3Url)
                    .header("User-Agent", BROWSER_UA)
                    .build()
                val bytes = client.newCall(dlReq).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.bytes() else null
                }
                if (bytes == null || !isValidAudioBytes(bytes)) {
                    lastSoundOfTextError = "SoundOfText audio invalid"
                    return@withContext null
                }
                out.write(bytes)
            }

            val allBytes = out.toByteArray()
            if (!isValidAudioBytes(allBytes)) return@withContext null
            writeAtomically(targetFile, allBytes)
            lastSoundOfTextError = null
            soundOfTextCooldownUntilMs = 0L
            targetFile
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastSoundOfTextError = e.message ?: "SoundOfText error"
            soundOfTextCooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
            Log.w(FREE_VOICE_TAG, "SoundOfText failed: ${e.message}")
            null
        }
    }

    /**
     * Direct Google Translate Arabic MP3 endpoint fallback (chunked <= 170 chars).
     */
    suspend fun synthesizeViaGoogleTranslateMp3(
        arabicText: String,
        targetFile: File,
        bypassCooldown: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now < googleMp3CooldownUntilMs) return@withContext null
        val chunks = splitForShortTts(arabicText, maxChars = 170)
        if (chunks.isEmpty()) return@withContext null

        try {
            val out = ByteArrayOutputStream(24 * 1024)
            for (chunk in chunks) {
                val encoded = URLEncoder.encode(chunk, "UTF-8")
                val url = "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=ar&q=$encoded"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_UA)
                    .header("Referer", "https://translate.google.com/")
                    .build()
                val bytes = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastGoogleMp3Error = "GoogleTTS HTTP ${resp.code}"
                        return@use null
                    }
                    resp.body?.bytes()
                }
                if (bytes == null || !isValidAudioBytes(bytes)) {
                    googleMp3CooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
                    return@withContext null
                }
                out.write(bytes)
            }
            val allBytes = out.toByteArray()
            if (!isValidAudioBytes(allBytes)) return@withContext null
            writeAtomically(targetFile, allBytes)
            lastGoogleMp3Error = null
            googleMp3CooldownUntilMs = 0L
            targetFile
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastGoogleMp3Error = e.message ?: "GoogleTTS error"
            googleMp3CooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS
            Log.w(FREE_VOICE_TAG, "Google Translate MP3 failed: ${e.message}")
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
