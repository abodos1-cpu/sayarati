package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.HudButtonSlot
import com.example.sayarati.data.HudLayoutManager
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

data class ScaleBarSpec(
    val label: String,
    val widthDp: Float
)

/**
 * Pure scale-bar calculator based on Web Mercator ground resolution at the current
 * camera zoom and latitude. Picks a crisp rounded distance (20m, 50m, 100m, 500m, 1km...).
 */
fun computeScaleBarSpec(
    zoom: Double,
    latitude: Double,
    densityPxPerDp: Float,
    useMetric: Boolean = true
): ScaleBarSpec {
    val safeLat = latitude.coerceIn(-85.0, 85.0)
    val safeZoom = zoom.coerceIn(1.0, 22.0)
    val metersPerDp = (156543.03392 * cos(Math.toRadians(safeLat)) / 2.0.pow(safeZoom)) *
        densityPxPerDp.coerceAtLeast(1f)
    val targetDp = 76.0
    val rawMeters = (metersPerDp * targetDp).coerceAtLeast(1.0)

    if (useMetric) {
        val steps = doubleArrayOf(
            5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0,
            1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0,
            50_000.0, 100_000.0, 200_000.0, 500_000.0
        )
        val chosen = steps.minByOrNull { kotlin.math.abs(it - rawMeters) } ?: 100.0
        val widthDp = (chosen / metersPerDp).toFloat().coerceIn(44f, 128f)
        val label = if (chosen >= 1_000.0) "${(chosen / 1_000.0).roundToInt()} km" else "${chosen.roundToInt()} m"
        return ScaleBarSpec(label = label, widthDp = widthDp)
    } else {
        val rawFeet = rawMeters * 3.28084
        val stepsFeet = doubleArrayOf(
            20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0,
            2_640.0, 5_280.0, 10_560.0, 26_400.0, 52_800.0, 105_600.0
        )
        val chosenFt = stepsFeet.minByOrNull { kotlin.math.abs(it - rawFeet) } ?: 500.0
        val widthDp = ((chosenFt / 3.28084) / metersPerDp).toFloat().coerceIn(44f, 128f)
        val label = when {
            chosenFt >= 5_280.0 -> "${(chosenFt / 5_280.0).roundToInt()} mi"
            chosenFt == 2_640.0 -> "0.5 mi"
            else -> "${chosenFt.roundToInt()} ft"
        }
        return ScaleBarSpec(label = label, widthDp = widthDp)
    }
}

/**
 * Calm, high-contrast rounded-square floating button (`46.dp` visual inside `48.dp` accessible touch target).
 * Matches modern navigation styling: `#FFFFFF` day / `#1E2530` night with crisp shadow and icon.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModernFloatingSquareButton(
    icon: ImageVector,
    contentDescription: String,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    active: Boolean = false,
    activeColor: Color = SayAccent,
    iconTintOverride: Color? = null,
    iconRotationDeg: Float = 0f,
    badgeText: String? = null,
    editMode: Boolean = false,
    testTagName: String = ""
) {
    val bgColor = when {
        active && activeColor == SayRed -> SayRed
        isDark -> Color(0xFF1E2530)
        else -> Color(0xFFFFFFFF)
    }
    val borderColor = when {
        editMode -> SayAccent
        active -> activeColor
        isDark -> Color(0xFF334155)
        else -> Color(0xFFE2E8F0)
    }
    val iconColor = when {
        iconTintOverride != null -> iconTintOverride
        active && activeColor == SayRed -> Color.White
        active -> activeColor
        isDark -> Color(0xFFF8FAFC)
        else -> Color(0xFF1E293B)
    }
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .size(48.dp)
            .let { if (testTagName.isNotBlank()) it.testTag(testTagName) else it }
            .combinedClickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
                onLongClick = {
                    if (onLongClick != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(46.dp),
            shape = RoundedCornerShape(14.dp),
            color = bgColor,
            shadowElevation = if (editMode) 8.dp else 4.dp,
            border = BorderStroke(if (editMode || active) 1.6.dp else 1.dp, borderColor)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconColor,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(iconRotationDeg)
                )
                if (!badgeText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) Color.White else SayAccent)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = if (active) SayRed else Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Draggable wrapper for modern floating buttons:
 * - Outside [editMode]: zero drag gesture interception so tapping while driving is instant and rock-solid.
 * - Inside [editMode]: free smooth drag across the screen with magnetic edge snapping on release.
 */
