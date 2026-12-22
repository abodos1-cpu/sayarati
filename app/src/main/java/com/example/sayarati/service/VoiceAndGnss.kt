package com.example.sayarati.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

@RequiresApi(26)
private object AudioFocusApi26 {
    fun buildRequest(attrs: AudioAttributes): Any =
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

@RequiresApi(33)
private object PackageInfoApi33 {
    fun checkInstalled(pm: PackageManager, pkg: String): Boolean {
        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        return true
    }
}

data class ArabicVoiceOption(
    val name: String,
    val label: String,
    val subtitle: String,
    val isHighQuality: Boolean,
    val isOffline: Boolean,
    val score: Int
)

object VoiceEngine {
    private const val GOOGLE_TTS_PKG = "com.google.android.tts"

    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var initializing = false
    private var ready = false
    private var pendingText: String? = null
    private var pendingUrgent: Boolean = false
    private var audioFocusRequest: Any? = null
    private lateinit var prefs: android.content.SharedPreferences

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _speedAlert = MutableStateFlow(true)
    val speedAlert: StateFlow<Boolean> = _speedAlert.asStateFlow()

    private val _offTrailAlert = MutableStateFlow(true)
    val offTrailAlert: StateFlow<Boolean> = _offTrailAlert.asStateFlow()

    private val _convoyAlert = MutableStateFlow(true)
    val convoyAlert: StateFlow<Boolean> = _convoyAlert.asStateFlow()

    private val _hazardAlert = MutableStateFlow(true)
    val hazardAlert: StateFlow<Boolean> = _hazardAlert.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<ArabicVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<ArabicVoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow("")
    val selectedVoiceName: StateFlow<String> = _selectedVoiceName.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("صوت عربي تلقائي عالي الوضوح")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    private val _speechRate = MutableStateFlow(0.94f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(1.0f)
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    private val _usingGoogleTts = MutableStateFlow(false)
    val usingGoogleTts: StateFlow<Boolean> = _usingGoogleTts.asStateFlow()

    private val navAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    fun init(context: Context) {
        runCatching {
            val app = context.applicationContext
            appContext = app
            prefs = app.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            _enabled.value = prefs.getBoolean("voice_on", true)
            _speedAlert.value = prefs.getBoolean("voice_speed", true)
            _offTrailAlert.value = prefs.getBoolean("voice_offtrail", true)
            _convoyAlert.value = prefs.getBoolean("voice_convoy", true)
            _hazardAlert.value = prefs.getBoolean("voice_hazard", true)
            _selectedVoiceName.value = prefs.getString("voice_name", "") ?: ""
            _speechRate.value = prefs.getFloat("voice_rate", 0.94f).coerceIn(0.75f, 1.25f)
            _speechPitch.value = prefs.getFloat("voice_pitch", 1.0f).coerceIn(0.85f, 1.18f)
            HumanArabicVoiceService.init(app)
        }
    }

    /** Call when opening Voice Settings so device Arabic HD voices are immediately listed. */
    fun ensureReady() {
        if (!ready && !initializing) ensureTts()
    }

    /** Refresh Arabic voice list after user installs/downloads new voice packs in system settings. */
    fun refreshVoices() {
        val engine = tts
        if (engine != null && ready) {
            configureBestArabicVoice(engine)
        } else {
            reinitializeTts()
        }
    }

    private fun reinitializeTts() {
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        ready = false
        initializing = false
        ensureTts()
    }

    private fun isPackageInstalled(app: Context, pkg: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            PackageInfoApi33.checkInstalled(app.packageManager, pkg)
        } else {
            @Suppress("DEPRECATION")
            app.packageManager.getPackageInfo(pkg, 0)
            true
        }
    }.getOrDefault(false)

    private fun ensureTts() {
        if (tts != null || initializing) return
        val app = appContext ?: return
        initializing = true
        val preferGoogle = isPackageInstalled(app, GOOGLE_TTS_PKG)
        initEngineInternal(app, if (preferGoogle) GOOGLE_TTS_PKG else null)
    }

