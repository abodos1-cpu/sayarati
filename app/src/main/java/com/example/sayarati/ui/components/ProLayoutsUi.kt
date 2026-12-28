package com.example.sayarati.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.model.DrivingEnvMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.viewmodel.NavUiState
import com.example.sayarati.ui.viewmodel.SpeedUiState

data class ProLayoutState(
    val isLandscapeCar: Boolean,
    val isPhone: Boolean,
    val is3dMode: Boolean,
    val envMode: DrivingEnvMode,
    val speed: SpeedUiState,
    val nav: NavUiState,
    val linkLabel: String,
    val linkDotColor: Color,
    val gpsConnected: Boolean,
    val btConnected: Boolean,
    val followCarActive: Boolean,
    val nightRoadDimmer: Boolean = false,
    val isRecordingTrail: Boolean,
    val advisorLoading: Boolean,
    val advisorListening: Boolean,
    val previewBannerOffsetTop: Dp = 0.dp,
    val isVirtualPreviewSimulated: Boolean = false,
    val hudIdleHidden: Boolean = false
)

data class ProLayoutCallbacks(
    val onZoomIn: () -> Unit,
    val onZoomOut: () -> Unit,
    val onToggle3d: () -> Unit,
    val onLocateMe: () -> Unit,
    val onFindCar: () -> Unit,
    val onOpenSearch: () -> Unit,
    val onVoiceAdvisor: () -> Unit,
    val onOpenFullAdvisor: () -> Unit,
    val onToggleEnvMode: (DrivingEnvMode) -> Unit,
    val onToggleNightDimmer: () -> Unit,
    val onOpenDashcamSetup: () -> Unit,
    val onQuickHome: () -> Unit,
    val onQuickWork: () -> Unit,
    val onQuickKashta: () -> Unit,
    val onOpenLayers: () -> Unit,
    val onToggleRecordTrail: () -> Unit,
    val onOpenMoreTools: () -> Unit,
    val onOpenLayoutStudio: () -> Unit
)

/**
 * STYLE 1 — Apple CarPlay Luxury Automotive Layout:
 * - Fixed Midnight Obsidian Glass Dock on the right (landscape) or bottom (portrait) with 5 large
 *   focusable tiles engineered for non-touch rotary/D-pad car screens (Haval H9).
 * - Dedicated large '+' / '−' / '3D' zoom capsule on the opposite edge.
 * - Single translucent top status pill (Car Link + Speed + Saudi red-ring speed limit).
 * - ~82% completely uncluttered live map!
 */
