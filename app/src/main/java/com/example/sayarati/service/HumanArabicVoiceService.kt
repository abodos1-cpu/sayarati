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
private const val GEMINI_COOLDOWN_MS = 2L * 60_000L
private const val GEMINI_LIVE_TIMEOUT_MS = 18_000L
private const val GEMINI_URGENT_TIMEOUT_MS = 12_000L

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
    BUNDLED_OFFLINE(
        id = "bundled_offline",
        title = "الحزمة الصوتية المدمجة (144 مقطع بشري • بدون نت)",
        subtitle = "صوت بشري حقيقي مدمج داخل التطبيق — يعمل فوراً بدون إنترنت ولا مفاتيح"
    ),
    AUTO(
        id = "auto",
        title = "تلقائي بشري فقط (حزمتك + المدمج + السحابي)",
        subtitle = "يستخدم حزمتك ثم لهجتي/ElevenLabs ثم المدمج البشري بدون أي صوت آلي"
    ),
    CUSTOM_PACK_ONLY(
        id = "custom_only",
        title = "حزمتك المخصّصة فقط (بدون نت 100% — مثل Waze)",
        subtitle = "يشغّل فقط مقاطعك المسجّلة أو المستوردة من ZIP بدون اتصال بأي خادم"
    ),
    GEMINI_SAUDI(
        id = "gemini",
        title = "صوت Gemini السعودي النجدي (سحابي)",
        subtitle = "توليد بشري بلهجة سعودية عامية مع بديل بشري مدمج عند انقطاع النت"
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
    );

    companion object {
        fun fromId(id: String?): SaudiVoiceSource =
            entries.firstOrNull { it.id == id } ?: BUNDLED_OFFLINE
    }
}

data class HumanArabicVoicePersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val saudiStylePrompt: String
)

/**
 * Pure human Saudi Arabic voice engine — ZERO robotic voices anywhere in the app.
 *
 * Audio resolution pipeline:
 * 1. User's Waze-style offline Voice Pack (`CustomSaudiVoicePack` — recorded / MP3 / ZIP / URL) -> 0ms offline.
 * 2. Permanent on-device human audio storage (`filesDir/sayarati_saudi_voice_v4/`) -> 0ms offline.
 * 3. ElevenLabs Multilingual v2 / Lahajati Saudi API (if user entered keys).
 * 4. Firebase AI Logic `gemini-3.1-flash-tts-preview` in natural Saudi Najdi dialect.
 *
 * NEVER falls back to Android TextToSpeech, Google Translate TTS, SoundOfText, or Polly.
 * If no human audio is available, surfaces the exact diagnostic message and plays a clean soft chime.
 */
object HumanArabicVoiceService {
    const val NAMAA_PERSONA_ID = "NamaaSaudi"

