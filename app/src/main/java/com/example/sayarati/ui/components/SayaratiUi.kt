package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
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
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val ui by AppPrefs.ui.collectAsState()
    Surface(
        modifier = modifier,
        color = ui.cardColor,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun StatusLine(icon: String, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(icon, fontSize = 15.sp)
        Spacer(Modifier.width(8.dp))
        Text(text, color = SayTextSecondary, fontSize = 14.sp)
    }
}

@Composable
fun StatusChip(text: String, color: Color? = null, compact: Boolean = false) {
    val bg = color?.copy(alpha = 0.25f) ?: Color.White.copy(alpha = 0.08f)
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
            color = Color.White,
            fontSize = if (compact) 11.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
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
    val ui by AppPrefs.ui.collectAsState()
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(if (compact) 48.dp else 52.dp)
            .let { if (tag != null) it.testTag(tag) else it },
        shape = CircleShape,
        color = if (active) SayAccent else ui.cardColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        shadowElevation = 6.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(if (compact) 22.dp else 26.dp)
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
    val ui by AppPrefs.ui.collectAsState()
    Surface(
        modifier = modifier
            .then(if (includeNavPadding) Modifier.navigationBarsPadding() else Modifier)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("say_nav_bar"),
        shape = RoundedCornerShape(if (compact) 22.dp else 26.dp),
        color = ui.cardColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 10.dp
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
                        tint = Color.White,
                        modifier = Modifier.size(if (compact) 22.dp else 25.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        color = Color.White,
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
    val ui by AppPrefs.ui.collectAsState()
    val normDeg = (((bearing % 360f) + 360f) % 360f).roundToInt() % 360
    val dialSize = if (compact) 62.dp else 72.dp
    val canvasSize = if (compact) 52.dp else 62.dp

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
            color = ui.cardColor,
            border = BorderStroke(1.5.dp, SayAccent.copy(alpha = 0.55f)),
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                // Rotating precision degree dial + diamond needle
                Box(contentAlignment = Alignment.Center, modifier = Modifier.rotate(-bearing)) {
                    Canvas(modifier = Modifier.size(canvasSize)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = size.minDimension / 2f - 2f

                        // Subtle inner tactical ring
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f),
                            radius = outerR - 6f,
                            style = Stroke(width = 1.2f)
                        )

                        // 24 graduation ticks (every 15°)
                        for (i in 0 until 24) {
                            val angleRad = Math.toRadians((i * 15.0) - 90.0)
                            val isCardinal = i % 6 == 0
                            val isInter = i % 3 == 0 && !isCardinal
                            val tickLen = when {
                                isCardinal -> 6.5f
                                isInter -> 4.5f
                                else -> 2.8f
                            }
                            val startR = outerR - tickLen
                            val tickColor = when {
                                i == 0 -> Color(0xFFEF4444)
                                isCardinal -> SayAccent
                                isInter -> Color.White.copy(alpha = 0.7f)
                                else -> Color.White.copy(alpha = 0.35f)
                            }
                            val cosA = kotlin.math.cos(angleRad).toFloat()
                            val sinA = kotlin.math.sin(angleRad).toFloat()
                            drawLine(
                                color = tickColor,
                                start = Offset(cx + startR * cosA, cy + startR * sinA),
                                end = Offset(cx + outerR * cosA, cy + outerR * sinA),
                                strokeWidth = if (isCardinal) 2.2f else 1.2f
                            )
                        }

                        // Precision dual-tone diamond needle
                        val needleLen = outerR * 0.52f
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
                        drawPath(south, Color.White.copy(alpha = 0.82f))
                        drawCircle(color = SayAccent, radius = 3.2f, center = Offset(cx, cy))
                        drawCircle(color = Color(0xFF0A0F16), radius = 1.4f, center = Offset(cx, cy))
                    }

                    // Rotating Arabic cardinals (ش / ج / ق / غ)
                    Text(
                        "ش",
                        color = Color(0xFFEF4444),
                        fontSize = if (compact) 8.5.sp else 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 2.dp)
                    )
                    Text(
                        "ج",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = if (compact) 7.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp)
                    )
                    Text(
                        "ق",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = if (compact) 7.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 3.dp)
                    )
                    Text(
                        "غ",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = if (compact) 7.5.sp else 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 3.dp)
                    )
                }

                // Fixed golden lubber marker at top 12 o'clock
                Canvas(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(width = 10.dp, height = 6.dp)
                ) {
                    val tri = Path().apply {
                        moveTo(size.width / 2f, size.height)
                        lineTo(0f, 0f)
                        lineTo(size.width, 0f)
                        close()
                    }
                    drawPath(tri, SayAccent)
                }
            }
        }

        Spacer(Modifier.height(3.dp))
        // Live numeric azimuth & Arabic direction pill (tapping opens full Pro Compass & Qibla)
        Surface(
            onClick = { onOpenProCompass?.invoke() ?: onResetNorth() },
            shape = RoundedCornerShape(10.dp),
            color = Color(0xDD0A0F16),
            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.5f)),
            modifier = Modifier.testTag("compass_heading_pill")
        ) {
            Text(
                text = "${normDeg}° ${shortArabicDir(bearing)}",
                color = Color.White,
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
    if (compact) {
        val ui by AppPrefs.ui.collectAsState()
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ui.cardColor,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = 6.dp
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onZoomIn)
                            .testTag("zoom_in_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "تقريب", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.width(30.dp)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(onClick = onZoomOut)
                            .testTag("zoom_out_btn")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "تبعيد", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }
            }
            SideBtn(Icons.Filled.ViewInAr, "3D", onToggle3d, active = is3d, compact = true, tag = "tilt_3d_btn")
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SideBtn(Icons.Filled.Add, "تقريب", onZoomIn, tag = "zoom_in_btn")
            SideBtn(Icons.Filled.Remove, "تبعيد", onZoomOut, tag = "zoom_out_btn")
            SideBtn(Icons.Filled.ViewInAr, "3D", onToggle3d, active = is3d, tag = "tilt_3d_btn")
        }
    }
}

