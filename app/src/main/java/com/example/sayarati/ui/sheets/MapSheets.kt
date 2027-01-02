package com.example.sayarati.ui.sheets

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FilterHdr
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.DesertGuideEngine
import com.example.sayarati.data.DesertPackImporter
import com.example.sayarati.data.GeoAndRouting
import com.example.sayarati.data.LocationLinkParser
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.data.OsmNamesRepo
import com.example.sayarati.data.PlaceReviewDoc
import com.example.sayarati.data.SayTheme
import com.example.sayarati.data.TowersRepo
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.IdentifyHit
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Pin
import com.example.sayarati.model.Place
import com.example.sayarati.model.TrafficSeverity
import com.example.sayarati.model.kNearbyCats
import com.example.sayarati.ui.components.LightMinimalBg
import com.example.sayarati.ui.components.LightMinimalBlue
import com.example.sayarati.ui.components.LightMinimalCard
import com.example.sayarati.ui.components.LightMinimalDivider
import com.example.sayarati.ui.components.LightMinimalIcon
import com.example.sayarati.ui.components.LightMinimalTextPrimary
import com.example.sayarati.ui.components.LightMinimalTextSecondary
import com.example.sayarati.ui.components.PlaceInsightsSection
import com.example.sayarati.ui.components.rememberVoiceSearchController
import com.example.sayarati.ui.map.SavedOfflineRegion
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

