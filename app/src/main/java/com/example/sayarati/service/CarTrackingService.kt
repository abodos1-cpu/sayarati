package com.example.sayarati.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.sayarati.MainActivity
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CloudClient
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.Keys
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Pt
import com.google.firebase.auth.FirebaseAuth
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

@RequiresApi(31)
private object CarLocationApi31 {
    fun hasFusedProvider(allProviders: List<String>): Boolean =
        LocationManager.FUSED_PROVIDER in allProviders

    @SuppressLint("MissingPermission")
    fun requestFusedUpdates(context: Context, lm: LocationManager, listener: LocationListener) {
        val req = LocationRequest.Builder(2_000L)
            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(1_000L)
            .setMinUpdateDistanceMeters(0f)
            .build()
        lm.requestLocationUpdates(
            LocationManager.FUSED_PROVIDER,
            req,
            ContextCompat.getMainExecutor(context),
            listener
        )
    }

    @SuppressLint("MissingPermission")
    fun getLastKnownFused(lm: LocationManager): Location? =
        runCatching { lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER) }.getOrNull()
}

data class TrackingStatus(
    val gps: String = "ينتظر إشارة القمر الصناعي…",
    val net: String = "—",
    val bt: String = "—",
    val pos: Pt? = null,
    val altitudeMeters: Int? = null,
    val ignition: String = "on",
    val stolenMode: Boolean = false
) {
    val netOk: Boolean get() = net == "متصل"
    val btOk: Boolean get() = bt.startsWith("يبث")
    val channelLabel: String
        get() = when {
            stolenMode -> "🚨 وضع السرقة • بث كل ثانية + مدى طويل"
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
        const val ACTION_UPLOAD_PARKED = "com.example.sayarati.action.UPLOAD_PARKED"
        const val CAR_MAX_ACCURACY_METERS = 35f
        const val CAR_FALLBACK_MAX_ACCURACY_METERS = 120f
        const val ACCURACY_FALLBACK_WINDOW_MS = 15_000L
        const val STATIONARY_PARK_SPEED_KMH = 2
        const val STATIONARY_PARK_DURATION_MS = 15_000L
        const val MOVING_SYNC_MIN_DISPLACEMENT_M = 10.0
        private const val CHANNEL_ID = "sayarati_tracking"
        private const val NOTIF_ID = 888

        /**
         * Strict <= 35m GPS accuracy gate so the car pin never jumps to distant cell towers.
         * If no <= 35m fix has arrived for 15+ seconds, allows a bounded fallback up to 120m
         * so indoor/covered parking never stalls indefinitely.
         */
        fun isAcceptableCarFix(loc: Location, elapsedSinceLastGoodFixMs: Long = 0L): Boolean {
            if (!loc.latitude.isFinite() || !loc.longitude.isFinite()) return false
            if (kotlin.math.abs(loc.latitude) < 1e-6 && kotlin.math.abs(loc.longitude) < 1e-6) return false
            if (!loc.hasAccuracy() || loc.accuracy <= 0f) return false
            if (loc.accuracy <= CAR_MAX_ACCURACY_METERS) return true
            return elapsedSinceLastGoodFixMs >= ACCURACY_FALLBACK_WINDOW_MS &&
                loc.accuracy <= CAR_FALLBACK_MAX_ACCURACY_METERS
        }

        private val _status = MutableStateFlow(TrackingStatus())
        val status: StateFlow<TrackingStatus> = _status.asStateFlow()

        // Trail recording is OFF by default on app startup — user toggles recording manually
        private val _trailRecording = MutableStateFlow(false)
        val trailRecording: StateFlow<Boolean> = _trailRecording.asStateFlow()

        @Volatile
        private var resetTrailAnchorPending = false

        fun setTrailRecording(enabled: Boolean) {
            if (enabled && !_trailRecording.value) {
                resetTrailAnchorPending = true
            }
            _trailRecording.value = enabled
        }

        fun hasLocationPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }

        fun start(context: Context) {
            if (!hasLocationPermission(context)) {
                _status.value = _status.value.copy(gps = "يرجى منح صلاحية الموقع لتشغيل التتبع")
                return
            }
            val intent = Intent(context, CarTrackingService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { Log.e("CarTrackingService", "Failed to start foreground service", it) }
        }

        fun startWithEvent(context: Context, action: String) {
            if (!hasLocationPermission(context)) return
            val intent = Intent(context, CarTrackingService::class.java).apply { this.action = action }
            runCatching { ContextCompat.startForegroundService(context, intent) }
                .onFailure { Log.e("CarTrackingService", "Failed to start foreground service with action $action", it) }
        }

        fun uploadParkedNow(context: Context) {
            if (!hasLocationPermission(context)) return
            val intent = Intent(context, CarTrackingService::class.java).apply { action = ACTION_UPLOAD_PARKED }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            if (_status.value.stolenMode && AppPrefs.hasSecurityPin.value) {
                Log.w("CarTrackingService", "Blocked stop() while Stolen Mode is active with owner PIN set")
                return
            }
            runCatching { context.stopService(Intent(context, CarTrackingService::class.java)) }
        }

        fun stopWithPin(context: Context, pin: String): Boolean {
            if (_status.value.stolenMode && AppPrefs.hasSecurityPin.value && !AppPrefs.verifySecurityPin(pin)) {
                return false
            }
            AppPrefs.setCarStolenModeActive(false)
            _status.value = _status.value.copy(stolenMode = false)
            runCatching { context.stopService(Intent(context, CarTrackingService::class.java)) }
            return true
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var locationManager: LocationManager? = null
    private var ble: BleBeaconHelper? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var liveUploadJob: Job? = null
    private var queueFlushJob: Job? = null
    private var watchdogJob: Job? = null
    private var stolenObserverJob: Job? = null

    private val fsRepo by lazy { SayaratiFirestoreRepository(this) }
    private val meshRelayedAt = ConcurrentHashMap<String, Long>()
    private val powerReceiverRegistered = AtomicBoolean(false)
    private val networkCallbackRegistered = AtomicBoolean(false)
    private var connectivityManager: ConnectivityManager? = null

    @Volatile private var latest: Pt? = null
    @Volatile private var latestAltitudeMeters: Int? = null
    @Volatile private var lastUploadedPt: Pt? = null
    @Volatile private var lastTrail: Pt? = null
    @Volatile private var latestSent = true
    @Volatile private var lastSentAt = 0L
    @Volatile private var lastFixAt = System.currentTimeMillis()
    @Volatile private var lastRawCallbackAt = System.currentTimeMillis()
    @Volatile private var lastNotifAt = 0L
    @Volatile private var lastNotifSummary = ""
    @Volatile private var netState = "—"
    @Volatile private var btState = "—"
    @Volatile private var gpsState = "ينتظر إشارة القمر الصناعي…"
    @Volatile private var lastBleAt = 0L
    private val gpsStabilizer = GpsStabilizer(
        coldStartMaxAccM = CAR_MAX_ACCURACY_METERS,
        lockedMaxAccM = CAR_MAX_ACCURACY_METERS
    )

    // Ignition & Parking Security Telemetry
    @Volatile private var ignitionState: String = "on"
    @Volatile private var engineStartedAt: Long = System.currentTimeMillis()
    @Volatile private var parkedAt: Long = 0L
    @Volatile private var motionAlertAt: Long = 0L
    @Volatile private var parkedAnchor: Pt? = null
    @Volatile private var stolenModeActive: Boolean = false
    @Volatile private var lowSpeedSinceMs: Long = 0L
    @Volatile private var parkedUploadedForCurrentStop: Boolean = false
    @Volatile private var lastGoodFixAtMs: Long = System.currentTimeMillis()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            // Immediately retry cloud sync when cellular/Wi-Fi connectivity returns
            latestSent = false
            if (scope.isActive) {
                scope.launch {
                    pushLiveStateNow(force = true)
                    flushMeshQueue()
                }
            }
        }
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> handlePowerOn()
                Intent.ACTION_POWER_DISCONNECTED,
                Intent.ACTION_SHUTDOWN -> handlePowerOff()
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    // Immediately persist accurate parkedLocation when car Bluetooth disconnects
                    val cur = latest
                    if (cur != null && cur.acc <= CAR_MAX_ACCURACY_METERS.toInt()) {
                        val now = System.currentTimeMillis()
                        parkedAt = now
                        parkedAnchor = cur
                        parkedUploadedForCurrentStop = true
                        latestSent = false
                        emitStatus()
                        scope.launch { pushLiveStateNow(force = true, includeParkedLocation = true) }
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    // Flush current location right as head unit sleeps
                    latestSent = false
                    scope.launch { pushLiveStateNow(force = true, includeParkedLocation = (parkedAnchor != null)) }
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
        lowSpeedSinceMs = 0L
        parkedUploadedForCurrentStop = false
        latestSent = false
        emitStatus()
        scope.launch { pushLiveStateNow(force = true) }
    }

    private fun handlePowerOff() {
        val now = System.currentTimeMillis()
        ignitionState = "off"
        parkedAt = now
        parkedAnchor = latest
        parkedUploadedForCurrentStop = true
        latestSent = false
        latest?.let { cur ->
            btState = ble?.broadcast(ownBeaconKey(), cur.lat, cur.lng, 0, highRate = stolenModeActive) ?: btState
        }
        emitStatus()
        scope.launch { pushLiveStateNow(force = true, includeParkedLocation = true) }
    }

    private fun detectInitialPowerConnected(): Boolean {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val status = runCatching { registerReceiver(null, filter) }.getOrNull() ?: return true
        val plugged = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        return plugged != 0
    }

    private fun currentUidOrNull(): String? =
        runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()

    private fun ownBeaconKey(): String =
        currentUidOrNull()?.takeIf { it.isNotBlank() } ?: AppPrefs.ensureCarId()

    private fun ownMeshTags(): Set<String> = listOfNotNull(
        currentUidOrNull(),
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
        if (meshRelayedAt.size >= 64) {
            val cutoff = now - 600_000L
            meshRelayedAt.entries.removeIf { it.value < cutoff }
        }
        meshRelayedAt[hit.tagId] = now
        scope.launch {
            val uid = currentUidOrNull()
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
        if (currentUidOrNull().isNullOrBlank()) return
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
        if (!hasLocationPermission(this)) {
            gpsState = "ما فيه صلاحية الموقع — يرجى تفعيلها من الإعدادات"
            _status.value = TrackingStatus(gps = gpsState, net = netState, bt = btState, pos = latest, ignition = ignitionState)
            stopSelf()
            return
        }
        val fgStarted = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                buildNotification("تتبع مباشر كل ثانية وشبكة سيارتي شغالين"),
                fgsType
            )
            true
        }.onFailure {
            Log.e("CarTrackingService", "startForeground failed", it)
        }.getOrDefault(false)
        if (!fgStarted) {
            stopSelf()
            return
        }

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
        stolenModeActive = AppPrefs.carStolenModeActive.value

        val pFilter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SHUTDOWN)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        runCatching {
            ContextCompat.registerReceiver(this, powerReceiver, pFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
            powerReceiverRegistered.set(true)
        }
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            connectivityManager = cm
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm?.registerNetworkCallback(req, networkCallback)
            networkCallbackRegistered.set(true)
        }

        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ble = BleBeaconHelper(this)
        // Broadcast immediately even before GPS lock
        btState = ble?.broadcast(ownBeaconKey(), 0.0, 0.0, 0, highRate = true) ?: "—"
        lastBleAt = System.currentTimeMillis()
        ensureMeshScanner()
        startListening()
        startStolenModeObserver()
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

    private fun startStolenModeObserver() {
        stolenObserverJob?.cancel()
        stolenObserverJob = scope.launch {
            while (isActive) {
                val uid = currentUidOrNull()
                if (uid.isNullOrBlank()) {
                    delay(5_000L)
                    continue
                }
                try {
                    fsRepo.observeCarState().collect { doc ->
                        if (doc != null) {
                            val nextStolen = doc.stolenMode
                            val changed = nextStolen != stolenModeActive
                            stolenModeActive = nextStolen
                            AppPrefs.setCarStolenModeActive(nextStolen)
                            if (changed) {
                                latestSent = false
                                val cur = latest
                                if (nextStolen) {
                                    // Immediately boost BLE Long-Range broadcast to max rate & force upload
                                    btState = ble?.broadcast(
                                        key = ownBeaconKey(),
                                        lat = cur?.lat ?: 0.0,
                                        lng = cur?.lng ?: 0.0,
                                        speedKmh = cur?.spd ?: 0,
                                        highRate = true
                                    ) ?: btState
                                    lastBleAt = System.currentTimeMillis()
                                    pushLiveStateNow(force = true)
                                }
                                emitStatus()
                            }
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("CarTrackingService", "Stolen mode listener reconnecting", e)
                    delay(5_000L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_POWER_ON -> handlePowerOn()
            ACTION_POWER_OFF -> handlePowerOff()
            ACTION_UPLOAD_PARKED -> {
                val cur = latest
                if (cur != null) {
                    parkedAt = System.currentTimeMillis()
                    parkedAnchor = cur
                    latestSent = false
                    if (scope.isActive) {
                        scope.launch { pushLiveStateNow(force = true, includeParkedLocation = true) }
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep tracking alive and flush current parked location immediately when app is swiped away
        val cur = latest
        if (cur != null) {
            parkedAt = System.currentTimeMillis()
            parkedAnchor = cur
        }
        latestSent = false
        if (scope.isActive) {
            scope.launch { pushLiveStateNow(force = true, includeParkedLocation = cur != null) }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val cur = latest
        if (cur != null) {
            parkedAt = System.currentTimeMillis()
            parkedAnchor = cur
            runCatching {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeoutOrNull(1_200L) {
                        pushLiveStateNow(force = true, includeParkedLocation = true)
                    }
                }
            }
        }
        if (powerReceiverRegistered.compareAndSet(true, false)) {
            runCatching { unregisterReceiver(powerReceiver) }
        }
        if (networkCallbackRegistered.compareAndSet(true, false)) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        }
        stopListening()
        ble?.stopBroadcast()
        ble?.stopScan()
        meshRelayedAt.clear()
        stolenObserverJob?.cancel()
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
            altitudeMeters = latestAltitudeMeters,
            ignition = ignitionState,
            stolenMode = stolenModeActive
        )
        val igAr = if (ignitionState == "on") "شغالة" else "متوقفة"
        val summary = if (stolenModeActive) {
            "🚨 وضع السرقة الطارئ نشط • تتبع كل ثانية + BLE مدى طويل"
        } else {
            "السيارة $igAr • النت: $netState • بلوتوث: $btState"
        }
        val now = System.currentTimeMillis()
        // Throttle foreground notification IPC so 1-2 Hz GPS updates never saturate SystemUI binder
        if (summary != lastNotifSummary || now - lastNotifAt >= 15_000L) {
            lastNotifSummary = summary
            lastNotifAt = now
            runCatching {
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIF_ID, buildNotification(summary))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startListening() {
        val lm = locationManager ?: return
        stopListening()
        val raw = AppPrefs.gpsRaw.value
        try {
            val allProviders = runCatching { lm.allProviders }.getOrDefault(emptyList())
            val hasFused = Build.VERSION.SDK_INT >= 31 && CarLocationApi31.hasFusedProvider(allProviders)
            val hasGps = LocationManager.GPS_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val hasNet = LocationManager.NETWORK_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

            if (hasGps) {
                runCatching {
                    lm.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_xtra_injection", null)
                    lm.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_time_injection", null)
                }
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 350L, 0f, locListener, Looper.getMainLooper())
            }
            if (!raw) {
                if (hasFused && Build.VERSION.SDK_INT >= 31) {
                    CarLocationApi31.requestFusedUpdates(this, lm, locListener)
                }
                if (hasNet) {
                    // Concurrent fallback arbitrated by GpsStabilizer: seamlessly bridges tunnels & garages
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 0f, locListener, Looper.getMainLooper())
                }
            }
            if (!hasGps && !hasFused && !hasNet) {
                when {
                    LocationManager.GPS_PROVIDER in allProviders ->
                        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, locListener, Looper.getMainLooper())
                    LocationManager.NETWORK_PROVIDER in allProviders ->
                        lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, locListener, Looper.getMainLooper())
                    LocationManager.PASSIVE_PROVIDER in allProviders ->
                        lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 3000L, 5f, locListener, Looper.getMainLooper())
                    else -> {
                        gpsState = "بانتظار توفر مستشعر الموقع في الجهاز"
                        emitStatus()
                    }
                }
            }

            // Seed immediately from fresh last-known fix so position uploads on boot/startup right away
            val seedCandidates = buildList {
                if (hasGps) runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()?.let(::add)
                if (!raw && hasFused && Build.VERSION.SDK_INT >= 31) {
                    CarLocationApi31.getLastKnownFused(lm)?.let(::add)
                }
                if (!raw && hasNet) {
                    runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()?.let(::add)
                }
            }
            val nowNano = SystemClock.elapsedRealtimeNanos()
            val freshSeed = seedCandidates
                .filter { loc ->
                    val ageSec = (nowNano - loc.elapsedRealtimeNanos) / 1_000_000_000.0
                    ageSec in 0.0..180.0 && isAcceptableCarFix(loc)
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
        val nowMs = System.currentTimeMillis()
        lastRawCallbackAt = nowMs
        val elapsedSinceGood = (nowMs - lastGoodFixAtMs).coerceAtLeast(0L)
        // Strict <= 35m accuracy filter (with 15s coarse fallback so covered garages never stall)
        if (!isAcceptableCarFix(loc, elapsedSinceGood)) {
            if (latest == null && loc.accuracy > 0f) {
                gpsState = "بانتظار دقة GPS أفضل من 35 م (الحالية ${loc.accuracy.roundToInt()} م)…"
                emitStatus()
            }
            return
        }
        val allowFallback = loc.accuracy > CAR_MAX_ACCURACY_METERS && elapsedSinceGood >= ACCURACY_FALLBACK_WINDOW_MS
        if (loc.accuracy <= CAR_MAX_ACCURACY_METERS) {
            lastGoodFixAtMs = nowMs
        }
        val fix = gpsStabilizer.process(loc, allowCoarseColdStart = allowFallback)
        if (fix == null) {
            if (latest == null && loc.accuracy > 0f) {
                gpsState = "جاري تحسين دقة الـ GPS (${loc.accuracy.roundToInt()} م)…"
                emitStatus()
            }
            return
        }

        val now = fix.timestampMs
        lastFixAt = now
        if (loc.hasAltitude() && loc.altitude.isFinite()) {
            latestAltitudeMeters = loc.altitude.roundToInt()
        }
        val p = Pt(
            lat = fix.lat,
            lng = fix.lng,
            t = now,
            spd = fix.speedKmh,
            acc = fix.accuracyM,
            hdg = fix.headingDeg
        )
        val firstFix = latest == null
        latest = p
        latestSent = false

        val spd = fix.speedKmh
        val prov = fix.provider

        // Stationary auto-park detection: if speed < 2 km/h continuously for 8 seconds,
        // immediately upload accurate parkedLocation so the phone gets the exact parking spot!
        if (spd < STATIONARY_PARK_SPEED_KMH) {
            if (lowSpeedSinceMs == 0L) {
                lowSpeedSinceMs = now
            } else if (!parkedUploadedForCurrentStop && now - lowSpeedSinceMs >= STATIONARY_PARK_DURATION_MS) {
                parkedUploadedForCurrentStop = true
                parkedAt = now
                parkedAnchor = p
                scope.launch { pushLiveStateNow(force = true, includeParkedLocation = true) }
            }
        } else {
            lowSpeedSinceMs = 0L
            parkedUploadedForCurrentStop = false
            // Immediate push when moving >= 10m from last uploaded coordinate
            val lastUp = lastUploadedPt
            if (lastUp == null || lastUp.distanceTo(p) >= MOVING_SYNC_MIN_DISPLACEMENT_M) {
                if (now - lastSentAt >= 2_000L) {
                    scope.launch { pushLiveStateNow(force = true) }
                }
            }
        }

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

        if (_trailRecording.value) {
            if (resetTrailAnchorPending) {
                lastTrail = null
                resetTrailAnchorPending = false
            }
            val shouldTrail = lastTrail == null || lastTrail!!.distanceTo(p) >= Keys.TRAIL_MIN_METERS
            if (shouldTrail) {
                lastTrail = p
                scope.launch {
                    FileStore.append(TRAIL_FILE, p.toJson())
                    FileStore.append(QUEUE_FILE, p.toJson())
                }
            }
        }
        if (firstFix || now - lastBleAt >= (if (stolenModeActive) 1000L else 1800L) || ble?.isAdvertising != true) {
            lastBleAt = now
            btState = ble?.broadcast(
                key = ownBeaconKey(),
                lat = p.lat,
                lng = p.lng,
                speedKmh = p.spd,
                highRate = (stolenModeActive || ignitionState == "on" || p.spd >= 3)
            ) ?: "—"
        }
        emitStatus()
    }

    private fun startWatchdog() {
        watchdogJob = scope.launch {
            while (isActive) {
                delay(if (stolenModeActive) 4_000L else 8_000L)
                // Only restart LocationManager if hardware actually stopped delivering callbacks
                if (System.currentTimeMillis() - lastRawCallbackAt > 14_000L) {
                    lastRawCallbackAt = System.currentTimeMillis()
                    gpsState = "انقطع الاستقبال — نعيد تقوية الـ GPS…"
                    emitStatus()
                    launch(Dispatchers.Main) { startListening() }
                }
                // Keep BLE beacon alive even if upload loop encounters transient network stalls
                val cur = latest
                val now = System.currentTimeMillis()
                if (ble?.isAdvertising != true || now - lastBleAt >= (if (stolenModeActive) 3_000L else 8_000L)) {
                    lastBleAt = now
                    btState = ble?.broadcast(
                        key = ownBeaconKey(),
                        lat = cur?.lat ?: 0.0,
                        lng = cur?.lng ?: 0.0,
                        speedKmh = cur?.spd ?: 0,
                        highRate = (stolenModeActive || ignitionState == "on" || (cur?.spd ?: 0) >= 3)
                    ) ?: "—"
                    emitStatus()
                }
            }
        }
    }

    /**
     * Dedicated 1-second live position upload loop — timeout-guarded so cellular stalls never freeze updates!
     * In Stolen Mode, forces a continuous 1-second heartbeat + max-rate BLE Long Range advertising.
     */
    private fun startLiveUploadLoop() {
        liveUploadJob = scope.launch {
            while (isActive) {
                pushLiveStateNow(force = stolenModeActive)
                val isMoving = (latest?.spd ?: 0) >= STATIONARY_PARK_SPEED_KMH
                val intervalMs = when {
                    stolenModeActive -> 1_000L
                    isMoving -> 2_500L
                    else -> Keys.MOVING_UPLOAD_SECONDS * 1000L
                }
                delay(intervalMs)
            }
        }
    }

    private suspend fun pushLiveStateNow(force: Boolean, includeParkedLocation: Boolean = false) {
        val now = System.currentTimeMillis()
        val cur = latest
        // Keep BLE beacon refreshed even when parked (max rate in Stolen Mode)
        val bleRefreshMs = if (stolenModeActive) 2_000L else 5_000L
        if (now - lastBleAt >= bleRefreshMs || !btState.startsWith("يبث") || ble?.isAdvertising != true) {
            lastBleAt = now
            btState = ble?.broadcast(
                key = ownBeaconKey(),
                lat = cur?.lat ?: 0.0,
                lng = cur?.lng ?: 0.0,
                speedKmh = cur?.spd ?: 0,
                highRate = (stolenModeActive || ignitionState == "on" || (cur?.spd ?: 0) >= 3)
            ) ?: "—"
        }
        if (cur == null) return

        val due = force || includeParkedLocation || stolenModeActive || !latestSent || (now - lastSentAt >= Keys.PARKED_HEARTBEAT_SECONDS * 1000L)
        if (!due) return

        val parkedPt = if (includeParkedLocation) (parkedAnchor ?: cur) else null
        val uid = currentUidOrNull()
        if (!uid.isNullOrBlank()) {
            val res = kotlinx.coroutines.withTimeoutOrNull(4_500L) {
                fsRepo.upsertCarState(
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
                    motionAlertAt = motionAlertAt,
                    parkedLat = parkedPt?.lat,
                    parkedLng = parkedPt?.lng,
                    parkedAcc = parkedPt?.acc
                )
            }
            if (res?.isSuccess == true) {
                latestSent = true
                lastSentAt = now
                lastUploadedPt = cur
                netState = "متصل"
            } else {
                val qSize = FileStore.readAll(QUEUE_FILE).size
                netState = if (res == null) "نت بطيء — يبث بالبلوتوث ويعيد المحاولة" else "مقطوع — يحفظ محلياً ($qSize نقطة)"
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

                val uid = currentUidOrNull()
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
