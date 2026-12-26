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

data class MeshBeaconHit(
    val tagId: String,       // 20-char lowercase hex 80-bit cryptographic tag (empty for legacy v1)
    val lat: Double,         // 0.0 if car has no GPS lock yet (helper supplies its own GPS)
    val lng: Double,
    val speedKmh: Int,
    val rssi: Int,
    val isLegacy: Boolean = false
)

/**
 * 22-byte Sayarati Community Find-My Mesh BLE Protocol v2 ("AirTag / Moto Tag" style):
 * Fits inside a standard 31-byte BLE 4.0+ legacy advertisement packet (works on all Android phones & car screens).
 * [0..1]   "S2" (0x53, 0x32)
 * [2..11]  10-byte (80-bit) SHA-256("sayarati_mesh_v2:" + key) — anonymous, unguessable, zero PII
 * [12..15] lat * 1,000,000 (big-endian Int32; 0 if car GPS unavailable)
 * [16..19] lng * 1,000,000 (big-endian Int32; 0 if car GPS unavailable)
 * [20..21] speed in km/h (big-endian UInt16)
 */
object BeaconCodec {
    private fun meshBytes(key: String): ByteArray =
        MessageDigest.getInstance("SHA-256")
            .digest("sayarati_mesh_v2:$key".toByteArray(Charsets.UTF_8))
            .copyOfRange(0, 10)

    fun meshTagOf(key: String): String {
        if (key.isBlank()) return ""
        return meshBytes(key).joinToString("") { "%02x".format(it) }
    }

    private fun legacyTagOf(key: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)

    fun encode(key: String, lat: Double, lng: Double, speedKmh: Int = 0): ByteArray {
        val buf = ByteBuffer.allocate(22).order(ByteOrder.BIG_ENDIAN)
        buf.put(0x53.toByte()) // S
        buf.put(0x32.toByte()) // 2
        buf.put(meshBytes(key))
        buf.putInt((lat * 1e6).roundToInt())
        buf.putInt((lng * 1e6).roundToInt())
        buf.putShort(speedKmh.coerceIn(0, 400).toShort())
        return buf.array()
    }

    /** Decode ANY passing Sayarati v2 community mesh beacon (without needing to know who owns it). */
    fun decodeAnyMesh(data: ByteArray, rssi: Int): MeshBeaconHit? {
        if (data.size < 22 || data[0] != 0x53.toByte() || data[1] != 0x32.toByte()) return null
        val tagHex = buildString(20) {
            for (i in 2 until 12) append("%02x".format(data[i]))
        }
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val lat = buf.getInt(12) / 1e6
        val lng = buf.getInt(16) / 1e6
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val spd = (buf.getShort(20).toInt() and 0xFFFF).coerceIn(0, 400)
        return MeshBeaconHit(tagId = tagHex, lat = lat, lng = lng, speedKmh = spd, rssi = rssi, isLegacy = false)
    }

    /** Backwards-compatible decoder for v1 "SY" packets owned by acceptedKeys. */
    fun decodeLegacy(data: ByteArray, acceptedKeys: List<String>, rssi: Int): MeshBeaconHit? {
        if (data.size < 14 || data[0] != 0x53.toByte() || data[1] != 0x59.toByte()) return null
        val matchedKey = acceptedKeys.firstOrNull { key ->
            if (key.isBlank()) return@firstOrNull false
            val tag = legacyTagOf(key)
            (0 until 4).all { i -> data[2 + i] == tag[i] }
        } ?: return null
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val lat = buf.getInt(6) / 1e6
        val lng = buf.getInt(10) / 1e6
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val spd = if (data.size >= 16) (buf.getShort(14).toInt() and 0xFFFF).coerceIn(0, 400) else 0
        return MeshBeaconHit(tagId = meshTagOf(matchedKey), lat = lat, lng = lng, speedKmh = spd, rssi = rssi, isLegacy = true)
    }
}

class BleBeaconHelper(private val context: Context) {
    private var advCallback: AdvertiseCallback? = null
    private var scanCallback: ScanCallback? = null
    @Volatile var isScanning: Boolean = false
        private set
    @Volatile var isAdvertising: Boolean = false
        private set
    @Volatile private var lastAdvPayload: ByteArray? = null
    @Volatile private var lastAdvHighRate: Boolean = false
    @Volatile private var lastAdvStartedAtMs: Long = 0L

    private fun adapter() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun isBluetoothReady(): Boolean {
        val bt = adapter() ?: return false
        return runCatching { bt.isEnabled }.getOrDefault(false)
    }

