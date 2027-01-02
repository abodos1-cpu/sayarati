package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RoundaboutLeft
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.IdentifyHit
import com.example.sayarati.model.NavRoute
import com.example.sayarati.model.Pt
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.NavUiState
import com.example.sayarati.ui.viewmodel.SpeedUiState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Whether the main map HUD should use Night (dark) styling or Day (crisp white) styling. */
val LocalHudDark = staticCompositionLocalOf { false }

/** Whether the underlying map tiles are dark (satellite / night theme) for transparent overlay legibility. */
val LocalMapDark = staticCompositionLocalOf { false }

data class HudSurfaceColors(
    val isDark: Boolean,
    val surface: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val iconTint: Color,
    val activeBg: Color,
    val activeIconTint: Color,
    val chipBg: Color
)

@Composable
fun rememberHudColors(): HudSurfaceColors {
    val isDark = LocalHudDark.current
    val ui by AppPrefs.ui.collectAsState()
    return if (isDark) {
        HudSurfaceColors(
            isDark = true,
            surface = ui.cardColor.copy(alpha = 0.72f),
            border = Color.White.copy(alpha = 0.22f),
            divider = Color.White.copy(alpha = 0.18f),
            textPrimary = Color.White,
            textSecondary = SayTextSecondary,
            iconTint = Color.White,
            activeBg = SayBlue.copy(alpha = 0.88f),
            activeIconTint = Color.White,
            chipBg = Color.White.copy(alpha = 0.12f)
        )
    } else {
        HudSurfaceColors(
            isDark = false,
            surface = Color(0xB3FFFFFF),
            border = Color(0x99CBD5E1),
            divider = Color(0x88CBD5E1),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF334155),
            iconTint = Color(0xFF0F172A),
            activeBg = SayBlue.copy(alpha = 0.88f),
            activeIconTint = Color.White,
            chipBg = Color(0x99F1F5F9)
        )
    }
}

/**
 * Formats geographic coordinates in clean Degrees Decimal Minutes (DDM):
 * e.g. `N24°45.214 E046°44.627`
 */
fun formatCoordsDdm(lat: Double, lng: Double): String {
    val latHem = if (lat >= 0.0) "N" else "S"
    val lngHem = if (lng >= 0.0) "E" else "W"
    val absLat = abs(lat)
    val absLng = abs(lng)
    val latDeg = absLat.toInt()
    val latMin = (absLat - latDeg) * 60.0
    val lngDeg = absLng.toInt()
    val lngMin = (absLng - lngDeg) * 60.0
    return String.format(
        Locale.US,
        "%s%02d°%06.3f  %s%03d°%06.3f",
        latHem, latDeg, latMin,
        lngHem, lngDeg, lngMin
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val hc = rememberHudColors()
    Surface(
        modifier = modifier,
        color = hc.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, hc.border),
        shadowElevation = if (hc.isDark) 8.dp else 6.dp
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun StatusLine(icon: String, text: String) {
    val hc = rememberHudColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(icon, fontSize = 15.sp)
        Spacer(Modifier.width(8.dp))
        Text(text, color = hc.textSecondary, fontSize = 14.sp)
    }
}

@Composable
fun StatusChip(text: String, color: Color? = null, compact: Boolean = false) {
    val hc = rememberHudColors()
    val bg = color?.copy(alpha = if (hc.isDark) 0.25f else 0.16f) ?: hc.chipBg
    val txtColor = if (hc.isDark) Color.White else (color ?: hc.textPrimary)
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(20.dp))
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            )
    ) {
        Text(
            text,
            color = txtColor,
            fontSize = if (compact) 11.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SideBtn(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    compact: Boolean = false,
    tag: String? = null
) {
    val hc = rememberHudColors()
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(if (compact) 48.dp else 54.dp)
            .onFocusChanged { focused = it.isFocused }
            .let { if (tag != null) it.testTag(tag) else it },
        shape = CircleShape,
        color = if (active) hc.activeBg else hc.surface,
        border = BorderStroke(
            width = if (focused) 2.5.dp else 1.dp,
            color = when {
                focused -> SayAccent
                active -> hc.activeBg
                else -> hc.border
            }
        ),
        shadowElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = if (active) hc.activeIconTint else hc.iconTint,
                modifier = Modifier.size(if (compact) 22.dp else 25.dp)
            )
        }
    }
}

