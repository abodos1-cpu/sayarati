package com.example.sayarati.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.sayarati.BuildConfig
import com.example.sayarati.data.AdvisorActionType
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.HudAnchor
import com.example.sayarati.data.HudLayoutManager
import com.example.sayarati.data.LocationLinkParser
import com.example.sayarati.model.AppMode
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.model.FollowMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Place
import com.example.sayarati.model.TripRecord
import com.example.sayarati.model.kNearbyCats
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.service.PhoneGuardService
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.components.ActionTile
import com.example.sayarati.ui.components.AddStopSheetContent
import com.example.sayarati.ui.components.BackGuide
import com.example.sayarati.ui.components.CompassButton
import com.example.sayarati.ui.components.SelectedTowerPopupCard
import com.example.sayarati.ui.components.CoordsBadge
import com.example.sayarati.ui.components.DraggableHudSlot
import com.example.sayarati.ui.components.FasterRouteAlertBanner
import com.example.sayarati.ui.components.FloatingShortcutButton
import com.example.sayarati.ui.components.GlassCard
import com.example.sayarati.ui.components.HudEditBanner
import com.example.sayarati.ui.components.HudFreeCanvas
import com.example.sayarati.ui.components.HudShortcutCatalog
import com.example.sayarati.ui.components.IdentifyBubbleCard
import com.example.sayarati.ui.components.LocalHudDark
import com.example.sayarati.ui.components.LocalMapDark
import com.example.sayarati.ui.components.LongDriveRestBanner
import com.example.sayarati.ui.components.ActiveHazardAlertBanner
import androidx.activity.compose.BackHandler
import com.example.sayarati.ui.components.MapSearchBottomDeck
import com.example.sayarati.ui.components.MapSearchTopStrip
import com.example.sayarati.ui.components.ProNavBanner
import com.example.sayarati.ui.components.QuickHazardDropBar
import com.example.sayarati.ui.components.QuickHazardFloatingButton
import com.example.sayarati.ui.components.RoadHazardsSheetContent
import com.example.sayarati.ui.components.RoutePreviewCard
import com.example.sayarati.ui.components.SayNavBar
import com.example.sayarati.ui.components.SayNavItem
import com.example.sayarati.ui.components.SelectedHazardPopupCard
import com.example.sayarati.ui.components.ShortcutPickerSheetContent
import com.example.sayarati.ui.components.SideBtn
import com.example.sayarati.ui.components.SmartAdvisorCarCard
import com.example.sayarati.ui.components.SmartAdvisorErrorCard
import com.example.sayarati.model.DrivingEnvMode
import com.example.sayarati.service.CarBluetoothParkWatcher
import com.example.sayarati.ui.components.CarLandscapeCockpitOverlay
import com.example.sayarati.ui.components.CityDesertModePill
import com.example.sayarati.ui.components.CleanBottomDriveDock
import com.example.sayarati.ui.components.DesertTelemetryStrip
import com.example.sayarati.ui.components.LiveLinkStatusPill
import com.example.sayarati.ui.components.SmartAdvisorFloatingButton
import com.example.sayarati.ui.components.SmartAdvisorSheetContent
import com.example.sayarati.ui.components.SmartCommuteChip
import com.example.sayarati.ui.components.SpeedBadge
import com.example.sayarati.ui.components.StatusChip
import com.example.sayarati.ui.components.StatusLine
import com.example.sayarati.model.UiLayoutStyle
import com.example.sayarati.ui.components.CarPlayProLayoutOverlay
import com.example.sayarati.ui.components.DashcamHubSheetContent
import com.example.sayarati.ui.components.LaneGuidanceStrip
import com.example.sayarati.ui.components.LayoutComparisonSheetContent
import com.example.sayarati.ui.components.LiveLayoutComparisonBar
import com.example.sayarati.ui.components.MbuxSplitProLayoutOverlay
import com.example.sayarati.ui.components.MinimalCleanProLayoutOverlay
import com.example.sayarati.ui.components.Nav3dTurnChevronOverlay
import com.example.sayarati.ui.components.NightRoadDimmerOverlay
import com.example.sayarati.ui.components.ProLayoutCallbacks
import com.example.sayarati.ui.components.ProLayoutState
import com.example.sayarati.ui.components.CarFreshnessChip
import com.example.sayarati.ui.components.DetachedCoreControlPill
import com.example.sayarati.ui.components.DraggableModernHudButton
import com.example.sayarati.ui.components.HudCustomizeBottomTray
import com.example.sayarati.ui.components.MapScaleBar
import com.example.sayarati.ui.components.SpeedElevationCapsule
import com.example.sayarati.ui.components.UnifiedCoreControlRail
import com.example.sayarati.ui.components.rememberHudColors
import com.example.sayarati.ui.components.rememberVoiceSearchController
import com.example.sayarati.ui.map.Car3DOverlay
import com.example.sayarati.ui.map.SayMapView
import com.example.sayarati.ui.viewmodel.SpeedUiState
import com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic
import com.example.sayarati.ui.sheets.AboutDialog
import com.example.sayarati.ui.sheets.AppUpdateMonitor
import com.example.sayarati.ui.sheets.AppUpdateSheetContent
import com.example.sayarati.ui.sheets.ConvoySheetContent
import com.example.sayarati.ui.sheets.DesertGuideSheetContent
import com.example.sayarati.ui.sheets.DesertSosSheetContent
import com.example.sayarati.ui.sheets.GnssSheetContent
import com.example.sayarati.ui.sheets.GpsSourceDialog
import com.example.sayarati.ui.sheets.LayersSheetContent
import com.example.sayarati.ui.sheets.LookSheetContent
import com.example.sayarati.ui.sheets.MeshSecuritySheetContent
import com.example.sayarati.ui.sheets.MultiStopPlannerSheetContent
import com.example.sayarati.ui.sheets.OfflinePickerSheetContent
import com.example.sayarati.ui.sheets.PinsListSheetContent
import com.example.sayarati.ui.sheets.PlaceSheetContent
import com.example.sayarati.ui.sheets.QrPairingDialog
import com.example.sayarati.ui.sheets.SavePinDialog
import com.example.sayarati.ui.sheets.SearchSheetContent
import com.example.sayarati.ui.sheets.SmartParkingSheetContent
import com.example.sayarati.ui.sheets.SpeedLimitDialog
import com.example.sayarati.ui.sheets.TabsSheetContent
import com.example.sayarati.ui.sheets.TripHistorySheetContent
import com.example.sayarati.ui.sheets.TripSummaryDialog
import com.example.sayarati.ui.sheets.VoiceAlertsSheetContent
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBg
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import java.util.Locale

private data class HudSlotRender(
    val icon: ImageVector,
    val desc: String,
    val active: Boolean = false,
    val activeColor: Color = SayAccent,
    val rotation: Float = 0f,
    val badge: String? = null,
    val action: () -> Unit
)

private enum class ActiveSheet {
    NONE, TRIP, HISTORY, WILD, MORE, LAYERS, SEARCH, PLACE, LOOK, TABS, GNSS, OFFLINE, PINS, MESH, CONVOY, DESERT_GUIDE, VOICE_ALERTS, APP_UPDATE, SHORTCUT_PICKER, ADD_STOP, HAZARDS, AI_ADVISOR, TRIP_PLANNER, DESERT_SOS, PARKING, DASHCAM, LAYOUT_STUDIO
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainMapScreen(
    vm: SayaratiViewModel,
    isPhone: Boolean,
    onOpenSettings: () -> Unit,
    onOpenQrScanner: () -> Unit,
    pendingMapAction: String? = null,
    onConsumeMapAction: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val styleJson by vm.styleJson.collectAsState()
    val camera by vm.mapController.camera.collectAsState()
    val follow by vm.followMode.collectAsState()
    val nav by vm.nav.collectAsState()
    val identify by vm.identify.collectAsState()
    val speed by vm.speed.collectAsState()
    val backMode by vm.backMode.collectAsState()
    val tripStart by vm.tripStart.collectAsState()
    val carStatus by CarTrackingService.status.collectAsState()
    val phoneState by vm.phone.collectAsState()
    val followCarActive by vm.followCarActive.collectAsState()
    val userPos by vm.userPos.collectAsState()
    val convoyState by vm.convoy.collectAsState()
    val incomingPlace by vm.incomingPlace.collectAsState()
    val previewTrip by vm.previewTrip.collectAsState()
    val phoneRecording by vm.phoneRecording.collectAsState()
    val awakeAlways by AppPrefs.awakeAlways.collectAsState()
    val autoScreenLock by AppPrefs.autoScreenLock.collectAsState()
    val useMetricUnits by AppPrefs.useMetricUnits.collectAsState()
    val tabsRev by AppPrefs.tabsRev.collectAsState()
    val hudLayout by AppPrefs.hudLayoutFlow(isPhone).collectAsState()
    val modernHudSlots by HudLayoutManager.slotsFlow(isPhone).collectAsState()
    val autoGuardOnPark by AppPrefs.autoGuardOnPark.collectAsState()
    val isNightUi by vm.isNightUi.collectAsState()
    val mapConfig by vm.mapConfig.collectAsState()
    val solarHint by vm.solarHint.collectAsState()
    val displayMode by AppPrefs.displayMode.collectAsState()
    val quickStops by vm.quickStops.collectAsState()
    val quickStopsLoading by vm.quickStopsLoading.collectAsState()
    val savedPins by AppPrefs.pins.collectAsState()
    val roadHazards by vm.roadHazards.collectAsState()
    val activeHazardWarning by vm.activeHazardWarning.collectAsState()
    val selectedHazard by vm.selectedHazard.collectAsState()
    val selectedTower by vm.selectedTower.collectAsState()
    val nearestTower by vm.nearestTower.collectAsState()
    val towerOpFilter by vm.towerOperatorFilter.collectAsState()
    val lastHazardType by vm.lastHazardType.collectAsState()
    val updateNotice by AppUpdateMonitor.notice.collectAsState()
    val searchMap by vm.searchMap.collectAsState()
    val recommendedPlaces by vm.recommendedPlaces.collectAsState()
    val selectedPlaceReviews by vm.selectedPlaceReviews.collectAsState()
    val reviewsLoading by vm.reviewsLoading.collectAsState()
    val advisorState by vm.advisor.collectAsState()
    val longDriveMinutes by vm.longDriveMinutes.collectAsState()
    val smartCommute by vm.smartCommute.collectAsState()
    val is3dMode by vm.mapController.is3dMode.collectAsState()
    val nightRoadDimmer by AppPrefs.nightRoadDimmer.collectAsState()
    val drivingEnvMode by AppPrefs.drivingEnvMode.collectAsState()
    val autoHideHud by AppPrefs.autoHideHud.collectAsState()
    val carCockpitMode by AppPrefs.carCockpitMode.collectAsState()
    val parkingSpot by AppPrefs.parkingSpot.collectAsState()
    val dashcamConfig by AppPrefs.dashcamConfig.collectAsState()
    val uiLayoutStyle by AppPrefs.uiLayoutStyle.collectAsState()

    val mapVoiceSearch = rememberVoiceSearchController(
        onResult = { spoken -> vm.searchTextOnMap(spoken) },
        onError = { msg -> vm.emitToast(msg) }
    )
    val advisorVoiceCtrl = rememberVoiceSearchController(
        onResult = { spoken -> vm.askSmartAdvisor(spoken, speakReply = true, showFloatingCard = true) },
        onError = { msg ->
            vm.reportAdvisorError(msg)
            vm.emitToast(msg)
        },
        onAudioResult = { bytes, mime ->
            vm.askSmartAdvisorAudio(bytes, mime, speakReply = true, showFloatingCard = true)
        },
        preferDirectAudio = true
    )

    var sheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var layersInitialTab by remember { mutableIntStateOf(0) }
    var freshnessNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var layoutPreviewActive by remember { mutableStateOf(false) }
    var previewLayoutStyle by remember { mutableStateOf(UiLayoutStyle.CARPLAY_PRO) }
    var previewSimulateDrive by remember { mutableStateOf(true) }
    BackHandler(enabled = layoutPreviewActive && sheet == ActiveSheet.NONE) {
        layoutPreviewActive = false
    }
    BackHandler(enabled = searchMap.active && sheet == ActiveSheet.NONE) {
        vm.clearMapSearch()
    }
    BackHandler(enabled = carCockpitMode && !searchMap.active && sheet == ActiveSheet.NONE) {
        AppPrefs.setCarCockpitMode(false)
    }
    var selectedPlace by remember { mutableStateOf<Place?>(null) }
    var desertGuideTarget by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
    var advisorInitialTab by remember { mutableStateOf(0) }
    var summaryTrip by remember { mutableStateOf<TripRecord?>(null) }
    var statusExpanded by remember { mutableStateOf(false) }
    var hazardBarOpen by remember { mutableStateOf(false) }
    var hudEditMode by remember { mutableStateOf(false) }
    var selectedHudKey by remember { mutableStateOf<String?>(null) }
    var dockToolsExpanded by remember { mutableStateOf(false) }
    var hudWakeNonce by remember { mutableIntStateOf(0) }
    var hudIdleHidden by remember { mutableStateOf(false) }

    // Consume deep-link actions from SettingsScreen (Layers tabs, Offline Maps, HUD Edit Mode, Nav Prefs)
    LaunchedEffect(pendingMapAction) {
        val action = pendingMapAction ?: return@LaunchedEffect
        onConsumeMapAction()
        when (action) {
            "layers_0" -> {
                layersInitialTab = 0
                sheet = ActiveSheet.LAYERS
            }
            "layers_1" -> {
                layersInitialTab = 1
                sheet = ActiveSheet.LAYERS
            }
            "layers_2" -> {
                layersInitialTab = 2
                sheet = ActiveSheet.LAYERS
            }
            "offline" -> sheet = ActiveSheet.OFFLINE
            "hud_edit" -> {
                sheet = ActiveSheet.NONE
                hudEditMode = true
            }
            "nav_prefs" -> sheet = ActiveSheet.VOICE_ALERTS
        }
    }

    // Immediate fresh car location sync whenever the app returns to foreground (ON_RESUME)
    DisposableEffect(lifecycleOwner, isPhone) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                freshnessNowMs = System.currentTimeMillis()
                vm.onAppResumed(isPhone)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep Car Freshness badge ticker updated smoothly every 5s in Phone Mode
    LaunchedEffect(isPhone, phoneState.car != null, phoneState.up) {
        freshnessNowMs = System.currentTimeMillis()
        if (isPhone && phoneState.car != null) {
            while (true) {
                kotlinx.coroutines.delay(5_000L)
                freshnessNowMs = System.currentTimeMillis()
            }
        }
    }

    // Auto-Hide Translucent HUD: fades out all floating icons after 5s of idle; ANY touch or map move wakes them instantly!
    LaunchedEffect(
        autoHideHud,
        hudEditMode,
        sheet,
        searchMap.active,
        hazardBarOpen,
        layoutPreviewActive,
        selectedHazard,
        selectedTower,
        identify.visible,
        hudWakeNonce
    ) {
        val shouldAutoHide = autoHideHud &&
            !hudEditMode &&
            sheet == ActiveSheet.NONE &&
            !searchMap.active &&
            !hazardBarOpen &&
            !layoutPreviewActive &&
            selectedHazard == null &&
            selectedTower == null &&
            !identify.visible
        if (!shouldAutoHide) {
            hudIdleHidden = false
        } else {
            hudIdleHidden = false
            kotlinx.coroutines.delay(5_000L)
            hudIdleHidden = true
        }
    }

    // Zero-Effort Bluetooth Disconnect Smart Parking Watcher (Phone Mode only; car head units are the BT host)
    DisposableEffect(context, isPhone) {
        if (!isPhone) {
            onDispose { }
        } else {
            val watcher = CarBluetoothParkWatcher(
                context = context,
                latestLocationProvider = { vm.currentUserOrigin() },
                onAutoParked = {
                    vm.emitToast("🅿️ تم حفظ موقف سيارتك تلقائياً بعد فصل البلوتوث")
                }
            )
            watcher.register()
            onDispose { watcher.unregister() }
        }
    }

    // Dialog states
    var pinDraft by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showGpsDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    // Silent background check for a newer app release (Play Store / GitHub)
    LaunchedEffect(Unit) {
        AppUpdateMonitor.checkInBackground(context)
    }

    // Auto-open PlaceSheet when user opens a WhatsApp / Google Maps / geo: location link
    LaunchedEffect(incomingPlace) {
        val p = incomingPlace ?: return@LaunchedEffect
        selectedPlace = p
        sheet = ActiveSheet.PLACE
        vm.consumeIncomingPlace()
    }

    fun copyText(text: String, toast: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("sayarati", text))
        vm.emitToast(toast)
    }

