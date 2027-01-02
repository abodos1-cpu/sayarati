package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.HudButtonSlot
import com.example.sayarati.data.HudLayoutManager
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────
// Light Minimal HUD Design System Tokens
// ─────────────────────────────────────────────────────────────────────────────
val LightMinimalBg = Color(0xFFF2F2F7)
val LightMinimalCard = Color(0xFFFFFFFF)
val LightMinimalFloat = Color(0xF2FFFFFF) // 0.95f alpha pure white
val LightMinimalTextPrimary = Color(0xFF1C1C1E)
val LightMinimalTextSecondary = Color(0xFF6E6E73)
val LightMinimalDivider = Color(0xFFE5E5EA)
val LightMinimalBlue = Color(0xFF1E88E5)
val LightMinimalIcon = Color(0xFF1E1E1E)
val LightMinimalHazardBg = Color(0xFFFFF3E0)
val LightMinimalOrange = Color(0xFFF97316)

data class ScaleBarSpec(
    val label: String,
    val widthDp: Float
)

/**
 * Pure scale-bar calculator based on Web Mercator ground resolution at the current
 * camera zoom and latitude. Picks a crisp rounded distance (20m, 50m, 100m, 200m, 500m, 1km...).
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
 * Clean white Light Minimal floating top search bar with soft shadow (`4.dp`),
 * preserving the signature orange «البر» / «المدينة» toggle button and orange voice Mic button.
 */
