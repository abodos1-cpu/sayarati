package com.example.sayarati

import android.app.Application
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.Keys
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.components.SmartAdvisorSheetContent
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
    fun mainMapScreenPhoneModeAndNightDimmerComposeCleanly() {
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "ui-test-uid-phone")
        AppPrefs.setNightRoadDimmer(true)
        try {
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
            composeRule.onNodeWithTag("night_road_dimmer_overlay").assertIsDisplayed()
        } finally {
            AppPrefs.setNightRoadDimmer(false)
        }
    }

    @Test
    fun nav3dTurnChevronsAndLaneGuidanceComposeCleanly() {
        composeRule.mainClock.autoAdvance = false
        try {
            val step = com.example.sayarati.model.NavStep(
                text = "انعطف يميناً نحو طريق الملك فهد",
                icon = "➡",
                lat = 24.7136,
                lng = 46.6753
            )
            val route = com.example.sayarati.model.NavRoute(
                pts = listOf(24.7120 to 46.6750, 24.7136 to 46.6753),
                cum = listOf(0.0, 180.0),
                steps = listOf(step),
                distance = 180.0,
                duration = 25.0
            )
            val activeTurnNav = NavUiState(
                route = route,
                next = step,
                toNext = 120.0
            )
            composeRule.setContent {
                SayaratiTheme {
                    androidx.compose.foundation.layout.Column {
                        com.example.sayarati.ui.components.LaneGuidanceStrip(nav = activeTurnNav)
                        com.example.sayarati.ui.components.Nav3dTurnChevronOverlay(
                            nav = activeTurnNav,
                            is3dMode = true
                        )
                    }
                }
            }
            composeRule.mainClock.advanceTimeBy(160L)
            composeRule.onNodeWithTag("nav_lane_guidance_strip").assertIsDisplayed()
            composeRule.onNodeWithTag("nav_3d_turn_chevron_overlay").assertIsDisplayed()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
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

    @Test
    fun cityDesertPillAndDesertStripAndCleanDockComposeCleanly() {
        AppPrefs.setDrivingEnvMode(com.example.sayarati.model.DrivingEnvMode.DESERT)
        composeRule.setContent {
            SayaratiTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.sayarati.ui.components.CityDesertModePill(
                        mode = com.example.sayarati.model.DrivingEnvMode.DESERT,
                        onSelect = {}
                    )
                    com.example.sayarati.ui.components.DesertTelemetryStrip(
                        lat = 24.7136,
                        lng = 46.6753,
                        solarHint = "الغروب 5:18 م",
                        backModeActive = false,
                        onCopyCoords = {},
                        onOpenDesertGuide = {},
                        onNearestTower = {},
                        onToggleBackMode = {},
                        onOpenOfflineMaps = {}
                    )
                    com.example.sayarati.ui.components.CleanBottomDriveDock(
                        compact = true,
                        parkingSpot = null,
                        envMode = com.example.sayarati.model.DrivingEnvMode.CITY,
                        toolsExpanded = false,
                        navTabs = emptyList(),
                        onSearchTap = {},
                        onVoiceAdvisorTap = {},
                        onQuickHomeTap = {},
                        onQuickWorkTap = {},
                        onParkingOrKashtaTap = {},
                        onToggleTools = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("city_desert_mode_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("desert_telemetry_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("clean_bottom_drive_dock").assertIsDisplayed()
        AppPrefs.setDrivingEnvMode(com.example.sayarati.model.DrivingEnvMode.CITY)
    }

    @Test
    fun smartParkingSheetAndCarCockpitComposeAndPersistCleanly() {
        val spot = com.example.sayarati.model.ParkingSpotRecord(
            lat = 24.7136,
            lng = 46.6753,
            floorLabel = "B1",
            pillarCode = "C-14",
            autoSaved = true,
            btDeviceName = "Haval H9"
        )
        AppPrefs.saveParkingSpot(spot)
        assert(AppPrefs.parkingSpot.value?.pillarCode == "C-14")
        assert(com.example.sayarati.model.RoadHazardType.fromId("dust") == com.example.sayarati.model.RoadHazardType.DUST_STORM)
        assert(com.example.sayarati.model.RoadHazardType.fromId("avg_radar") == com.example.sayarati.model.RoadHazardType.AVG_SPEED_CAM)

        composeRule.setContent {
            SayaratiTheme {
                com.example.sayarati.ui.sheets.SmartParkingSheetContent(
                    userOrigin = 24.7140 to 46.6755,
                    onSaveNow = { _, _, _ -> true },
                    onNavigateToCar = {},
                    onClearSpot = { AppPrefs.clearParkingSpot() },
                    onToast = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_parking_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("parking_go_car_btn").assertIsDisplayed()
        AppPrefs.clearParkingSpot()
    }

    @Test
    fun carLandscapeCockpitComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                com.example.sayarati.ui.components.CarLandscapeCockpitOverlay(
                    speed = SpeedUiState(speed = 112, limit = 120, avgZoneSpeed = 115, inAvgSpeedZone = true),
                    nav = NavUiState(),
                    envMode = com.example.sayarati.model.DrivingEnvMode.CITY,
                    advisorLoading = false,
                    advisorListening = false,
                    onVoiceAdvisorTap = {},
                    onQuickHazardTap = {},
                    onHomeTap = {},
                    onParkingTap = {},
                    onToggleEnvMode = {},
                    onZoomIn = {},
                    onZoomOut = {},
                    onExitCockpit = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("car_landscape_cockpit").assertIsDisplayed()
        composeRule.onNodeWithTag("car_cockpit_voice_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("car_cockpit_zoom_in_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("car_cockpit_zoom_out_btn").assertIsDisplayed()
    }

    @Test
    fun dashcamHubSheetComposesCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                com.example.sayarati.ui.components.DashcamHubSheetContent(
                    current = com.example.sayarati.service.DashcamConfig(
                        source = com.example.sayarati.service.DashcamSourceMode.WIFI_DASHCAM,
                        modelId = "70mai_a810"
                    ),
                    onApply = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashcam_setup_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("dashcam_direct_wifi_connect_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("dashcam_tab_gallery").assertIsDisplayed()
        composeRule.onNodeWithTag("dashcam_preset_70mai_a810").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashcam_preset_ddpai").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashcam_preset_viofo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun proLayoutsAndVirtualPreviewStudioComposeWithZoomControls() {
        val sampleState = com.example.sayarati.ui.components.ProLayoutState(
            isLandscapeCar = false,
            isPhone = true,
            is3dMode = true,
            envMode = com.example.sayarati.model.DrivingEnvMode.CITY,
            speed = SpeedUiState(speed = 92, limit = 120),
            nav = NavUiState(),
            linkLabel = "السيارة • بلوتوث",
            linkDotColor = androidx.compose.ui.graphics.Color(0xFF22C55E),
            gpsConnected = true,
            btConnected = true,
            followCarActive = false,
            nightRoadDimmer = false,
            isRecordingTrail = false,
            advisorLoading = false,
            advisorListening = false,
            previewBannerOffsetTop = androidx.compose.ui.unit.Dp(104f),
            isVirtualPreviewSimulated = true
        )
        val noopCb = com.example.sayarati.ui.components.ProLayoutCallbacks(
            onZoomIn = {}, onZoomOut = {}, onToggle3d = {}, onLocateMe = {}, onFindCar = {},
            onOpenSearch = {}, onVoiceAdvisor = {}, onOpenFullAdvisor = {}, onToggleEnvMode = {},
            onToggleNightDimmer = {}, onOpenDashcamSetup = {}, onQuickHome = {}, onQuickWork = {},
            onQuickKashta = {}, onOpenLayers = {}, onToggleRecordTrail = {}, onOpenMoreTools = {},
            onOpenLayoutStudio = {}
        )
        val activeStyle = androidx.compose.runtime.mutableStateOf(com.example.sayarati.model.UiLayoutStyle.CARPLAY_PRO)
        composeRule.setContent {
            SayaratiTheme {
                androidx.compose.foundation.layout.Box {
                    when (activeStyle.value) {
                        com.example.sayarati.model.UiLayoutStyle.CARPLAY_PRO ->
                            com.example.sayarati.ui.components.CarPlayProLayoutOverlay(state = sampleState, cb = noopCb)
                        com.example.sayarati.model.UiLayoutStyle.MBUX_SPLIT ->
                            com.example.sayarati.ui.components.MbuxSplitProLayoutOverlay(state = sampleState, cb = noopCb)
                        com.example.sayarati.model.UiLayoutStyle.MINIMAL_CLEAN ->
                            com.example.sayarati.ui.components.MinimalCleanProLayoutOverlay(state = sampleState, cb = noopCb)
                        else -> Unit
                    }
                    com.example.sayarati.ui.components.LiveLayoutComparisonBar(
                        previewStyle = activeStyle.value,
                        simulateDriving = true,
                        onSelectPreviewStyle = { activeStyle.value = it },
                        onToggleSimulateDriving = {},
                        onOpenCardsComparison = {},
                        onApplyAndSave = {},
                        onCancelPreview = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_layout_comparison_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_layout_carplay").assertIsDisplayed()
        composeRule.onNodeWithTag("carplay_layers_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("carplay_edit_hud_btn").assertIsDisplayed()

        composeRule.runOnIdle { activeStyle.value = com.example.sayarati.model.UiLayoutStyle.MBUX_SPLIT }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pro_layout_mbux").assertIsDisplayed()
        composeRule.onNodeWithTag("mbux_telemetry_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("mbux_edit_hud_btn").assertIsDisplayed()

        composeRule.runOnIdle { activeStyle.value = com.example.sayarati.model.UiLayoutStyle.MINIMAL_CLEAN }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pro_layout_minimal").assertIsDisplayed()
        composeRule.onNodeWithTag("minimal_top_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("minimal_bottom_dock").assertIsDisplayed()
    }

    @Test
    fun unifiedCoreControlRailComposesAllSixCoreActions() {
        composeRule.setContent {
            SayaratiTheme {
                com.example.sayarati.ui.components.UnifiedCoreControlRail(
                    is3d = true,
                    followIcon = androidx.compose.material.icons.Icons.Filled.MyLocation,
                    followActive = true,
                    followLabel = "تحديد موقعي",
                    findCarActive = false,
                    hazardExpanded = false,
                    onZoomIn = {},
                    onZoomOut = {},
                    onToggle3d = {},
                    onLocateMe = {},
                    onFindCar = {},
                    onToggleHazard = {},
                    onInstantHazardDrop = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("unified_core_control_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("zoom_in_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("zoom_out_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("tilt_3d_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("side_follow_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("side_find_car_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_hazard_btn").assertIsDisplayed()
    }

    @Test
    fun layoutComparisonSheetComposesAllLayoutOptions() {
        composeRule.setContent {
            SayaratiTheme {
                com.example.sayarati.ui.components.LayoutComparisonSheetContent(
                    currentStyle = com.example.sayarati.model.UiLayoutStyle.CLASSIC,
                    onStartLivePreview = {},
                    onApplyDirect = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("layout_comparison_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("layout_preview_btn_carplay_pro").assertIsDisplayed()
        composeRule.onNodeWithTag("layout_apply_btn_carplay_pro").assertIsDisplayed()
    }

    @Test
    fun desertGuideKashtaHubComposesAllFourTabsCleanly() {
        composeRule.setContent {
            SayaratiTheme {
                com.example.sayarati.ui.sheets.DesertGuideSheetContent(
                    lat = 25.255,
                    lng = 46.631,
                    locationLabel = "روضة التنهات",
                    carLat = 25.251,
                    carLng = 46.628,
                    carName = "هافال H9",
                    campSpot = com.example.sayarati.model.ConvoyCampSpot("مخيم القافلة", 25.260, 46.635),
                    onSetCampHere = {},
                    onNavigateToCamp = {},
                    onToggleBackTrail = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("desert_guide_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("kashta_tab_compass").assertIsDisplayed()
        composeRule.onNodeWithTag("kashta_tab_weather").assertIsDisplayed()
        composeRule.onNodeWithTag("kashta_tab_fire").assertIsDisplayed()
        composeRule.onNodeWithTag("kashta_tab_prayer").assertIsDisplayed()
        composeRule.onNodeWithTag("kashta_all_in_one_compass").assertIsDisplayed()

        composeRule.onNodeWithTag("kashta_tab_prayer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kashta_prayer_next_card").assertIsDisplayed()
    }
}





