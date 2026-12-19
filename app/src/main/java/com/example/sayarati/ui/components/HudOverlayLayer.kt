package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
}

/**
 * Free-move container positioned via normalized screen fractions (0..1) in physical LTR coordinates
 * so dragging left/right/up/down always tracks the finger 1:1 even in Arabic RTL UI.
 */
@Composable
fun DraggableHudSlot(
    slotKey: String,
    xFrac: Float,
    yFrac: Float,
    containerWidthPx: Float,
    containerHeightPx: Float,
    editMode: Boolean,
    onPositionCommitted: (Float, Float) -> Unit,
    onRemove: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (containerWidthPx <= 1f || containerHeightPx <= 1f) return
    val density = LocalDensity.current
    val edgePadPx = with(density) { 8.dp.toPx() }
    val topSafePx = with(density) { 44.dp.toPx() }
    val bottomSafePx = with(density) { 18.dp.toPx() }

    var slotSize by remember { mutableStateOf(IntSize.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var dragCenterX by remember(xFrac, containerWidthPx) { mutableFloatStateOf(xFrac * containerWidthPx) }
    var dragCenterY by remember(yFrac, containerHeightPx) { mutableFloatStateOf(yFrac * containerHeightPx) }

    val activeCenterX = if (isDragging) dragCenterX else xFrac * containerWidthPx
    val activeCenterY = if (isDragging) dragCenterY else yFrac * containerHeightPx

    val halfW = slotSize.width / 2f
    val halfH = slotSize.height / 2f

    val minX = edgePadPx
    val maxX = (containerWidthPx - slotSize.width - edgePadPx).coerceAtLeast(minX)
    val minY = topSafePx
    val maxY = (containerHeightPx - slotSize.height - bottomSafePx).coerceAtLeast(minY)

    val topLeftX = (activeCenterX - halfW).coerceIn(minX, maxX)
    val topLeftY = (activeCenterY - halfH).coerceIn(minY, maxY)

    // Physical LTR placement so IntOffset(x, y) is always screen-left -> screen-right
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .offset { IntOffset(topLeftX.roundToInt(), topLeftY.roundToInt()) }
                .onSizeChanged { slotSize = it }
                .then(
                    if (editMode) {
                        Modifier
                            .border(
                                width = if (isDragging) 2.5.dp else 1.5.dp,
                                color = if (isDragging) SayGreen else SayAccent,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .background(
                                color = if (isDragging) SayGreen.copy(alpha = 0.16f) else SayAccent.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .pointerInput(slotKey, editMode, containerWidthPx, containerHeightPx, slotSize) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                        dragCenterX = xFrac * containerWidthPx
                                        dragCenterY = yFrac * containerHeightPx
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragCenterX = (dragCenterX + dragAmount.x).coerceIn(
                                            edgePadPx + halfW,
                                            (containerWidthPx - edgePadPx - halfW).coerceAtLeast(edgePadPx + halfW)
                                        )
                                        dragCenterY = (dragCenterY + dragAmount.y).coerceIn(
                                            topSafePx + halfH,
                                            (containerHeightPx - bottomSafePx - halfH).coerceAtLeast(topSafePx + halfH)
                                        )
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        val nextX = (dragCenterX / containerWidthPx).coerceIn(0.02f, 0.98f)
                                        val nextY = (dragCenterY / containerHeightPx).coerceIn(0.02f, 0.98f)
                                        onPositionCommitted(nextX, nextY)
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                    }
                                )
                            }
                            .padding(4.dp)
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

            if (editMode && onRemove != null) {
                // Full 48.dp touch target centered around visual 22.dp red close badge
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 14.dp, y = (-14).dp)
                        .testTag("remove_shortcut_$slotKey")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .background(SayRed, CircleShape)
                            .border(1.5.dp, Color.White, CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "حذف الاختصار",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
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
    val ui by AppPrefs.ui.collectAsState()
    val btnSize = if (compact) 48.dp else 54.dp
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.testTag("custom_shortcut_${spec.id}")
    ) {
        Surface(
            onClick = { if (!editMode) onClick() },
            shape = CircleShape,
            color = ui.cardColor,
            border = BorderStroke(1.5.dp, spec.accent.copy(alpha = 0.8f)),
            shadowElevation = 6.dp,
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
            color = Color(0xCC0A0F16)
        ) {
            Text(
                spec.shortLabel,
                color = Color.White,
                fontSize = if (compact) 9.5.sp else 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
fun HudEditBanner(
    isCompact: Boolean,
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
        color = Color(0xF0101824),
        border = BorderStroke(1.5.dp, SayAccent),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.OpenWith, contentDescription = null, tint = SayAccent, modifier = Modifier.size(20.dp))
                Text(
                    "وضع التحريك الحر — اسحب أي أيقونة أو إحداثيات أو بوصلة لأي مكان بالشاشة",
                    color = Color.White,
                    fontSize = if (isCompact) 11.5.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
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
            "اختر أي اختصار لإضافته مباشرة على الشاشة، ثم اسحبه لأي مكان (أعلى، أسفل، يمين، يسار) بحرية تامة.",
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
