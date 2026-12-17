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
    private var tts: TextToSpeech? = null
    private var ready = false
    private lateinit var prefs: android.content.SharedPreferences

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun init(context: Context) {
        val app = context.applicationContext
        prefs = app.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean("voice_on", true)
        tts = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                runCatching {
                    tts?.language = Locale("ar", "SA")
                    tts?.setSpeechRate(0.95f)
                }
            }
        }
    }

    fun toggle() {
        val next = !_enabled.value
        _enabled.value = next
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_on", next).apply()
        if (!next) runCatching { tts?.stop() }
    }

    fun say(text: String) {
        if (!_enabled.value || !ready) return
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "say_${System.currentTimeMillis()}")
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
