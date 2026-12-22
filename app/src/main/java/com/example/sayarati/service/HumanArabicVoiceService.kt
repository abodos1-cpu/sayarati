package com.example.sayarati.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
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
import kotlinx.coroutines.delay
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

private const val HUMAN_VOICE_TAG = "SaudiHumanVoice"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val MAX_SAVED_CLIPS = 160
private const val NAMAA_LIVE_TIMEOUT_MS = 18_000L
private const val NAMAA_URGENT_TIMEOUT_MS = 12_000L
private const val EDGE_LIVE_TIMEOUT_MS = 12_000L
private const val EDGE_URGENT_TIMEOUT_MS = 8_000L
private const val GEMINI_LIVE_TIMEOUT_MS = 16_000L
private const val GEMINI_URGENT_TIMEOUT_MS = 10_000L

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
    val saudiStylePrompt: String
)

/**
 * Pure human Saudi colloquial voice engine — ZERO robotic Android TextToSpeech fallback.
 *
 * Audio resolution pipeline:
 * 1. Permanent on-device storage (`filesDir/sayarati_saudi_voice/`) -> instant 0ms offline playback.
 * 2. NAMAA Saudi Voice (`omarelshehy/NAMAA-Saudi-Voice`, free & open-source colloquial Saudi TTS).
 * 3. Microsoft Saudi Neural Voice (`ar-SA-HamedNeural`, free zero-key 24kHz human Saudi male voice,
 *    ~350ms latency, works on every Android phone & car head unit without App Check).
 * 4. Firebase AI Logic Gemini TTS (`gemini-3.1-flash-tts-preview`) prompted in Saudi Najdi dialect.
 * 5. If completely offline for an uncached phrase, plays a clean navigation chime (never robotic TTS).
 */
object HumanArabicVoiceService {
    const val NAMAA_PERSONA_ID = "NamaaSaudi"

    val saudiVoice = HumanArabicVoicePersona(
        id = NAMAA_PERSONA_ID,
        title = "نماء السعودي • اللهجة السعودية العامية",
        subtitle = "صوت بشري سعودي حقيقي فقط (تم إلغاء جميع الأصوات الآلية)",
        saudiStylePrompt = "انطق العبارة التالية بلهجة سعودية عامية نجدية طبيعية جداً بصوت رجل سعودي حقيقي، بدون أي إضافات:"
    )

    val personas: List<HumanArabicVoicePersona> = listOf(saudiVoice)

    val commonNavPhrases: List<String> = listOf(
        "توكلنا على الله، بدأت الملاحة، درب السلامة",
        "بعد ميتين متر، خذ يمين",
        "بعد ميتين متر، خذ يسار",
        "بعد خمسمية متر، خذ يمين",
        "بعد خمسمية متر، خذ يسار",
        "خذ يمين الحين",
        "خذ يسار الحين",
        "كمّل سيده",
        "خذ فوق تحت",
        "ادخل الدوار",
        "تجاوزت السرعة يا الغالي، هدّ شوي",
        "انتبه، قدامك كاميرا ساهر، هدّ السرعة",
        "انتبه، قدامك مطب",
        "انتبه، قدامك حفرة في الخط",
        "لحظة، نعيد لك المسار",
        "الحمد لله على السلامة، وصلنا لوجهتك",
        "يا هلا والله في سيارتي، بعد ثلاثمية متر خذ يمين، درب السلامة",
        "ابتعدت عن مسار العودة، ارجع لمسارك"
    ) + SaudiHumorEngine.signatureOfflineHumorPhrases

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playMutex = Mutex()
    private val synthMutex = Mutex()

