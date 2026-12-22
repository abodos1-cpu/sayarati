package com.example.sayarati.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

private const val HUMAN_VOICE_TAG = "HumanArabicVoice"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val MAX_CACHE_FILES = 80
private const val LIVE_TTS_TIMEOUT_MS = 12_000L
private const val URGENT_TTS_TIMEOUT_MS = 6_500L

@RequiresApi(26)
private object HumanVoiceFocusApi26 {
    fun build(attrs: AudioAttributes): Any =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .build()

    fun request(am: AudioManager, req: Any) {
        (req as? AudioFocusRequest)?.let { am.requestAudioFocus(it) }
    }

    fun abandon(am: AudioManager, req: Any) {
        (req as? AudioFocusRequest)?.let { am.abandonAudioFocusRequest(it) }
    }
}

data class HumanArabicVoicePersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val stylePrompt: String
)

/**
 * Natural human-like Arabic AI voice engine powered by Firebase AI Logic (`gemini-3.1-flash-tts-preview`).
 *
 * Features:
 * - Authentic human-sounding Arabic speech with crystal-clear pronunciation (never robotic).
 * - Persistent on-device audio cache so repeated turn-by-turn phrases play instantaneously & offline.
 * - One-tap pre-warming of core navigation & road-hazard phrases for deep-desert offline trips.
 * - Smooth car stereo ducking via Navigation Guidance AudioAttributes.
 * - Instant automatic fallback to device TTS whenever offline and uncached.
 */
object HumanArabicVoiceService {
    val personas: List<HumanArabicVoicePersona> = listOf(
        HumanArabicVoicePersona(
            id = "Charon",
            title = "سلطان • صوت بشري رخيم",
            subtitle = "نبرة عربية فصيحة وواضحة جداً للملاحة والقيادة",
            stylePrompt = "انطق العبارة التالية بصوت بشري عربي فصيح رخيم وواضح وهادئ كملاح سيارات محترف، بدون أي إضافات أو شرح:"
        ),
        HumanArabicVoicePersona(
            id = "Orus",
            title = "فهد • صوت بشري حازم",
            subtitle = "نبرة قوية وسريعة الوضوح للطرق السريعة والتنبيهات",
            stylePrompt = "انطق العبارة التالية بصوت بشري عربي واضح وحازم ومباشر لتوجيه السائق، بدون أي إضافات:"
        ),
        HumanArabicVoicePersona(
            id = "Puck",
            title = "سلمان • صوت بشري دافئ",
            subtitle = "نبرة طبيعية مريحة للرحلات الطويلة والكشتات",
            stylePrompt = "انطق العبارة التالية بصوت بشري عربي طبيعي ودافئ وواضح النطق، بدون أي إضافات:"
        ),
        HumanArabicVoicePersona(
            id = "Kore",
            title = "نورة • صوت نسائي عربي فصيح",
            subtitle = "نطق عربي متقن ونقي جداً ومريح للسمع",
            stylePrompt = "انطق العبارة التالية بصوت نسائي بشري عربي فصيح وواضح جداً كملاحة سيارات، بدون أي إضافات:"
        )
    )

    private val commonNavPhrases = listOf(
        "بدأت الملاحة، رافقتك السلامة",
        "بعد مئتي متر، انعطف يميناً",
        "بعد مئتي متر، انعطف يساراً",
        "بعد خمسمئة متر، انعطف يميناً",
        "بعد خمسمئة متر، انعطف يساراً",
        "استمر مباشرة",
        "انعطف يميناً الآن",
        "انعطف يساراً الآن",
        "ادخل الدوار",
        "تجاوزت حد السرعة، خفف سرعتك",
        "انتبه، أمامك مطب صناعي",
        "انتبه، أمامك كاميرا ساهر",
        "انتبه، أمامك حفرة في الطريق",
        "جاري إعادة حساب المسار",
        "وصلت إلى وجهتك، الحمد لله على السلامة"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playMutex = Mutex()
    private val modelsByVoice = ConcurrentHashMap<String, GenerativeModel>()

    @Volatile private var appContext: Context? = null
    @Volatile private var mediaPlayer: MediaPlayer? = null
    @Volatile private var activeSpeakJob: Job? = null
    @Volatile private var audioFocusReq: Any? = null

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _selectedPersonaId = MutableStateFlow("Charon")
    val selectedPersonaId: StateFlow<String> = _selectedPersonaId.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _statusNote = MutableStateFlow("صوت بشري عربي جاهز")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    private val _prewarmProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val prewarmProgress: StateFlow<Pair<Int, Int>?> = _prewarmProgress.asStateFlow()

    private val _cachedCount = MutableStateFlow(0)
    val cachedCount: StateFlow<Int> = _cachedCount.asStateFlow()

    private val navAttrs: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    fun init(context: Context) {
        runCatching {
            val app = context.applicationContext
            appContext = app
            val prefs = app.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            _enabled.value = prefs.getBoolean("human_ai_voice_on", true)
            val savedId = prefs.getString("human_ai_voice_id", "Charon") ?: "Charon"
            _selectedPersonaId.value = if (personas.any { it.id == savedId }) savedId else "Charon"
            scope.launch { refreshCachedCount() }
        }
    }

    fun currentPersona(): HumanArabicVoicePersona =
        personas.firstOrNull { it.id == _selectedPersonaId.value } ?: personas.first()

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("human_ai_voice_on", on)?.apply()
        if (!on) stopPlayback()
    }

