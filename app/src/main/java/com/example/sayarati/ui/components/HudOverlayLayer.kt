package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import kotlin.math.hypot
import kotlin.math.roundToInt

data class HudShortcutSpec(
    val id: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val accent: Color
)

object HudShortcutCatalog {
    val all: List<HudShortcutSpec> = listOf(
        HudShortcutSpec("ai_advisor", "مستشار سيارتي الذكي", "المستشار", Icons.Filled.AutoAwesome, SayAccent),
        HudShortcutSpec("trip_planner", "مخطط رحلة بعدة محطات", "المخطط", Icons.Filled.Route, SayGreen),
        HudShortcutSpec("desert_sos", "وضع طوارئ البر SOS", "طوارئ", Icons.Filled.Sos, SayRed),
        HudShortcutSpec("save_pin", "ثبّت كشتة هنا", "ثبّت", Icons.Filled.AddLocationAlt, SayAccent),
        HudShortcutSpec("road_hazards", "نقاط التحذير (مطبات/رادار)", "تحذيرات", Icons.Filled.Warning, Color(0xFFF59E0B)),
        HudShortcutSpec("pins", "كشتاتي المحفوظة", "كشتاتي", Icons.Filled.Bookmark, SayBlue),
        HudShortcutSpec("desert_guide", "البوصلة والقبلة والطقس", "البوصلة", Icons.Filled.Explore, SayAccent),
        HudShortcutSpec("convoy", "القافلة الجماعية", "القافلة", Icons.Filled.Groups, SayGreen),
        HudShortcutSpec("back_mode", "رجّعني للبداية", "رجوع", Icons.AutoMirrored.Filled.Undo, SayGreen),
        HudShortcutSpec("share_loc", "مشاركة موقعي", "مشاركة", Icons.Filled.Share, SayBlue),
        HudShortcutSpec("search", "بحث سريع", "بحث", Icons.Filled.Search, Color(0xFF38BDF8)),
        HudShortcutSpec("layers", "طبقات الخريطة", "الطبقات", Icons.Filled.Layers, Color(0xFF94A3B8)),
        HudShortcutSpec("settings", "الإعدادات", "إعدادات", Icons.Filled.Settings, Color(0xFFCBD5E1)),
        HudShortcutSpec("record_trail", "تسجيل المسار", "تسجيل", Icons.Filled.FiberManualRecord, SayRed),
        HudShortcutSpec("locate", "تحديد موقعي", "موقعي", Icons.Filled.MyLocation, SayGreen),
        HudShortcutSpec("find_car", "وين سيارتي", "سيارتي", Icons.Filled.DirectionsCar, SayBlue),
        HudShortcutSpec("parking", "موقف سيارتي بالصورة", "موقفي", Icons.Filled.LocalParking, SayBlue),
        HudShortcutSpec("guard", "حارس السيارة", "الحارس", Icons.Outlined.Shield, SayRed),
        HudShortcutSpec("offline", "خرائط بدون نت", "بدون نت", Icons.Filled.CloudDownload, Color(0xFF14B8A6)),
        HudShortcutSpec("tower", "أقرب برج شبكة", "البرج", Icons.Filled.CellTower, Color(0xFF8B5CF6)),
        HudShortcutSpec("history", "سجل الرحلات", "السجل", Icons.Filled.History, SayBlue),
        HudShortcutSpec("sync", "مزامنة فورية", "مزامنة", Icons.Filled.Sync, SayGreen),
        HudShortcutSpec("app_update", "تحديث التطبيق", "تحديث", Icons.Filled.SystemUpdate, SayGreen)
    )

    fun byId(id: String): HudShortcutSpec? = all.firstOrNull { it.id == id }

    fun displayNameForKey(slotKey: String): String = when (slotKey) {
        "top_header" -> "الشريط العلوي (المدينة/البر)"
        "top_bar" -> "شريط الملاحة العلوي"
        "bottom_bar" -> "الشريط السفلي"
        "compass" -> "البوصلة"
        "core_controls" -> "شريط التحكم الأساسي (+ − 3D موقعي سيارتي تحذير)"
        "core_zoom_in" -> "زر التكبير (+)"
        "core_zoom_out" -> "زر التصغير (−)"
        "core_3d" -> "زر المنظور (2D/3D)"
        "core_locate" -> "زر تحديد موقعي"
        "core_car" -> "زر موقع السيارة"
        "core_hazard" -> "زر التنبيه عن خطر"
        "zoom_controls" -> "أزرار الزوم و 3D"
        "side_controls" -> "الطبقات والأدوات"
        "coords" -> "إحداثيات الموقع"
        "speed" -> "عداد السرعة"
        "hazard_btn" -> "زر التحذير السريع"
        "ai_advisor" -> "مستشار سيارتي الذكي"
        else -> if (slotKey.startsWith("sc_")) {
            byId(slotKey.removePrefix("sc_"))?.label ?: "اختصار"
        } else "عنصر الشاشة"
    }
}

