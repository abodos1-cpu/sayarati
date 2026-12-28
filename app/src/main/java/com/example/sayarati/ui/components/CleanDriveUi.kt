package com.example.sayarati.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.model.DrivingEnvMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.ParkingSpotRecord
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.viewmodel.NavUiState
import com.example.sayarati.ui.viewmodel.SpeedUiState
import kotlin.math.roundToInt

/**
 * Compact live link & GPS/Bluetooth status pill placed cleanly beside the top City/Desert toggle.
 * In Phone Mode, tapping jumps straight to the car with live Bluetooth + Cloud refresh.
 */
@Composable
fun LiveLinkStatusPill(
    label: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = hc.surface,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f)),
        shadowElevation = if (hc.isDark) 6.dp else 4.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("live_link_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                color = hc.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 1-Tap sleek segmented pill switching between clean City Mode and full-telemetry Desert/Kashta Mode.
 */
@Composable
fun CityDesertModePill(
    mode: DrivingEnvMode,
    onSelect: (DrivingEnvMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = hc.surface,
        border = BorderStroke(1.dp, hc.border),
        shadowElevation = if (hc.isDark) 6.dp else 4.dp,
        modifier = modifier.testTag("city_desert_mode_pill")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EnvModeChip(
                label = "المدينة",
                icon = Icons.Filled.LocationCity,
                selected = mode == DrivingEnvMode.CITY,
                activeBg = SayBlue,
                onClick = { onSelect(DrivingEnvMode.CITY) },
                tag = "env_mode_city_btn"
            )
            EnvModeChip(
                label = "البر",
                icon = Icons.Filled.Terrain,
                selected = mode == DrivingEnvMode.DESERT,
                activeBg = Color(0xFFD97706),
                onClick = { onSelect(DrivingEnvMode.DESERT) },
                tag = "env_mode_desert_btn"
            )
        }
    }
}

@Composable
private fun EnvModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    activeBg: Color,
    onClick: () -> Unit,
    tag: String
) {
    val hc = rememberHudColors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) activeBg else Color.Transparent,
        modifier = Modifier
            .heightIn(min = 42.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else hc.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (selected) Color.White else hc.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
        }
    }
}

/**
 * Compact Desert & Kashta telemetry strip shown ONLY in DESERT mode:
 * coordinates (1-tap copy), Qibla angle, sunset/maghrib hint, nearest cell tower, offline maps, and Back-Guide.
 */