    fun shareMyLocation() {
        val origin = vm.currentUserOrigin()
        val lat = origin?.first ?: camera.lat
        val lng = origin?.second ?: camera.lng
        val label = if (!isPhone) "موقع ${AppPrefs.carName}" else "موقعي الحالي"
        val card = LocationLinkParser.buildShareCard(
            title = label,
            lat = lat,
            lng = lng,
            subtitle = if (origin != null) "مشاركة مباشرة من تطبيق سيارتي" else "الموقع المحدد على الخريطة"
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, card)
        }
        runCatching { context.startActivity(Intent.createChooser(sendIntent, "مشاركة موقعي")) }
            .onFailure { copyText(card, "تم نسخ بطاقة الموقع ✅") }
    }

    fun openDesertGuideAtCurrent() {
        val origin = vm.currentUserOrigin()
        val lat = origin?.first ?: camera.lat
        val lng = origin?.second ?: camera.lng
        val label = if (origin != null) "موقعك الحالي" else "مركز الخريطة الحالية"
        desertGuideTarget = Triple(lat, lng, label)
        sheet = ActiveSheet.DESERT_GUIDE
    }

    fun launchEmergencySms(phoneOverride: String = AppPrefs.emergencyPhone.value) {
        val body = vm.buildEmergencySmsBody(isPhone)
        val cleanPhone = phoneOverride.trim()
        val uri = Uri.parse(if (cleanPhone.isNotEmpty()) "smsto:${Uri.encode(cleanPhone)}" else "smsto:")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", body)
        }
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            copyText(body, "تعذّر فتح الرسائل — تم نسخ موقع السيارة لإرساله يدوياً ✅")
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.onMapScreenEntered(isPhone)
    }

    // Acquire accurate live GPS + BLE community mesh permissions on entry
    LaunchedEffect(isPhone) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= 31) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.BLUETOOTH_SCAN)
                }
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.BLUETOOTH_ADVERTISE)
                }
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            vm.onMapScreenEntered(isPhone)
        } else {
            locationPermLauncher.launch(needed.toTypedArray())
        }
    }

    // Keep screen awake when needed unless user enabled auto screen lock
    val keepAwake = !autoScreenLock && (awakeAlways || nav.active || nav.loading)
    DisposableEffect(keepAwake) {
        val window = context.findActivity()?.window
        if (keepAwake) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    fun openPinAtCurrent() {
        val pos = if (!isPhone) carStatus.pos?.let { it.lat to it.lng } else vm.currentUserOrigin()
        val lat = pos?.first ?: camera.lat
        val lng = pos?.second ?: camera.lng
        pinDraft = Triple(lat, lng, "")
    }

    fun handleTab(id: String) {
        when (id) {
            "trip" -> sheet = ActiveSheet.TRIP
            "history" -> sheet = ActiveSheet.HISTORY
            "wild" -> sheet = ActiveSheet.WILD
            "map" -> sheet = ActiveSheet.LAYERS
            "search" -> sheet = ActiveSheet.SEARCH
            "locate" -> vm.locateMe()
            "pin" -> openPinAtCurrent()
            "tower" -> vm.findNearestTower()
            "gnss" -> sheet = ActiveSheet.GNSS
            "mesh" -> sheet = ActiveSheet.MESH
            "more" -> sheet = ActiveSheet.MORE
            "gocar" -> {
                val c = phoneState.car
                if (c != null) vm.startNavigation(c.lat, c.lng, phoneState.carName)
                else vm.emitToast("ننتظر موقع السيارة…")
            }
            "bt" -> vm.toggleBleScan()
            "guard" -> {
                vm.togglePhoneGuard()
                vm.emitToast(if (phoneState.guard == null) "🛡️ تم تفعيل تنبيه حركة السيارة" else "تم إيقاف تنبيه الحركة")
            }
            "findcar" -> vm.findCar()
        }
    }

    fun executeAdvisorAction(actionType: AdvisorActionType, query: String) {
        vm.dismissAdvisorCarCard()
        when (actionType) {
            AdvisorActionType.SEARCH_PLACE, AdvisorActionType.SEARCH_NEARBY_CATEGORY -> {
                sheet = ActiveSheet.NONE
                val q = query.trim()
                val matchedCat = kNearbyCats.firstOrNull { c ->
                    q.contains(c.label, ignoreCase = true) || c.label.contains(q, ignoreCase = true)
                }
                if (matchedCat != null) {
                    if (nav.active) vm.searchAlongRoute(matchedCat) else vm.searchNearbyOnMap(matchedCat)
                } else if (q.isNotBlank()) {
                    vm.searchTextOnMap(q)
                }
            }
            AdvisorActionType.OPEN_KASHTA -> openDesertGuideAtCurrent()
            AdvisorActionType.OPEN_SOS -> sheet = ActiveSheet.DESERT_SOS
            AdvisorActionType.OPEN_PLANNER -> sheet = ActiveSheet.TRIP_PLANNER
            AdvisorActionType.OPEN_OFFLINE_MAPS -> sheet = ActiveSheet.OFFLINE
            AdvisorActionType.OPEN_CONVOY -> sheet = ActiveSheet.CONVOY
            AdvisorActionType.NONE -> Unit
        }
    }

    fun triggerCustomShortcut(id: String) {
        when (id) {
            "ai_advisor" -> {
                advisorInitialTab = 0
                sheet = ActiveSheet.AI_ADVISOR
            }
            "trip_planner" -> sheet = ActiveSheet.TRIP_PLANNER
            "desert_sos" -> sheet = ActiveSheet.DESERT_SOS
            "save_pin" -> openPinAtCurrent()
            "road_hazards" -> sheet = ActiveSheet.HAZARDS
            "pins" -> sheet = ActiveSheet.PINS
            "desert_guide" -> openDesertGuideAtCurrent()
            "convoy" -> sheet = ActiveSheet.CONVOY
            "back_mode" -> vm.toggleBackMode()
            "share_loc" -> shareMyLocation()
            "search" -> sheet = ActiveSheet.SEARCH
            "layers" -> sheet = ActiveSheet.LAYERS
            "settings" -> onOpenSettings()
            "record_trail" -> vm.toggleTrailRecording()
            "locate" -> vm.locateMe()
            "find_car" -> if (isPhone) vm.findCar() else vm.locateMe()
            "parking" -> sheet = ActiveSheet.PARKING
            "guard" -> {
                if (isPhone) {
                    vm.togglePhoneGuard()
                } else {
                    sheet = ActiveSheet.MESH
                }
            }
            "offline" -> sheet = ActiveSheet.OFFLINE
            "tower" -> vm.findNearestTower()
            "history" -> sheet = ActiveSheet.HISTORY
            "sync" -> vm.syncNow(showSuccess = true)
            "app_update" -> sheet = ActiveSheet.APP_UPDATE
        }
    }

    val navTabs = remember(tabsRev, isPhone) {
        AppPrefs.visibleTabs(isPhone).map { t ->
            SayNavItem(t.id, t.icon, t.label) { handleTab(t.id) }
        }
    }

    var isCompactScreen by remember { mutableStateOf(true) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(SayBg)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.any { it.pressed }) {
                            if (hudIdleHidden) hudIdleHidden = false
                            hudWakeNonce++
                        }
                    }
                }
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && sheet == ActiveSheet.NONE) {
                    when (ev.key) {
                        Key.ZoomIn, Key.Plus, Key.NumPadAdd, Key.Equals -> {
                            hudWakeNonce++
                            vm.mapController.zoomIn()
                            true
                        }
                        Key.ZoomOut, Key.Minus, Key.NumPadSubtract -> {
                            hudWakeNonce++
                            vm.mapController.zoomOut()
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        val isCompact = maxWidth < 600.dp
        androidx.compose.runtime.SideEffect {
            if (isCompactScreen != isCompact) isCompactScreen = isCompact
        }
        val containerW = constraints.maxWidth.toFloat()
        val containerH = constraints.maxHeight.toFloat()
        val defaultHud = remember(isPhone) { AppPrefs.defaultHudLayout(isPhone) }
        fun anchorFor(key: String): HudAnchor =
            hudLayout.widgets[key] ?: defaultHud.widgets[key] ?: HudAnchor(0.5f, 0.5f)

        // 1. Full-screen MapLibre Map
        SayMapView(
            controller = vm.mapController,
            styleContent = styleJson,
            onStyleReady = { vm.redrawOverlays() },
            onUserMove = {
                hudWakeNonce++
                hudIdleHidden = false
                vm.pauseFollow()
            },
            onIdle = { vm.onMapIdle() },
            onTap = { lat, lng ->
                hudWakeNonce++
                if (hudIdleHidden) {
                    hudIdleHidden = false
                } else if (hudEditMode) {
                    selectedHudKey = null
                } else {
                    vm.onMapTap(lat, lng)
                }
            },
            onLongPress = { lat, lng ->
                hudWakeNonce++
                hudIdleHidden = false
                if (!hudEditMode) {
                    vm.clearIdentify()
                    vm.mapController.updatePicked(lat, lng)
                    selectedPlace = Place("موقع محدد", "", lat, lng)
                    sheet = ActiveSheet.PLACE
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 1b. Real-time raised 3D vehicle / pointer overlay synced 1:1 with MapLibre 3D camera & zoom
        Car3DOverlay(
            controller = vm.mapController,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle non-interactive night driving eye-comfort dimming layer
        if (isNightUi && !nightRoadDimmer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.14f))
            )
        }

        // 1c. Night Road Dimmer Mode (1-tap low-glare filter for night highway & desert travel)
        NightRoadDimmerOverlay(
            enabled = nightRoadDimmer,
            modifier = Modifier.fillMaxSize()
        )

        // 1d. Tesla-style Glowing 3D Turn Chevrons overlaid directly onto the real 3D MapLibre map
        Nav3dTurnChevronOverlay(
            nav = nav,
            is3dMode = is3dMode && !hudEditMode && !searchMap.active,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 110.dp)
                .zIndex(15f)
        )

        // 1e. Translucent Multi-Lane Guidance Strip right beneath the top navigation banner
        LaneGuidanceStrip(
            nav = nav,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 128.dp, start = 12.dp, end = 12.dp)
                .zIndex(22f)
        )

        val screenWidth = maxWidth
        val isLandscapeCar = screenWidth > maxHeight && screenWidth >= 560.dp
        val barWidth = (screenWidth - 20.dp).coerceAtMost(600.dp)
        fun selectSlot(key: String) {
            selectedHudKey = key
        }
        fun directCustomizeSlot(key: String) {
            hudEditMode = true
            selectedHudKey = key
        }
        fun currentSelectedScale(): Float {
            val k = selectedHudKey ?: return 1.0f
            return if (k.startsWith("sc_")) {
                val id = k.removePrefix("sc_")
                hudLayout.shortcuts.firstOrNull { it.id == id }?.scale ?: 1.0f
            } else {
                anchorFor(k).scale
            }
        }
        fun applySelectedScale(newScale: Float) {
            val k = selectedHudKey ?: return
            if (k.startsWith("sc_")) {
                AppPrefs.scaleHudShortcut(isPhone, k.removePrefix("sc_"), newScale)
            } else {
                AppPrefs.scaleHudWidget(isPhone, k, newScale)
            }
        }

        CompositionLocalProvider(
            LocalHudDark provides isNightUi,
            LocalMapDark provides mapConfig.isDarkBase
        ) {
        val activeLayoutStyle = if (layoutPreviewActive) previewLayoutStyle else uiLayoutStyle
        val effectiveLayout = UiLayoutStyle.resolveEffective(activeLayoutStyle, isLandscapeCar)
        val proLayoutActive = effectiveLayout != UiLayoutStyle.CLASSIC && !searchMap.active && !carCockpitMode
        val nowLinkMs = System.currentTimeMillis()
        val phoneBtFreshTop = (nowLinkMs - phoneState.lastBtAt) < 25_000L
        val phoneNetFreshTop = (nowLinkMs - phoneState.lastNetAt) < 60_000L
        val sharedLinkDotColor = if (isPhone) {
            when {
                phoneState.stolenMode -> SayRed
                phoneState.source == "obd" -> Color(0xFF06B6D4)
                phoneState.source == "mesh" -> Color(0xFF8B5CF6)
                phoneState.source == "both" || (phoneNetFreshTop && phoneBtFreshTop) -> SayGreen
                phoneState.source == "bt" || phoneBtFreshTop -> SayBlue
                phoneState.car != null && (phoneState.source == "net" || phoneNetFreshTop) -> SayAccent
                else -> Color(0xFF94A3B8)
            }
        } else {
            val hasGps = carStatus.pos != null
            when {
                carStatus.stolenMode -> SayRed
                hasGps && (carStatus.netOk || carStatus.btOk) -> SayGreen
                hasGps -> SayAccent
                else -> SayRed
            }
        }
        val sharedLinkLabel = if (isPhone) {
            val carObj = phoneState.car
            when {
                phoneState.stolenMode && carObj != null ->
                    "🚨 سرقة • ${phoneState.sourceBadgeArabic}"
                phoneState.stolenMode ->
                    "🚨 وضع السرقة نشط"
                carObj != null && phoneState.source == "obd" -> {
                    val batSuffix = phoneState.obdBatteryPct?.let { " • 🔋$it%" } ?: ""
                    if (carObj.spd >= 3) "قطعة OBD-II • ${carObj.spd} كم/س" else "قطعة OBD-II$batSuffix"
                }
                carObj != null && phoneState.source == "mesh" ->
                    "شبكة سيارتي"
                carObj != null && (phoneState.source == "both" || phoneState.source == "bt" || phoneBtFreshTop) ->
                    "شاشة السيارة • بلوتوث"
                carObj != null && carObj.spd >= 3 ->
                    "شاشة السيارة • ${carObj.spd} كم/س"
                carObj != null -> "شاشة السيارة"
                else -> "بحث عن سيارتي"
            }
        } else {
            val hasGps = carStatus.pos != null
            when {
                carStatus.stolenMode -> "🚨 وضع السرقة (بث 1ث + PIN)"
                hasGps && carStatus.btOk -> "بث GPS + بلوتوث"
                hasGps -> "بث GPS مباشر"
                else -> "جاري قفل GPS..."
            }
        }

        // Pre-compute contextual overlay visibility so bottom docks in ALL layouts step aside cleanly (zero overlaps!)
        val advisorVoiceListening = advisorVoiceCtrl.isListening()
        val showAdvisorErrorCard = !advisorVoiceListening && !advisorState.loading &&
            advisorState.floatingCard == null && advisorState.error != null && sheet == ActiveSheet.NONE
        val hasAdvisorOverlay = advisorVoiceListening ||
            advisorState.loading ||
            advisorState.floatingCard != null ||
            showAdvisorErrorCard
        val hasPrimaryContextualCard = hasAdvisorOverlay ||
            longDriveMinutes != null ||
            activeHazardWarning != null ||
            hazardBarOpen ||
            selectedHazard != null ||
            selectedTower != null ||
            (nav.previewMode && nav.route != null) ||
            identify.visible
        val showFasterRouteBanner = nav.active && nav.fasterRoute != null
        val showSmartCommute = !nav.active && !nav.previewMode && !searchMap.active &&
            !hasPrimaryContextualCard && smartCommute != null
        val hasContextualCard = longDriveMinutes != null ||
            activeHazardWarning != null ||
            hazardBarOpen ||
            selectedHazard != null ||
            selectedTower != null ||
            (nav.previewMode && nav.route != null) ||
            identify.visible ||
            showFasterRouteBanner ||
            showSmartCommute
        val activePreview = previewTrip
        val activeBackFrom = if (!isPhone) carStatus.pos else userPos
        val showTopContextBanner = !(searchMap.active && searchMap.alongRoute) && (
            activePreview != null ||
                nav.active || (nav.loading && nav.route == null) ||
                (isPhone && phoneState.alarm) ||
                (backMode && tripStart != null && activeBackFrom != null)
            )

        // 2. Unrestricted Physical-LTR Free-Move & Live-Resize HUD Canvas
        //    Every icon, header, bar, compass, coords & shortcut in Classic mode is 100% freely movable & resizable with zero silent overrides!
        HudFreeCanvas(modifier = Modifier.fillMaxSize().zIndex(15f)) {
            // 3A. Contextual Top Banner (ONLY shown during active Turn-by-Turn Navigation, Trip Preview, BackGuide, or Theft Alarm)
            if (showTopContextBanner) {
                val topPos = anchorFor("top_bar")
                val hc = rememberHudColors()
                val isNavBannerOnly = activePreview == null && (nav.active || (nav.loading && nav.route == null))
                val smartBannerWidth = if (isLandscapeCar && isNavBannerOnly) {
                    (screenWidth * 0.44f).coerceIn(280.dp, 360.dp)
                } else {
                    barWidth
                }
                val isDefaultCenterTop = kotlin.math.abs(topPos.xFrac - 0.50f) < 0.06f
                val effectiveTopX = when {
                    hudEditMode -> topPos.xFrac
                    isLandscapeCar && isNavBannerOnly && isDefaultCenterTop && proLayoutActive && effectiveLayout == UiLayoutStyle.CARPLAY_PRO -> 0.56f
                    isLandscapeCar && isNavBannerOnly && isDefaultCenterTop && proLayoutActive && effectiveLayout == UiLayoutStyle.MBUX_SPLIT -> 0.66f
                    else -> topPos.xFrac
                }
                val effectiveTopY = topPos.yFrac

                DraggableHudSlot(
                    slotKey = "top_bar",
                    xFrac = effectiveTopX,
                    yFrac = effectiveTopY,
                    scale = topPos.scale,
                    containerWidthPx = containerW,
                    containerHeightPx = containerH,
                    editMode = hudEditMode,
                    selected = selectedHudKey == "top_bar",
                    onSelect = { selectSlot("top_bar") },
                    onDirectCustomize = { directCustomizeSlot("top_bar") },
                    onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "top_bar", x, y) },
                    onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "top_bar", s) }
                ) {
                    Box(modifier = Modifier.width(smartBannerWidth)) {
                        if (activePreview != null) {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth().testTag("trip_preview_banner"),
                                padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "معاينة المسار (${GeoMath.fmtDist(activePreview.distanceMeters)})",
                                            color = if (hc.isDark) SayGreen else Color(0xFF15803D),
                                            fontSize = if (isCompact) 13.sp else 14.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "🟢 البداية ← 🔴 النهاية • ${activePreview.pts.size} نقطة",
                                            color = hc.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { vm.clearTripPreview() },
                                        border = BorderStroke(1.dp, hc.border),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "إغلاق المعاينة", tint = hc.iconTint, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("إغلاق", color = hc.textPrimary, fontSize = 12.sp)
                                    }
                                }
                            }
                        } else if (nav.active || (nav.loading && nav.route == null)) {
                            ProNavBanner(
                                nav = nav,
                                onStop = { vm.stopNavigation() },
                                onAddStop = { sheet = ActiveSheet.ADD_STOP },
                                onRemoveStop = { vm.removeWaypointStop(it) }
                            )
                        } else if (isPhone && phoneState.alarm) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0xF5B91C1C),
                                border = BorderStroke(1.5.dp, Color(0xFFFCA5A5)),
                                shadowElevation = 10.dp,
                                modifier = Modifier.fillMaxWidth().testTag("theft_alarm_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "🚨 تنبيه أمان: ${phoneState.alarmReason.ifBlank { "تحركت السيارة!" }}",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 2
                                        )
                                    }
                                    Button(
                                        onClick = { vm.dismissPhoneAlarm(disarmGuardToo = true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF991B1B)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("إيقاف", fontSize = 12.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        } else if (backMode && tripStart != null && activeBackFrom != null) {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth().testTag("back_guide_banner"),
                                padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                BackGuide(from = activeBackFrom, to = tripStart!!)
                            }
                        }
                    }
                }
            }

            val searchFocus = searchMap.active && !hudEditMode
            val navFocus = (nav.active || nav.previewMode) && !hudEditMode
            val cockpitActive = carCockpitMode && !hudEditMode && !searchMap.active
            val suppressClassicHud = cockpitActive || proLayoutActive
            val isDesertEnv = drivingEnvMode == DrivingEnvMode.DESERT
            val normBearing = ((camera.bearing % 360.0) + 360.0) % 360.0
            val mapRotatedOffNorth = normBearing > 5.0 && normBearing < 355.0

            // 3A-2. Freely Movable & Resizable Top Header: City/Desert Switcher + Live GPS/Car Link Pill + Layout Studio
            if ((hudEditMode && !suppressClassicHud) || (!searchFocus && !showTopContextBanner && !suppressClassicHud && !hudIdleHidden)) {
                val badgePos = if (!isPhone) carStatus.pos else userPos
                val topHeaderHc = rememberHudColors()
                val headerPos = anchorFor("top_header")
                val headerY = if (layoutPreviewActive && !hudEditMode) (headerPos.yFrac + 0.11f).coerceAtMost(0.32f) else headerPos.yFrac
                DraggableHudSlot(
                    slotKey = "top_header",
                    xFrac = headerPos.xFrac,
                    yFrac = headerY,
                    scale = headerPos.scale,
                    containerWidthPx = containerW,
                    containerHeightPx = containerH,
                    editMode = hudEditMode,
                    selected = selectedHudKey == "top_header",
                    onSelect = { selectSlot("top_header") },
                    onDirectCustomize = { directCustomizeSlot("top_header") },
                    onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "top_header", x, y) },
                    onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "top_header", s) }
                ) {
                    Column(
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CityDesertModePill(
                                mode = drivingEnvMode,
                                onSelect = { env ->
                                    hudWakeNonce++
                                    if (!hudEditMode) vm.setDrivingEnvMode(env)
                                }
                            )
                            LiveLinkStatusPill(
                                label = sharedLinkLabel,
                                dotColor = sharedLinkDotColor,
                                onClick = {
                                    hudWakeNonce++
                                    if (!hudEditMode) {
                                        if (isPhone) vm.findCar() else vm.locateMe()
                                    }
                                }
                            )
                            if (!layoutPreviewActive) {
                                Surface(
                                    onClick = {
                                        hudWakeNonce++
                                        if (!hudEditMode) sheet = ActiveSheet.LAYOUT_STUDIO
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = topHeaderHc.surface,
                                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.72f)),
                                    shadowElevation = 5.dp,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("header_layout_studio_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Style,
                                            contentDescription = "معاينة ومقارنة الواجهات",
                                            tint = SayAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        if (!isCompact) {
                                            Text(
                                                text = "الواجهات",
                                                color = topHeaderHc.textPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Black,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        // Compact location source & Stolen Mode status chip (Phone: شاشة السيارة / قطعة OBD-II / شبكة سيارتي; Car: Stolen Mode lock notice)
                        val showSourceOrStolenChip = !navFocus && !hudEditMode && (
                            (isPhone && (phoneState.car != null || phoneState.stolenMode)) ||
                                (!isPhone && carStatus.stolenMode)
                            )
                        AnimatedVisibility(
                            visible = showSourceOrStolenChip,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            val badgeColor = when {
                                (isPhone && phoneState.stolenMode) || (!isPhone && carStatus.stolenMode) -> SayRed
                                phoneState.source == "obd" -> Color(0xFF06B6D4)
                                phoneState.source == "mesh" -> Color(0xFF8B5CF6)
                                phoneState.source == "both" || phoneState.source == "bt" -> SayBlue
                                else -> SayGreen
                            }
                            val badgeText = if (isPhone) {
                                val srcText = if (phoneState.car != null) "المصدر: ${phoneState.sourceBadgeArabic}" else "جاري البحث"
                                val bat = if (phoneState.source == "obd") {
                                    phoneState.obdBatteryPct?.let { " • 🔋 $it%" }
                                        ?: phoneState.obdPowerVolts?.let { " • ⚡ %.1fV".format(it) }
                                        ?: ""
                                } else ""
                                val stolenPrefix = if (phoneState.stolenMode) "🚨 وضع السرقة نشط • " else ""
                                "$stolenPrefix$srcText$bat"
                            } else {
                                "🚨 وضع السرقة نشط — بث كل ثانية + Long Range + قفل PIN"
                            }
                            Surface(
                                onClick = {
                                    hudWakeNonce++
                                    if (!hudEditMode) sheet = ActiveSheet.MESH
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.85f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("phone_location_source_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(badgeColor, CircleShape)
                                    )
                                    Text(
                                        text = badgeText,
                                        color = topHeaderHc.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = isDesertEnv && !navFocus && !hudEditMode,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            DesertTelemetryStrip(
                                lat = badgePos?.lat ?: camera.lat,
                                lng = badgePos?.lng ?: camera.lng,
                                solarHint = solarHint,
                                backModeActive = backMode,
                                onCopyCoords = { copyText(it, "تم نسخ الإحداثية ✅") },
                                onOpenDesertGuide = { openDesertGuideAtCurrent() },
                                onNearestTower = { vm.findNearestTower() },
                                onToggleBackMode = { vm.toggleBackMode() },
                                onOpenOfflineMaps = { sheet = ActiveSheet.OFFLINE },
                                modifier = Modifier.widthIn(max = barWidth)
                            )
                        }
                    }
                }
            }

            // 3D. Coords Badge — sits cleanly below HudEditBanner in edit mode with zero overlap!
            if (hudEditMode && !suppressClassicHud) {
                val coordsPos = anchorFor("coords")
                val badgePos = if (!isPhone) carStatus.pos else userPos
                DraggableHudSlot(
                    slotKey = "coords",
                    xFrac = coordsPos.xFrac,
                    yFrac = coordsPos.yFrac,
                    scale = coordsPos.scale,
                    containerWidthPx = containerW,
                    containerHeightPx = containerH,
                    editMode = hudEditMode,
                    selected = selectedHudKey == "coords",
                    onSelect = { selectSlot("coords") },
                    onDirectCustomize = { directCustomizeSlot("coords") },
                    onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "coords", x, y) },
                    onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "coords", s) }
                ) {
                    CoordsBadge(
                        lat = badgePos?.lat ?: camera.lat,
                        lng = badgePos?.lng ?: camera.lng,
                        compact = isCompact,
                        onCopy = { if (!hudEditMode) copyText(it, "تم نسخ الإحداثية ✅") }
                    )
                }
            }

            // 3F. Thumb-Friendly Decluttered Bottom Drive Dock — steps aside cleanly during Edit Mode or when contextual cards open!
            if (!hudEditMode && !searchFocus && !navFocus && !suppressClassicHud && !hudIdleHidden && !hasContextualCard && !hasAdvisorOverlay) {
                val bottomPos = anchorFor("bottom_bar")
                DraggableHudSlot(
                    slotKey = "bottom_bar",
                    xFrac = bottomPos.xFrac,
                    yFrac = if (dockToolsExpanded && !hudEditMode) (bottomPos.yFrac - 0.055f).coerceAtLeast(0.76f) else bottomPos.yFrac,
                    scale = bottomPos.scale,
                    containerWidthPx = containerW,
                    containerHeightPx = containerH,
                    editMode = hudEditMode,
                    selected = selectedHudKey == "bottom_bar",
                    onSelect = { selectSlot("bottom_bar") },
                    onDirectCustomize = { directCustomizeSlot("bottom_bar") },
                    onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "bottom_bar", x, y) },
                    onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "bottom_bar", s) }
                ) {
                    Box(modifier = Modifier.width(barWidth)) {
                        CleanBottomDriveDock(
                            compact = isCompact,
                            parkingSpot = parkingSpot,
                            envMode = drivingEnvMode,
                            toolsExpanded = dockToolsExpanded,
                            navTabs = navTabs,
                            onSearchTap = {
                                hudWakeNonce++
                                if (!hudEditMode) sheet = ActiveSheet.SEARCH
                            },
                            onVoiceAdvisorTap = {
                                hudWakeNonce++
                                if (!hudEditMode) {
                                    vm.clearAdvisorError()
                                    advisorVoiceCtrl.start()
                                }
                            },
                            onQuickHomeTap = {
                                hudWakeNonce++
                                if (!hudEditMode) {
                                    val home = vm.findSavedQuickDestination(listOf("بيت", "منزل", "home", "البيت"))
                                    if (home != null) {
                                        vm.startNavigation(home.lat, home.lng, home.name)
                                    } else {
                                        vm.emitToast("احفظ موقع باسم «البيت» للتوجيه بضغطة واحدة — جاري فتح البحث")
                                        sheet = ActiveSheet.SEARCH
                                    }
                                }
                            },
                            onQuickWorkTap = {
                                hudWakeNonce++
                                if (!hudEditMode) {
                                    val work = vm.findSavedQuickDestination(listOf("عمل", "دوام", "شغل", "مكتب", "work", "العمل"))
                                    if (work != null) {
                                        vm.startNavigation(work.lat, work.lng, work.name)
                                    } else {
                                        vm.emitToast("احفظ موقع باسم «العمل» للتوجيه بضغطة واحدة — جاري فتح البحث")
                                        sheet = ActiveSheet.SEARCH
                                    }
                                }
                            },
                            onParkingOrKashtaTap = {
                                hudWakeNonce++
                                if (!hudEditMode) {
                                    if (parkingSpot != null || drivingEnvMode == DrivingEnvMode.CITY) {
                                        sheet = ActiveSheet.PARKING
                                    } else {
                                        sheet = ActiveSheet.PINS
                                    }
                                }
                            },
                            onToggleTools = {
                                hudWakeNonce++
                                if (!hudEditMode) dockToolsExpanded = !dockToolsExpanded
                            },
                            nightRoadDimmer = nightRoadDimmer,
                            isRecordingTrail = phoneRecording,
                            onToggleNightDimmer = {
                                hudWakeNonce++
                                if (!hudEditMode) vm.toggleNightRoadDimmer()
                            },
                            onToggleRecordTrail = {
                                hudWakeNonce++
                                if (!hudEditMode) vm.toggleTrailRecording()
                            },
                            onOpenLayoutStudio = {
                                hudWakeNonce++
                                if (!hudEditMode) sheet = ActiveSheet.LAYOUT_STUDIO
                            }
                        )
                    }
                }
            }

        }

        // 3G. Calm Modern Navigation HUD Layer (Draggable rounded-square buttons + Top-Right Speed/Elevation Capsule + Bottom-Center Scale Bar & Car Freshness Badge)
        val modernSearchFocus = searchMap.active && !hudEditMode
        val modernShowButtons = !carCockpitMode && !proLayoutActive && (hudEditMode || (!modernSearchFocus && !hudIdleHidden))
        if (modernShowButtons) {
            val elevationSlotVisible = modernHudSlots.firstOrNull { it.id == HudLayoutManager.BTN_ELEVATION }?.visible ?: true
            val effectiveTopCapsuleSpeed = if (hudEditMode && speed.speed < 1) 80 else speed.speed

            // Top-Right clean capsule: Speed km/h | ↑ Elevation m
            if (!showTopContextBanner || hudEditMode) {
                SpeedElevationCapsule(
                    speedKmh = effectiveTopCapsuleSpeed,
                    altitudeMeters = speed.altitudeMeters,
                    speedLimit = speed.limit,
                    overSpeed = speed.over,
                    showElevation = elevationSlotVisible,
                    useMetricUnits = useMetricUnits,
                    isDark = isNightUi,
                    onClick = {
                        hudWakeNonce++
                        if (!hudEditMode) showSpeedDialog = true
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 60.dp, end = 10.dp)
                        .zIndex(18f)
                )
            }

            // Draggable Floating Rounded-Square Buttons (Physical LTR coordinate space so drag matches finger 1:1 on Arabic RTL)
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(16f)
                ) {
                    modernHudSlots
                        .filter { it.visible && it.id != HudLayoutManager.BTN_ELEVATION }
                        .forEach { slot ->
                            val (icon, desc, isActive, activeColor, rotation, badge, action) = when (slot.id) {
                                HudLayoutManager.BTN_LAYERS -> HudSlotRender(
                                    icon = Icons.Filled.Layers,
                                    desc = "الطبقات",
                                    action = {
                                        layersInitialTab = 0
                                        sheet = ActiveSheet.LAYERS
                                    }
                                )
                                HudLayoutManager.BTN_COMPASS -> HudSlotRender(
                                    icon = Icons.Filled.Explore,
                                    desc = "البوصلة وتوجيه الشمال",
                                    rotation = -camera.bearing.toFloat(),
                                    action = { vm.mapController.resetNorth() }
                                )
                                HudLayoutManager.BTN_SEARCH -> HudSlotRender(
                                    icon = Icons.Filled.Search,
                                    desc = "بحث عن وجهة",
                                    action = { sheet = ActiveSheet.SEARCH }
                                )
                                HudLayoutManager.BTN_ROUTE -> HudSlotRender(
                                    icon = Icons.Filled.Route,
                                    desc = "مسار وتوجيه",
                                    active = nav.active || nav.previewMode,
                                    action = { sheet = ActiveSheet.TRIP_PLANNER }
                                )
                                HudLayoutManager.BTN_RECORD_TRAIL -> HudSlotRender(
                                    icon = if (phoneRecording) Icons.Filled.StopCircle else Icons.Filled.FiberManualRecord,
                                    desc = if (phoneRecording) "إيقاف تسجيل المسار" else "تسجيل مسار",
                                    active = phoneRecording,
                                    activeColor = SayRed,
                                    badge = if (phoneRecording) "REC" else null,
                                    action = { vm.toggleTrailRecording() }
                                )
                                HudLayoutManager.BTN_SAVED_GPX -> HudSlotRender(
                                    icon = Icons.Filled.Bookmark,
                                    desc = "المحفوظات وملفات GPX",
                                    action = {
                                        layersInitialTab = 1
                                        sheet = ActiveSheet.LAYERS
                                    }
                                )
                                HudLayoutManager.BTN_SETTINGS -> HudSlotRender(
                                    icon = Icons.Filled.Settings,
                                    desc = "الإعدادات",
                                    action = { onOpenSettings() }
                                )
                                HudLayoutManager.BTN_AI_ADVISOR -> HudSlotRender(
                                    icon = Icons.Filled.AutoAwesome,
                                    desc = "المستشار الذكي",
                                    active = advisorState.loading || advisorVoiceCtrl.isListening(),
                                    action = {
                                        advisorInitialTab = 0
                                        sheet = ActiveSheet.AI_ADVISOR
                                    }
                                )
                                HudLayoutManager.BTN_DASHCAM -> HudSlotRender(
                                    icon = Icons.Filled.Videocam,
                                    desc = "الداش كام",
                                    action = { sheet = ActiveSheet.DASHCAM }
                                )
                                HudLayoutManager.BTN_CONVOY -> HudSlotRender(
                                    icon = Icons.Filled.Groups,
                                    desc = "القافلة",
                                    active = convoyState.active,
                                    badge = if (convoyState.active && convoyState.members.isNotEmpty()) convoyState.members.size.toString() else null,
                                    action = { sheet = ActiveSheet.CONVOY }
                                )
                                HudLayoutManager.BTN_FIND_CAR -> HudSlotRender(
                                    icon = Icons.Filled.DirectionsCar,
                                    desc = "العودة للسيارة",
                                    active = followCarActive,
                                    action = { if (isPhone) vm.findCar() else vm.locateMe() }
                                )
                                else -> return@forEach
                            }
                            DraggableModernHudButton(
                                slot = slot,
                                editMode = hudEditMode,
                                isDark = isNightUi,
                                icon = icon,
                                contentDescription = desc,
                                onClick = {
                                    hudWakeNonce++
                                    action()
                                },
                                onEnterEditMode = {
                                    hudWakeNonce++
                                    hudEditMode = true
                                    vm.emitToast("وضع تخصيص الواجهة — اسحب الأيقونات بحرية")
                                },
                                onMoved = { nx, ny ->
                                    HudLayoutManager.moveButton(isPhone, slot.id, nx, ny, snap = true)
                                },
                                active = isActive,
                                activeColor = activeColor,
                                iconRotationDeg = rotation,
                                badgeText = badge
                            )
                        }
                }
            }

            // Bottom-Center: Car Freshness Indicator (Phone Mode) + Dynamic Map Scale Bar
            if (!hudEditMode && !hasContextualCard && !hasAdvisorOverlay) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (drivingEnvMode == DrivingEnvMode.DESERT) 146.dp else 96.dp)
                        .zIndex(18f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isPhone && phoneState.car != null) {
                        val (freshText, isStale) = formatCarFreshnessArabic(phoneState.up, freshnessNowMs)
                        CarFreshnessChip(
                            freshnessText = freshText,
                            isStaleOver2Min = isStale,
                            isDark = isNightUi,
                            onRefreshNow = {
                                hudWakeNonce++
                                vm.refreshCarLocationNow(silent = false)
                            }
                        )
                    }
                    MapScaleBar(
                        zoom = camera.zoom,
                        latitude = camera.lat,
                        isDark = isNightUi,
                        useMetricUnits = useMetricUnits
                    )
                }
            }
        }

        // 3H. UNIVERSAL CORE 6-ICON CONTROL RAIL (+ / − / 2D-3D / Locate Me / Find My Car / Quick Hazard)
        //     + User-Added Secondary Shortcuts (Search, Layers, Compass, Settings, Record Trail, etc.)
        //     All 6 core icons are strictly pinned & non-deletable (onRemove = null) across ALL layouts.
        //     Can be dragged as one unified capsule block OR detached into 6 individual buttons in Edit Mode.
        val coreSearchFocus = searchMap.active && !hudEditMode
        val coreNavFocus = (nav.active || nav.previewMode) && !hudEditMode
        if (hudEditMode || (!coreSearchFocus && !hudIdleHidden)) {
            val coreScaleMult = if (coreNavFocus && !hudEditMode) 0.92f else 1.0f
            val coreCompact = isCompact || isLandscapeCar
            val coreIs3d = is3dMode || camera.tilt > 5.0
            val coreFollowActive = follow != FollowMode.FREE
            val coreFollowLabel = if (follow == FollowMode.FREE) "تحديد موقعي" else follow.label

            HudFreeCanvas(modifier = Modifier.fillMaxSize().zIndex(17f)) {
                if (!hudLayout.coreRailDetached) {
                    val corePos = anchorFor("core_controls")
                    DraggableHudSlot(
                        slotKey = "core_controls",
                        xFrac = corePos.xFrac,
                        yFrac = corePos.yFrac,
                        scale = corePos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_controls",
                        allowLongPressSelect = true,
                        onSelect = { selectSlot("core_controls") },
                        onDirectCustomize = { directCustomizeSlot("core_controls") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_controls", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_controls", s) },
                        onRemove = null
                    ) {
                        UnifiedCoreControlRail(
                            is3d = coreIs3d,
                            followIcon = follow.icon,
                            followActive = coreFollowActive,
                            followLabel = coreFollowLabel,
                            findCarActive = followCarActive,
                            hazardExpanded = hazardBarOpen,
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onZoomIn = {
                                hudWakeNonce++
                                vm.mapController.zoomIn()
                            },
                            onZoomOut = {
                                hudWakeNonce++
                                vm.mapController.zoomOut()
                            },
                            onToggle3d = {
                                hudWakeNonce++
                                vm.toggleNavigation3d()
                            },
                            onLocateMe = {
                                hudWakeNonce++
                                vm.cycleFollow()
                            },
                            onFindCar = {
                                hudWakeNonce++
                                if (isPhone) vm.findCar() else vm.locateMe()
                            },
                            onToggleHazard = {
                                hudWakeNonce++
                                hazardBarOpen = !hazardBarOpen
                            },
                            onInstantHazardDrop = {
                                hudWakeNonce++
                                hazardBarOpen = false
                                vm.quickDropLastHazard()
                            }
                        )
                    }
                } else {
                    // Detached Mode (activated only in Edit Mode): all 6 core icons stay strictly pinned & non-deletable!
                    val zoomInPos = anchorFor("core_zoom_in")
                    DraggableHudSlot(
                        slotKey = "core_zoom_in",
                        xFrac = zoomInPos.xFrac,
                        yFrac = zoomInPos.yFrac,
                        scale = zoomInPos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_zoom_in",
                        onSelect = { selectSlot("core_zoom_in") },
                        onDirectCustomize = { directCustomizeSlot("core_zoom_in") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_zoom_in", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_zoom_in", s) },
                        onRemove = null
                    ) {
                        DetachedCoreControlPill(
                            icon = Icons.Filled.Add,
                            contentDescription = "تكبير الخريطة",
                            testTag = "zoom_in_btn",
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onClick = { hudWakeNonce++; vm.mapController.zoomIn() }
                        )
                    }

                    val zoomOutPos = anchorFor("core_zoom_out")
                    DraggableHudSlot(
                        slotKey = "core_zoom_out",
                        xFrac = zoomOutPos.xFrac,
                        yFrac = zoomOutPos.yFrac,
                        scale = zoomOutPos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_zoom_out",
                        onSelect = { selectSlot("core_zoom_out") },
                        onDirectCustomize = { directCustomizeSlot("core_zoom_out") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_zoom_out", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_zoom_out", s) },
                        onRemove = null
                    ) {
                        DetachedCoreControlPill(
                            icon = Icons.Filled.Remove,
                            contentDescription = "تصغير الخريطة",
                            testTag = "zoom_out_btn",
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onClick = { hudWakeNonce++; vm.mapController.zoomOut() }
                        )
                    }

                    val tiltPos = anchorFor("core_3d")
                    DraggableHudSlot(
                        slotKey = "core_3d",
                        xFrac = tiltPos.xFrac,
                        yFrac = tiltPos.yFrac,
                        scale = tiltPos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_3d",
                        onSelect = { selectSlot("core_3d") },
                        onDirectCustomize = { directCustomizeSlot("core_3d") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_3d", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_3d", s) },
                        onRemove = null
                    ) {
                        DetachedCoreControlPill(
                            icon = Icons.Filled.ViewInAr,
                            contentDescription = if (coreIs3d) "العودة لوضع 2D" else "تفعيل وضع 3D",
                            testTag = "tilt_3d_btn",
                            label = if (coreIs3d) "3D" else "2D",
                            active = coreIs3d,
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onClick = { hudWakeNonce++; vm.toggleNavigation3d() }
                        )
                    }

                    val locatePos = anchorFor("core_locate")
                    DraggableHudSlot(
                        slotKey = "core_locate",
                        xFrac = locatePos.xFrac,
                        yFrac = locatePos.yFrac,
                        scale = locatePos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_locate",
                        onSelect = { selectSlot("core_locate") },
                        onDirectCustomize = { directCustomizeSlot("core_locate") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_locate", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_locate", s) },
                        onRemove = null
                    ) {
                        DetachedCoreControlPill(
                            icon = follow.icon,
                            contentDescription = coreFollowLabel,
                            testTag = "side_follow_btn",
                            active = coreFollowActive,
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onClick = { hudWakeNonce++; vm.cycleFollow() }
                        )
                    }

                    val carPos = anchorFor("core_car")
                    DraggableHudSlot(
                        slotKey = "core_car",
                        xFrac = carPos.xFrac,
                        yFrac = carPos.yFrac,
                        scale = carPos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_car",
                        onSelect = { selectSlot("core_car") },
                        onDirectCustomize = { directCustomizeSlot("core_car") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_car", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_car", s) },
                        onRemove = null
                    ) {
                        DetachedCoreControlPill(
                            icon = Icons.Filled.DirectionsCar,
                            contentDescription = "تحديد سيارتي",
                            testTag = "side_find_car_btn",
                            active = followCarActive,
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onClick = { hudWakeNonce++; if (isPhone) vm.findCar() else vm.locateMe() }
                        )
                    }

                    val hazardPos = anchorFor("core_hazard")
                    DraggableHudSlot(
                        slotKey = "core_hazard",
                        xFrac = hazardPos.xFrac,
                        yFrac = hazardPos.yFrac,
                        scale = hazardPos.scale * coreScaleMult,
                        containerWidthPx = containerW,
                        containerHeightPx = containerH,
                        editMode = hudEditMode,
                        selected = selectedHudKey == "core_hazard",
                        allowLongPressSelect = false,
                        onSelect = { selectSlot("core_hazard") },
                        onDirectCustomize = { directCustomizeSlot("core_hazard") },
                        onPositionCommitted = { x, y -> AppPrefs.moveHudWidget(isPhone, "core_hazard", x, y) },
                        onScaleCommitted = { s -> AppPrefs.scaleHudWidget(isPhone, "core_hazard", s) },
                        onRemove = null
                    ) {
                        DetachedCoreControlPill(
                            icon = Icons.Filled.Warning,
                            contentDescription = "إرسال تحذير طريق",
                            testTag = "quick_hazard_btn",
                            active = hazardBarOpen,
                            isHazard = true,
                            compact = coreCompact,
                            editMode = hudEditMode,
                            onClick = { hudWakeNonce++; hazardBarOpen = !hazardBarOpen },
                            onLongClick = {
                                hudWakeNonce++
                                hazardBarOpen = false
                                vm.quickDropLastHazard()
                            }
                        )
                    }
                }

                // Secondary User-Added Shortcuts (Search, Layers, Compass, Settings, Record Trail, etc.)
                // Rendered universally across Classic & Pro layouts so users can pin extra tools beside the 6 core icons!
                if (hudEditMode || (!coreNavFocus && !carCockpitMode)) {
                    hudLayout.shortcuts.forEach { pin ->
                        val spec = HudShortcutCatalog.byId(pin.id) ?: return@forEach
                        val key = "sc_${pin.id}"
                        DraggableHudSlot(
                            slotKey = key,
                            xFrac = pin.xFrac,
                            yFrac = pin.yFrac,
                            scale = pin.scale,
                            containerWidthPx = containerW,
                            containerHeightPx = containerH,
                            editMode = hudEditMode,
                            selected = selectedHudKey == key,
                            onSelect = { selectSlot(key) },
                            onDirectCustomize = { directCustomizeSlot(key) },
                            onPositionCommitted = { x, y -> AppPrefs.moveHudShortcut(isPhone, pin.id, x, y) },
                            onScaleCommitted = { s -> AppPrefs.scaleHudShortcut(isPhone, pin.id, s) },
                            onRemove = {
                                if (selectedHudKey == key) selectedHudKey = null
                                AppPrefs.removeHudShortcut(isPhone, pin.id)
                            }
                        ) {
                            FloatingShortcutButton(
                                spec = spec,
                                compact = isCompact,
                                editMode = hudEditMode,
                                onClick = { triggerCustomShortcut(pin.id) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Contextual Floating Cards (Faster Route Alert / Smart Commute / Long-Drive Rest Reminder / Hazard Alert / Drop Bar / Selected Hazard / Route Preview / Smart Identify)
        if (!hudEditMode && hasAdvisorOverlay) {
            val cockpitAtBottom = !isLandscapeCar && (carCockpitMode && !searchMap.active)
            Column(
                modifier = if (cockpitAtBottom) {
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 12.dp, end = 12.dp)
                        .zIndex(25f)
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = if (isLandscapeCar) 460.dp else 560.dp)
                        .navigationBarsPadding()
                        .padding(
                            start = if (isCompact) 10.dp else 12.dp,
                            end = if (isCompact) 10.dp else 12.dp,
                            bottom = if (isLandscapeCar) 80.dp else if (isCompact) 92.dp else 104.dp
                        )
                        .zIndex(25f)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)
            ) {
                if (advisorVoiceListening) {
                    val recSec = advisorVoiceCtrl.recordingSeconds()
                    val partialSpoken = advisorVoiceCtrl.partialText()
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xF57F1D1D),
                        border = BorderStroke(1.5.dp, Color(0xFFFCA5A5)),
                        shadowElevation = 9.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advisor_voice_listening_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FiberManualRecord,
                                contentDescription = "جاري التسجيل الصوتي",
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (advisorVoiceCtrl.isDirectAudio()) {
                                        if (advisorVoiceCtrl.hasHeardSpeech()) {
                                            "🎤 أسمعك (${recSec} ث) — يُرسل تلقائياً"
                                        } else {
                                            "🎤 تكلّم الآن (${recSec} ث)…"
                                        }
                                    } else {
                                        "🎤 جاري الاستماع لك الآن…"
                                    },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (partialSpoken.isNotBlank()) {
                                    Text(
                                        text = partialSpoken,
                                        color = Color(0xFFFECACA),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    advisorVoiceCtrl.cancel()
                                    advisorInitialTab = 0
                                    sheet = ActiveSheet.AI_ADVISOR
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("advisor_voice_open_sheet_btn")
                            ) {
                                Text("كتابة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { advisorVoiceCtrl.stop() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF991B1B)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("advisor_voice_send_btn")
                            ) {
                                Text("إرسال", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                } else if (advisorState.loading) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xF20F172A),
                        border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.8f)),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("advisor_voice_thinking_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = SayAccent,
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "✨ مستشار سيارتي يستمع لسؤالك ويجهّز الرد…",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                advisorState.floatingCard?.let { aiReply ->
                    SmartAdvisorCarCard(
                        reply = aiReply,
                        onExecuteAction = { act, q -> executeAdvisorAction(act, q) },
                        onReplayVoice = { VoiceEngine.sayAdvisorReply(aiReply.spokenSummary) },
                        onOpenFullAdvisor = {
                            vm.dismissAdvisorCarCard()
                            advisorInitialTab = 0
                            sheet = ActiveSheet.AI_ADVISOR
                        },
                        onDismiss = { vm.dismissAdvisorCarCard() },
                        onNavigatePlace = { p ->
                            vm.dismissAdvisorCarCard()
                            sheet = ActiveSheet.NONE
                            vm.startNavigation(p.lat, p.lng, p.name)
                        },
                        onShowPlaceOnMap = { p ->
                            vm.dismissAdvisorCarCard()
                            sheet = ActiveSheet.NONE
                            vm.showPlacesOnMap(p.name, listOf(p), selectedIndex = 0)
                        }
                    )
                }
                if (showAdvisorErrorCard) {
                    SmartAdvisorErrorCard(
                        errorMessage = advisorState.error.orEmpty(),
                        onRetryVoice = {
                            vm.clearAdvisorError()
                            advisorVoiceCtrl.start()
                        },
                        onOpenFullAdvisor = {
                            vm.clearAdvisorError()
                            advisorInitialTab = 0
                            sheet = ActiveSheet.AI_ADVISOR
                        },
                        onDismiss = { vm.clearAdvisorError() }
                    )
                }
            }
        }
        val showDesertStrip = drivingEnvMode == DrivingEnvMode.DESERT && !hudEditMode && !carCockpitMode && !layoutPreviewActive && !hudIdleHidden
        val showBottomContextStack = !hudEditMode && hasContextualCard
        if (showBottomContextStack || showDesertStrip) {
            val bottomClearance = if (showBottomContextStack) {
                if (isLandscapeCar) 76.dp else if (isCompact) 88.dp else 100.dp
            } else {
                if (uiLayoutStyle != UiLayoutStyle.CLASSIC) 74.dp else 86.dp
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = if (isLandscapeCar) 430.dp else 560.dp)
                    .navigationBarsPadding()
                    .padding(
                        start = if (isCompact) 10.dp else 12.dp,
                        end = if (isCompact) 10.dp else 12.dp,
                        bottom = bottomClearance
                    )
                    .zIndex(21f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Dedicated Desert Mode Floating Command Strip — ALWAYS stacks cleanly ABOVE destination/contextual cards with 10dp spacing!
                AnimatedVisibility(
                    visible = showDesertStrip,
                    enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                    exit = fadeOut(tween(420)) + slideOutVertically { it / 2 }
                ) {
                    val savedCampSpot by AppPrefs.savedCampSpot.collectAsState()
                    val hasCamp = (convoyState.campSpot ?: savedCampSpot) != null
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xCC0A1322),
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.55f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier.testTag("desert_mode_command_strip")
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DesertStripChip(
                                label = if (convoyState.active) "القافلة (${convoyState.members.size})" else "القافلة 🚙",
                                accent = if (convoyState.latestSosMember != null) SayRed else SayAccent,
                                onClick = { sheet = ActiveSheet.CONVOY },
                                tag = "desert_strip_convoy"
                            )
                            DesertStripChip(
                                label = if (hasCamp) "توجيه للمخيم ⛺" else "ثبّت المخيم ⛺",
                                accent = if (hasCamp) SayGreen else SayBlue,
                                onClick = {
                                    if (hasCamp) vm.navigateToCampSpot() else vm.setConvoyCampSpotHere()
                                },
                                tag = "desert_strip_camp"
                            )
                            DesertStripChip(
                                label = "رادار الكشتة 🧭",
                                accent = Color(0xFF38BDF8),
                                onClick = { openDesertGuideAtCurrent() },
                                tag = "desert_strip_kashta_radar"
                            )
                            DesertStripChip(
                                label = when (towerOpFilter) {
                                    1 -> "أقرب برج STC 📡"
                                    3 -> "أقرب برج موبايلي 📡"
                                    4 -> "أقرب برج زين 📡"
                                    else -> "أقرب برج 📡"
                                },
                                accent = Color(0xFFA855F7),
                                onClick = { vm.findNearestTower() },
                                tag = "desert_strip_nearest_tower"
                            )
                            DesertStripChip(
                                label = if (backMode) "أثر العودة ✅" else "ارجع على أثري",
                                accent = if (backMode) SayGreen else Color(0xFFF59E0B),
                                onClick = { vm.toggleBackMode() },
                                tag = "desert_strip_back_trail"
                            )
                            DesertStripChip(
                                label = if (nightRoadDimmer) "تعتيم مفعل 🌙" else "تعتيم ليلي 🌙",
                                accent = if (nightRoadDimmer) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                                onClick = { vm.toggleNightRoadDimmer() },
                                tag = "desert_strip_night_dimmer"
                            )
                            if (convoyState.active || hasCamp) {
                                DesertStripChip(
                                    label = "إظهار الكل",
                                    accent = Color(0xFFA78BFA),
                                    onClick = { vm.fitAllConvoyOnMap() },
                                    tag = "desert_strip_fit_convoy"
                                )
                            }
                        }
                    }
                }
                if (showBottomContextStack) {
                if (showFasterRouteBanner) {
                    nav.fasterRoute?.let { suggestion ->
                        FasterRouteAlertBanner(
                            suggestion = suggestion,
                            isDark = isNightUi,
                            onAccept = { vm.acceptFasterRoute() },
                            onDismiss = { vm.dismissFasterRoute() }
                        )
                    }
                }
                if (showSmartCommute) {
                    smartCommute?.let { sc ->
                        SmartCommuteChip(
                            commute = sc,
                            isDark = isNightUi,
                            onNavigate = { vm.startNavigation(sc.pin.lat, sc.pin.lng, sc.pin.name) },
                            onDismiss = { vm.dismissSmartCommute() }
                        )
                    }
                }
                longDriveMinutes?.let { mins ->
                    LongDriveRestBanner(
                        drivingMinutes = mins,
                        onFindRestStop = {
                            vm.dismissLongDriveReminder()
                            val coffee = kNearbyCats.firstOrNull { it.id == "cafe" } ?: kNearbyCats.first()
                            if (nav.active) vm.searchAlongRoute(coffee) else vm.searchNearbyOnMap(coffee)
                        },
                        onDismiss = { vm.dismissLongDriveReminder() }
                    )
                }
                activeHazardWarning?.let { warn ->
                    ActiveHazardAlertBanner(
                        warning = warn,
                        onConfirm = { vm.confirmRoadHazard(warn.hazard.id) },
                        onGone = { vm.markRoadHazardGone(warn.hazard.id) },
                        onDismiss = { vm.dismissActiveHazardWarning() }
                    )
                }
                if (hazardBarOpen) {
                    QuickHazardDropBar(
                        convoyActive = convoyState.active,
                        lastType = lastHazardType,
                        onDrop = { type ->
                            hazardBarOpen = false
                            vm.reportRoadHazard(type)
                        },
                        onOpenSheet = {
                            hazardBarOpen = false
                            sheet = ActiveSheet.HAZARDS
                        },
                        onDismiss = { hazardBarOpen = false }
                    )
                } else if (selectedHazard != null) {
                    val sel = selectedHazard!!
                    SelectedHazardPopupCard(
                        hazard = sel,
                        userOrigin = vm.currentUserOrigin(),
                        isOwner = sel.userId == vm.currentUserId() || sel.userId == "local",
                        isFromMyConvoy = convoyState.active && sel.convoyCode.equals(convoyState.code, ignoreCase = true),
                        onConfirm = { vm.confirmRoadHazard(sel.id) },
                        onGone = { vm.markRoadHazardGone(sel.id) },
                        onNavigate = {
                            vm.selectHazard(null)
                            vm.startNavigation(sel.lat, sel.lng, sel.type.label)
                        },
                        onDelete = { vm.deleteRoadHazard(sel.id) },
                        onDismiss = { vm.selectHazard(null) }
                    )
                } else if (selectedTower != null) {
                    val selT = selectedTower ?: return@Column
                    val nearT = nearestTower
                    val isNear = nearT != null &&
                        GeoMath.meters(selT.lat, selT.lng, nearT.lat, nearT.lng) < 40.0
                    SelectedTowerPopupCard(
                        tower = selT,
                        isNearest = isNear,
                        userOrigin = vm.currentUserOrigin(),
                        activeOperatorFilter = towerOpFilter,
                        onSelectOperatorFilter = { vm.setTowerOperatorFilter(it) },
                        onFindNearest = { vm.findNearestTower() },
                        onNavigate = {
                            vm.selectTower(null)
                            vm.startNavigation(selT.lat, selT.lng, "برج ${selT.displayLabel}")
                        },
                        onDismiss = { vm.selectTower(null) }
                    )
                } else if (nav.previewMode && nav.route != null) {
                    RoutePreviewCard(
                        nav = nav,
                        onSelectRoute = { vm.selectAlternativeRoute(it) },
                        onSelectPref = { vm.setRoutePreference(it) },
                        onAddStop = { sheet = ActiveSheet.ADD_STOP },
                        onRemoveStop = { vm.removeWaypointStop(it) },
                        onStartNav = { vm.confirmStartNavigation() },
                        onCancel = { vm.stopNavigation() }
                    )
                } else if (identify.visible) {
                    IdentifyBubbleCard(
                        lat = identify.lat,
                        lng = identify.lng,
                        hits = identify.hits,
                        loading = identify.loading,
                        failed = identify.failed,
                        offlineOnly = identify.offlineOnly,
                        distanceText = identify.distanceText,
                        onNavigate = {
                            val top = identify.hits.firstOrNull()
                            val la = top?.lat ?: identify.lat
                            val lo = top?.lng ?: identify.lng
                            if (la != null && lo != null) {
                                val title = top?.title ?: "موقع محدد"
                                vm.clearIdentify()
                                vm.startNavigation(la, lo, title)
                            }
                        },
                        onSavePin = {
                            val top = identify.hits.firstOrNull()
                            val la = top?.lat ?: identify.lat
                            val lo = top?.lng ?: identify.lng
                            if (la != null && lo != null) {
                                val title = top?.title ?: ""
                                vm.clearIdentify()
                                pinDraft = Triple(la, lo, title)
                            }
                        },
                        onDetails = {
                            val top = identify.hits.firstOrNull()
                            val la = top?.lat ?: identify.lat
                            val lo = top?.lng ?: identify.lng
                            if (la != null && lo != null) {
                                val topTitle = top?.title ?: "تفاصيل الموقع"
                                selectedPlace = Place(topTitle, top?.sub ?: "", la, lo)
                                sheet = ActiveSheet.PLACE
                            }
                        },
                        onSelectHit = { chosen ->
                            val la = chosen.lat ?: identify.lat
                            val lo = chosen.lng ?: identify.lng
                            if (la != null && lo != null) {
                                selectedPlace = Place(chosen.title, chosen.sub ?: "", la, lo)
                                sheet = ActiveSheet.PLACE
                            }
                        },
                        onRetry = { vm.retryIdentify() },
                        onDismiss = { vm.clearIdentify() }
                    )
                }
                }
            }
        }

        // 4A. Map-First Search Explorer Overlay (also supports On-Route search during active navigation!)
        val showSearchMapOverlay = searchMap.active && !hudEditMode && !nav.previewMode &&
            (!nav.active || searchMap.alongRoute)

        AnimatedVisibility(
            visible = showSearchMapOverlay,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp)
                .zIndex(24f)
        ) {
            MapSearchTopStrip(
                state = searchMap,
                onPickCategory = { cat ->
                    if (searchMap.alongRoute) vm.searchAlongRoute(cat) else vm.searchNearbyOnMap(cat)
                },
                onSelectFilter = { f -> vm.setSearchFilter(f) },
                onOpenSearchInput = { sheet = ActiveSheet.SEARCH },
                onVoiceSearch = { mapVoiceSearch.start() },
                onToggleSort = { vm.toggleSearchSort() },
                onClose = { vm.clearMapSearch() }
            )
        }

        AnimatedVisibility(
            visible = showSearchMapOverlay && searchMap.results.isNotEmpty(),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
                .zIndex(24f)
        ) {
            MapSearchBottomDeck(
                state = searchMap,
                recommendedIds = recommendedPlaces,
                reviews = selectedPlaceReviews,
                reviewsLoading = reviewsLoading,
                aiComparison = advisorState.placeComparison,
                aiCompareLoading = advisorState.compareLoading,
                onRequestAiCompare = { vm.compareCurrentSearchPlaces() },
                onClearAiCompare = { vm.clearPlaceComparison() },
                onSelectIndex = { idx -> vm.selectSearchResult(idx, zoomToPin = true) },
                onStartNav = { p -> vm.startNavigation(p.lat, p.lng, p.name) },
                onAddRouteStop = { p -> vm.addStopFromMapSearch(p) },
                onOpenDetails = { p ->
                    selectedPlace = p
                    sheet = ActiveSheet.PLACE
                },
                onSavePin = { p ->
                    pinDraft = Triple(p.lat, p.lng, p.name)
                },
                onToggleRecommend = { p -> vm.togglePlaceRecommendation(p) },
                onSubmitReview = { p, rating, rec, note -> vm.submitPlaceReview(p, rating, rec, note) }
            )
        }

        // 4A-1B. Professional Selectable UI Layouts (CarPlay Luxury / MBUX Split / Minimal Clean) — live & previewable!
        if (proLayoutActive) {
            val proState = ProLayoutState(
                isLandscapeCar = isLandscapeCar,
                isPhone = isPhone,
                is3dMode = is3dMode || camera.tilt > 5.0,
                envMode = drivingEnvMode,
                speed = speed,
                nav = nav,
                linkLabel = sharedLinkLabel,
                linkDotColor = sharedLinkDotColor,
                gpsConnected = if (!isPhone) carStatus.pos != null else userPos != null,
                btConnected = if (!isPhone) carStatus.btOk else phoneBtFreshTop,
                followCarActive = followCarActive,
                nightRoadDimmer = nightRoadDimmer,
                isRecordingTrail = phoneRecording,
                advisorLoading = advisorState.loading,
                advisorListening = advisorVoiceCtrl.isListening(),
                previewBannerOffsetTop = if (layoutPreviewActive) 106.dp else 0.dp,
                isVirtualPreviewSimulated = layoutPreviewActive && previewSimulateDrive,
                hudIdleHidden = hudIdleHidden && !layoutPreviewActive && !hudEditMode,
                hideTopBarForNav = showTopContextBanner,
                hideBottomDock = hasContextualCard || hasAdvisorOverlay
            )
            val proCallbacks = ProLayoutCallbacks(
                onZoomIn = { hudWakeNonce++; vm.mapController.zoomIn() },
                onZoomOut = { hudWakeNonce++; vm.mapController.zoomOut() },
                onToggle3d = { hudWakeNonce++; vm.toggleNavigation3d() },
                onLocateMe = { hudWakeNonce++; vm.cycleFollow() },
                onFindCar = { hudWakeNonce++; if (isPhone) vm.findCar() else vm.locateMe() },
                onOpenSearch = { hudWakeNonce++; sheet = ActiveSheet.SEARCH },
                onVoiceAdvisor = {
                    hudWakeNonce++
                    vm.clearAdvisorError()
                    advisorVoiceCtrl.start()
                },
                onOpenFullAdvisor = {
                    hudWakeNonce++
                    advisorInitialTab = 0
                    sheet = ActiveSheet.AI_ADVISOR
                },
                onToggleEnvMode = { env -> hudWakeNonce++; vm.setDrivingEnvMode(env) },
                onToggleNightDimmer = { hudWakeNonce++; vm.toggleNightRoadDimmer() },
                onOpenDashcamSetup = { hudWakeNonce++; sheet = ActiveSheet.DASHCAM },
                onQuickHome = {
                    hudWakeNonce++
                    val home = vm.findSavedQuickDestination(listOf("بيت", "منزل", "home", "البيت"))
                    if (home != null) vm.startNavigation(home.lat, home.lng, home.name)
                    else {
                        vm.emitToast("احفظ موقع باسم «البيت» للتوجيه بضغطة واحدة — جاري فتح البحث")
                        sheet = ActiveSheet.SEARCH
                    }
                },
                onQuickWork = {
                    hudWakeNonce++
                    val work = vm.findSavedQuickDestination(listOf("عمل", "دوام", "شغل", "مكتب", "work", "العمل"))
                    if (work != null) vm.startNavigation(work.lat, work.lng, work.name)
                    else {
                        vm.emitToast("احفظ موقع باسم «العمل» للتوجيه بضغطة واحدة — جاري فتح البحث")
                        sheet = ActiveSheet.SEARCH
                    }
                },
                onQuickKashta = { hudWakeNonce++; sheet = ActiveSheet.PINS },
                onOpenLayers = { hudWakeNonce++; sheet = ActiveSheet.LAYERS },
                onToggleRecordTrail = { hudWakeNonce++; vm.toggleTrailRecording() },
                onOpenMoreTools = { hudWakeNonce++; sheet = ActiveSheet.MORE },
                onOpenLayoutStudio = { hudWakeNonce++; sheet = ActiveSheet.LAYOUT_STUDIO },
                onEditHudLayout = {
                    hudWakeNonce++
                    hudEditMode = true
                    selectedHudKey = "core_controls"
                }
            )
            Box(modifier = Modifier.fillMaxSize().zIndex(14f)) {
                when (effectiveLayout) {
                    UiLayoutStyle.CARPLAY_PRO -> CarPlayProLayoutOverlay(state = proState, cb = proCallbacks)
                    UiLayoutStyle.MBUX_SPLIT -> MbuxSplitProLayoutOverlay(state = proState, cb = proCallbacks)
                    UiLayoutStyle.MINIMAL_CLEAN -> MinimalCleanProLayoutOverlay(state = proState, cb = proCallbacks)
                    else -> Unit
                }
            }
        }
        } // end CompositionLocalProvider(LocalHudDark, LocalMapDark)

        // 4A-1C. Interactive Live Virtual Preview Comparison Bar (1-tap switcher across all 3 Pro designs + Auto + Classic!)
        AnimatedVisibility(
            visible = layoutPreviewActive && sheet == ActiveSheet.NONE,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 680.dp)
                .zIndex(26f)
        ) {
            LiveLayoutComparisonBar(
                previewStyle = previewLayoutStyle,
                simulateDriving = previewSimulateDrive,
                onSelectPreviewStyle = { style ->
                    previewLayoutStyle = style
                    if (style != UiLayoutStyle.CLASSIC) {
                        AppPrefs.setCarCockpitMode(false)
                    }
                },
                onToggleSimulateDriving = { previewSimulateDrive = !previewSimulateDrive },
                onOpenCardsComparison = { sheet = ActiveSheet.LAYOUT_STUDIO },
                onApplyAndSave = {
                    AppPrefs.setUiLayoutStyle(previewLayoutStyle)
                    layoutPreviewActive = false
                    vm.emitToast("تم اعتماد «${previewLayoutStyle.titleAr}» بنجاح ✅")
                },
                onCancelPreview = {
                    layoutPreviewActive = false
                }
            )
        }

        // 4A-3. Oversized Car Head-Unit Cockpit Mode (Landscape-optimized giant buttons & hands-free voice!)
        val showCarCockpit = carCockpitMode && !hudEditMode && !searchMap.active && !hudIdleHidden
        AnimatedVisibility(
            visible = showCarCockpit,
            enter = if (isLandscapeCar) fadeIn() + slideInHorizontally { -it / 2 } else fadeIn() + slideInVertically { it / 2 },
            exit = if (isLandscapeCar) fadeOut() + slideOutHorizontally { -it / 2 } else fadeOut() + slideOutVertically { it / 2 },
            modifier = if (isLandscapeCar) {
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width((screenWidth * 0.36f).coerceIn(260.dp, 360.dp))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp)
                    .zIndex(19f)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((maxHeight * 0.46f).coerceIn(290.dp, 380.dp))
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .zIndex(19f)
            }
        ) {
            CarLandscapeCockpitOverlay(
                speed = speed,
                nav = nav,
                envMode = drivingEnvMode,
                advisorLoading = advisorState.loading,
                advisorListening = advisorVoiceCtrl.isListening(),
                onVoiceAdvisorTap = {
                    vm.clearAdvisorError()
                    advisorVoiceCtrl.start()
                },
                onQuickHazardTap = { hazardBarOpen = !hazardBarOpen },
                onHomeTap = {
                    val home = vm.findSavedQuickDestination(listOf("بيت", "منزل", "home", "البيت"))
                    if (home != null) vm.startNavigation(home.lat, home.lng, home.name)
                    else sheet = ActiveSheet.SEARCH
                },
                onParkingTap = { sheet = ActiveSheet.PARKING },
                onToggleEnvMode = {
                    val next = if (drivingEnvMode == DrivingEnvMode.CITY) DrivingEnvMode.DESERT else DrivingEnvMode.CITY
                    vm.setDrivingEnvMode(next)
                },
                onZoomIn = { vm.mapController.zoomIn() },
                onZoomOut = { vm.mapController.zoomOut() },
                onExitCockpit = { AppPrefs.setCarCockpitMode(false) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // 4B. Compact Home-Screen App Update Notification Pill (appears only when a newer version is ready to download)
        val activeUpdate = updateNotice
        AnimatedVisibility(
            visible = activeUpdate != null && !hudEditMode && !nav.active && !nav.previewMode && !searchMap.active,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 46.dp, start = 14.dp, end = 14.dp)
                .zIndex(22f)
        ) {
            if (activeUpdate != null) {
                val darkPill = isNightUi
                Surface(
                    onClick = { sheet = ActiveSheet.APP_UPDATE },
                    shape = RoundedCornerShape(999.dp),
                    color = if (darkPill) Color(0xF00A2218) else Color(0xF7ECFDF5),
                    border = BorderStroke(1.2.dp, if (darkPill) SayGreen.copy(alpha = 0.72f) else Color(0xFF16A34A)),
                    shadowElevation = 7.dp,
                    modifier = Modifier.testTag("home_update_notice_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = "تحديث متاح",
                            tint = if (darkPill) SayGreen else Color(0xFF15803D),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "تحديث جديد (${activeUpdate.versionLabel}) • اضغط للتنزيل",
                            color = if (darkPill) Color.White else Color(0xFF064E3B),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { AppUpdateMonitor.dismissCurrent() },
                            modifier = Modifier.testTag("home_update_notice_dismiss")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "إخفاء إشعار التحديث",
                                tint = if (darkPill) Color(0xFFCBD5E1) else Color(0xFF166534),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4C. Live Convoy SOS Floating Rescue Banner (visible on BOTH City & Desert maps!)
        val activeSos = convoyState.latestSosMember
        AnimatedVisibility(
            visible = activeSos != null && !hudEditMode,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 92.dp, start = 12.dp, end = 12.dp)
                .zIndex(24f)
        ) {
            if (activeSos != null) {
                val decodedSos = com.example.sayarati.model.ConvoyProtocolCodec.decode(activeSos.status, activeSos.statusNote)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF07F1D1D),
                    border = BorderStroke(1.5.dp, SayRed),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .testTag("map_convoy_sos_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${decodedSos.type.label} • ${activeSos.displayName}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (decodedSos.cleanNote.isNotBlank()) {
                                Text("«${decodedSos.cleanNote}»", color = Color(0xFFFECACA), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Button(
                            onClick = { vm.startNavigation(activeSos.lat, activeSos.lng, activeSos.displayName) },
                            colors = ButtonDefaults.buttonColors(containerColor = SayRed),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("map_convoy_sos_nav_btn")
                        ) {
                            Text("توجيه للإنقاذ", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // 5. HUD Edit Mode controls: Top Mini-Pill + Clean Bottom Customize Tray
        if (hudEditMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp)
                    .zIndex(30f)
            ) {
                HudEditBanner(
                    hasSelection = selectedHudKey != null,
                    selectedScale = currentSelectedScale(),
                    coreRailDetached = hudLayout.coreRailDetached,
                    onToggleCoreDetach = {
                        val detached = AppPrefs.toggleCoreRailDetached(isPhone)
                        selectedHudKey = if (detached) "core_zoom_in" else "core_controls"
                        vm.emitToast(
                            if (detached) "تم فك ارتباط أزرار الشريط الأساسي — اسحب كل زر بحرية"
                            else "تم دمج أزرار الشريط الأساسي ككتلة واحدة ✅"
                        )
                    },
                    onScaleChange = { applySelectedScale(it) },
                    onAddShortcut = { sheet = ActiveSheet.SHORTCUT_PICKER },
                    onReset = {
                        selectedHudKey = null
                        AppPrefs.resetHudLayout(isPhone)
                        HudLayoutManager.resetToDefault(isPhone)
                        vm.emitToast("تمت إعادة ترتيب الشاشة للوضع الافتراضي ✅")
                    },
                    onDone = {
                        hudEditMode = false
                        selectedHudKey = null
                    }
                )
            }

            HudCustomizeBottomTray(
                slots = modernHudSlots,
                coreRailDetached = hudLayout.coreRailDetached,
                isDark = isNightUi,
                onToggleSlot = { id, visible ->
                    HudLayoutManager.setVisible(isPhone, id, visible)
                },
                onToggleCoreDetached = {
                    val detached = AppPrefs.toggleCoreRailDetached(isPhone)
                    selectedHudKey = if (detached) "core_zoom_in" else "core_controls"
                    vm.emitToast(
                        if (detached) "تم فك ارتباط الأيقونات الأساسية الـ 6"
                        else "تم دمج الأيقونات الأساسية الـ 6 ككتلة واحدة ✅"
                    )
                },
                onResetDefault = {
                    selectedHudKey = null
                    AppPrefs.resetHudLayout(isPhone)
                    HudLayoutManager.resetToDefault(isPhone)
                    vm.emitToast("تمت إعادة الضبط الافتراضي للأيقونات ✅")
                },
                onSaveAndLock = {
                    hudEditMode = false
                    selectedHudKey = null
                    vm.emitToast("تم حفظ وقفل ترتيب الواجهة ✅")
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(30f)
            )
        }
    }

    // ---- Modal Bottom Sheets ----
    if (sheet != ActiveSheet.NONE) {
        ModalBottomSheet(
            onDismissRequest = { sheet = ActiveSheet.NONE },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF131C28)
        ) {
            when (sheet) {
                ActiveSheet.TRIP -> TripMenuSheet(
                    isPhone = isPhone,
                    isCompact = isCompactScreen,
                    phoneRecording = phoneRecording,
                    backMode = backMode,
                    convoyActive = convoyState.active,
                    convoyCount = convoyState.members.size,
                    onOpenAdvisor = {
                        advisorInitialTab = 0
                        sheet = ActiveSheet.AI_ADVISOR
                    },
                    onOpenPlanner = { sheet = ActiveSheet.TRIP_PLANNER },
                    onNewTrip = { vm.startNewTrip(); sheet = ActiveSheet.NONE },
                    onTogglePhoneRecord = { vm.togglePhoneRecording(); sheet = ActiveSheet.NONE },
                    onOpenHistory = { sheet = ActiveSheet.HISTORY },
                    onOpenConvoy = { sheet = ActiveSheet.CONVOY },
                    onShareLocation = { sheet = ActiveSheet.NONE; shareMyLocation() },
                    onOpenMesh = { sheet = ActiveSheet.MESH },
                    onToggleBack = { vm.toggleBackMode(); sheet = ActiveSheet.NONE },
                    onSavePin = { sheet = ActiveSheet.NONE; openPinAtCurrent() },
                    onOpenPins = { sheet = ActiveSheet.PINS },
                    onOpenHazards = { sheet = ActiveSheet.HAZARDS },
                    hazardsCount = roadHazards.size
                )
                ActiveSheet.HISTORY -> TripHistorySheetContent(
                    vm = vm,
                    onPreviewTrip = { trip ->
                        sheet = ActiveSheet.NONE
                        vm.previewTrip(trip)
                    },
                    onOpenSummary = { trip ->
                        sheet = ActiveSheet.NONE
                        summaryTrip = trip
                    },
                    onStartNewTrip = {
                        sheet = ActiveSheet.NONE
                        vm.startNewTrip()
                    }
                )
                ActiveSheet.WILD -> WildMenuSheet(
                    isCompact = isCompactScreen,
                    convoyActive = convoyState.active,
                    onOpenKashtaAdvisor = {
                        advisorInitialTab = 1
                        sheet = ActiveSheet.AI_ADVISOR
                    },
                    onOpenDesertSos = { sheet = ActiveSheet.DESERT_SOS },
                    onDesertGuide = { openDesertGuideAtCurrent() },
                    onConvoy = { sheet = ActiveSheet.CONVOY },
                    onNearestTower = { vm.findNearestTower(); sheet = ActiveSheet.NONE },
                    onGnss = { sheet = ActiveSheet.GNSS },
                    onOffline = { sheet = ActiveSheet.OFFLINE },
                    onPins = { sheet = ActiveSheet.PINS },
                    onLayers = { sheet = ActiveSheet.LAYERS }
                )
                ActiveSheet.MORE -> MoreMenuSheet(
                    isPhone = isPhone,
                    isCompact = isCompactScreen,
                    paired = phoneState.paired,
                    awakeAlways = awakeAlways,
                    autoGuardOnPark = autoGuardOnPark,
                    autoHideHud = autoHideHud,
                    carCockpitMode = carCockpitMode,
                    hasParkingSpot = parkingSpot != null,
                    convoyActive = convoyState.active,
                    convoyMemberCount = convoyState.members.size,
                    displayMode = displayMode,
                    isNightUi = isNightUi,
                    nightRoadDimmer = nightRoadDimmer,
                    solarHint = solarHint,
                    currentLayoutTitle = uiLayoutStyle.shortLabel,
                    onOpenDesertGuide = { openDesertGuideAtCurrent() },
                    onOpenConvoy = { sheet = ActiveSheet.CONVOY },
                    onOpenLayoutStudio = { sheet = ActiveSheet.LAYOUT_STUDIO },
                    onOpenDashcamHub = { sheet = ActiveSheet.DASHCAM },
                    onOpenSmartParking = { sheet = ActiveSheet.PARKING },
                    onToggleNightDimmer = {
                        vm.toggleNightRoadDimmer()
                        sheet = ActiveSheet.NONE
                    },
                    onToggleCarCockpit = {
                        val next = !carCockpitMode
                        AppPrefs.setCarCockpitMode(next)
                        sheet = ActiveSheet.NONE
                        vm.emitToast(if (next) "🚘 تم تفعيل وضع شاشة السيارة الكبير" else "تم إغلاق وضع شاشة السيارة")
                    },
                    onToggleAutoHideHud = {
                        val next = !autoHideHud
                        AppPrefs.setAutoHideHud(next)
                        vm.emitToast(if (next) "✨ الإخفاء التلقائي للأزرار أثناء القيادة مفعّل" else "الأزرار تبقى ظاهرة دائماً")
                    },
                    onCycleDisplayMode = { vm.cycleDisplayMode() },
                    onEditHudLayout = {
                        sheet = ActiveSheet.NONE
                        hudEditMode = true
                    },
                    onToggleAutoGuard = {
                        val next = !autoGuardOnPark
                        AppPrefs.setAutoGuardOnPark(next)
                        if (next && isPhone && phoneState.paired) {
                            PhoneGuardService.start(context)
                        }
                        vm.emitToast(if (next) "🛡️ الحارس التلقائي مفعّل — سينبّهك عند تشغيل السيارة أو تحريكها" else "تم إيقاف التفعيل التلقائي للحارس")
                    },
                    onCheckUpdate = { sheet = ActiveSheet.APP_UPDATE },
                    onVoiceAlerts = { sheet = ActiveSheet.VOICE_ALERTS },
                    onShareLocation = { sheet = ActiveSheet.NONE; shareMyLocation() },
                    onPair = {
                        sheet = ActiveSheet.NONE
                        if (isPhone) onOpenQrScanner() else showQrDialog = true
                    },
                    onUnpair = {
                        vm.unpairCar()
                        sheet = ActiveSheet.NONE
                    },
                    onMesh = { sheet = ActiveSheet.MESH },
                    onSync = { vm.syncNow(showSuccess = true); sheet = ActiveSheet.NONE },
                    onLook = { sheet = ActiveSheet.LOOK },
                    onTabs = { sheet = ActiveSheet.TABS },
                    onGpsSource = { sheet = ActiveSheet.NONE; showGpsDialog = true },
                    onToggleAwake = {
                        val next = !awakeAlways
                        AppPrefs.setAwakeAlways(next)
                        vm.emitToast(if (next) "☀️ الشاشة تبقى شغالة دائماً" else "الشاشة تنطفئ تلقائياً")
                    },
                    onSettings = { sheet = ActiveSheet.NONE; onOpenSettings() },
                    onAbout = { sheet = ActiveSheet.NONE; showAboutDialog = true }
                )
                ActiveSheet.LAYERS -> LayersSheetContent(
                    vm = vm,
                    onOpenOffline = { sheet = ActiveSheet.OFFLINE },
                    onOpenSettings = onOpenSettings,
                    onClose = {
                        layersInitialTab = 0
                        sheet = ActiveSheet.NONE
                    },
                    initialTab = layersInitialTab
                )
                ActiveSheet.SEARCH -> SearchSheetContent(
                    vm = vm,
                    navActive = nav.active,
                    onPlaceSelected = { p ->
                        sheet = ActiveSheet.NONE
                        vm.showPlacesOnMap(p.name, listOf(p), selectedIndex = 0)
                    },
                    onShowAllOnMap = { q, places, selIdx ->
                        sheet = ActiveSheet.NONE
                        vm.showPlacesOnMap(q, places, selectedIndex = selIdx)
                    },
                    onPickCategoryOnMap = { cat ->
                        sheet = ActiveSheet.NONE
                        vm.searchNearbyOnMap(cat)
                    },
                    onPickAlongRouteOnMap = { cat ->
                        sheet = ActiveSheet.NONE
                        vm.searchAlongRoute(cat)
                    },
                    onVoiceQueryOnMap = { spoken ->
                        sheet = ActiveSheet.NONE
                        vm.searchTextOnMap(spoken)
                    },
                    onNavigateToPin = { pin ->
                        sheet = ActiveSheet.NONE
                        vm.startNavigation(pin.lat, pin.lng, pin.name)
                    },
                    onSetHomeOrWork = { kind ->
                        val origin = vm.currentUserOrigin() ?: (camera.lat to camera.lng)
                        vm.saveHomeOrWorkPin(kind, origin.first, origin.second)
                    }
                )
                ActiveSheet.PLACE -> selectedPlace?.let { p ->
                    LaunchedEffect(p.name, p.lat, p.lng) {
                        vm.loadPlaceReviews(p)
                    }
                    val recKey = "${p.name}|${"%.4f".format(Locale.US, p.lat)}|${"%.4f".format(Locale.US, p.lng)}"
                    PlaceSheetContent(
                        place = p,
                        userOrigin = vm.currentUserOrigin(),
                        hits = if (identify.lat != null && identify.lng != null && GeoMath.meters(identify.lat!!, identify.lng!!, p.lat, p.lng) <= 250.0) identify.hits else emptyList(),
                        recommended = recKey in recommendedPlaces,
                        reviews = selectedPlaceReviews,
                        reviewsLoading = reviewsLoading,
                        onToggleRecommend = { vm.togglePlaceRecommendation(p) },
                        onSubmitReview = { rating, rec, note -> vm.submitPlaceReview(p, rating, rec, note) },
                        onStartNav = {
                            sheet = ActiveSheet.NONE
                            vm.startNavigation(p.lat, p.lng, p.name)
                        },
                        onSavePin = {
                            sheet = ActiveSheet.NONE
                            pinDraft = Triple(p.lat, p.lng, if (p.name == "موقع محدد") "" else p.name)
                        },
                        onOpenDesertGuide = {
                            desertGuideTarget = Triple(p.lat, p.lng, p.name)
                            sheet = ActiveSheet.DESERT_GUIDE
                        },
                        onCopyCoords = { copyText(it, "تم نسخ الإحداثية ✅") }
                    )
                }
                ActiveSheet.CONVOY -> ConvoySheetContent(
                    vm = vm,
                    onCopyCode = { copyText(it, "تم نسخ رمز القافلة ✅") },
                    onJumpToMember = { m ->
                        sheet = ActiveSheet.NONE
                        vm.pauseFollow()
                        vm.mapController.goTo(m.lat, m.lng, 16.0)
                    },
                    onNavigateToMember = { m ->
                        sheet = ActiveSheet.NONE
                        vm.startNavigation(m.lat, m.lng, m.displayName)
                    },
                    onOpenDesertGuide = { openDesertGuideAtCurrent() }
                )
                ActiveSheet.DESERT_GUIDE -> {
                    val target = desertGuideTarget ?: Triple(camera.lat, camera.lng, "موقعك الحالي")
                    val linkedCar = if (isPhone && phoneState.paired) phoneState.car else null
                    DesertGuideSheetContent(
                        lat = target.first,
                        lng = target.second,
                        locationLabel = target.third,
                        carLat = linkedCar?.lat,
                        carLng = linkedCar?.lng,
                        carName = if (linkedCar != null) phoneState.carName else null,
                        campSpot = convoyState.campSpot,
                        onSetCampHere = { vm.setConvoyCampSpotHere() },
                        onNavigateToCamp = {
                            sheet = ActiveSheet.NONE
                            vm.navigateToCampSpot()
                        },
                        onToggleBackTrail = { vm.toggleBackMode() },
                        backTrailActive = backMode,
                        onDesertPackChanged = { vm.refreshDesertNamesAfterImport() }
                    )
                }
                ActiveSheet.SHORTCUT_PICKER -> ShortcutPickerSheetContent(
                    isPhone = isPhone,
                    activeShortcutIds = hudLayout.shortcuts.map { it.id }.toSet(),
                    onToggleShortcut = { id ->
                        if (hudLayout.shortcuts.any { it.id == id }) {
                            AppPrefs.removeHudShortcut(isPhone, id)
                        } else {
                            AppPrefs.addHudShortcut(isPhone, id)
                        }
                    },
                    onDone = {
                        sheet = ActiveSheet.NONE
                        hudEditMode = true
                    }
                )
                ActiveSheet.VOICE_ALERTS -> VoiceAlertsSheetContent(
                    speedLimitFallback = speed.fallback,
                    onEditSpeedLimit = {
                        sheet = ActiveSheet.NONE
                        showSpeedDialog = true
                    }
                )
                ActiveSheet.APP_UPDATE -> AppUpdateSheetContent()
                ActiveSheet.LOOK -> LookSheetContent(vm = vm)
                ActiveSheet.TABS -> TabsSheetContent(phone = isPhone, vm = vm)
                ActiveSheet.GNSS -> GnssSheetContent(vm = vm)
                ActiveSheet.OFFLINE -> OfflinePickerSheetContent(vm = vm, onDone = { sheet = ActiveSheet.NONE })
                ActiveSheet.PINS -> PinsListSheetContent(
                    vm = vm,
                    onGoToPin = { pin ->
                        sheet = ActiveSheet.NONE
                        vm.pauseFollow()
                        vm.mapController.goTo(pin.lat, pin.lng, 16.0)
                    },
                    onNavToPin = { pin ->
                        sheet = ActiveSheet.NONE
                        vm.startNavigation(pin.lat, pin.lng, pin.name)
                    }
                )
                ActiveSheet.MESH -> MeshSecuritySheetContent(
                    vm = vm,
                    isPhone = isPhone,
                    onSendEmergencySms = { target ->
                        sheet = ActiveSheet.NONE
                        launchEmergencySms(target)
                    }
                )
                ActiveSheet.ADD_STOP -> AddStopSheetContent(
                    loading = quickStopsLoading,
                    quickStops = quickStops,
                    savedPins = savedPins,
                    onPickCategory = { cat -> vm.searchQuickStops(cat) },
                    onExploreAlongRouteOnMap = { cat ->
                        sheet = ActiveSheet.NONE
                        vm.searchAlongRoute(cat)
                    },
                    onAddStop = { stop ->
                        sheet = ActiveSheet.NONE
                        vm.addWaypointStop(stop)
                    }
                )
                ActiveSheet.HAZARDS -> RoadHazardsSheetContent(
                    hazards = roadHazards,
                    userOrigin = vm.currentUserOrigin(),
                    currentUid = vm.currentUserId(),
                    activeConvoyCode = if (convoyState.active) convoyState.code else "",
                    onReport = { type -> vm.reportRoadHazard(type) },
                    onConfirm = { vm.confirmRoadHazard(it) },
                    onGone = { vm.markRoadHazardGone(it) },
                    onDelete = { vm.deleteRoadHazard(it) },
                    onJumpToHazard = { h ->
                        sheet = ActiveSheet.NONE
                        vm.pauseFollow()
                        vm.mapController.goTo(h.lat, h.lng, 16.5)
                        vm.selectHazard(h)
                    }
                )
                ActiveSheet.AI_ADVISOR -> SmartAdvisorSheetContent(
                    vm = vm,
                    initialTab = advisorInitialTab,
                    onExecuteAction = { act, q -> executeAdvisorAction(act, q) },
                    onOpenOfflineMaps = { sheet = ActiveSheet.OFFLINE },
                    onOpenDesertSos = { sheet = ActiveSheet.DESERT_SOS },
                    onOpenConvoy = { sheet = ActiveSheet.CONVOY },
                    onNavigatePlace = { p ->
                        sheet = ActiveSheet.NONE
                        vm.startNavigation(p.lat, p.lng, p.name)
                    },
                    onShowPlaceOnMap = { p ->
                        sheet = ActiveSheet.NONE
                        vm.showPlacesOnMap(p.name, listOf(p), selectedIndex = 0)
                    }
                )
                ActiveSheet.TRIP_PLANNER -> MultiStopPlannerSheetContent(
                    vm = vm,
                    onStartRoute = { stops ->
                        sheet = ActiveSheet.NONE
                        vm.startMultiStopNavigation(stops)
                    }
                )
                ActiveSheet.DESERT_SOS -> {
                    val sosSnapshot by androidx.compose.runtime.produceState(
                        initialValue = vm.buildQuickDesertSosSnapshot(),
                        key1 = nav.active,
                        key2 = sheet
                    ) {
                        value = vm.buildDesertSosSnapshot()
                    }
                    DesertSosSheetContent(
                        snapshot = sosSnapshot,
                    onSendSms = {
                        sheet = ActiveSheet.NONE
                        launchEmergencySms()
                    },
                    onShareCard = { card ->
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, card)
                        }
                        runCatching { context.startActivity(Intent.createChooser(sendIntent, "مشاركة نداء طوارئ البر")) }
                            .onFailure { copyText(card, "تم نسخ بطاقة الطوارئ ✅") }
                    },
                    onCopyCard = { card -> copyText(card, "تم نسخ بطاقة الطوارئ ✅") },
                    onActivateBackMode = {
                        sheet = ActiveSheet.NONE
                        if (!backMode) vm.toggleBackMode()
                    },
                    onFindNearestTower = {
                        sheet = ActiveSheet.NONE
                        vm.findNearestTower()
                    }
                )
                }
                ActiveSheet.PARKING -> SmartParkingSheetContent(
                    userOrigin = vm.currentUserOrigin(),
                    onSaveNow = { floor, pillar, note ->
                        vm.saveCurrentParkingSpot(floorLabel = floor, pillarCode = pillar, note = note)
                    },
                    onNavigateToCar = {
                        sheet = ActiveSheet.NONE
                        vm.navigateToSavedParkingSpot()
                    },
                    onClearSpot = {
                        AppPrefs.clearParkingSpot()
                        vm.emitToast("تم مسح الموقف المحفوظ ✅")
                    },
                    onToast = { vm.emitToast(it) }
                )
                ActiveSheet.DASHCAM -> DashcamHubSheetContent(
                    current = dashcamConfig,
                    onApply = { cfg ->
                        AppPrefs.updateDashcamConfig(cfg)
                        sheet = ActiveSheet.NONE
                        vm.emitToast("تم حفظ إعدادات الداش كام ✅")
                    },
                    onClose = { sheet = ActiveSheet.NONE },
                    onToast = { vm.emitToast(it) }
                )
                ActiveSheet.LAYOUT_STUDIO -> LayoutComparisonSheetContent(
                    currentStyle = if (layoutPreviewActive) previewLayoutStyle else uiLayoutStyle,
                    onStartLivePreview = { style ->
                        previewLayoutStyle = style
                        layoutPreviewActive = true
                        AppPrefs.setCarCockpitMode(false)
                        sheet = ActiveSheet.NONE
                        vm.emitToast("معاينة حية: ${style.titleAr} — جرّب التبديل من الشريط العلوي ✨")
                    },
                    onApplyDirect = { style ->
                        AppPrefs.setUiLayoutStyle(style)
                        layoutPreviewActive = false
                        AppPrefs.setCarCockpitMode(false)
                        sheet = ActiveSheet.NONE
                        vm.emitToast("تم اعتماد «${style.titleAr}» ✅")
                    },
                    onClose = { sheet = ActiveSheet.NONE }
                )
                ActiveSheet.NONE -> Unit
            }
        }
    }

    // ---- Dialogs ----
    summaryTrip?.let { trip ->
        TripSummaryDialog(
            trip = trip,
            aiText = if (advisorState.tripSummaryTripId == trip.id) advisorState.tripSummaryText else "",
            aiLoading = advisorState.tripSummaryLoading && advisorState.tripSummaryTripId == trip.id,
            onGenerateAiSummary = { vm.analyzeTripWithAi(trip) },
            onPreviewOnMap = {
                summaryTrip = null
                vm.previewTrip(trip)
            },
            onDismiss = { summaryTrip = null }
        )
    }

    pinDraft?.let { (lat, lng, initialName) ->
        SavePinDialog(
            initialName = initialName,
            onDismiss = { pinDraft = null },
            onConfirm = { name, icon ->
                vm.addPin(name, lat, lng, icon)
                pinDraft = null
            }
        )
    }

    if (showQrDialog) {
        QrPairingDialog(
            onCopyCode = { copyText(it, "تم نسخ كود الربط ✅") },
            onDismiss = { showQrDialog = false }
        )
    }
    if (showGpsDialog) {
        GpsSourceDialog(
            onDismiss = { showGpsDialog = false },
            onChanged = { raw ->
                AppPrefs.setGpsRaw(raw)
                vm.emitToast(if (raw) "تم التبديل للأقمار الصناعية مباشرة 🛰️" else "تم التبديل للمصدر المدمج")
            }
        )
    }
    if (showSpeedDialog) {
        SpeedLimitDialog(
            currentFallback = speed.fallback,
            onSave = { vm.updateSpeedFallback(it); vm.emitToast("تم حفظ حد السرعة $it كم/س") },
            onDismiss = { showSpeedDialog = false }
        )
    }
    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }
}

@Composable
private fun CarStatusHeader(
    gps: String,
    net: String,
    bt: String,
    channelLabel: String,
    netOk: Boolean,
    btOk: Boolean,
    pos: com.example.sayarati.model.Pt?,
    backMode: Boolean,
    tripStart: com.example.sayarati.model.Pt?,
    compact: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenMesh: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .testTag("car_status_card"),
        padding = PaddingValues(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 8.dp else 10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val gpsOk = gps.startsWith("متصل")
            StatusChip(if (gpsOk) "🛰️ GPS" else "🛰️ …", if (gpsOk) SayGreen else SayAccent, compact = compact)
            val chanColor = when {
                netOk && btOk -> SayGreen
                netOk -> SayBlue
                btOk -> Color(0xFF8B5CF6)
                else -> null
            }
            StatusChip(channelLabel, chanColor, compact = compact)
            if (pos != null && pos.spd > 0) {
                StatusChip("${pos.spd} كم/س", SayAccent, compact = compact)
            }
        }
        if (backMode && pos != null && tripStart != null) {
            Spacer(Modifier.height(8.dp))
            BackGuide(from = pos, to = tripStart)
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            StatusLine("🛰️", gps)
            StatusLine("☁️", "الإنترنت: $net")
            StatusLine("🌐", "شبكة سيارتي (BLE): $bt")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenMesh,
                border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.7f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("car_open_mesh_btn")
            ) {
                Icon(Icons.Filled.Hub, contentDescription = null, tint = Color(0xFF8B5CF6), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("شبكة سيارتي وإرسال طوارئ SMS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PhoneStatusHeader(
    userPos: com.example.sayarati.model.Pt?,
    backMode: Boolean,
    tripStart: com.example.sayarati.model.Pt?,
    paired: Boolean,
    carName: String,
    car: com.example.sayarati.model.Pt?,
    up: Long,
    source: String,
    channelBadge: String,
    ignition: String,
    alarm: Boolean,
    alarmReason: String,
    guardActive: Boolean,
    btScanning: Boolean,
    btAutoListening: Boolean,
    phoneRecording: Boolean,
    compact: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onLocateMe: () -> Unit,
    onFindCar: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenMesh: () -> Unit,
    onSendSms: () -> Unit,
    onDismissAlarm: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .testTag("phone_status_card"),
        padding = PaddingValues(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 7.dp else 10.dp)
    ) {
        // Primary compact row: Always shows Phone's own GPS status + optional Car jump / Pair action
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val gpsLocked = userPos != null
            StatusChip(
                text = if (gpsLocked) "📍 موقعي (${userPos!!.acc}م)" else "📍 جاري تحديد موقعي…",
                color = if (gpsLocked) SayGreen else SayAccent,
                compact = compact
            )
            if (phoneRecording) {
                StatusChip("🔴 مسار", SayRed, compact = compact)
            }
            if (paired && guardActive) {
                StatusChip("🛡️ حارس", SayGreen, compact = compact)
            }
            if (car != null && (source == "obd" || source == "mesh" || source == "net")) {
                val srcLabel = when (source) {
                    "obd" -> "🔌 قطعة OBD-II"
                    "mesh" -> "🌐 شبكة سيارتي"
                    else -> "🚘 شاشة السيارة"
                }
                val srcColor = when (source) {
                    "obd" -> Color(0xFF06B6D4)
                    "mesh" -> Color(0xFF8B5CF6)
                    else -> SayGreen
                }
                StatusChip(srcLabel, srcColor, compact = compact)
            }
            Spacer(Modifier.weight(1f))
            if (paired && car != null) {
                val ignDot = when (ignition) {
                    "on" -> "🟢 "
                    "off" -> "🅿️ "
                    else -> ""
                }
                Surface(
                    onClick = onFindCar,
                    shape = RoundedCornerShape(12.dp),
                    color = SayBlue.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .widthIn(max = if (compact) 125.dp else 170.dp)
                        .testTag("header_find_car_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Filled.DirectionsCar, contentDescription = "موقع السيارة", tint = Color(0xFF93C5FD), modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "$ignDot$carName",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Surface(
                    onClick = onOpenQrScanner,
                    shape = RoundedCornerShape(12.dp),
                    color = SayAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("phone_scan_qr_btn")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "ربط سيارة", tint = SayAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ربط سيارة", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (backMode && userPos != null && tripStart != null) {
            Spacer(Modifier.height(6.dp))
            BackGuide(from = userPos, to = tripStart)
        }

        if (btScanning) {
            Spacer(Modifier.height(4.dp))
            Text("📶 بحث سريع عن بلوتوث السيارة وشبكة سيارتي…", color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        if (expanded) {
            Spacer(Modifier.height(8.dp))
            if (paired && car != null) {
                val secs = if (up > 0) ((System.currentTimeMillis() - up) / 1000L).coerceAtLeast(0) else -1
                val ago = when {
                    secs < 0 -> "ننتظر التحديث…"
                    secs < 10 -> "مباشر الآن"
                    secs < 60 -> "قبل $secs ث"
                    secs < 3600 -> "قبل ${secs / 60} د"
                    else -> "قبل ${secs / 3600} س"
                }
                val ignLabel = when (ignition) {
                    "on" -> "المحرك شغال 🟢"
                    "off" -> "مطفية وواقفة 🅿️"
                    else -> if (car.spd > 3) "تتحرك ${car.spd} كم/س" else "واقفة"
                }
                StatusLine("🚗", "$carName • $ignLabel • $ago ($channelBadge)")
                if (guardActive) StatusLine("🛡️", "حارس السيارة نشط في الخلفية (ينبّهك عند التشغيل أو الحركة)")
            } else {
                StatusLine("📱", "يعمل مستقل تماماً على جوالك — الربط بشاشة السيارة اختياري")
            }
            if (btAutoListening) {
                StatusLine("🌐", "شبكة سيارتي المجانية (BLE) نشطة في الخلفية")
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onLocateMe,
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, tint = SayGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("موقعي الآن", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenMesh,
                    border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Hub, contentDescription = null, tint = Color(0xFF8B5CF6), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("الأمان و SMS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (alarm) {
            Spacer(Modifier.height(8.dp))
            val alarmMsg = if (alarmReason == "ignition") {
                "🔑 تنبيه عاجل! تم تشغيل $carName الآن — اضغط إذا كنت أنت عند السيارة"
            } else {
                "🚨 إنذار! $carName تحركت عن موقفها — اضغط إذا كنت أنت عند السيارة"
            }
            Surface(
                onClick = onDismissAlarm,
                color = SayRed,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("alarm_dismiss_btn")
            ) {
                Text(
                    alarmMsg,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onSendSms,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent, contentColor = Color(0xFF0A0F16)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("alarm_send_sms_btn")
            ) {
                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("أرسل موقع السيارة فوراً عبر SMS (بدون نت)", fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

private data class MenuTileSpec(
    val icon: ImageVector,
    val label: String,
    val sub: String,
    val active: Boolean = false,
    val activeColor: Color = SayAccent,
    val onClick: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResponsiveMenuGrid(
    isCompact: Boolean,
    tiles: List<MenuTileSpec>
) {
    if (isCompact) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            tiles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { t ->
                        ActionTile(
                            icon = t.icon,
                            label = t.label,
                            sub = t.sub,
                            active = t.active,
                            activeColor = t.activeColor,
                            modifier = Modifier.weight(1f),
                            onClick = t.onClick
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    } else {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            tiles.forEach { t ->
                ActionTile(
                    icon = t.icon,
                    label = t.label,
                    sub = t.sub,
                    active = t.active,
                    activeColor = t.activeColor,
                    onClick = t.onClick
                )
            }
        }
    }
}

@Composable
private fun TripMenuSheet(
    isPhone: Boolean,
    isCompact: Boolean,
    phoneRecording: Boolean,
    backMode: Boolean,
    convoyActive: Boolean,
    convoyCount: Int,
    onOpenAdvisor: () -> Unit,
    onOpenPlanner: () -> Unit,
    onNewTrip: () -> Unit,
    onTogglePhoneRecord: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenConvoy: () -> Unit,
    onShareLocation: () -> Unit,
    onOpenMesh: () -> Unit,
    onToggleBack: () -> Unit,
    onSavePin: () -> Unit,
    onOpenPins: () -> Unit,
    onOpenHazards: () -> Unit,
    hazardsCount: Int
) {
    val tiles = buildList {
        add(
            MenuTileSpec(
                Icons.Filled.AutoAwesome,
                "مستشار سيارتي الذكي",
                "مساعد صوتي، كشتات، تحليل لمبات الطبلون",
                active = true,
                activeColor = SayAccent,
                onClick = onOpenAdvisor
            )
        )
        add(
            MenuTileSpec(
                Icons.Filled.Route,
                "مخطط عدة محطات",
                "أضف محطات ورتّبها بأقصر مسار",
                active = true,
                activeColor = SayGreen,
                onClick = onOpenPlanner
            )
        )
        add(
            MenuTileSpec(
                Icons.Filled.Warning,
                "نقاط التحذير",
                if (hazardsCount > 0) "$hazardsCount مطب/حفرة/رادار للجميع" else "مطبات، حفر، رادارات، تغريز",
                active = true,
                activeColor = Color(0xFFF59E0B),
                onClick = onOpenHazards
            )
        )
        add(
            MenuTileSpec(
                Icons.Filled.Groups,
                "القافلة والكشتة",
                if (convoyActive) "نشطة ($convoyCount أعضاء)" else "تابع سيارات الرحلة معاً",
                active = convoyActive,
                activeColor = SayGreen,
                onClick = onOpenConvoy
            )
        )
        add(MenuTileSpec(Icons.Filled.History, "سجل الرحلات", "وين راحت + ملخص ومشاركة", activeColor = SayBlue, onClick = onOpenHistory))
        add(MenuTileSpec(Icons.Filled.PlayArrow, "طلعة جديدة", "تصفير وبدء تسجيل جديد", onClick = onNewTrip))
        add(
            MenuTileSpec(
                if (phoneRecording) Icons.Filled.StopCircle else Icons.Filled.FiberManualRecord,
                if (phoneRecording) "إيقاف تسجيل المسار" else "تسجيل المسار",
                if (phoneRecording) "جاري التسجيل الآن — اضغط للإيقاف" else "ابدأ تسجيل مسارك متى شئت",
                active = phoneRecording,
                activeColor = SayRed,
                onClick = onTogglePhoneRecord
            )
        )
        add(MenuTileSpec(Icons.AutoMirrored.Filled.Undo, "رجّعني للبداية", if (backMode) "شغال + تنبيه انحراف" else "سهم وتنبيه صوتي للعودة", active = backMode, activeColor = SayGreen, onClick = onToggleBack))
        add(MenuTileSpec(Icons.Filled.Share, "مشاركة موقعي", "بطاقة إحداثية للواتساب", activeColor = SayBlue, onClick = onShareLocation))
        add(MenuTileSpec(Icons.Filled.AddLocationAlt, "ثبّت موقعي", "احفظ كشتة هنا", onClick = onSavePin))
        add(MenuTileSpec(Icons.Filled.Bookmark, "كشتاتي", "مواقعي المتزامنة", onClick = onOpenPins))
        add(MenuTileSpec(Icons.Filled.Hub, "شبكة الأمان / SMS", "مثل AirTag بدون نت", activeColor = Color(0xFF8B5CF6), onClick = onOpenMesh))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("الرحلة والكشتة", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
        ResponsiveMenuGrid(isCompact = isCompact, tiles = tiles)
    }
}

@Composable
private fun WildMenuSheet(
    isCompact: Boolean,
    convoyActive: Boolean,
    onOpenKashtaAdvisor: () -> Unit,
    onOpenDesertSos: () -> Unit,
    onDesertGuide: () -> Unit,
    onConvoy: () -> Unit,
    onNearestTower: () -> Unit,
    onGnss: () -> Unit,
    onOffline: () -> Unit,
    onPins: () -> Unit,
    onLayers: () -> Unit
) {
    val tiles = listOf(
        MenuTileSpec(Icons.Filled.AutoAwesome, "مستشار الكشتات الذكي", "تحليل الطقس والأبراج والغروب", active = true, activeColor = SayAccent, onClick = onOpenKashtaAdvisor),
        MenuTileSpec(Icons.Filled.Sos, "طوارئ البر SOS", "إحداثيات + SMS + أقرب برج بدون نت", active = true, activeColor = SayRed, onClick = onOpenDesertSos),
        MenuTileSpec(Icons.Filled.WbSunny, "الطقس والقبلة", "رياح، مطر، صلاة، قبلة", active = true, activeColor = SayAccent, onClick = onDesertGuide),
        MenuTileSpec(Icons.Filled.Groups, "القافلة الجماعية", if (convoyActive) "مفعّلة الآن" else "مواقع وتنبيهات الرحلة", active = convoyActive, activeColor = SayGreen, onClick = onConvoy),
        MenuTileSpec(Icons.Filled.CloudDownload, "خرائط بدون نت", "تحميل بر وستلايت مسبقاً", onClick = onOffline),
        MenuTileSpec(Icons.Filled.Layers, "خرائط البر", "الصحراء، رحال، رادار المطر", onClick = onLayers),
        MenuTileSpec(Icons.Filled.CellTower, "أقرب برج شبكة", "اتجاه ومسافة البرج", onClick = onNearestTower),
        MenuTileSpec(Icons.Filled.SatelliteAlt, "الأقمار الصناعية", "دقة وإشارة GNSS", onClick = onGnss),
        MenuTileSpec(Icons.Filled.Bookmark, "كشتاتي", "مواقعي المحفوظة", onClick = onPins)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("أدوات البر والكشتات", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
        ResponsiveMenuGrid(isCompact = isCompact, tiles = tiles)
    }
}

@Composable
private fun DesertStripChip(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = accent.copy(alpha = 0.22f),
        border = BorderStroke(1.1.dp, accent.copy(alpha = 0.78f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
        ) {
            Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}

@Composable
private fun MoreMenuSheet(
    isPhone: Boolean,
    isCompact: Boolean,
    paired: Boolean,
    awakeAlways: Boolean,
    autoGuardOnPark: Boolean,
    autoHideHud: Boolean,
    carCockpitMode: Boolean,
    hasParkingSpot: Boolean,
    convoyActive: Boolean,
    convoyMemberCount: Int,
    displayMode: DisplayMode,
    isNightUi: Boolean,
    nightRoadDimmer: Boolean,
    solarHint: String,
    currentLayoutTitle: String,
    onOpenDesertGuide: () -> Unit,
    onOpenConvoy: () -> Unit,
    onOpenLayoutStudio: () -> Unit,
    onOpenDashcamHub: () -> Unit,
    onOpenSmartParking: () -> Unit,
    onToggleNightDimmer: () -> Unit,
    onToggleCarCockpit: () -> Unit,
    onToggleAutoHideHud: () -> Unit,
    onCycleDisplayMode: () -> Unit,
    onEditHudLayout: () -> Unit,
    onToggleAutoGuard: () -> Unit,
    onCheckUpdate: () -> Unit,
    onVoiceAlerts: () -> Unit,
    onShareLocation: () -> Unit,
    onPair: () -> Unit,
    onUnpair: () -> Unit,
    onMesh: () -> Unit,
    onSync: () -> Unit,
    onLook: () -> Unit,
    onTabs: () -> Unit,
    onGpsSource: () -> Unit,
    onToggleAwake: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit
) {
    val displaySub = when (displayMode) {
        DisplayMode.AUTO -> "تلقائي • ${solarHint.ifBlank { if (isNightUi) "ليلي الآن 🌙" else "نهاري الآن ☀️" }}"
        DisplayMode.DAY -> "نهاري دائماً ☀️"
        DisplayMode.NIGHT -> "ليلي دائماً 🌙"
    }

    // Section 1: البر والكشتة والقافلة
    val kashtaTiles = listOf(
        MenuTileSpec(
            Icons.Filled.Explore,
            "مركز الكشتة والطقس 🧭",
            "رادار 6 ساعات وأسبوع • شب النار • القبلة والصلاة",
            active = true,
            activeColor = Color(0xFF38BDF8),
            onClick = onOpenDesertGuide
        ),
        MenuTileSpec(
            Icons.Filled.Groups,
            if (convoyActive) "القافلة ($convoyMemberCount متصل) 🚙" else "القافلة ومجموعات الكشتة",
            "خريطة المدينة والبر • غرزت/تعطلت • رسائل سريعة",
            active = convoyActive,
            activeColor = SayGreen,
            onClick = onOpenConvoy
        ),
        MenuTileSpec(
            Icons.Filled.LocalParking,
            "مواقف سيارتي الذكي 🅿️",
            if (hasParkingSpot) "موقفك محفوظ — اضغط للتوجيه أو الصورة" else "احفظ الموقف بالصورة والعمود + بلوتوث",
            active = hasParkingSpot,
            activeColor = SayBlue,
            onClick = onOpenSmartParking
        )
    )

    // Section 2: القيادة والأمان والداش كام
    val safetyTiles = buildList {
        add(
            MenuTileSpec(
                Icons.Filled.Videocam,
                "تطبيق الداش كام المدمج 📹",
                "ربط 70mai A810 • بث LIVE ومعرض الصور والفيديو",
                active = true,
                activeColor = Color(0xFF38BDF8),
                onClick = onOpenDashcamHub
            )
        )
        add(
            MenuTileSpec(
                Icons.Filled.RecordVoiceOver,
                "الصوت والتنبيهات",
                "انحراف البر، السرعة، القافلة",
                active = true,
                activeColor = SayAccent,
                onClick = onVoiceAlerts
            )
        )
        add(
            MenuTileSpec(
                Icons.Filled.Hub,
                "شبكة الأمان / SMS",
                "AirTag مجاني + طوارئ SMS",
                activeColor = Color(0xFF8B5CF6),
                onClick = onMesh
            )
        )
        add(
            MenuTileSpec(
                Icons.Filled.Share,
                "مشاركة موقعي",
                "بطاقة مرتبة للواتساب",
                activeColor = SayBlue,
                onClick = onShareLocation
            )
        )
        if (isPhone && paired) {
            add(
                MenuTileSpec(
                    Icons.Outlined.Shield,
                    "الحارس التلقائي",
                    if (autoGuardOnPark) "ينبّهك عند التشغيل والحركة" else "يدوي فقط",
                    active = autoGuardOnPark,
                    activeColor = SayRed,
                    onClick = onToggleAutoGuard
                )
            )
        }
        add(
            MenuTileSpec(
                if (isPhone) Icons.Filled.QrCodeScanner else Icons.Filled.QrCode2,
                if (isPhone) "ربط سيارة" else "ربط جوالك",
                if (isPhone) "امسح رمز QR (اختياري)" else "اعرض رمز QR",
                onClick = onPair
            )
        )
        if (isPhone && paired) {
            add(
                MenuTileSpec(
                    Icons.Filled.LinkOff,
                    "فك ربط السيارة",
                    "استخدام مستقل للجوال فقط",
                    onClick = onUnpair
                )
            )
        }
    }

    // Section 3: الواجهات والإعدادات
    val uiAndSettingsTiles = listOf(
        MenuTileSpec(
            Icons.Filled.DarkMode,
            "تعتيم السفر الليلي 🌙",
            if (nightRoadDimmer) "مفعّل — يهدّي إضاءة الشاشة ليلاً" else "تعتيم هادئ للخطوط الطويلة والبر بالليل",
            active = nightRoadDimmer,
            activeColor = Color(0xFFFBBF24),
            onClick = onToggleNightDimmer
        ),
        MenuTileSpec(
            Icons.Filled.Style,
            "معاينة ومقارنة الواجهات ✨",
            "الحالي: $currentLayoutTitle • CarPlay و MBUX وصافية",
            active = true,
            activeColor = SayAccent,
            onClick = onOpenLayoutStudio
        ),
        MenuTileSpec(
            Icons.Filled.DirectionsCar,
            "وضع شاشة السيارة الكبير",
            if (carCockpitMode) "مفعّل — أزرار ضخمة للقيادة" else "واجهة قيادة أفقية بدون لمس",
            active = carCockpitMode,
            activeColor = SayAccent,
            onClick = onToggleCarCockpit
        ),
        MenuTileSpec(
            Icons.Filled.AutoAwesome,
            "إخفاء الأيقونات تلقائياً",
            if (autoHideHud) "تختفي بعد 5 ثوانٍ وتظهر عند لمس الشاشة" else "إظهار جميع الأزرار دائماً",
            active = autoHideHud,
            activeColor = SayGreen,
            onClick = onToggleAutoHideHud
        ),
        MenuTileSpec(
            Icons.Filled.WbSunny,
            "الوضع الليلي / النهاري",
            displaySub,
            active = true,
            activeColor = if (isNightUi) SayBlue else SayAccent,
            onClick = onCycleDisplayMode
        ),
        MenuTileSpec(
            Icons.Filled.OpenWith,
            "ترتيب الشاشة والاختصارات",
            "حرّك أي أيقونة وأضف اختصارات بحرية",
            active = true,
            activeColor = SayAccent,
            onClick = onEditHudLayout
        ),
        MenuTileSpec(Icons.Filled.Palette, "شكل السيارة", "الموديل واللون والشفافية", onClick = onLook),
        MenuTileSpec(Icons.Filled.Tune, "تخصيص الشريط", "ترتيب الأزرار السفلية", onClick = onTabs),
        MenuTileSpec(Icons.Filled.Sync, "مزامنة الآن", "الأماكن والرحلات بين الجهازين", onClick = onSync),
        MenuTileSpec(Icons.Filled.GpsFixed, "مصدر GPS", "أقمار فقط أو مدمج", onClick = onGpsSource),
        MenuTileSpec(
            Icons.Filled.LightMode,
            "إبقاء الشاشة",
            if (awakeAlways) "شغالة دائماً" else "أثناء الملاحة فقط",
            active = awakeAlways,
            activeColor = SayBlue,
            onClick = onToggleAwake
        ),
        MenuTileSpec(
            Icons.Filled.SystemUpdate,
            "تحديث التطبيق",
            "الإصدار ${BuildConfig.VERSION_NAME}",
            active = true,
            activeColor = SayGreen,
            onClick = onCheckUpdate
        ),
        MenuTileSpec(Icons.Filled.Key, "المفاتيح والوضع", "تبديل وضع السيارة/الجوال", onClick = onSettings),
        MenuTileSpec(Icons.Filled.Info, "عن التطبيق", "سيارتي ${BuildConfig.VERSION_NAME}", onClick = onAbout)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(16.dp)
            .testTag("more_menu_grouped_sheet"),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "المزيد والإعدادات",
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        MoreSectionHeader("🏜️ البر والكشتة والقافلة", SayGreen)
        ResponsiveMenuGrid(isCompact = isCompact, tiles = kashtaTiles)

        MoreSectionHeader("🛡️ القيادة والأمان والداش كام", Color(0xFF38BDF8))
        ResponsiveMenuGrid(isCompact = isCompact, tiles = safetyTiles)

        MoreSectionHeader("✨ الواجهات والإعدادات", SayAccent)
        ResponsiveMenuGrid(isCompact = isCompact, tiles = uiAndSettingsTiles)
    }
}

@Composable
private fun MoreSectionHeader(title: String, accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 16.dp)
                .background(accent, RoundedCornerShape(999.dp))
        )
        Text(title, color = accent, fontSize = 13.5.sp, fontWeight = FontWeight.Black)
    }
}

