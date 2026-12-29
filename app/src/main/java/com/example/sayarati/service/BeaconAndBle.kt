package com.example.sayarati.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import androidx.annotation.RequiresApi
import com.example.sayarati.data.Keys
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.pow
import kotlin.math.roundToInt

data class MeshBeaconHit(
    val tagId: String,            // 20-char lowercase hex 80-bit cryptographic tag (or "ext_tag:..." for paired BLE Tag)
    val lat: Double,              // 0.0 if car has no GPS lock OR coords are encrypted for owner-only (helper supplies its own GPS)
    val lng: Double,
    val speedKmh: Int,
    val rssi: Int,
    val isLegacy: Boolean = false,
    val isExternalTag: Boolean = false,
    val deviceName: String = "",
    val deviceAddress: String = ""
)

data class DiscoveredBleTag(
    val address: String,
    val name: String,
    val tagType: String,          // "ibeacon", "findmy", "smarttag", "tile", "ble"
    val beaconKey: String,        // "ibeacon:<uuid>:<major>:<minor>" when iBeacon detected, else ""
    val rssi: Int,
    val lastSeenAt: Long
)

/**
 * 22-byte Sayarati Community Find-My Mesh BLE Protocol v2 ("AirTag / Moto Tag" style):
 * Fits inside a standard 31-byte BLE 4.0+ legacy advertisement packet AND BLE 5.0 Coded PHY Long-Range packets.
 * [0..1]   "S2" (0x53, 0x32)
 * [2..11]  10-byte (80-bit) SHA-256("sayarati_mesh_v2:" + key) — anonymous, unguessable, zero PII
 * [12..19] 8-byte coordinates (lat*1e6, lng*1e6 big-endian Int32) XOR-encrypted with SHA-256("sayarati_s2_coord_xor:" + key)[0..7]
 *          Only the car owner holding `key` can decrypt inner coords; passing community helpers read `tagId` and upload their own Helper GPS!
 * [20..21] speed in km/h (big-endian UInt16)
 */
object BeaconCodec {
    private const val APPLE_COMPANY_ID = 0x004C

    private fun meshBytes(key: String): ByteArray =
        MessageDigest.getInstance("SHA-256")
            .digest("sayarati_mesh_v2:$key".toByteArray(Charsets.UTF_8))
            .copyOfRange(0, 10)

    /** 8-byte domain-separated XOR keystream derived from SHA-256 of the pairing key (independent of public tagId). */
    private fun coordXorMask(key: String): ByteArray =
        MessageDigest.getInstance("SHA-256")
            .digest("sayarati_s2_coord_xor:$key".toByteArray(Charsets.UTF_8))
            .copyOfRange(0, 8)

    fun meshTagOf(key: String): String {
        if (key.isBlank()) return ""
        return meshBytes(key).joinToString("") { "%02x".format(it) }
    }

    private fun legacyTagOf(key: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)

    fun encode(key: String, lat: Double, lng: Double, speedKmh: Int = 0): ByteArray {
        val coordBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        coordBuf.putInt((lat * 1e6).roundToInt())
        coordBuf.putInt((lng * 1e6).roundToInt())
        val coordBytes = coordBuf.array()
        val mask = coordXorMask(key)
        for (i in 0 until 8) {
            coordBytes[i] = (coordBytes[i].toInt() xor mask[i].toInt()).toByte()
        }

        val buf = ByteBuffer.allocate(22).order(ByteOrder.BIG_ENDIAN)
        buf.put(0x53.toByte()) // S
        buf.put(0x32.toByte()) // 2
        buf.put(meshBytes(key))
        buf.put(coordBytes)
        buf.putShort(speedKmh.coerceIn(0, 400).toShort())
        return buf.array()
    }