    private fun initEngineInternal(app: Context, enginePkg: String?) {
        runCatching {
            val listener = TextToSpeech.OnInitListener { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        initializing = false
                        ready = true
                        _usingGoogleTts.value = enginePkg == GOOGLE_TTS_PKG ||
                            engine.defaultEngine == GOOGLE_TTS_PKG
                        setupEngineAudioAndCallbacks(engine)
                        configureBestArabicVoice(engine)
                        pendingText?.let { queued ->
                            val urg = pendingUrgent
                            pendingText = null
                            pendingUrgent = false
                            say(queued, urgent = urg)
                        }
                    } else {
                        initializing = false
                    }
                } else if (enginePkg != null) {
                    // Preferred engine failed — seamlessly fall back to default system TTS
                    runCatching { tts?.shutdown() }
                    tts = null
                    initEngineInternal(app, null)
                } else {
                    initializing = false
                }
            }
            tts = if (enginePkg != null) {
                TextToSpeech(app, listener, enginePkg)
            } else {
                TextToSpeech(app, listener)
            }
        }.onFailure {
            if (enginePkg != null) {
                initEngineInternal(app, null)
            } else {
                initializing = false
            }
        }
    }

    private fun setupEngineAudioAndCallbacks(engine: TextToSpeech) {
        runCatching {
            engine.setAudioAttributes(navAudioAttributes)
            engine.setSpeechRate(_speechRate.value)
            engine.setPitch(_speechPitch.value)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    abandonAudioFocus()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    abandonAudioFocus()
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    abandonAudioFocus()
                }
                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (!interrupted) abandonAudioFocus()
                }
            })
        }
    }

    private fun configureBestArabicVoice(engine: TextToSpeech) {
        runCatching {
            // Set preferred Arabic locale fallback first
            val preferredLocales = listOf(
                Locale("ar", "SA"),
                Locale("ar", "XA"),
                Locale("ar", "AE"),
                Locale("ar", "EG"),
                Locale("ar")
            )
            for (loc in preferredLocales) {
                val avail = engine.isLanguageAvailable(loc)
                if (avail >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = loc
                    break
                }
            }

            // Inspect all installed Arabic voices on the device and rank by naturalness & clarity
            val rawVoices = engine.voices.orEmpty().filter { v ->
                v.locale?.language.equals("ar", ignoreCase = true) &&
                    v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
            }

            if (rawVoices.isEmpty()) {
                _availableVoices.value = emptyList()
                _activeVoiceLabel.value = "الصوت العربي الافتراضي للنظام"
                engine.setSpeechRate(_speechRate.value)
                engine.setPitch(_speechPitch.value)
                return
            }

            val ranked = rawVoices
                .map { v -> v to scoreVoice(v) }
                .sortedByDescending { it.second }

            val options = ranked.mapIndexed { idx, (v, score) ->
                val isHq = v.quality >= Voice.QUALITY_HIGH
                val isOffline = !v.isNetworkConnectionRequired
                val regionLabel = when (v.locale.country.uppercase(Locale.US)) {
                    "SA" -> "عربي سعودي"
                    "AE", "KW", "QA", "BH", "OM" -> "عربي خليجي"
                    "EG" -> "عربي مصري"
                    "JO", "LB", "SY" -> "عربي شامي"
                    else -> "عربي فصيح"
                }
                val voiceStyle = guessVoiceToneLabel(v.name, idx + 1)
                val qualityTag = if (v.quality >= Voice.QUALITY_VERY_HIGH) "دقة فائقة HD" else if (isHq) "واضح HD" else "قياسي"
                val offlineTag = if (isOffline) "يعمل بدون نت" else "عبر الإنترنت"
                ArabicVoiceOption(
                    name = v.name,
                    label = "$regionLabel • $voiceStyle",
                    subtitle = "$qualityTag • $offlineTag",
                    isHighQuality = isHq,
                    isOffline = isOffline,
                    score = score
                )
            }
            _availableVoices.value = options

            // Pick user's saved voice if still installed, else auto-select highest-scoring HD Arabic voice
            val savedName = _selectedVoiceName.value
            val chosenPair = ranked.firstOrNull { it.first.name == savedName } ?: ranked.first()
            val chosenVoice = chosenPair.first
            engine.voice = chosenVoice
            engine.setSpeechRate(_speechRate.value)
            engine.setPitch(_speechPitch.value)
            _selectedVoiceName.value = chosenVoice.name
            _activeVoiceLabel.value = options.firstOrNull { it.name == chosenVoice.name }?.label
                ?: "صوت عربي عالي الوضوح"
        }
    }

    private fun scoreVoice(v: Voice): Int {
        var score = 0
        val lower = v.name.lowercase(Locale.US)
        when {
            v.quality >= Voice.QUALITY_VERY_HIGH -> score += 520
            v.quality >= Voice.QUALITY_HIGH -> score += 360
            v.quality >= Voice.QUALITY_NORMAL -> score += 160
            else -> score += 40
        }
        // Prefer offline neural/local voices so guidance stays crystal-clear in the desert
        if (!v.isNetworkConnectionRequired) score += 160
        if ("local" in lower) score += 120
        if ("neural" in lower || "wavenet" in lower || "hd" in lower || "high" in lower) score += 140
        // Google's clearest Arabic navigation voices (ard / arz / arc / are)
        if ("ar-xa-x-ard" in lower || "ar-xa-x-arz" in lower) score += 110
        if ("ar-xa-x-arc" in lower || "ar-xa-x-are" in lower) score += 90
        when (v.locale.country.uppercase(Locale.US)) {
            "SA" -> score += 100
            "XA", "" -> score += 85
            "AE", "KW", "QA", "BH", "OM" -> score += 80
            "JO", "EG" -> score += 55
        }
        // Penalize robotic legacy engines
        if ("espeak" in lower || "pico" in lower || "compact" in lower) score -= 240
        return score
    }

    private fun guessVoiceToneLabel(rawName: String, index: Int): String {
        val lower = rawName.lowercase(Locale.US)
        return when {
            "ard" in lower -> "صوت ملاحة واضح (رئيسي)"
            "arz" in lower -> "صوت هادئ فصيح"
            "arc" in lower -> "صوت عربي طبيعي"
            "are" in lower -> "صوت عربي رصين"
            "network" in lower -> "صوت شبكي #$index"
            else -> "صوت رقم $index"
        }
    }

    fun selectVoice(voiceName: String, preview: Boolean = true) {
        _selectedVoiceName.value = voiceName
        if (::prefs.isInitialized) prefs.edit().putString("voice_name", voiceName).apply()
        val engine = tts
        if (engine != null && ready) {
            runCatching {
                val match = engine.voices.orEmpty().firstOrNull { it.name == voiceName }
                if (match != null) {
                    engine.voice = match
                    engine.setSpeechRate(_speechRate.value)
                    engine.setPitch(_speechPitch.value)
                    _activeVoiceLabel.value = _availableVoices.value.firstOrNull { it.name == voiceName }?.label
                        ?: _activeVoiceLabel.value
                }
            }
            if (preview && _enabled.value) {
                say("بَعْدَ مِئَتَيْ مِتْرٍ، انْعَطِفْ يَمِينًا، رَافَقَتْكَ السَّلَامَة", urgent = true)
            }
        } else {
            ensureTts()
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.75f, 1.25f)
        _speechRate.value = clamped
        if (::prefs.isInitialized) prefs.edit().putFloat("voice_rate", clamped).apply()
        runCatching { tts?.setSpeechRate(clamped) }
    }

    fun setSpeechPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.85f, 1.18f)
        _speechPitch.value = clamped
        if (::prefs.isInitialized) prefs.edit().putFloat("voice_pitch", clamped).apply()
        runCatching { tts?.setPitch(clamped) }
    }

    fun openSystemTtsSettings(context: Context) {
        val intents = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
            if (ok) return
        }
    }

    fun toggle() {
        val next = !_enabled.value
        _enabled.value = next
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_on", next).apply()
        if (!next) {
            pendingText = null
            HumanArabicVoiceService.stopPlayback()
            runCatching { tts?.stop() }
            abandonAudioFocus()
        }
    }

    fun setSpeedAlert(on: Boolean) {
        _speedAlert.value = on
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_speed", on).apply()
    }

    fun setOffTrailAlert(on: Boolean) {
        _offTrailAlert.value = on
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_offtrail", on).apply()
    }

    fun setConvoyAlert(on: Boolean) {
        _convoyAlert.value = on
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_convoy", on).apply()
    }

    fun setHazardAlert(on: Boolean) {
        _hazardAlert.value = on
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_hazard", on).apply()
    }

    /**
     * Produces natural, grammatically crisp Arabic distance phrases so TTS engines
     * articulate every turn distance fluently without stumbling over raw digits.
     */
    fun formatArabicDistance(meters: Double): String {
        val m = meters.toInt().coerceAtLeast(0)
        val saudi = HumanArabicVoiceService.colloquialSaudi.value
        if (saudi) {
            return when {
                m < 35 -> "ثلاثين متر"
                m < 65 -> "خمسين متر"
                m < 90 -> "ثمانين متر"
                m < 130 -> "مية متر"
                m < 175 -> "مية وخمسين متر"
                m < 230 -> "ميتين متر"
                m < 280 -> "ميتين وخمسين متر"
                m < 340 -> "ثلاثمية متر"
                m < 380 -> "ثلاثمية وخمسين متر"
                m < 450 -> "أربعمية متر"
                m < 560 -> "خمسمية متر"
                m < 660 -> "ستمية متر"
                m < 760 -> "سبعمية متر"
                m < 860 -> "ثمانمية متر"
                m < 960 -> "تسعمية متر"
                m < 1250 -> "كيلو واحد"
                m < 1750 -> "كيلو ونص"
                m < 2250 -> "كيلوين"
                m < 2750 -> "كيلوين ونص"
                else -> {
                    val km = ((m / 100.0).toInt()) / 10.0
                    val whole = km.toInt()
                    val frac = ((km - whole) * 10).toInt()
                    when {
                        frac == 0 -> "$whole كيلو"
                        frac == 5 -> "$whole كيلو ونص"
                        else -> "$whole فاصلة $frac كيلو"
                    }
                }
            }
        }
        return when {
            m < 35 -> "ثلاثين متراً"
            m < 65 -> "خمسين متراً"
            m < 90 -> "ثمانين متراً"
            m < 130 -> "مئة متر"
            m < 175 -> "مئة وخمسين متراً"
            m < 230 -> "مئتي متر"
            m < 280 -> "مئتين وخمسين متراً"
            m < 340 -> "ثلاثمئة متر"
            m < 380 -> "ثلاثمئة وخمسين متراً"
            m < 450 -> "أربعمئة متر"
            m < 560 -> "خمسمئة متر"
            m < 660 -> "ستمئة متر"
            m < 760 -> "سبعمئة متر"
            m < 860 -> "ثمانمئة متر"
            m < 960 -> "تسعمئة متر"
            m < 1250 -> "كيلومتر واحد"
            m < 1750 -> "كيلومتر ونصف"
            m < 2250 -> "كيلومترين"
            m < 2750 -> "كيلومترين ونصف"
            else -> {
                val km = ((m / 100.0).toInt()) / 10.0
                val whole = km.toInt()
                val frac = ((km - whole) * 10).toInt()
                when {
                    frac == 0 -> "$whole كيلومتر"
                    frac == 5 -> "$whole كيلومتر ونصف"
                    else -> "$whole فاصلة $frac كيلومتر"
                }
            }
        }
    }

    /**
     * Cleans symbols/emojis, expands road abbreviations, and applies light Arabic diacritics (تشكيل)
     * to key navigation and warning vocabulary so Arabic pronunciation is unmistakable and smooth.
     */
    fun prepareClearArabicSpeech(raw: String): String {
        var s = raw
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ") // Strip emojis
            .replace(Regex("[✅⚠🚨📍🔴🟢🟡🔵⭐•·|—–←→↑↓]+"), "، ")
            .replace("كم/س", " كيلومتر في الساعة ")
            .replace(Regex("(\\d+)\\s*كم\\b"), "$1 كيلومتر")
            .replace(Regex("(\\d+)\\s*م\\b"), "$1 متر")
            .replace("GPS", "نظام تحديد المواقع", ignoreCase = true)
            .replace("3D", "ثلاثي الأبعاد", ignoreCase = true)
            .replace("/", "، ")

        // Light Arabic vocalization (تشكيل) for words frequently mispronounced by TTS engines
        val vocalized = listOf(
            "تنبيه" to "تَنْبِيه،",
            "انتبه" to "انْتَبِهْ،",
            "مطب" to "مَطَبّ",
            "حفرة" to "حُفْرَة",
            "رادار" to "رَادَار",
            "ساهر" to "سَاهِر",
            "كاميرا" to "كَامِيرَا",
            "أمامك" to "أَمَامَكَ",
            "امامك" to "أَمَامَكَ",
            "انعطف" to "انْعَطِفْ",
            "اتجه" to "اتَّجِهْ",
            "استمر" to "اسْتَمِرَّ",
            "مباشرة" to "مُبَاشَرَةً",
            "يميناً" to "يَمِينًا",
            "يمينا" to "يَمِينًا",
            "يساراً" to "يَسَارًا",
            "يسارا" to "يَسَارًا",
            "الدوار" to "الدَّوَّار",
            "المخرج" to "المَخْرَج",
            "السرعة" to "السُّرْعَة",
            "وصلت" to "وَصَلْتَ",
            "وجهتك" to "وِجْهَتِكَ",
            "سيارتي" to "سَيَّارَتِي",
            "القافلة" to "القَافِلَة",
            "غراز" to "غِرَاز"
        )
        for ((plain, vowelled) in vocalized) {
            s = s.replace(plain, vowelled)
        }
        return s.replace(Regex("\\s+"), " ").replace(Regex("(،\\s*){2,}"), "، ").trim()
    }

    private fun requestNavAudioFocus() {
        val am = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                val req = audioFocusRequest ?: AudioFocusApi26.buildRequest(navAudioAttributes)
                    .also { audioFocusRequest = it }
                AudioFocusApi26.request(am, req)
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
                audioFocusRequest?.let { AudioFocusApi26.abandon(am, it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    fun stopAll() {
        pendingText = null
        HumanArabicVoiceService.stopPlayback()
        runCatching { tts?.stop() }
        abandonAudioFocus()
    }

    fun say(text: String, urgent: Boolean = false) {
        if (!_enabled.value) return
        val stripped = text
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[✅⚠🚨📍🔴🟢🟡🔵⭐•·|—–←→↑↓]+"), "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (stripped.isBlank()) return
        if (HumanArabicVoiceService.enabled.value) {
            HumanArabicVoiceService.speak(
                text = stripped,
                urgent = urgent,
                fallbackToDevice = { speakDeviceFallback(prepareClearArabicSpeech(it), urgent) }
            )
            return
        }
        speakDeviceFallback(prepareClearArabicSpeech(stripped), urgent)
    }

    internal fun speakDeviceFallback(cleanText: String, urgent: Boolean) {
        if (!_enabled.value || cleanText.isBlank()) return
        if (!ready) {
            pendingText = cleanText
            pendingUrgent = urgent
            ensureTts()
            return
        }
        runCatching {
            requestNavAudioFocus()
            val mode = if (urgent) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            tts?.setSpeechRate(_speechRate.value)
            tts?.setPitch(_speechPitch.value)
            tts?.speak(cleanText, mode, params, "say_${System.currentTimeMillis()}")
        }
    }
}

data class GnssState(
    val seen: Map<String, Int> = emptyMap(),
    val used: Map<String, Int> = emptyMap(),
    val dualFreq: Boolean = false,
    val error: String? = null
) {
    val totalUsed: Int get() = used.values.sum()
}

class GnssMonitor(private val context: Context) {
    private val _state = MutableStateFlow(GnssState())
    val state: StateFlow<GnssState> = _state.asStateFlow()
    private var callback: GnssStatus.Callback? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (callback != null) return
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        val cb = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                val seen = LinkedHashMap<String, Int>()
                val used = LinkedHashMap<String, Int>()
                var dual = false
                for (i in 0 until status.satelliteCount) {
                    val name = when (status.getConstellationType(i)) {
                        GnssStatus.CONSTELLATION_GPS -> "GPS"
                        GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
                        GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
                        GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
                        GnssStatus.CONSTELLATION_QZSS -> "QZSS"
                        GnssStatus.CONSTELLATION_SBAS -> "SBAS"
                        else -> "أخرى"
                    }
                    seen[name] = (seen[name] ?: 0) + 1
                    if (status.usedInFix(i)) used[name] = (used[name] ?: 0) + 1
                    if (Build.VERSION.SDK_INT >= 26 && status.hasCarrierFrequencyHz(i)) {
                        val f = status.getCarrierFrequencyHz(i)
                        if (f > 1.16e9f && f < 1.19e9f) dual = true
                    }
                }
                _state.value = GnssState(seen, used, dual, null)
            }
        }
        try {
            lm.registerGnssStatusCallback(cb, Handler(Looper.getMainLooper()))
            callback = cb
        } catch (_: SecurityException) {
            _state.value = GnssState(error = "ما فيه صلاحية الموقع")
        }
    }

    fun stop() {
        val cb = callback ?: return
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        runCatching { lm?.unregisterGnssStatusCallback(cb) }
        callback = null
    }
}