@Composable
fun LightMinimalTopSearchBar(
    isDesertMode: Boolean,
    isDark: Boolean,
    onToggleDesert: () -> Unit,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barBg = if (isDark) Color(0xF21E2530) else Color(0xFAFFFFFF)
    val barBorder = if (isDark) Color(0xFF334155) else LightMinimalDivider
    val placeholderColor = if (isDark) Color(0xFF94A3B8) else LightMinimalTextSecondary
    val iconColor = if (isDark) Color(0xFFF8FAFC) else LightMinimalIcon

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("light_minimal_search_bar"),
        shape = RoundedCornerShape(26.dp),
        color = barBg,
        shadowElevation = 4.dp,
        border = BorderStroke(0.7.dp, barBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Orange «البر» / «المدينة» toggle pill (preserved with exact function)
            Surface(
                onClick = onToggleDesert,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("desert_mode_toggle_btn"),
                shape = RoundedCornerShape(20.dp),
                color = if (isDesertMode) LightMinimalOrange else Color(0xFFFFF3E0),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isDesertMode) LightMinimalOrange else LightMinimalOrange.copy(alpha = 0.55f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isDesertMode) Icons.Outlined.Landscape else Icons.Outlined.Apartment,
                        contentDescription = if (isDesertMode) "وضع البر مفعل" else "التبديل لوضع البر",
                        tint = if (isDesertMode) Color.White else LightMinimalOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isDesertMode) "البر" else "المدينة",
                        color = if (isDesertMode) Color.White else Color(0xFFC2410C),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Search tap target («ابحث عن وجهة أو كشتة...»)
            Surface(
                onClick = onSearchClick,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("top_search_trigger_btn"),
                color = Color.Transparent,
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "بحث",
                        tint = iconColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = if (isDesertMode) "ابحث عن شعيب، فيضة، معلم..." else "ابحث عن وجهة أو كشتة...",
                        color = placeholderColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Signature orange voice Mic search button (48.dp touch target)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("top_voice_search_btn"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    onClick = onVoiceSearchClick,
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    color = LightMinimalOrange,
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "بحث صوتي",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Calm Light Minimal rounded-square floating button:
 * `46.dp × 46.dp` visual inside `48.dp` accessible touch target, `RoundedCornerShape(14.dp)`,
 * `#FFFFFF` (0.95f) day / `#1E2530` night, `shadowElevation = 4.dp`, `#1E1E1E` outline icon.
 */
@Composable
fun ModernFloatingSquareButton(
    icon: ImageVector,
    contentDescription: String,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    active: Boolean = false,
    activeColor: Color = LightMinimalBlue,
    iconTintOverride: Color? = null,
    iconRotationDeg: Float = 0f,
    badgeText: String? = null,
    editMode: Boolean = false,
    testTagName: String = ""
) {
    val bgColor = when {
        active && activeColor == SayRed -> SayRed
        isDark -> Color(0xF21E2530)
        else -> LightMinimalFloat
    }
    val borderColor = when {
        editMode -> LightMinimalBlue
        active -> activeColor
        isDark -> Color(0xFF334155)
        else -> LightMinimalDivider
    }
    val iconColor = when {
        iconTintOverride != null -> iconTintOverride
        active && activeColor == SayRed -> Color.White
        active -> activeColor
        isDark -> Color(0xFFF8FAFC)
        else -> LightMinimalIcon
    }
    val haptic = LocalHapticFeedback.current
    val curOnLongClick by rememberUpdatedState(onLongClick)

    // 600ms clean press-and-hold detector when outside Edit Mode
    val holdModifier = if (!editMode && onLongClick != null) {
        Modifier.pointerInput(testTagName, editMode) {
            val moveCancelSlop = viewConfiguration.touchSlop * 1.25f
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val pointerId = down.id
                val startPos = down.position
                val startMs = System.currentTimeMillis()
                while (true) {
                    val elapsed = System.currentTimeMillis() - startMs
                    val waitMs = (600L - elapsed).coerceAtLeast(16L)
                    val ev = withTimeoutOrNull(waitMs) {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
                    if (ev == null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curOnLongClick?.invoke()
                        while (true) {
                            val next = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = next.changes.firstOrNull { it.id == pointerId } ?: break
                            ch.consume()
                            if (!ch.pressed) break
                        }
                        break
                    }
                    val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!ch.pressed) break
                    val dx = ch.position.x - startPos.x
                    val dy = ch.position.y - startPos.y
                    if (hypot(dx.toDouble(), dy.toDouble()).toFloat() > moveCancelSlop) break
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .let { if (testTagName.isNotBlank()) it.testTag(testTagName) else it }
            .then(holdModifier),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = { if (!editMode) onClick() },
            modifier = Modifier.size(46.dp),
            shape = RoundedCornerShape(14.dp),
            color = bgColor,
            shadowElevation = if (editMode) 7.dp else 4.dp,
            border = BorderStroke(if (editMode || active) 1.5.dp else 0.7.dp, borderColor)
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
                            .background(if (active) Color.White else LightMinimalBlue)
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
 * Draggable wrapper for Light Minimal floating buttons:
 * - Outside [editMode]: zero drag gesture interception so taps while driving are instant; 600ms long-press enters Edit Mode.
 * - Inside [editMode]: free smooth drag via `detectDragGestures` with magnetic edge snapping & safe-bounds clamping.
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
    activeColor: Color = LightMinimalBlue,
    iconTintOverride: Color? = null,
    iconRotationDeg: Float = 0f,
    badgeText: String? = null
) {
    val density = LocalDensity.current
    val parentW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val parentH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
    val btnPx = with(density) { 48.dp.toPx() }
    val safeEdgePx = with(density) { 10.dp.toPx() }

    var dragX by remember(slot.id, slot.normalizedX, editMode) { mutableFloatStateOf(slot.normalizedX) }
    var dragY by remember(slot.id, slot.normalizedY, editMode) { mutableFloatStateOf(slot.normalizedY) }

    val posX = ((dragX * parentW) - btnPx / 2f).coerceIn(safeEdgePx, (parentW - btnPx - safeEdgePx).coerceAtLeast(safeEdgePx))
    val posY = ((dragY * parentH) - btnPx / 2f).coerceIn(safeEdgePx, (parentH - btnPx - safeEdgePx).coerceAtLeast(safeEdgePx))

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
            testTagName = if (slot.id == HudLayoutManager.BTN_AI_ADVISOR) "smart_advisor_fab" else "hud_btn_${slot.id}"
        )
    }
}

/**
 * Clean floating white pill for Edit Mode at top of the map:
 * «تم / قفل» | «+ إضافة أيقونة» | «إعادة الافتراضي».
 */
@Composable
fun LightMinimalEditTopBar(
    isDark: Boolean,
    onDoneAndLock: () -> Unit,
    onAddIcon: () -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDark) Color(0xF51E2530) else LightMinimalCard
    val borderColor = if (isDark) Color(0xFF334155) else LightMinimalDivider
    val primaryText = if (isDark) Color(0xFFF8FAFC) else LightMinimalTextPrimary
    val secondaryText = if (isDark) Color(0xFF94A3B8) else LightMinimalTextSecondary

    Surface(
        modifier = modifier.testTag("light_minimal_edit_top_bar"),
        shape = RoundedCornerShape(26.dp),
        color = bgColor,
        shadowElevation = 4.dp,
        border = BorderStroke(0.7.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Done / Lock primary blue pill
            Surface(
                onClick = onDoneAndLock,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hud_edit_top_done_btn"),
                shape = RoundedCornerShape(20.dp),
                color = LightMinimalBlue
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "تم وقفل التخصيص",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "تم / قفل",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // + Add Icon
            Surface(
                onClick = onAddIcon,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hud_edit_top_add_btn"),
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "إضافة أيقونة",
                        tint = LightMinimalBlue,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "إضافة أيقونة",
                        color = primaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(0.7.dp)
                    .height(20.dp)
                    .background(borderColor)
            )

            // Reset to default
            Surface(
                onClick = onResetDefault,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hud_edit_top_reset_btn"),
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = "إعادة الافتراضي",
                        tint = secondaryText,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "الافتراضي",
                        color = secondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Clean white Light Minimal measurement pill:
 * displays `0.00 كم/س | ↑ 585 متر` with a crisp `0.7.dp` vertical divider (`#E5E5EA`).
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
    val speedVal = if (useMetricUnits) speedKmh.toDouble() else speedKmh * 0.621371
    val formattedSpeed = String.format(Locale.US, "%.2f", speedVal)
    val unitText = if (useMetricUnits) "كم/س" else "ميل/س"
    val altText = altitudeMeters?.let { alt ->
        if (useMetricUnits) "↑ $alt متر" else "↑ ${(alt * 3.28084).roundToInt()} قدم"
    } ?: if (useMetricUnits) "↑ — متر" else "↑ — قدم"

    val bgColor = when {
        overSpeed -> SayRed
        isDark -> Color(0xF21E2530)
        else -> LightMinimalFloat
    }
    val textColor = when {
        overSpeed -> Color.White
        isDark -> Color(0xFFF8FAFC)
        else -> LightMinimalTextPrimary
    }
    val subColor = when {
        overSpeed -> Color.White.copy(alpha = 0.90f)
        isDark -> Color(0xFF94A3B8)
        else -> LightMinimalTextSecondary
    }
    val dividerColor = when {
        overSpeed -> Color.White.copy(alpha = 0.4f)
        isDark -> Color(0xFF334155)
        else -> LightMinimalDivider
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("speed_elevation_capsule"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        shadowElevation = 4.dp,
        border = BorderStroke(0.7.dp, if (overSpeed) SayRed else dividerColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (speedLimit != null) {
                Surface(
                    modifier = Modifier.size(26.dp),
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(2.2.dp, SayRed)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = speedLimit.toString(),
                            color = LightMinimalTextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formattedSpeed,
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = unitText,
                    color = subColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            if (showElevation) {
                Box(
                    modifier = Modifier
                        .width(0.7.dp)
                        .height(16.dp)
                        .background(dividerColor)
                )
                Text(
                    text = altText,
                    color = textColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Dynamic bottom-center map scale bar (`100 m` / `200 m` / `500 m`) in crisp dark `#1C1C1E`.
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
    val barColor = if (isDark) Color(0xFFF8FAFC) else LightMinimalTextPrimary
    val pillBg = if (isDark) Color(0xCC1E2530) else Color(0xEBFFFFFF)
    val pillBorder = if (isDark) Color(0xFF334155) else LightMinimalDivider

    Surface(
        modifier = modifier.testTag("map_scale_bar"),
        shape = RoundedCornerShape(10.dp),
        color = pillBg,
        shadowElevation = 2.dp,
        border = BorderStroke(0.7.dp, pillBorder)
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
                        .width(1.6.dp)
                        .height(5.dp)
                        .background(barColor)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.6.dp)
                        .background(barColor)
                )
                Box(
                    modifier = Modifier
                        .width(1.6.dp)
                        .height(5.dp)
                        .background(barColor)
                )
            }
        }
    }
}

/**
 * Compact Light Minimal Car Freshness Badge (`الآن` / `منذ 2 د` / `منذ 1 س`):
 * green live indicator for `<= 2 min`, muted gray/amber for older + accessible tap-to-refresh.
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
        isDark -> Color(0xF21E2530)
        else -> LightMinimalFloat
    }
    val borderColor = when {
        isStaleOver2Min -> Color(0xFFD97706).copy(alpha = 0.55f)
        isDark -> Color(0xFF334155)
        else -> LightMinimalDivider
    }
    val dotColor = if (isStaleOver2Min) Color(0xFFD97706) else SayGreen
    val textColor = when {
        isStaleOver2Min -> if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
        isDark -> Color(0xFFF8FAFC)
        else -> LightMinimalTextPrimary
    }

    Surface(
        onClick = onRefreshNow,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("car_freshness_chip"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        shadowElevation = 4.dp,
        border = BorderStroke(0.7.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                text = "السيارة: $freshnessText",
                color = textColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "تحديث موقع السيارة الآن",
                tint = if (isStaleOver2Min) Color(0xFFD97706) else LightMinimalBlue,
                modifier = Modifier
                    .size(16.dp)
                    .testTag("car_refresh_now_button")
            )
        }
    }
}

/**
 * Light Minimal bottom tray shown ONLY in Edit Mode («تخصيص الواجهة»):
 * lets users toggle secondary buttons, detach/re-attach the 6 core buttons, reset, and save & lock.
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
    val bgColor = if (isDark) Color(0xFF1C222D) else LightMinimalCard
    val textColor = if (isDark) Color(0xFFF8FAFC) else LightMinimalTextPrimary
    val subColor = if (isDark) Color(0xFF94A3B8) else LightMinimalTextSecondary
    val borderColor = if (isDark) Color(0xFF334155) else LightMinimalDivider

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("hud_customize_tray"),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        shadowElevation = 6.dp,
        border = BorderStroke(0.7.dp, borderColor)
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
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = LightMinimalBlue,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "تخصيص أيقونات الخريطة",
                        color = textColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "اسحب أي أيقونة بحرية لأي طرف، أو أظهر/أخفِ الأدوات الثانوية",
                        color = subColor,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        selectedContainerColor = LightMinimalBlue.copy(alpha = 0.14f),
                        selectedLabelColor = LightMinimalBlue,
                        selectedLeadingIconColor = LightMinimalBlue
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
                            selectedContainerColor = LightMinimalBlue.copy(alpha = 0.14f),
                            selectedLabelColor = LightMinimalBlue,
                            selectedLeadingIconColor = LightMinimalBlue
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
                    border = BorderStroke(0.7.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = textColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة الافتراضي", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                Button(
                    onClick = onSaveAndLock,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hud_save_lock_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("تم / قفل", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