    /**
     * Decode ANY passing Sayarati v2 community mesh beacon without breaking compatibility with S2 packets:
     * - If `ownKeys` contains the owner's key matching `tagId`, decrypts the 8-byte XOR-protected coordinates
     *   (with transparent fallback to legacy unencrypted S2 packets from older car head-unit builds).
     * - For passing strangers (`ownKeys` doesn't match), returns `lat = 0.0, lng = 0.0` so the helper device
     *   supplies its own Helper GPS alongside the anonymous `tagId` without ever seeing the owner's inner coordinates.
     */
    fun decodeAnyMesh(
        data: ByteArray,
        rssi: Int,
        ownKeys: List<String> = emptyList()
    ): MeshBeaconHit? {
        if (data.size < 22 || data[0] != 0x53.toByte() || data[1] != 0x32.toByte()) return null
        val tagHex = buildString(20) {
            for (i in 2 until 12) append("%02x".format(data[i]))
        }
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val spd = (buf.getShort(20).toInt() and 0xFFFF).coerceIn(0, 400)

        val matchedKey = ownKeys.firstOrNull { key ->
            key.isNotBlank() && meshTagOf(key) == tagHex
        }

        var lat = 0.0
        var lng = 0.0
        if (matchedKey != null) {
            val mask = coordXorMask(matchedKey)
            val decBytes = ByteArray(8)
            for (i in 0 until 8) {
                decBytes[i] = (data[12 + i].toInt() xor mask[i].toInt()).toByte()
            }
            val decBuf = ByteBuffer.wrap(decBytes).order(ByteOrder.BIG_ENDIAN)
            val decLat = decBuf.getInt(0) / 1e6
            val decLng = decBuf.getInt(4) / 1e6
            if (decLat in -90.0..90.0 && decLng in -180.0..180.0) {
                lat = decLat
                lng = decLng
            } else {
                // Transparent compatibility fallback for older unencrypted S2 packets
                val rawLat = buf.getInt(12) / 1e6
                val rawLng = buf.getInt(16) / 1e6
                if (rawLat in -90.0..90.0 && rawLng in -180.0..180.0) {
                    lat = rawLat
                    lng = rawLng
                }
            }
        }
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

    /** Parses standard Apple iBeacon manufacturer payload (0x004C: 0x02, 0x15, 16-byte UUID, 2-byte major, 2-byte minor). */
    fun parseIBeaconKey(appleData: ByteArray?): String? {
        if (appleData == null || appleData.size < 22) return null
        if (appleData[0] != 0x02.toByte() || appleData[1] != 0x15.toByte()) return null
        val uuidHex = buildString(36) {
            for (i in 2 until 18) {
                append("%02x".format(appleData[i]))
                if (i == 5 || i == 7 || i == 9 || i == 11) append('-')
            }
        }
        val major = ((appleData[18].toInt() and 0xFF) shl 8) or (appleData[19].toInt() and 0xFF)
        val minor = ((appleData[20].toInt() and 0xFF) shl 8) or (appleData[21].toInt() and 0xFF)
        return "ibeacon:$uuidHex:$major:$minor"
    }

    fun isAppleFindMy(appleData: ByteArray?): Boolean {
        if (appleData == null || appleData.size < 2) return false
        return appleData[0] == 0x12.toByte() && appleData[1] == 0x19.toByte()
    }

    fun extractAppleManufacturerData(result: ScanResult): ByteArray? =
        result.scanRecord?.getManufacturerSpecificData(APPLE_COMPANY_ID)
}

class BleBeaconHelper(private val context: Context) {
    private var advCallback: AdvertiseCallback? = null
    private var codedAdvCallback: Any? = null // AdvertisingSetCallback on API 26+
    private var scanCallback: ScanCallback? = null
    private var discoveryCallback: ScanCallback? = null

    @Volatile var isScanning: Boolean = false
        private set
    @Volatile var isDiscoveringTags: Boolean = false
        private set
    @Volatile var isAdvertising: Boolean = false
        private set
    @Volatile var isLongRangeAdvertising: Boolean = false
        private set
    @Volatile private var lastAdvPayload: ByteArray? = null
    @Volatile private var lastAdvHighRate: Boolean = false
    @Volatile private var lastAdvStartedAtMs: Long = 0L

    private fun adapter(): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun isBluetoothReady(): Boolean {
        val bt = adapter() ?: return false
        return runCatching { bt.isEnabled }.getOrDefault(false)
    }

    fun isLongRangeSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val bt = adapter() ?: return false
        return runCatching { bt.isLeCodedPhySupported }.getOrDefault(false)
    }