    fun selectPersona(personaId: String, preview: Boolean = true) {
        val valid = personas.firstOrNull { it.id == personaId } ?: return
        _selectedPersonaId.value = valid.id
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putString("human_ai_voice_id", valid.id)?.apply()
        if (preview) {
            speak(
                text = "أهلاً بك في سيارتي، بعد مئتي متر انعطف يميناً، رافقتك السلامة",
                urgent = true,
                fallbackToDevice = { VoiceEngine.speakDeviceFallback(it, urgent = true) }
            )
        }
    }

    fun stopPlayback() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        releasePlayer()
        _isSpeaking.value = false
    }

    /**
     * Speaks Arabic text with the human AI voice.
     * Plays instantly from local cache when previously generated, otherwise streams via Gemini TTS
     * and caches for future offline use. Falls back smoothly to device TTS if offline or slow.
     */
    fun speak(
        text: String,
        urgent: Boolean = false,
        fallbackToDevice: (String) -> Unit
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (urgent) {
            activeSpeakJob?.cancel()
            releasePlayer()
        }
        val persona = currentPersona()
        activeSpeakJob = scope.launch {
            try {
                val cachedFile = cacheFileFor(persona.id, clean)
                val audioFile = if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 128L) {
                    _statusNote.value = "🎙️ ${persona.title} (من الذاكرة الفورية)"
                    cachedFile
                } else {
                    _statusNote.value = "🎙️ جاري نطق الصوت البشري…"
                    val timeout = if (urgent) URGENT_TTS_TIMEOUT_MS else LIVE_TTS_TIMEOUT_MS
                    val generated = synthesizeToFile(persona, clean, cachedFile, timeout)
                    if (generated != null) {
                        _statusNote.value = "🎙️ ${persona.title}"
                        generated
                    } else {
                        _statusNote.value = "بدون إنترنت — تم استخدام الصوت المحلي"
                        fallbackToDevice(clean)
                        return@launch
                    }
                }
                playAudioFile(audioFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HUMAN_VOICE_TAG, "Human AI voice playback fallback: ${e.message}")
                _statusNote.value = "تعذّر الصوت البشري مؤقتاً — تم استخدام الصوت المحلي"
                fallbackToDevice(clean)
            }
        }
    }

    /**
     * Pre-generates and caches essential turn-by-turn & hazard phrases in the currently selected
     * human Arabic voice so deep-desert offline navigation keeps crystal-clear human speech.
     */
    fun prewarmCommonNavPhrases() {
        if (_prewarmProgress.value != null) return
        val persona = currentPersona()
        scope.launch {
            val total = commonNavPhrases.size
            _prewarmProgress.value = 0 to total
            var done = 0
            try {
                for (phrase in commonNavPhrases) {
                    val f = cacheFileFor(persona.id, phrase)
                    if (f == null || !f.exists() || f.length() <= 128L) {
                        synthesizeToFile(persona, phrase, f, timeoutMs = 15_000L)
                    }
                    done++
                    _prewarmProgress.value = done to total
                }
                _statusNote.value = "✅ تم تجهيز $total عبارة ملاحة بصوت ${persona.title} للعمل بدون نت"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(HUMAN_VOICE_TAG, "Prewarm failed", e)
                _statusNote.value = "تعذّر تجهيز بعض العبارات — تأكد من الاتصال بالإنترنت"
            } finally {
                _prewarmProgress.value = null
                refreshCachedCount()
            }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private fun getOrCreateTtsModel(voiceId: String): GenerativeModel =
        modelsByVoice.computeIfAbsent(voiceId) { id ->
            Firebase.ai.generativeModel(
                modelName = GEMINI_TTS_MODEL,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(id))
                }
            )
        }

    private suspend fun synthesizeToFile(
        persona: HumanArabicVoicePersona,
        arabicText: String,
        targetFile: File?,
        timeoutMs: Long
    ): File? = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext null
        val prompt = "${persona.stylePrompt}\n$arabicText"
        try {
            val response = withTimeout(timeoutMs) {
                getOrCreateTtsModel(persona.id).generateContent(prompt)
            }
            val inlinePart = response.candidates
                .asSequence()
                .flatMap { it.content.parts.asSequence() }
                .filterIsInstance<InlineDataPart>()
                .firstOrNull { it.inlineData.isNotEmpty() }
                ?: return@withContext null

            val rawBytes = inlinePart.inlineData
            val mime = inlinePart.mimeType.lowercase()
            val playableBytes = when {
                mime.contains("wav") || mime.contains("mp3") || mime.contains("mpeg") ||
                    mime.contains("ogg") || mime.contains("aac") || mime.contains("mp4") -> rawBytes
                else -> {
                    val sampleRate = parseSampleRateFromMime(mime) ?: 24_000
                    wrapPcm16MonoAsWav(rawBytes, sampleRate)
                }
            }

            val outFile = targetFile ?: File(ctx.cacheDir, "sayarati_voice_tmp_${System.currentTimeMillis()}.wav")
            outFile.parentFile?.mkdirs()
            val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
            FileOutputStream(tmp).use { it.write(playableBytes) }
            if (outFile.exists()) outFile.delete()
            tmp.renameTo(outFile)
            trimCacheIfNeeded()
            refreshCachedCount()
            outFile
        } catch (e: TimeoutCancellationException) {
            Log.w(HUMAN_VOICE_TAG, "Gemini TTS timed out after ${timeoutMs}ms")
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(HUMAN_VOICE_TAG, "Gemini TTS generation error", e)
            null
        }
    }

    private suspend fun playAudioFile(file: File) = playMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() <= 64L) return@withContext
            releasePlayer()
            requestAudioFocus()
            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
            val mp = MediaPlayer()
            mediaPlayer = mp
            _isSpeaking.value = true
            try {
                mp.setAudioAttributes(navAttrs)
                mp.setDataSource(file.absolutePath)
                mp.setOnCompletionListener {
                    done.complete(Unit)
                }
                mp.setOnErrorListener { _, _, _ ->
                    done.complete(Unit)
                    true
                }
                mp.prepare()
                mp.start()
                done.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HUMAN_VOICE_TAG, "MediaPlayer error: ${e.message}")
            } finally {
                releasePlayer()
                abandonAudioFocus()
                _isSpeaking.value = false
            }
        }
    }

    private fun releasePlayer() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }

    private fun requestAudioFocus() {
        val am = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                val req = audioFocusReq ?: HumanVoiceFocusApi26.build(navAttrs).also { audioFocusReq = it }
                HumanVoiceFocusApi26.request(am, req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                audioFocusReq?.let { HumanVoiceFocusApi26.abandon(am, it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun cacheDir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.cacheDir, "sayarati_human_voice").apply { mkdirs() }
    }

    private fun cacheFileFor(voiceId: String, text: String): File? {
        val dir = cacheDir() ?: return null
        val key = sha256("$voiceId|${text.trim().replace(Regex("\\s+"), " ")}")
        return File(dir, "$key.wav")
    }

    private fun refreshCachedCount() {
        val count = cacheDir()?.listFiles()?.count { it.isFile && it.name.endsWith(".wav") } ?: 0
        _cachedCount.value = count
    }

    private fun trimCacheIfNeeded() {
        val dir = cacheDir() ?: return
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".wav") } ?: return
        if (files.size <= MAX_CACHE_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHE_FILES)
            .forEach { runCatching { it.delete() } }
    }

    private fun sha256(s: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun parseSampleRateFromMime(mime: String): Int? {
        val m = Regex("rate=(\\d+)").find(mime) ?: return null
        return m.groupValues.getOrNull(1)?.toIntOrNull()?.coerceIn(8_000, 48_000)
    }

    /** Wraps 16-bit signed little-endian mono PCM bytes in a standard RIFF WAVE header. */
    private fun wrapPcm16MonoAsWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcm.size
        val chunkSize = 36 + dataSize

        val out = ByteArrayOutputStream(44 + dataSize)
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(chunkSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16) // PCM subchunk size
        writeShortLE(1) // AudioFormat = PCM
        writeShortLE(channels)
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(blockAlign)
        writeShortLE(bitsPerSample)
        writeAscii("data")
        writeIntLE(dataSize)
        out.write(pcm)
        return out.toByteArray()
    }
}