    @OptIn(PublicPreviewAPI::class)
    private val geminiTtsModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_TTS_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Charon"))
            }
        )
    }

    @Volatile private var appContext: Context? = null
    @Volatile private var mediaPlayer: MediaPlayer? = null
    @Volatile private var activeSpeakJob: Job? = null
    @Volatile private var audioFocusReq: Any? = null
    @Volatile private var backgroundPrewarmStarted = false

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _selectedPersonaId = MutableStateFlow(NAMAA_PERSONA_ID)
    val selectedPersonaId: StateFlow<String> = _selectedPersonaId.asStateFlow()

    private val _colloquialSaudi = MutableStateFlow(true)
    val colloquialSaudi: StateFlow<Boolean> = _colloquialSaudi.asStateFlow()

    private val _humorEnabled = MutableStateFlow(true)
    val humorEnabled: StateFlow<Boolean> = _humorEnabled.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _statusNote = MutableStateFlow("🎙️ الصوت السعودي البشري جاهز")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    private val _activeEngineBadge = MutableStateFlow("صوت سعودي بشري")
    val activeEngineBadge: StateFlow<String> = _activeEngineBadge.asStateFlow()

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
            _enabled.value = true
            _colloquialSaudi.value = true
            _selectedPersonaId.value = NAMAA_PERSONA_ID
            _humorEnabled.value = prefs.getBoolean("saudi_humor_on", true)

            // Purge legacy voice selections and old non-Saudi cached clips once
            if (!prefs.getBoolean("saudi_only_cleanup_v2", false)) {
                prefs.edit()
                    .putBoolean("human_ai_voice_on", true)
                    .putBoolean("colloquial_saudi_on", true)
                    .putString("human_ai_voice_id", NAMAA_PERSONA_ID)
                    .remove("voice_name")
                    .putBoolean("saudi_only_cleanup_v2", true)
                    .apply()
                runCatching { File(app.cacheDir, "sayarati_human_voice").deleteRecursively() }
            }

            scope.launch {
                refreshCachedCount()
                val saved = _cachedCount.value
                _statusNote.value = if (saved > 0) {
                    "🎙️ الصوت السعودي البشري جاهز ($saved عبارة محفوظة بدون نت)"
                } else {
                    "🎙️ جاري تجهيز وتحميل الصوت السعودي البشري…"
                }
                scheduleAutoDownloadSaudiPack()
            }
        }
    }

    fun currentPersona(): HumanArabicVoicePersona = saudiVoice

    fun setHumorEnabled(on: Boolean) {
        _humorEnabled.value = on
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("saudi_humor_on", on)?.apply()
    }

    fun previewSaudiVoice() {
        NamaaSaudiVoiceClient.clearCooldown()
        speak(
            text = "يا هلا والله في سيارتي، بعد ثلاثمية متر خذ يمين، درب السلامة",
            urgent = true,
            allowHumorSubstitution = false
        )
    }

    fun previewRandomHumor() {
        val sample = SaudiHumorEngine.nextPreviewPhrase()
        speak(
            text = sample,
            urgent = true,
            allowHumorSubstitution = false
        )
    }

    fun stopPlayback() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        releasePlayer()
        _isSpeaking.value = false
    }

    /**
     * Speaks Saudi colloquial Arabic using ONLY real human Saudi voice audio (never robotic TTS).
     */
    fun speak(
        text: String,
        urgent: Boolean = false,
        allowHumorSubstitution: Boolean = true
    ) {
        val raw = text.trim()
        if (raw.isEmpty()) return
        if (urgent) {
            activeSpeakJob?.cancel()
            releasePlayer()
        }
        val baseSaudi = SaudiColloquialPhraser.toSaudiColloquial(raw)
        val spokenText = if (allowHumorSubstitution && _humorEnabled.value) {
            SaudiHumorEngine.maybeApplyHumor(baseSaudi, enabled = true)
        } else {
            baseSaudi
        }
        if (spokenText.isBlank()) return

        activeSpeakJob = scope.launch {
            try {
                val savedFile = savedFileFor(spokenText)
                val audioFile = if (savedFile != null && savedFile.exists() && savedFile.length() > 512L) {
                    _statusNote.value = "🎙️ الصوت السعودي (فوري بدون نت)"
                    savedFile
                } else {
                    _statusNote.value = "🎙️ جاري النطق باللهجة السعودية…"
                    val generated = synthesizeSaudiHuman(
                        spokenText = spokenText,
                        targetFile = savedFile,
                        urgent = urgent,
                        bypassNamaaCooldown = false
                    )
                    if (generated != null) {
                        generated
                    } else {
                        val reason = buildDiagnosticReason()
                        _statusNote.value = "⚠️ تعذّر تحميل الصوت السعودي ($reason) — تأكد من الإنترنت"
                        if (urgent) playCleanNavigationChime()
                        return@launch
                    }
                }
                playAudioFile(audioFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HUMAN_VOICE_TAG, "Saudi voice playback error: ${e.message}")
                _statusNote.value = "⚠️ تعذّر تشغيل الصوت مؤقتاً"
                if (urgent) playCleanNavigationChime()
            }
        }
    }

    /**
     * Automatically downloads all missing essential Saudi colloquial clips in the background
     * into permanent `filesDir/sayarati_saudi_voice/` so driving works 100% offline.
     */
    private fun scheduleAutoDownloadSaudiPack() {
        if (backgroundPrewarmStarted) return
        backgroundPrewarmStarted = true
        scope.launch {
            delay(3_000L)
            if (_prewarmProgress.value != null) return@launch
            val missing = commonNavPhrases.filter { phrase ->
                val clean = SaudiColloquialPhraser.toSaudiColloquial(phrase)
                val f = savedFileFor(clean)
                f != null && (!f.exists() || f.length() <= 512L)
            }
            if (missing.isEmpty()) return@launch
            var downloaded = 0
            for (phrase in missing) {
                if (_prewarmProgress.value != null) break
                val clean = SaudiColloquialPhraser.toSaudiColloquial(phrase)
                val f = savedFileFor(clean) ?: continue
                if (f.exists() && f.length() > 512L) continue
                val res = synthesizeSaudiHuman(clean, f, urgent = false, bypassNamaaCooldown = false)
                if (res != null) {
                    downloaded++
                } else {
                    // Offline right now — stop quietly instead of looping
                    break
                }
                delay(350L)
            }
            if (downloaded > 0) {
                refreshCachedCount()
                _statusNote.value = "✅ تم تحميل ${_cachedCount.value} عبارة باللهجة السعودية (تعمل بدون نت)"
            }
        }
    }

    /**
     * Downloads all 24 essential Saudi colloquial navigation, hazard, and humor clips
     * into permanent on-device storage (`filesDir/sayarati_saudi_voice/`).
     */
    fun prewarmCommonNavPhrases(forceRedownload: Boolean = false) {
        if (_prewarmProgress.value != null) return
        NamaaSaudiVoiceClient.clearCooldown()
        scope.launch {
            val total = commonNavPhrases.size
            _prewarmProgress.value = 0 to total
            var done = 0
            var succeeded = 0
            try {
                if (forceRedownload) {
                    storageDir()?.listFiles()?.forEach { runCatching { it.delete() } }
                    refreshCachedCount()
                }
                for (phrase in commonNavPhrases) {
                    val textToSynth = SaudiColloquialPhraser.toSaudiColloquial(phrase)
                    val f = savedFileFor(textToSynth)
                    if (!forceRedownload && f != null && f.exists() && f.length() > 512L) {
                        succeeded++
                    } else if (f != null) {
                        val res = synthesizeSaudiHuman(
                            spokenText = textToSynth,
                            targetFile = f,
                            urgent = false,
                            bypassNamaaCooldown = false
                        )
                        if (res != null) succeeded++
                    }
                    done++
                    _prewarmProgress.value = done to total
                }
                refreshCachedCount()
                _statusNote.value = if (succeeded > 0) {
                    "✅ تم تحميل $succeeded من $total عبارة باللهجة السعودية (تعمل بدون نت)"
                } else {
                    "⚠️ تعذّر التحميل (${buildDiagnosticReason()}) — تأكد من الاتصال بالإنترنت"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(HUMAN_VOICE_TAG, "Saudi pack download failed", e)
                _statusNote.value = "⚠️ تعذّر تحميل حزمة الصوت السعودي — تأكد من الإنترنت"
            } finally {
                _prewarmProgress.value = null
                refreshCachedCount()
            }
        }
    }

    private suspend fun synthesizeSaudiHuman(
        spokenText: String,
        targetFile: File?,
        urgent: Boolean,
        bypassNamaaCooldown: Boolean
    ): File? = synthMutex.withLock {
        val ctx = appContext ?: return@withLock null
        val dest = targetFile ?: File(ctx.cacheDir, "sayarati_saudi_tmp_${System.currentTimeMillis()}.audio")

        // Double-check cache inside lock in case background download just saved it
        if (targetFile != null && targetFile.exists() && targetFile.length() > 512L) {
            return@withLock targetFile
        }

        // 1. Primary: NAMAA Saudi Voice (free open-source Saudi colloquial model on HF)
        val namaaFile = NamaaSaudiVoiceClient.synthesizeToFile(
            saudiText = spokenText,
            targetFile = dest,
            timeoutMs = if (urgent) NAMAA_URGENT_TIMEOUT_MS else NAMAA_LIVE_TIMEOUT_MS,
            bypassCooldown = bypassNamaaCooldown
        )
        if (namaaFile != null && namaaFile.exists() && namaaFile.length() > 512L) {
            trimSavedIfNeeded()
            refreshCachedCount()
            _activeEngineBadge.value = "نماء السعودي (عامي)"
            _statusNote.value = "🎙️ نماء السعودي • لهجة سعودية عامية"
            return@withLock namaaFile
        }

        // 2. Ultra-Fast Free Saudi Neural Human Voice (ar-SA-HamedNeural — ~350ms, zero keys, zero App Check)
        val edgeFile = EdgeSaudiNeuralTtsClient.synthesizeToFile(
            saudiText = spokenText,
            targetFile = dest,
            timeoutMs = if (urgent) EDGE_URGENT_TIMEOUT_MS else EDGE_LIVE_TIMEOUT_MS
        )
        if (edgeFile != null && edgeFile.exists() && edgeFile.length() > 512L) {
            trimSavedIfNeeded()
            refreshCachedCount()
            _activeEngineBadge.value = "صوت سعودي بشري فائق الوضوح"
            _statusNote.value = "🎙️ الصوت السعودي البشري جاهز"
            return@withLock edgeFile
        }

        // 3. Cloud AI Failover: Firebase AI Logic Gemini TTS in Saudi Najdi colloquial Arabic
        val geminiFile = synthesizeViaGeminiSaudi(
            arabicText = spokenText,
            targetFile = dest,
            timeoutMs = if (urgent) GEMINI_URGENT_TIMEOUT_MS else GEMINI_LIVE_TIMEOUT_MS
        )
        if (geminiFile != null && geminiFile.exists() && geminiFile.length() > 512L) {
            _activeEngineBadge.value = "صوت سعودي ذكي (سحابي)"
            _statusNote.value = "🎙️ الصوت السعودي البشري جاهز"
            return@withLock geminiFile
        }

        null
    }

    private suspend fun synthesizeViaGeminiSaudi(
        arabicText: String,
        targetFile: File?,
        timeoutMs: Long
    ): File? = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext null
        val prompt = "${saudiVoice.saudiStylePrompt}\n$arabicText"
        try {
            val response = withTimeout(timeoutMs) {
                geminiTtsModel.generateContent(prompt)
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

            val outFile = targetFile ?: File(ctx.cacheDir, "sayarati_saudi_tmp_${System.currentTimeMillis()}.wav")
            outFile.parentFile?.mkdirs()
            val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
            FileOutputStream(tmp).use { it.write(playableBytes) }
            if (outFile.exists()) outFile.delete()
            tmp.renameTo(outFile)
            trimSavedIfNeeded()
            refreshCachedCount()
            outFile
        } catch (e: TimeoutCancellationException) {
            Log.w(HUMAN_VOICE_TAG, "Gemini Saudi TTS timed out after ${timeoutMs}ms")
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(HUMAN_VOICE_TAG, "Gemini Saudi TTS error: ${e.message}", e)
            null
        }
    }

    private fun buildDiagnosticReason(): String {
        val parts = listOfNotNull(
            NamaaSaudiVoiceClient.lastError?.take(28),
            EdgeSaudiNeuralTtsClient.lastError?.take(28)
        )
        return if (parts.isEmpty()) "لا يوجد اتصال" else parts.joinToString(" • ")
    }

    private fun playCleanNavigationChime() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 160)
            scope.launch {
                delay(240L)
                runCatching { tg.release() }
            }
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
                mp.setOnCompletionListener { done.complete(Unit) }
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

    /** Permanent storage inside `filesDir` so Android car head units never clear downloaded voice clips. */
    private fun storageDir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, "sayarati_saudi_voice").apply { mkdirs() }
    }

    private fun savedFileFor(text: String): File? {
        val dir = storageDir() ?: return null
        val key = sha256("saudi_v2|${text.trim().replace(Regex("\\s+"), " ")}")
        return File(dir, "$key.audio")
    }

    private fun refreshCachedCount() {
        val count = storageDir()?.listFiles()?.count { it.isFile && it.name.endsWith(".audio") && it.length() > 512L } ?: 0
        _cachedCount.value = count
    }

    private fun trimSavedIfNeeded() {
        val dir = storageDir() ?: return
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".audio") } ?: return
        if (files.size <= MAX_SAVED_CLIPS) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_SAVED_CLIPS)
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
        writeIntLE(16)
        writeShortLE(1)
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
