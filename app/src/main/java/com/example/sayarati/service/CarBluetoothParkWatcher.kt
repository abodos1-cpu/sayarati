package com.example.sayarati.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.sayarati.MainActivity
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.ParkingSpotRecord

/**
 * Dynamically registered Bluetooth disconnect watcher for Zero-Effort Smart Parking.
 * When the driver turns off their car and car Bluetooth disconnects, automatically saves the
 * current GPS coordinates as the active parking spot and posts a gentle silent notification
 * inviting the driver to snap a quick photo or record the floor/pillar.
 */
class CarBluetoothParkWatcher(
    private val context: Context,
    private val latestLocationProvider: () -> Pair<Double, Double>?,
    private val onAutoParked: (ParkingSpotRecord) -> Unit
) {
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent?) {
            if (intent?.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
            if (!AppPrefs.autoParkOnBtDisconnect.value) return
            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val (deviceName, isCarAudio) = inspectBluetoothDevice(ctx, device)
            if (!isCarAudio) return
            val loc = latestLocationProvider() ?: return
            val spot = ParkingSpotRecord(
                lat = loc.first,
                lng = loc.second,
                savedAtMs = System.currentTimeMillis(),
                btDeviceName = deviceName,
                autoSaved = true
            )
            AppPrefs.saveParkingSpot(spot)
            postSilentParkingNotification(ctx, deviceName)
            onAutoParked(spot)
        }
    }

    fun register() {
        if (registered) return
        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        runCatching {
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            registered = true
        }
    }

    fun unregister() {
        if (!registered) return
        runCatching { context.applicationContext.unregisterReceiver(receiver) }
        registered = false
    }

    private fun inspectBluetoothDevice(ctx: Context, device: BluetoothDevice?): Pair<String, Boolean> {
        if (device == null) return "" to false
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            // Cannot inspect name/class without BLUETOOTH_CONNECT on Android 12+; skip safely.
            return "" to false
        }
        val name = runCatching { device.name.orEmpty() }.getOrDefault("")
        val btClass = runCatching { device.bluetoothClass }.getOrNull()
        val major = btClass?.majorDeviceClass
        val minor = btClass?.deviceClass
        val lower = name.lowercase()
        val looksLikeCar = minor == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
            minor == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE ||
            major == BluetoothClass.Device.Major.AUDIO_VIDEO ||
            listOf("car", "auto", "haval", "toyota", "lexus", "gmc", "ford", "kia", "hyundai", "nissan", "mazda", "honda", "bmw", "mercedes", "audi", "chevy", "jeep", "dodge", "changan", "geely", "mg", "byd", "tank", "sync", "uconnect", "carplay", "my car", "سيار")
                .any { lower.contains(it) }
        return name.ifBlank { "بلوتوث السيارة" } to looksLikeCar
    }

    companion object {
        private const val CHANNEL_PARKING = "sayarati_smart_parking"
        private const val NOTIF_PARKING_ID = 9205

        fun postSilentParkingNotification(context: Context, deviceName: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL_PARKING) == null) {
                val ch = NotificationChannel(
                    CHANNEL_PARKING,
                    "حفظ موقف السيارة تلقائياً",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
                nm.createNotificationChannel(ch)
            }
            val pi = PendingIntent.getActivity(
                context,
                NOTIF_PARKING_ID,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val body = if (deviceName.isNotBlank()) {
                "فُصل بلوتوث ($deviceName) — اضغط لإضافة صورة الموقف أو رقم الدور والعمود."
            } else {
                "تم حفظ إحداثيات موقفك — اضغط لإضافة صورة أو رقم العمود."
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_PARKING)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("🅿️ تم حفظ موقف سيارتك تلقائياً")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setSilent(true)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            runCatching { nm.notify(NOTIF_PARKING_ID, notif) }
        }
    }
}
