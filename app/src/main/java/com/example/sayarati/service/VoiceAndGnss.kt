package com.example.sayarati.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

object VoiceEngine {
    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var initializing = false
    private var ready = false
    private var pendingText: String? = null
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

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        prefs = app.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean("voice_on", true)
        _speedAlert.value = prefs.getBoolean("voice_speed", true)
        _offTrailAlert.value = prefs.getBoolean("voice_offtrail", true)
        _convoyAlert.value = prefs.getBoolean("voice_convoy", true)
        _hazardAlert.value = prefs.getBoolean("voice_hazard", true)
    }

    private fun ensureTts() {
        if (tts != null || initializing) return
        val app = appContext ?: return
        initializing = true
        runCatching {
            tts = TextToSpeech(app) { status ->
                initializing = false
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    runCatching {
                        tts?.language = Locale("ar", "SA")
                        tts?.setSpeechRate(0.95f)
                    }
                    pendingText?.let { queued ->
                        pendingText = null
                        say(queued)
                    }
                }
            }
        }.onFailure {
            initializing = false
        }
    }

    fun toggle() {
        val next = !_enabled.value
        _enabled.value = next
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_on", next).apply()
        if (!next) {
            pendingText = null
            runCatching { tts?.stop() }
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

    fun formatArabicDistance(meters: Double): String {
        val m = meters.toInt().coerceAtLeast(0)
        return when {
            m < 100 -> "${((m + 9) / 10) * 10} متر"
            m < 950 -> "${((m + 25) / 50) * 50} متر"
            m < 1250 -> "كيلومتر واحد"
            m < 1750 -> "كيلومتر ونصف"
            m < 2250 -> "كيلومترين"
            else -> "${(m / 1000.0 * 10).toInt() / 10.0} كيلومتر".replace(".0", "")
        }
    }

    fun say(text: String, urgent: Boolean = false) {
        if (!_enabled.value) return
        if (!ready) {
            pendingText = text
            ensureTts()
            return
        }
        runCatching {
            val mode = if (urgent) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(text, mode, null, "say_${System.currentTimeMillis()}")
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
