package com.example.sayarati

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.model.AppMode
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.ui.screens.AuthScreen
import com.example.sayarati.ui.screens.MainMapScreen
import com.example.sayarati.ui.screens.ModePickerScreen
import com.example.sayarati.ui.screens.QrScannerScreen
import com.example.sayarati.ui.screens.SettingsScreen
import com.example.sayarati.ui.screens.signOutSayarati
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayaratiTheme
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

private enum class SubScreen { NONE, SETTINGS, QR_SCANNER }

class MainActivity : ComponentActivity() {
    private val pendingIntentFlow = MutableStateFlow<Intent?>(null)
    private var playUpdateManager: AppUpdateManager? = null
    private var promptedPlayUpdateOnce = false

    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { /* Google Play manages in-app update progress */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        runCatching { com.example.sayarati.data.Keys.init(applicationContext) }
        if (!AppPrefs.isInitialized()) {
            runCatching { AppPrefs.init(applicationContext) }
        }
        runCatching { com.example.sayarati.service.VoiceEngine.init(applicationContext) }
        com.example.sayarati.service.HumanArabicVoiceService.startAutoDownloadAfterAppCheck()
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            )
        }
        applyImmersiveFullscreen()
        playUpdateManager = runCatching { AppUpdateManagerFactory.create(this) }.getOrNull()
        captureLocationIntent(intent)
        setContent {
            SayaratiTheme {
                SayaratiAppGate(
                    application = application,
                    pendingIntentFlow = pendingIntentFlow,
                    onConsumeIntent = { pendingIntentFlow.value = null },
                    onStopCarService = { CarTrackingService.stop(this) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveFullscreen()
        checkAndResumePlayInAppUpdate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveFullscreen()
        }
    }

    /**
     * Enforces true edge-to-edge sticky immersive fullscreen so Android status/navigation bars
     * and compatible car head-unit launcher bars auto-hide and never block Sayarati controls.
     */
    @Suppress("DEPRECATION")
    private fun applyImmersiveFullscreen() {
        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())

            // Legacy immersive sticky flags for Android 7–10 car head units & CarPlay AI boxes
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_FULLSCREEN
                    )
            }
        }
    }

    private fun checkAndResumePlayInAppUpdate() {
        val mgr = playUpdateManager ?: return
        runCatching {
            mgr.appUpdateInfo.addOnSuccessListener { info ->
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> {
                        runCatching { mgr.completeUpdate() }
                    }
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        runCatching {
                            mgr.startUpdateFlowForResult(
                                info,
                                playUpdateLauncher,
                                AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                            )
                        }
                    }
                    !promptedPlayUpdateOnce &&
                        info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) || info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) -> {
                        promptedPlayUpdateOnce = true
                        val type = if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                            AppUpdateType.IMMEDIATE
                        } else {
                            AppUpdateType.FLEXIBLE
                        }
                        runCatching {
                            mgr.startUpdateFlowForResult(
                                info,
                                playUpdateLauncher,
                                AppUpdateOptions.newBuilder(type).build()
                            )
                        }
                    }
                }
            }.addOnFailureListener { /* Play Store unavailable on emulator or head unit */ }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureLocationIntent(intent)
    }

    private fun captureLocationIntent(intent: Intent?) {
        if (intent == null) return
        val act = intent.action
        if (act == Intent.ACTION_VIEW || act == Intent.ACTION_SEND) {
            pendingIntentFlow.value = Intent(intent)
        }
    }
}

@Composable
private fun SayaratiAppGate(
    application: Application,
    pendingIntentFlow: MutableStateFlow<Intent?>,
    onConsumeIntent: () -> Unit,
    onStopCarService: () -> Unit
) {
    var currentUser by remember { mutableStateOf(runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        runCatching { FirebaseAuth.getInstance().addAuthStateListener(listener) }
        onDispose { runCatching { FirebaseAuth.getInstance().removeAuthStateListener(listener) } }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() })
    } else {
        val uid = user.uid
        key(uid) {
            val vm: SayaratiViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        SayaratiViewModel(
                            application = application,
                            fsRepo = SayaratiFirestoreRepository(application),
                            currentUid = uid
                        )
                    }
                }
            )
            SayaratiRoot(
                vm = vm,
                pendingIntentFlow = pendingIntentFlow,
                onConsumeIntent = onConsumeIntent,
                onStopCarService = onStopCarService
            )
        }
    }
}