    /**
     * Dual-PHY BLE broadcaster:
     * 1. Always broadcasts standard Legacy 1M PHY (BLE 4.0+) at `ADVERTISE_TX_POWER_HIGH` for universal phone compatibility.
     * 2. On Android 8+ (API 26+) when `adapter.isLeCodedPhySupported` is true, simultaneously starts a second
     *    Extended `AdvertisingSet` using `PHY_LE_CODED` + `TX_POWER_HIGH` (`setLegacyMode(false)`) for 2x–4x Long Range!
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
            isLongRangeAdvertising = false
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
            return if (isLongRangeAdvertising) "يبث (مدى طويل)" else "يبث"
        }

        return runCatching {
            advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
            stopCodedAdvertisingInternal(advertiser)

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
                    android.util.Log.w("BleBeaconHelper", "BLE legacy advertise failed (code=$errorCode)")
                }
            }
            advCallback = cb
            advertiser.startAdvertising(settings, data, cb)
            isAdvertising = true
            lastAdvPayload = payload
            lastAdvHighRate = highRate
            lastAdvStartedAtMs = now

            // Dual Broadcast: start second Long-Range Coded PHY AdvertisingSet on API 26+ when hardware supports it
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && runCatching { bt.isLeCodedPhySupported }.getOrDefault(false)) {
                startCodedAdvertisingApi26(advertiser, data, highRate)
            }
            if (isLongRangeAdvertising) "يبث (مدى طويل)" else "يبث"
        }.getOrElse {
            isAdvertising = false
            isLongRangeAdvertising = false
            "فعّل البلوتوث وصلاحية الأجهزة القريبة"
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @SuppressLint("MissingPermission")
    private fun startCodedAdvertisingApi26(
        advertiser: android.bluetooth.le.BluetoothLeAdvertiser,
        data: AdvertiseData,
        highRate: Boolean
    ) {
        runCatching {
            val params = AdvertisingSetParameters.Builder()
                .setLegacyMode(false)
                .setConnectable(false)
                .setScannable(false)
                .setPrimaryPhy(BluetoothDevice.PHY_LE_CODED)
                .setSecondaryPhy(BluetoothDevice.PHY_LE_CODED)
                .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH)
                .setInterval(
                    if (highRate) AdvertisingSetParameters.INTERVAL_LOW
                    else AdvertisingSetParameters.INTERVAL_MEDIUM
                )
                .build()
            val setCb = object : AdvertisingSetCallback() {
                override fun onAdvertisingSetStarted(
                    advertisingSet: AdvertisingSet?,
                    txPower: Int,
                    status: Int
                ) {
                    isLongRangeAdvertising = (status == ADVERTISE_SUCCESS)
                    if (status != ADVERTISE_SUCCESS) {
                        android.util.Log.w("BleBeaconHelper", "BLE Coded PHY advertise failed (status=$status)")
                    }
                }

                override fun onAdvertisingSetStopped(advertisingSet: AdvertisingSet?) {
                    isLongRangeAdvertising = false
                }
            }
            codedAdvCallback = setCb
            advertiser.startAdvertisingSet(params, data, null, null, null, setCb)
            isLongRangeAdvertising = true
        }.onFailure {
            isLongRangeAdvertising = false
            codedAdvCallback = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopCodedAdvertisingInternal(advertiser: android.bluetooth.le.BluetoothLeAdvertiser?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && advertiser != null) {
            (codedAdvCallback as? AdvertisingSetCallback)?.let { cb ->
                runCatching { advertiser.stopAdvertisingSet(cb) }
            }
        }
        codedAdvCallback = null
        isLongRangeAdvertising = false
    }

    @SuppressLint("MissingPermission")
    fun stopBroadcast() {
        isAdvertising = false
        isLongRangeAdvertising = false
        lastAdvPayload = null
        val advertiser = runCatching { adapter()?.bluetoothLeAdvertiser }.getOrNull() ?: return
        advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
        advCallback = null
        stopCodedAdvertisingInternal(advertiser)
    }

    /**
     * Scans for:
     * 1. User's own car beacons (decrypts XOR-protected S2 coords using `ownKeys` + supports legacy v1)
     * 2. Anonymous Sayarati community mesh beacons (returns `lat=0, lng=0` so helper supplies Helper GPS)
     * 3. Optional paired external BLE Tag (iBeacon / Air-style tag) via MAC address or iBeacon UUID:Major:Minor
     *
     * On API 26+, enables `setLegacy(false)` and `setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)` to capture
     * BOTH standard Legacy 1M PHY and Long-Range BLE 5.0 Coded PHY advertisements simultaneously.
     */
    @SuppressLint("MissingPermission")
    fun startMeshScan(
        ownKeys: List<String>,
        lowLatency: Boolean = false,
        pairedTagAddress: String = "",
        pairedTagKey: String = "",
        pairedTagName: String = "",
        onHit: (MeshBeaconHit) -> Unit
    ): String? {
        val bt = adapter() ?: return "الجهاز ما يدعم البلوتوث"
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) return "شغّل البلوتوث في جهازك"
        val scanner = runCatching { bt.bluetoothLeScanner }.getOrNull() ?: return "البلوتوث غير جاهز"
        stopScan()
        val cleanKeys = ownKeys.filter { it.isNotBlank() }.distinct()
        val normTagAddr = pairedTagAddress.trim().uppercase()
        val normTagKey = pairedTagKey.trim().lowercase()

