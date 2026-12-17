package com.example.sayarati.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.example.sayarati.data.Keys
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.roundToInt

data class BeaconFix(
    val lat: Double,
    val lng: Double,
    val speedKmh: Int,
    val rssi: Int
)

/**
 * 16-byte Sayarati BLE Beacon protocol (backwards-compatible with 14-byte v1):
 * [0..1]   "SY"
 * [2..5]   first 4 bytes of SHA-256(key)
 * [6..9]   lat * 1,000,000 (big-endian Int32)
 * [10..13] lng * 1,000,000 (big-endian Int32)
 * [14..15] optional speed in km/h (big-endian UInt16)
 */
object BeaconCodec {
    private fun tagOf(key: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)

    fun encode(key: String, lat: Double, lng: Double, speedKmh: Int = 0): ByteArray {
        val buf = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN)
        buf.put(0x53.toByte()) // S
        buf.put(0x59.toByte()) // Y
        buf.put(tagOf(key))
        buf.putInt((lat * 1e6).roundToInt())
        buf.putInt((lng * 1e6).roundToInt())
        buf.putShort(speedKmh.coerceIn(0, 400).toShort())
        return buf.array()
    }

    fun decode(data: ByteArray, acceptedKeys: List<String>): Triple<Double, Double, Int>? {
        if (data.size < 14 || data[0] != 0x53.toByte() || data[1] != 0x59.toByte()) return null
        val matched = acceptedKeys.any { key ->
            if (key.isBlank()) return@any false
            val tag = tagOf(key)
            (0 until 4).all { i -> data[2 + i] == tag[i] }
        }
        if (!matched) return null
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val lat = buf.getInt(6) / 1e6
        val lng = buf.getInt(10) / 1e6
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val spd = if (data.size >= 16) (buf.getShort(14).toInt() and 0xFFFF).coerceIn(0, 400) else 0
        return Triple(lat, lng, spd)
    }
}

class BleBeaconHelper(private val context: Context) {
    private var advCallback: AdvertiseCallback? = null
    private var scanCallback: ScanCallback? = null
    @Volatile var isScanning: Boolean = false
        private set

    private fun adapter() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun isBluetoothReady(): Boolean {
        val bt = adapter() ?: return false
        return runCatching { bt.isEnabled }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun broadcast(key: String, lat: Double, lng: Double, speedKmh: Int = 0): String {
        val bt = adapter() ?: return "الجهاز ما يدعم البث"
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) {
            return "البلوتوث مقفل — شغّله للبث المباشر"
        }
        val advertiser = runCatching { bt.bluetoothLeAdvertiser }.getOrNull()
            ?: return "الشاشة ما تدعم البث"
        return runCatching {
            advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                .setConnectable(false)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .build()
            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addManufacturerData(Keys.BLE_MANUFACTURER_ID, BeaconCodec.encode(key, lat, lng, speedKmh))
                .build()
            val cb = object : AdvertiseCallback() {}
            advCallback = cb
            advertiser.startAdvertising(settings, data, cb)
            "يبث"
        }.getOrElse { "فعّل البلوتوث وصلاحية الأجهزة القريبة" }
    }

    @SuppressLint("MissingPermission")
    fun stopBroadcast() {
        val advertiser = runCatching { adapter()?.bluetoothLeAdvertiser }.getOrNull() ?: return
        advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
        advCallback = null
    }

    @SuppressLint("MissingPermission")
    fun startScan(
        acceptedKeys: List<String>,
        lowLatency: Boolean = false,
        onFound: (BeaconFix) -> Unit
    ): String? {
        val keys = acceptedKeys.filter { it.isNotBlank() }.distinct()
        if (keys.isEmpty()) return "اربط سيارتك أو سجّل الدخول أولاً"
        val bt = adapter() ?: return "الجهاز ما يدعم البلوتوث"
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) return "شغّل البلوتوث في جوالك"
        val scanner = runCatching { bt.bluetoothLeScanner }.getOrNull() ?: return "البلوتوث غير جاهز"
        stopScan()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val bytes = result.scanRecord?.getManufacturerSpecificData(Keys.BLE_MANUFACTURER_ID) ?: return
                val decoded = BeaconCodec.decode(bytes, keys) ?: return
                onFound(BeaconFix(decoded.first, decoded.second, decoded.third, result.rssi))
            }
        }
        scanCallback = cb
        val settings = ScanSettings.Builder()
            .setScanMode(if (lowLatency) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_LOW_POWER)
            .build()
        return runCatching {
            scanner.startScan(null, settings, cb)
            isScanning = true
            null
        }.getOrElse {
            scanCallback = null
            isScanning = false
            "تأكد من صلاحية البلوتوث"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        isScanning = false
        val scanner = runCatching { adapter()?.bluetoothLeScanner }.getOrNull() ?: return
        scanCallback?.let { runCatching { scanner.stopScan(it) } }
        scanCallback = null
    }
}
