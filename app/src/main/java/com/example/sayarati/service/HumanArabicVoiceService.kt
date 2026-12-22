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
import java.util.concurrent.ConcurrentHashMap

private const val HUMAN_VOICE_TAG = "HumanArabicVoice"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"
private const val MAX_CACHE_FILES = 120
private const val NAMAA_LIVE_TIMEOUT_MS = 16_000L
private const val NAMAA_URGENT_TIMEOUT_MS = 10_000L
private const val GEMINI_LIVE_TIMEOUT_MS = 11_000L
private const val GEMINI_URGENT_TIMEOUT_MS = 6_500L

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
    val stylePrompt: String,
    val saudiStylePrompt: String = stylePrompt,
    val isNamaaSaudi: Boolean = false
)

/**
 * Natural human Saudi Arabic voice engine with:
 * 1. Primary: Free open-source **NAMAA Saudi Voice** (`omarelshehy/NAMAA-Saudi-Voice`) for
 *    authentic colloquial Saudi speech, zero API keys, and permanent offline caching.
 * 2. Smart Cloud Failover: Firebase AI Logic (`gemini-3.1-flash-tts-preview`) prompted in
 *    colloquial Saudi Najdi Arabic whenever the free HF Space is temporarily waking/busy.
 * 3. Persistent on-device audio cache + 1-tap offline pack download for desert & highway driving.
 * 4. Smooth car stereo ducking via Navigation Guidance AudioAttributes.
 */
object HumanArabicVoiceService {
    const val NAMAA_PERSONA_ID = "NamaaSaudi"

    val personas: List<HumanArabicVoicePersona> = listOf(
        HumanArabicVoicePersona(
            id = NAMAA_PERSONA_ID,
            title = "نماء السعودي • لهجة عامية مجانية",
            subtitle = "صوت بشري سعودي عامي مفتوح المصدر (مجاني بدون مفاتيح)",
            stylePrompt = "انطق العبارة التالية بلهجة سعودية عامية نجدية طبيعية جداً بصوت رجل سعودي حقيقي، بدون أي إضافات:",
            saudiStylePrompt = "انطق العبارة التالية بلهجة سعودية عامية نجدية طبيعية جداً بصوت رجل سعودي حقيقي، بدون أي إضافات:",
            isNamaaSaudi = true
        ),
        HumanArabicVoicePersona(
            id = "Charon",
            title = "سلطان • صوت بشري رخيم",
            subtitle = "نبرة سعودية رخيمة وهادئة للملاحة والقيادة",
            stylePrompt = "انطق العبارة التالية بصوت بشري عربي فصيح رخيم وواضح وهادئ كملاح سيارات محترف، بدون أي إضافات أو شرح:",
            saudiStylePrompt = "انطق العبارة التالية بلهجة سعودية نجدية عامية طبيعية ورخيمة بصوت رجل سعودي كمساعد قيادة، بدون أي إضافات:"
        ),
        HumanArabicVoicePersona(
            id = "Orus",
            title = "فهد • صوت بشري حازم",
            subtitle = "نبرة قوية وسريعة الوضوح للطرق السريعة والتنبيهات",
            stylePrompt = "انطق العبارة التالية بصوت بشري عربي واضح وحازم ومباشر لتوجيه السائق، بدون أي إضافات:",
            saudiStylePrompt = "انطق العبارة التالية بلهجة سعودية عامية واضحة وحازمة ومباشرة لتنبيه السائق، بدون أي إضافات:"
        ),
        HumanArabicVoicePersona(
            id = "Puck",
            title = "سلمان • صوت بشري دافئ",
            subtitle = "نبرة طبيعية مريحة للرحلات الطويلة والكشتات",
            stylePrompt = "انطق العبارة التالية بصوت بشري عربي طبيعي ودافئ وواضح النطق، بدون أي إضافات:",
            saudiStylePrompt = "انطق العبارة التالية بلهجة سعودية عامية دافئة وطبيعية للرحلات والكشتات، بدون أي إضافات:"
        ),
        HumanArabicVoicePersona(
            id = "Kore",
            title = "نورة • صوت نسائي عربي واضح",
            subtitle = "نطق نقي ومريح للسمع بالعامية السعودية أو الفصحى",
            stylePrompt = "انطق العبارة التالية بصوت نسائي بشري عربي فصيح وواضح جداً كملاحة سيارات، بدون أي إضافات:",
            saudiStylePrompt = "انطق العبارة التالية بصوت نسائي سعودي طبيعي وبلهجة سعودية عامية واضحة ومريحة، بدون أي إضافات:"
        )
    )