private fun parseColorSafe(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

// ---- 1. Layers & Themes Sheet (Pure White Light Minimal 3-Tab Sheet) ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayersSheetContent(
    vm: SayaratiViewModel,
    onOpenOffline: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    initialTab: Int = 0
) {
    val cfg by vm.mapConfig.collectAsState()
    val displayMode by AppPrefs.displayMode.collectAsState()
    val hiddenDesertCats by AppPrefs.hiddenDesertCategories.collectAsState()
    val isNightUi by vm.isNightUi.collectAsState()
    val lockNorthUp by AppPrefs.lockNorthUpOnRaster.collectAsState()
    val solarHint by vm.solarHint.collectAsState()
    val towersSyncing by vm.towersSyncing.collectAsState()
    val towersMetaRev by vm.towersMetaRev.collectAsState()
    val towerOpFilter by vm.towerOperatorFilter.collectAsState()
    val liveCell by vm.liveCellStatus.collectAsState()
    var offlineRegions by remember { mutableStateOf<List<SavedOfflineRegion>>(emptyList()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var showAddCustom by remember { mutableStateOf(false) }
    var gazetteerCount by remember { mutableIntStateOf(0) }
    var customPackCount by remember { mutableIntStateOf(0) }
    var desertCatCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var lastImportResult by remember { mutableStateOf<DesertPackImporter.ImportResult?>(null) }
    var importingPack by remember { mutableStateOf(false) }
    var towersCount by remember { mutableIntStateOf(0) }
    var towersSyncText by remember { mutableStateOf(TowersRepo.lastSyncLabel()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            gazetteerCount = OsmNamesRepo.totalCount()
            customPackCount = OsmNamesRepo.customPackCount()
            desertCatCounts = OsmNamesRepo.categoryCounts()
        }
        vm.mapController.listOfflineRegions(context) { list ->
            offlineRegions = list
        }
    }
    LaunchedEffect(towersMetaRev) {
        towersCount = withContext(Dispatchers.IO) { TowersRepo.totalCachedCount() }
        towersSyncText = TowersRepo.lastSyncLabel()
    }

    val desertPackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importingPack = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else ""
                    }.orEmpty().ifBlank { uri.lastPathSegment.orEmpty() }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        DesertGuideEngine.importDesertPackStream(stream, displayName)
                    } ?: DesertPackImporter.ImportResult(
                        0,
                        0,
                        OsmNamesRepo.customPackCount(),
                        "خطأ",
                        "تعذّر فتح الملف المختار"
                    )
                }.getOrElse {
                    DesertPackImporter.ImportResult(
                        0,
                        0,
                        OsmNamesRepo.customPackCount(),
                        "خطأ",
                        "تعذّر قراءة ملف معالم البر"
                    )
                }
            }
            importingPack = false
            lastImportResult = res
            withContext(Dispatchers.IO) {
                gazetteerCount = OsmNamesRepo.totalCount()
                customPackCount = OsmNamesRepo.customPackCount()
                desertCatCounts = OsmNamesRepo.categoryCounts()
            }
            vm.emitToast(res.message)
            if (res.importedCount > 0) {
                vm.refreshDesertNamesAfterImport()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.88f)
            .background(LightMinimalCard)
            .navigationBarsPadding()
            .testTag("layers_sheet_light_minimal")
    ) {
        // Header Row (clean spacing + deduplicated day/night solar badge)
        val cleanSolar = solarHint
            .removePrefix("نهاري • ")
            .removePrefix("ليلي • ")
            .removePrefix("نهاري")
            .removePrefix("ليلي")
            .trim()
            .trimStart('•', ' ')
        val modeBadgeText = buildString {
            append(if (isNightUi) "ليلي" else "نهاري")
            if (cleanSolar.isNotEmpty()) {
                append(" • ")
                append(cleanSolar)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "مصدر الخريطة والطبقات",
                color = LightMinimalTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = modeBadgeText,
                color = LightMinimalTextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Fixed-height 3-Tab Strip (48.dp) with crisp #1E88E5 bottom underline indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tabs = listOf(
                Triple(0, "خرائط الإنترنت", "layers_tab_online"),
                Triple(1, "بدون إنترنت", "layers_tab_offline"),
                Triple(2, "أغطية تراكمية", "layers_tab_overlays")
            )
            tabs.forEach { (idx, label, tag) ->
                val active = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable { selectedTab = idx }
                        .testTag(tag)
                ) {
                    Text(
                        text = label,
                        color = if (active) LightMinimalBlue else LightMinimalTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.84f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                            .background(if (active) LightMinimalBlue else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.7.dp, color = LightMinimalDivider)

        // Scrollable Tab Body (takes all remaining vertical height below fixed tab bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp)
        ) {
            when (selectedTab) {
                // ── TAB 1: خرائط الإنترنت ─────────────────────────────────
                0 -> {
                    // Compact Day / Night / Auto display mode pill row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("display_mode_card"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val modes = listOf(
                            Triple(DisplayMode.AUTO, "تلقائي", "شروق/غروب"),
                            Triple(DisplayMode.DAY, "نهاري", "فاتح"),
                            Triple(DisplayMode.NIGHT, "ليلي", "داكن")
                        )
                        modes.forEach { (m, title, sub) ->
                            val selected = displayMode == m
                            Surface(
                                onClick = { vm.setDisplayMode(m) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) LightMinimalBlue.copy(alpha = 0.12f) else LightMinimalBg,
                                border = BorderStroke(
                                    width = if (selected) 1.2.dp else 0.7.dp,
                                    color = if (selected) LightMinimalBlue else LightMinimalDivider
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("display_mode_${m.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = title,
                                        color = if (selected) LightMinimalBlue else LightMinimalTextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = sub,
                                        color = LightMinimalTextSecondary,
                                        fontSize = 10.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Section 1: 5 Clean Saudi Desert & City Themes as crisp white rows
                    LayersSectionCaption("خرائط البر والتضاريس المخصصة")
                    MapStyleEngine.themes.forEachIndexed { idx, theme ->
                        val selected = cfg.baseId == "theme" && cfg.themeId == theme.id
                        val (icon, sub) = when (theme.id) {
                            "desert_reserves" -> Icons.Outlined.Landscape to "حدود المحميات، النفود، الأودية، والآبار"
                            "topo_contour_3d" -> Icons.Outlined.Terrain to "خطوط الكنتور وتظليل الجبال والقمم 3D"
                            "rahal" -> Icons.Outlined.Explore to "خريطة رحال الذهبية للصحراء والمدن"
                            "clear" -> Icons.Outlined.Map to "تخطيط شوارع وأحياء المدن بوضوح عالٍ"
                            else -> Icons.Outlined.DarkMode to "خريطة داكنة مريحة للقيادة الليلية"
                        }
                        LayersMapListRow(
                            icon = icon,
                            title = theme.name,
                            subtitle = sub,
                            selected = selected,
                            swatchHex = theme.p.sand,
                            testTagName = "theme_card_${theme.id}",
                            onClick = { MapStyleEngine.setTheme(theme.id) }
                        )
                        if (idx < MapStyleEngine.themes.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.7.dp,
                                color = LightMinimalDivider,
                                modifier = Modifier.padding(start = 58.dp, end = 16.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 6.dp,
                        color = LightMinimalBg,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    // Section 2: Keyless Online Base Maps (Google, Satellite, Esri, Topo...)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "خرائط الإنترنت والأقمار الصناعية",
                            color = LightMinimalTextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            onClick = { showAddCustom = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_custom_map_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = LightMinimalBlue,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "رابط مخصص",
                                color = LightMinimalBlue,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    val onlineMaps = MapStyleEngine.visibleBaseMaps()
                    onlineMaps.forEachIndexed { idx, bm ->
                        val selected = cfg.baseId == bm.id
                        val mapIcon = when {
                            bm.id == "openfreemap_vector" -> Icons.Outlined.Map
                            bm.id.contains("sat") || bm.id.contains("hybrid") || bm.id.contains("esri") ->
                                Icons.Outlined.SatelliteAlt
                            bm.id.contains("topo") || bm.id.contains("terrain") ->
                                Icons.Outlined.Terrain
                            else -> Icons.Outlined.Public
                        }
                        LayersMapListRow(
                            icon = mapIcon,
                            title = bm.name,
                            subtitle = bm.hint,
                            selected = selected,
                            testTagName = "base_map_item_${bm.id}",
                            trailingAction = if (bm.isCustom) {
                                {
                                    IconButton(onClick = { MapStyleEngine.removeCustomMap(bm.id) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "حذف الخريطة",
                                            tint = SayRed
                                        )
                                    }
                                }
                            } else null,
                            onClick = {
                                MapStyleEngine.setBase(bm.id)
                                if (lockNorthUp && MapStyleEngine.isRasterBakedTextStyle(cfg.copy(baseId = bm.id))) {
                                    vm.emitToast("اتجاه الشمال للحفاظ على وضوح نصوص صور جوجل")
                                }
                            }
                        )
                        if (selected && lockNorthUp && MapStyleEngine.isRasterBakedTextStyle(cfg)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LightMinimalBlue.copy(alpha = 0.06f))
                                    .padding(horizontal = 20.dp, vertical = 7.dp)
                                    .testTag("raster_north_lock_note"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Explore,
                                    contentDescription = null,
                                    tint = LightMinimalBlue,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "اتجاه الشمال للحفاظ على وضوح نصوص صور جوجل",
                                    color = LightMinimalTextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (bm.id == "google_road" && selected) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LightMinimalBg.copy(alpha = 0.65f))
                                    .clickable { MapStyleEngine.setGoogleRoadDirect(!cfg.googleRoadDirect) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .testTag("google_road_direct_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "مربعات قوقل المباشرة",
                                        color = LightMinimalTextPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "أحياء وشوارع السعودية مباشرة • أوقفها للتبديل إلى Esri",
                                        color = LightMinimalTextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                Switch(
                                    checked = cfg.googleRoadDirect,
                                    onCheckedChange = { MapStyleEngine.setGoogleRoadDirect(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = LightMinimalBlue
                                    )
                                )
                            }
                        }
                        if (idx < onlineMaps.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.7.dp,
                                color = LightMinimalDivider,
                                modifier = Modifier.padding(start = 58.dp, end = 16.dp)
                            )
                        }
                    }
                }

                // ── TAB 2: خرائط بدون إنترنت ──────────────────────────────
                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Offline Map Regions
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LightMinimalBg,
                            border = BorderStroke(0.7.dp, LightMinimalDivider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudDownload,
                                        contentDescription = null,
                                        tint = LightMinimalBlue,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "المناطق المحفوظة بدون إنترنت",
                                            color = LightMinimalTextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (offlineRegions.isEmpty()) "لا توجد مناطق منزّلة بعد"
                                            else "${offlineRegions.size} منطقة جاهزة للعمل بدون شبكة",
                                            color = LightMinimalTextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (offlineRegions.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = LightMinimalCard,
                                        border = BorderStroke(0.7.dp, LightMinimalDivider)
                                    ) {
                                        Column {
                                            offlineRegions.take(5).forEachIndexed { idx, reg ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = reg.name.ifBlank { "منطقة محفوظة" },
                                                        color = LightMinimalTextPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    val mb = reg.sizeBytes / (1024.0 * 1024.0)
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f MB", mb),
                                                        color = LightMinimalBlue,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                if (idx < offlineRegions.take(5).lastIndex) {
                                                    HorizontalDivider(thickness = 0.7.dp, color = LightMinimalDivider)
                                                }
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = { onClose(); onOpenOffline() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("layers_offline_btn"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LightMinimalBlue,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تنزيل وإدارة الخرائط بدون نت", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Offline Saudi Desert Landmarks Summary
                        if (gazetteerCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFEFF6FF),
                                border = BorderStroke(0.7.dp, LightMinimalBlue.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%,d", gazetteerCount)} معلم بري سعودي محفوظ بدون إنترنت" +
                                        (if (customPackCount > 0) " (منها ${String.format(Locale.US, "%,d", customPackCount)} مستوردة)" else "") +
                                        " — شعبان، فياض، عروق، نقا، جبال، دحول ومحميات",
                                    color = Color(0xFF1E3A8A),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        // GPX / KML Importer & Desert Category Toggles
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LightMinimalCard,
                            border = BorderStroke(0.7.dp, LightMinimalDivider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("desert_pack_settings_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "ملفات GPX / KML ومعالم البر",
                                            color = LightMinimalTextPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "استيراد مواقع البر (رحال / السياري) والتحكم بالفئات",
                                            color = LightMinimalTextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (customPackCount > 0) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        OsmNamesRepo.clearCustomPack()
                                                        gazetteerCount = OsmNamesRepo.totalCount()
                                                        customPackCount = OsmNamesRepo.customPackCount()
                                                        desertCatCounts = OsmNamesRepo.categoryCounts()
                                                    }
                                                    lastImportResult = null
                                                    vm.refreshDesertNamesAfterImport()
                                                    vm.emitToast("تم مسح الحزمة المستوردة وإبقاء المعالم الأساسية")
                                                }
                                            },
                                            modifier = Modifier.testTag("map_settings_clear_desert_pack_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = "مسح الحزمة المستوردة",
                                                tint = SayRed
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        desertPackLauncher.launch(
                                            arrayOf(
                                                "application/gpx+xml",
                                                "application/vnd.google-earth.kml+xml",
                                                "application/xml",
                                                "text/xml",
                                                "application/geo+json",
                                                "application/json",
                                                "text/csv",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    enabled = !importingPack,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LightMinimalBlue,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("map_settings_import_desert_pack_btn")
                                ) {
                                    if (importingPack) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("جاري قراءة وتصنيف معالم البر…", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "استيراد ملف معالم البر (GPX/KML)",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                lastImportResult?.let { res ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFECFDF5),
                                        border = BorderStroke(0.7.dp, SayGreen.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("desert_pack_import_summary")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = res.message,
                                                color = Color(0xFF065F46),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            val stats = listOf(
                                                Triple("أودية", res.wadiCount, "#1565C0"),
                                                Triple("جبال", res.jabalCount, "#3E2723"),
                                                Triple("فياض", res.fayadCount, "#1B5E20"),
                                                Triple("نفود", res.nafudCount, "#C62828"),
                                                Triple("آبار", res.waterCount, "#1565C0")
                                            ).filter { it.second > 0 }
                                            if (stats.isNotEmpty()) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    stats.forEach { (label, count, hex) ->
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Box(Modifier.size(8.dp).background(parseColorSafe(hex), CircleShape))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("$label: $count", color = LightMinimalTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = "إظهار / إخفاء فئات البر:",
                                    color = LightMinimalTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val filterItems = listOf(
                                    Triple("wadi", "أودية وسبخات", "#1565C0"),
                                    Triple("jabal", "جبال ودحول", "#3E2723"),
                                    Triple("fayad", "فياض وروضات", "#1B5E20"),
                                    Triple("nafud", "نفود وطعوس", "#C62828"),
                                    Triple("water", "آبار وموارد", "#1565C0"),
                                    Triple("hijra", "هجر وقرى", "#1E1E1E")
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    filterItems.forEach { (groupId, label, hex) ->
                                        val visible = groupId !in hiddenDesertCats
                                        val count = desertCatCounts[groupId] ?: 0
                                        val dotColor = parseColorSafe(hex)
                                        FilterChip(
                                            selected = visible,
                                            onClick = { vm.setDesertCategoryVisible(groupId, !visible) },
                                            leadingIcon = {
                                                Box(Modifier.size(9.dp).background(if (visible) dotColor else LightMinimalDivider, CircleShape))
                                            },
                                            label = {
                                                val countSuffix = if (count > 0) " ($count)" else ""
                                                Text("$label$countSuffix", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = LightMinimalBlue.copy(alpha = 0.12f),
                                                selectedLabelColor = LightMinimalTextPrimary,
                                                containerColor = LightMinimalBg,
                                                labelColor = LightMinimalTextSecondary
                                            ),
                                            border = BorderStroke(0.7.dp, if (visible) LightMinimalBlue.copy(alpha = 0.5f) else LightMinimalDivider),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("desert_cat_filter_$groupId")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ── TAB 3: أغطية تراكمية ─────────────────────────────────
                else -> {
                    data class OverlayRowSpec(
                        val id: String,
                        val icon: ImageVector,
                        val title: String,
                        val subtitle: String
                    )
                    val overlays = listOf(
                        OverlayRowSpec("contours", Icons.Outlined.Terrain, "خطوط الكنتور والارتفاعات", "خطوط الارتفاعات التضاريسية للجبال والأودية"),
                        OverlayRowSpec("relief", Icons.Outlined.FilterHdr, "تظليل الجبال والتضاريس 3D", "تظليل المرتفعات والكتل الجبلية بشكل ثلاثي الأبعاد"),
                        OverlayRowSpec("towers", Icons.Outlined.CellTower, "أبراج الاتصال (STC / موبايلي / زين)", "أبراج التغطية ثلاثية الأبعاد مع تصفية المشغّلين"),
                        OverlayRowSpec("borders", Icons.Outlined.Layers, "حدود المحميات والمناطق", "إبراز حدود المحميات والمناطق الإدارية"),
                        OverlayRowSpec("tracks", Icons.Outlined.Route, "المسارات الترابية والمدقات", "خطوط ردميات البر والدروب الترابية المتقطعة"),
                        OverlayRowSpec("rain", Icons.Outlined.WaterDrop, "رادار الأمطار والسحب المباشر", "تغطية الأمطار الحية فوق الخريطة (RainViewer)"),
                        OverlayRowSpec("hazards", Icons.Outlined.WarningAmber, "نقاط التحذير (مطبات / رادارات)", "تظهر للجميع وللقافلة مع تنبيه صوتي"),
                        OverlayRowSpec("trail", Icons.Outlined.Explore, "مسار الرحلة المسجّل", "عرض خط مسار سيارتك على الخريطة"),
                        OverlayRowSpec("pins", Icons.Outlined.BookmarkBorder, "كشتاتي ومواقعي المحفوظة", "عرض الدبابيس والمواقع المحفوظة"),
                        OverlayRowSpec("names", Icons.Outlined.Landscape, "مسميات البر والأودية (بدون نت)", "الفياض، العروق، الجبال، الدحول والشعبان"),
                        OverlayRowSpec("nolabels", Icons.Outlined.VisibilityOff, "إخفاء الأسماء والشوارع", "عرض الخريطة الصافية بدون كتابات")
                    )

                    overlays.forEachIndexed { idx, spec ->
                        val checked = cfg.has(spec.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { MapStyleEngine.setOverlay(spec.id, !checked) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("overlay_toggle_${spec.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = null,
                                tint = if (checked) LightMinimalBlue else LightMinimalIcon,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = spec.title,
                                    color = LightMinimalTextPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = spec.subtitle,
                                    color = LightMinimalTextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = { on -> MapStyleEngine.setOverlay(spec.id, on) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = LightMinimalBlue,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = LightMinimalDivider
                                )
                            )
                        }

                        if (spec.id == "towers") {
                            Surface(
                                color = LightMinimalBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.7.dp, LightMinimalDivider),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (liveCell.active) {
                                        Text(
                                            text = "برجك الآن: ${liveCell.operator} ${liveCell.genDisplay} • ${liveCell.qualityArabic} (${liveCell.dbm} dBm)",
                                            color = SayGreen,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.CellTower, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (towersCount > 0) "أبراج محفوظة: $towersCount • $towersSyncText" else towersSyncText,
                                            color = LightMinimalTextSecondary,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            Triple(0, "الكل", "#64748B"),
                                            Triple(1, "STC", "#A855F7"),
                                            Triple(3, "موبايلي", "#0EA5E9"),
                                            Triple(4, "زين", "#10B981"),
                                            Triple(-1, "أخرى", "#F97316")
                                        ).forEach { (opId, label, hex) ->
                                            val active = towerOpFilter == opId
                                            val chipColor = parseColorSafe(hex)
                                            FilterChip(
                                                selected = active,
                                                onClick = { vm.setTowerOperatorFilter(opId) },
                                                label = {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        if (opId != 0) {
                                                            Box(Modifier.size(8.dp).clip(CircleShape).background(chipColor))
                                                        }
                                                        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                                    }
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = LightMinimalBlue.copy(alpha = 0.14f),
                                                    selectedLabelColor = LightMinimalTextPrimary,
                                                    containerColor = LightMinimalCard,
                                                    labelColor = LightMinimalTextSecondary
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("tower_filter_$opId")
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { vm.refreshTowersNow() },
                                        enabled = !towersSyncing,
                                        border = BorderStroke(0.7.dp, LightMinimalBlue),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("refresh_towers_now_btn")
                                    ) {
                                        if (towersSyncing) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LightMinimalBlue, strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Text("جاري جلب أحدث الأبراج…", color = LightMinimalTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        } else {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("تحديث الأبراج الآن", color = LightMinimalBlue, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        if (idx < overlays.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.7.dp,
                                color = LightMinimalDivider,
                                modifier = Modifier.padding(start = 52.dp, end = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddCustom) {
        AddCustomMapDialog(
            onDismiss = { showAddCustom = false },
            onAdd = { name, url ->
                val added = MapStyleEngine.addCustomMap(name, url)
                if (added != null) {
                    showAddCustom = false
                    vm.emitToast("تمت إضافة الخريطة ✅")
                } else {
                    vm.emitToast("⚠️ يرجى إدخال رابط HTTPS عام وصالح للخريطة")
                }
            }
        )
    }
}

@Composable
private fun LayersSectionCaption(text: String) {
    Text(
        text = text,
        color = LightMinimalTextSecondary,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun LayersMapListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    testTagName: String,
    swatchHex: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .background(if (selected) LightMinimalBlue.copy(alpha = 0.06f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(
                    if (swatchHex != null) parseColorSafe(swatchHex).copy(alpha = 0.35f)
                    else LightMinimalBg
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) LightMinimalBlue else LightMinimalIcon,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) LightMinimalBlue else LightMinimalTextPrimary,
                fontSize = 14.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = LightMinimalTextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingAction != null) {
            trailingAction()
        } else if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "الخريطة المفعّلة",
                tint = LightMinimalBlue,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun AddCustomMapDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val urlValid = remember(url) { MapStyleEngine.validateCustomMapUrl(url) != null }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF162130),
        title = { Text("إضافة خريطة مخصصة", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(48) },
                    label = { Text("اسم الخريطة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it.take(500) },
                        label = { Text("رابط HTTPS لـ XYZ {z}/{x}/{y} أو Style JSON") },
                        singleLine = true,
                        isError = url.isNotBlank() && !urlValid,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (url.isNotBlank() && !urlValid) {
                    Text(
                        "يجب أن يكون الرابط بصيغة https:// عام وآمن",
                        color = Color(0xFFF87171),
                        fontSize = 11.5.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (urlValid) onAdd(name.trim(), url.trim()) },
                enabled = urlValid,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent)
            ) { Text("إضافة", color = Color.White) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = SayTextSecondary) } }
    )
}

// ---- 2. Search & Nearby Sheet ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchSheetContent(
    vm: SayaratiViewModel,
    navActive: Boolean = false,
    onPlaceSelected: (Place) -> Unit,
    onShowAllOnMap: (query: String, places: List<Place>, selectedIndex: Int) -> Unit,
    onPickCategoryOnMap: (NearbyCat) -> Unit,
    onPickAlongRouteOnMap: ((NearbyCat) -> Unit)? = null,
    onVoiceQueryOnMap: ((String) -> Unit)? = null,
    onNavigateToPin: ((Pin) -> Unit)? = null,
    onSetHomeOrWork: ((kind: String) -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val recentSearches by AppPrefs.recentSearches.collectAsState()
    val savedPins by AppPrefs.pins.collectAsState()
    val commuteEstimates by vm.commuteEstimates.collectAsState()
    val homePin = remember(savedPins) { vm.findHomePin(savedPins) }
    val workPin = remember(savedPins) { vm.findWorkPin(savedPins) }
    val otherSavedPins = remember(savedPins, homePin, workPin) {
        savedPins.filter { it.id != homePin?.id && it.id != workPin?.id }
    }

    LaunchedEffect(Unit) {
        vm.refreshCommuteEstimates(force = false)
    }

    val voiceController = rememberVoiceSearchController(
        onResult = { spoken ->
            AppPrefs.addRecentSearch(spoken)
            if (onVoiceQueryOnMap != null) {
                onVoiceQueryOnMap(spoken)
            } else {
                query = spoken
            }
        },
        onError = { msg -> vm.emitToast(msg) }
    )
    val voiceListening = voiceController.isListening()
    val voicePartial = voiceController.partialText()

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList()
            errorMsg = null
            return@LaunchedEffect
        }
        val origin = vm.currentUserOrigin() ?: (vm.mapController.camera.value.lat to vm.mapController.camera.value.lng)
        val savedMatches = vm.searchSavedPins(q, origin)
        if (savedMatches.isNotEmpty()) {
            results = savedMatches
            errorMsg = null
        }
        delay(450L)
        loading = true
        errorMsg = null
        // Support pasting WhatsApp / Google Maps links or raw coordinates directly into Search!
        val linkPlace = LocationLinkParser.parseTextOrUrl(q)
        if (linkPlace != null) {
            val d = GeoMath.meters(origin.first, origin.second, linkPlace.lat, linkPlace.lng)
            results = listOf(linkPlace.copy(icon = "🔗", dist = d))
            loading = false
            return@LaunchedEffect
        }
        val found = runCatching { GeoAndRouting.search(q, origin.first, origin.second) }.getOrNull()
        loading = false
        if (found == null) {
            if (savedMatches.isNotEmpty()) {
                results = savedMatches
                errorMsg = null
            } else {
                results = emptyList()
                errorMsg = "خوادم البحث مشغولة حالياً — جرب مرة ثانية"
            }
        } else {
            val dedupedRemote = found.filter { remote ->
                savedMatches.none { s -> GeoMath.meters(s.lat, s.lng, remote.lat, remote.lng) < 60.0 }
            }
            val combined = savedMatches + dedupedRemote
            results = combined
            if (combined.isEmpty()) errorMsg = "ما لقينا نتائج لـ «$q»"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(min = 360.dp, max = 610.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("البحث والأقرب على الخريطة", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
        Text(
            "تحدث بالصوت أو اختر تصنيف لعرض جميع الخيارات مباشرة على الخريطة مع نسبة الإقبال وتقييمات المجتمع",
            color = SayMuted,
            fontSize = 12.sp
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("ابحث عن مطعم، كوفي، فيضة، أو الصق رابط…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = ""; results = emptyList(); errorMsg = null }) {
                            Icon(Icons.Filled.Clear, contentDescription = "مسح")
                        }
                    }
                    IconButton(
                        onClick = { voiceController.start() },
                        modifier = Modifier.testTag("search_voice_btn")
                    ) {
                        Icon(
                            imageVector = if (voiceListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (voiceListening) "إيقاف البحث الصوتي" else "البحث الصوتي",
                            tint = if (voiceListening) SayRed else SayGreen
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("search_input")
        )

        // Live Voice Listening indicator pill
        if (voiceListening) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SayRed.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, SayRed.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = SayRed, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (voicePartial.isNotBlank()) "🎤 «$voicePartial»" else "🎤 تكلّم الآن باسم المكان أو الكوفي أو المطعم…",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Favorite Shortcuts Strip (Home / Work with live traffic ETA + saved favorites — 1 tap to navigate!)
        if (query.isBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "⭐ اختصارات أماكني المفضلة (انطلاق فوري بالأسرع)",
                    color = SayAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val homeEst = commuteEstimates["home"]
                    val workEst = commuteEstimates["work"]
                    FavoriteShortcutTile(
                        emoji = "🏠",
                        title = homePin?.name ?: "البيت",
                        subtitle = when {
                            homePin == null -> "تعيين موقعي الحالي"
                            homeEst != null -> {
                                val mins = (homeEst.durationSeconds / 60.0).toInt().coerceAtLeast(1)
                                "${homeEst.severity.emoji} $mins د"
                            }
                            else -> "انطلق الآن"
                        },
                        accentColor = when (homeEst?.severity) {
                            TrafficSeverity.HEAVY, TrafficSeverity.SEVERE -> SayRed
                            TrafficSeverity.MODERATE -> SayAccent
                            else -> SayGreen
                        },
                        isSet = homePin != null,
                        modifier = Modifier.weight(1f).testTag("search_shortcut_home"),
                        onClick = {
                            if (homePin != null) {
                                if (onNavigateToPin != null) onNavigateToPin(homePin)
                                else onPlaceSelected(Place(homePin.name, "⭐ البيت", homePin.lat, homePin.lng, icon = "🏠"))
                            } else {
                                onSetHomeOrWork?.invoke("home")
                            }
                        }
                    )
                    FavoriteShortcutTile(
                        emoji = "💼",
                        title = workPin?.name ?: "العمل",
                        subtitle = when {
                            workPin == null -> "تعيين موقعي الحالي"
                            workEst != null -> {
                                val mins = (workEst.durationSeconds / 60.0).toInt().coerceAtLeast(1)
                                "${workEst.severity.emoji} $mins د"
                            }
                            else -> "انطلق الآن"
                        },
                        accentColor = when (workEst?.severity) {
                            TrafficSeverity.HEAVY, TrafficSeverity.SEVERE -> SayRed
                            TrafficSeverity.MODERATE -> SayAccent
                            else -> SayBlue
                        },
                        isSet = workPin != null,
                        modifier = Modifier.weight(1f).testTag("search_shortcut_work"),
                        onClick = {
                            if (workPin != null) {
                                if (onNavigateToPin != null) onNavigateToPin(workPin)
                                else onPlaceSelected(Place(workPin.name, "⭐ العمل", workPin.lat, workPin.lng, icon = "💼"))
                            } else {
                                onSetHomeOrWork?.invoke("work")
                            }
                        }
                    )
                }
                if (otherSavedPins.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        otherSavedPins.take(10).forEachIndexed { idx, pin ->
                            val pinEmoji = when (pin.icon.lowercase(Locale.ROOT)) {
                                "camp" -> "⛺"
                                "fuel" -> "⛽"
                                "water" -> "💧"
                                else -> "⭐"
                            }
                            FilterChip(
                                selected = false,
                                onClick = {
                                    if (onNavigateToPin != null) onNavigateToPin(pin)
                                    else onPlaceSelected(Place(pin.name, "⭐ محفوظ", pin.lat, pin.lng, icon = pinEmoji))
                                },
                                label = {
                                    Text(
                                        "$pinEmoji ${pin.name}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = SayAccent.copy(alpha = 0.14f),
                                    labelColor = Color.White
                                ),
                                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.4f)),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("search_fav_pin_$idx")
                            )
                        }
                    }
                }
            }
        }

        // On-Route Quick Bar during active navigation ("على طريقي")
        if (navActive && onPickAlongRouteOnMap != null) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "🛣️ على طريقك الآن (بدون انحراف):",
                    color = SayGreen,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Black
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val onRouteCats = remember {
                        kNearbyCats.filter { it.id in setOf("cafe", "fuel", "restaurant", "mosque", "market", "pharmacy") }
                    }
                    onRouteCats.forEach { cat ->
                        FilterChip(
                            selected = true,
                            onClick = { onPickAlongRouteOnMap(cat) },
                            label = { Text("${cat.icon} ${cat.label} على طريقي", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SayGreen.copy(alpha = 0.22f),
                                selectedLabelColor = Color.White
                            ),
                            border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.6f)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("search_onroute_${cat.id}")
                        )
                    }
                }
            }
        }

        // Recent Search History Chips (persisted last 6)
        if (recentSearches.isNotEmpty() && query.isBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = SayMuted, modifier = Modifier.size(15.dp))
                        Text("عمليات البحث الأخيرة", color = SayMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = { AppPrefs.clearRecentSearches() },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("search_clear_history_btn")
                    ) {
                        Text("مسح", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    recentSearches.forEachIndexed { i, term ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (onVoiceQueryOnMap != null) onVoiceQueryOnMap(term) else query = term
                            },
                            label = { Text("🕒 $term", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White.copy(alpha = 0.08f),
                                labelColor = Color.White
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("search_recent_$i")
                        )
                    }
                }
            }
        }

        // 11 Instant Map-First Nearby Categories
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            kNearbyCats.forEach { cat ->
                FilterChip(
                    selected = false,
                    onClick = { onPickCategoryOnMap(cat) },
                    label = { Text("${cat.icon} ${cat.label}", fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SayTileBg,
                        labelColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("search_cat_${cat.id}")
                )
            }
        }

        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(color = SayAccent, modifier = Modifier.size(24.dp), strokeWidth = 2.6.dp)
                Spacer(Modifier.width(10.dp))
                Text("جاري البحث السريع حولك…", color = SayTextSecondary, fontSize = 14.sp)
            }
        } else if (errorMsg != null) {
            Text(errorMsg!!, color = SayTextSecondary, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
        } else if (results.isNotEmpty()) {
            // Instant "Show ALL options on the map" primary CTA
            Button(
                onClick = {
                    val trimmed = query.trim()
                    if (trimmed.length >= 2) AppPrefs.addRecentSearch(trimmed)
                    onShowAllOnMap(trimmed, results, 0)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("search_show_all_map_btn")
            ) {
                Icon(Icons.Filled.Map, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "عرض جميع الخيارات على الخريطة (${results.size})",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(results.indices.toList()) { idx ->
                    val p = results[idx]
                    Surface(
                        onClick = {
                            val trimmed = query.trim()
                            if (trimmed.length >= 2) AppPrefs.addRecentSearch(trimmed)
                            if (results.size > 1) {
                                onShowAllOnMap(trimmed, results, idx)
                            } else {
                                onPlaceSelected(p)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = SayTileBg
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p.icon, fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    p.name,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (p.sub.isNotBlank()) {
                                    Text(p.sub, color = SayMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                if (p.dist != null) {
                                    Text(
                                        GeoMath.fmtDist(p.dist),
                                        color = SayAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                if (p.popularityPct > 0) {
                                    Text(
                                        "🔥 ${p.popularityPct}%",
                                        color = SayGreen,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- 3. Place Detail Sheet ----
@Composable
fun PlaceSheetContent(
    place: Place,
    userOrigin: Pair<Double, Double>?,
    hits: List<IdentifyHit>,
    recommended: Boolean = false,
    reviews: List<PlaceReviewDoc> = emptyList(),
    reviewsLoading: Boolean = false,
    onToggleRecommend: (() -> Unit)? = null,
    onSubmitReview: ((rating: Int, recommended: Boolean, comment: String) -> Unit)? = null,
    onStartNav: () -> Unit,
    onSavePin: () -> Unit,
    onOpenDesertGuide: () -> Unit,
    onCopyCoords: (String) -> Unit
) {
    val context = LocalContext.current
    var detailedPlace by remember(place.lat, place.lng, place.name) { mutableStateOf(place) }
    var enriching by remember(place.lat, place.lng, place.name) { mutableStateOf(false) }

    LaunchedEffect(place.lat, place.lng, place.name) {
        if (place.openingHours.isBlank() || place.popularityPct == 0) {
            enriching = true
            detailedPlace = runCatching {
                GeoAndRouting.enrichPlace(place, userOrigin?.first, userOrigin?.second)
            }.getOrDefault(place)
            enriching = false
        }
    }

    val coords = "${"%.5f".format(Locale.US, detailedPlace.lat)}, ${"%.5f".format(Locale.US, detailedPlace.lng)}"
    val distText = remember(detailedPlace, userOrigin) {
        if (userOrigin == null) null
        else {
            val d = GeoMath.meters(userOrigin.first, userOrigin.second, detailedPlace.lat, detailedPlace.lng)
            val b = GeoMath.bearing(userOrigin.first, userOrigin.second, detailedPlace.lat, detailedPlace.lng)
            "${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("${detailedPlace.icon} ${detailedPlace.name}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        if (detailedPlace.sub.isNotBlank()) {
            Text(detailedPlace.sub, color = SayTextSecondary, fontSize = 14.sp)
        }
        if (distText != null) {
            Text("يبعد عنك: $distText", color = SayAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        // Rich Venue Details, Live Popularity/Demand Meter & Cloud Community Reviews
        PlaceInsightsSection(
            place = detailedPlace,
            recommended = recommended,
            enriching = enriching,
            darkCard = true,
            reviews = reviews,
            reviewsLoading = reviewsLoading,
            onToggleRecommend = onToggleRecommend,
            onSubmitReview = onSubmitReview
        )

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text("📍 $coords", color = SayMuted, fontSize = 13.sp)
        }

        if (hits.isNotEmpty()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            hits.take(5).forEach { h ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(32.dp).background(h.color, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(h.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(h.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if (!h.sub.isNullOrBlank()) Text(h.sub, color = SayMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onStartNav,
                modifier = Modifier.weight(1f).height(50.dp).testTag("place_nav_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Directions, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("ابدأ الملاحة", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onSavePin,
                modifier = Modifier.weight(1f).height(50.dp).testTag("place_save_pin_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("حفظ كشتة", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    val card = LocationLinkParser.buildShareCard(
                        title = place.name,
                        lat = place.lat,
                        lng = place.lng,
                        origin = userOrigin,
                        subtitle = place.sub.takeIf { it.isNotBlank() }
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, card)
                    }
                    runCatching { context.startActivity(Intent.createChooser(sendIntent, "مشاركة الموقع")) }
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("place_share_card_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("مشاركة بطاقة", color = Color.White, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onOpenDesertGuide,
                modifier = Modifier.weight(1f).height(48.dp).testTag("place_desert_guide_btn"),
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.WbSunny, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("الطقس والقبلة", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    val uri = Uri.parse("geo:${place.lat},${place.lng}?q=${place.lat},${place.lng}(${Uri.encode(place.name)})")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                },
                modifier = Modifier.weight(1f).height(48.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Map, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("خرائط قوقل", color = Color.White)
            }
            OutlinedButton(
                onClick = { onCopyCoords(coords) },
                modifier = Modifier.weight(1f).height(48.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("نسخ الإحداثية", color = Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---- 4. GNSS Satellites Sheet ----
@Composable
fun GnssSheetContent(vm: SayaratiViewModel) {
    val st by vm.gnssState.collectAsState()
    DisposableEffect(Unit) {
        vm.gnssMonitor.start()
        onDispose { vm.gnssMonitor.stop() }
    }

    val constellations = listOf(
        Triple("GPS", "الأمريكي (GPS)", Color(0xFF3B82F6)),
        Triple("GLONASS", "الروسي (GLONASS)", Color(0xFFEF4444)),
        Triple("Galileo", "الأوروبي (Galileo)", Color(0xFF22C55E)),
        Triple("BeiDou", "الصيني (BeiDou)", Color(0xFFF59E0B)),
        Triple("QZSS", "الياباني (QZSS)", Color(0xFFA855F7)),
        Triple("SBAS", "التصحيح (SBAS)", Color(0xFF06B6D4))
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "الأقمار الصناعية (GNSS)",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(color = SayGreen.copy(alpha = 0.2f), shape = RoundedCornerShape(12.dp)) {
                Text(
                    "مستخدم: ${st.totalUsed}",
                    color = SayGreen,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (st.error != null) {
            Text(st.error!!, color = Color(0xFFF87171), fontSize = 14.sp)
        }
        if (st.dualFreq) {
            Surface(color = SayBlue.copy(alpha = 0.25f), shape = RoundedCornerShape(12.dp)) {
                Text(
                    "⚡ تردد مزدوج L1 + L5 مفعّل — دقة عالية جداً",
                    color = Color(0xFF93C5FD),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        constellations.forEach { (key, label, col) ->
            val seen = st.seen[key] ?: 0
            val used = st.used[key] ?: 0
            val frac = if (seen > 0) (used.toFloat() / seen.toFloat()).coerceIn(0f, 1f) else 0f
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text("$used / $seen قمر", color = SayTextSecondary, fontSize = 13.sp, maxLines = 1, softWrap = false)
                }
                LinearProgressIndicator(
                    progress = { frac },
                    color = col,
                    trackColor = SayTileBg,
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }
        Text(
            "ملاحظة: يجب أن تكون في مكان مكشوف للسماء لالتقاط الأقمار الصناعية بسرعة.",
            color = SayMuted,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
    }
}

// ---- 5. Offline Regions Picker Sheet ----
private data class OfflinePreset(
    val name: String,
    val sub: String,
    val bounds: LatLngBounds?,
    val minZ: Double,
    val maxZ: Double
)

private fun estimateTiles(b: LatLngBounds, minZ: Int, maxZ: Int): Int {
    var total = 0
    for (z in minZ..maxZ) {
        val n = 2.0.pow(z)
        fun xOf(lo: Double) = floor((lo + 180.0) / 360.0 * n).toInt()
        fun yOf(la: Double): Int {
            val rad = la * PI / 180.0
            return floor((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n).toInt()
        }
        val dx = (xOf(b.longitudeEast) - xOf(b.longitudeWest) + 1).coerceAtLeast(1)
        val dy = (yOf(b.latitudeSouth) - yOf(b.latitudeNorth) + 1).coerceAtLeast(1)
        total += dx * dy
    }
    return total
}

private fun boundsAround(lat: Double, lng: Double, radiusKm: Double): LatLngBounds {
    val dLat = radiusKm / 111.0
    val dLng = radiusKm / (111.0 * cos(lat * PI / 180.0).coerceAtLeast(0.2))
    return LatLngBounds.from(lat + dLat, lng + dLng, lat - dLat, lng - dLng)
}

@Composable
fun OfflinePickerSheetContent(vm: SayaratiViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val cam by vm.mapController.camera.collectAsState()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var includeSatellite by remember { mutableStateOf(false) }
    var savedRegions by remember { mutableStateOf<List<SavedOfflineRegion>>(emptyList()) }

    fun reloadSaved() {
        vm.mapController.listOfflineRegions(context) { list ->
            savedRegions = list
        }
    }

    LaunchedEffect(Unit) { reloadSaved() }

    val presets = remember(cam.lat, cam.lng, includeSatellite) {
        val satMaxZ = if (includeSatellite) 14.0 else 15.0
        listOf(
            OfflinePreset("مربع 20 كم حول الشاشة الحالية", "مثالي لمنطقة الكشتة التي تنظر إليها الآن", boundsAround(cam.lat, cam.lng, 20.0), 8.0, satMaxZ),
            OfflinePreset("المنطقة الظاهرة على الشاشة الآن", "تغطية كاملة للحدود الظاهرة أمامك", null, 6.0, if (includeSatellite) 13.0 else 14.0),
            OfflinePreset("الصمان والدهناء", "فياض الصمان، الحصبيات، وعروق الدهناء", LatLngBounds.from(27.8, 48.2, 25.4, 45.6), 6.0, if (includeSatellite) 11.0 else 13.0),
            OfflinePreset("روضة خريم والتنهات والثمامة", "أشهر منتزهات البر شمال وشرق الرياض", LatLngBounds.from(26.3, 47.7, 25.0, 46.1), 7.0, if (includeSatellite) 12.0 else 14.0),
            OfflinePreset("العلا ومدائن صالح وحائل", "جبال العلا، النفود الكبير، ومواقع الكشتة الشمالية", LatLngBounds.from(27.9, 42.3, 26.2, 37.5), 6.0, if (includeSatellite) 11.0 else 12.0),
            OfflinePreset("منطقة الرياض والمحيط", "الرياض، رماح، المزاحمية، شقراء", LatLngBounds.from(25.6, 47.6, 24.1, 46.0), 6.0, if (includeSatellite) 11.0 else 13.0),
            OfflinePreset("المملكة كاملة (طرق رئيسية)", "مساحة صغيرة للنظرة العامة (زوم 4 ← 9)", LatLngBounds.from(32.3, 55.8, 16.2, 34.4), 4.0, 9.0)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("خرائط الكشتة بدون إنترنت", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(
            "حمّل منطقة كشتتك مسبقاً لتعمل بسلاسة كاملة مع 10,600+ معلم بري سعودي عند انقطاع الشبكة.",
            color = SayTextSecondary,
            fontSize = 13.sp
        )

        // Download type selector: Vector desert themes vs Satellite imagery
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { includeSatellite = false },
                shape = RoundedCornerShape(12.dp),
                color = if (!includeSatellite) SayAccent.copy(alpha = 0.25f) else SayTileBg,
                border = BorderStroke(if (!includeSatellite) 2.dp else 1.dp, if (!includeSatellite) SayAccent else Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("offline_mode_vector")
            ) {
                Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🗺️ خرائط البر المتجهية", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("حجم خفيف جداً + أسماء", color = SayMuted, fontSize = 10.sp)
                }
            }
            Surface(
                onClick = { includeSatellite = true },
                shape = RoundedCornerShape(12.dp),
                color = if (includeSatellite) SayBlue.copy(alpha = 0.28f) else SayTileBg,
                border = BorderStroke(if (includeSatellite) 2.dp else 1.dp, if (includeSatellite) SayBlue else Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("offline_mode_sat")
            ) {
                Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🛰️ صور الأقمار (ستلايت)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("وضوح عالي للرمال والشعبان", color = SayMuted, fontSize = 10.sp)
                }
            }
        }

        if (downloading) {
            Surface(shape = RoundedCornerShape(16.dp), color = SayTileBg, border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.4f))) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(statusText, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(
                        progress = { progress },
                        color = SayAccent,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    if (progress >= 1f || statusText.contains("خطأ") || statusText.contains("تجاوز")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    downloading = false
                                    reloadSaved()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SayGreen)
                            ) {
                                Text("تم — تحديث القائمة", color = Color.White)
                            }
                            OutlinedButton(onClick = onDone) {
                                Text("إغلاق", color = Color.White)
                            }
                        }
                    }
                }
            }
        } else {
            presets.forEach { p ->
                val bounds = p.bounds ?: vm.mapController.visibleBounds()
                    ?: LatLngBounds.from(25.1, 47.1, 24.3, 46.2)
                val est = estimateTiles(bounds, p.minZ.toInt(), p.maxZ.toInt())
                val estMb = if (includeSatellite) (est * 0.025) else (est * 0.008)
                Surface(
                    onClick = {
                        downloading = true
                        progress = 0f
                        val kindLabel = if (includeSatellite) "ستلايت" else "خريطة البر"
                        statusText = "جاري تجهيز التنزيل (${p.name} • $kindLabel)…"
                        val styleUri = MapStyleEngine.prepareOfflineStyleUri(includeSatellite)
                        // Also save Arabic desert wadi/sha'ib/nafud/jabal names permanently for this offline area
                        vm.prefetchDesertNamesForBounds(bounds)
                        vm.mapController.downloadOfflineRegion(
                            context = context,
                            name = p.name,
                            kind = kindLabel,
                            bounds = bounds,
                            styleUrl = styleUri,
                            minZoom = p.minZ,
                            maxZoom = p.maxZ
                        ) { pct, msg ->
                            progress = pct
                            statusText = msg
                            if (pct >= 1f) reloadSaved()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = SayTileBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(p.sub, color = SayMuted, fontSize = 12.sp)
                            Text(
                                "التقدير: ~$est قطعة (~${"%.1f".format(Locale.US, estMb.coerceAtLeast(0.5))} م.ب)",
                                color = SayAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(Icons.Filled.CloudDownload, contentDescription = "تنزيل", tint = SayAccent)
                    }
                }
            }
        }

        if (savedRegions.isNotEmpty()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Text("المناطق المحفوظة على جهازك (${savedRegions.size})", color = SayGreen, fontSize = 14.sp, fontWeight = FontWeight.Black)
            savedRegions.forEach { reg ->
                val mb = reg.sizeBytes / (1024.0 * 1024.0)
                Surface(
                    onClick = {
                        vm.pauseFollow()
                        vm.mapController.goTo(reg.centerLat, reg.centerLng, 11.5)
                        onDone()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = SayTileBg,
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(reg.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${reg.kind} • ${"%.1f".format(Locale.US, mb)} ميجابايت • ${if (reg.isComplete) "جاهزة بدون نت ✅" else "غير مكتملة"}",
                                color = SayTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = {
                            vm.mapController.deleteOfflineRegion(reg.region) { ok ->
                                if (ok) {
                                    vm.emitToast("تم حذف المنطقة المحفوظة")
                                    reloadSaved()
                                }
                            }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف المنطقة", tint = Color(0xFFF87171))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun FavoriteShortcutTile(
    emoji: String,
    title: String,
    subtitle: String,
    accentColor: Color,
    isSet: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSet) accentColor.copy(alpha = 0.14f) else SayTileBg,
        border = BorderStroke(
            width = if (isSet) 1.2.dp else 1.dp,
            color = if (isSet) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)
        ),
        modifier = modifier.heightIn(min = 60.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 18.sp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = if (isSet) accentColor else SayMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