@Composable
fun CarPlayProLayoutOverlay(
    state: ProLayoutState,
    cb: ProLayoutCallbacks,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val obsidianBg = Color(0xAD080E1A)
    val obsidianBorder = Color(0x99384D6E)

    AnimatedVisibility(
        visible = !state.hudIdleHidden,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(420)),
        modifier = modifier.fillMaxSize()
    ) {
    Box(modifier = Modifier.fillMaxSize().testTag("pro_layout_carplay")) {
        // 1. Top-Center Sleek Translucent Status & Speed Pill
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, hc.border),
            shadowElevation = 3.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp + state.previewBannerOffsetTop, start = 12.dp, end = 12.dp)
                .testTag("carplay_top_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Car Link Dot + Label (tap -> Find Car / Locate)
                Surface(
                    onClick = if (state.isPhone) cb.onFindCar else cb.onLocateMe,
                    shape = RoundedCornerShape(999.dp),
                    color = state.linkDotColor.copy(alpha = 0.16f),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(state.linkDotColor)
                        )
                        Text(
                            text = state.linkLabel,
                            color = hc.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }

                // Live Speed + Saudi Speed Limit Ring
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${state.speed.speed} كم/س",
                        color = if (state.speed.over) SayRed else hc.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black
                    )
                    state.speed.limit?.let { lim ->
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(2.5.dp, Color(0xFFDC2626)),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = lim.toString(),
                                    color = Color(0xFF0F172A),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                // Quick Layout Switcher / More icon
                Surface(
                    onClick = cb.onOpenMoreTools,
                    shape = CircleShape,
                    color = hc.chipBg,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("carplay_more_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Apps,
                            contentDescription = "الأدوات والمزيد",
                            tint = hc.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. Far-Left Large Zoom Capsule (+ / − / 3D) — ideal for non-touch car screen!
        ProZoomCapsule(
            is3d = state.is3dMode,
            onZoomIn = cb.onZoomIn,
            onZoomOut = cb.onZoomOut,
            onToggle3d = cb.onToggle3d,
            zoomInTag = "carplay_zoom_in_btn",
            zoomOutTag = "carplay_zoom_out_btn",
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = if (state.isLandscapeCar) 108.dp else 12.dp)
        )

        // 3. Bottom-Center Floating Search / Next-Turn Pill (stays clear of bottom dock in portrait)
        Surface(
            onClick = cb.onOpenSearch,
            shape = RoundedCornerShape(999.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, hc.border),
            shadowElevation = 3.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = if (state.isLandscapeCar) 14.dp else 94.dp,
                    start = if (state.isLandscapeCar) 114.dp else 16.dp,
                    end = 16.dp
                )
                .widthIn(min = 210.dp, max = 380.dp)
                .heightIn(min = 48.dp)
                .testTag("carplay_search_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (state.nav.active) Icons.Filled.Map else Icons.Filled.Search,
                    contentDescription = "بحث",
                    tint = SayBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (state.nav.active && state.nav.next != null) {
                        "${state.nav.next.text} • بعد ${GeoMath.fmtDist(state.nav.toNext)}"
                    } else if (state.isVirtualPreviewSimulated) {
                        "انعطف يميناً بعد 350م • طريق الملك فهد"
                    } else {
                        "ابحث عن وجهة، مطعم، روضة أو كشتة…"
                    },
                    color = hc.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }

        // 4. Translucent Midnight Obsidian CarPlay Dock (Anchored at Start/Right in RTL Car Landscape so physical-left OEM launcher never covers it!)
        if (state.isLandscapeCar) {
            Surface(
                shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                color = obsidianBg,
                border = BorderStroke(1.2.dp, obsidianBorder),
                shadowElevation = 5.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(96.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = state.previewBannerOffsetTop)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CarPlayDockTile(
                        icon = Icons.Filled.MyLocation,
                        label = "موقعي",
                        accent = SayBlue,
                        selected = !state.followCarActive,
                        onClick = cb.onLocateMe,
                        tag = "carplay_locate_btn"
                    )
                    CarPlayDockTile(
                        icon = Icons.Filled.AutoAwesome,
                        label = "المستشار",
                        accent = Color(0xFFF97316),
                        selected = state.advisorListening || state.advisorLoading,
                        isGlowingOrb = true,
                        onClick = cb.onVoiceAdvisor,
                        tag = "carplay_ai_btn"
                    )
                    CarPlayDockTile(
                        icon = Icons.Filled.DirectionsCar,
                        label = "سيارتي",
                        accent = Color(0xFF38BDF8),
                        selected = state.followCarActive,
                        onClick = cb.onFindCar,
                        tag = "carplay_find_car_btn"
                    )
                    CarPlayDockTile(
                        icon = Icons.Filled.Videocam,
                        label = "الداش كام",
                        accent = SayGreen,
                        selected = false,
                        onClick = cb.onOpenDashcamSetup,
                        tag = "carplay_camera_btn"
                    )
                    CarPlayDockTile(
                        icon = if (state.envMode == DrivingEnvMode.DESERT) Icons.Filled.Terrain else Icons.Filled.LocationCity,
                        label = if (state.envMode == DrivingEnvMode.DESERT) "البر" else "المدينة",
                        accent = Color(0xFFF59E0B),
                        selected = state.envMode == DrivingEnvMode.DESERT,
                        onClick = {
                            val next = if (state.envMode == DrivingEnvMode.CITY) DrivingEnvMode.DESERT else DrivingEnvMode.CITY
                            cb.onToggleEnvMode(next)
                        },
                        tag = "carplay_env_btn"
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = obsidianBg,
                border = BorderStroke(1.2.dp, obsidianBorder),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CarPlayDockTile(
                        icon = Icons.Filled.MyLocation,
                        label = "موقعي",
                        accent = SayBlue,
                        selected = !state.followCarActive,
                        onClick = cb.onLocateMe,
                        tag = "carplay_locate_btn"
                    )
                    CarPlayDockTile(
                        icon = Icons.Filled.AutoAwesome,
                        label = "المستشار",
                        accent = Color(0xFFF97316),
                        selected = state.advisorListening || state.advisorLoading,
                        isGlowingOrb = true,
                        onClick = cb.onVoiceAdvisor,
                        tag = "carplay_ai_btn"
                    )
                    CarPlayDockTile(
                        icon = Icons.Filled.DirectionsCar,
                        label = "سيارتي",
                        accent = Color(0xFF38BDF8),
                        selected = state.followCarActive,
                        onClick = cb.onFindCar,
                        tag = "carplay_find_car_btn"
                    )
                    CarPlayDockTile(
                        icon = Icons.Filled.Videocam,
                        label = "الداش كام",
                        accent = SayGreen,
                        selected = false,
                        onClick = cb.onOpenDashcamSetup,
                        tag = "carplay_camera_btn"
                    )
                    CarPlayDockTile(
                        icon = if (state.envMode == DrivingEnvMode.DESERT) Icons.Filled.Terrain else Icons.Filled.LocationCity,
                        label = if (state.envMode == DrivingEnvMode.DESERT) "البر" else "المدينة",
                        accent = Color(0xFFF59E0B),
                        selected = state.envMode == DrivingEnvMode.DESERT,
                        onClick = {
                            val next = if (state.envMode == DrivingEnvMode.CITY) DrivingEnvMode.DESERT else DrivingEnvMode.CITY
                            cb.onToggleEnvMode(next)
                        },
                        tag = "carplay_env_btn"
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun CarPlayDockTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    selected: Boolean,
    isGlowingOrb: Boolean = false,
    onClick: () -> Unit,
    tag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = when {
            focused -> accent.copy(alpha = 0.34f)
            selected -> accent.copy(alpha = 0.22f)
            else -> Color(0xFF131D30)
        },
        border = BorderStroke(
            width = if (focused) 2.6.dp else if (selected) 1.5.dp else 1.dp,
            color = when {
                focused -> Color.White
                selected -> accent
                else -> Color(0xFF283955)
            }
        ),
        modifier = Modifier
            .size(width = 68.dp, height = 64.dp)
            .onFocusChanged { focused = it.isFocused }
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isGlowingOrb) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFFFDE047), Color(0xFFF97316), Color(0xFFC2410C))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            } else {
                Icon(icon, contentDescription = label, tint = if (selected || focused) Color.White else accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * STYLE 2 — Luxury Split-Screen Tesla / Mercedes MBUX Layout:
 * - Left 34% (landscape) / Bottom 43% (portrait): Dark Carbon-Glass Driving Telemetry Card
 *   with large Speedometer, Saudi speed limit sign, Glowing Cyan Next-Turn card, Haval SUV
 *   GPS+Bluetooth status strip, and big Voice AI & 70mai AR Camera tactile buttons.
 * - Map Side: Top City/Desert pill + single slim frosted-glass control rail (+, −, Locate, Find Car).
 */
@Composable
fun MbuxSplitProLayoutOverlay(
    state: ProLayoutState,
    cb: ProLayoutCallbacks,
    modifier: Modifier = Modifier
) {
    val speedVal = if (state.isVirtualPreviewSimulated && state.speed.speed == 0) 92 else state.speed.speed
    val limitVal = state.speed.limit ?: if (state.isVirtualPreviewSimulated) 120 else null
    val gear = if (speedVal >= 2) "D" else "P"

    AnimatedVisibility(
        visible = !state.hudIdleHidden,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(420)),
        modifier = modifier.fillMaxSize()
    ) {
    Box(modifier = Modifier.fillMaxSize().testTag("pro_layout_mbux")) {
        // 1. Top City/Desert Switcher + More Tools — centered clear of any physical-left Android car launcher dock!
        Row(
            modifier = Modifier
                .align(if (state.isLandscapeCar) Alignment.TopCenter else Alignment.TopEnd)
                .statusBarsPadding()
                .padding(
                    top = 8.dp + state.previewBannerOffsetTop,
                    start = if (state.isLandscapeCar) 280.dp else 12.dp,
                    end = if (state.isLandscapeCar) 20.dp else 12.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CityDesertModePill(
                mode = state.envMode,
                onSelect = cb.onToggleEnvMode
            )
            Surface(
                onClick = cb.onOpenMoreTools,
                shape = CircleShape,
                color = Color(0xAD0B1220),
                border = BorderStroke(1.dp, Color(0x99334155)),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mbux_more_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Apps, contentDescription = "المزيد", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        // 2. Slim Translucent Control Rail (+, −, Locate, Find Car)
        // In Car Landscape, docked cleanly beside the right cockpit panel so a physical-left Android launcher bar NEVER covers it!
        val controlRailContent: @Composable () -> Unit = {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xAD0B1220),
                border = BorderStroke(1.dp, Color(0x99334155)),
                shadowElevation = 3.dp
            ) {
                Column(
                    modifier = Modifier.padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ProFocusRailBtn(Icons.Filled.Add, "تكبير", false, cb.onZoomIn, "mbux_zoom_in_btn")
                    ProFocusRailBtn(Icons.Filled.Remove, "تصغير", false, cb.onZoomOut, "mbux_zoom_out_btn")
                    HorizontalDivider(modifier = Modifier.width(28.dp), color = Color(0x88334155))
                    ProFocusRailBtn(Icons.Filled.MyLocation, "موقعي", !state.followCarActive, cb.onLocateMe, "mbux_locate_btn")
                    ProFocusRailBtn(Icons.Filled.DirectionsCar, "وين سيارتي", state.followCarActive, cb.onFindCar, "mbux_find_car_btn")
                }
            }
        }

        if (!state.isLandscapeCar) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 72.dp + state.previewBannerOffsetTop, end = 12.dp)
            ) {
                controlRailContent()
            }
        }

        // 3. Translucent Carbon-Glass Telemetry Cockpit Panel (Right side in RTL Car Landscape, Bottom on Phone Portrait)
        val panelMod = if (state.isLandscapeCar) {
            Modifier
                .fillMaxHeight()
                .widthIn(min = 264.dp, max = 324.dp)
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        }

        val telemetryPanel: @Composable (Modifier) -> Unit = { mod ->
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xB3080E18),
            border = BorderStroke(1.2.dp, Color(0x99283A56)),
            shadowElevation = 5.dp,
            modifier = mod.testTag("mbux_telemetry_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: Speedometer + Saudi Speed Limit Ring + Search
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF101929),
                    border = BorderStroke(1.dp, Color(0xFF1E2D45)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = speedVal.toString(),
                                color = if (state.speed.over) SayRed else Color.White,
                                fontSize = if (state.isLandscapeCar) 42.sp else 34.sp,
                                lineHeight = if (state.isLandscapeCar) 42.sp else 34.sp,
                                fontWeight = FontWeight.Black
                            )
                            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                Text("كم/س", color = Color(0xFF94A3B8), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = gear,
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            limitVal?.let { lim ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White,
                                    border = BorderStroke(3.dp, Color(0xFFDC2626)),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(lim.toString(), color = Color(0xFF0F172A), fontSize = 13.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                            Surface(
                                onClick = cb.onOpenSearch,
                                shape = CircleShape,
                                color = Color(0xFF1A283F),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("mbux_search_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Search, contentDescription = "بحث", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                // Row 2: Glowing Cyan Next-Turn Navigation Card
                Surface(
                    onClick = cb.onOpenSearch,
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0B2233),
                    border = BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF38BDF8).copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    state.nav.active && state.nav.next != null -> state.nav.next.icon.ifBlank { "⬆" }
                                    state.isVirtualPreviewSimulated -> "↱"
                                    else -> "🧭"
                                },
                                color = Color(0xFF38BDF8),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    state.nav.active && state.nav.next != null -> state.nav.next.text
                                    state.isVirtualPreviewSimulated -> "انعطف يميناً • طريق الملك فهد"
                                    else -> "اختر وجهتك لبدء الملاحة الذكية"
                                },
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    state.nav.active && state.nav.next != null -> "بعد ${GeoMath.fmtDist(state.nav.toNext)}"
                                    state.isVirtualPreviewSimulated -> "بعد 350م • الوصول 4:30 م (معاينة)"
                                    else -> "اضغط هنا للبحث أو التوجيه الصوتي"
                                },
                                color = Color(0xFF7DD3FC),
                                fontSize = 10.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Row 3: Live Car GPS + Bluetooth Connection Strip (1-tap Find My Car)
                Surface(
                    onClick = cb.onFindCar,
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF101929),
                    border = BorderStroke(1.dp, state.linkDotColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                Icons.Filled.GpsFixed,
                                contentDescription = "GPS",
                                tint = if (state.gpsConnected || state.isVirtualPreviewSimulated) SayGreen else SayAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.gpsConnected || state.isVirtualPreviewSimulated) "GPS قوي" else "بحث GPS",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = state.linkLabel,
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                Icons.Filled.Bluetooth,
                                contentDescription = "البلوتوث",
                                tint = if (state.btConnected || state.isVirtualPreviewSimulated) Color(0xFF38BDF8) else Color(0xFF64748B),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.btConnected || state.isVirtualPreviewSimulated) "متصل" else "جاهز",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Row 4: Big Tactile Action Pills (Voice AI + 70mai AR Camera)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = cb.onVoiceAdvisor,
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF2B1B0E),
                        border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mbux_voice_ai_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = "المستشار الصوتي", tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("المستشار الصوتي", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                    }
                    Surface(
                        onClick = cb.onToggleNightDimmer,
                        shape = RoundedCornerShape(14.dp),
                        color = if (state.nightRoadDimmer) Color(0xFF1E3A5F) else Color(0xFF102033),
                        border = BorderStroke(1.4.dp, if (state.nightRoadDimmer) Color(0xFFFBBF24) else Color(0xFF38BDF8)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mbux_night_dimmer_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.DarkMode, contentDescription = "تعتيم ليلي", tint = if (state.nightRoadDimmer) Color(0xFFFBBF24) else Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (state.nightRoadDimmer) "التعتيم مفعل" else "تعتيم ليلي", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                    }
                }
            }
        }
        }

        if (state.isLandscapeCar) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 10.dp, top = 10.dp + state.previewBannerOffsetTop, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                telemetryPanel(panelMod)
                controlRailContent()
            }
        } else {
            telemetryPanel(panelMod)
        }
    }
    }
}