@Composable
private fun SayaratiRoot(
    vm: SayaratiViewModel,
    pendingIntentFlow: MutableStateFlow<Intent?>,
    onConsumeIntent: () -> Unit,
    onStopCarService: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    val mode by AppPrefs.mode.collectAsState()
    val pendingIntent by pendingIntentFlow.collectAsState()
    var subScreen by remember { mutableStateOf(SubScreen.NONE) }
    var activeToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingIntent) {
        val inc = pendingIntent ?: return@LaunchedEffect
        onConsumeIntent()
        if (AppPrefs.mode.value == AppMode.PICKER) {
            AppPrefs.setMode(AppMode.PHONE)
        }
        subScreen = SubScreen.NONE
        vm.handleIncomingLocationIntent(inc)
    }

    // Smart instant-replace toast pipeline: zero queuing delay, snappy 1.65s auto-dismiss, tap-to-close!
    LaunchedEffect(vm) {
        var lastShownMsg = ""
        var lastShownAt = 0L
        vm.toast.collectLatest { raw ->
            val msg = raw.trim()
            if (msg.isEmpty()) return@collectLatest
            val now = System.currentTimeMillis()
            if (msg == lastShownMsg && now - lastShownAt < 2_500L) return@collectLatest
            lastShownMsg = msg
            lastShownAt = now
            activeToast = msg
            val isImportant = msg.contains("⚠️") || msg.contains("خطأ") ||
                msg.contains("فشل") || msg.contains("SOS") || msg.contains("تذكير")
            delay(if (isImportant) 2_500L else 1_650L)
            activeToast = null
        }
    }

    BackHandler(enabled = subScreen != SubScreen.NONE) {
        subScreen = SubScreen.NONE
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (subScreen) {
            SubScreen.SETTINGS -> SettingsScreen(
                onBack = { subScreen = SubScreen.NONE },
                onSaved = {
                    subScreen = SubScreen.NONE
                    vm.emitToast("تم حفظ الإعدادات ✅")
                },
                onSwitchMode = {
                    onStopCarService()
                    AppPrefs.setMode(AppMode.PICKER)
                    subScreen = SubScreen.NONE
                },
                onSignOut = {
                    onStopCarService()
                    subScreen = SubScreen.NONE
                    signOutSayarati(credentialManager, scope)
                }
            )
            SubScreen.QR_SCANNER -> QrScannerScreen(
                onScanned = { raw ->
                    if (vm.applyPairJson(raw)) {
                        subScreen = SubScreen.NONE
                    }
                },
                onBack = { subScreen = SubScreen.NONE }
            )
            SubScreen.NONE -> when (mode) {
                AppMode.PICKER -> ModePickerScreen(
                    onCarPicked = { vm.startCarMode() },
                    onPhonePicked = { },
                    onOpenSettings = { subScreen = SubScreen.SETTINGS }
                )
                AppMode.CAR -> MainMapScreen(
                    vm = vm,
                    isPhone = false,
                    onOpenSettings = { subScreen = SubScreen.SETTINGS },
                    onOpenQrScanner = { subScreen = SubScreen.QR_SCANNER }
                )
                AppMode.PHONE -> MainMapScreen(
                    vm = vm,
                    isPhone = true,
                    onOpenSettings = { subScreen = SubScreen.SETTINGS },
                    onOpenQrScanner = { subScreen = SubScreen.QR_SCANNER }
                )
            }
        }

        // Sleek, non-blocking top floating toast pill (never covers search bar or bottom dock; tap to dismiss)
        AnimatedVisibility(
            visible = activeToast != null,
            enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { -it },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 18.dp, end = 18.dp)
                .zIndex(50f)
        ) {
            val toastText = activeToast.orEmpty()
            Surface(
                onClick = { activeToast = null },
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC09101D),
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.55f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .testTag("smart_top_toast_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = toastText,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
