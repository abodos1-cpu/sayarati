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
import android.location.LocationRequest
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.sayarati.MainActivity
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CloudClient
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.Keys
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class TrackingStatus(
    val gps: String = "ينتظر إشارة القمر الصناعي…",
    val net: String = "—",
    val bt: String = "—",
    val pos: Pt? = null
) {
    val netOk: Boolean get() = net == "متصل"
    val btOk: Boolean get() = bt == "يبث"
    val channelLabel: String
        get() = when {
            netOk && btOk -> "☁️ نت + 🌐 شبكة سيارتي"
            netOk -> "☁️ عبر الإنترنت"
            btOk -> "🌐 بث شبكة سيارتي"
            else -> "💾 حفظ محلي"
        }
}

class CarTrackingService : Service() {

    companion object {
        const val TRAIL_FILE = "trail.jsonl"
        const val QUEUE_FILE = "queue.jsonl"
        const val MESH_QUEUE_FILE = "mesh_queue.jsonl"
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

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIF_ID, buildNotification("التتبع وشبكة سيارتي شغالين"))
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ble = BleBeaconHelper(this)
        // Broadcast immediately even before GPS lock (so underground/basement cars are still found via passing Sayarati users)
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
        startUploadLoop()
        startWatchdog()
        emitStatus()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopListening()
        ble?.stopBroadcast()
        ble?.stopScan()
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

    @Volatile private var lastProvider: String = ""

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
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 5f, locListener, Looper.getMainLooper())
                }
            }
            if (!hasGps && !hasFused && !hasNet) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener, Looper.getMainLooper())
            }

            // Only seed with a fresh, accurate last-known location (< 90s old and accuracy <= 65m)
            val seedCandidates = buildList {
                if (hasGps) runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()?.let(::add)
                if (!raw && hasFused && Build.VERSION.SDK_INT >= 31) {
                    runCatching { lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER) }.getOrNull()?.let(::add)
                }
            }
            val nowNano = SystemClock.elapsedRealtimeNanos()
            val freshSeed = seedCandidates
                .filter { loc ->
                    val ageSec = (nowNano - loc.elapsedRealtimeNanos) / 1_000_000_000.0
                    ageSec in 0.0..90.0 && loc.accuracy in 0.1f..65f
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
        if (fixAgeSec > 30.0 && latest != null) return // Ignore stale buffered fixes

        val prov = loc.provider ?: ""
        val prev = latest
        // Never let a coarse network fix override a recent GPS/Fused fix
        if (prov == LocationManager.NETWORK_PROVIDER && prev != null &&
            (lastProvider == LocationManager.GPS_PROVIDER || lastProvider == LocationManager.FUSED_PROVIDER) &&
            now - prev.t < 20_000L && loc.accuracy > prev.acc + 10
        ) {
            return
        }

        // Reject very inaccurate initial fixes (> 120m) unless GPS is unavailable
        if (prev == null && loc.accuracy > 120f && prov == LocationManager.NETWORK_PROVIDER) {
            gpsState = "جاري تحسين دقة الموقع (${loc.accuracy.roundToInt()} م)…"
            emitStatus()
            return
        }

        if (prev != null && skipped < 6) {
            val dt = (now - prev.t) / 1000.0
            val jump = GeoMath.meters(prev.lat, prev.lng, loc.latitude, loc.longitude)
            val weak = loc.accuracy > 65f && now - prev.t < 20_000L && loc.accuracy > prev.acc * 1.5f
            val impossible = dt > 0 && dt < 30 && jump / dt > 85.0 && loc.accuracy > 15f
            if (weak || impossible) {
                skipped++
                gpsState = "إشارة ضعيفة (دقة ${loc.accuracy.roundToInt()} م) — نتجاهل القراءة"
                emitStatus()
                return
            }
        }

        lastFixAt = now
        skipped = 0
        lastProvider = prov

        // Stationary jitter filter: prevent marker drifting when parked
        val useLat: Double
        val useLng: Double
        if (prev != null && loc.speed < 0.8f) {
            val jump = GeoMath.meters(prev.lat, prev.lng, loc.latitude, loc.longitude)
            val jitterThresh = maxOf(6.0, loc.accuracy.toDouble() * 0.65)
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

        val moving = loc.speed > 1.0f
        val hdg = if (moving && loc.hasBearing()) (loc.bearing.roundToInt() % 360 + 360) % 360 else -1
        val spd = (loc.speed * 3.6f).roundToInt().coerceIn(0, 400)
        val p = Pt(useLat, useLng, now, spd = spd, acc = loc.accuracy.roundToInt(), hdg = hdg)
        val firstFix = latest == null
        latest = p
        latestSent = false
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
        if (firstFix || now - lastBleAt >= 5000L) {
            lastBleAt = now
            val beaconKey = Firebase.auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: AppPrefs.ensureCarId()
            btState = ble?.broadcast(beaconKey, p.lat, p.lng, p.spd) ?: "—"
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
                val now = System.currentTimeMillis()
                ensureMeshScanner()
                flushMeshQueue()

                val cur = latest
                // Keep Bluetooth v2 community beacon alive automatically (even before GPS fix)
                if (now - lastBleAt >= 10_000L || btState != "يبث") {
                    lastBleAt = now
                    btState = ble?.broadcast(ownBeaconKey(), cur?.lat ?: 0.0, cur?.lng ?: 0.0, cur?.spd ?: 0) ?: "—"
                    emitStatus()
                }
                if (cur == null) continue
                val due = !latestSent || now - lastSentAt >= Keys.PARKED_HEARTBEAT_SECONDS * 1000L

                val uid = Firebase.auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    var ok = true
                    if (due) {
                        val res = fsRepo.upsertCarState(
                            carName = AppPrefs.carName,
                            lat = cur.lat,
                            lng = cur.lng,
                            spd = cur.spd,
                            acc = cur.acc,
                            hdg = cur.hdg,
                            recordedAt = cur.t
                        )
                        ok = res.isSuccess
                        if (ok) {
                            latestSent = true
                            lastSentAt = now
                        }
                    }
                    if (ok) {
                        val q = FileStore.readAll(QUEUE_FILE)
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
                            if (r.isSuccess) uploaded++ else { ok = false; break }
                        }
                        if (uploaded > 0) FileStore.writeAll(QUEUE_FILE, q.drop(uploaded))
                        val remaining = (q.size - uploaded).coerceAtLeast(0)
                        netState = if (ok) "متصل" else "مقطوع — يحفظ المسار ($remaining نقطة)"
                    } else {
                        val q = FileStore.readAll(QUEUE_FILE)
                        netState = "مقطوع — يحفظ المسار (${q.size} نقطة)"
                    }
                    emitStatus()
                    continue
                }

                // Fallback to optional custom Firebase RTDB URL if provided
                val carId = AppPrefs.carId
                val db = Keys.firebaseUrl
                if (!Keys.isSet(db) || carId.isEmpty()) {
                    netState = "محلي — سجّل الدخول للمزامنة السحابية"
                    emitStatus()
                    continue
                }
                val cloud = CloudClient(db, carId)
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
