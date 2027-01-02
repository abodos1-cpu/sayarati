package com.example.sayarati.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.example.sayarati.data.TraccarTrackerClient
import com.example.sayarati.model.AppMode
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.google.firebase.auth.FirebaseAuth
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
    onSyncNow: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentMode by AppPrefs.mode.collectAsState()
    val displayMode by AppPrefs.displayMode.collectAsState()
    val mapConfig by MapStyleEngine.config.collectAsState()
    val savedTraccar by AppPrefs.traccarConfig.collectAsState()
    val hasSecurityPin by AppPrefs.hasSecurityPin.collectAsState()
    val useMetricUnits by AppPrefs.useMetricUnits.collectAsState()
    val autoScreenLock by AppPrefs.autoScreenLock.collectAsState()
    val userEmail = remember { runCatching { FirebaseAuth.getInstance().currentUser?.email }.getOrNull() }

    val isDark = when (displayMode) {
        DisplayMode.NIGHT -> true
        DisplayMode.DAY -> false
        DisplayMode.AUTO -> isSystemInDarkTheme()
    }

    val screenBg = if (isDark) Color(0xFF0F141B) else Color(0xFFF2F2F7)
    val cardBg = if (isDark) Color(0xFF1A222D) else Color(0xFFFFFFFF)
    val titleColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val subtitleColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val dividerColor = if (isDark) Color(0xFF283344) else Color(0xFFE5E7EB)

    val activeMapLabel = remember(mapConfig) {
        if (mapConfig.baseId == "theme") {
            MapStyleEngine.themes.firstOrNull { it.id == mapConfig.themeId }?.name ?: "الصحراء والمحميات"
        } else {
            MapStyleEngine.visibleBaseMaps().firstOrNull { it.id == mapConfig.baseId }?.name ?: "Google Hybrid"
        }
    }

    val themeLabel = when (displayMode) {
        DisplayMode.DAY -> "فاتح"
        DisplayMode.NIGHT -> "داكن"
        else -> "تلقائي"
    }

    // Collapsible sections
    var pinSectionExpanded by remember { mutableStateOf(false) }
    var devExpanded by remember { mutableStateOf(false) }
    var backupStatusText by remember { mutableStateOf<String?>(null) }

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
        containerColor = screenBg,
        topBar = {
            TopAppBar(
                title = { Text("الإعدادات", fontWeight = FontWeight.Black, fontSize = 20.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = cardBg,
                    titleContentColor = titleColor,
                    navigationIconContentColor = titleColor
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ── Top Card: مصدر الخريطة ─────────────────────────────────
                SettingsGroupCard(cardBg = cardBg, borderColor = dividerColor) {
                    SettingsChevronRow(
                        icon = Icons.Filled.Public,
                        iconBg = Color(0xFF16A34A),
                        title = "مصدر الخريطة",
                        valueText = activeMapLabel,
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_map_source_row",
                        onClick = onOpenLayers
                    )
                }

                // ── Section 1: خرائط التوجيه ───────────────────────────────
                SettingsSectionHeader("خرائط التوجيه", subtitleColor)
                SettingsGroupCard(cardBg = cardBg, borderColor = dividerColor) {
                    SettingsChevronRow(
                        icon = Icons.Filled.CloudDownload,
                        iconBg = Color(0xFF2563EB),
                        title = "تنزيل الخرائط",
                        subtitle = "حفظ المناطق للعمل بدون إنترنت في البر",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_download_maps_row",
                        onClick = onOpenOfflineMaps
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.Layers,
                        iconBg = Color(0xFF0D9488),
                        title = "الأشياء على الخريطة",
                        subtitle = "الأبراج، التحذيرات، الكنتور، رادار الأمطار، المسارات",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_map_objects_row",
                        onClick = onOpenMapOverlays
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.FontDownload,
                        iconBg = Color(0xFF6366F1),
                        title = "الخط واللغة",
                        valueText = "العربية • خطوط واضحة",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_font_lang_row",
                        onClick = onOpenLayers
                    )
                }

                // ── Section 2: المظهر والواجهة ─────────────────────────────
                SettingsSectionHeader("المظهر والواجهة", subtitleColor)
                SettingsGroupCard(cardBg = cardBg, borderColor = dividerColor) {
                    SettingsChevronRow(
                        icon = Icons.Filled.Palette,
                        iconBg = Color(0xFFF59E0B),
                        title = "السمة",
                        subtitle = "فاتح / داكن / تلقائي حسب الشروق والغروب",
                        valueText = themeLabel,
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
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
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.Tune,
                        iconBg = Color(0xFFEA580C),
                        title = "تخصيص أيقونات الرئيسية",
                        subtitle = "تحريك وإظهار/إخفاء أزرار الخريطة بالسحب",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_hud_customize_row",
                        onClick = onOpenHudCustomize
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.Route,
                        iconBg = Color(0xFF10B981),
                        title = "مسارات GPS ومعالم GPX",
                        subtitle = "استيراد ملفات البر وتصفية الفئات",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_gpx_row",
                        onClick = onOpenGpxManager
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.ScreenLockPortrait,
                        iconBg = Color(0xFF475569),
                        title = "قفل الشاشة الأوتوماتيكي",
                        subtitle = if (autoScreenLock) "السماح بقفل الشاشة تلقائياً" else "إبقاء الشاشة مضاءة أثناء الملاحة",
                        checked = autoScreenLock,
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_auto_screen_lock_row",
                        onCheckedChange = { AppPrefs.setAutoScreenLock(it) }
                    )
                }

                // ── Section 3: السيارة والتتبع ──────────────────────────────
                SettingsSectionHeader("السيارة والتتبع", subtitleColor)
                SettingsGroupCard(cardBg = cardBg, borderColor = dividerColor) {
                    if (currentMode != AppMode.PICKER) {
                        val modeValue = if (currentMode == AppMode.CAR) "شاشة السيارة" else "جوال المالك"
                        SettingsChevronRow(
                            icon = Icons.Filled.DirectionsCar,
                            iconBg = Color(0xFF0284C7),
                            title = "ربط الجوال بالسيارة",
                            subtitle = "تبديل وضع السيارة / الجوال والمزامنة السحابية",
                            valueText = modeValue,
                            titleColor = titleColor,
                            subtitleColor = subtitleColor,
                            testTagName = "switch_device_mode_btn",
                            onClick = onSwitchMode
                        )
                        HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    }

                    // Expandable Anti-Theft PIN Row
                    SettingsChevronRow(
                        icon = Icons.Filled.Security,
                        iconBg = Color(0xFFDC2626),
                        title = "وضع الأمان / السرقة (رمز PIN)",
                        subtitle = "قفل شاشة السيارة وحمايتها عند تفعيل وضع السرقة",
                        valueText = if (hasSecurityPin) "مفعّل" else "غير محدد",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        expandedChevron = pinSectionExpanded,
                        testTagName = "settings_security_pin_toggle",
                        onClick = { pinSectionExpanded = !pinSectionExpanded }
                    )
                    AnimatedVisibility(visible = pinSectionExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KeyField(
                                label = if (hasSecurityPin) "تغيير رمز PIN (4–8 أرقام)" else "تعيين رمز PIN للمالك (4–8 أرقام)",
                                hint = "مثال: 4829",
                                helper = "يُحفظ مشفّراً محلياً (SHA-256)",
                                value = pinInput,
                                onValueChange = { raw ->
                                    pinInput = raw.filter { it.isDigit() }.take(8)
                                    pinStatus = null
                                },
                                tag = "security_pin_input",
                                isSecret = true,
                                keyboardType = KeyboardType.NumberPassword,
                                titleColor = titleColor,
                                subtitleColor = subtitleColor
                            )
                            pinStatus?.let { (ok, msg) ->
                                Text(
                                    text = msg,
                                    color = if (ok) SayGreen else SayRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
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
                                            pinStatus = Pair(true, "✅ تم حفظ رمز قفل الشاشة ضد السرقة بنجاح")
                                        } else {
                                            pinStatus = Pair(false, "⚠️ أدخل من 4 إلى 8 أرقام فقط")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SayRed),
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
                                        border = BorderStroke(1.dp, SayRed.copy(alpha = 0.6f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("clear_security_pin_btn")
                                    ) {
                                        Text("إزالة", color = SayRed, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        iconBg = Color(0xFFEF4444),
                        title = "حساب Google",
                        subtitle = userEmail ?: "تسجيل الخروج من الحساب السحابي",
                        valueText = "خروج",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "sign_out_btn",
                        onClick = onSignOut
                    )
                }

                // ── Section 4: متقدم ───────────────────────────────────────
                SettingsSectionHeader("متقدم", subtitleColor)
                SettingsGroupCard(cardBg = cardBg, borderColor = dividerColor) {
                    SettingsChevronRow(
                        icon = Icons.Filled.Navigation,
                        iconBg = Color(0xFF3B82F6),
                        title = "تنقل",
                        subtitle = "التوجيه الصوتي وتنبيهات السرعة",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_navigation_row",
                        onClick = onOpenNavPrefs
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.Backup,
                        iconBg = Color(0xFF14B8A6),
                        title = "نسخ احتياطي للبيانات",
                        subtitle = backupStatusText ?: "مزامنة الكشتات وموقع السيارة مع السحابة الآن",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_backup_row",
                        onClick = {
                            onSyncNow()
                            backupStatusText = "✅ تمت المزامنة السحابية الآن"
                        }
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.Storage,
                        iconBg = Color(0xFF8B5CF6),
                        title = "تخزين الخرائط",
                        subtitle = "إدارة مساحة الخرائط المحفوظة بدون إنترنت",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_storage_row",
                        onClick = onOpenOfflineMaps
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))
                    SettingsChevronRow(
                        icon = Icons.Filled.Straighten,
                        iconBg = Color(0xFF64748B),
                        title = "تنسيق الوحدات",
                        subtitle = "وحدات السرعة والمسافات والارتفاع",
                        valueText = if (useMetricUnits) "متري (كم/س • م)" else "إمبراطوري (ميل/س)",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        testTagName = "settings_units_row",
                        onClick = { AppPrefs.setUseMetricUnits(!useMetricUnits) }
                    )
                    HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 58.dp))

                    // Collapsible Developer Settings (all optional keys & OBD-II folded neatly inside!)
                    SettingsChevronRow(
                        icon = Icons.Filled.Code,
                        iconBg = Color(0xFF334155),
                        title = "إعدادات المطور",
                        subtitle = "OBD-II / Traccar ومفاتيح API الاختيارية",
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        expandedChevron = devExpanded,
                        testTagName = "developer_settings_toggle",
                        onClick = { devExpanded = !devExpanded }
                    )

                    AnimatedVisibility(visible = devExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("developer_settings_content"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = dividerColor)

                            // 1. Optional OBD-II / Traccar Backup Tracker
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF06B6D4).copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color(0xFF06B6D4).copy(alpha = 0.35f))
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
                                        Icon(Icons.Filled.Router, contentDescription = null, tint = Color(0xFF0891B2), modifier = Modifier.size(20.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("قطعة التتبع المخفية (OBD-II / Traccar)", color = titleColor, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                            Text("تتبع احتياطي يظهر تلقائياً عند إطفاء الشاشة > 60 ثانية", color = subtitleColor, fontSize = 11.sp)
                                        }
                                        Switch(
                                            checked = traccarEnabled,
                                            onCheckedChange = { enabled ->
                                                traccarEnabled = enabled
                                                traccarTestStatus = null
                                                AppPrefs.updateTraccarConfig(buildCurrentTraccarConfig().copy(enabled = enabled))
                                            },
                                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF06B6D4)),
                                            modifier = Modifier.testTag("traccar_enabled_switch")
                                        )
                                    }

                                    if (traccarEnabled) {
                                        KeyField("رابط خادم Traccar", "https://tracker.example.com", "رابط الخادم المستضيف", traccarUrl, { traccarUrl = it; traccarTestStatus = null }, "traccar_url_input", keyboardType = KeyboardType.Uri, titleColor = titleColor, subtitleColor = subtitleColor)
                                        KeyField("معرّف الجهاز (deviceId أو IMEI)", "12 أو 358912345678901", "رقم الجهاز في Traccar", traccarDeviceId, { traccarDeviceId = it; traccarTestStatus = null }, "traccar_device_id_input", titleColor = titleColor, subtitleColor = subtitleColor)
                                        KeyField("التوكن (API Token)", "RzBFAiEA...", "مفضّل بدل البريد وكلمة المرور", traccarToken, { traccarToken = it; traccarTestStatus = null }, "traccar_token_input", isSecret = true, titleColor = titleColor, subtitleColor = subtitleColor)
                                        KeyField("البريد الإلكتروني (اختياري)", "owner@example.com", "يُستخدم مع كلمة المرور فقط", traccarEmail, { traccarEmail = it; traccarTestStatus = null }, "traccar_email_input", keyboardType = KeyboardType.Email, titleColor = titleColor, subtitleColor = subtitleColor)
                                        KeyField("كلمة المرور (اختياري)", "••••••••", "تُحفظ محلياً على جهازك فقط", traccarPassword, { traccarPassword = it; traccarTestStatus = null }, "traccar_password_input", isSecret = true, keyboardType = KeyboardType.Password, titleColor = titleColor, subtitleColor = subtitleColor)

                                        traccarTestStatus?.let { (ok, msg) ->
                                            Text(msg, color = if (ok) SayGreen else SayRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                                        traccarTestStatus = Pair(true, "✅ متصل بـ ${fix.deviceName} (${fix.speedKmh} كم/س)")
                                                    }.onFailure { err ->
                                                        traccarTestStatus = Pair(false, "⚠️ ${err.message?.take(90) ?: "تعذّر الاتصال"}")
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0891B2)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("traccar_test_save_btn")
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
                                color = SayAccent.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.3f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                                        Text("مفتاح Gemini API مخصص (اختياري)", color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    KeyField("مفتاح Gemini API", "AIzaSy...", "اتركه فارغاً لاستخدام التحقق الافتراضي", gemini, { gemini = it; geminiTestStatus = null }, "key_gemini_input", titleColor = titleColor, subtitleColor = subtitleColor)
                                    geminiTestStatus?.let { (ok, msg) ->
                                        Text(msg, color = if (ok) SayGreen else SayRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                                        geminiTestStatus = Pair(true, "✅ المفتاح شغّال وتم الحفظ ($model)")
                                                    }.onFailure { err ->
                                                        geminiTestStatus = Pair(false, "⚠️ تعذّر التحقق: ${err.message?.take(70) ?: "تأكد من نسخه"}")
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("test_gemini_key_btn")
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
                                            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.6f)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("open_gemini_apikey_page_btn")
                                        ) {
                                            Icon(Icons.Filled.OpenInNew, contentDescription = null, tint = SayAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("مفتاح مجاني", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // 3. Optional External Map / Routing / Cell Keys
                            KeyField("مفتاح TomTom مخصص (اختياري)", "اتركه فارغاً للافتراضي", "للبحث والزحام الحي", tomTom, { tomTom = it }, "key_tomtom_input", titleColor = titleColor, subtitleColor = subtitleColor)
                            KeyField("مفتاح Google Routes API (اختياري)", "AIzaSy...", "للزحام الحي الإضافي", googleRoutes, { googleRoutes = it }, "key_google_routes_input", titleColor = titleColor, subtitleColor = subtitleColor)
                            KeyField("مفتاح Google Places API (اختياري)", "AIzaSy...", "مصدر إضافي للمحلات", googlePlaces, { googlePlaces = it }, "key_google_places_input", titleColor = titleColor, subtitleColor = subtitleColor)
                            KeyField("مفتاح OpenCelliD (إضافي)", "pk.xxxxxxxx...", "قاعدة أبراج إضافية", openCellId, { openCellId = it }, "key_opencellid_input", titleColor = titleColor, subtitleColor = subtitleColor)
                            KeyField("مفتاح MapTiler (إضافي)", "xxxxxxxx...", "تفعيل خرائط MapTiler", mapTiler, { mapTiler = it }, "key_maptiler_input", titleColor = titleColor, subtitleColor = subtitleColor)
                            KeyField("معرّف Sentinel Hub (إضافي)", "xxxxxxxx-xxxx...", "تفعيل صور Sentinel-2", sentinel, { sentinel = it }, "key_sentinel_input", titleColor = titleColor, subtitleColor = subtitleColor)
                            KeyField("رابط Firebase RTDB مخصص", "https://...firebaseio.com", "للتوافق مع أجهزة قديمة", firebase, { firebase = it }, "key_firebase_input", titleColor = titleColor, subtitleColor = subtitleColor)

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
                                    .heightIn(min = 50.dp)
                                    .testTag("settings_save_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SayGreen)
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("حفظ إعدادات المطور", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String, color: Color) {
    Text(
        text = title,
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun SettingsGroupCard(
    cardBg: Color,
    borderColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(0.8.dp, borderColor),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsChevronRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    titleColor: Color,
    subtitleColor: Color,
    onClick: () -> Unit,
    subtitle: String? = null,
    valueText: String? = null,
    expandedChevron: Boolean? = null,
    testTagName: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .let { if (testTagName.isNotBlank()) it.testTag(testTagName) else it }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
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
                color = titleColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = subtitleColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!valueText.isNullOrBlank()) {
            Text(
                text = valueText,
                color = subtitleColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = when (expandedChevron) {
                true -> Icons.Filled.ExpandLess
                false -> Icons.Filled.ExpandMore
                null -> Icons.AutoMirrored.Filled.KeyboardArrowRight
            },
            contentDescription = null,
            tint = subtitleColor.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    testTagName: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(testTagName)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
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
            Text(title, color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle, color = subtitleColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayGreen)
        )
    }
}

@Composable
private fun KeyField(
    label: String,
    hint: String,
    helper: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    isSecret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    titleColor: Color = Color.White,
    subtitleColor: Color = Color(0xFF94A3B8)
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(hint, color = subtitleColor.copy(alpha = 0.7f), fontSize = 12.sp) },
                singleLine = true,
                visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                trailingIcon = if (value.isNotEmpty()) {
                    {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "مسح", tint = subtitleColor)
                        }
                    }
                } else null,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tag)
            )
        }
        Text(helper, color = subtitleColor, fontSize = 11.sp)
    }
}
