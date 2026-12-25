package com.example.sayarati

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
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
import com.google.firebase.auth.FirebaseAuth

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
        checkAndResumePlayInAppUpdate()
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
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(pendingIntent) {
        val inc = pendingIntent ?: return@LaunchedEffect
        onConsumeIntent()
        if (AppPrefs.mode.value == AppMode.PICKER) {
            AppPrefs.setMode(AppMode.PHONE)
        }
        subScreen = SubScreen.NONE
        vm.handleIncomingLocationIntent(inc)
    }

    LaunchedEffect(Unit) {
        vm.toast.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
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

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = Color(0xFF1E293B),
                contentColor = Color.White,
                actionColor = SayAccent
            )
        }
    }
}