@Composable
fun DesertTelemetryStrip(
    lat: Double,
    lng: Double,
    solarHint: String,
    backModeActive: Boolean,
    onCopyCoords: (String) -> Unit,
    onOpenDesertGuide: () -> Unit,
    onNearestTower: () -> Unit,
    onToggleBackMode: () -> Unit,
    onOpenOfflineMaps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val coordsText = "${"%.5f".format(java.util.Locale.US, lat)}, ${"%.5f".format(java.util.Locale.US, lng)}"
    // Bearing from current point to Kaaba (21.4225, 39.8262)
    val qiblaDeg = GeoMath.bearing(lat, lng, 21.4225, 39.8262).roundToInt()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = hc.surface,
        border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.55f)),
        shadowElevation = 5.dp,
        modifier = modifier.testTag("desert_telemetry_strip")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DesertMiniChip(
                icon = Icons.Filled.Explore,
                label = "القبلة $qiblaDeg°",
                accent = SayAccent,
                onClick = onOpenDesertGuide,
                tag = "desert_qibla_chip"
            )
            if (solarHint.isNotBlank()) {
                DesertMiniChip(
                    icon = Icons.Filled.WbTwilight,
                    label = solarHint.take(24),
                    accent = Color(0xFFF59E0B),
                    onClick = onOpenDesertGuide,
                    tag = "desert_sunset_chip"
                )
            }
            DesertMiniChip(
                icon = Icons.Filled.CellTower,
                label = "أقرب برج",
                accent = Color(0xFF8B5CF6),
                onClick = onNearestTower,
                tag = "desert_tower_chip"
            )
            DesertMiniChip(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = if (backModeActive) "الرجعة: شغّال" else "أثر الرجعة",
                accent = if (backModeActive) SayGreen else SayBlue,
                onClick = onToggleBackMode,
                tag = "desert_back_chip"
            )
            DesertMiniChip(
                icon = Icons.Filled.CloudDownload,
                label = "خرائط بدون نت",
                accent = Color(0xFF14B8A6),
                onClick = onOpenOfflineMaps,
                tag = "desert_offline_chip"
            )
            Surface(
                onClick = { onCopyCoords(coordsText) },
                shape = RoundedCornerShape(10.dp),
                color = hc.chipBg,
                modifier = Modifier.heightIn(min = 38.dp).testTag("desert_coords_chip")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text(
                        text = "\u2066$coordsText\u2069",
                        color = hc.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DesertMiniChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    val hc = rememberHudColors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = if (hc.isDark) 0.18f else 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.heightIn(min = 38.dp).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                color = hc.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

/**
 * Thumb-friendly, decluttered Bottom Drive Dock (Apple Maps / Waze inspired):
 * - Single sleek glass card at thumb reach: Search bar + Voice Advisor mic + 3 quick chips (البيت / العمل / موقفي أو كشتة)
 * - Expandable Tools drawer toggle smoothly reveals the full customizable tab bar on demand!
 */
@Composable
fun CleanBottomDriveDock(
    compact: Boolean,
    parkingSpot: ParkingSpotRecord?,
    envMode: DrivingEnvMode,
    toolsExpanded: Boolean,
    navTabs: List<SayNavItem>,
    nightRoadDimmer: Boolean = false,
    isRecordingTrail: Boolean = false,
    onToggleNightDimmer: (() -> Unit)? = null,
    onToggleRecordTrail: (() -> Unit)? = null,
    onOpenLayoutStudio: (() -> Unit)? = null,
    onSearchTap: () -> Unit,
    onVoiceAdvisorTap: () -> Unit,
    onQuickHomeTap: () -> Unit,
    onQuickWorkTap: () -> Unit,
    onParkingOrKashtaTap: () -> Unit,
    onToggleTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = hc.surface,
        border = BorderStroke(1.dp, hc.border),
        shadowElevation = if (hc.isDark) 10.dp else 7.dp,
        modifier = modifier.testTag("clean_bottom_drive_dock")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // 1. Thumb-friendly Search + Hands-free Voice Advisor + Tools Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onSearchTap,
                    shape = RoundedCornerShape(16.dp),
                    color = hc.chipBg,
                    border = BorderStroke(1.dp, hc.border.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bottom_dock_search_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "بحث عن وجهة",
                            tint = SayBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (envMode == DrivingEnvMode.DESERT) "ابحث عن روضة، فيضة، محطة…" else "إلى أين؟ ابحث عن وجهة…",
                            color = hc.textSecondary,
                            fontSize = if (compact) 13.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = onVoiceAdvisorTap,
                    shape = CircleShape,
                    color = SayAccent.copy(alpha = if (hc.isDark) 0.22f else 0.16f),
                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("bottom_dock_voice_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Mic,
                            contentDescription = "تحدث مع مستشار سيارتي",
                            tint = SayAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Surface(
                    onClick = onToggleTools,
                    shape = RoundedCornerShape(14.dp),
                    color = if (toolsExpanded) SayBlue else hc.chipBg,
                    border = BorderStroke(1.dp, if (toolsExpanded) Color(0xFF93C5FD) else hc.border),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("bottom_dock_tools_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            if (toolsExpanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.Apps,
                            contentDescription = if (toolsExpanded) "إخفاء الأدوات" else "عرض كل الأدوات",
                            tint = if (toolsExpanded) Color.White else hc.iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                        if (!compact) {
                            Text(
                                text = "الأدوات",
                                color = if (toolsExpanded) Color.White else hc.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 2. Quick 1-Tap Destination & Parking Chips (Home / Work / Parking or Kashta)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockQuickChip(
                    icon = Icons.Filled.Home,
                    label = "البيت",
                    tint = SayGreen,
                    onClick = onQuickHomeTap,
                    modifier = Modifier.weight(1f),
                    tag = "dock_quick_home"
                )
                DockQuickChip(
                    icon = Icons.Filled.Work,
                    label = "العمل",
                    tint = SayBlue,
                    onClick = onQuickWorkTap,
                    modifier = Modifier.weight(1f),
                    tag = "dock_quick_work"
                )
                DockQuickChip(
                    icon = if (parkingSpot != null) Icons.Filled.LocalParking else if (envMode == DrivingEnvMode.DESERT) Icons.Filled.Terrain else Icons.Filled.LocalParking,
                    label = when {
                        parkingSpot != null && parkingSpot.pillarCode.isNotBlank() -> "موقفي ${parkingSpot.pillarCode.take(6)}"
                        parkingSpot != null -> "موقفي 🅿️"
                        envMode == DrivingEnvMode.DESERT -> "كشتاتي"
                        else -> "احفظ موقفي"
                    },
                    tint = if (parkingSpot != null) Color(0xFF38BDF8) else SayAccent,
                    highlighted = parkingSpot != null,
                    onClick = onParkingOrKashtaTap,
                    modifier = Modifier.weight(1.25f),
                    tag = "dock_quick_parking"
                )
            }

            // 3. Smoothly expandable full tab bar + quick driving mode toggles (zero idle edge clutter!)
            AnimatedVisibility(
                visible = toolsExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (onToggleNightDimmer != null || onToggleRecordTrail != null || onOpenLayoutStudio != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (onOpenLayoutStudio != null) {
                                DockQuickChip(
                                    icon = Icons.Filled.Style,
                                    label = "الواجهات",
                                    tint = SayAccent,
                                    highlighted = true,
                                    onClick = onOpenLayoutStudio,
                                    modifier = Modifier.weight(1f),
                                    tag = "dock_layout_studio_btn"
                                )
                            }
                            if (onToggleNightDimmer != null) {
                                DockQuickChip(
                                    icon = Icons.Filled.DarkMode,
                                    label = if (nightRoadDimmer) "إلغاء التعتيم" else "تعتيم ليلي",
                                    tint = Color(0xFFFBBF24),
                                    highlighted = nightRoadDimmer,
                                    onClick = onToggleNightDimmer,
                                    modifier = Modifier.weight(1f),
                                    tag = "night_dimmer_mode_btn"
                                )
                            }
                            if (onToggleRecordTrail != null) {
                                DockQuickChip(
                                    icon = if (isRecordingTrail) Icons.Filled.StopCircle else Icons.Filled.FiberManualRecord,
                                    label = if (isRecordingTrail) "إيقاف" else "تسجيل مسار",
                                    tint = SayRed,
                                    highlighted = isRecordingTrail,
                                    onClick = onToggleRecordTrail,
                                    modifier = Modifier.weight(1f),
                                    tag = "side_record_trail_btn"
                                )
                            }
                        }
                    }
                    SayNavBar(
                        items = navTabs,
                        compact = compact,
                        includeNavPadding = false
                    )
                }
            }
        }
    }
}

@Composable
private fun DockQuickChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    val hc = rememberHudColors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) tint.copy(alpha = 0.2f) else hc.chipBg,
        border = BorderStroke(
            width = if (highlighted) 1.2.dp else 0.8.dp,
            color = if (highlighted) tint.copy(alpha = 0.65f) else hc.border.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .heightIn(min = 42.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = hc.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dedicated Oversized Car Head-Unit Cockpit Mode (Landscape-optimized & touch-safe):
 * Giant high-contrast typography + 60dp+ driver-safe buttons + hands-free Voice Advisor
 * so the driver never squints or types on a car screen.
 */
@Composable
fun CarLandscapeCockpitOverlay(
    speed: SpeedUiState,
    nav: NavUiState,
    envMode: DrivingEnvMode,
    advisorLoading: Boolean,
    advisorListening: Boolean,
    onVoiceAdvisorTap: () -> Unit,
    onQuickHazardTap: () -> Unit,
    onHomeTap: () -> Unit,
    onParkingTap: () -> Unit,
    onToggleEnvMode: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onExitCockpit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val over = speed.over
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xF008101C),
        border = BorderStroke(1.2.dp, Color(0xFF334155)),
        shadowElevation = 14.dp,
        modifier = modifier.testTag("car_landscape_cockpit")
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header + Dedicated Car-Screen Zoom (+ / -) + Exit
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = SayAccent, modifier = Modifier.size(22.dp))
                    Text("شاشة القيادة", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onZoomIn,
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        border = BorderStroke(1.dp, Color(0xFF475569)),
                        modifier = Modifier.size(48.dp).testTag("car_cockpit_zoom_in_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, contentDescription = "تكبير الخريطة", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                    Surface(
                        onClick = onZoomOut,
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        border = BorderStroke(1.dp, Color(0xFF475569)),
                        modifier = Modifier.size(48.dp).testTag("car_cockpit_zoom_out_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Remove, contentDescription = "تصغير الخريطة", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }
                    IconButton(
                        onClick = onExitCockpit,
                        modifier = Modifier.testTag("car_cockpit_exit_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق وضع شاشة السيارة", tint = Color(0xFFCBD5E1))
                    }
                }
            }

            // Giant Speed + Speed Limit + Saher Readout
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (over) Color(0xFF991B1B) else Color(0xFF0F1D30),
                border = BorderStroke(1.5.dp, if (over) Color(0xFFFCA5A5) else Color(0xFF1E3A5F)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${speed.speed}",
                            color = Color.White,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                speed.camDist != null -> "📷 ساهر بعد ${speed.camDist.roundToInt()} م"
                                speed.inAvgSpeedZone && speed.avgZoneSpeed != null -> "⏱️ متوسط ${speed.avgZoneSpeed} كم/س"
                                else -> "كم / ساعة"
                            },
                            color = if (speed.camDist != null || over) Color(0xFFFECACA) else SayTextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(6.dp, SayRed),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${speed.limit ?: speed.fallback}",
                                color = Color.Black,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            // Giant Next Maneuver (when navigating)
            if (nav.active && nav.next != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF064E3B),
                    border = BorderStroke(1.2.dp, SayGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = GeoMath.fmtDist(nav.toNext),
                            color = Color(0xFF6EE7B7),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = nav.next.text.ifBlank { "واصل السير للأمام" },
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Mega Hands-Free Voice Advisor Button (Zero Typing!)
            Surface(
                onClick = onVoiceAdvisorTap,
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                border = BorderStroke(1.8.dp, if (advisorListening) SayRed else SayAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp)
                    .testTag("car_cockpit_voice_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                if (advisorListening) listOf(Color(0xFFDC2626), Color(0xFF991B1B))
                                else listOf(Color(0xFF1E3A8A), Color(0xFF0F2942))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (advisorLoading) {
                            CircularProgressIndicator(color = SayAccent, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                        } else {
                            Icon(
                                imageVector = if (advisorListening) Icons.Filled.Mic else Icons.Filled.AutoAwesome,
                                contentDescription = "أوامر صوتية للمستشار",
                                tint = if (advisorListening) Color.White else SayAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = when {
                                advisorListening -> "جاري الاستماع لك…"
                                advisorLoading -> "المستشار يجهّز الرد…"
                                else -> "تحدث مع المستشار 🎤"
                            },
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // 4 Oversized Driver-Safe Action Tiles (2x2 Grid)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CockpitMegaBtn(
                        icon = Icons.Filled.Warning,
                        label = "بلاغ طريق",
                        bg = Color(0xFF78350F),
                        accent = Color(0xFFFBBF24),
                        onClick = onQuickHazardTap,
                        modifier = Modifier.weight(1f),
                        tag = "car_cockpit_hazard_btn"
                    )
                    CockpitMegaBtn(
                        icon = if (envMode == DrivingEnvMode.CITY) Icons.Filled.Terrain else Icons.Filled.LocationCity,
                        label = if (envMode == DrivingEnvMode.CITY) "وضع البر" else "وضع المدينة",
                        bg = Color(0xFF1E293B),
                        accent = if (envMode == DrivingEnvMode.CITY) SayAccent else SayBlue,
                        onClick = onToggleEnvMode,
                        modifier = Modifier.weight(1f),
                        tag = "car_cockpit_env_btn"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CockpitMegaBtn(
                        icon = Icons.Filled.Home,
                        label = "ودّني للبيت",
                        bg = Color(0xFF064E3B),
                        accent = SayGreen,
                        onClick = onHomeTap,
                        modifier = Modifier.weight(1f),
                        tag = "car_cockpit_home_btn"
                    )
                    CockpitMegaBtn(
                        icon = Icons.Filled.LocalParking,
                        label = "موقف سيارتي",
                        bg = Color(0xFF172554),
                        accent = Color(0xFF60A5FA),
                        onClick = onParkingTap,
                        modifier = Modifier.weight(1f),
                        tag = "car_cockpit_parking_btn"
                    )
                }
            }
        }
    }
}

@Composable
private fun CockpitMegaBtn(
    icon: ImageVector,
    label: String,
    bg: Color,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = modifier
            .heightIn(min = 58.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