    val commonNavPhrases = listOf(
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

    private val backgroundEssentialPhrases = listOf(
        "توكلنا على الله، بدأت الملاحة، درب السلامة",
        "خذ يمين الحين",
        "خذ يسار الحين",
        "كمّل سيده",
        "انتبه، قدامك كاميرا ساهر، هدّ السرعة",
        "انتبه، قدامك مطب",
        "الحمد لله على السلامة، وصلنا لوجهتك"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playMutex = Mutex()
    private val modelsByVoice = ConcurrentHashMap<String, GenerativeModel>()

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

    private val _statusNote = MutableStateFlow("🎙️ نماء السعودي (عامي مجاني) جاهز")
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
            _colloquialSaudi.value = prefs.getBoolean("colloquial_saudi_on", true)
            _humorEnabled.value = prefs.getBoolean("saudi_humor_on", true)

            // One-time upgrade so existing users immediately switch to NAMAA Saudi Voice
            val migrated = prefs.getBoolean("namaa_default_migrated_v1", false)
            if (!migrated) {
                prefs.edit()
                    .putString("human_ai_voice_id", NAMAA_PERSONA_ID)
                    .putBoolean("colloquial_saudi_on", true)
                    .putBoolean("saudi_humor_on", true)
                    .putBoolean("namaa_default_migrated_v1", true)
                    .apply()
            }

            val savedId = prefs.getString("human_ai_voice_id", NAMAA_PERSONA_ID) ?: NAMAA_PERSONA_ID
            _selectedPersonaId.value = if (personas.any { it.id == savedId }) savedId else NAMAA_PERSONA_ID
            _statusNote.value = "🎙️ ${currentPersona().title} جاهز"
            scope.launch {
                refreshCachedCount()
                scheduleGentleBackgroundPrewarm()
            }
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

    fun setColloquialSaudi(on: Boolean) {
        _colloquialSaudi.value = on
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("colloquial_saudi_on", on)?.apply()
    }

    fun setHumorEnabled(on: Boolean) {
        _humorEnabled.value = on
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("saudi_humor_on", on)?.apply()
    }

    fun previewRandomHumor() {
        val sample = SaudiHumorEngine.nextPreviewPhrase()
        speak(
            text = sample,
            urgent = true,
            allowHumorSubstitution = false,
            fallbackToDevice = { VoiceEngine.speakDeviceFallback(it, urgent = true) }
        )
    }

    fun selectPersona(personaId: String, preview: Boolean = true) {
        val valid = personas.firstOrNull { it.id == personaId } ?: return
        _selectedPersonaId.value = valid.id
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putString("human_ai_voice_id", valid.id)?.apply()
        _statusNote.value = "🎙️ ${valid.title}"
        if (preview) {
            val sample = if (_colloquialSaudi.value || valid.isNamaaSaudi) {
                "يا هلا والله في سيارتي، بعد ثلاثمية متر خذ يمين، درب السلامة"
            } else {
                "أهلاً بك في سيارتي، بعد ثلاثمئة متر انعطف يميناً، رافقتك السلامة"
            }
            speak(
                text = sample,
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
     * Speaks Arabic text with NAMAA Saudi Voice (or the selected human persona).
     * 1) Instant offline playback from disk cache when already saved.
     * 2) For NAMAA Saudi: live synthesis via `omarelshehy/NAMAA-Saudi-Voice` (free & open-source),
     *    with automatic Saudi-colloquial Gemini TTS failover if the HF Space is busy/waking.
     * 3) Device TTS fallback only when completely offline for an uncached phrase.
     */
    fun speak(
        text: String,
        urgent: Boolean = false,
        allowHumorSubstitution: Boolean = true,
        fallbackToDevice: (String) -> Unit
    ) {
        val raw = text.trim()
        if (raw.isEmpty()) return
        if (urgent) {
            activeSpeakJob?.cancel()
            releasePlayer()
        }
        val persona = currentPersona()
        val useSaudi = _colloquialSaudi.value || persona.isNamaaSaudi
        val baseSaudi = if (useSaudi) SaudiColloquialPhraser.toSaudiColloquial(raw) else raw
        val spokenText = if (useSaudi && allowHumorSubstitution && _humorEnabled.value) {
            SaudiHumorEngine.maybeApplyHumor(baseSaudi, enabled = true)
        } else {
            baseSaudi
        }
        if (spokenText.isBlank()) return

        activeSpeakJob = scope.launch {
            try {
                val cachedFile = cacheFileFor(persona.id, spokenText)
                val audioFile = if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 256L) {
                    _statusNote.value = "🎙️ ${persona.title} (فوري بدون نت)"
                    cachedFile
                } else {
                    _statusNote.value = if (persona.isNamaaSaudi) {
                        "🎙️ جاري النطق بصوت نماء السعودي…"
                    } else {
                        "🎙️ جاري نطق الصوت البشري…"
                    }
                    val generated = synthesizeBestAvailable(persona, spokenText, cachedFile, urgent)
                    if (generated != null) {
                        generated
                    } else {
                        _statusNote.value = "بدون إنترنت — تم استخدام الصوت المحلي"
                        fallbackToDevice(spokenText)
                        return@launch
                    }
                }
                playAudioFile(audioFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HUMAN_VOICE_TAG, "Human Saudi voice playback fallback: ${e.message}")
                _statusNote.value = "تعذّر الصوت البشري مؤقتاً — تم استخدام الصوت المحلي"
                fallbackToDevice(spokenText)
            }
        }
    }

    /**
     * Silently pre-downloads the 7 most critical Saudi colloquial navigation & hazard clips
     * in the background on startup so they play instantaneously & offline during driving.
     */
    private fun scheduleGentleBackgroundPrewarm() {
        if (backgroundPrewarmStarted || !_enabled.value) return
        val persona = currentPersona()
        if (!persona.isNamaaSaudi) return
        backgroundPrewarmStarted = true
        scope.launch {
            delay(5_000L)
            for (phrase in backgroundEssentialPhrases) {
                if (!_enabled.value || _prewarmProgress.value != null) break
                val f = cacheFileFor(persona.id, phrase) ?: continue
                if (f.exists() && f.length() > 256L) continue
                val ok = NamaaSaudiVoiceClient.synthesizeToFile(
                    saudiText = phrase,
                    targetFile = f,
                    timeoutMs = 20_000L
                )
                if (ok == null) break // Space sleeping or offline — stop quietly and try later
                trimCacheIfNeeded()
                refreshCachedCount()
                delay(1_200L)
            }
        }
    }

    /**
     * Pre-generates and caches 18 essential Saudi colloquial navigation & hazard phrases
     * so deep-desert & highway driving plays human Saudi speech instantaneously with zero internet.
     */
    fun prewarmCommonNavPhrases() {
        if (_prewarmProgress.value != null) return
        val persona = currentPersona()
        scope.launch {
            val total = commonNavPhrases.size
            _prewarmProgress.value = 0 to total
            var done = 0
            var succeeded = 0
            try {
                for (phrase in commonNavPhrases) {
                    val textToSynth = if (_colloquialSaudi.value || persona.isNamaaSaudi) {
                        SaudiColloquialPhraser.toSaudiColloquial(phrase)
                    } else {
                        phrase
                    }
                    val f = cacheFileFor(persona.id, textToSynth)
                    if (f != null && f.exists() && f.length() > 256L) {
                        succeeded++
                    } else if (f != null) {
                        val res = synthesizeBestAvailable(persona, textToSynth, f, urgent = false)
                        if (res != null) succeeded++
                    }
                    done++
                    _prewarmProgress.value = done to total
                }
                _statusNote.value = if (succeeded > 0) {
                    "✅ تم تجهيز $succeeded عبارة بصوت ${persona.title} للعمل بدون نت"
                } else {
                    "تعذّر التحميل حالياً — تأكد من الاتصال بالإنترنت وحاول مرة ثانية"
                }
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

    private suspend fun synthesizeBestAvailable(
        persona: HumanArabicVoicePersona,
        spokenText: String,
        targetFile: File?,
        urgent: Boolean
    ): File? {
        val ctx = appContext ?: return null
        val dest = targetFile ?: File(ctx.cacheDir, "sayarati_voice_tmp_${System.currentTimeMillis()}.wav")

        if (persona.isNamaaSaudi) {
            val namaaTimeout = if (urgent) NAMAA_URGENT_TIMEOUT_MS else NAMAA_LIVE_TIMEOUT_MS
            val namaaFile = NamaaSaudiVoiceClient.synthesizeToFile(
                saudiText = spokenText,
                targetFile = dest,
                timeoutMs = namaaTimeout
            )
            if (namaaFile != null && namaaFile.exists() && namaaFile.length() > 256L) {
                trimCacheIfNeeded()
                refreshCachedCount()
                _statusNote.value = "🎙️ نماء السعودي (عامي)"
                return namaaFile
            }
            // Seamless human Saudi colloquial failover (never drops straight to robotic Android TTS!)
            val backupPersona = personas.firstOrNull { !it.isNamaaSaudi } ?: persona
            val geminiFile = synthesizeViaGemini(
                persona = backupPersona,
                arabicText = spokenText,
                targetFile = dest,
                timeoutMs = if (urgent) GEMINI_URGENT_TIMEOUT_MS else GEMINI_LIVE_TIMEOUT_MS,
                forceSaudiDialect = true
            )
            if (geminiFile != null) {
                _statusNote.value = "🎙️ صوت سعودي بشري (احتياطي ذكي)"
                return geminiFile
            }
            return null
        }

        val geminiFile = synthesizeViaGemini(
            persona = persona,
            arabicText = spokenText,
            targetFile = dest,
            timeoutMs = if (urgent) GEMINI_URGENT_TIMEOUT_MS else GEMINI_LIVE_TIMEOUT_MS,
            forceSaudiDialect = _colloquialSaudi.value
        )
        if (geminiFile != null) {
            _statusNote.value = "🎙️ ${persona.title}"
            return geminiFile
        }
        return null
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

    private suspend fun synthesizeViaGemini(
        persona: HumanArabicVoicePersona,
        arabicText: String,
        targetFile: File?,
        timeoutMs: Long,
        forceSaudiDialect: Boolean
    ): File? = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext null
        val style = if (forceSaudiDialect) persona.saudiStylePrompt else persona.stylePrompt
        val voiceId = if (persona.isNamaaSaudi) "Charon" else persona.id
        val prompt = "$style\n$arabicText"
        try {
            val response = withTimeout(timeoutMs) {
                getOrCreateTtsModel(voiceId).generateContent(prompt)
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
