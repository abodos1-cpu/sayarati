package com.example.sayarati.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Navigation & road-alert voice controller.
 * Routes 100% of spoken guidance exclusively to [HumanArabicVoiceService] (pure human Saudi Arabic)
 * with zero robotic system TextToSpeech fallback.
 */
object VoiceEngine {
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
        runCatching {
            val app = context.applicationContext
            prefs = app.getSharedPreferences("sayarati_voice", Context.MODE_PRIVATE)
            _enabled.value = prefs.getBoolean("voice_on", true)
            _speedAlert.value = prefs.getBoolean("voice_speed", true)
            _offTrailAlert.value = prefs.getBoolean("voice_offtrail", true)
            _convoyAlert.value = prefs.getBoolean("voice_convoy", true)
            _hazardAlert.value = prefs.getBoolean("voice_hazard", true)
            HumanArabicVoiceService.init(app)
        }
    }

    fun toggle() {
        val next = !_enabled.value
        _enabled.value = next
        if (::prefs.isInitialized) prefs.edit().putBoolean("voice_on", next).apply()
        if (!next) {
            HumanArabicVoiceService.stopPlayback()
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

    /** Natural colloquial Saudi Arabic distance phrases for clear turn guidance. */
    fun formatArabicDistance(meters: Double): String {
        val m = meters.toInt().coerceAtLeast(0)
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

    fun stopAll() {
        HumanArabicVoiceService.stopPlayback()
    }

    fun say(text: String, urgent: Boolean = false) {
        if (!_enabled.value) return
        val stripped = text
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[✅⚠🚨📍🔴🟢🟡🔵⭐•·|—–←→↑↓]+"), "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (stripped.isBlank()) return
        HumanArabicVoiceService.speak(text = stripped, urgent = urgent)
    }

    fun sayAdvisorReply(text: String) {
        if (!_enabled.value) return
        val stripped = text
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), " ")
            .replace(Regex("[✅⚠🚨📍🔴🟢🟡🔵⭐•·|—–←→↑↓]+"), "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (stripped.isBlank()) return
        HumanArabicVoiceService.speakAdvisorReply(stripped)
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
