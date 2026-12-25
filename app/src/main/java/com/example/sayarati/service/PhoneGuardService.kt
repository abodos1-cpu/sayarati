package com.example.sayarati.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.sayarati.MainActivity
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CarStateDoc
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Pt
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * High-priority Android notification & voice alarm dispatcher for Car Security Guard
 * (ignition started alert + unauthorized movement/towing alert).
 */
object CarSecurityNotifier {
    const val CHANNEL_STATUS = "sayarati_guard_status"
    const val CHANNEL_ALARM = "sayarati_guard_alarm"
    const val NOTIF_ALARM_IGNITION = 9101
    const val NOTIF_ALARM_MOVEMENT = 9102

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_STATUS) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_STATUS, "حارس السيارة (المراقبة)", NotificationManager.IMPORTANCE_LOW)
            )
        }
        if (nm.getNotificationChannel(CHANNEL_ALARM) == null) {
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val ch = NotificationChannel(CHANNEL_ALARM, "إنذار تشغيل وحركة السيارة", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 250, 600, 250, 800)
                setSound(sound, attrs)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun notifyAlert(context: Context, notifId: Int, title: String, body: String, spoken: String) {
        ensureChannels(context)
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val disarmPi = PendingIntent.getService(
            context,
            notifId + 100,
            Intent(context, PhoneGuardService::class.java).apply { action = PhoneGuardService.ACTION_DISARM },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notif = NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(sound)
            .setVibrate(longArrayOf(0, 600, 250, 600, 250, 800))
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "أنا عند السيارة (إيقاف)", disarmPi)
            .build()
        val canPostNotif = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canPostNotif) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.notify(notifId, notif)
            }
        }
        runCatching {
            VoiceEngine.init(context.applicationContext)
            VoiceEngine.say(spoken, urgent = true)
        }
    }
}

/**
 * Lightweight background guard service on Phone Mode that watches the car's live Firestore state
 * even when the screen is off or the app is closed, firing immediate high-priority alerts if
 * anyone starts the car or moves it while Guard Mode is armed.
 */
class PhoneGuardService : Service() {

    companion object {
        const val ACTION_DISARM = "com.example.sayarati.action.DISARM_GUARD"
        private const val NOTIF_ID = 889
        const val GUARD_MOVE_THRESHOLD_METERS = 35.0

        fun start(context: Context) {
            val signedIn = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
            if (!signedIn) return
            val intent = Intent(context, PhoneGuardService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PhoneGuardService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fsRepo by lazy { SayaratiFirestoreRepository(this) }
    private var observeJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        runCatching { AppPrefs.init(applicationContext) }
        CarSecurityNotifier.ensureChannels(this)
        val fgStarted = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                buildStatusNotification("حارس السيارة مفعّل — يراقب التشغيل والحركة"),
                fgsType
            )
            true
        }.onFailure {
            Log.e("PhoneGuardService", "startForeground failed", it)
        }.getOrDefault(false)
        if (!fgStarted) {
            stopSelf()
            return
        }
        startObserving()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISARM) {
            AppPrefs.disarmGuard()
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(CarSecurityNotifier.NOTIF_ALARM_IGNITION)
            nm?.cancel(CarSecurityNotifier.NOTIF_ALARM_MOVEMENT)
            stopSelf()
            return START_NOT_STICKY
        }
        if (observeJob?.isActive != true) {
            startObserving()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        observeJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildStatusNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val disarmPi = PendingIntent.getService(
            this, 2, Intent(this, PhoneGuardService::class.java).apply { action = ACTION_DISARM },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CarSecurityNotifier.CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("حارس سيارتي 🛡️")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف الحارس", disarmPi)
            .build()
    }

    private fun startObserving() {
        observeJob?.cancel()
        val signedIn = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!signedIn) {
            stopSelf()
            return
        }
        observeJob = scope.launch {
            fsRepo.observeCarState()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { doc ->
                    if (doc != null) evaluateGuardDoc(doc)
                }
        }
    }

    private fun evaluateGuardDoc(doc: CarStateDoc) {
        val armed = AppPrefs.guardEnabled.value
        val carName = doc.carName.ifBlank { "سيارتي" }

        // Auto-arm when car shuts off/parks if autoGuardOnPark is enabled and not already armed
        if (!armed && AppPrefs.autoGuardOnPark.value && doc.ignition == "off" && doc.parkedAt > 0L) {
            if (doc.parkedAt > AppPrefs.lastHandledIgnitionAt) {
                AppPrefs.armGuard(doc.lat, doc.lng, doc.parkedAt)
                runCatching {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(NOTIF_ID, buildStatusNotification("تم تفعيل الحارس تلقائياً بعد إطفاء $carName 🛡️"))
                }
            }
            return
        }

        if (!armed) return
        val armedAt = AppPrefs.guardArmedAt
        val anchor: Pt? = AppPrefs.guardAnchor

        // 1. Ignition / Car Started Alert
        if (doc.ignition == "on" && doc.engineStartedAt > armedAt && doc.engineStartedAt > AppPrefs.lastHandledIgnitionAt) {
            AppPrefs.lastHandledIgnitionAt = doc.engineStartedAt
            CarSecurityNotifier.notifyAlert(
                context = this,
                notifId = CarSecurityNotifier.NOTIF_ALARM_IGNITION,
                title = "🔑 تنبيه! تم تشغيل $carName الآن",
                body = "تم تشغيل شاشة/كهرباء السيارة أثناء تفعيل الحارس. إذا لم تكن أنت، افتح التطبيق فوراً لمتابعتها!",
                spoken = "تنبيه عاجل، تم تشغيل سيارتك الآن"
            )
        }

        // 2. Movement / Towing Alert (> 35m from parked spot OR speed >= 6 km/h OR parked motionAlertAt)
        val distM = if (anchor != null) GeoMath.meters(anchor.lat, anchor.lng, doc.lat, doc.lng) else 0.0
        val movedUnauthorized = distM >= GUARD_MOVE_THRESHOLD_METERS ||
            (doc.spd >= 6L && doc.recordedAt > armedAt + 3_000L) ||
            (doc.motionAlertAt > armedAt && doc.motionAlertAt > AppPrefs.lastHandledMotionAt)

        if (movedUnauthorized && doc.recordedAt > AppPrefs.lastHandledMotionAt + 15_000L) {
            AppPrefs.lastHandledMotionAt = maxOf(doc.recordedAt, doc.motionAlertAt)
            val distLabel = if (distM >= 10.0) "تحركت ${distM.roundToInt()} متر" else "تتحرك بسرعة ${doc.spd} كم/س"
            CarSecurityNotifier.notifyAlert(
                context = this,
                notifId = CarSecurityNotifier.NOTIF_ALARM_MOVEMENT,
                title = "🚨 إنذار! $carName تتحرك الآن!",
                body = "$carName $distLabel عن موقفها! اضغط لمتابعة موقعها المباشر كل ثانية.",
                spoken = "إنذار عاجل، سيارتك تحركت عن موقفها الآن"
            )
        }
    }
}