/**
 * Full-screen physical LTR coordinate canvas so every DraggableHudSlot aligns to physical TopLeft (0,0),
 * ensuring 1:1 unrestricted finger dragging across 100% of the screen even inside an Arabic RTL app.
 */
@Composable
fun HudFreeCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart,
            content = content
        )
    }
}

/**
 * Unrestricted free-move + live-resizable HUD slot.
 * - Directly draggable anywhere on the home screen by touching and dragging (even outside edit mode!)
 *   without breaking normal quick taps.
 * - Long-pressing an icon (when [allowLongPressSelect] is true) directly selects it with its corner
 *   resize handle so any icon can be moved or resized immediately without any obstructive banner.
 * - In [editMode], a full-size gesture shield allows effortless 1-finger moving & resizing.
 */
@Composable
fun DraggableHudSlot(
    slotKey: String,
    xFrac: Float,
    yFrac: Float,
    scale: Float = 1.0f,
    containerWidthPx: Float,
    containerHeightPx: Float,
    editMode: Boolean,
    selected: Boolean = false,
    allowLongPressSelect: Boolean = true,
    onSelect: () -> Unit = {},
    onDirectCustomize: () -> Unit = {},
    onPositionCommitted: (Float, Float) -> Unit,
    onScaleCommitted: (Float) -> Unit = {},
    onRemove: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (!containerWidthPx.isFinite() || !containerHeightPx.isFinite() ||
        containerWidthPx <= 1f || containerHeightPx <= 1f
    ) return

    val safeXFrac = if (xFrac.isFinite()) xFrac.coerceIn(0f, 1f) else 0.5f
    val safeYFrac = if (yFrac.isFinite()) yFrac.coerceIn(0f, 1f) else 0.5f
    val safeScale = if (scale.isFinite()) scale.coerceIn(0.55f, 1.65f) else 1.0f

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val safeTopPx = WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 12.dp.toPx() }
    val safeBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat() + with(density) { 6.dp.toPx() }
    val safeEdgePx = with(density) { 4.dp.toPx() }

    var slotSize by remember { mutableStateOf(IntSize.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var isResizing by remember { mutableStateOf(false) }
    var dragCenterX by remember { mutableFloatStateOf(safeXFrac * containerWidthPx) }
    var dragCenterY by remember { mutableFloatStateOf(safeYFrac * containerHeightPx) }
    var liveScale by remember { mutableFloatStateOf(safeScale) }

    val activeScale = (if (isResizing && liveScale.isFinite()) liveScale else safeScale).coerceIn(0.55f, 1.65f)
    val rawCenterX = if (isDragging && dragCenterX.isFinite()) dragCenterX else safeXFrac * containerWidthPx
    val rawCenterY = if (isDragging && dragCenterY.isFinite()) dragCenterY else safeYFrac * containerHeightPx

    val unscaledW = slotSize.width.toFloat()
    val unscaledH = slotSize.height.toFloat()
    val visualHalfW = (unscaledW * activeScale) / 2f
    val visualHalfH = (unscaledH * activeScale) / 2f

    val minCx = (safeEdgePx + visualHalfW).coerceAtMost(containerWidthPx / 2f)
    val maxCx = (containerWidthPx - safeEdgePx - visualHalfW).coerceAtLeast(minCx)
    val minCy = (safeTopPx + visualHalfH).coerceAtMost(containerHeightPx / 2f)
    val maxCy = (containerHeightPx - safeBottomPx - visualHalfH).coerceAtLeast(minCy)

    val clampedCx = rawCenterX.coerceIn(minCx, maxCx)
    val clampedCy = rawCenterY.coerceIn(minCy, maxCy)

    val topLeftX = clampedCx - unscaledW / 2f
    val topLeftY = clampedCy - unscaledH / 2f

    // Always read freshest values inside pointerInput without restarting gesture coroutines!
    val curW by rememberUpdatedState(containerWidthPx)
    val curH by rememberUpdatedState(containerHeightPx)
    val curSafeTop by rememberUpdatedState(safeTopPx)
    val curSafeBottom by rememberUpdatedState(safeBottomPx)
    val curSafeEdge by rememberUpdatedState(safeEdgePx)
    val curSize by rememberUpdatedState(slotSize)
    val curScale by rememberUpdatedState(activeScale)
    val curClampedCx by rememberUpdatedState(clampedCx)
    val curClampedCy by rememberUpdatedState(clampedCy)
    val curOnSelect by rememberUpdatedState(onSelect)
    val curOnDirectCustomize by rememberUpdatedState(onDirectCustomize)
    val curOnMove by rememberUpdatedState(onPositionCommitted)
    val curOnScale by rememberUpdatedState(onScaleCommitted)

    val zOrder = when {
        isDragging || isResizing -> 24f
        selected && editMode -> 14f
        else -> 1f
    }

    Box(
        modifier = Modifier
            .zIndex(zOrder)
            .absoluteOffset {
                val ox = if (topLeftX.isFinite()) topLeftX.roundToInt() else 0
                val oy = if (topLeftY.isFinite()) topLeftY.roundToInt() else 0
                IntOffset(ox, oy)
            }
            .onSizeChanged { slotSize = it }
            .graphicsLayer {
                scaleX = activeScale
                scaleY = activeScale
                transformOrigin = TransformOrigin.Center
            }
            .then(
                if (editMode || isDragging || isResizing) {
                    Modifier
                        .border(
                            width = if (isDragging || isResizing || selected) 2.5.dp else 1.5.dp,
                            color = when {
                                isDragging || isResizing || selected -> SayGreen
                                else -> SayAccent.copy(alpha = 0.85f)
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                        .background(
                            color = if (selected || isDragging || isResizing) SayGreen.copy(alpha = 0.14f) else SayAccent.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .testTag("hud_slot_$slotKey")
                } else {
                    Modifier
                        .pointerInput(slotKey, allowLongPressSelect) {
                            val dragSlop = viewConfiguration.touchSlop * 1.25f
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val pointerId = down.id
                                val startPos = down.position
                                val startMs = System.currentTimeMillis()
                                var dragging = false
                                var longPressed = false

                                while (true) {
                                    val elapsed = System.currentTimeMillis() - startMs
                                    val waitMs = if (allowLongPressSelect && !dragging && !longPressed) {
                                        (420L - elapsed).coerceAtLeast(16L)
                                    } else {
                                        Long.MAX_VALUE
                                    }
                                    val event = if (waitMs < Long.MAX_VALUE) {
                                        withTimeoutOrNull(waitMs) { awaitPointerEvent(PointerEventPass.Initial) }
                                    } else {
                                        awaitPointerEvent(PointerEventPass.Initial)
                                    }

                                    if (event == null) {
                                        // Held still past 420ms -> open direct resize/move handle right on this icon
                                        longPressed = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        curOnDirectCustomize()
                                        // Drain remaining events until finger up so click does not fire
                                        while (true) {
                                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                                            val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                                            ch.consume()
                                            if (!ch.pressed) break
                                        }
                                        break
                                    }

                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        if (dragging) {
                                            change.consume()
                                            isDragging = false
                                            val nextX = (dragCenterX / curW).coerceIn(0.0f, 1.0f)
                                            val nextY = (dragCenterY / curH).coerceIn(0.0f, 1.0f)
                                            curOnMove(nextX, nextY)
                                        }
                                        break
                                    }

                                    val s = curScale
                                    if (!dragging) {
                                        val dx = (change.position.x - startPos.x) * s
                                        val dy = (change.position.y - startPos.y) * s
                                        if (hypot(dx.toDouble(), dy.toDouble()).toFloat() > dragSlop) {
                                            dragging = true
                                            isDragging = true
                                            val vHalfW = (curSize.width * s) / 2f
                                            val vHalfH = (curSize.height * s) / 2f
                                            val loX = (curSafeEdge + vHalfW).coerceAtMost(curW / 2f)
                                            val hiX = (curW - curSafeEdge - vHalfW).coerceAtLeast(loX)
                                            val loY = (curSafeTop + vHalfH).coerceAtMost(curH / 2f)
                                            val hiY = (curH - curSafeBottom - vHalfH).coerceAtLeast(loY)
                                            dragCenterX = (curClampedCx + dx).coerceIn(loX, hiX)
                                            dragCenterY = (curClampedCy + dy).coerceIn(loY, hiY)
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            change.consume()
                                        }
                                    } else {
                                        val delta = change.positionChange()
                                        change.consume()
                                        val vHalfW = (curSize.width * s) / 2f
                                        val vHalfH = (curSize.height * s) / 2f
                                        val loX = (curSafeEdge + vHalfW).coerceAtMost(curW / 2f)
                                        val hiX = (curW - curSafeEdge - vHalfW).coerceAtLeast(loX)
                                        val loY = (curSafeTop + vHalfH).coerceAtMost(curH / 2f)
                                        val hiY = (curH - curSafeBottom - vHalfH).coerceAtLeast(loY)
                                        dragCenterX = (dragCenterX + delta.x * s).coerceIn(loX, hiX)
                                        dragCenterY = (dragCenterY + delta.y * s).coerceIn(loY, hiY)
                                    }
                                }
                            }
                        }
                        .testTag("hud_slot_$slotKey")
                }
            )
    ) {
        // Restore Arabic RTL layout inside each widget
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            content()
        }

        // In edit mode, place a transparent full-size gesture shield ON TOP of the widget
        // so inner buttons NEVER block or fight dragging!
        if (editMode) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(slotKey, editMode) {
                        detectTapGestures(onTap = { curOnSelect() })
                    }
                    .pointerInput(slotKey, editMode) {
                        detectDragGestures(
                            onDragStart = {
                                curOnSelect()
                                isDragging = true
                                dragCenterX = curClampedCx
                                dragCenterY = curClampedCy
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val s = curScale
                                val vHalfW = (curSize.width * s) / 2f
                                val vHalfH = (curSize.height * s) / 2f
                                val loX = (curSafeEdge + vHalfW).coerceAtMost(curW / 2f)
                                val hiX = (curW - curSafeEdge - vHalfW).coerceAtLeast(loX)
                                val loY = (curSafeTop + vHalfH).coerceAtMost(curH / 2f)
                                val hiY = (curH - curSafeBottom - vHalfH).coerceAtLeast(loY)
                                dragCenterX = (dragCenterX + dragAmount.x * s).coerceIn(loX, hiX)
                                dragCenterY = (dragCenterY + dragAmount.y * s).coerceIn(loY, hiY)
                            },
                            onDragEnd = {
                                isDragging = false
                                val nextX = (dragCenterX / curW).coerceIn(0.0f, 1.0f)
                                val nextY = (dragCenterY / curH).coerceIn(0.0f, 1.0f)
                                curOnMove(nextX, nextY)
                            },
                            onDragCancel = {
                                isDragging = false
                            }
                        )
                    }
            )

            // Direct 1-finger corner resize handle on the currently selected widget
            if (selected) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(48.dp)
                        .pointerInput(slotKey, editMode, selected) {
                            detectDragGestures(
                                onDragStart = {
                                    isResizing = true
                                    liveScale = curScale
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val delta = (dragAmount.x + dragAmount.y) / 260f
                                    liveScale = (liveScale + delta).coerceIn(0.55f, 1.65f)
                                },
                                onDragEnd = {
                                    isResizing = false
                                    curOnScale(liveScale)
                                },
                                onDragCancel = {
                                    isResizing = false
                                }
                            )
                        }
                        .testTag("resize_handle_$slotKey")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .background(SayGreen, CircleShape)
                            .border(1.5.dp, Color.White, CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.OpenInFull,
                            contentDescription = "تغيير الحجم",
                            tint = Color(0xFF052E16),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("remove_shortcut_$slotKey")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .background(SayRed, CircleShape)
                            .border(1.5.dp, Color.White, CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "حذف الاختصار",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingShortcutButton(
    spec: HudShortcutSpec,
    compact: Boolean,
    editMode: Boolean,
    onClick: () -> Unit
) {
    val hc = rememberHudColors()
    val btnSize = if (compact) 48.dp else 54.dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.testTag("custom_shortcut_${spec.id}")
    ) {
        Surface(
            onClick = { if (!editMode) onClick() },
            shape = CircleShape,
            color = hc.surface,
            border = BorderStroke(1.5.dp, if (hc.isDark) spec.accent.copy(alpha = 0.8f) else hc.border),
            shadowElevation = if (hc.isDark) 6.dp else 5.dp,
            modifier = Modifier.size(btnSize)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    spec.icon,
                    contentDescription = spec.label,
                    tint = spec.accent,
                    modifier = Modifier.size(if (compact) 22.dp else 25.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = hc.surface,
            border = BorderStroke(1.dp, hc.border),
            shadowElevation = 2.dp
        ) {
            Text(
                spec.shortLabel,
                color = hc.textPrimary,
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
            )
        }
    }
}

/**
 * Ultra-compact, unobtrusive floating mini-pill for HUD customization (zero instruction banner!).
 * Stays tiny and compact so 95%+ of the screen remains completely clear for arranging icons.
 */
@Composable
fun HudEditBanner(
    hasSelection: Boolean,
    selectedScale: Float,
    coreRailDetached: Boolean = false,
    onToggleCoreDetach: (() -> Unit)? = null,
    onScaleChange: (Float) -> Unit,
    onAddShortcut: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .wrapContentWidth()
            .testTag("hud_edit_banner"),
        shape = CircleShape,
        color = Color(0xDC0F172A),
        border = BorderStroke(1.2.dp, SayAccent.copy(alpha = 0.75f)),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onAddShortcut,
                modifier = Modifier.testTag("hud_add_shortcut_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "إضافة اختصار", tint = SayAccent, modifier = Modifier.size(22.dp))
            }

            if (onToggleCoreDetach != null) {
                IconButton(
                    onClick = onToggleCoreDetach,
                    modifier = Modifier.testTag("hud_toggle_core_detach_btn")
                ) {
                    Icon(
                        imageVector = if (coreRailDetached) Icons.Filled.ViewAgenda else Icons.Filled.CallSplit,
                        contentDescription = if (coreRailDetached) "دمج أزرار الشريط الأساسي" else "فك ارتباط أزرار الشريط الأساسي",
                        tint = if (coreRailDetached) SayBlue else Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (hasSelection) {
                IconButton(
                    onClick = { onScaleChange((selectedScale - 0.10f).coerceIn(0.55f, 1.65f)) },
                    modifier = Modifier.testTag("hud_scale_minus_btn")
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "تصغير", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { onScaleChange((selectedScale + 0.10f).coerceIn(0.55f, 1.65f)) },
                    modifier = Modifier.testTag("hud_scale_plus_btn")
                ) {
                    Icon(Icons.Filled.OpenInFull, contentDescription = "تكبير", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            IconButton(
                onClick = onReset,
                modifier = Modifier.testTag("hud_reset_layout_btn")
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = "افتراضي", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
            }

            IconButton(
                onClick = onDone,
                modifier = Modifier.testTag("hud_save_layout_btn")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .background(SayGreen, CircleShape)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = "حفظ", tint = Color(0xFF052E16), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
fun ShortcutPickerSheetContent(
    isPhone: Boolean,
    activeShortcutIds: Set<String>,
    onToggleShortcut: (String) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "اختصارات الشاشة الرئيسية (${if (isPhone) "الجوال" else "شاشة السيارة"})",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            "أيقونات الشريط الأساسي الست (+ − 2D/3D موقعي سيارتي تحذير) مثبتة دائماً ولا تُحذف؛ ويمكنك إضافة اختصارات ثانوية بجانبها وسحبها لأي مكان.",
            color = SayTextSecondary,
            fontSize = 12.5.sp
        )

        HudShortcutCatalog.all.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { spec ->
                    val added = spec.id in activeShortcutIds
                    Surface(
                        onClick = { onToggleShortcut(spec.id) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (added) spec.accent.copy(alpha = 0.22f) else SayTileBg,
                        border = BorderStroke(
                            width = if (added) 1.5.dp else 1.dp,
                            color = if (added) spec.accent else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 76.dp)
                            .testTag("pick_shortcut_${spec.id}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(spec.icon, contentDescription = spec.label, tint = spec.accent, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(5.dp))
                            Text(
                                spec.label,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (added) "مضاف على الشاشة ✓" else "+ إضافة للشاشة",
                                color = if (added) SayGreen else SayTextSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = if (added) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(containerColor = SayGreen, contentColor = Color(0xFF07130C)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) {
            Text("تم — حرّك الاختصارات على الشاشة", fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(8.dp))
    }
}