        fun dispatchResult(result: ScanResult) {
            // 1. Sayarati S2 / legacy SY manufacturer packet
            val bytes = result.scanRecord?.getManufacturerSpecificData(Keys.BLE_MANUFACTURER_ID)
            if (bytes != null) {
                val hit = BeaconCodec.decodeAnyMesh(bytes, result.rssi, cleanKeys)
                    ?: BeaconCodec.decodeLegacy(bytes, cleanKeys, result.rssi)
                if (hit != null) {
                    onHit(hit)
                    return
                }
            }

            // 2. Paired External BLE Tag (iBeacon / Air-style tag) fallback for RSSI proximity radar even when car screen is OFF
            if (normTagAddr.isNotEmpty() || normTagKey.isNotEmpty()) {
                val devAddr = runCatching { result.device?.address?.uppercase() }.getOrNull().orEmpty()
                val ibKey = BeaconCodec.parseIBeaconKey(BeaconCodec.extractAppleManufacturerData(result))?.lowercase().orEmpty()
                val matchedByAddr = normTagAddr.isNotEmpty() && devAddr == normTagAddr
                val matchedByKey = normTagKey.isNotEmpty() && ibKey == normTagKey
                if (matchedByAddr || matchedByKey) {
                    val devName = pairedTagName.ifBlank {
                        runCatching { result.scanRecord?.deviceName ?: result.device?.name }.getOrNull().orEmpty()
                            .ifBlank { "قطعة التتبع" }
                    }
                    onHit(
                        MeshBeaconHit(
                            tagId = "ext_tag:${normTagKey.ifBlank { normTagAddr }}",
                            lat = 0.0,
                            lng = 0.0,
                            speedKmh = 0,
                            rssi = result.rssi,
                            isLegacy = false,
                            isExternalTag = true,
                            deviceName = devName,
                            deviceAddress = devAddr
                        )
                    )
                }
            }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            settingsBuilder
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settingsBuilder
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
        }
        val settings = settingsBuilder.build()

        // Hardware ScanFilters bypass Samsung One UI unfiltered throttling while matching Sayarati + paired BLE Tag
        val filters = mutableListOf(
            ScanFilter.Builder()
                .setManufacturerData(Keys.BLE_MANUFACTURER_ID, byteArrayOf(), byteArrayOf())
                .build()
        )
        if (normTagAddr.isNotEmpty() && BluetoothAdapter.checkBluetoothAddress(normTagAddr)) {
            filters.add(ScanFilter.Builder().setDeviceAddress(normTagAddr).build())
        }
        if (normTagKey.startsWith("ibeacon:")) {
            filters.add(
                ScanFilter.Builder()
                    .setManufacturerData(0x004C, byteArrayOf(0x02, 0x15), byteArrayOf(0xFF.toByte(), 0xFF.toByte()))
                    .build()
            )
        }

        return runCatching {
            try {
                scanner.startScan(filters, settings, cb)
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

    /**
     * Scans nearby BLE devices (iBeacons, AirTags/Find-My, SmartTags, Tile, Moto Tag, generic BLE trackers)
     * so the user can pick and pair a hidden BLE tag inside their car.
     */
    @SuppressLint("MissingPermission")
    fun startNearbyTagDiscovery(onDevice: (DiscoveredBleTag) -> Unit): String? {
        val bt = adapter() ?: return "الجهاز ما يدعم البلوتوث"
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) return "شغّل البلوتوث أولاً للبحث عن القطعة"
        val scanner = runCatching { bt.bluetoothLeScanner }.getOrNull() ?: return "البلوتوث غير جاهز"
        stopNearbyTagDiscovery()

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                parseDiscoveredTag(result)?.let(onDevice)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { r -> parseDiscoveredTag(r)?.let(onDevice) }
            }

            override fun onScanFailed(errorCode: Int) {
                isDiscoveringTags = false
            }
        }
        discoveryCallback = cb

