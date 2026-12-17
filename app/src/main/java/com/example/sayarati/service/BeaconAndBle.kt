package com.example.sayarati.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import com.example.sayarati.data.Keys
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * 14-byte Sayarati BLE Beacon protocol:
 * [0..1] "SY"
 * [2..5] first 4 bytes of SHA-256(carId)
 * [6..9] lat * 1,000,000 (big-endian Int32)
 * [10..13] lng * 1,000,000 (big-endian Int32)
 */
object BeaconCodec {
    private fun tagOf(carId: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(carId.toByteArray(Charsets.UTF_8)).copyOfRange(0, 4)

    fun encode(carId: String, lat: Double, lng: Double): ByteArray {
        val buf = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
        buf.put(0x53.toByte()) // S
        buf.put(0x59.toByte()) // Y
        buf.put(tagOf(carId))
        buf.putInt((lat * 1e6).roundToInt())
        buf.putInt((lng * 1e6).roundToInt())
        return buf.array()
    }

    fun decode(data: ByteArray, carId: String): Pair<Double, Double>? {
        if (data.size < 14 || data[0] != 0x53.toByte() || data[1] != 0x59.toByte()) return null
        val tag = tagOf(carId)
        for (i in 0 until 4) {
            if (data[2 + i] != tag[i]) return null
        }
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val lat = buf.getInt(6) / 1e6
        val lng = buf.getInt(10) / 1e6
        return lat to lng
    }
}

class BleBeaconHelper(private val context: Context) {
    private var advCallback: AdvertiseCallback? = null
    private var scanCallback: ScanCallback? = null

    private fun adapter() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    @SuppressLint("MissingPermission")
    fun broadcast(carId: String, lat: Double, lng: Double): String {
        val bt = adapter() ?: return "الشاشة ما تدعم البث"
        if (!bt.isEnabled) return "البلوتوث مقفل — شغّله وأعطِ صلاحية «أجهزة قريبة»"
        val advertiser = bt.bluetoothLeAdvertiser ?: return "الشاشة ما تدعم البث"
        return runCatching {
            advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                .setConnectable(false)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .build()
            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addManufacturerData(Keys.BLE_MANUFACTURER_ID, BeaconCodec.encode(carId, lat, lng))
                .build()
            val cb = object : AdvertiseCallback() {}
            advCallback = cb
            advertiser.startAdvertising(settings, data, cb)
            "يبث"
        }.getOrElse { "البلوتوث مقفل — شغّله وأعطِ صلاحية «أجهزة قريبة»" }
    }

    @SuppressLint("MissingPermission")
    fun stopBroadcast() {
        val advertiser = adapter()?.bluetoothLeAdvertiser ?: return
        advCallback?.let { runCatching { advertiser.stopAdvertising(it) } }
        advCallback = null
    }

    @SuppressLint("MissingPermission")
    fun startScan(carId: String, onFound: (lat: Double, lng: Double, rssi: Int) -> Unit): String? {
        val bt = adapter() ?: return "الجهاز ما يدعم البلوتوث"
        if (!bt.isEnabled) return "شغّل البلوتوث في جوالك"
        val scanner = bt.bluetoothLeScanner ?: return "البلوتوث غير جاهز"
        stopScan()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val bytes = result.scanRecord?.getManufacturerSpecificData(Keys.BLE_MANUFACTURER_ID) ?: return
                val decoded = BeaconCodec.decode(bytes, carId) ?: return
                onFound(decoded.first, decoded.second, result.rssi)
            }
        }
        scanCallback = cb
        return runCatching {
            scanner.startScan(cb)
            null
        }.getOrElse { "تأكد من صلاحية البلوتوث" }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val scanner = adapter()?.bluetoothLeScanner ?: return
        scanCallback?.let { runCatching { scanner.stopScan(it) } }
        scanCallback = null
    }
}
