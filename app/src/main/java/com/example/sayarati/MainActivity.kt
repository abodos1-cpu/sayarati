package com.example.sayarati

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.AppMode
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.ui.screens.MainMapScreen
import com.example.sayarati.ui.screens.ModePickerScreen
import com.example.sayarati.ui.screens.QrScannerScreen
import com.example.sayarati.ui.screens.SettingsScreen
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayaratiTheme
import com.example.sayarati.ui.viewmodel.SayaratiViewModel

private enum class SubScreen { NONE, SETTINGS, QR_SCANNER }

class MainActivity : ComponentActivity() {
    private val vm: SayaratiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SayaratiTheme {
                SayaratiRoot(vm = vm, onStopCarService = { CarTrackingService.stop(this) })
            }
        }
    }
}

@Composable
private fun SayaratiRoot(
    vm: SayaratiViewModel,
    onStopCarService: () -> Unit
) {
    val mode by AppPrefs.mode.collectAsState()
    var subScreen by remember { mutableStateOf(SubScreen.NONE) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.toast.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (subScreen) {
            SubScreen.SETTINGS -> SettingsScreen(
                onBack = { subScreen = SubScreen.NONE },
                onSaved = {
                    subScreen = SubScreen.NONE
                    vm.emitToast("تم حفظ المفاتيح ✅")
                },
                onSwitchMode = {
                    onStopCarService()
                    AppPrefs.setMode(AppMode.PICKER)
                    subScreen = SubScreen.NONE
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