@Composable
fun BoxWithConstraintsScope.DraggableModernHudButton(
    slot: HudButtonSlot,
    editMode: Boolean,
    isDark: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    onEnterEditMode: () -> Unit,
    onMoved: (Float, Float) -> Unit,
    active: Boolean = false,
    activeColor: Color = SayAccent,
    iconTintOverride: Color? = null,
    iconRotationDeg: Float = 0f,
    badgeText: String? = null
) {
    val density = LocalDensity.current
    val parentW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val parentH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
    val btnPx = with(density) { 48.dp.toPx() }

    var dragX by remember(slot.id, slot.normalizedX, editMode) { mutableFloatStateOf(slot.normalizedX) }
    var dragY by remember(slot.id, slot.normalizedY, editMode) { mutableFloatStateOf(slot.normalizedY) }

    val posX = ((dragX * parentW) - btnPx / 2f).coerceIn(8f, (parentW - btnPx - 8f).coerceAtLeast(8f))
    val posY = ((dragY * parentH) - btnPx / 2f).coerceIn(8f, (parentH - btnPx - 8f).coerceAtLeast(8f))

    val dragMod = if (editMode) {
        Modifier.pointerInput(slot.id, editMode, parentW, parentH) {
            detectDragGestures(
                onDragEnd = {
                    val (sx, sy) = HudLayoutManager.snapToEdge(dragX, dragY)
                    dragX = sx
                    dragY = sy
                    onMoved(sx, sy)
                },
                onDragCancel = {
                    val (sx, sy) = HudLayoutManager.snapToEdge(dragX, dragY)
                    dragX = sx
                    dragY = sy
                    onMoved(sx, sy)
                }
            ) { change, dragAmount ->
                change.consume()
                dragX = (dragX + dragAmount.x / parentW).coerceIn(HudLayoutManager.MIN_X, HudLayoutManager.MAX_X)
                dragY = (dragY + dragAmount.y / parentH).coerceIn(HudLayoutManager.MIN_Y, HudLayoutManager.MAX_Y)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(posX.roundToInt(), posY.roundToInt()) }
            .then(dragMod)
    ) {
        ModernFloatingSquareButton(
            icon = icon,
            contentDescription = contentDescription,
            isDark = isDark,
            onClick = { if (!editMode) onClick() },
            onLongClick = { if (!editMode) onEnterEditMode() },
            active = active,
            activeColor = activeColor,
            iconTintOverride = iconTintOverride,
            iconRotationDeg = iconRotationDeg,
            badgeText = badgeText,
            editMode = editMode,
            testTagName = "hud_btn_${slot.id}"
        )
    }
}

/**
 * Clean top-right capsule displaying `السرعة كم/س | ↑ الارتفاع متر` (plus optional speed-limit ring).
 */
@Composable
fun SpeedElevationCapsule(
    speedKmh: Int,
    altitudeMeters: Int?,
    speedLimit: Int?,
    overSpeed: Boolean,
    showElevation: Boolean,
    useMetricUnits: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displaySpeed = if (useMetricUnits) speedKmh else (speedKmh * 0.621371).roundToInt()
    val unitText = if (useMetricUnits) "كم/س" else "ميل/س"
    val altText = altitudeMeters?.let { alt ->
        if (useMetricUnits) "↑ $alt م" else "↑ ${(alt * 3.28084).roundToInt()} قدم"
    } ?: if (useMetricUnits) "↑ — م" else "↑ — قدم"

    val bgColor = when {
        overSpeed -> SayRed
        isDark -> Color(0xFF1E2530)
        else -> Color(0xFFFFFFFF)
    }
    val textColor = when {
        overSpeed -> Color.White
        isDark -> Color(0xFFF8FAFC)
        else -> Color(0xFF0F172A)
    }
    val subColor = when {
        overSpeed -> Color.White.copy(alpha = 0.88f)
        isDark -> Color(0xFF94A3B8)
        else -> Color(0xFF64748B)
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("speed_elevation_capsule"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        shadowElevation = 4.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (overSpeed) SayRed else if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (speedLimit != null) {
                Surface(
                    modifier = Modifier.size(28.dp),
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(2.5.dp, SayRed)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = speedLimit.toString(),
                            color = Color(0xFF0F172A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = displaySpeed.toString(),
                    color = textColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
                Text(
                    text = unitText,
                    color = subColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            if (showElevation) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(subColor.copy(alpha = 0.35f))
                )
                Text(
                    text = altText,
                    color = textColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Dynamic bottom-center map scale bar (`100 m` / `500 m` / `1 km`) calculated from live camera zoom & latitude.
 */
@Composable
fun MapScaleBar(
    zoom: Double,
    latitude: Double,
    isDark: Boolean,
    useMetricUnits: Boolean = true,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val spec = remember(zoom, latitude, density, useMetricUnits) {
        computeScaleBarSpec(zoom, latitude, density, useMetricUnits)
    }
    val barColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val pillBg = if (isDark) Color(0xCC0F172A) else Color(0xD9FFFFFF)

    Surface(
        modifier = modifier.testTag("map_scale_bar"),
        shape = RoundedCornerShape(10.dp),
        color = pillBg,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = spec.label,
                color = barColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.width(spec.widthDp.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(6.dp)
                        .background(barColor)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .background(barColor)
                )
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(6.dp)
                        .background(barColor)
                )
            }
        }
    }
}

/**
 * Car location freshness indicator for Phone Mode:
 * displays clear Arabic age ("الآن", "قبل 15 ثانية", "قبل 5 دقائق");
 * turns orange with an accessible «تحديث الآن» button when age exceeds 2 minutes.
 */
@Composable
fun CarFreshnessChip(
    freshnessText: String,
    isStaleOver2Min: Boolean,
    isDark: Boolean,
    onRefreshNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isStaleOver2Min && isDark -> Color(0xFF431407)
        isStaleOver2Min -> Color(0xFFFFF7ED)
        isDark -> Color(0xFF1E2530)
        else -> Color(0xFFFFFFFF)
    }
    val borderColor = when {
        isStaleOver2Min -> Color(0xFFEA580C)
        isDark -> Color(0xFF334155)
        else -> Color(0xFFE2E8F0)
    }
    val dotColor = if (isStaleOver2Min) Color(0xFFEA580C) else SayGreen
    val textColor = when {
        isStaleOver2Min && isDark -> Color(0xFFFDBA74)
        isStaleOver2Min -> Color(0xFFC2410C)
        isDark -> Color(0xFFF8FAFC)
        else -> Color(0xFF0F172A)
    }

    Surface(
        modifier = modifier.testTag("car_freshness_chip"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        shadowElevation = 4.dp,
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = if (isStaleOver2Min) 4.dp else 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = "آخر تحديث: $freshnessText",
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isStaleOver2Min) {
                Surface(
                    onClick = onRefreshNow,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("car_refresh_now_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEA580C)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "تحديث موقع السيارة الآن",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "تحديث الآن",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean bottom tray displayed ONLY in Edit Mode («تخصيص الواجهة»):
 * lets users show/hide extra floating buttons, reset positions to defaults, and save & lock.
 */
@Composable
fun HudCustomizeBottomTray(
    slots: List<HudButtonSlot>,
    coreRailDetached: Boolean,
    isDark: Boolean,
    onToggleSlot: (String, Boolean) -> Unit,
    onToggleCoreDetached: () -> Unit,
    onResetDefault: () -> Unit,
    onSaveAndLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDark) Color(0xFF151C26) else Color(0xFFFFFFFF)
    val textColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val subColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("hud_customize_tray"),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        shadowElevation = 10.dp,
        border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = SayAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "تخصيص الواجهة",
                            color = textColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "اسحب الأيقونات بحرية لأي جهة، أو أظهر/أخفِ الأدوات الإضافية",
                            color = subColor,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = coreRailDetached,
                    onClick = onToggleCoreDetached,
                    label = {
                        Text(
                            text = if (coreRailDetached) "الأيقونات الـ 6 مفكوكة" else "فك ارتباط الأيقونات الـ 6",
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (coreRailDetached) Icons.Filled.Check else Icons.Filled.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SayAccent.copy(alpha = 0.16f),
                        selectedLabelColor = SayAccent,
                        selectedLeadingIconColor = SayAccent
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                )

                slots.forEach { slot ->
                    FilterChip(
                        selected = slot.visible,
                        onClick = { onToggleSlot(slot.id, !slot.visible) },
                        label = { Text(HudLayoutManager.labelArabic(slot.id), fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (slot.visible) Icons.Filled.Check else Icons.Filled.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SayAccent.copy(alpha = 0.16f),
                            selectedLabelColor = SayAccent,
                            selectedLeadingIconColor = SayAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hud_toggle_${slot.id}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetDefault,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hud_reset_default_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة الضبط الافتراضي", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                Button(
                    onClick = onSaveAndLock,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hud_save_lock_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("حفظ وقفل", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