/**
 * STYLE 3 — Ultra-Minimalist Clean Map Layout (85%+ Open Map):
 * - Single unified top bar combining Search + Orange Mic AI Voice + City/Desert switcher + Green Car Dot.
 * - Single slim vertical side capsule holding '+', '−', Locate, and Find My Car.
 * - Single floating bottom frosted capsule with ONLY 4 spacious buttons (Home, Work, Kashta, Tools).
 */
@Composable
fun MinimalCleanProLayoutOverlay(
    state: ProLayoutState,
    cb: ProLayoutCallbacks,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    var toolsOpen by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = !state.hudIdleHidden,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(420)),
        modifier = modifier.fillMaxSize()
    ) {
    Box(modifier = Modifier.fillMaxSize().testTag("pro_layout_minimal")) {
        // 1. Single Unified Top Floating Search + Voice + City/Desert + Car Link Bar
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, hc.border),
            shadowElevation = 7.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp + state.previewBannerOffsetTop, start = 12.dp, end = 12.dp)
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .testTag("minimal_top_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Orange Voice AI Orb
                Surface(
                    onClick = cb.onVoiceAdvisor,
                    shape = CircleShape,
                    color = Color(0xFFF97316),
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("minimal_voice_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Mic, contentDescription = "المستشار الصوتي", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }

                // Clean Search Trigger
                Surface(
                    onClick = cb.onOpenSearch,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .testTag("minimal_search_btn")
                ) {
                    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = if (state.nav.active && state.nav.next != null) state.nav.next.text else "ابحث عن وجهة أو كشتة…",
                            color = hc.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Compact City / Desert Toggle Chip
                Surface(
                    onClick = {
                        val next = if (state.envMode == DrivingEnvMode.CITY) DrivingEnvMode.DESERT else DrivingEnvMode.CITY
                        cb.onToggleEnvMode(next)
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = if (state.envMode == DrivingEnvMode.DESERT) Color(0xFFD97706) else hc.chipBg,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("minimal_env_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (state.envMode == DrivingEnvMode.DESERT) Icons.Filled.Terrain else Icons.Filled.LocationCity,
                            contentDescription = "المدينة أو البر",
                            tint = if (state.envMode == DrivingEnvMode.DESERT) Color.White else hc.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (state.envMode == DrivingEnvMode.DESERT) "البر" else "المدينة",
                            color = if (state.envMode == DrivingEnvMode.DESERT) Color.White else hc.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                // Live Green Car-Connected Status Pill (tap -> Find My Car)
                Surface(
                    onClick = cb.onFindCar,
                    shape = CircleShape,
                    color = state.linkDotColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, state.linkDotColor.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("minimal_car_dot_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(state.linkDotColor)
                        )
                    }
                }
            }
        }

        // 2. Single Slim Frosted Side Rail (+, −, Locate, Find Car)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, hc.border),
            shadowElevation = 7.dp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProFocusRailBtn(Icons.Filled.Add, "تكبير", false, cb.onZoomIn, "minimal_zoom_in_btn", lightAware = true)
                ProFocusRailBtn(Icons.Filled.Remove, "تصغير", false, cb.onZoomOut, "minimal_zoom_out_btn", lightAware = true)
                HorizontalDivider(modifier = Modifier.width(28.dp), color = hc.border)
                ProFocusRailBtn(Icons.Filled.MyLocation, "موقعي", !state.followCarActive, cb.onLocateMe, "minimal_locate_btn", lightAware = true)
                ProFocusRailBtn(Icons.Filled.DirectionsCar, "وين سيارتي", state.followCarActive, cb.onFindCar, "minimal_find_car_btn", lightAware = true)
            }
        }

        // 3. Single Floating Bottom Capsule Dock (4 clean actions + expandable extra tools row)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .widthIn(max = 520.dp)
        ) {
            AnimatedVisibility(
                visible = toolsOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = hc.surface,
                    border = BorderStroke(1.dp, hc.border),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MinimalToolChip(Icons.Filled.DarkMode, if (state.nightRoadDimmer) "إلغاء التعتيم" else "تعتيم ليلي", Color(0xFFFBBF24), cb.onToggleNightDimmer)
                        MinimalToolChip(Icons.Filled.Videocam, "الداش كام", SayBlue, cb.onOpenDashcamSetup)
                        MinimalToolChip(Icons.Filled.Style, "الواجهات", SayAccent, cb.onOpenLayoutStudio)
                        MinimalToolChip(Icons.Filled.Layers, "الطبقات", Color(0xFF10B981), cb.onOpenLayers)
                        MinimalToolChip(
                            Icons.Filled.FiberManualRecord,
                            if (state.isRecordingTrail) "إيقاف التسجيل" else "تسجيل مسار",
                            SayRed,
                            cb.onToggleRecordTrail
                        )
                        MinimalToolChip(Icons.Filled.Apps, "كل الأدوات", hc.textPrimary, cb.onOpenMoreTools)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = hc.surface,
                border = BorderStroke(1.dp, hc.border),
                shadowElevation = 9.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("minimal_bottom_dock")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MinimalDockItem(Icons.Filled.Home, "البيت", Color(0xFF10B981), cb.onQuickHome, "minimal_home_btn")
                    MinimalDockItem(Icons.Filled.Work, "العمل", SayBlue, cb.onQuickWork, "minimal_work_btn")
                    MinimalDockItem(Icons.Filled.Terrain, "كشتاتي", Color(0xFFD97706), cb.onQuickKashta, "minimal_kashta_btn")
                    MinimalDockItem(Icons.Filled.Apps, "الأدوات", hc.textPrimary, { toolsOpen = !toolsOpen }, "minimal_tools_btn")
                }
            }
        }
    }
    }
}

