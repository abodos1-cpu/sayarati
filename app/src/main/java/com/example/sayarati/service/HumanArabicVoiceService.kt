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
private const val GEMINI_TTS_PRIMARY = "gemini-3.1-flash-tts-preview"
private const val GEMINI_TTS_FALLBACK = "gemini-3.8-flash-tts"
private const val MAX_SAVED_CLIPS = 160
private const val GEMINI_COOLDOWN_MS = 3L * 60_000L
private const val GEMINI_LIVE_TIMEOUT_MS = 14_000L
private const val GEMINI_URGENT_TIMEOUT_MS = 9_000L
private const val NAMAA_LIVE_TIMEOUT_MS = 16_000L
private const val NAMAA_URGENT_TIMEOUT_MS = 10_000L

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

enum class SaudiVoiceSource(
    val id: String,
    val title: String,
    val subtitle: String
) {
    AUTO(
        id = "auto",
        title = "تلقائي ذكي (الأسرع والأضمن)",
        subtitle = "يعطي الأولوية لصوتك المسجّل ثم ElevenLabs/لهجتي ثم السحابة"
    ),
    ELEVEN_LABS(
        id = "elevenlabs",
        title = "ElevenLabs • صوت بشري فائق الواقعية",
        subtitle = "باقة مجانية 10,000 حرف شهرياً + حفظ دائم بدون نت"
    ),
    LAHAJATI(
        id = "lahajati",
        title = "لهجتي (Lahajati) • سعودي نجدي أصيل",
        subtitle = "منصة عربية متخصصة باللهجة السعودية العامية"
    ),
    GEMINI_SAUDI(
        id = "gemini",
        title = "صوت سعودي نجدي ذكي",
        subtitle = "نطق بشري بلهجة سعودية نجدية عبر سحابة الذكاء الاصطناعي"
    ),
    POLLY_GULF(
        id = "polly",
        title = "زيد الخليجي البشري (مجاني فوري)",
        subtitle = "صوت رجل خليجي/عربي فوري بدون مفاتيح وبدون قيود"
    ),
    NAMAA_SAUDI(
        id = "namaa",
        title = "نماء السعودي (مفتوح المصدر)",
        subtitle = "لهجة سعودية عامية مع تحويل تلقائي عند انشغال خادم نماء"
    );

    companion object {
        fun fromId(id: String?): SaudiVoiceSource =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class HumanArabicVoicePersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val saudiStylePrompt: String
)

/**
 * Pure human Saudi/Gulf Arabic voice engine — ZERO robotic Android TextToSpeech fallback.
 *
 * Audio resolution pipeline:
 * 1. Permanent on-device storage (`filesDir/sayarati_saudi_voice/`) -> instant 0ms offline playback.
 * 2. Firebase AI Logic Gemini TTS (`gemini-3.1-flash-tts-preview` -> `gemini-3.8-flash-tts`) in Saudi Najdi dialect.
 * 3. StreamElements Amazon Polly Gulf Arabic Neural (`Zayd` Gulf male -> `Zeina` -> `Hala`) plain HTTPS MP3.
 * 4. SoundOfText REST API (`api.soundoftext.com/sounds`, Arabic MP3) + direct Google Arabic MP3.
 * 5. NAMAA Saudi Voice (`omarelshehy/NAMAA-Saudi-Voice`) when available (auto-skips if ZeroGPU is busy).
 */
object HumanArabicVoiceService {
    const val NAMAA_PERSONA_ID = "NamaaSaudi"

    val saudiVoice = HumanArabicVoicePersona(
        id = NAMAA_PERSONA_ID,
        title = "الصوت السعودي البشري • لهجة عامية",
        subtitle = "صوت بشري فقط بدون روبوت — يعمل بدون إنترنت بعد التحميل",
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
    private val primaryGeminiTts: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_TTS_PRIMARY,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Charon"))
            }
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private val fallbackGeminiTts: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_TTS_FALLBACK,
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
    @Volatile private var geminiCooldownUntilMs = 0L
    @Volatile private var lastGeminiError: String? = null

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _selectedPersonaId = MutableStateFlow(NAMAA_PERSONA_ID)
    val selectedPersonaId: StateFlow<String> = _selectedPersonaId.asStateFlow()

    private val _colloquialSaudi = MutableStateFlow(true)
    val colloquialSaudi: StateFlow<Boolean> = _colloquialSaudi.asStateFlow()

    private val _selectedSource = MutableStateFlow(SaudiVoiceSource.AUTO)
    val selectedSource: StateFlow<SaudiVoiceSource> = _selectedSource.asStateFlow()

    private val _humorEnabled = MutableStateFlow(true)
    val humorEnabled: StateFlow<Boolean> = _humorEnabled.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _statusNote = MutableStateFlow("🎙️ الصوت السعودي البشري جاهز")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    private val _activeEngineBadge = MutableStateFlow("تلقائي ذكي")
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
            CustomSaudiVoicePack.init(app)
            val prefs = app.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            _enabled.value = true
            _colloquialSaudi.value = true
            _selectedPersonaId.value = NAMAA_PERSONA_ID
            _humorEnabled.value = prefs.getBoolean("saudi_humor_on", true)
            _selectedSource.value = SaudiVoiceSource.fromId(prefs.getString("saudi_voice_source", SaudiVoiceSource.AUTO.id))

            if (!prefs.getBoolean("saudi_only_cleanup_v3", false)) {
                prefs.edit()
                    .putBoolean("human_ai_voice_on", true)
                    .putBoolean("colloquial_saudi_on", true)
                    .putString("human_ai_voice_id", NAMAA_PERSONA_ID)
                    .putString("saudi_voice_source", SaudiVoiceSource.AUTO.id)
                    .remove("voice_name")
                    .putBoolean("saudi_only_cleanup_v3", true)
                    .apply()
                runCatching { File(app.cacheDir, "sayarati_human_voice").deleteRecursively() }
            }

            scope.launch {
                refreshCachedCount()
                val saved = _cachedCount.value
                _statusNote.value = if (saved > 0) {
                    "🎙️ الصوت السعودي البشري جاهز ($saved عبارة محفوظة بدون نت)"
                } else {
                    "🎙️ اضغط تحميل لتجهيز الصوت السعودي للعمل بدون نت"
                }
            }
        }
    }

    /**
     * Must be invoked from `MainActivity.onCreate()` AFTER `configureAppCheck(this, intent)`
     * so Firebase AI Logic has a valid App Check provider before any background download begins.
     */
    fun startAutoDownloadAfterAppCheck() {
        if (backgroundPrewarmStarted) return
        backgroundPrewarmStarted = true
        scope.launch {
            delay(2_500L)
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
                val res = synthesizeSaudiHuman(clean, f, urgent = false, bypassCooldowns = false)
                if (res != null) {
                    downloaded++
                } else {
                    break
                }
                delay(250L)
            }
            if (downloaded > 0) {
                refreshCachedCount()
                _statusNote.value = "✅ تم تحميل ${_cachedCount.value} عبارة باللهجة السعودية (تعمل بدون نت)"
            }
        }
    }

    fun currentPersona(): HumanArabicVoicePersona = saudiVoice

    fun setVoiceSource(source: SaudiVoiceSource, preview: Boolean = false) {
        _selectedSource.value = source
        _activeEngineBadge.value = source.title
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putString("saudi_voice_source", source.id)?.apply()
        clearAllCooldowns()
        if (preview) previewSaudiVoice()
    }

    fun setHumorEnabled(on: Boolean) {
        _humorEnabled.value = on
        appContext?.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("saudi_humor_on", on)?.apply()
    }

    fun previewSaudiVoice() {
        clearAllCooldowns()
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

    fun playCustomClip(slot: VoiceCueSlot) {
        val f = CustomSaudiVoicePack.clipFileFor(slot) ?: return
        if (!f.exists() || f.length() <= 512L) return
        activeSpeakJob?.cancel()
        releasePlayer()
        activeSpeakJob = scope.launch {
            _statusNote.value = "🎙️ تشغيل تسجيلك: ${slot.title}"
            playAudioFile(f)
        }
    }

    fun stopPlayback() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        releasePlayer()
        _isSpeaking.value = false
    }

    private fun clearAllCooldowns() {
        geminiCooldownUntilMs = 0L
        NamaaSaudiVoiceClient.clearCooldown()
        FreeArabicHumanVoiceClient.clearCooldowns()
    }

    /**
     * Speaks Saudi colloquial Arabic using ONLY real human voice audio (never robotic TTS).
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
                // Priority #0: User's own recorded or imported Saudi voice clip (0ms, 100% offline, zero robot!)
                val customClip = CustomSaudiVoicePack.findMatchingClip(spokenText)
                if (customClip != null) {
                    _activeEngineBadge.value = "صوتك السعودي المحفوظ"
                    _statusNote.value = "🎙️ صوتك السعودي المحفوظ (فوري بدون نت)"
                    playAudioFile(customClip)
                    return@launch
                }

                val savedFile = savedFileFor(spokenText)
                val audioFile = if (savedFile != null && savedFile.exists() && savedFile.length() > 512L) {
                    _statusNote.value = "🎙️ الصوت السعودي (فوري بدون نت)"
                    savedFile
                } else {
                    _statusNote.value = "🎙️ جاري تجهيز النطق السعودي…"
                    val generated = synthesizeSaudiHuman(
                        spokenText = spokenText,
                        targetFile = savedFile,
                        urgent = urgent,
                        bypassCooldowns = false
                    )
                    if (generated != null) {
                        generated
                    } else {
                        val reason = buildDiagnosticReason()
                        _statusNote.value = "⚠️ تعذّر النطق ($reason) — تأكد من الإنترنت"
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
     * Downloads all 24 essential Saudi colloquial navigation, hazard, and humor clips
     * into permanent on-device storage (`filesDir/sayarati_saudi_voice/`).
     */
    fun prewarmCommonNavPhrases(forceRedownload: Boolean = false) {
        if (_prewarmProgress.value != null) return
        clearAllCooldowns()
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
                            bypassCooldowns = false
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
                    "⚠️ تعذّر التحميل (${buildDiagnosticReason()})"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(HUMAN_VOICE_TAG, "Saudi pack download failed", e)
                _statusNote.value = "⚠️ تعذّر تحميل حزمة الصوت — تأكد من الإنترنت"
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
        bypassCooldowns: Boolean
    ): File? = synthMutex.withLock {
        val ctx = appContext ?: return@withLock null
        val dest = targetFile ?: File(ctx.cacheDir, "sayarati_saudi_tmp_${System.currentTimeMillis()}.audio")

        if (targetFile != null && targetFile.exists() && targetFile.length() > 512L) {
            return@withLock targetFile
        }

        val order = when (_selectedSource.value) {
            SaudiVoiceSource.AUTO -> buildList {
                if (PremiumSaudiVoiceClients.hasElevenLabsKey()) add("elevenlabs")
                if (PremiumSaudiVoiceClients.hasLahajatiKey()) add("lahajati")
                addAll(listOf("gemini", "polly", "soundoftext", "google_mp3", "namaa"))
            }
            SaudiVoiceSource.ELEVEN_LABS -> listOf("elevenlabs", "lahajati", "gemini", "polly", "soundoftext")
            SaudiVoiceSource.LAHAJATI -> listOf("lahajati", "elevenlabs", "gemini", "polly", "soundoftext")
            SaudiVoiceSource.GEMINI_SAUDI -> listOf("gemini", "elevenlabs", "lahajati", "polly", "soundoftext", "google_mp3")
            SaudiVoiceSource.POLLY_GULF -> listOf("polly", "soundoftext", "google_mp3", "gemini")
            SaudiVoiceSource.NAMAA_SAUDI -> listOf("namaa", "elevenlabs", "lahajati", "gemini", "polly", "soundoftext", "google_mp3")
        }

        for (provider in order) {
            val file: File? = when (provider) {
                "elevenlabs" -> {
                    val f = PremiumSaudiVoiceClients.synthesizeViaElevenLabs(
                        saudiText = spokenText,
                        targetFile = dest
                    )
                    if (f != null) {
                        _activeEngineBadge.value = "ElevenLabs بشري"
                        _statusNote.value = "🎙️ صوت ElevenLabs البشري جاهز"
                    }
                    f
                }
                "lahajati" -> {
                    val f = PremiumSaudiVoiceClients.synthesizeViaLahajati(
                        saudiText = spokenText,
                        targetFile = dest
                    )
                    if (f != null) {
                        _activeEngineBadge.value = "لهجتي • سعودي أصيل"
                        _statusNote.value = "🎙️ صوت لهجتي السعودي جاهز"
                    }
                    f
                }
                "gemini" -> {
                    val f = synthesizeViaGeminiSaudi(
                        arabicText = spokenText,
                        targetFile = dest,
                        timeoutMs = if (urgent) GEMINI_URGENT_TIMEOUT_MS else GEMINI_LIVE_TIMEOUT_MS,
                        bypassCooldown = bypassCooldowns
                    )
                    if (f != null) {
                        _activeEngineBadge.value = "صوت سعودي نجدي ذكي"
                        _statusNote.value = "🎙️ الصوت السعودي النجدي جاهز"
                    }
                    f
                }
                "polly" -> {
                    val pair = FreeArabicHumanVoiceClient.synthesizeViaStreamElementsPolly(
                        arabicText = spokenText,
                        targetFile = dest,
                        bypassCooldown = bypassCooldowns
                    )
                    if (pair != null) {
                        _activeEngineBadge.value = "${pair.second} (بشري)"
                        _statusNote.value = "🎙️ ${pair.second} جاهز"
                    }
                    pair?.first
                }
                "soundoftext" -> {
                    val f = FreeArabicHumanVoiceClient.synthesizeViaSoundOfText(
                        arabicText = spokenText,
                        targetFile = dest,
                        bypassCooldown = bypassCooldowns
                    )
                    if (f != null) {
                        _activeEngineBadge.value = "صوت عربي سحابي (MP3)"
                        _statusNote.value = "🎙️ الصوت العربي البشري جاهز"
                    }
                    f
                }
                "google_mp3" -> {
                    val f = FreeArabicHumanVoiceClient.synthesizeViaGoogleTranslateMp3(
                        arabicText = spokenText,
                        targetFile = dest,
                        bypassCooldown = bypassCooldowns
                    )
                    if (f != null) {
                        _activeEngineBadge.value = "صوت عربي فوري (MP3)"
                        _statusNote.value = "🎙️ الصوت العربي جاهز"
                    }
                    f
                }
                "namaa" -> {
                    val f = NamaaSaudiVoiceClient.synthesizeToFile(
                        saudiText = spokenText,
                        targetFile = dest,
                        timeoutMs = if (urgent) NAMAA_URGENT_TIMEOUT_MS else NAMAA_LIVE_TIMEOUT_MS,
                        bypassCooldown = bypassCooldowns
                    )
                    if (f != null) {
                        _activeEngineBadge.value = "نماء السعودي (عامي)"
                        _statusNote.value = "🎙️ نماء السعودي • لهجة سعودية عامية"
                    }
                    f
                }
                else -> null
            }

            if (file != null && file.exists() && file.length() > 256L) {
                trimSavedIfNeeded()
                refreshCachedCount()
                return@withLock file
            }
        }
        null
    }

    private suspend fun synthesizeViaGeminiSaudi(
        arabicText: String,
        targetFile: File?,
        timeoutMs: Long,
        bypassCooldown: Boolean
    ): File? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!bypassCooldown && now < geminiCooldownUntilMs) return@withContext null
        val ctx = appContext ?: return@withContext null
        val prompt = "${saudiVoice.saudiStylePrompt}\n$arabicText"

        val models = listOf(primaryGeminiTts, fallbackGeminiTts)
        for (model in models) {
            try {
                val response = withTimeout(timeoutMs) {
                    model.generateContent(prompt)
                }
                val inlinePart = response.candidates
                    .asSequence()
                    .flatMap { it.content.parts.asSequence() }
                    .filterIsInstance<InlineDataPart>()
                    .firstOrNull { it.inlineData.isNotEmpty() }
                    ?: continue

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
                lastGeminiError = null
                geminiCooldownUntilMs = 0L
                return@withContext outFile
            } catch (e: TimeoutCancellationException) {
                lastGeminiError = "Gemini timeout"
                Log.w(HUMAN_VOICE_TAG, "Gemini Saudi TTS timed out after ${timeoutMs}ms")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                lastGeminiError = when {
                    "403" in msg || "app check" in msg.lowercase() -> "Gemini 403 AppCheck"
                    "404" in msg -> "Gemini 404"
                    "429" in msg || "quota" in msg.lowercase() -> "Gemini quota"
                    else -> "Gemini: ${msg.take(26)}"
                }
                Log.e(HUMAN_VOICE_TAG, "Gemini Saudi TTS error: $msg", e)
                // If App Check rejected the request, don't retry second model on same call
                if ("403" in msg || "app check" in msg.lowercase()) break
            }
        }
        geminiCooldownUntilMs = System.currentTimeMillis() + GEMINI_COOLDOWN_MS
        null
    }

    private fun buildDiagnosticReason(): String {
        val parts = listOfNotNull(
            PremiumSaudiVoiceClients.lastElevenLabsError?.take(22),
            PremiumSaudiVoiceClients.lastLahajatiError?.take(22),
            lastGeminiError?.take(22),
            FreeArabicHumanVoiceClient.lastPollyError?.take(18),
            FreeArabicHumanVoiceClient.lastSoundOfTextError?.take(20),
            FreeArabicHumanVoiceClient.lastGoogleMp3Error?.take(18),
            NamaaSaudiVoiceClient.lastError?.take(20)
        ).distinct().take(3)
        return if (parts.isEmpty()) "لا يوجد إنترنت" else parts.joinToString(" • ")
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

    private fun storageDir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, "sayarati_saudi_voice").apply { mkdirs() }
    }

    private fun savedFileFor(text: String): File? {
        val dir = storageDir() ?: return null
        val key = sha256("saudi_v3|${_selectedSource.value.id}|${text.trim().replace(Regex("\\s+"), " ")}")
        return File(dir, "$key.audio")
    }

    private fun refreshCachedCount() {
        val count = storageDir()?.listFiles()?.count { it.isFile && it.name.endsWith(".audio") && it.length() > 256L } ?: 0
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
