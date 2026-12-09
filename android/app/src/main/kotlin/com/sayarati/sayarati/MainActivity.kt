package com.sayarati.sayarati

import android.annotation.SuppressLint
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel

/**
 * يرسل للتطبيق حالة الأقمار الصناعية من كل الأنظمة:
 * GPS + GLONASS + Galileo + BeiDou + QZSS + SBAS
 */
class MainActivity : FlutterActivity() {

    private var callback: Any? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        EventChannel(flutterEngine.dartExecutor.binaryMessenger, "sayarati/gnss")
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(args: Any?, sink: EventChannel.EventSink) = start(sink)
                override fun onCancel(args: Any?) = stop()
            })
    }

    @SuppressLint("MissingPermission")
    private fun start(sink: EventChannel.EventSink) {
        if (Build.VERSION.SDK_INT < 24) {
            sink.success(mapOf("error" to "نسخة أندرويد قديمة"))
            return
        }
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val cb = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                val seen = HashMap<String, Int>()
                val used = HashMap<String, Int>()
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
                    // L5/E5a ≈ 1176 MHz = تردد مزدوج (دقة أعلى)
                    if (Build.VERSION.SDK_INT >= 26 && status.hasCarrierFrequencyHz(i)) {
                        val f = status.getCarrierFrequencyHz(i)
                        if (f > 1.16e9 && f < 1.19e9) dual = true
                    }
                }
                sink.success(mapOf("seen" to seen, "used" to used, "dual" to dual))
            }
        }
        try {
            lm.registerGnssStatusCallback(cb, Handler(Looper.getMainLooper()))
            callback = cb
        } catch (e: SecurityException) {
            sink.success(mapOf("error" to "ما فيه صلاحية الموقع"))
        }
    }

    private fun stop() {
        if (Build.VERSION.SDK_INT >= 24) {
            val cb = callback as? GnssStatus.Callback ?: return
            (getSystemService(LOCATION_SERVICE) as LocationManager).unregisterGnssStatusCallback(cb)
        }
        callback = null
    }
}