@Composable
fun ActionTile(
    icon: ImageVector,
    label: String,
    sub: String? = null,
    active: Boolean = false,
    activeColor: Color = SayAccent,
    modifier: Modifier = Modifier.width(152.dp),
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (active) activeColor else SayTileBg,
        modifier = modifier.heightIn(min = 96.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sub != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    sub,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

data class SayNavItem(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit
)

@Composable
fun SayNavBar(
    items: List<SayNavItem>,
    compact: Boolean = false,
    includeNavPadding: Boolean = true,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    Surface(
        modifier = modifier
            .then(if (includeNavPadding) Modifier.navigationBarsPadding() else Modifier)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("say_nav_bar"),
        shape = RoundedCornerShape(if (compact) 22.dp else 26.dp),
        color = hc.surface,
        border = BorderStroke(1.dp, hc.border),
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 4.dp else 6.dp,
                vertical = if (compact) 4.dp else 6.dp
            ),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            items.forEach { item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = item.onClick)
                        .padding(vertical = if (compact) 6.dp else 8.dp, horizontal = 2.dp)
                        .testTag("nav_tab_${item.id}")
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = hc.iconTint,
                        modifier = Modifier.size(if (compact) 22.dp else 24.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        color = hc.textPrimary,
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun shortArabicDir(deg: Float): String {
    val norm = ((deg % 360f) + 360f) % 360f
    return when {
        norm < 22.5f || norm >= 337.5f -> "شمال"
        norm < 67.5f -> "ش.شرق"
        norm < 112.5f -> "شرق"
        norm < 157.5f -> "ج.شرق"
        norm < 202.5f -> "جنوب"
        norm < 247.5f -> "ج.غرب"
        norm < 292.5f -> "غرب"
        else -> "ش.غرب"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompassButton(
    bearing: Float,
    onResetNorth: () -> Unit,
    onOpenProCompass: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val normDeg = (((bearing % 360f) + 360f) % 360f).roundToInt() % 360
    val dialSize = if (compact) 60.dp else 70.dp
    val canvasSize = if (compact) 50.dp else 60.dp

    val dialBg = if (hc.isDark) hc.surface else Color(0xC20E4D8A)
    val dialRingBorder = if (hc.isDark) SayAccent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.85f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.testTag("compass_button")
    ) {
        Surface(
            modifier = Modifier
                .size(dialSize)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = onResetNorth,
                    onLongClick = { onOpenProCompass?.invoke() }
                ),
            shape = CircleShape,
            color = dialBg,
            border = BorderStroke(if (hc.isDark) 1.5.dp else 2.dp, dialRingBorder),
            shadowElevation = 3.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                // Rotating precision degree dial + diamond needle
                Box(contentAlignment = Alignment.Center, modifier = Modifier.rotate(-bearing)) {
                    Canvas(modifier = Modifier.size(canvasSize)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = size.minDimension / 2f - 2f

                        // Subtle inner ring
                        drawCircle(
                            color = Color.White.copy(alpha = if (hc.isDark) 0.14f else 0.24f),
                            radius = outerR - 6f,
                            style = Stroke(width = 1.2f)
                        )

                        // 24 graduation ticks (every 15°)
                        for (i in 0 until 24) {
                            val angleRad = Math.toRadians((i * 15.0) - 90.0)
                            val isCardinal = i % 6 == 0
                            val isInter = i % 3 == 0 && !isCardinal
                            val tickLen = when {
                                isCardinal -> 6.0f
                                isInter -> 4.2f
                                else -> 2.6f
                            }
                            val startR = outerR - tickLen
                            val tickColor = when {
                                i == 0 -> Color(0xFFEF4444)
                                isCardinal -> if (hc.isDark) SayAccent else Color.White
                                isInter -> Color.White.copy(alpha = 0.72f)
                                else -> Color.White.copy(alpha = 0.35f)
                            }
                            val cosA = kotlin.math.cos(angleRad).toFloat()
                            val sinA = kotlin.math.sin(angleRad).toFloat()
                            drawLine(
                                color = tickColor,
                                start = Offset(cx + startR * cosA, cy + startR * sinA),
                                end = Offset(cx + outerR * cosA, cy + outerR * sinA),
                                strokeWidth = if (isCardinal) 2.0f else 1.1f
                            )
                        }

                        // Precision dual-tone diamond needle
                        val needleLen = outerR * 0.50f
                        val needleHalfW = outerR * 0.17f
                        val north = Path().apply {
                            moveTo(cx, cy - needleLen)
                            lineTo(cx - needleHalfW, cy)
                            lineTo(cx + needleHalfW, cy)
                            close()
                        }
                        val south = Path().apply {
                            moveTo(cx, cy + needleLen)
                            lineTo(cx - needleHalfW, cy)
                            lineTo(cx + needleHalfW, cy)
                            close()
                        }
                        drawPath(north, Color(0xFFEF4444))
                        drawPath(south, Color.White.copy(alpha = 0.90f))
                        drawCircle(color = Color.White, radius = 3.0f, center = Offset(cx, cy))
                        drawCircle(color = Color(0xFF0A0F16), radius = 1.3f, center = Offset(cx, cy))
                    }

                    // Rotating Arabic cardinals (ش / ج / ق / غ)
                    Text(
                        "ش",
                        color = if (hc.isDark) Color(0xFFEF4444) else Color.White,
                        fontSize = if (compact) 8.5.sp else 9.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 1.dp)
                    )
                    Text(
                        "ج",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = if (compact) 7.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 1.dp)
                    )
                    Text(
                        "ق",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = if (compact) 7.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 3.dp)
                    )
                    Text(
                        "غ",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = if (compact) 7.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 3.dp)
                    )
                }

                // Fixed lubber marker at top 12 o'clock
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(width = 9.dp, height = 5.dp)
                ) {
                    val tri = Path().apply {
                        moveTo(size.width / 2f, size.height)
                        lineTo(0f, 0f)
                        lineTo(size.width, 0f)
                        close()
                    }
                    drawPath(tri, if (hc.isDark) SayAccent else Color(0xFFEF4444))
                }
            }
        }

        Spacer(Modifier.height(3.dp))
        // Live numeric azimuth & Arabic direction pill (tapping opens full Pro Compass & Qibla)
        Surface(
            onClick = { onOpenProCompass?.invoke() ?: onResetNorth() },
            shape = RoundedCornerShape(10.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, if (hc.isDark) SayAccent.copy(alpha = 0.5f) else hc.border),
            shadowElevation = 2.dp,
            modifier = Modifier.testTag("compass_heading_pill")
        ) {
            Text(
                text = "\u2066${normDeg}°\u2069 ${shortArabicDir(bearing)}",
                color = hc.textPrimary,
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun ZoomButtons(
    is3d: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggle3d: () -> Unit,
    compact: Boolean = false
) {
    val hc = rememberHudColors()
    val btnSize = if (compact) 48.dp else 54.dp
    var zoomInFocused by remember { mutableStateOf(false) }
    var zoomOutFocused by remember { mutableStateOf(false) }
    var tiltFocused by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = hc.surface,
            border = BorderStroke(1.2.dp, hc.border),
            shadowElevation = 2.dp
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    onClick = onZoomIn,
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    color = if (zoomInFocused) SayAccent.copy(alpha = 0.22f) else Color.Transparent,
                    border = if (zoomInFocused) BorderStroke(2.2.dp, SayAccent) else null,
                    modifier = Modifier
                        .size(btnSize)
                        .onFocusChanged { zoomInFocused = it.isFocused }
                        .testTag("zoom_in_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "تكبير الخريطة",
                            tint = if (zoomInFocused) SayAccent else hc.iconTint,
                            modifier = Modifier.size(if (compact) 23.dp else 26.dp)
                        )
                    }
                }
                HorizontalDivider(
                    color = hc.divider,
                    modifier = Modifier.width(30.dp)
                )
                Surface(
                    onClick = onZoomOut,
                    shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp),
                    color = if (zoomOutFocused) SayAccent.copy(alpha = 0.22f) else Color.Transparent,
                    border = if (zoomOutFocused) BorderStroke(2.2.dp, SayAccent) else null,
                    modifier = Modifier
                        .size(btnSize)
                        .onFocusChanged { zoomOutFocused = it.isFocused }
                        .testTag("zoom_out_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Remove,
                            contentDescription = "تصغير الخريطة",
                            tint = if (zoomOutFocused) SayAccent else hc.iconTint,
                            modifier = Modifier.size(if (compact) 23.dp else 26.dp)
                        )
                    }
                }
            }
        }
        Surface(
            onClick = onToggle3d,
            shape = CircleShape,
            color = if (is3d) SayBlue else hc.surface,
            border = BorderStroke(
                width = when {
                    tiltFocused -> 2.5.dp
                    is3d -> 1.6.dp
                    else -> 1.dp
                },
                color = when {
                    tiltFocused -> SayAccent
                    is3d -> Color.White.copy(alpha = 0.85f)
                    else -> hc.border
                }
            ),
            shadowElevation = 2.dp,
            modifier = Modifier
                .size(btnSize)
                .onFocusChanged { tiltFocused = it.isFocused }
                .testTag("tilt_3d_btn")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.ViewInAr,
                    contentDescription = if (is3d) "العودة لوضع 2D" else "تفعيل وضع 3D",
                    tint = if (is3d) Color.White else hc.iconTint,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (is3d) "3D" else "2D",
                    color = if (is3d) Color.White else hc.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Unified, always-attached 6-action Core Control Cluster present across ALL app layouts
 * (Classic, CarPlay Pro, MBUX Split, Minimal Clean) and freely movable & resizable:
 *  1. '+' Zoom In
 *  2. '−' Zoom Out
 *  3. '2D / 3D' Camera Tilt Toggle
 *  4. 'تحديد موقعي' Locate Me / Follow Mode
 *  5. 'تحديد سيارتي' Find My Car
 *  6. 'التحذير' Quick Road Hazard Report (tap = open hazard picker, long-press = instant drop)
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun UnifiedCoreControlRail(
    is3d: Boolean,
    followIcon: ImageVector,
    followActive: Boolean,
    followLabel: String,
    findCarActive: Boolean,
    hazardExpanded: Boolean,
    compact: Boolean = false,
    editMode: Boolean = false,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onToggle3d: () -> Unit,
    onLocateMe: () -> Unit,
    onFindCar: () -> Unit,
    onToggleHazard: () -> Unit,
    onInstantHazardDrop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val btnSize = if (compact) 48.dp else 48.dp
    val iconSize = if (compact) 21.dp else 22.dp
    val amberAccent = Color(0xFFF59E0B)

    var zoomInFocused by remember { mutableStateOf(false) }
    var zoomOutFocused by remember { mutableStateOf(false) }
    var tiltFocused by remember { mutableStateOf(false) }
    var locateFocused by remember { mutableStateOf(false) }
    var carFocused by remember { mutableStateOf(false) }
    var hazardFocused by remember { mutableStateOf(false) }

    val railBg = if (hc.isDark) Color(0xF21E2530) else LightMinimalFloat
    val railBorder = if (hc.isDark) Color(0xFF334155) else LightMinimalDivider
    val dividerColor = if (hc.isDark) Color(0xFF334155) else LightMinimalDivider
    val idleIconTint = if (hc.isDark) Color(0xFFF8FAFC) else LightMinimalIcon
    val hazardIdleBg = if (hc.isDark) amberAccent.copy(alpha = 0.20f) else LightMinimalHazardBg

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = railBg,
        border = BorderStroke(0.7.dp, railBorder),
        shadowElevation = 4.dp,
        modifier = modifier.testTag("unified_core_control_rail")
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 1. Zoom In (+)
            Surface(
                onClick = { if (!editMode) onZoomIn() },
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = if (zoomInFocused) LightMinimalBlue.copy(alpha = 0.16f) else Color.Transparent,
                border = if (zoomInFocused) BorderStroke(1.5.dp, LightMinimalBlue) else null,
                modifier = Modifier
                    .size(btnSize)
                    .onFocusChanged { zoomInFocused = it.isFocused }
                    .testTag("zoom_in_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = "تكبير الخريطة",
                        tint = if (zoomInFocused) LightMinimalBlue else idleIconTint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            HorizontalDivider(thickness = 0.7.dp, color = dividerColor, modifier = Modifier.width(30.dp))

            // 2. Zoom Out (−)
            Surface(
                onClick = { if (!editMode) onZoomOut() },
                shape = RoundedCornerShape(0.dp),
                color = if (zoomOutFocused) LightMinimalBlue.copy(alpha = 0.16f) else Color.Transparent,
                border = if (zoomOutFocused) BorderStroke(1.5.dp, LightMinimalBlue) else null,
                modifier = Modifier
                    .size(btnSize)
                    .onFocusChanged { zoomOutFocused = it.isFocused }
                    .testTag("zoom_out_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Remove,
                        contentDescription = "تصغير الخريطة",
                        tint = if (zoomOutFocused) LightMinimalBlue else idleIconTint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            HorizontalDivider(thickness = 0.7.dp, color = dividerColor, modifier = Modifier.width(30.dp))

            // 3. 2D / 3D Mode Toggle
            Surface(
                onClick = { if (!editMode) onToggle3d() },
                shape = RoundedCornerShape(10.dp),
                color = when {
                    is3d -> LightMinimalBlue
                    tiltFocused -> LightMinimalBlue.copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
                border = if (tiltFocused) BorderStroke(1.5.dp, LightMinimalBlue) else null,
                modifier = Modifier
                    .size(btnSize)
                    .onFocusChanged { tiltFocused = it.isFocused }
                    .testTag("tilt_3d_btn")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Filled.ViewInAr,
                        contentDescription = if (is3d) "العودة لوضع 2D" else "تفعيل وضع 3D",
                        tint = if (is3d) Color.White else idleIconTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (is3d) "3D" else "2D",
                        color = if (is3d) Color.White else idleIconTint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(thickness = 0.7.dp, color = dividerColor, modifier = Modifier.width(30.dp))

            // 4. Locate Me (تحديد موقعي)
            Surface(
                onClick = { if (!editMode) onLocateMe() },
                shape = RoundedCornerShape(10.dp),
                color = when {
                    followActive -> LightMinimalBlue
                    locateFocused -> LightMinimalBlue.copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
                border = if (locateFocused) BorderStroke(1.5.dp, LightMinimalBlue) else null,
                modifier = Modifier
                    .size(btnSize)
                    .onFocusChanged { locateFocused = it.isFocused }
                    .testTag("side_follow_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        followIcon,
                        contentDescription = followLabel,
                        tint = if (followActive) Color.White else idleIconTint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            HorizontalDivider(thickness = 0.7.dp, color = dividerColor, modifier = Modifier.width(30.dp))

            // 5. Find My Car (تحديد سيارتي)
            Surface(
                onClick = { if (!editMode) onFindCar() },
                shape = RoundedCornerShape(10.dp),
                color = when {
                    findCarActive -> LightMinimalBlue
                    carFocused -> LightMinimalBlue.copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
                border = if (carFocused) BorderStroke(1.5.dp, LightMinimalBlue) else null,
                modifier = Modifier
                    .size(btnSize)
                    .onFocusChanged { carFocused = it.isFocused }
                    .testTag("side_find_car_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.DirectionsCar,
                        contentDescription = "تحديد سيارتي",
                        tint = if (findCarActive) Color.White else idleIconTint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            HorizontalDivider(thickness = 0.7.dp, color = dividerColor, modifier = Modifier.width(30.dp))

            // 6. Quick Hazard Report (التحذير) — light amber tint #FFF3E0 for instant visibility
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(btnSize)
                    .clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                    .background(
                        when {
                            hazardExpanded -> amberAccent
                            hazardFocused -> amberAccent.copy(alpha = 0.28f)
                            else -> hazardIdleBg
                        }
                    )
                    .onFocusChanged { hazardFocused = it.isFocused }
                    .combinedClickable(
                        enabled = !editMode,
                        onClick = onToggleHazard,
                        onLongClick = onInstantHazardDrop
                    )
                    .testTag("quick_hazard_btn")
            ) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = "إرسال تحذير طريق",
                    tint = if (hazardExpanded) Color(0xFF1F1300) else Color(0xFFD97706),
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

/**
 * Single detached floating button matching Light Minimal rounded-square 46dp/48dp styling
 * (and light amber #FFF3E0 tint for the hazard triangle button). Always non-deletable.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DetachedCoreControlPill(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    label: String? = null,
    active: Boolean = false,
    isHazard: Boolean = false,
    compact: Boolean = false,
    editMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val iconSize = if (compact) 21.dp else 22.dp
    val amberAccent = Color(0xFFF59E0B)

    val bgColor = when {
        isHazard && active -> amberAccent
        isHazard -> if (hc.isDark) Color(0xD93B2A0C) else LightMinimalHazardBg
        active -> LightMinimalBlue
        hc.isDark -> Color(0xF21E2530)
        else -> LightMinimalFloat
    }
    val borderColor = when {
        isHazard -> amberAccent.copy(alpha = if (hc.isDark) 0.72f else 0.55f)
        active -> LightMinimalBlue
        hc.isDark -> Color(0xFF334155)
        else -> LightMinimalDivider
    }
    val tintColor = when {
        isHazard && active -> Color(0xFF1F1300)
        isHazard -> Color(0xFFD97706)
        active -> Color.White
        hc.isDark -> Color(0xFFF8FAFC)
        else -> LightMinimalIcon
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bgColor,
            border = BorderStroke(0.7.dp, borderColor),
            shadowElevation = 4.dp,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    enabled = !editMode,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            if (label != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(icon, contentDescription = contentDescription, tint = tintColor, modifier = Modifier.size(16.dp))
                    Text(
                        text = label,
                        color = tintColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = contentDescription, tint = tintColor, modifier = Modifier.size(iconSize))
                }
            }
        }
    }
}

/**
 * 100% Transparent Top DDM Coordinates Display (e.g. `N24°45.214  E046°44.627`).
 * Automatically switches between crisp sapphire-navy with white halo on bright day maps
 * and crisp pure-white with dark shadow on night/satellite maps.
 */
@Composable
fun CoordsBadge(
    lat: Double?,
    lng: Double?,
    onCopy: (String) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (lat == null || lng == null) return
    val isDarkHud = LocalHudDark.current
    val isDarkMap = LocalMapDark.current
    val lightText = isDarkHud || isDarkMap
    val text = formatCoordsDdm(lat, lng)
    val fontSize = if (compact) 16.sp else 18.sp

    val mainColor = if (lightText) Color.White else Color(0xFF0A3977)
    val haloColor = if (lightText) Color(0xEB040810) else Color(0xFAFFFFFF)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCopy(text) }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("coords_badge")
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(contentAlignment = Alignment.Center) {
                // Crisp multi-directional halo outline for effortless readability on every map with zero box background
                Text(
                    text = text,
                    color = haloColor,
                    fontSize = fontSize,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        shadow = Shadow(
                            color = haloColor,
                            offset = Offset(0f, 0f),
                            blurRadius = if (lightText) 10f else 8f
                        )
                    )
                )
                Text(
                    text = text,
                    color = mainColor,
                    fontSize = fontSize,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(
                        shadow = Shadow(
                            color = haloColor,
                            offset = Offset(0f, 1.2f),
                            blurRadius = if (lightText) 6f else 4f
                        )
                    )
                )
            }
        }
    }
}

@Composable
fun SpeedBadge(
    state: SpeedUiState,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (state.speed < 5 && state.camDist == null && !state.inAvgSpeedZone) return
    val hc = rememberHudColors()
    val over = state.over
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .testTag("speed_badge")
        ) {
            if (state.limit != null) {
                val ringSize = if (compact) 46.dp else 52.dp
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(if (compact) 4.5.dp else 5.dp, SayRed),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(ringSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            "${state.limit}",
                            color = Color.Black,
                            fontSize = if (compact) 15.sp else 17.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }
            Surface(
                color = if (over) SayRed else hc.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(if (over) 1.5.dp else 1.dp, if (over) Color.White.copy(alpha = 0.7f) else hc.border),
                shadowElevation = if (hc.isDark) 7.dp else 5.dp
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(
                        horizontal = if (compact) 13.dp else 16.dp,
                        vertical = if (compact) 6.dp else 8.dp
                    )
                ) {
                    Text(
                        "${state.speed}",
                        color = if (over) Color.White else hc.textPrimary,
                        fontSize = if (compact) 22.sp else 26.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        if (state.camDist != null) "📷 ساهر ${state.camDist.roundToInt()} م" else "كم/س",
                        color = if (over) Color.White.copy(alpha = 0.9f) else if (state.camDist != null) SayRed else hc.textSecondary,
                        fontSize = if (compact) 10.sp else 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        if (state.inAvgSpeedZone && state.avgZoneSpeed != null) {
            val lim = state.limit ?: state.fallback
            val avgOver = state.avgZoneSpeed > lim
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (avgOver) Color(0xEB991B1B) else hc.surface,
                border = BorderStroke(1.dp, if (avgOver) Color(0xFFFCA5A5) else SayAccent.copy(alpha = 0.6f)),
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("speed_avg_zone_pill")
            ) {
                Text(
                    text = "⏱️ متوسط السرعة: ${state.avgZoneSpeed} كم/س",
                    color = if (avgOver) Color.White else hc.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun BackGuide(from: Pt, to: Pt) {
    val hc = rememberHudColors()
    val d = GeoMath.meters(from.lat, from.lng, to.lat, to.lng)
    val b = GeoMath.bearing(from.lat, from.lng, to.lat, to.lng)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Navigation,
            contentDescription = "اتجاه البداية",
            tint = SayGreen,
            modifier = Modifier
                .size(34.dp)
                .rotate(b.toFloat())
        )
        Spacer(Modifier.width(12.dp))
        Text(
            "نقطة البداية: ${GeoMath.fmtDist(d)}\nباتجاه ${GeoMath.dirName(b)} — اتبع الخط البرتقالي",
            color = hc.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun maneuverIcon(key: String): ImageVector = when (key) {
    "left" -> Icons.Filled.TurnLeft
    "right" -> Icons.Filled.TurnRight
    "slight_left" -> Icons.Filled.TurnSlightLeft
    "slight_right" -> Icons.Filled.TurnSlightRight
    "sharp_left" -> Icons.Filled.TurnSharpLeft
    "sharp_right" -> Icons.Filled.TurnSharpRight
    "uturn" -> Icons.Filled.UTurnLeft
    "roundabout" -> Icons.Filled.RoundaboutLeft
    "arrive" -> Icons.Filled.Flag
    else -> Icons.Filled.Straight
}

private fun etaText(r: NavRoute, remaining: Double): String {
    val mins = (r.duration * (remaining / max(r.distance, 1.0)) / 60.0).roundToInt()
    return if (mins < 60) "$mins د" else "${mins / 60} س ${mins % 60} د"
}

@Composable
fun NavBanner(
    nav: NavUiState,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val voiceOn by VoiceEngine.enabled.collectAsState()
    if (nav.loading) {
        GlassCard(modifier = modifier) {
            Text("جاري حساب المسار…", color = hc.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        return
    }
    val route = nav.route ?: return
    val step = nav.next
    GlassCard(modifier = modifier.testTag("nav_banner"), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                maneuverIcon(if (nav.arrived) "arrive" else (step?.icon ?: "straight")),
                contentDescription = "التوجيه",
                tint = SayGreen,
                modifier = Modifier.size(42.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (nav.arrived) "وصلت إلى وجهتك ✅" else (step?.text ?: "استمر للأمام"),
                    color = hc.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!nav.arrived && step != null) {
                    Text("بعد ${GeoMath.fmtDist(nav.toNext)}", color = hc.textSecondary, fontSize = 15.sp)
                }
            }
        }
        if (nav.offRoute || nav.weak) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (nav.weak) "📡 إشارة الـ GPS ضعيفة — موقعك متوقّع مؤقتاً" else "↩️ خرجت عن المسار… نعيد الحساب",
                color = SayAmber,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        HorizontalDivider(color = hc.divider, modifier = Modifier.padding(vertical = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${nav.dest?.name ?: ""}\nالمتبقي ${GeoMath.fmtDist(nav.remaining)} • ${etaText(route, nav.remaining)}",
                color = hc.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { VoiceEngine.toggle() }) {
                Icon(
                    if (voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = "صوت الملاحة",
                    tint = hc.iconTint
                )
            }
            TextButton(onClick = onStop) {
                Icon(Icons.Filled.Close, contentDescription = "إنهاء", tint = SayRed)
                Spacer(Modifier.width(4.dp))
                Text("إنهاء", color = SayRed, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun IdentifyBubbleCard(
    lat: Double?,
    lng: Double?,
    hits: List<IdentifyHit>,
    loading: Boolean,
    failed: Boolean,
    offlineOnly: Boolean = false,
    distanceText: String? = null,
    onNavigate: () -> Unit,
    onSavePin: () -> Unit,
    onDetails: () -> Unit,
    onSelectHit: ((IdentifyHit) -> Unit)? = null,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val top = hits.firstOrNull()
    val others = (hits.size - 1).coerceAtLeast(0)
    val coordsLabel = if (lat != null && lng != null) formatCoordsDdm(lat, lng) else null

    Surface(
        onClick = onDetails,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 390.dp)
            .testTag("identify_bubble"),
        shape = RoundedCornerShape(22.dp),
        color = hc.surface,
        border = BorderStroke(1.dp, hc.border),
        shadowElevation = if (hc.isDark) 12.dp else 10.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (top == null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .background(if (hc.isDark) Color.White.copy(alpha = 0.12f) else SayBlue.copy(alpha = 0.12f), CircleShape)
                    ) {
                        if (loading) {
                            CircularProgressIndicator(strokeWidth = 2.4.dp, color = SayBlue, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = SayBlue, modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            when {
                                loading -> "جاري التعرّف على الموقع…"
                                failed -> "نقطة محددة على الخريطة"
                                else -> "موقع غير مسمّى على الخريطة"
                            },
                            color = hc.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = buildList {
                            if (!distanceText.isNullOrBlank()) add(distanceText)
                            if (!coordsLabel.isNullOrBlank()) add(coordsLabel)
                        }.joinToString(" • ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                metaLine,
                                color = hc.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (failed && !loading) {
                            Text(
                                "بدون اتصال — يمكنك التوجيه أو الحفظ أو إعادة المحاولة",
                                color = if (hc.isDark) SayAccent else Color(0xFFB45309),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .background(top.color, CircleShape)
                    ) {
                        Icon(top.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            top.title,
                            color = hc.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!top.sub.isNullOrBlank()) {
                            Text(
                                top.sub,
                                color = hc.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val statusMeta = buildList {
                            if (!distanceText.isNullOrBlank()) add("📍 $distanceText")
                            when {
                                loading -> add("جاري جلب تفاصيل أكثر…")
                                others > 0 -> add("+ $others معالم أخرى")
                                offlineOnly -> add("من خريطة التطبيق (بدون نت)")
                            }
                        }.joinToString(" • ")
                        if (statusMeta.isNotBlank()) {
                            Text(
                                statusMeta,
                                color = if (offlineOnly && !loading) (if (hc.isDark) SayAccent else Color(0xFFB45309)) else (if (hc.isDark) Color(0xFF93C5FD) else SayBlue),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = hc.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

            if (hits.size > 1) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    hits.drop(1).take(4).forEach { extraHit ->
                        Surface(
                            onClick = { onSelectHit?.invoke(extraHit) ?: onDetails() },
                            shape = RoundedCornerShape(12.dp),
                            color = hc.chipBg,
                            border = BorderStroke(1.dp, hc.border),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    extraHit.icon,
                                    contentDescription = null,
                                    tint = extraHit.color,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    extraHit.title,
                                    color = hc.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IdentifyQuickActionBtn(
                    icon = Icons.Filled.Navigation,
                    label = "ودّني هنا",
                    tint = Color.White,
                    bg = Color(0xFF16A34A),
                    onClick = onNavigate,
                    modifier = Modifier.weight(1.1f).testTag("identify_nav_btn")
                )
                IdentifyQuickActionBtn(
                    icon = Icons.Filled.BookmarkAdd,
                    label = "احفظ",
                    tint = if (hc.isDark) Color.White else SayBlue,
                    bg = SayBlue.copy(alpha = if (hc.isDark) 0.35f else 0.12f),
                    border = SayBlue.copy(alpha = 0.55f),
                    onClick = onSavePin,
                    modifier = Modifier.weight(0.95f).testTag("identify_save_btn")
                )
                if (failed && top == null) {
                    IdentifyQuickActionBtn(
                        icon = Icons.Filled.Refresh,
                        label = "إعادة",
                        tint = if (hc.isDark) Color.White else Color(0xFFB45309),
                        bg = SayAccent.copy(alpha = if (hc.isDark) 0.25f else 0.16f),
                        border = SayAccent.copy(alpha = 0.65f),
                        onClick = onRetry,
                        modifier = Modifier.weight(0.95f).testTag("identify_retry_btn")
                    )
                } else {
                    IdentifyQuickActionBtn(
                        icon = Icons.Filled.Info,
                        label = "التفاصيل",
                        tint = hc.textPrimary,
                        bg = hc.chipBg,
                        border = hc.border,
                        onClick = onDetails,
                        modifier = Modifier.weight(0.95f).testTag("identify_details_btn")
                    )
                }
            }
        }
    }
}

@Composable
private fun IdentifyQuickActionBtn(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    border: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = border?.let { BorderStroke(1.dp, it) },
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                color = tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
