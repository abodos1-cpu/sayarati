package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AvTimer
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Water
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.model.ActiveHazardWarning
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.RoadHazardType
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg

fun hazardColor(type: RoadHazardType): Color = when (type) {
    RoadHazardType.BUMP -> Color(0xFFF59E0B)
    RoadHazardType.POTHOLE -> Color(0xFFEA580C)
    RoadHazardType.RADAR -> Color(0xFFEF4444)
    RoadHazardType.AVG_SPEED_CAM -> Color(0xFFB91C1C)
    RoadHazardType.SAND -> Color(0xFFCA8A04)
    RoadHazardType.DUST_STORM -> Color(0xFFD97706)
    RoadHazardType.CAMEL -> Color(0xFF9333EA)
    RoadHazardType.FLOOD -> Color(0xFF0284C7)
    RoadHazardType.POLICE -> Color(0xFF2563EB)
    RoadHazardType.TRAFFIC -> Color(0xFFDC2626)
}

fun hazardIcon(type: RoadHazardType): ImageVector = when (type) {
    RoadHazardType.BUMP -> Icons.Filled.Warning
    RoadHazardType.POTHOLE -> Icons.Filled.ReportProblem
    RoadHazardType.RADAR -> Icons.Filled.Speed
    RoadHazardType.AVG_SPEED_CAM -> Icons.Filled.AvTimer
    RoadHazardType.SAND -> Icons.Filled.Terrain
    RoadHazardType.DUST_STORM -> Icons.Filled.Air
    RoadHazardType.CAMEL -> Icons.Filled.Pets
    RoadHazardType.FLOOD -> Icons.Filled.Water
    RoadHazardType.POLICE -> Icons.Filled.LocalPolice
    RoadHazardType.TRAFFIC -> Icons.Filled.Traffic
}

/**
 * 1-Tap Quick Road Hazard Button for the main HUD (freely movable & resizable).
 * - Tap: opens the 1-tap quick-drop bar for instant saving while driving.
 * - Long-press: 0-tap instant save of the last-used hazard type (default: مطب قوي) at live GPS!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickHazardFloatingButton(
    expanded: Boolean,
    lastType: RoadHazardType,
    convoyActive: Boolean,
    compact: Boolean,
    editMode: Boolean,
    onToggleBar: () -> Unit,
    onInstantDrop: () -> Unit
) {
    val hud = rememberHudColors()
    val haptic = LocalHapticFeedback.current
    val btnSize = if (compact) 52.dp else 58.dp
    val accent = if (expanded) SayRed else hazardColor(lastType)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = if (expanded) accent else hud.surface,
                border = BorderStroke(
                    width = if (expanded || convoyActive) 2.dp else 1.2.dp,
                    color = if (expanded) Color.White else if (convoyActive) SayGreen else accent
                ),
                shadowElevation = if (hud.isDark) 5.dp else 4.dp,
                modifier = Modifier
                    .size(btnSize)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            if (!editMode) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleBar()
                            }
                        },
                        onLongClick = {
                            if (!editMode) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onInstantDrop()
                            }
                        }
                    )
                    .testTag("quick_hazard_hud_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.Close else Icons.Filled.Warning,
                        contentDescription = "نقطة تحذير سريعة (اضغط للاختيار أو مطوّلاً لحفظ ${lastType.shortLabel})",
                        tint = if (expanded) Color.White else accent,
                        modifier = Modifier.size(if (compact) 25.dp else 28.dp)
                    )
                }
            }
            if (convoyActive && !expanded) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(14.dp)
                        .background(SayGreen, CircleShape)
                        .padding(2.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = hud.surface,
            border = BorderStroke(0.8.dp, hud.border)
        ) {
            Text(
                text = if (expanded) "إغلاق" else "تحذير",
                color = hud.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
            )
        }
    }
}

/**
 * 1-Tap Driving Quick-Drop Strip — giant 52dp+ chips so a driver can save any hazard
 * with a single glance-free tap (saved for all Sayarati users + live convoy relay).
 */