        val settingsBuilder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            settingsBuilder
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settingsBuilder
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
        }

        return runCatching {
            scanner.startScan(null, settingsBuilder.build(), cb)
            isDiscoveringTags = true
            null
        }.getOrElse {
            discoveryCallback = null
            isDiscoveringTags = false
            "تأكد من منح صلاحية الأجهزة القريبة (البلوتوث)"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopNearbyTagDiscovery() {
        isDiscoveringTags = false
        val scanner = runCatching { adapter()?.bluetoothLeScanner }.getOrNull() ?: return
        discoveryCallback?.let { runCatching { scanner.stopScan(it) } }
        discoveryCallback = null
    }

    @SuppressLint("MissingPermission")
    private fun parseDiscoveredTag(result: ScanResult): DiscoveredBleTag? {
        val addr = runCatching { result.device?.address?.uppercase() }.getOrNull().orEmpty()
        if (addr.isBlank()) return null
        val rec = result.scanRecord
        val rawName = runCatching { rec?.deviceName ?: result.device?.name }.getOrNull()?.trim().orEmpty()
        val appleData = BeaconCodec.extractAppleManufacturerData(result)
        val ibeaconKey = BeaconCodec.parseIBeaconKey(appleData)
        val serviceUuids = rec?.serviceUuids.orEmpty().map { it.uuid.toString().uppercase() }
        val serviceDataKeys = mutableListOf<String>()
        rec?.serviceData?.keys?.forEach { pUuid: ParcelUuid ->
            serviceDataKeys.add(pUuid.uuid.toString().uppercase())
        }
        val allUuids = serviceUuids + serviceDataKeys

        val (tagType, fallbackLabel) = when {
            ibeaconKey != null -> "ibeacon" to "قطعة iBeacon"
            BeaconCodec.isAppleFindMy(appleData) -> "findmy" to "قطعة AirTag / Find My"
            allUuids.any { it.startsWith("0000FD5A") } -> "smarttag" to "Samsung SmartTag"
            allUuids.any { it.startsWith("0000FEED") } -> "tile" to "Tile Tracker"
            allUuids.any { it.startsWith("0000FEAA") || it.startsWith("0000FE2C") } -> "findmy" to "قطعة Find Hub / Eddystone"
            rec?.getManufacturerSpecificData(Keys.BLE_MANUFACTURER_ID) != null -> return null // Skip Sayarati's own car beacons
            else -> "ble" to "جهاز بلوتوث (${addr.takeLast(5)})"
        }

        // Filter out ultra-weak background noise without a name or tracker signature
        if (rawName.isBlank() && tagType == "ble" && result.rssi < -86) return null

        return DiscoveredBleTag(
            address = addr,
            name = rawName.ifBlank { fallbackLabel },
            tagType = tagType,
            beaconKey = ibeaconKey.orEmpty(),
            rssi = result.rssi,
            lastSeenAt = System.currentTimeMillis()
        )
    }

    companion object {
        fun rssiQualityArabic(rssi: Int): String = when {
            rssi >= -62 -> "قوية جداً"
            rssi >= -76 -> "قوية"
            rssi >= -88 -> "متوسطة"
            else -> "ضعيفة"
        }

        /** Smooth approximate distance in meters from BLE RSSI using standard log-distance path loss (txPower = -59 dBm, n = 2.4). */
        fun estimateDistanceMeters(rssi: Int, txPowerDbm: Int = -59): Double {
            if (rssi >= 0) return 0.5
            val ratio = (txPowerDbm - rssi) / (10.0 * 2.4)
            return 10.0.pow(ratio).coerceIn(0.4, 80.0)
        }

        fun proximityCueArabic(rssi: Int): String = when {
            rssi >= -55 -> "ملاصق للسيارة تماماً"
            rssi >= -67 -> "قريب جداً (1 – 4 م)"
            rssi >= -78 -> "قريب منك (4 – 12 م)"
            rssi >= -88 -> "في الجوار (12 – 25 م)"
            else -> "إشارة بعيدة — اقترب أكثر"
        }
    }
}