    val saudiVoice = HumanArabicVoicePersona(
        id = NAMAA_PERSONA_ID,
        title = "الصوت السعودي البشري • بدون أي صوت آلي",
        subtitle = "حزم صوتية حقيقية (مثل Waze) + توليد بشري سعودي فقط",
        saudiStylePrompt = "Speak in an authentic, warm, natural Saudi Najdi colloquial male dialect (لهجة سعودية عامية نجدية طبيعية جداً وبنبرة بشرية دافئة بدون فصحى متكلفة). Say ONLY the exact phrase below:"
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
    @Volatile private var geminiCooldownUntilMs = 0L
    @Volatile private var lastGeminiError: String? = null

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _selectedPersonaId = MutableStateFlow(NAMAA_PERSONA_ID)
    val selectedPersonaId: StateFlow<String> = _selectedPersonaId.asStateFlow()

    private val _colloquialSaudi = MutableStateFlow(true)
    val colloquialSaudi: StateFlow<Boolean> = _colloquialSaudi.asStateFlow()

    private val _selectedSource = MutableStateFlow(SaudiVoiceSource.BUNDLED_OFFLINE)
    val selectedSource: StateFlow<SaudiVoiceSource> = _selectedSource.asStateFlow()

    private val _humorEnabled = MutableStateFlow(true)
    val humorEnabled: StateFlow<Boolean> = _humorEnabled.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _statusNote = MutableStateFlow("🎙️ الحزمة البشرية المدمجة جاهزة (144 مقطع بدون نت 100%)")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    private val _activeEngineBadge = MutableStateFlow("الحزمة المدمجة (144 مقطع بشري)")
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
            _selectedSource.value = SaudiVoiceSource.fromId(
                prefs.getString("saudi_voice_source", SaudiVoiceSource.BUNDLED_OFFLINE.id)
            )

            // Mandatory one-time purge of ALL legacy robotic MP3s + activate newly bundled 144-clip human voice pack
            if (!prefs.getBoolean("saudi_wipe_robotic_v4", false) ||
                !prefs.getBoolean("bundled_voice_default_v5", false)
            ) {
                runCatching { File(app.cacheDir, "sayarati_human_voice").deleteRecursively() }
                runCatching { File(app.filesDir, "sayarati_saudi_voice").deleteRecursively() }
                prefs.edit()
                    .putBoolean("human_ai_voice_on", true)
                    .putBoolean("colloquial_saudi_on", true)
                    .putString("human_ai_voice_id", NAMAA_PERSONA_ID)
                    .putString("saudi_voice_source", SaudiVoiceSource.BUNDLED_OFFLINE.id)
                    .remove("voice_name")
                    .putBoolean("saudi_wipe_robotic_v4", true)
                    .putBoolean("bundled_voice_default_v5", true)
                    .apply()
                _selectedSource.value = SaudiVoiceSource.BUNDLED_OFFLINE
            }

            scope.launch {
                refreshCachedCount()
                val customCount = CustomSaudiVoicePack.recordedIds.value.size
                _activeEngineBadge.value = when (_selectedSource.value) {
                    SaudiVoiceSource.BUNDLED_OFFLINE -> "الحزمة المدمجة (${BundledArabicVoicePack.CLIP_COUNT} مقطع بشري)"
                    else -> _selectedSource.value.title
                }
                _statusNote.value = when {
                    customCount > 0 -> "🎙️ حزمتك المخصّصة ($customCount) + الحزمة المدمجة (${BundledArabicVoicePack.CLIP_COUNT} مقطع بدون نت)"
                    else -> "🎙️ الحزمة البشرية المدمجة جاهزة (${BundledArabicVoicePack.CLIP_COUNT} مقطع صوتي بدون نت 100%)"
                }
            }
        }
    }

    /**
     * Invoked from `MainActivity.onCreate()` AFTER `configureAppCheck(this, intent)`.
     * Never silently downloads robotic voices; only refreshes status cleanly.
     */
    fun startAutoDownloadAfterAppCheck() {
        if (backgroundPrewarmStarted) return
        backgroundPrewarmStarted = true
        scope.launch {
            refreshCachedCount()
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

    fun clearSavedCloudClips() {
        storageDir()?.listFiles()?.forEach { runCatching { it.delete() } }
        refreshCachedCount()
        _statusNote.value = "🗑️ تم مسح جميع المقاطع السحابية المحفوظة"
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
            _activeEngineBadge.value = "حزمتك الصوتية (بدون نت)"
            _statusNote.value = "🎙️ تشغيل من حزمتك: ${slot.title}"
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
        lastGeminiError = null
    }

    /**
     * Speaks open-ended Smart Advisor replies using authentic human cloud synthesis
     * (Lahajati / ElevenLabs / Gemini 3.1 Flash TTS) — never falls back to navigation-only
     * `attention.ogg` clips or robotic TTS.
     */
    fun speakAdvisorReply(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        activeSpeakJob?.cancel()
        releasePlayer()
        activeSpeakJob = scope.launch {
            try {
                val saved = savedFileFor("advisor|$clean")
                val file = if (saved != null && saved.exists() && saved.length() > 512L) {
                    saved
                } else {
                    synthesizeAdvisorCloudHuman(clean, saved)
                }
                if (file != null) {
                    playAudioFile(file)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HUMAN_VOICE_TAG, "Advisor reply voice skipped: ${e.message}")
            }
        }
    }

    private suspend fun synthesizeAdvisorCloudHuman(
        spokenText: String,
        targetFile: File?
    ): File? = synthMutex.withLock {
        val ctx = appContext ?: return@withLock null
        val dest = targetFile ?: File(ctx.cacheDir, "sayarati_advisor_tts_${System.currentTimeMillis()}.audio")
        if (targetFile != null && targetFile.exists() && targetFile.length() > 512L) {
            return@withLock targetFile
        }
        if (PremiumSaudiVoiceClients.hasLahajatiKey()) {
            PremiumSaudiVoiceClients.synthesizeViaLahajati(spokenText, dest)?.let { return@withLock it }
        }
        if (PremiumSaudiVoiceClients.hasElevenLabsKey()) {
            PremiumSaudiVoiceClients.synthesizeViaElevenLabs(spokenText, dest)?.let { return@withLock it }
        }
        synthesizeViaGeminiSaudi(
            arabicText = spokenText,
            targetFile = dest,
            timeoutMs = GEMINI_URGENT_TIMEOUT_MS,
            bypassCooldown = false
        )
    }

    /**
     * Speaks Saudi colloquial Arabic using ONLY authentic human audio.
     * NEVER falls back to any robotic TTS engine.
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
                // Priority #0: User's own Waze-style recorded/imported Voice Pack
                val customClip = CustomSaudiVoicePack.findMatchingClip(spokenText)
                if (customClip != null) {
                    _activeEngineBadge.value = "حزمتك المخصّصة (بدون نت)"
                    _statusNote.value = "🎙️ حزمتك المخصّصة (فوري بدون نت)"
                    playAudioFile(customClip)
                    return@launch
                }

                // Priority #1: Bundled 144-clip real human Arabic OGG pack (0ms, 100% offline, zero robotic TTS)
                if (_selectedSource.value == SaudiVoiceSource.BUNDLED_OFFLINE) {
                    val clips = BundledArabicVoicePack.resolveClipSequence(spokenText)
                    if (clips.isNotEmpty()) {
                        _activeEngineBadge.value = "الحزمة المدمجة (${BundledArabicVoicePack.CLIP_COUNT} مقطع بشري)"
                        _statusNote.value = "🎙️ تشغيل بشري مدمج بدون نت (${clips.size} مقطع)"
                        playBundledClipSequence(clips)
                        return@launch
                    }
                }

                // If user explicitly chose Custom Pack Only, never hit any cloud engine — soft chime only!
                if (_selectedSource.value == SaudiVoiceSource.CUSTOM_PACK_ONLY) {
                    _activeEngineBadge.value = "حزمتك فقط (بدون آلي)"
                    _statusNote.value = "🔔 هذه العبارة غير مسجّلة في حزمتك — نغمة تنبيه فقط"
                    if (urgent) playCleanNavigationChime()
                    return@launch
                }

                val savedFile = savedFileFor(spokenText)
                val audioFile = if (savedFile != null && savedFile.exists() && savedFile.length() > 512L) {
                    _statusNote.value = "🎙️ الصوت السعودي البشري (فوري بدون نت)"
                    savedFile
                } else {
                    _statusNote.value = "🎙️ جاري تجهيز الصوت البشري…"
                    val generated = synthesizeSaudiHuman(
                        spokenText = spokenText,
                        targetFile = savedFile,
                        urgent = urgent,
                        bypassCooldowns = false
                    )
                    if (generated != null) {
                        generated
                    } else {
                        // Cloud unavailable -> gracefully fall back to the 100% human bundled OGG pack (NEVER robotic)
                        val bundledClips = BundledArabicVoicePack.resolveClipSequence(spokenText)
                        if (bundledClips.isNotEmpty()) {
                            _activeEngineBadge.value = "الحزمة المدمجة (بدون نت)"
                            _statusNote.value = "🎙️ تشغيل بالحزمة البشرية المدمجة بدون نت"
                            playBundledClipSequence(bundledClips)
                            return@launch
                        }
                        val reason = buildDiagnosticReason()
                        _statusNote.value = "⚠️ تعذّر الصوت السحابي ($reason)"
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
     * using ONLY authentic human sources (ElevenLabs / Lahajati / Gemini 3.1 Flash TTS).
     * NEVER downloads robotic MP3s.
     */
    fun prewarmCommonNavPhrases(forceRedownload: Boolean = false) {
        if (_prewarmProgress.value != null) return
        if (_selectedSource.value == SaudiVoiceSource.BUNDLED_OFFLINE) {
            _statusNote.value = "✅ الحزمة البشرية المدمجة (${BundledArabicVoicePack.CLIP_COUNT} مقطع) جاهزة ومخزّنة داخل التطبيق بالكامل!"
            return
        }
        if (_selectedSource.value == SaudiVoiceSource.CUSTOM_PACK_ONLY) {
            _statusNote.value = "🎙️ الوضع الحالي: حزمتك المخصّصة فقط — استورد حزمة ZIP أو سجّل من تبويب الحزمة"
            return
        }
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
                        if (res != null) {
                            succeeded++
                        } else if (done == 0) {
                            // Stop early on first hard failure so user immediately sees the real error
                            done++
                            _prewarmProgress.value = done to total
                            break
                        }
                    }
                    done++
                    _prewarmProgress.value = done to total
                }
                refreshCachedCount()
                _statusNote.value = if (succeeded > 0) {
                    "✅ تم تحميل $succeeded من $total عبارة بشرية سعودية (تعمل بدون نت)"
                } else {
                    "⚠️ تعذّر التحميل السحابي (${buildDiagnosticReason()}) — يمكنك استيراد حزمة ZIP أو تسجيلها"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(HUMAN_VOICE_TAG, "Saudi pack download failed", e)
                _statusNote.value = "⚠️ تعذّر تحميل الحزمة — تأكد من الإنترنت"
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

        // STRICT HUMAN-ONLY PROVIDERS — zero Google Translate, zero SoundOfText, zero Polly!
        val order = when (_selectedSource.value) {
            SaudiVoiceSource.BUNDLED_OFFLINE, SaudiVoiceSource.CUSTOM_PACK_ONLY -> emptyList()
            SaudiVoiceSource.AUTO -> buildList {
                if (PremiumSaudiVoiceClients.hasLahajatiKey()) add("lahajati")
                if (PremiumSaudiVoiceClients.hasElevenLabsKey()) add("elevenlabs")
                add("gemini")
            }
            SaudiVoiceSource.ELEVEN_LABS -> listOf("elevenlabs")
            SaudiVoiceSource.LAHAJATI -> listOf("lahajati")
            SaudiVoiceSource.GEMINI_SAUDI -> listOf("gemini")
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
                        _activeEngineBadge.value = "Gemini سعودي نجدي"
                        _statusNote.value = "🎙️ صوت Gemini السعودي النجدي جاهز"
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
        val expressiveText = if (SaudiHumorEngine.isHumorousLine(arabicText)) {
            "$arabicText [chuckles]"
        } else {
            arabicText
        }
        val prompt = "${saudiVoice.saudiStylePrompt}\n$expressiveText"

        try {
            val response = withTimeout(timeoutMs) {
                geminiTtsModel.generateContent(prompt)
            }
            val inlinePart = response.candidates
                .asSequence()
                .flatMap { it.content.parts.asSequence() }
                .filterIsInstance<InlineDataPart>()
                .firstOrNull { it.inlineData.isNotEmpty() }

            if (inlinePart == null) {
                lastGeminiError = "Gemini empty audio"
                return@withContext null
            }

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
            outFile
        } catch (e: TimeoutCancellationException) {
            lastGeminiError = "انتهت مهلة Gemini"
            Log.w(HUMAN_VOICE_TAG, "Gemini Saudi TTS timed out after ${timeoutMs}ms")
            geminiCooldownUntilMs = System.currentTimeMillis() + GEMINI_COOLDOWN_MS
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            lastGeminiError = when {
                "403" in msg || "app check" in msg.lowercase() -> "Gemini 403 AppCheck"
                "404" in msg -> "Gemini 404"
                "429" in msg || "quota" in msg.lowercase() -> "Gemini quota"
                else -> "Gemini: ${msg.take(28)}"
            }
            Log.e(HUMAN_VOICE_TAG, "Gemini Saudi TTS error: $msg", e)
            geminiCooldownUntilMs = System.currentTimeMillis() + GEMINI_COOLDOWN_MS
            null
        }
    }

    private fun buildDiagnosticReason(): String {
        val parts = listOfNotNull(
            PremiumSaudiVoiceClients.lastLahajatiError?.take(24),
            PremiumSaudiVoiceClients.lastElevenLabsError?.take(24),
            lastGeminiError?.take(28)
        ).distinct().take(2)
        return if (parts.isEmpty()) "أضف مفتاح أو استورد حزمة ZIP" else parts.joinToString(" • ")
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

    private suspend fun playBundledClipSequence(clips: List<String>) = playMutex.withLock {
        val ctx = appContext ?: return@withLock
        if (clips.isEmpty()) return@withLock
        withContext(Dispatchers.IO) {
            releasePlayer()
            requestAudioFocus()
            _isSpeaking.value = true
            try {
                for (clip in clips) {
                    val done = kotlinx.coroutines.CompletableDeferred<Unit>()
                    val mp = MediaPlayer()
                    mediaPlayer = mp
                    var afd: android.content.res.AssetFileDescriptor? = null
                    try {
                        mp.setAudioAttributes(navAttrs)
                        afd = BundledArabicVoicePack.openAssetFd(ctx, clip)
                        if (afd != null) {
                            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        } else {
                            val cached = BundledArabicVoicePack.extractToCacheIfNeeded(ctx, clip) ?: continue
                            mp.setDataSource(cached.absolutePath)
                        }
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
                        Log.w(HUMAN_VOICE_TAG, "Bundled clip $clip error: ${e.message}")
                    } finally {
                        runCatching { afd?.close() }
                        releasePlayer()
                    }
                }
            } finally {
                releasePlayer()
                abandonAudioFocus()
                _isSpeaking.value = false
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
        return File(ctx.filesDir, "sayarati_saudi_voice_v4").apply { mkdirs() }
    }

    private fun savedFileFor(text: String): File? {
        val dir = storageDir() ?: return null
        val key = sha256("saudi_human_v4|${_selectedSource.value.id}|${text.trim().replace(Regex("\\s+"), " ")}")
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
