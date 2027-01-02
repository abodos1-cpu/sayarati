package com.example.sayarati.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.DirectGeminiRestClient
import com.example.sayarati.data.Keys
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.data.OsmNamesRepo
import com.example.sayarati.data.TraccarTrackerClient
import com.example.sayarati.model.AppMode
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.model.DrivingEnvMode
import com.example.sayarati.ui.components.LightMinimalBg
import com.example.sayarati.ui.components.LightMinimalBlue
import com.example.sayarati.ui.components.LightMinimalCard
import com.example.sayarati.ui.components.LightMinimalDivider
import com.example.sayarati.ui.components.LightMinimalTextPrimary
import com.example.sayarati.ui.components.LightMinimalTextSecondary
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onSwitchMode: () -> Unit,
    onSignOut: () -> Unit,
    onOpenLayers: () -> Unit = onBack,
    onOpenOfflineMaps: () -> Unit = onBack,
    onOpenMapOverlays: () -> Unit = onBack,
    onOpenHudCustomize: () -> Unit = onBack,
    onOpenGpxManager: () -> Unit = onBack,
    onOpenNavPrefs: () -> Unit = onBack,
    onOpenDesertPlaces: () -> Unit = onBack,
    onOpenMyTracks: () -> Unit = onBack,
    onOpenDesertLandmarks: () -> Unit = onOpenGpxManager,
    onOpenDesertCompass: () -> Unit = onBack,
    onSelectDesertTheme: (String) -> Unit = { MapStyleEngine.setTheme(it); onBack() },
    onSyncNow: () -> Unit = {},
    onToggleNorthLock: (Boolean) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentMode by AppPrefs.mode.collectAsState()
    val displayMode by AppPrefs.displayMode.collectAsState()
    val drivingEnvMode by AppPrefs.drivingEnvMode.collectAsState()
    val savedPins by AppPrefs.pins.collectAsState()
    val mapConfig by MapStyleEngine.config.collectAsState()
    val savedTraccar by AppPrefs.traccarConfig.collectAsState()
    val hasSecurityPin by AppPrefs.hasSecurityPin.collectAsState()
    val useMetricUnits by AppPrefs.useMetricUnits.collectAsState()
    val autoScreenLock by AppPrefs.autoScreenLock.collectAsState()
    val lockNorthUp by AppPrefs.lockNorthUpOnRaster.collectAsState()
    val showSpeedElevationBar by AppPrefs.showSpeedElevationBar.collectAsState()
    val desertPinsCount = remember(savedPins) {
        savedPins.count { it.resolvedCategory() in setOf("kashta", "camp") }
    }
    val desertLandmarksCount = remember { OsmNamesRepo.totalCount() }
    val isDesertDriving = drivingEnvMode == DrivingEnvMode.DESERT

    val activeMapLabel = remember(mapConfig) {
        if (mapConfig.baseId == "theme") {
            MapStyleEngine.themes.firstOrNull { it.id == mapConfig.themeId }?.name ?: "الصحراء والمحميات"
        } else {
            MapStyleEngine.visibleBaseMaps().firstOrNull { it.id == mapConfig.baseId }?.name ?: "خريطة الإنترنت"
        }
    }

    val themeLabel = when (displayMode) {
        DisplayMode.DAY -> "نهاري"
        DisplayMode.NIGHT -> "ليلي"
        else -> "تلقائي"
    }

    // Collapsible sections
    var desertToolsExpanded by remember { mutableStateOf(false) }
    var pinSectionExpanded by remember { mutableStateOf(false) }
    var devExpanded by remember { mutableStateOf(false) }
    var helpTipsExpanded by remember { mutableStateOf(false) }
    var syncedNow by remember { mutableStateOf(false) }

    // Optional Developer Keys
    var gemini by remember { mutableStateOf(Keys.raw("gemini")) }
    var geminiTesting by remember { mutableStateOf(false) }
    var geminiTestStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var firebase by remember { mutableStateOf(Keys.raw("firebase")) }
    var openCellId by remember { mutableStateOf(Keys.raw("opencellid")) }
    var mapTiler by remember { mutableStateOf(Keys.raw("maptiler")) }
    var sentinel by remember { mutableStateOf(Keys.raw("sentinel")) }
    var googleRoutes by remember { mutableStateOf(Keys.raw("google_routes")) }
    var googlePlaces by remember { mutableStateOf(Keys.raw("google_places")) }
    var tomTom by remember { mutableStateOf(Keys.raw("tomtom")) }

    // Optional OBD-II / Traccar backup tracker
    var traccarEnabled by remember(savedTraccar) { mutableStateOf(savedTraccar.enabled) }
    var traccarUrl by remember(savedTraccar) { mutableStateOf(savedTraccar.serverUrl) }
    var traccarDeviceId by remember(savedTraccar) { mutableStateOf(savedTraccar.deviceId) }
    var traccarToken by remember(savedTraccar) { mutableStateOf(savedTraccar.token) }
    var traccarEmail by remember(savedTraccar) { mutableStateOf(savedTraccar.email) }
    var traccarPassword by remember(savedTraccar) { mutableStateOf(savedTraccar.password) }
    var traccarTesting by remember { mutableStateOf(false) }
    var traccarTestStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    // Anti-Theft PIN
    var pinInput by remember { mutableStateOf("") }
    var pinStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun buildCurrentTraccarConfig() = AppPrefs.TraccarConfig(
        enabled = traccarEnabled,
        serverUrl = traccarUrl.trim(),
        token = traccarToken.trim(),
        email = traccarEmail.trim(),
        password = traccarPassword,
        deviceId = traccarDeviceId.trim()
    )

    Scaffold(
        containerColor = LightMinimalBg,
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "الإعدادات",
                            color = LightMinimalTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = LightMinimalBlue
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = LightMinimalCard,
                        titleContentColor = LightMinimalTextPrimary,
                        navigationIconContentColor = LightMinimalBlue
                    )
                )
                HorizontalDivider(thickness = 0.7.dp, color = LightMinimalDivider)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("ios_grouped_settings_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // ── GROUP 1: الخريطة والعرض ────────────────────────────────
                IosSettingsGroup(title = "الخريطة والعرض") {
                    IosChevronRow(
                        icon = Icons.Filled.Public,
                        iconBg = Color(0xFF34C759),
                        title = "نوع الخريطة",
                        valueText = activeMapLabel,
                        testTagName = "settings_map_source_row",
                        onClick = onOpenLayers
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Palette,
                        iconBg = Color(0xFFFF9500),
                        title = "المظهر",
                        valueText = themeLabel,
                        testTagName = "settings_theme_row",
                        onClick = {
                            val next = when (displayMode) {
                                DisplayMode.AUTO -> DisplayMode.DAY
                                DisplayMode.DAY -> DisplayMode.NIGHT
                                DisplayMode.NIGHT -> DisplayMode.AUTO
                            }
                            AppPrefs.setDisplayMode(next)
                        }
                    )
                    IosInsetDivider()
                    IosSwitchRow(
                        icon = Icons.Filled.Explore,
                        iconBg = LightMinimalBlue,
                        title = "تثبيت اتجاه الشمال",
                        checked = lockNorthUp,
                        testTagName = "settings_lock_north_row",
                        onCheckedChange = { locked ->
                            AppPrefs.setLockNorthUpOnRaster(locked)
                            onToggleNorthLock(locked)
                        }
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Straighten,
                        iconBg = Color(0xFF8E8E93),
                        title = "الوحدات",
                        valueText = if (useMetricUnits) "كم" else "ميل",
                        testTagName = "settings_units_row",
                        onClick = { AppPrefs.setUseMetricUnits(!useMetricUnits) }
                    )
                }

                // ── GROUP 1B: مود البر (Dedicated Desert & Kashta Command Card) ──
                IosSettingsGroup(title = "مود البر") {
                    IosChevronRow(
                        icon = Icons.Filled.LocalFireDepartment,
                        iconBg = Color(0xFFE67E22),
                        title = "أماكن البر والكشتات",
                        valueText = if (desertPinsCount > 0) "$desertPinsCount موقع" else "الكل",
                        testTagName = "settings_desert_places_row",
                        onClick = onOpenDesertPlaces
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Route,
                        iconBg = Color(0xFFD97706),
                        title = "مساراتي",
                        valueText = "عرض وتصدير GPX",
                        testTagName = "settings_my_tracks_row",
                        onClick = onOpenMyTracks
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Place,
                        iconBg = Color(0xFFC27803),
                        title = "معالم البر المدمجة والمستوردة (GPX/KML)",
                        valueText = if (desertLandmarksCount > 0) "$desertLandmarksCount" else null,
                        testTagName = "settings_desert_landmarks_row",
                        onClick = onOpenDesertLandmarks
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Terrain,
                        iconBg = Color(0xFFB45309),
                        title = "خرائط وأدوات الصحراء",
                        valueText = if (isDesertDriving) "وضع البر مفعّل" else null,
                        expandedChevron = desertToolsExpanded,
                        testTagName = "settings_desert_tools_row",
                        onClick = { desertToolsExpanded = !desertToolsExpanded }
                    )
                    AnimatedVisibility(visible = desertToolsExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LightMinimalBg.copy(alpha = 0.45f))
                        ) {
                            IosInsetDivider()
                            IosChevronRow(
                                icon = Icons.Filled.Landscape,
                                iconBg = Color(0xFFD97706),
                                title = "ثيم الصحراء والمحميات",
                                valueText = if (mapConfig.baseId == "theme" && mapConfig.themeId == "desert_reserves") "نشط" else null,
                                testTagName = "settings_theme_desert_reserves_row",
                                onClick = { onSelectDesertTheme("desert_reserves") }
                            )
                            IosInsetDivider()
                            IosChevronRow(
                                icon = Icons.Filled.Terrain,
                                iconBg = Color(0xFF92400E),
                                title = "التضاريس والكنتور 3D",
                                valueText = if (mapConfig.baseId == "theme" && mapConfig.themeId == "topo_contour_3d") "نشط" else null,
                                testTagName = "settings_theme_topo_3d_row",
                                onClick = { onSelectDesertTheme("topo_contour_3d") }
                            )
                            IosInsetDivider()
                            IosChevronRow(
                                icon = Icons.Filled.Explore,
                                iconBg = Color(0xFFEA580C),
                                title = "بوصلة القبلة والبر والميلان",
                                testTagName = "settings_desert_compass_row",
                                onClick = onOpenDesertCompass
                            )
                            IosInsetDivider()
                            IosSwitchRow(
                                icon = Icons.Filled.LocalFireDepartment,
                                iconBg = Color(0xFFF59E0B),
                                title = "تفعيل وضع القيادة البرية",
                                checked = isDesertDriving,
                                testTagName = "settings_desert_driving_switch",
                                onCheckedChange = { enabled ->
                                    AppPrefs.setDrivingEnvMode(
                                        if (enabled) DrivingEnvMode.DESERT else DrivingEnvMode.CITY
                                    )
                                }
                            )
                        }
                    }
                }

                // ── GROUP 2: تخصيص الواجهة ─────────────────────────────────
                IosSettingsGroup(title = "تخصيص الواجهة") {
                    IosChevronRow(
                        icon = Icons.Filled.Tune,
                        iconBg = Color(0xFFFF6B00),
                        title = "ترتيب وتحريك الأيقونات",
                        testTagName = "settings_hud_customize_row",
                        onClick = onOpenHudCustomize
                    )
                    IosInsetDivider()
                    IosSwitchRow(
                        icon = Icons.Filled.Speed,
                        iconBg = Color(0xFF0EA5E9),
                        title = "شريط السرعة والارتفاع",
                        checked = showSpeedElevationBar,
                        testTagName = "settings_speed_elevation_row",
                        onCheckedChange = { AppPrefs.setShowSpeedElevationBar(it) }
                    )
                    IosInsetDivider()
                    IosSwitchRow(
                        icon = Icons.Filled.ScreenLockPortrait,
                        iconBg = Color(0xFF6366F1),
                        title = "قفل الشاشة التلقائي",
                        checked = autoScreenLock,
                        testTagName = "settings_auto_screen_lock_row",
                        onCheckedChange = { AppPrefs.setAutoScreenLock(it) }
                    )
                }

                // ── GROUP 3: السيارة والمسارات ──────────────────────────────
                IosSettingsGroup(title = "السيارة والمسارات") {
                    IosChevronRow(
                        icon = Icons.Filled.Sync,
                        iconBg = Color(0xFF14B8A6),
                        title = "مزامنة السيارة الآن",
                        valueText = if (syncedNow) "تم ✓" else null,
                        testTagName = "settings_backup_row",
                        onClick = {
                            onSyncNow()
                            syncedNow = true
                        }
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Route,
                        iconBg = Color(0xFF10B981),
                        title = "مسارات GPX ومعالم البر",
                        testTagName = "settings_gpx_row",
                        onClick = onOpenGpxManager
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.Security,
                        iconBg = Color(0xFFFF3B30),
                        title = "قفل الأمان (PIN)",
                        valueText = if (hasSecurityPin) "مفعّل" else "غير محدد",
                        expandedChevron = pinSectionExpanded,
                        testTagName = "settings_security_pin_toggle",
                        onClick = { pinSectionExpanded = !pinSectionExpanded }
                    )
                    AnimatedVisibility(visible = pinSectionExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LightMinimalBg.copy(alpha = 0.45f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IosKeyField(
                                label = if (hasSecurityPin) "تغيير رمز PIN (4–8 أرقام)" else "تعيين رمز PIN للمالك (4–8 أرقام)",
                                hint = "مثال: 4829",
                                helper = "يُحفظ مشفّراً محلياً لحماية شاشة السيارة",
                                value = pinInput,
                                onValueChange = { raw ->
                                    pinInput = raw.filter { it.isDigit() }.take(8)
                                    pinStatus = null
                                },
                                tag = "security_pin_input",
                                isSecret = true,
                                keyboardType = KeyboardType.NumberPassword
                            )
                            pinStatus?.let { (ok, msg) ->
                                Text(
                                    text = msg,
                                    color = if (ok) SayGreen else SayRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (AppPrefs.setSecurityPin(pinInput)) {
                                            pinInput = ""
                                            pinStatus = Pair(true, "تم حفظ رمز قفل الأمان بنجاح")
                                        } else {
                                            pinStatus = Pair(false, "أدخل من 4 إلى 8 أرقام فقط")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("save_security_pin_btn")
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (hasSecurityPin) "تحديث PIN" else "حفظ PIN", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                if (hasSecurityPin) {
                                    OutlinedButton(
                                        onClick = {
                                            AppPrefs.clearSecurityPin()
                                            pinInput = ""
                                            pinStatus = Pair(true, "تم إزالة رمز القفل")
                                        },
                                        border = BorderStroke(0.7.dp, SayRed),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("clear_security_pin_btn")
                                    ) {
                                        Text("إزالة", color = SayRed, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                // ── GROUP 4: متقدم ومساعدة ──────────────────────────────────
                IosSettingsGroup(title = "متقدم ومساعدة") {
                    IosChevronRow(
                        icon = Icons.Filled.Code,
                        iconBg = Color(0xFF475569),
                        title = "مفاتيح المطورين",
                        expandedChevron = devExpanded,
                        testTagName = "developer_settings_toggle",
                        onClick = { devExpanded = !devExpanded }
                    )

                    AnimatedVisibility(visible = devExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LightMinimalBg.copy(alpha = 0.45f))
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("developer_settings_content"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1. Optional OBD-II / Traccar Backup Tracker
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = LightMinimalCard,
                                border = BorderStroke(0.7.dp, LightMinimalDivider)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Router, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(20.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("تتبع OBD-II / Traccar الاحتياطي", color = LightMinimalTextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            Text("يعمل تلقائياً عند توقف شاشة السيارة > 60 ثانية", color = LightMinimalTextSecondary, fontSize = 11.5.sp)
                                        }
                                        Switch(
                                            checked = traccarEnabled,
                                            onCheckedChange = { enabled ->
                                                traccarEnabled = enabled
                                                traccarTestStatus = null
                                                AppPrefs.updateTraccarConfig(buildCurrentTraccarConfig().copy(enabled = enabled))
                                            },
                                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = LightMinimalBlue),
                                            modifier = Modifier.testTag("traccar_enabled_switch")
                                        )
                                    }

                                    if (traccarEnabled) {
                                        IosKeyField("رابط خادم Traccar", "https://tracker.example.com", "رابط الخادم المستضيف", traccarUrl, { traccarUrl = it; traccarTestStatus = null }, "traccar_url_input", keyboardType = KeyboardType.Uri)
                                        IosKeyField("معرّف الجهاز (deviceId أو IMEI)", "12 أو 358912345678901", "رقم الجهاز في Traccar", traccarDeviceId, { traccarDeviceId = it; traccarTestStatus = null }, "traccar_device_id_input")
                                        IosKeyField("التوكن (API Token)", "RzBFAiEA...", "مفضّل بدل البريد وكلمة المرور", traccarToken, { traccarToken = it; traccarTestStatus = null }, "traccar_token_input", isSecret = true)
                                        IosKeyField("البريد الإلكتروني (اختياري)", "owner@example.com", "يُستخدم مع كلمة المرور فقط", traccarEmail, { traccarEmail = it; traccarTestStatus = null }, "traccar_email_input", keyboardType = KeyboardType.Email)
                                        IosKeyField("كلمة المرور (اختياري)", "••••••••", "تُحفظ محلياً فقط", traccarPassword, { traccarPassword = it; traccarTestStatus = null }, "traccar_password_input", isSecret = true, keyboardType = KeyboardType.Password)

                                        traccarTestStatus?.let { (ok, msg) ->
                                            Text(msg, color = if (ok) SayGreen else SayRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Button(
                                            onClick = {
                                                if (traccarTesting) return@Button
                                                val cfg = buildCurrentTraccarConfig().copy(enabled = true)
                                                traccarTesting = true
                                                traccarTestStatus = null
                                                scope.launch {
                                                    val res = TraccarTrackerClient.testConnection(cfg)
                                                    traccarTesting = false
                                                    res.onSuccess { fix ->
                                                        AppPrefs.updateTraccarConfig(cfg)
                                                        traccarTestStatus = Pair(true, "متصل بـ ${fix.deviceName} (${fix.speedKmh} كم/س)")
                                                    }.onFailure { err ->
                                                        traccarTestStatus = Pair(false, err.message?.take(90) ?: "تعذّر الاتصال")
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("traccar_test_save_btn")
                                        ) {
                                            if (traccarTesting) {
                                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                            } else {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("اختبار اتصال OBD-II وحفظ", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Optional Gemini API Key
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = LightMinimalCard,
                                border = BorderStroke(0.7.dp, LightMinimalDivider)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(18.dp))
                                        Text("مفتاح Gemini API مخصص (اختياري)", color = LightMinimalTextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    IosKeyField("مفتاح Gemini API", "AIzaSy...", "اتركه فارغاً لاستخدام الربط الافتراضي", gemini, { gemini = it; geminiTestStatus = null }, "key_gemini_input")
                                    geminiTestStatus?.let { (ok, msg) ->
                                        Text(msg, color = if (ok) SayGreen else SayRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (geminiTesting) return@Button
                                                val trimmed = gemini.trim()
                                                if (trimmed.isBlank()) {
                                                    Keys.set("gemini", "")
                                                    geminiTestStatus = Pair(true, "تم مسح المفتاح والعودة للوضع الافتراضي")
                                                    return@Button
                                                }
                                                geminiTesting = true
                                                geminiTestStatus = null
                                                scope.launch {
                                                    val res = DirectGeminiRestClient.verifyApiKey(trimmed)
                                                    geminiTesting = false
                                                    res.onSuccess { model ->
                                                        Keys.set("gemini", trimmed)
                                                        geminiTestStatus = Pair(true, "المفتاح صالح وتم الحفظ ($model)")
                                                    }.onFailure { err ->
                                                        geminiTestStatus = Pair(false, "تعذّر التحقق: ${err.message?.take(70) ?: "تأكد من نسخه"}")
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("test_gemini_key_btn")
                                        ) {
                                            if (geminiTesting) {
                                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                            } else {
                                                Text("اختبار وحفظ", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                                                }
                                            },
                                            border = BorderStroke(0.7.dp, LightMinimalBlue),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("open_gemini_apikey_page_btn")
                                        ) {
                                            Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("مفتاح مجاني", color = LightMinimalBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            // 3. Optional External Map / Routing / Cell Keys
                            IosKeyField("مفتاح TomTom مخصص (اختياري)", "اتركه فارغاً للافتراضي", "للبحث والزحام الحي", tomTom, { tomTom = it }, "key_tomtom_input")
                            IosKeyField("مفتاح Google Routes API (اختياري)", "AIzaSy...", "للزحام الحي الإضافي", googleRoutes, { googleRoutes = it }, "key_google_routes_input")
                            IosKeyField("مفتاح Google Places API (اختياري)", "AIzaSy...", "مصدر إضافي للمحلات", googlePlaces, { googlePlaces = it }, "key_google_places_input")
                            IosKeyField("مفتاح OpenCelliD (إضافي)", "pk.xxxxxxxx...", "قاعدة أبراج إضافية", openCellId, { openCellId = it }, "key_opencellid_input")
                            IosKeyField("مفتاح MapTiler (إضافي)", "xxxxxxxx...", "تفعيل خرائط MapTiler", mapTiler, { mapTiler = it }, "key_maptiler_input")
                            IosKeyField("معرّف Sentinel Hub (إضافي)", "xxxxxxxx-xxxx...", "تفعيل صور Sentinel-2", sentinel, { sentinel = it }, "key_sentinel_input")
                            IosKeyField("رابط Firebase RTDB مخصص", "https://...firebaseio.com", "للتوافق مع أجهزة قديمة", firebase, { firebase = it }, "key_firebase_input")

                            Button(
                                onClick = {
                                    Keys.set("gemini", gemini)
                                    Keys.set("google_routes", googleRoutes)
                                    Keys.set("google_places", googlePlaces)
                                    Keys.set("tomtom", tomTom)
                                    Keys.set("firebase", firebase)
                                    Keys.set("opencellid", openCellId)
                                    Keys.set("maptiler", mapTiler)
                                    Keys.set("sentinel", sentinel)
                                    AppPrefs.updateTraccarConfig(buildCurrentTraccarConfig())
                                    if (pinInput.length in 4..8) {
                                        AppPrefs.setSecurityPin(pinInput)
                                    }
                                    MapStyleEngine.reload()
                                    onSaved()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_save_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue)
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("حفظ مفاتيح المطورين", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        iconBg = Color(0xFF007AFF),
                        title = "دليل الاستخدام",
                        expandedChevron = helpTipsExpanded,
                        testTagName = "settings_help_hud_row",
                        onClick = { helpTipsExpanded = !helpTipsExpanded }
                    )
                    AnimatedVisibility(visible = helpTipsExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LightMinimalBg.copy(alpha = 0.45f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "اضغط مطولاً على أي أيقونة عائمة على الخريطة لتفعيل وضع التعديل، ثم اسحبها لأي طرف واضغط «تم / قفل».",
                                color = LightMinimalTextSecondary,
                                fontSize = 12.5.sp
                            )
                            OutlinedButton(
                                onClick = onOpenHudCustomize,
                                border = BorderStroke(0.7.dp, LightMinimalBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("ابدأ التخصيص الآن", color = LightMinimalBlue, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.Filled.DirectionsCar,
                        iconBg = LightMinimalBlue,
                        title = "تبديل الوضع",
                        valueText = if (currentMode == AppMode.CAR) "السيارة" else "الجوال",
                        testTagName = "switch_device_mode_btn",
                        onClick = onSwitchMode
                    )
                    IosInsetDivider()
                    IosChevronRow(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        iconBg = Color(0xFFEF4444),
                        title = "تسجيل الخروج",
                        testTagName = "sign_out_btn",
                        onClick = onSignOut
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun IosSettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = LightMinimalTextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = LightMinimalCard,
            border = BorderStroke(0.7.dp, LightMinimalDivider),
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun IosInsetDivider() {
    HorizontalDivider(
        thickness = 0.7.dp,
        color = LightMinimalDivider,
        modifier = Modifier.padding(start = 56.dp, end = 14.dp)
    )
}

@Composable
private fun IosChevronRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    showChevron: Boolean = true,
    expandedChevron: Boolean? = null,
    testTagName: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = LightMinimalTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = LightMinimalTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!valueText.isNullOrBlank()) {
            Text(
                text = valueText,
                color = LightMinimalTextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showChevron) {
            val chevronIcon = when (expandedChevron) {
                true -> Icons.Filled.ExpandLess
                false -> Icons.Filled.ExpandMore
                null -> Icons.AutoMirrored.Filled.KeyboardArrowRight
            }
            Icon(
                imageVector = chevronIcon,
                contentDescription = null,
                tint = LightMinimalTextSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun IosSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    checked: Boolean,
    testTagName: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            color = LightMinimalTextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = LightMinimalBlue,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = LightMinimalDivider
            )
        )
    }
}

@Composable
private fun IosKeyField(
    label: String,
    hint: String,
    helper: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    isSecret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = LightMinimalTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(hint, color = LightMinimalTextSecondary, fontSize = 12.sp) },
                singleLine = true,
                visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LightMinimalBlue,
                    unfocusedBorderColor = LightMinimalDivider,
                    focusedContainerColor = LightMinimalCard,
                    unfocusedContainerColor = LightMinimalCard,
                    focusedTextColor = LightMinimalTextPrimary,
                    unfocusedTextColor = LightMinimalTextPrimary
                ),
                trailingIcon = {
                    if (value.isNotEmpty()) {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = "مسح",
                                tint = LightMinimalTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tag)
            )
        }
        Text(helper, color = LightMinimalTextSecondary, fontSize = 11.sp)
    }
}
