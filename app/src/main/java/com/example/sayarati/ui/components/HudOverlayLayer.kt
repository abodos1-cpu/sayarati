package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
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
        HudShortcutSpec("save_pin", "ثبّت كشتة هنا", "ثبّت", Icons.Filled.AddLocationAlt, SayAccent),
        HudShortcutSpec("road_hazards", "نقاط التحذير (مطبات/رادار)", "تحذيرات", Icons.Filled.Warning, Color(0xFFF59E0B)),
        HudShortcutSpec("pins", "كشتاتي المحفوظة", "كشتاتي", Icons.Filled.Bookmark, SayBlue),
        HudShortcutSpec("desert_guide", "البوصلة والقبلة والطقس", "البوصلة", Icons.Filled.Explore, SayAccent),
        HudShortcutSpec("convoy", "القافلة الجماعية", "القافلة", Icons.Filled.Groups, SayGreen),
        HudShortcutSpec("back_mode", "رجّعني للبداية", "رجوع", Icons.AutoMirrored.Filled.Undo, SayGreen),
        HudShortcutSpec("share_loc", "مشاركة موقعي", "مشاركة", Icons.Filled.Share, SayBlue),
        HudShortcutSpec("search", "بحث سريع", "بحث", Icons.Filled.Search, Color(0xFF38BDF8)),
        HudShortcutSpec("layers", "طبقات الخريطة", "الطبقات", Icons.Filled.Layers, Color(0xFF94A3B8)),
        HudShortcutSpec("locate", "تحديد موقعي", "موقعي", Icons.Filled.MyLocation, SayGreen),
        HudShortcutSpec("find_car", "وين سيارتي", "سيارتي", Icons.Filled.DirectionsCar, SayBlue),
        HudShortcutSpec("guard", "حارس السيارة", "الحارس", Icons.Outlined.Shield, SayRed),
        HudShortcutSpec("offline", "خرائط بدون نت", "بدون نت", Icons.Filled.CloudDownload, Color(0xFF14B8A6)),
        HudShortcutSpec("tower", "أقرب برج شبكة", "البرج", Icons.Filled.CellTower, Color(0xFF8B5CF6)),
        HudShortcutSpec("history", "سجل الرحلات", "السجل", Icons.Filled.History, SayBlue),
        HudShortcutSpec("sync", "مزامنة فورية", "مزامنة", Icons.Filled.Sync, SayGreen),
        HudShortcutSpec("app_update", "تحديث التطبيق", "تحديث", Icons.Filled.SystemUpdate, SayGreen)
    )

    fun byId(id: String): HudShortcutSpec? = all.firstOrNull { it.id == id }

    fun displayNameForKey(slotKey: String): String = when (slotKey) {
        "top_bar" -> "البار العلوي"
        "bottom_bar" -> "البار السفلي"
        "compass" -> "البوصلة"
        "side_controls" -> "أزرار التحكم"
        "coords" -> "إحداثيات الموقع"
        "speed" -> "عداد السرعة"
        "hazard_btn" -> "زر التحذير السريع"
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
 * - Must be placed inside [HudFreeCanvas] so (0, 0) is physical top-left.
 * - Uses an overlay touch interceptor in edit mode so inner clickable buttons NEVER steal drag touches.
 * - Supports edge-to-edge positioning (0%..100%) and smooth live scaling (55%..165%) via both
 *   the edit bar slider AND a direct corner drag-resize handle on the selected item.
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
    onSelect: () -> Unit = {},
    onPositionCommitted: (Float, Float) -> Unit,
    onScaleCommitted: (Float) -> Unit = {},
    onRemove: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (containerWidthPx <= 1f || containerHeightPx <= 1f) return

    var slotSize by remember { mutableStateOf(IntSize.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var isResizing by remember { mutableStateOf(false) }
    var dragCenterX by remember { mutableFloatStateOf(xFrac * containerWidthPx) }
    var dragCenterY by remember { mutableFloatStateOf(yFrac * containerHeightPx) }
    var liveScale by remember { mutableFloatStateOf(scale) }

    val activeScale = (if (isResizing) liveScale else scale).coerceIn(0.55f, 1.65f)
    val rawCenterX = if (isDragging) dragCenterX else xFrac * containerWidthPx
    val rawCenterY = if (isDragging) dragCenterY else yFrac * containerHeightPx

    val unscaledW = slotSize.width.toFloat()
    val unscaledH = slotSize.height.toFloat()
    val visualHalfW = (unscaledW * activeScale) / 2f
    val visualHalfH = (unscaledH * activeScale) / 2f

    val minCx = visualHalfW.coerceAtMost(containerWidthPx / 2f)
    val maxCx = (containerWidthPx - visualHalfW).coerceAtLeast(minCx)
    val minCy = visualHalfH.coerceAtMost(containerHeightPx / 2f)
    val maxCy = (containerHeightPx - visualHalfH).coerceAtLeast(minCy)

    val clampedCx = rawCenterX.coerceIn(minCx, maxCx)
    val clampedCy = rawCenterY.coerceIn(minCy, maxCy)

    val topLeftX = clampedCx - unscaledW / 2f
    val topLeftY = clampedCy - unscaledH / 2f

    // Always read freshest values inside pointerInput without restarting gesture coroutines!
    val curW by rememberUpdatedState(containerWidthPx)
    val curH by rememberUpdatedState(containerHeightPx)
    val curSize by rememberUpdatedState(slotSize)
    val curScale by rememberUpdatedState(activeScale)
    val curClampedCx by rememberUpdatedState(clampedCx)
    val curClampedCy by rememberUpdatedState(clampedCy)
    val curOnSelect by rememberUpdatedState(onSelect)
    val curOnMove by rememberUpdatedState(onPositionCommitted)
    val curOnScale by rememberUpdatedState(onScaleCommitted)

    val zOrder = when {
        isDragging || isResizing -> 20f
        selected && editMode -> 12f
        else -> 1f
    }

    Box(
        modifier = Modifier
            .zIndex(zOrder)
            .absoluteOffset { IntOffset(topLeftX.roundToInt(), topLeftY.roundToInt()) }
            .onSizeChanged { slotSize = it }
            .graphicsLayer {
                scaleX = activeScale
                scaleY = activeScale
                transformOrigin = TransformOrigin.Center
            }
            .then(
                if (editMode) {
                    Modifier
                        .border(
                            width = if (isDragging || selected) 2.5.dp else 1.5.dp,
                            color = when {
                                isDragging || isResizing -> SayGreen
                                selected -> SayGreen
                                else -> SayAccent.copy(alpha = 0.85f)
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                        .background(
                            color = if (selected || isDragging) SayGreen.copy(alpha = 0.14f) else SayAccent.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .testTag("hud_slot_$slotKey")
                } else {
                    Modifier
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
                                // Compensate dragAmount for graphicsLayer scale so pointer tracks 1:1
                                val s = curScale
                                val vHalfW = (curSize.width * s) / 2f
                                val vHalfH = (curSize.height * s) / 2f
                                val loX = vHalfW.coerceAtMost(curW / 2f)
                                val hiX = (curW - vHalfW).coerceAtLeast(loX)
                                val loY = vHalfH.coerceAtMost(curH / 2f)
                                val hiY = (curH - vHalfH).coerceAtLeast(loY)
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

@Composable
fun HudEditBanner(
    isCompact: Boolean,
    selectedLabel: String?,
    selectedScale: Float,
    dockedAtBottom: Boolean,
    onScaleChange: (Float) -> Unit,
    onToggleDock: () -> Unit,
    onAddShortcut: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("hud_edit_banner"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF4101824),
        border = BorderStroke(1.5.dp, SayAccent),
        shadowElevation = 14.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.OpenWith, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                Text(
                    text = if (selectedLabel != null) {
                        "المحدد: $selectedLabel — اسحبه لأي مكان أو غيّر حجمه"
                    } else {
                        "اسحب أي عنصر أو بار لأي مكان بحرية، واضغط عليه لتغيير حجمه"
                    },
                    color = Color.White,
                    fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onToggleDock,
                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("hud_flip_dock_btn")
                ) {
                    Icon(
                        Icons.Filled.SwapVert,
                        contentDescription = if (dockedAtBottom) "نقل الشريط للأعلى" else "نقل الشريط للأسفل",
                        tint = SayAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        if (dockedAtBottom) "للأعلى" else "للأسفل",
                        color = SayAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Live Resize Controls for the currently selected element (Top Bar, Bottom Bar, Coords, Icons, Shortcuts)
            if (selectedLabel != null) {
                val pct = (selectedScale * 100f).roundToInt()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { onScaleChange((selectedScale - 0.10f).coerceIn(0.55f, 1.65f)) },
                            modifier = Modifier.testTag("hud_scale_minus_btn")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "تصغير", tint = Color.White)
                        }
                        Slider(
                            value = selectedScale.coerceIn(0.55f, 1.65f),
                            onValueChange = { onScaleChange(it) },
                            valueRange = 0.55f..1.65f,
                            colors = SliderDefaults.colors(
                                thumbColor = SayGreen,
                                activeTrackColor = SayGreen,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hud_scale_slider")
                        )
                        IconButton(
                            onClick = { onScaleChange((selectedScale + 0.10f).coerceIn(0.55f, 1.65f)) },
                            modifier = Modifier.testTag("hud_scale_plus_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "تكبير", tint = Color.White)
                        }
                        Surface(
                            onClick = { onScaleChange(1.0f) },
                            shape = RoundedCornerShape(8.dp),
                            color = SayGreen.copy(alpha = 0.18f),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    "$pct%",
                                    color = SayGreen,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddShortcut,
                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent, contentColor = Color(0xFF0A0F16)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("hud_add_shortcut_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة اختصار", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onReset,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 48.dp)
                        .testTag("hud_reset_layout_btn")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("افتراضي", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = onDone,
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen, contentColor = Color(0xFF07130C)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .heightIn(min = 48.dp)
                        .testTag("hud_save_layout_btn")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("حفظ", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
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
            "اختر أي اختصار لإضافته مباشرة على الشاشة، ثم اسحبه لأي مكان وغيّر حجمه بحرية تامة.",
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
