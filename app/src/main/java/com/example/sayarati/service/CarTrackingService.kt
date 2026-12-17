package com.example.sayarati.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.sayarati.MainActivity
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CloudClient
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.Keys
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Pt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

data class TrackingStatus(
    val gps: String = "ينتظر إشارة القمر الصناعي…",
    val net: String = "—",
    val bt: String = "—",
    val pos: Pt? = null
)

class CarTrackingService : Service() {

    companion object {
        const val TRAIL_FILE = "trail.jsonl"
        const val QUEUE_FILE = "queue.jsonl"
        private const val CHANNEL_ID = "sayarati_tracking"
        private const val NOTIF_ID = 888

        private val _status = MutableStateFlow(TrackingStatus())
        val status: StateFlow<TrackingStatus> = _status.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, CarTrackingService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CarTrackingService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var locationManager: LocationManager? = null
    private var ble: BleBeaconHelper? = null
    private var uploadJob: Job? = null
    private var watchdogJob: Job? = null

    @Volatile private var latest: Pt? = null
    @Volatile private var lastTrail: Pt? = null
    @Volatile private var latestSent = true
    @Volatile private var lastSentAt = 0L
    @Volatile private var lastFixAt = System.currentTimeMillis()
    @Volatile private var skipped = 0
    @Volatile private var netState = "—"
    @Volatile private var btState = "—"
    @Volatile private var gpsState = "ينتظر إشارة القمر الصناعي…"
    @Volatile private var lastBleAt = 0L

    private val locListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            onFix(loc)
        }
        @Deprecated("Deprecated in Android")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderDisabled(provider: String) {
            gpsState = "ما فيه صلاحية الموقع أو الـ GPS مطفي"
            emitStatus()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIF_ID, buildNotification("التتبع شغال"))
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ble = BleBeaconHelper(this)
        startListening()
        startUploadLoop()
        startWatchdog()
        emitStatus()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopListening()
        ble?.stopBroadcast()
        uploadJob?.cancel()
        watchdogJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(CHANNEL_ID, "تتبع سيارتي", NotificationManager.IMPORTANCE_LOW)
            nm?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("سيارتي")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun emitStatus() {
        _status.value = TrackingStatus(gps = gpsState, net = netState, bt = btState, pos = latest)
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification("النت: $netState • بلوتوث: $btState"))
    }

    @SuppressLint("MissingPermission")
    private fun startListening() {
        val lm = locationManager ?: return
        stopListening()
        val raw = AppPrefs.gpsRaw.value
        try {
            val providers = buildList {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
                if (!raw && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
                if (isEmpty()) add(LocationManager.GPS_PROVIDER)
            }
            for (p in providers) {
                lm.requestLocationUpdates(p, 1000L, 0f, locListener, Looper.getMainLooper())
            }
            // Seed with last known location if available
            val last = providers.firstNotNullOfOrNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            if (last != null && latest == null) onFix(last)
        } catch (_: SecurityException) {
            gpsState = "ما فيه صلاحية الموقع أو الـ GPS مطفي"
            emitStatus()
        } catch (_: Exception) {
            gpsState = "ما فيه صلاحية الموقع أو الـ GPS مطفي"
            emitStatus()
        }
    }

    private fun stopListening() {
        runCatching { locationManager?.removeUpdates(locListener) }
    }

    private fun onFix(loc: Location) {
        val now = System.currentTimeMillis()
        lastFixAt = now
        val prev = latest
        if (prev != null && skipped < 6) {
            val dt = (now - prev.t) / 1000.0
            val jump = GeoMath.meters(prev.lat, prev.lng, loc.latitude, loc.longitude)
            val weak = loc.accuracy > 80f && now - prev.t < 20_000L
            val impossible = dt > 0 && dt < 30 && jump / dt > 90.0 && loc.accuracy > 15f
            if (weak || impossible) {
                skipped++
                gpsState = "إشارة ضعيفة (دقة ${loc.accuracy.roundToInt()} م) — نتجاهل القراءة"
                emitStatus()
                return
            }
        }
        skipped = 0
        val moving = loc.speed > 1.0f
        val hdg = if (moving && loc.hasBearing()) (loc.bearing.roundToInt() % 360 + 360) % 360 else -1
        val spd = (loc.speed * 3.6f).roundToInt().coerceIn(0, 400)
        val p = Pt(loc.latitude, loc.longitude, now, spd = spd, acc = loc.accuracy.roundToInt(), hdg = hdg)
        val firstFix = latest == null
        latest = p
        latestSent = false
        gpsState = "متصل بالقمر الصناعي (دقة ${p.acc} م)"

        val shouldTrail = lastTrail == null || lastTrail!!.distanceTo(p) >= Keys.TRAIL_MIN_METERS
        if (shouldTrail) {
            lastTrail = p
            scope.launch {
                FileStore.append(TRAIL_FILE, p.toJson())
                FileStore.append(QUEUE_FILE, p.toJson())
            }
        }
        if (firstFix || now - lastBleAt >= 5000L) {
            lastBleAt = now
            val carId = AppPrefs.carId
            if (carId.isNotEmpty()) {
                btState = ble?.broadcast(carId, p.lat, p.lng) ?: "—"
            }
        }
        emitStatus()
    }

    private fun startWatchdog() {
        watchdogJob = scope.launch {
            while (isActive) {
                delay(10_000L)
                if (System.currentTimeMillis() - lastFixAt > 20_000L) {
                    lastFixAt = System.currentTimeMillis()
                    gpsState = "انقطع الاستقبال — نعيد تشغيل الـ GPS…"
                    emitStatus()
                    launch(Dispatchers.Main) { startListening() }
                }
            }
        }
    }

    private fun startUploadLoop() {
        uploadJob = scope.launch {
            while (isActive) {
                delay(Keys.MOVING_UPLOAD_SECONDS * 1000L)
                val carId = AppPrefs.carId
                val db = Keys.firebaseUrl
                if (!Keys.isSet(db) || carId.isEmpty()) {
                    netState = "Firebase غير مضبوط — ضيف الرابط من المزيد ← المفاتيح"
                    emitStatus()
                    continue
                }
                val cur = latest ?: continue
                val cloud = CloudClient(db, carId)
                val now = System.currentTimeMillis()
                val due = !latestSent || now - lastSentAt >= Keys.PARKED_HEARTBEAT_SECONDS * 1000L
                var ok = true
                if (due) {
                    val payload = cur.toJson().apply {
                        put("up", now)
                        put("name", AppPrefs.carName)
                    }
                    ok = cloud.putLast(payload)
                    if (ok) {
                        latestSent = true
                        lastSentAt = now
                    }
                }
                if (ok) {
                    val q = FileStore.readAll(QUEUE_FILE)
                    var i = 0
                    while (ok && i < q.size) {
                        val end = minOf(i + 200, q.size)
                        ok = cloud.patchTrail(q.subList(i, end))
                        if (ok) i = end
                    }
                    if (i > 0) FileStore.writeAll(QUEUE_FILE, q.subList(i, q.size))
                    val remaining = q.size - i
                    netState = if (ok) "متصل" else "مقطوع — يحفظ المسار ($remaining نقطة)"
                } else {
                    val q = FileStore.readAll(QUEUE_FILE)
                    netState = "مقطوع — يحفظ المسار (${q.size} نقطة)"
                }
                emitStatus()
            }
        }
    }
}