@Composable
private fun MinimalDockItem(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    val hc = rememberHudColors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = Modifier
            .heightIn(min = 52.dp)
            .widthIn(min = 66.dp)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(2.dp))
            Text(label, color = hc.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun MinimalToolChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    val hc = rememberHudColors()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = hc.chipBg,
        border = BorderStroke(1.dp, hc.border),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Text(label, color = hc.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProZoomCapsule(
    is3d: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggle3d: () -> Unit,
    zoomInTag: String,
    zoomOutTag: String,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = hc.surface,
        border = BorderStroke(1.2.dp, hc.border),
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProFocusRailBtn(Icons.Filled.Add, "تكبير", false, onZoomIn, zoomInTag, lightAware = true, size = 50.dp)
            HorizontalDivider(modifier = Modifier.width(30.dp), color = hc.border)
            ProFocusRailBtn(Icons.Filled.Remove, "تصغير", false, onZoomOut, zoomOutTag, lightAware = true, size = 50.dp)
            HorizontalDivider(modifier = Modifier.width(30.dp), color = hc.border)
            var focused3d by remember { mutableStateOf(false) }
            Surface(
                onClick = onToggle3d,
                shape = CircleShape,
                color = if (is3d) SayBlue else hc.chipBg,
                border = BorderStroke(if (focused3d) 2.5.dp else 1.dp, if (focused3d) SayAccent else hc.border),
                modifier = Modifier
                    .size(50.dp)
                    .onFocusChanged { focused3d = it.isFocused }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (is3d) "3D" else "2D",
                        color = if (is3d) Color.White else hc.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    }
}

@Composable
private fun ProFocusRailBtn(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String,
    lightAware: Boolean = false,
    size: Dp = 48.dp
) {
    val hc = rememberHudColors()
    var focused by remember { mutableStateOf(false) }
    val baseBg = if (lightAware) hc.chipBg else Color(0xFF152033)
    val baseIcon = if (lightAware) hc.textPrimary else Color.White
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) SayBlue else baseBg,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 0.dp,
            color = if (focused) SayAccent else Color.Transparent
        ),
        modifier = Modifier
            .size(size)
            .onFocusChanged { focused = it.isFocused }
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) Color.White else baseIcon,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