    /**
     * Broadcasts the car's live encrypted v2 mesh beacon at maximum TX power (`ADVERTISE_TX_POWER_HIGH`).
     * Uses `ADVERTISE_MODE_LOW_LATENCY` (100ms) while driving/active and `ADVERTISE_MODE_BALANCED` (250ms)
     * when parked, avoiding unnecessary stop/start thrashing when coordinates haven't changed.
     */
    @SuppressLint("MissingPermission")
    fun broadcast(
        key: String,
        lat: Double,
        lng: Double,
        speedKmh: Int = 0,
        highRate: Boolean = true
    ): String {
        val bt = adapter() ?: return "الجهاز ما يدعم البث"
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) {
            isAdvertising = false
            return "البلوتوث مقفل — شغّله لبث شبكة سيارتي"
        }
        val advertiser = runCatching { bt.bluetoothLeAdvertiser }.getOrNull()
            ?: return "الشاشة ما تدعم البث"

        val payload = BeaconCodec.encode(key, lat, lng, speedKmh)
        val now = android.os.SystemClock.elapsedRealtime()
        // Avoid thrashing the Bluetooth HAL if actively advertising the exact same payload & rate
        if (isAdvertising &&
            lastAdvHighRate == highRate &&
            lastAdvPayload?.contentEquals(payload) == true &&
            (now - lastAdvStartedAtMs) < 35_000L
        ) {
            return "يبث"
        }

        return runCatching {
            advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
            val advMode = if (highRate) {
                AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
            } else {
                AdvertiseSettings.ADVERTISE_MODE_BALANCED
            }
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(advMode)
                .setConnectable(false)
                .setTimeout(0)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .build()
            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addManufacturerData(Keys.BLE_MANUFACTURER_ID, payload)
                .build()
            val cb = object : AdvertiseCallback() {
                override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                    isAdvertising = true
                    lastAdvPayload = payload
                    lastAdvHighRate = highRate
                    lastAdvStartedAtMs = android.os.SystemClock.elapsedRealtime()
                }

                override fun onStartFailure(errorCode: Int) {
                    isAdvertising = false
                    lastAdvPayload = null
                    android.util.Log.w("BleBeaconHelper", "BLE advertise failed (code=$errorCode)")
                }
            }
            advCallback = cb
            advertiser.startAdvertising(settings, data, cb)
            isAdvertising = true
            lastAdvPayload = payload
            lastAdvHighRate = highRate
            lastAdvStartedAtMs = now
            "يبث"
        }.getOrElse {
            isAdvertising = false
            "فعّل البلوتوث وصلاحية الأجهزة القريبة"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopBroadcast() {
        isAdvertising = false
        lastAdvPayload = null
        val advertiser = runCatching { adapter()?.bluetoothLeAdvertiser }.getOrNull() ?: return
        advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
        advCallback = null
    }

    /**
     * Scans for BOTH the user's own car beacons AND anonymous Sayarati community mesh beacons.
     * Uses `SCAN_MODE_BALANCED` (responsive continuous foreground scan) by default and
     * `SCAN_MODE_LOW_LATENCY` (100% duty cycle) when actively searching for the car, paired with
     * `MATCH_MODE_AGGRESSIVE` and a hardware `ScanFilter` so Samsung/Android never throttle detection.
     */
    @SuppressLint("MissingPermission")
    fun startMeshScan(
        ownKeys: List<String>,
        lowLatency: Boolean = false,
        onHit: (MeshBeaconHit) -> Unit
    ): String? {
        val bt = adapter() ?: return "الجهاز ما يدعم البلوتوث"
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) return "شغّل البلوتوث في جهازك"
        val scanner = runCatching { bt.bluetoothLeScanner }.getOrNull() ?: return "البلوتوث غير جاهز"
        stopScan()
        val cleanKeys = ownKeys.filter { it.isNotBlank() }.distinct()

        fun dispatchResult(result: ScanResult) {
            val bytes = result.scanRecord?.getManufacturerSpecificData(Keys.BLE_MANUFACTURER_ID) ?: return
            val hit = BeaconCodec.decodeAnyMesh(bytes, result.rssi)
                ?: BeaconCodec.decodeLegacy(bytes, cleanKeys, result.rssi)
                ?: return
            onHit(hit)
        }

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                dispatchResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { dispatchResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                isScanning = false
                android.util.Log.w("BleBeaconHelper", "BLE scan failed (code=$errorCode)")
            }
        }
        scanCallback = cb

        val settingsBuilder = ScanSettings.Builder()
            .setScanMode(if (lowLatency) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED)
            .setReportDelay(0L)
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            settingsBuilder
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
        }
        val settings = settingsBuilder.build()

        // Hardware manufacturer-ID filter bypasses Samsung One UI background/screen-on unfiltered throttling
        val mfgFilter = android.bluetooth.le.ScanFilter.Builder()
            .setManufacturerData(Keys.BLE_MANUFACTURER_ID, byteArrayOf(), byteArrayOf())
            .build()

        return runCatching {
            try {
                scanner.startScan(listOf(mfgFilter), settings, cb)
            } catch (_: Throwable) {
                scanner.startScan(null, settings, cb)
            }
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

    companion object {
        fun rssiQualityArabic(rssi: Int): String = when {
            rssi >= -62 -> "قوية جداً"
            rssi >= -76 -> "قوية"
            rssi >= -88 -> "متوسطة"
            else -> "ضعيفة"
        }
    }
}
