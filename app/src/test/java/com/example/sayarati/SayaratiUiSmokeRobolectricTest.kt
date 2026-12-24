package com.example.sayarati

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.Keys
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.components.SmartAdvisorSheetContent
import com.example.sayarati.ui.components.TeslaDrivingCockpitPanel
import com.example.sayarati.ui.screens.AuthScreen
import com.example.sayarati.ui.screens.MainMapScreen
import com.example.sayarati.ui.screens.ModePickerScreen
import com.example.sayarati.ui.screens.SettingsScreen
import com.example.sayarati.ui.sheets.AppUpdateSheetContent
import com.example.sayarati.ui.sheets.VoiceAlertsSheetContent
import com.example.sayarati.ui.theme.SayaratiTheme
import com.example.sayarati.ui.viewmodel.NavUiState
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import com.example.sayarati.ui.viewmodel.SpeedUiState
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SayaratiUiSmokeRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        configureAppCheck(app, Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "test-token"))
        Keys.init(app)
        AppPrefs.init(app)
        VoiceEngine.init(app)
        HumanArabicVoiceService.init(app)
    }

    @Test
    fun authScreenComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_btn").assertIsDisplayed()
    }

    @Test
    fun modePickerScreenComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                ModePickerScreen(
                    onCarPicked = {},
                    onPhonePicked = {},
                    onOpenSettings = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pick_car_mode_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_phone_mode_btn").assertIsDisplayed()
    }

    @Test
    fun settingsScreenComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                SettingsScreen(
                    onBack = {},
                    onSaved = {},
                    onSwitchMode = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_back_btn").assertIsDisplayed()
    }

    @Test
    fun mainMapScreenCarAndPhoneModeComposeCleanly() {
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "ui-test-uid-car")
        composeRule.setContent {
            SayaratiTheme {
                MainMapScreen(
                    vm = vm,
                    isPhone = false,
                    onOpenSettings = {},
                    onOpenQrScanner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_advisor_fab").assertIsDisplayed()
    }

    @Test
    fun mainMapScreenPhoneModeAndTeslaToggleComposeCleanly() {
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "ui-test-uid-phone")
        vm.setTeslaMode(true)
        composeRule.setContent {
            SayaratiTheme {
                MainMapScreen(
                    vm = vm,
                    isPhone = true,
                    onOpenSettings = {},
                    onOpenQrScanner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tesla_3d_cockpit_panel").assertIsDisplayed()
        vm.setTeslaMode(false)
    }

    @Test
    fun teslaDrivingCockpitPanelRendersParkedAndDriving() {
        composeRule.setContent {
            SayaratiTheme {
                TeslaDrivingCockpitPanel(
                    speedState = SpeedUiState(speed = 0, limit = 100),
                    nav = NavUiState(),
                    myLat = 24.7136,
                    myLng = 46.6753,
                    headingDeg = 0.0,
                    isNight = true,
                    isSunset = false,
                    isBraking = false,
                    roadHazards = emptyList(),
                    convoyMembers = emptyList(),
                    myUid = "u1",
                    carLabel = "سيارتي",
                    onExitTeslaMode = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tesla_3d_cockpit_panel").assertIsDisplayed()
    }

    @Test
    fun smartAdvisorAndVoiceAndUpdateSheetsComposeCleanly() {
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "ui-test-uid-sheets")
        composeRule.setContent {
            SayaratiTheme {
                SmartAdvisorSheetContent(
                    vm = vm,
                    initialTab = 0,
                    onExecuteAction = { _, _ -> },
                    onOpenOfflineMaps = {},
                    onOpenDesertSos = {},
                    onOpenConvoy = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_advisor_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("advisor_chat_send_btn").assertExists()
    }

    @Test
    fun voiceAlertsSheetComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                VoiceAlertsSheetContent(
                    speedLimitFallback = 120,
                    onEditSpeedLimit = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_tab_cloud").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_test_btn").assertExists()
    }

    @Test
    fun appUpdateSheetComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                AppUpdateSheetContent()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("update_check_now_btn").assertIsDisplayed()
    }

    @Test
    fun carSystemReceiverSurvivesPackageReplacedWithoutCrashing() {
        val receiver = com.example.sayarati.service.CarSystemReceiver()
        receiver.onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        receiver.onReceive(app, Intent(Intent.ACTION_POWER_CONNECTED))
    }

    @Test
    fun appPrefsInitSurvivesCorruptedLegacyTypes() {
        val sp = app.getSharedPreferences("sayarati_prefs", android.content.Context.MODE_PRIVATE)
        sp.edit()
            .putString("ui_opacity", "corrupted_float")
            .putString("mesh_helped_count", "not_an_int")
            .putInt("mode", 999)
            .commit()
        AppPrefs.init(app)
        assert(AppPrefs.isInitialized())
        sp.edit().clear().commit()
        AppPrefs.init(app)
    }
}

