package com.example.sayarati.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RoundaboutLeft
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.model.CommuteEstimate
import com.example.sayarati.model.FasterRouteSuggestion
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.LaneInfo
import com.example.sayarati.model.NavRoute
import com.example.sayarati.model.NavStep
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Pin
import com.example.sayarati.model.Place
import com.example.sayarati.model.RoutePreference
import com.example.sayarati.model.TrafficSeverity
import com.example.sayarati.model.kNearbyCats
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.viewmodel.NavUiState
import kotlin.math.max
import kotlin.math.roundToInt

private val SaudiHighwayGreen = Color(0xFF065F46)
private val SaudiHighwayBorder = Color(0xFFD1FAE5)

private fun proManeuverIcon(key: String): ImageVector = when (key) {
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

private fun laneArrowIcon(indication: String): ImageVector = when (indication.lowercase()) {
    "left" -> Icons.Filled.TurnLeft
    "right" -> Icons.Filled.TurnRight
    "slight left" -> Icons.Filled.TurnSlightLeft
    "slight right" -> Icons.Filled.TurnSlightRight
    "sharp left" -> Icons.Filled.TurnSharpLeft
    "sharp right" -> Icons.Filled.TurnSharpRight
    "uturn" -> Icons.Filled.UTurnLeft
    else -> Icons.Filled.Straight
}

private fun formatDurationMin(seconds: Double): String {
    val mins = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    return if (mins < 60) "$mins د" else "${mins / 60} س ${mins % 60} د"
}

private fun remainingEtaDuration(r: NavRoute, remaining: Double): String {
    val sec = r.duration * (remaining / max(r.distance, 1.0))
    return formatDurationMin(sec)
}

/**
 * Smart Ultra-Compact Turn-by-Turn Navigation HUD:
 * - Stays razor-slim by default (~64dp tall) so 90%+ of the map remains completely clear!
 * - Shows turn arrow, distance, instruction, compact ETA, inline exit badge, voice toggle & stop.
 * - Tap the strip to expand full details (next-after turn, highway signboard, lane arrows, stops, + محطة),
 *   and auto-collapses smoothly back to slim driving mode after 9 seconds!
 */
@Composable
fun ProNavBanner(
    nav: NavUiState,
    onStop: () -> Unit,
    onAddStop: () -> Unit,
    onRemoveStop: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val voiceOn by VoiceEngine.enabled.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    // Smart auto-collapse back to slim HUD so the map stays unobstructed while driving
    LaunchedEffect(expanded) {
        if (expanded) {
            delay(9_000L)
            expanded = false
        }
    }

    if (nav.loading && nav.route == null) {
        GlassCard(
            modifier = modifier.fillMaxWidth().testTag("pro_nav_loading"),
            padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = SayGreen, strokeWidth = 2.5.dp, modifier = Modifier.size(18.dp))
                Text("جاري حساب المسار…", color = hc.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    val route = nav.route ?: return
    val step = nav.next
    val greenAccent = if (hc.isDark) SayGreen else Color(0xFF15803D)

    Column(
        modifier = modifier.fillMaxWidth().testTag("pro_nav_banner"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
        ) {
            // Slim Primary Row (Always visible — ~54dp tall, zero screen clutter!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (nav.arrived) SayGreen.copy(alpha = 0.18f) else SayBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, (if (nav.arrived) SayGreen else SayBlue).copy(alpha = 0.45f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            proManeuverIcon(if (nav.arrived) "arrive" else (step?.icon ?: "straight")),
                            contentDescription = "التوجيه القادم",
                            tint = greenAccent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!nav.arrived && step != null) {
                            Text(
                                text = GeoMath.fmtDist(nav.toNext),
                                color = greenAccent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (step.exitNum != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = SaudiHighwayGreen
                                ) {
                                    Text(
                                        text = "مخرج ${step.exitNum}",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (nav.arrived) "وصلت لوجهتك ✅" else (step?.text ?: "استمر للأمام"),
                            color = hc.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val sev = route.overallTrafficSeverity
                        val sevColor = trafficBadgeColor(sev, hc.isDark)
                        val delayMin = route.trafficDelayMinutes
                        Text(
                            text = "${remainingEtaDuration(route, nav.remaining)} • ${GeoMath.fmtDist(nav.remaining)}${if (nav.etaClock.isNotBlank()) " • ${nav.etaClock}" else ""}",
                            color = hc.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (delayMin >= 2) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = sevColor.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, sevColor.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "${sev.emoji} +$delayMin د",
                                    color = sevColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (nav.loading) {
                            CircularProgressIndicator(color = SayAccent, strokeWidth = 1.8.dp, modifier = Modifier.size(13.dp))
                        }
                    }
                }

                // Compact Voice Toggle (48dp touch target)
                IconButton(
                    onClick = { VoiceEngine.toggle() },
                    modifier = Modifier.testTag("nav_voice_toggle")
                ) {
                    Icon(
                        if (voiceOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "صوت الملاحة",
                        tint = if (voiceOn) hc.iconTint else hc.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Compact Expand/Collapse Details Toggle (48dp touch target)
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("nav_expand_toggle")
                ) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "تصغير شريط الملاحة" else "توسيع تفاصيل الملاحة",
                        tint = hc.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Compact 1-Tap Stop Navigation Icon (48dp touch target)
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("nav_stop_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .background(SayRed.copy(alpha = 0.16f), CircleShape)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "إنهاء الملاحة",
                            tint = SayRed,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Automatic Pre-Exit / Pre-Turn Lane Guidance (visible automatically within 900m even when collapsed!)
            val autoShowLanes = !nav.arrived && step != null && step.lanes.isNotEmpty() && nav.toNext <= 900.0
            if (autoShowLanes) {
                Spacer(Modifier.height(5.dp))
                LaneGuidanceStrip(lanes = step!!.lanes)
            }

            // Ultra-slim inline off-route / weak GPS alert (only when needed)
            if (nav.offRoute || nav.weak) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (nav.weak) "📡 إشارة الـ GPS ضعيفة مؤقتاً" else "↩️ إعادة حساب المسار…",
                    color = SayAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            // Expandable Smart Details Drawer (Highway Sign, Lanes, Next-After, Stops, + Add Stop)
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = hc.divider, modifier = Modifier.padding(top = 6.dp))

                    if (!nav.arrived && step != null && hasHighwaySignInfo(step)) {
                        HighwayOverheadSignboard(step = step)
                    }

                    val after = nav.nextAfter
                    if (!nav.arrived && after != null) {
                        Text(
                            text = "ثم بعد ذلك: ${after.text}",
                            color = hc.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!autoShowLanes && !nav.arrived && step != null && step.lanes.isNotEmpty()) {
                        LaneGuidanceStrip(lanes = step.lanes)
                    }

                    if (nav.stops.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            nav.stops.forEachIndexed { idx, stop ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = SayAccent.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clickable { onRemoveStop(idx) }
                                        .testTag("active_stop_chip_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("📍 ${stop.name}", color = Color(0xFFFDE68A), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        Icon(Icons.Filled.Close, contentDescription = "إزالة المحطة", tint = Color(0xFFFDE68A), modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "الوجهة: ${nav.dest?.name ?: "غير محددة"}",
                            color = hc.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                expanded = false
                                onAddStop()
                            },
                            border = BorderStroke(1.dp, (if (hc.isDark) SayAccent else SayBlue).copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("nav_add_stop_btn")
                        ) {
                            val stopTint = if (hc.isDark) SayAccent else SayBlue
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = "إضافة محطة توقف", tint = stopTint, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("+ محطة", color = stopTint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun hasHighwaySignInfo(step: NavStep): Boolean =
    step.roadRef.isNotBlank() || step.destinations.isNotBlank() || step.exitNum != null

@Composable
private fun HighwayOverheadSignboard(step: NavStep) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SaudiHighwayGreen,
        border = BorderStroke(1.5.dp, SaudiHighwayBorder.copy(alpha = 0.85f)),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth().testTag("highway_signboard")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step.exitNum != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFD97706))
                ) {
                    Text(
                        text = "مخرج ${step.exitNum}",
                        color = Color(0xFF1E293B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (step.roadRef.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = step.roadRef,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            val destLabel = step.destinations.ifBlank { step.roadName }
            if (destLabel.isNotBlank()) {
                Text(
                    text = destLabel,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LaneGuidanceStrip(lanes: List<LaneInfo>) {
    val hc = rememberHudColors()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (hc.isDark) Color(0xFF0A121D) else Color(0xFFF1F5F9),
        border = BorderStroke(1.dp, hc.border),
        modifier = Modifier.fillMaxWidth().testTag("lane_guidance_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "الحارات",
                color = hc.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 10.dp)
            )
            lanes.forEachIndexed { idx, lane ->
                val activeGreen = if (hc.isDark) SayGreen else Color(0xFF15803D)
                val activeTint = if (lane.valid) activeGreen else hc.textSecondary.copy(alpha = 0.35f)
                val bg = if (lane.valid) activeGreen.copy(alpha = 0.16f) else Color.Transparent
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        lane.indications.take(2).forEach { ind ->
                            Icon(
                                imageVector = laneArrowIcon(ind),
                                contentDescription = if (lane.valid) "حارة موصى بها" else "حارة أخرى",
                                tint = activeTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                if (idx < lanes.lastIndex) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .width(1.dp)
                            .height(22.dp)
                            .background(hc.divider)
                    )
                }
            }
        }
    }
}

/**
 * Smart Compact Route Preview Strip shown before starting turn-by-turn guidance.
 * Keeps 80%+ of the map clearly visible by collapsing route options into a 1-tap expandable drawer!
 */
@Composable
fun RoutePreviewCard(
    nav: NavUiState,
    onSelectRoute: (Int) -> Unit,
    onSelectPref: (RoutePreference) -> Unit,
    onAddStop: () -> Unit,
    onRemoveStop: (Int) -> Unit,
    onStartNav: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hc = rememberHudColors()
    val primary = nav.route ?: return
    val baseDuration = nav.alternatives.firstOrNull()?.duration ?: primary.duration
    val greenAccent = if (hc.isDark) SayGreen else Color(0xFF15803D)
    var showOptions by remember { mutableStateOf(false) }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .testTag("route_preview_card"),
        padding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // 1. Compact Header Row: Destination + Live Traffic ETA/Dist + Options Toggle + Close
        val primarySev = primary.overallTrafficSeverity
        val primarySevColor = trafficBadgeColor(primarySev, hc.isDark)
        val delayMin = primary.trafficDelayMinutes
        val trafficSourceLabel = when (primary.trafficSource) {
            "google" -> "زحام حي (Google)"
            "tomtom" -> "زحام حي (TomTom)"
            else -> "تقدير زحام ذكي"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = nav.dest?.name ?: "اختر المسار المناسب",
                    color = hc.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${formatDurationMin(primary.duration)} • ${GeoMath.fmtDist(primary.distance)}${if (nav.etaClock.isNotBlank()) " • ${nav.etaClock}" else ""}",
                        color = primarySevColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = primarySevColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, primarySevColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = if (delayMin >= 2) "${primarySev.emoji} +$delayMin د زحام" else "${primarySev.emoji} ${primarySev.label}",
                            color = primarySevColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = trafficSourceLabel,
                        color = hc.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (nav.loading) {
                CircularProgressIndicator(color = SayBlue, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { showOptions = !showOptions },
                modifier = Modifier.testTag("route_preview_options_btn")
            ) {
                Icon(
                    if (showOptions) Icons.Filled.ExpandMore else Icons.Filled.Tune,
                    contentDescription = "خيارات المسار",
                    tint = if (showOptions) SayBlue else hc.iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("route_preview_cancel_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "إلغاء المعاينة", tint = hc.iconTint, modifier = Modifier.size(20.dp))
            }
        }

        // 1B. Always-Visible Visual Comparison of 2-3 Alternative Routes (Fastest vs Alternative with Traffic Color!)
        if (nav.alternatives.size > 1) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                nav.alternatives.forEachIndexed { idx, alt ->
                    val selected = idx == nav.selectedIndex
                    val deltaMin = ((alt.duration - baseDuration) / 60.0).roundToInt()
                    val altSev = alt.overallTrafficSeverity
                    val altTint = trafficBadgeColor(altSev, hc.isDark)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) altTint.copy(alpha = if (hc.isDark) 0.22f else 0.13f) else hc.chipBg,
                        border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) altTint else hc.border),
                        modifier = Modifier
                            .widthIn(min = 128.dp, max = 195.dp)
                            .heightIn(min = 56.dp)
                            .clickable { onSelectRoute(idx) }
                            .testTag("route_alt_card_$idx")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${altSev.emoji} ${formatDurationMin(alt.duration)}",
                                    color = if (selected) altTint else hc.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (idx == 0) {
                                    Text(
                                        text = "الأسرع",
                                        color = greenAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else if (deltaMin > 0) {
                                    Text(
                                        text = "+$deltaMin د",
                                        color = if (hc.isDark) SayAmber else Color(0xFFB45309),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                text = buildString {
                                    append(GeoMath.fmtDist(alt.distance))
                                    if (alt.trafficDelayMinutes >= 2) append(" • +${alt.trafficDelayMinutes}د زحام")
                                },
                                color = hc.textSecondary,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (alt.summary.isNotBlank()) {
                                Text(
                                    text = alt.summary,
                                    color = hc.textSecondary.copy(alpha = 0.85f),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Smart Expandable Route Options (Preferences + Stops)
        AnimatedVisibility(visible = showOptions) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) {
                // Route Preference Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoutePreference.values().forEach { pref ->
                        val selected = nav.preference == pref
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) SayBlue.copy(alpha = if (hc.isDark) 0.28f else 0.14f) else hc.chipBg,
                            border = BorderStroke(1.dp, if (selected) SayBlue else hc.border),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onSelectPref(pref) }
                                .testTag("route_pref_${pref.id}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = pref.label,
                                    color = if (selected) (if (hc.isDark) Color.White else SayBlue) else hc.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (nav.stops.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        nav.stops.forEachIndexed { idx, stop ->
                            val stopColor = if (hc.isDark) Color(0xFFFDE68A) else Color(0xFFB45309)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = SayAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clickable { onRemoveStop(idx) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("📍 ${stop.name}", color = stopColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Filled.Close, contentDescription = "حذف المحطة", tint = stopColor, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // 3. Compact Action Row: + Stop & Start Navigation Now
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val stopBtnTint = if (hc.isDark) SayAccent else SayBlue
            OutlinedButton(
                onClick = onAddStop,
                border = BorderStroke(1.dp, stopBtnTint.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("preview_add_stop_btn")
            ) {
                Icon(Icons.Filled.AddLocationAlt, contentDescription = "إضافة محطة", tint = stopBtnTint, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("+ محطة", color = stopBtnTint, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onStartNav,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("start_nav_now_btn")
            ) {
                Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("ابدأ الملاحة الآن", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

/**
 * 1-Tap Mid-Trip Waypoint Stop Picker Sheet:
 * Quick category buttons (Fuel, Coffee, Supermarket, Mosque) + Nearby Results + Saved Pins.
 */
@Composable
fun AddStopSheetContent(
    loading: Boolean,
    quickStops: List<Place>,
    savedPins: List<Pin>,
    onPickCategory: (NearbyCat) -> Unit,
    onExploreAlongRouteOnMap: ((NearbyCat) -> Unit)? = null,
    onAddStop: (Place) -> Unit
) {
    val quickCats = listOf("fuel", "cafe", "restaurant", "market", "mosque").mapNotNull { id ->
        kNearbyCats.firstOrNull { it.id == id }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("add_stop_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("إضافة محطة توقف على طريقك", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
        Text(
            "اختر أي تصنيف لعرض الخيارات المباشرة على مسارك بالخريطة مع الدقائق الإضافية بدون إلغاء وجهتك",
            color = SayTextSecondary,
            fontSize = 12.sp
        )

        // Quick 1-Tap On-Route Category Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickCats.forEach { cat ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SayGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 72.dp)
                        .clickable {
                            if (onExploreAlongRouteOnMap != null) {
                                onExploreAlongRouteOnMap(cat)
                            } else {
                                onPickCategory(cat)
                            }
                        }
                        .testTag("quick_stop_cat_${cat.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(cat.icon, fontSize = 21.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            cat.label,
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(color = SayAccent, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("جاري البحث عن أقرب المحطات…", color = Color.White, fontSize = 13.sp)
            }
        } else if (quickStops.isNotEmpty()) {
            Text("أقرب النتائج — اضغط للإضافة فوراً:", color = SayGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            quickStops.take(8).forEachIndexed { idx, p ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { onAddStop(p) }
                        .testTag("quick_stop_result_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(SayAccent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p.icon, fontSize = 18.sp)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            p.dist?.let { d ->
                                Text("يبعد ${GeoMath.fmtDist(d)}", color = SayTextSecondary, fontSize = 12.sp)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SayGreen.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "+ إضافة",
                                color = SayGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Saved Pins section ("كشتاتي المحفوظة")
        if (savedPins.isNotEmpty()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                Text("أو اختر من أماكنك المحفوظة", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            savedPins.take(6).forEachIndexed { idx, pin ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onAddStop(Place(pin.name, "", pin.lat, pin.lng, icon = "📍")) }
                        .testTag("saved_pin_stop_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📍 ${pin.name}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("+ إضافة", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

internal fun trafficBadgeColor(sev: TrafficSeverity, isDark: Boolean): Color = when (sev) {
    TrafficSeverity.FREE -> if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    TrafficSeverity.MODERATE -> if (isDark) SayAmber else Color(0xFFB45309)
    TrafficSeverity.HEAVY -> if (isDark) SayRed else Color(0xFFDC2626)
    TrafficSeverity.SEVERE -> if (isDark) Color(0xFFF87171) else Color(0xFF991B1B)
}

/**
 * Floating 1-tap banner shown during active navigation whenever live traffic check finds
 * a significantly faster alternative route (saves >= 5 min).
 */
@Composable
fun FasterRouteAlertBanner(
    suggestion: FasterRouteSuggestion,
    isDark: Boolean = true,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isDark) Color(0xF50B2518) else Color(0xF5ECFDF5)
    val borderColor = if (isDark) SayGreen.copy(alpha = 0.85f) else Color(0xFF16A34A)
    val titleColor = if (isDark) Color.White else Color(0xFF064E3B)
    val subColor = if (isDark) Color(0xFFD1FAE5) else Color(0xFF047857)
    val etaMin = (suggestion.route.duration / 60.0).toInt().coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.8.dp, borderColor),
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("faster_route_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SayGreen.copy(alpha = 0.22f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("⚡", fontSize = 18.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "طريق أسرع يوفّر ${suggestion.savedMinutes} د",
                        color = titleColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${suggestion.reason} • الوصول خلال $etaMin د (${GeoMath.fmtDist(suggestion.route.distance)})",
                        color = subColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("faster_route_dismiss_btn")
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "تجاهل المسار البديل",
                        tint = subColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(0.42f)
                        .heightIn(min = 48.dp)
                        .testTag("faster_route_keep_btn")
                ) {
                    Text("ابقَ على مساري", color = titleColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen, contentColor = Color(0xFF042F1A)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.58f)
                        .heightIn(min = 48.dp)
                        .testTag("faster_route_accept_btn")
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("بدّل للأسرع الآن", fontSize = 13.5.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/**
 * Compact, dismissible time-aware Smart Commute Card shown on the main map when idle
 * (e.g., morning -> "إلى العمل" with live traffic ETA, afternoon/evening -> "إلى البيت").
 */
@Composable
fun SmartCommuteChip(
    commute: CommuteEstimate,
    isDark: Boolean = true,
    onNavigate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isDark) Color(0xEB0E1624) else Color(0xF5FFFFFF)
    val sevColor = trafficBadgeColor(commute.severity, isDark)
    val titleColor = if (isDark) Color.White else Color(0xFF0F172A)
    val subColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
    val etaMin = (commute.durationSeconds / 60.0).toInt().coerceAtLeast(1)
    val delayMin = (commute.trafficDelaySeconds / 60.0).toInt().coerceAtLeast(0)
    val emoji = if (commute.kind == "work") "💼" else "🏠"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.3.dp, sevColor.copy(alpha = 0.6f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_commute_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onNavigate)
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = sevColor.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(emoji, fontSize = 20.sp)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = commute.title,
                        color = titleColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = sevColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "${commute.severity.emoji} $etaMin د",
                            color = sevColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                val delayLabel = if (delayMin >= 2) "زحام +$delayMin د • ${GeoMath.fmtDist(commute.distanceMeters)}"
                else "${commute.severity.label} • ${GeoMath.fmtDist(commute.distanceMeters)}"
                Text(
                    text = "$delayLabel — اضغط للانطلاق بالأسرع",
                    color = subColor,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("smart_commute_dismiss_btn")
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "إخفاء اختصار المشوار",
                    tint = subColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