@Composable
fun QuickHazardDropBar(
    convoyActive: Boolean,
    lastType: RoadHazardType,
    onDrop: (RoadHazardType) -> Unit,
    onOpenSheet: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hud = rememberHudColors()
    val haptic = LocalHapticFeedback.current

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = hud.surface,
        border = BorderStroke(1.2.dp, if (convoyActive) SayGreen.copy(alpha = 0.7f) else SayAccent.copy(alpha = 0.65f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_hazard_drop_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = SayAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (convoyActive) "حفظ سريع للجميع وللقافلة" else "حفظ تحذير للجميع (بضغطة واحدة)",
                        color = hud.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenSheet,
                        modifier = Modifier.testTag("open_hazards_list_btn")
                    ) {
                        Icon(Icons.Filled.List, contentDescription = "قائمة التحذيرات", tint = hud.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_hazard_bar_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = hud.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoadHazardType.entries.forEach { type ->
                    val col = hazardColor(type)
                    val isLast = type == lastType
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDrop(type)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = col.copy(alpha = if (hud.isDark) 0.22f else 0.14f),
                        border = BorderStroke(
                            width = if (isLast) 2.dp else 1.2.dp,
                            color = col
                        ),
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .testTag("hazard_drop_${type.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(col, CircleShape)
                            ) {
                                Icon(
                                    imageVector = hazardIcon(type),
                                    contentDescription = type.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = type.shortLabel,
                                color = hud.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Text(
                text = "تلميح: اضغط مطوّلاً على زر التحذير لحفظ «${lastType.shortLabel}» فوراً بدون فتح القائمة",
                color = hud.textSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Live 300–400m Proximity Warning & Convoy Live Relay Banner.
 * Features giant readability + 1-tap community Confirm / Gone buttons.
 */
@Composable
fun ActiveHazardAlertBanner(
    warning: ActiveHazardWarning,
    onConfirm: () -> Unit,
    onGone: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val h = warning.hazard
    val col = hazardColor(h.type)
    val distLabel = if (warning.distanceM > 0) GeoMath.fmtDist(warning.distanceM.toDouble()) else "قريب منك"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF5111827),
        border = BorderStroke(2.dp, if (warning.fromConvoy) SayGreen else col),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_hazard_warning_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .background(col, CircleShape)
                ) {
                    Icon(
                        imageVector = hazardIcon(h.type),
                        contentDescription = h.type.label,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${h.type.label} أمامك",
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (warning.fromConvoy) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = SayGreen.copy(alpha = 0.25f),
                                border = BorderStroke(1.dp, SayGreen)
                            ) {
                                Text(
                                    text = "قافلة",
                                    color = SayGreen,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append("المسافة: $distLabel")
                            if (h.reporterName.isNotBlank()) append(" • بواسطة ${h.reporterName}")
                            if (h.confirmCount > 1) append(" • ✓${h.confirmCount}")
                        },
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = col.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, col)
                ) {
                    Text(
                        text = distLabel,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hazard_banner_confirm_btn")
                ) {
                    Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("مازال موجود", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                }
                OutlinedButton(
                    onClick = onGone,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hazard_banner_gone_btn")
                ) {
                    Icon(Icons.Filled.ThumbDown, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("اختفى", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("hazard_banner_dismiss_btn")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إخفاء التنبيه", tint = Color(0xFF94A3B8))
                }
            }
        }
    }
}

/**
 * Floating detail card when the user taps a hazard icon on the map.
 */
@Composable
fun SelectedHazardPopupCard(
    hazard: RoadHazard,
    userOrigin: Pair<Double, Double>?,
    isOwner: Boolean,
    isFromMyConvoy: Boolean,
    onConfirm: () -> Unit,
    onGone: () -> Unit,
    onNavigate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val col = hazardColor(hazard.type)
    val distText = userOrigin?.let { (la, lo) ->
        val d = GeoMath.meters(la, lo, hazard.lat, hazard.lng)
        "${GeoMath.fmtDist(d)} • ${GeoMath.dirName(GeoMath.bearing(la, lo, hazard.lat, hazard.lng))}"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF5111827),
        border = BorderStroke(1.5.dp, if (isFromMyConvoy) SayGreen else col),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("selected_hazard_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .background(col, CircleShape)
                ) {
                    Icon(hazardIcon(hazard.type), contentDescription = hazard.type.label, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            hazard.type.label,
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isFromMyConvoy) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = SayGreen.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, SayGreen)
                            ) {
                                Text("قافلة", color = SayGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append("بواسطة: ${hazard.reporterName}")
                            append(" • ✓ ${hazard.confirmCount} تأكيد")
                            if (distText != null) append(" • $distText")
                        },
                        color = SayTextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hazard.note.isNotBlank()) {
                        Text(hazard.note, color = Color(0xFFFDE68A), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = SayMuted)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("موجود", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onGone,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.ThumbDown, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("اختفى", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onNavigate,
                    border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, tint = SayBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ملاحة", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (isOwner) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("selected_hazard_delete_btn")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "حذف نقطتي", tint = Color(0xFFF87171))
                    }
                }
            }
        }
    }
}

/**
 * Full Road Hazards Bottom Sheet:
 * - Instant 1-tap drop for any of the 7 hazard types
 * - Toggle automatic 300–400m voice alerts
 * - Browse & filter nearby community, convoy, and personal hazard markers
 */
@Composable
fun RoadHazardsSheetContent(
    hazards: List<RoadHazard>,
    userOrigin: Pair<Double, Double>?,
    currentUid: String,
    activeConvoyCode: String,
    onReport: (RoadHazardType) -> Unit,
    onConfirm: (String) -> Unit,
    onGone: (String) -> Unit,
    onDelete: (String) -> Unit,
    onJumpToHazard: (RoadHazard) -> Unit
) {
    val voiceOn by VoiceEngine.hazardAlert.collectAsState()
    var filter by remember { mutableStateOf("all") } // all, near, convoy, mine

    val sorted = remember(hazards, userOrigin, filter, currentUid, activeConvoyCode) {
        val withDist = hazards.map { h ->
            val d = userOrigin?.let { GeoMath.meters(it.first, it.second, h.lat, h.lng) } ?: Double.MAX_VALUE
            h to d
        }
        val filtered = when (filter) {
            "near" -> withDist.filter { it.second <= 25_000.0 }
            "convoy" -> withDist.filter { activeConvoyCode.isNotEmpty() && it.first.convoyCode.equals(activeConvoyCode, ignoreCase = true) }
            "mine" -> withDist.filter { it.first.userId == currentUid || it.first.userId == "local" }
            else -> withDist
        }
        filtered.sortedBy { it.second }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .heightIn(min = 320.dp, max = 600.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = SayAccent, modifier = Modifier.size(24.dp))
                Column {
                    Text("نقاط التحذير على الطريق (${hazards.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(
                        text = if (activeConvoyCode.isNotEmpty()) "مشتركة للجميع + تنبيه فوري لقافلتك ($activeConvoyCode)" else "مشتركة لجميع مستخدمي سيارتي مع تنبيه قبل 300–400م",
                        color = SayTextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        // Quick 1-tap drop row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoadHazardType.entries.forEach { type ->
                val col = hazardColor(type)
                Surface(
                    onClick = { onReport(type) },
                    shape = RoundedCornerShape(14.dp),
                    color = col.copy(alpha = 0.2f),
                    border = BorderStroke(1.2.dp, col),
                    modifier = Modifier.heightIn(min = 50.dp).testTag("sheet_hazard_drop_${type.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(hazardIcon(type), contentDescription = null, tint = col, modifier = Modifier.size(18.dp))
                        Text(type.shortLabel, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // Auto 300–400m voice alert toggle
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("تنبيه صوتي تلقائي (300–400 م)", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("ينبّهك تلقائياً قبل الوصول حسب اتجاهك وسرعتك", color = SayMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = voiceOn,
                    onCheckedChange = { VoiceEngine.setHazardAlert(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayAccent),
                    modifier = Modifier.testTag("hazards_sheet_voice_switch")
                )
            }
        }

        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = buildList {
                add("all" to "الكل (${hazards.size})")
                add("near" to "القريبة (25 كم)")
                if (activeConvoyCode.isNotEmpty()) add("convoy" to "القافلة")
                add("mine" to "نقاطي")
            }
            filters.forEach { (id, label) ->
                val selected = filter == id
                Surface(
                    onClick = { filter = id },
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) SayAccent.copy(alpha = 0.25f) else SayTileBg,
                    border = BorderStroke(1.dp, if (selected) SayAccent else Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text(label, color = if (selected) Color.White else SayTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (sorted.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "لا توجد نقاط تحذير في هذا التصنيف حالياً.\nاضغط على أي نوع بالأعلى لحفظ نقطة جديدة للجميع.",
                    color = SayTextSecondary,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                items(sorted, key = { it.first.id }) { (h, dist) ->
                    val col = hazardColor(h.type)
                    val isMine = h.userId == currentUid || h.userId == "local"
                    val isConvoy = activeConvoyCode.isNotEmpty() && h.convoyCode.equals(activeConvoyCode, ignoreCase = true)
                    Surface(
                        onClick = { onJumpToHazard(h) },
                        shape = RoundedCornerShape(14.dp),
                        color = SayTileBg,
                        border = BorderStroke(1.dp, if (isConvoy) SayGreen.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(40.dp).background(col, CircleShape)
                            ) {
                                Icon(hazardIcon(h.type), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(h.type.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    if (isConvoy) {
                                        Icon(Icons.Filled.Groups, contentDescription = "القافلة", tint = SayGreen, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (dist < Double.MAX_VALUE) append("${GeoMath.fmtDist(dist)} • ")
                                        append(h.reporterName)
                                        append(" • ✓${h.confirmCount}")
                                    },
                                    color = SayMuted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onConfirm(h.id) }) {
                                Icon(Icons.Filled.ThumbUp, contentDescription = "تأكيد", tint = SayGreen, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onGone(h.id) }) {
                                Icon(Icons.Filled.ThumbDown, contentDescription = "اختفى", tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            if (isMine) {
                                IconButton(onClick = { onDelete(h.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                }
                            } else {
                                IconButton(onClick = { onJumpToHazard(h) }) {
                                    Icon(Icons.Filled.MyLocation, contentDescription = "عرض على الخريطة", tint = SayBlue, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
