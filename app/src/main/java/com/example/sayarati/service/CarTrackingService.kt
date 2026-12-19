package com.example.sayarati.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.sayarati.MainActivity
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CloudClient
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.Keys
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Pt
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class TrackingStatus(
    val gps: String = "ينتظر إشارة القمر الصناعي…",
    val net: String = "—",
    val bt: String = "—",
    val pos: Pt? = null,
    val ignition: String = "on"
) {
    val netOk: Boolean get() = net == "متصل"
    val btOk: Boolean get() = bt == "يبث"
    val channelLabel: String
        get() = when {
            netOk && btOk -> "☁️ نت مباشر + 🌐 شبكة سيارتي"
            netOk -> "☁️ نت مباشر (كل ثانية)"
            btOk -> "🌐 بث شبكة سيارتي"
            else -> "💾 حفظ محلي"
        }
}

class CarTrackingService : Service() {

    companion object {
        const val TRAIL_FILE = "trail.jsonl"
        const val QUEUE_FILE = "queue.jsonl"
        const val MESH_QUEUE_FILE = "mesh_queue.jsonl"
        const val ACTION_POWER_ON = "com.example.sayarati.action.CAR_POWER_ON"
        const val ACTION_POWER_OFF = "com.example.sayarati.action.CAR_POWER_OFF"
        private const val CHANNEL_ID = "sayarati_tracking"
        private const val NOTIF_ID = 888

        private val _status = MutableStateFlow(TrackingStatus())
        val status: StateFlow<TrackingStatus> = _status.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, CarTrackingService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun startWithEvent(context: Context, action: String) {
            val intent = Intent(context, CarTrackingService::class.java).apply { this.action = action }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CarTrackingService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var locationManager: LocationManager? = null
    private var ble: BleBeaconHelper? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var liveUploadJob: Job? = null
    private var queueFlushJob: Job? = null
    private var watchdogJob: Job? = null

    private val fsRepo by lazy { SayaratiFirestoreRepository(this) }
    private val meshRelayedAt = ConcurrentHashMap<String, Long>()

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
    @Volatile private var lastProvider: String = ""

    // Ignition & Parking Security Telemetry
    @Volatile private var ignitionState: String = "on"
    @Volatile private var engineStartedAt: Long = System.currentTimeMillis()
    @Volatile private var parkedAt: Long = 0L
    @Volatile private var motionAlertAt: Long = 0L
    @Volatile private var parkedAnchor: Pt? = null

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> handlePowerOn()
                Intent.ACTION_POWER_DISCONNECTED,
                Intent.ACTION_SHUTDOWN -> handlePowerOff()
                Intent.ACTION_SCREEN_OFF -> {
                    // Flush current location right as head unit sleeps
                    latestSent = false
                    scope.launch { pushLiveStateNow(force = true) }
                }
            }
        }
    }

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

    private fun handlePowerOn() {
        val now = System.currentTimeMillis()
        ignitionState = "on"
        engineStartedAt = now
        parkedAnchor = null
        latestSent = false
        emitStatus()
        scope.launch { pushLiveStateNow(force = true) }
    }

    private fun handlePowerOff() {
        val now = System.currentTimeMillis()
        ignitionState = "off"
        parkedAt = now
        parkedAnchor = latest
        latestSent = false
        latest?.let { cur ->
            btState = ble?.broadcast(ownBeaconKey(), cur.lat, cur.lng, 0) ?: btState
        }
        emitStatus()
        scope.launch { pushLiveStateNow(force = true) }
    }

    private fun detectInitialPowerConnected(): Boolean {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val status = runCatching { registerReceiver(null, filter) }.getOrNull() ?: return true
        val plugged = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        return plugged != 0
    }

    private fun ownBeaconKey(): String =
        Firebase.auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: AppPrefs.ensureCarId()

    private fun ownMeshTags(): Set<String> = listOfNotNull(
        Firebase.auth.currentUser?.uid,
        AppPrefs.carId
    ).map { BeaconCodec.meshTagOf(it) }.filter { it.isNotBlank() }.toSet()

    private fun ensureMeshScanner() {
        val helper = ble ?: return
        if (!AppPrefs.meshEnabled.value) {
            if (helper.isScanning) helper.stopScan()
            return
        }
        if (helper.isScanning || !helper.isBluetoothReady()) return
        helper.startMeshScan(ownKeys = emptyList(), lowLatency = false) { hit ->
            if (hit.isLegacy) return@startMeshScan
            if (hit.tagId in ownMeshTags()) return@startMeshScan
            onForeignMeshBeacon(hit)
        }
    }

    private fun onForeignMeshBeacon(hit: MeshBeaconHit) {
        val now = System.currentTimeMillis()
        val last = meshRelayedAt[hit.tagId] ?: 0L
        if (now - last < 180_000L) return
        val hasCarCoords = hit.lat != 0.0 || hit.lng != 0.0
        val lat = if (hasCarCoords) hit.lat else latest?.lat ?: return
        val lng = if (hasCarCoords) hit.lng else latest?.lng ?: return
        meshRelayedAt[hit.tagId] = now
        scope.launch {
            val uid = Firebase.auth.currentUser?.uid
            val sent = if (!uid.isNullOrBlank()) {
                fsRepo.reportMeshSighting(hit.tagId, lat, lng, hit.speedKmh, hit.rssi, now).isSuccess
            } else {
                false
            }
            if (!sent) {
                val row = JSONObject().apply {
                    put("tagId", hit.tagId)
                    put("lat", lat)
                    put("lng", lng)
                    put("spd", hit.speedKmh)
                    put("rssi", hit.rssi)
                    put("reportedAt", now)
                }
                FileStore.append(MESH_QUEUE_FILE, row)
            }
            AppPrefs.incrementMeshHelped()
        }
    }

    private suspend fun flushMeshQueue() {
        if (Firebase.auth.currentUser?.uid.isNullOrBlank()) return
        val rows = FileStore.readAll(MESH_QUEUE_FILE)
        if (rows.isEmpty()) return
        var uploaded = 0
        for (row in rows.take(20)) {
            val tagId = row.optString("tagId", "")
            if (tagId.length != 20) {
                uploaded++
                continue
            }
            val r = fsRepo.reportMeshSighting(
                tagId = tagId,
                lat = row.optDouble("lat", 0.0),
                lng = row.optDouble("lng", 0.0),
                spd = row.optInt("spd", 0),
                rssi = row.optInt("rssi", -75),
                reportedAt = row.optLong("reportedAt", System.currentTimeMillis())
            )
            if (r.isSuccess) uploaded++ else break
        }
        if (uploaded > 0) FileStore.writeAll(MESH_QUEUE_FILE, rows.drop(uploaded))
    }

    @SuppressLint("WakelockTimeout")
    override fun onCreate() {
        super.onCreate()
        runCatching { AppPrefs.init(applicationContext) }
        createChannel()
        startForeground(NOTIF_ID, buildNotification("تتبع مباشر كل ثانية وشبكة سيارتي شغالين"))

        // Keep CPU awake so Android car head units don't freeze GPS/upload while app is in background
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Sayarati::CarLiveTracking")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        ignitionState = if (detectInitialPowerConnected()) "on" else "off"
        engineStartedAt = System.currentTimeMillis()

        val pFilter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SHUTDOWN)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(powerReceiver, pFilter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(powerReceiver, pFilter)
            }
        }

        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ble = BleBeaconHelper(this)
        // Broadcast immediately even before GPS lock
        btState = ble?.broadcast(ownBeaconKey(), 0.0, 0.0, 0) ?: "—"
        lastBleAt = System.currentTimeMillis()
        ensureMeshScanner()
        startListening()
        scope.launch {
            var first = true
            AppPrefs.gpsRaw.collect {
                if (first) {
                    first = false
                } else {
                    launch(Dispatchers.Main) { startListening() }
                }
            }
        }
        scope.launch {
            AppPrefs.meshEnabled.collect {
                ensureMeshScanner()
            }
        }
        startLiveUploadLoop()
        startQueueFlushLoop()
        startWatchdog()
        emitStatus()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_POWER_ON -> handlePowerOn()
            ACTION_POWER_OFF -> handlePowerOff()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep tracking alive in background even if the user swipes the app away on the car screen
        latestSent = false
        scope.launch { pushLiveStateNow(force = true) }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(powerReceiver) }
        stopListening()
        ble?.stopBroadcast()
        ble?.stopScan()
        liveUploadJob?.cancel()
        queueFlushJob?.cancel()
        watchdogJob?.cancel()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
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
            .setContentTitle("سيارتي • تتبع مباشر")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun emitStatus() {
        _status.value = TrackingStatus(
            gps = gpsState,
            net = netState,
            bt = btState,
            pos = latest,
            ignition = ignitionState
        )
        val igAr = if (ignitionState == "on") "شغالة" else "متوقفة"
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification("السيارة $igAr • النت: $netState • بلوتوث: $btState"))
    }

    @SuppressLint("MissingPermission")
    private fun startListening() {
        val lm = locationManager ?: return
        stopListening()
        val raw = AppPrefs.gpsRaw.value
        try {
            val allProviders = runCatching { lm.allProviders }.getOrDefault(emptyList())
            val hasFused = Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in allProviders
            val hasGps = LocationManager.GPS_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val hasNet = LocationManager.NETWORK_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

            if (hasGps) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener, Looper.getMainLooper())
            }
            if (!raw) {
                if (hasFused && Build.VERSION.SDK_INT >= 31) {
                    val req = LocationRequest.Builder(1000L)
                        .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(500L)
                        .setMinUpdateDistanceMeters(0f)
                        .build()
                    lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, req, mainExecutor, locListener)
                } else if (hasNet) {
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 0f, locListener, Looper.getMainLooper())
                }
            }
            if (!hasGps && !hasFused && !hasNet) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener, Looper.getMainLooper())
            }

            // Seed immediately from fresh last-known fix so position uploads on boot/startup right away
            val seedCandidates = buildList {
                if (hasGps) runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()?.let(::add)
                if (!raw && hasFused && Build.VERSION.SDK_INT >= 31) {
                    runCatching { lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER) }.getOrNull()?.let(::add)
                }
                if (!raw && hasNet) {
                    runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()?.let(::add)
                }
            }
            val nowNano = SystemClock.elapsedRealtimeNanos()
            val freshSeed = seedCandidates
                .filter { loc ->
                    val ageSec = (nowNano - loc.elapsedRealtimeNanos) / 1_000_000_000.0
                    ageSec in 0.0..300.0 && loc.accuracy in 0.1f..120f
                }
                .minByOrNull { it.accuracy }
            if (freshSeed != null && latest == null) {
                onFix(freshSeed)
            }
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
        val fixAgeSec = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000_000.0
        if (fixAgeSec > 35.0 && latest != null) return

        val prov = loc.provider ?: ""
        val prev = latest
        // Prefer GPS/Fused over coarse network fixes when recent
        if (prov == LocationManager.NETWORK_PROVIDER && prev != null &&
            (lastProvider == LocationManager.GPS_PROVIDER || lastProvider == LocationManager.FUSED_PROVIDER) &&
            now - prev.t < 15_000L && loc.accuracy > prev.acc + 15
        ) {
            return
        }

        if (prev == null && loc.accuracy > 180f && prov == LocationManager.NETWORK_PROVIDER) {
            gpsState = "جاري تحسين دقة الموقع (${loc.accuracy.roundToInt()} م)…"
            emitStatus()
            return
        }

        if (prev != null && skipped < 4) {
            val dt = (now - prev.t) / 1000.0
            val jump = GeoMath.meters(prev.lat, prev.lng, loc.latitude, loc.longitude)
            val weak = loc.accuracy > 95f && now - prev.t < 15_000L && loc.accuracy > prev.acc * 2.0f
            val impossible = dt > 0 && dt < 20 && jump / dt > 95.0 && loc.accuracy > 25f
            if (weak || impossible) {
                skipped++
                return
            }
        }

        lastFixAt = now
        skipped = 0
        lastProvider = prov

        // Light stationary jitter filter only when truly parked (< 0.5 m/s and < 5m drift)
        val useLat: Double
        val useLng: Double
        if (prev != null && loc.speed < 0.5f) {
            val jump = GeoMath.meters(prev.lat, prev.lng, loc.latitude, loc.longitude)
            val jitterThresh = minOf(8.0, maxOf(4.5, loc.accuracy.toDouble() * 0.45))
            if (jump < jitterThresh && loc.accuracy >= prev.acc) {
                useLat = prev.lat
                useLng = prev.lng
            } else {
                useLat = loc.latitude
                useLng = loc.longitude
            }
        } else {
            useLat = loc.latitude
            useLng = loc.longitude
        }

        val moving = loc.speed > 0.8f
        val hdg = when {
            moving && loc.hasBearing() -> (loc.bearing.roundToInt() % 360 + 360) % 360
            prev != null && GeoMath.meters(prev.lat, prev.lng, useLat, useLng) > 4.0 ->
                (GeoMath.bearing(prev.lat, prev.lng, useLat, useLng).roundToInt() % 360 + 360) % 360
            prev != null -> prev.hdg
            else -> -1
        }
        val spd = (loc.speed * 3.6f).roundToInt().coerceIn(0, 400)
        val p = Pt(useLat, useLng, now, spd = spd, acc = loc.accuracy.roundToInt(), hdg = hdg)
        val firstFix = latest == null
        latest = p
        latestSent = false

        // Detect unauthorized towing/movement while car ignition is OFF (in sleep/standby mode)
        if (ignitionState == "off") {
            val anchor = parkedAnchor
            if (anchor == null) {
                parkedAnchor = p
            } else {
                val moved = GeoMath.meters(anchor.lat, anchor.lng, p.lat, p.lng)
                if (moved > 25.0 || spd >= 5) {
                    motionAlertAt = now
                }
            }
        }

        val srcLabel = if (prov == LocationManager.GPS_PROVIDER) "الأقمار الصناعية" else "GPS عالي الدقة"
        gpsState = "متصل ($srcLabel • دقة ${p.acc} م)"

        val shouldTrail = lastTrail == null || lastTrail!!.distanceTo(p) >= Keys.TRAIL_MIN_METERS
        if (shouldTrail) {
            lastTrail = p
            scope.launch {
                FileStore.append(TRAIL_FILE, p.toJson())
                FileStore.append(QUEUE_FILE, p.toJson())
            }
        }
        if (firstFix || now - lastBleAt >= 3000L) {
            lastBleAt = now
            btState = ble?.broadcast(ownBeaconKey(), p.lat, p.lng, p.spd) ?: "—"
        }
        emitStatus()
    }

    private fun startWatchdog() {
        watchdogJob = scope.launch {
            while (isActive) {
                delay(10_000L)
                if (System.currentTimeMillis() - lastFixAt > 18_000L) {
                    lastFixAt = System.currentTimeMillis()
                    gpsState = "انقطع الاستقبال — نعيد تشغيل الـ GPS…"
                    emitStatus()
                    launch(Dispatchers.Main) { startListening() }
                }
            }
        }
    }

    /**
     * Dedicated 1-second live position upload loop — never blocked by historical trail uploads!
     */
    private fun startLiveUploadLoop() {
        liveUploadJob = scope.launch {
            while (isActive) {
                pushLiveStateNow(force = false)
                delay(Keys.MOVING_UPLOAD_SECONDS * 1000L)
            }
        }
    }

    private suspend fun pushLiveStateNow(force: Boolean) {
        val now = System.currentTimeMillis()
        val cur = latest
        // Keep BLE beacon refreshed even when parked
        if (now - lastBleAt >= 8_000L || btState != "يبث") {
            lastBleAt = now
            btState = ble?.broadcast(ownBeaconKey(), cur?.lat ?: 0.0, cur?.lng ?: 0.0, cur?.spd ?: 0) ?: "—"
        }
        if (cur == null) return

        val due = force || !latestSent || (now - lastSentAt >= Keys.PARKED_HEARTBEAT_SECONDS * 1000L)
        if (!due) return

        val uid = Firebase.auth.currentUser?.uid
        if (!uid.isNullOrBlank()) {
            val res = fsRepo.upsertCarState(
                carName = AppPrefs.carName,
                lat = cur.lat,
                lng = cur.lng,
                spd = cur.spd,
                acc = cur.acc,
                hdg = cur.hdg,
                recordedAt = cur.t,
                ignition = ignitionState,
                engineStartedAt = engineStartedAt,
                parkedAt = parkedAt,
                motionAlertAt = motionAlertAt
            )
            if (res.isSuccess) {
                latestSent = true
                lastSentAt = now
                netState = "متصل"
            } else {
                val qSize = FileStore.readAll(QUEUE_FILE).size
                netState = "مقطوع — يحفظ محلياً ($qSize نقطة)"
            }
            emitStatus()
            return
        }

        // Optional custom Firebase RTDB URL fallback
        val carId = AppPrefs.carId
        val db = Keys.firebaseUrl
        if (!Keys.isSet(db) || carId.isEmpty()) {
            netState = "محلي — سجّل الدخول للمزامنة السحابية"
            emitStatus()
            return
        }
        val cloud = CloudClient(db, carId)
        val payload = cur.toJson().apply {
            put("up", now)
            put("name", AppPrefs.carName)
            put("ignition", ignitionState)
            put("engineStartedAt", engineStartedAt)
            put("parkedAt", parkedAt)
            put("motionAlertAt", motionAlertAt)
        }
        val ok = cloud.putLast(payload)
        if (ok) {
            latestSent = true
            lastSentAt = now
            netState = "متصل"
        } else {
            val qSize = FileStore.readAll(QUEUE_FILE).size
            netState = "مقطوع — يحفظ محلياً ($qSize نقطة)"
        }
        emitStatus()
    }

    /**
     * Separate background queue flusher for trail breadcrumbs & community mesh sightings.
     */
    private fun startQueueFlushLoop() {
        queueFlushJob = scope.launch {
            while (isActive) {
                delay(8_000L)
                ensureMeshScanner()
                flushMeshQueue()

                val uid = Firebase.auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    val q = FileStore.readAll(QUEUE_FILE)
                    if (q.isEmpty()) continue
                    var uploaded = 0
                    for (row in q.take(25)) {
                        val pt = Pt.fromJson(row)
                        val r = fsRepo.appendTrailPoint(
                            pointId = "pt_${pt.t}",
                            lat = pt.lat,
                            lng = pt.lng,
                            spd = pt.spd,
                            recordedAt = pt.t
                        )
                        if (r.isSuccess) uploaded++ else break
                    }
                    if (uploaded > 0) FileStore.writeAll(QUEUE_FILE, q.drop(uploaded))
                } else {
                    val carId = AppPrefs.carId
                    val db = Keys.firebaseUrl
                    if (!Keys.isSet(db) || carId.isEmpty()) continue
                    val cloud = CloudClient(db, carId)
                    val q = FileStore.readAll(QUEUE_FILE)
                    if (q.isEmpty()) continue
                    var i = 0
                    var ok = true
                    while (ok && i < q.size) {
                        val end = minOf(i + 200, q.size)
                        ok = cloud.patchTrail(q.subList(i, end))
                        if (ok) i = end
                    }
                    if (i > 0) FileStore.writeAll(QUEUE_FILE, q.subList(i, q.size))
                }
            }
        }
    }
}