@Composable
fun CoordsBadge(
    lat: Double?,
    lng: Double?,
    onCopy: (String) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (lat == null || lng == null) return
    val ui by AppPrefs.ui.collectAsState()
    val text = "${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}"
    Surface(
        onClick = { onCopy(text) },
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("coords_badge"),
        color = ui.cardColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    "📍 $text",
                    color = Color.White,
                    fontSize = if (compact) 11.5.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(
                        horizontal = if (compact) 10.dp else 12.dp,
                        vertical = if (compact) 8.dp else 12.dp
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
    if (state.speed < 5 && state.camDist == null) return
    val ui by AppPrefs.ui.collectAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("speed_badge")
    ) {
        if (state.limit != null) {
            val ringSize = if (compact) 42.dp else 48.dp
            Surface(
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(if (compact) 4.dp else 5.dp, SayRed),
                modifier = Modifier.size(ringSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "${state.limit}",
                        color = Color.Black,
                        fontSize = if (compact) 14.sp else 16.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
        }
        Surface(
            color = if (state.over) SayRed else ui.cardColor,
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(
                    horizontal = if (compact) 11.dp else 14.dp,
                    vertical = if (compact) 6.dp else 8.dp
                )
            ) {
                Text("${state.speed}", color = Color.White, fontSize = if (compact) 19.sp else 22.sp, fontWeight = FontWeight.Black)
                Text(
                    if (state.camDist != null) "📷 ${state.camDist.roundToInt()} م" else "كم/س",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = if (compact) 10.5.sp else 12.sp
                )
            }
        }
    }
}

@Composable
fun BackGuide(from: Pt, to: Pt) {
    val d = GeoMath.meters(from.lat, from.lng, to.lat, to.lng)
    val b = GeoMath.bearing(from.lat, from.lng, to.lat, to.lng)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Navigation,
            contentDescription = "اتجاه البداية",
            tint = SayGreen,
            modifier = Modifier
                .size(38.dp)
                .rotate(b.toFloat())
        )
        Spacer(Modifier.width(12.dp))
        Text(
            "نقطة البداية: ${GeoMath.fmtDist(d)}\nباتجاه ${GeoMath.dirName(b)} — اتبع الخط البرتقالي",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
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
    val voiceOn by VoiceEngine.enabled.collectAsState()
    if (nav.loading) {
        GlassCard(modifier = modifier) {
            Text("جاري حساب المسار…", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!nav.arrived && step != null) {
                    Text("بعد ${GeoMath.fmtDist(nav.toNext)}", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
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
        HorizontalDivider(color = Color.White.copy(alpha = 0.2f), modifier = Modifier.padding(vertical = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${nav.dest?.name ?: ""}\nالمتبقي ${GeoMath.fmtDist(nav.remaining)} • ${etaText(route, nav.remaining)}",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { VoiceEngine.toggle() }) {
                Icon(
                    if (voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = "صوت الملاحة",
                    tint = Color.White.copy(alpha = 0.8f)
                )
            }
            TextButton(onClick = onStop) {
                Icon(Icons.Filled.Close, contentDescription = "إنهاء", tint = Color(0xFFF87171))
                Spacer(Modifier.width(4.dp))
                Text("إنهاء", color = Color(0xFFF87171))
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
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ui by AppPrefs.ui.collectAsState()
    val top = hits.firstOrNull()
    val others = (hits.size - 1).coerceAtLeast(0)
    val coordsLabel = if (lat != null && lng != null) {
        "${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}"
    } else null

    Surface(
        onClick = onDetails,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp)
            .testTag("identify_bubble"),
        shape = RoundedCornerShape(20.dp),
        color = ui.cardColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        shadowElevation = 12.dp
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
                            .background(Color.White.copy(alpha = 0.12f), CircleShape)
                    ) {
                        if (loading) {
                            CircularProgressIndicator(strokeWidth = 2.4.dp, color = SayAccent, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = SayAccent, modifier = Modifier.size(22.dp))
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
                            color = Color.White,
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
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (failed && !loading) {
                            Text(
                                "بدون اتصال — يمكنك التوجيه أو الحفظ أو إعادة المحاولة",
                                color = SayAccent,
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
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!top.sub.isNullOrBlank()) {
                            Text(
                                top.sub,
                                color = Color.White.copy(alpha = 0.78f),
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
                                color = if (offlineOnly && !loading) SayAccent else Color(0xFF93C5FD),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp))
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
                    tint = Color(0xFF07130C),
                    bg = SayGreen,
                    onClick = onNavigate,
                    modifier = Modifier.weight(1.1f).testTag("identify_nav_btn")
                )
                IdentifyQuickActionBtn(
                    icon = Icons.Filled.BookmarkAdd,
                    label = "احفظ",
                    tint = Color.White,
                    bg = SayBlue.copy(alpha = 0.35f),
                    border = SayBlue.copy(alpha = 0.7f),
                    onClick = onSavePin,
                    modifier = Modifier.weight(0.95f).testTag("identify_save_btn")
                )
                if (failed && top == null) {
                    IdentifyQuickActionBtn(
                        icon = Icons.Filled.Refresh,
                        label = "إعادة",
                        tint = Color.White,
                        bg = SayAccent.copy(alpha = 0.25f),
                        border = SayAccent.copy(alpha = 0.7f),
                        onClick = onRetry,
                        modifier = Modifier.weight(0.95f).testTag("identify_retry_btn")
                    )
                } else {
                    IdentifyQuickActionBtn(
                        icon = Icons.Filled.Info,
                        label = "التفاصيل",
                        tint = Color.White,
                        bg = Color.White.copy(alpha = 0.10f),
                        border = Color.White.copy(alpha = 0.22f),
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
