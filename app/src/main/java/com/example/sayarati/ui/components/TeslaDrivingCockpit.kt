package com.example.sayarati.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.ConvoyMemberDoc
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.TrafficSeverity
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.viewmodel.NavUiState
import com.example.sayarati.ui.viewmodel.SpeedUiState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class ProjectedRoadObject(
    val id: String,
    val label: String,
    val distanceM: Int,
    val lateralNorm: Float, // -1f = far left lane, 0f = center lane, +1f = far right lane
    val depthNorm: Float,   // 0f = right ahead of bumper, 1f = horizon
    val color: Color,
    val isConvoy: Boolean
)

/**
 * Pure geometry & telemetry math for the Tesla 3D Virtual Driving Cockpit.
 * Zero simulated/fake vehicles: only real navigation curves, real deceleration/braking,
 * real road hazards, and real Convoy teammates are projected onto the 3D highway.
 */
object TeslaCockpitMath {
    fun shortestAngleDeltaDeg(fromDeg: Double, toDeg: Double): Double {
        var d = (toDeg - fromDeg) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    /**
     * Computes upcoming road curvature in [-1f..1f] (negative = curve left, positive = curve right)
     * by looking 80m–160m ahead along the active route polyline.
     */
    fun computeRoadCurveBias(
        lat: Double,
        lng: Double,
        headingDeg: Double,
        routePts: List<Pair<Double, Double>>
    ): Float {
        if (routePts.size < 2) return 0f
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in routePts.indices) {
            val p = routePts[i]
            val d = GeoMath.meters(lat, lng, p.first, p.second)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        if (bestDist > 250.0) return 0f
        var accum = 0.0
        var lookIdx = bestIdx
        for (i in bestIdx until routePts.lastIndex) {
            val a = routePts[i]
            val b = routePts[i + 1]
            accum += GeoMath.meters(a.first, a.second, b.first, b.second)
            lookIdx = i + 1
            if (accum >= 95.0) break
        }
        if (accum < 25.0) return 0f
        val target = routePts[lookIdx]
        val targetBrg = GeoMath.bearing(lat, lng, target.first, target.second)
        val delta = shortestAngleDeltaDeg(headingDeg, targetBrg)
        return (delta / 55.0).toFloat().coerceIn(-1f, 1f)
    }

    /**
     * Returns -1 (left blinker), +1 (right blinker), or 0 (off) based on the upcoming turn.
     */
    fun detectTurnSignal(stepText: String?, stepIcon: String?, distMeters: Double?): Int {
        if (distMeters == null || distMeters < 0.0 || distMeters > 280.0) return 0
        val icon = stepIcon.orEmpty()
        val text = stepText.orEmpty().lowercase()
        return when {
            icon.contains("⬅") || icon.contains("↰") || icon.contains("↙") || icon.contains("↶") -> -1
            icon.contains("➡") || icon.contains("↱") || icon.contains("↘") -> 1
            text.contains("يسار") || text.contains("الالتفاف") || text.contains("يوتيرن") || text.contains("left") || text.contains("u-turn") -> -1
            text.contains("يمين") || text.contains("مخرج") || text.contains("right") -> 1
            else -> 0
        }
    }

    /**
     * Detects genuine vehicle braking from consecutive speed readings.
     */
    fun detectBraking(prevSpeedKmh: Int, curSpeedKmh: Int): Boolean {
        val drop = prevSpeedKmh - curSpeedKmh
        return drop >= 4 || (prevSpeedKmh >= 3 && curSpeedKmh == 0)
    }

    /**
     * Returns road animation scroll speed in cycles/sec.
     * Strictly 0f when parked/stopped (0–1 km/h) so the road never drifts while stationary.
     */
    fun roadCyclesPerSecond(speedKmh: Int): Float =
        if (speedKmh <= 1) 0f else (0.45f + speedKmh * 0.042f).coerceAtMost(6.0f)

    /**
     * Projects a real world coordinate (hazard or convoy teammate) onto the 3D perspective road ahead.
     * Returns Pair(lateralNorm, depthNorm) or null if behind the car or outside forward view cone.
     */
    fun projectRelativeAhead(
        myLat: Double,
        myLng: Double,
        myHeadingDeg: Double,
        objLat: Double,
        objLng: Double,
        maxAheadM: Double = 450.0
    ): Pair<Float, Float>? {
        val dist = GeoMath.meters(myLat, myLng, objLat, objLng)
        if (dist < 4.0 || dist > maxAheadM) return null
        val brg = GeoMath.bearing(myLat, myLng, objLat, objLng)
        val relDeg = shortestAngleDeltaDeg(myHeadingDeg, brg)
        if (abs(relDeg) > 68.0) return null
        val relRad = Math.toRadians(relDeg)
        val forwardM = dist * cos(relRad)
        if (forwardM < 4.0 || forwardM > maxAheadM) return null
        val lateralM = dist * sin(relRad)
        val lateralNorm = (lateralM / 22.0).toFloat().coerceIn(-1.2f, 1.2f)
        val depthNorm = (forwardM / maxAheadM).toFloat().coerceIn(0.02f, 1f)
        return lateralNorm to depthNorm
    }
}

@Composable
fun TeslaDrivingCockpitPanel(
    speedState: SpeedUiState,
    nav: NavUiState,
    myLat: Double?,
    myLng: Double?,
    headingDeg: Double,
    isNight: Boolean,
    isSunset: Boolean,
    isBraking: Boolean,
    roadHazards: List<RoadHazard>,
    convoyMembers: List<ConvoyMemberDoc>,
    myUid: String,
    carLabel: String,
    onExitTeslaMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Smooth curve preview from active navigation route
    val rawCurveBias = remember(myLat, myLng, headingDeg, nav.route) {
        val la = myLat
        val lo = myLng
        val pts = nav.route?.pts
        if (la != null && lo != null && !pts.isNullOrEmpty()) {
            TeslaCockpitMath.computeRoadCurveBias(la, lo, headingDeg, pts)
        } else {
            0f
        }
    }
    val curveBias by animateFloatAsState(
        targetValue = rawCurveBias,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "tesla_curve_bias"
    )

    // Turn signal indicator driven by real upcoming turn
    val turnSignal = remember(nav.active, nav.next, nav.toNext) {
        if (nav.active) {
            TeslaCockpitMath.detectTurnSignal(nav.next?.text, nav.next?.icon, nav.toNext)
        } else 0
    }

    // Real projected road objects ahead (ZERO fake cars!)
    val projectedObjects = remember(myLat, myLng, headingDeg, roadHazards, convoyMembers, myUid) {
        val la = myLat ?: return@remember emptyList()
        val lo = myLng ?: return@remember emptyList()
        val out = ArrayList<ProjectedRoadObject>()
        roadHazards.asSequence()
            .filter { it.isActive() }
            .forEach { h ->
                val proj = TeslaCockpitMath.projectRelativeAhead(la, lo, headingDeg, h.lat, h.lng, 450.0)
                if (proj != null) {
                    val colorInt = runCatching { android.graphics.Color.parseColor(h.type.colorHex) }.getOrDefault(0xFFF59E0B.toInt())
                    val distM = GeoMath.meters(la, lo, h.lat, h.lng).roundToInt()
                    out.add(
                        ProjectedRoadObject(
                            id = "haz_${h.id}",
                            label = h.type.shortLabel,
                            distanceM = distM,
                            lateralNorm = proj.first,
                            depthNorm = proj.second,
                            color = Color(colorInt),
                            isConvoy = false
                        )
                    )
                }
            }
        convoyMembers.asSequence()
            .filter { it.uid != myUid && (it.lat != 0.0 || it.lng != 0.0) }
            .forEach { m ->
                val proj = TeslaCockpitMath.projectRelativeAhead(la, lo, headingDeg, m.lat, m.lng, 550.0)
                if (proj != null) {
                    val distM = GeoMath.meters(la, lo, m.lat, m.lng).roundToInt()
                    val statusColor = when (m.status) {
                        "sos", "stuck" -> SayRed
                        "wait" -> SayAmber
                        else -> SayGreen
                    }
                    out.add(
                        ProjectedRoadObject(
                            id = "cnv_${m.uid}",
                            label = m.displayName.ifBlank { "رفيق القافلة" },
                            distanceM = distM,
                            lateralNorm = proj.first,
                            depthNorm = proj.second,
                            color = statusColor,
                            isConvoy = true
                        )
                    )
                }
            }
        out.sortedByDescending { it.depthNorm }.take(6)
    }

    // 60 FPS road scroll synchronized strictly to real GPS speed (0f = 100% frozen when parked!)
    var roadPhase by remember { mutableFloatStateOf(0f) }
    val speedKmh = speedState.speed.coerceAtLeast(0)
    LaunchedEffect(speedKmh) {
        val cyclesPerSec = TeslaCockpitMath.roadCyclesPerSecond(speedKmh)
        if (cyclesPerSec <= 0f) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (lastNs != 0L) {
                    val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    roadPhase = (roadPhase + dt * cyclesPerSec) % 1f
                }
                lastNs = frameNs
            }
        }
    }

    // Blinking turn signal & pulsing nav chevron
    val infinite = rememberInfiniteTransition(label = "tesla_signals")
    val blinkerAlpha by infinite.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(380, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blinker_alpha"
    )

    val navRibbonColor = remember(nav.route?.overallTrafficSeverity) {
        when (nav.route?.overallTrafficSeverity) {
            TrafficSeverity.MODERATE -> Color(0xFFFACC15)
            TrafficSeverity.HEAVY -> Color(0xFFEF4444)
            TrafficSeverity.SEVERE -> Color(0xFFDC2626)
            else -> Color(0xFF38BDF8) // Signature Tesla Autopilot Cyan-Blue
        }
    }

    val panelBg = if (isNight) Color(0xFF070C16) else Color(0xFF0E1726)
    val borderCol = if (isNight) Color(0xFF1E293B) else Color(0xFF334155)
    val gearLabel = if (speedKmh >= 2) "D" else "P"

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = panelBg,
        border = BorderStroke(1.2.dp, borderCol),
        shadowElevation = 12.dp,
        modifier = modifier.testTag("tesla_3d_cockpit_panel")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Live 60 FPS Tesla 3D Virtual Highway & Interactive Haval H9 SUV Canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawTeslaVirtualScene(
                    roadPhase = roadPhase,
                    curveBias = curveBias,
                    isNight = isNight,
                    isSunset = isSunset,
                    navActive = nav.active,
                    navRibbonColor = navRibbonColor,
                    isBraking = isBraking,
                    turnSignal = turnSignal,
                    blinkerAlpha = blinkerAlpha,
                    projectedObjects = projectedObjects
                )
            }

            // 2. Top Tesla Telemetry Bar (Speed + Gear + Saudi Speed Limit + Exit Button)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Speed & Gear Block
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = speedKmh.toString(),
                                color = if (speedState.over) Color(0xFFF87171) else Color.White,
                                fontSize = 36.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Black
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "كم/س",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (gearLabel == "D") SayAccent.copy(alpha = 0.25f) else Color(0xFF1E293B),
                                border = BorderStroke(1.dp, if (gearLabel == "D") SayAccent else Color(0xFF475569))
                            ) {
                                Text(
                                    text = gearLabel,
                                    color = if (gearLabel == "D") Color(0xFF38BDF8) else Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                            Text(
                                text = carLabel.ifBlank { "سيارتي 3D" },
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Saudi Red-Ring Speed Limit Sign
                    speedState.limit?.let { lim ->
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(3.dp, Color(0xFFDC2626)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = lim.toString(),
                                    color = Color(0xFF0F172A),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                // Exit Button (48.dp touch target)
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC0F172A),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    IconButton(
                        onClick = onExitTeslaMode,
                        modifier = Modifier.testTag("tesla_exit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "إغلاق وضع تسلا 3D",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 3. Real Detected Objects Ahead Pills (only when real hazards or convoy teammates are ahead!)
            if (projectedObjects.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 66.dp, start = 12.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    projectedObjects.take(2).forEach { obj ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xD90F172A),
                            border = BorderStroke(1.dp, obj.color.copy(alpha = 0.85f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (obj.isConvoy) Icons.Filled.Groups else Icons.Filled.Warning,
                                    contentDescription = obj.label,
                                    tint = obj.color,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${obj.label} • ${GeoMath.fmtDist(obj.distanceM.toDouble())}",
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
            }

            // 4. Bottom Tesla Guidance / Status Pill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC0B1220),
                border = BorderStroke(
                    1.dp,
                    if (nav.active) navRibbonColor.copy(alpha = 0.55f) else Color(0xFF334155)
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (nav.active && nav.next != null) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(navRibbonColor.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = nav.next.icon.ifBlank { "⬆" },
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nav.next.text,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("بعد ${GeoMath.fmtDist(nav.toNext)}")
                                    if (nav.etaClock.isNotBlank()) append(" • الوصول ${nav.etaClock}")
                                },
                                color = Color(0xFF93C5FD),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = "وضع تسلا 3D",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "وضع تسلا 3D الافتراضي",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isBraking) "تهدئة / فرملة • عرض طريق وخريطة 3D حي"
                                else "مباني ثلاثية الأبعاد + توجيه مسار حي (بدون كاميرات)",
                                color = Color(0xFF94A3B8),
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
}

private fun DrawScope.drawTeslaVirtualScene(
    roadPhase: Float,
    curveBias: Float,
    isNight: Boolean,
    isSunset: Boolean,
    navActive: Boolean,
    navRibbonColor: Color,
    isBraking: Boolean,
    turnSignal: Int,
    blinkerAlpha: Float,
    projectedObjects: List<ProjectedRoadObject>
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.34f
    val vanishX = w * 0.5f + curveBias * w * 0.22f

    // 1. Dynamic Sky & Horizon Backdrop
    val skyColors = when {
        isNight -> listOf(Color(0xFF040711), Color(0xFF0C162B), Color(0xFF13223D))
        isSunset -> listOf(Color(0xFF1E1B3A), Color(0xFF6B2D4A), Color(0xFFD97736))
        else -> listOf(Color(0xFF0F1D35), Color(0xFF1B3358), Color(0xFF2B4C78))
    }
    drawRect(
        brush = Brush.verticalGradient(colors = skyColors, startY = 0f, endY = horizonY + 12f),
        topLeft = Offset.Zero,
        size = Size(w, horizonY + 12f)
    )

    // Subtle horizon glow line
    val horizonGlow = when {
        isNight -> Color(0xFF38BDF8).copy(alpha = 0.25f)
        isSunset -> Color(0xFFFBBF24).copy(alpha = 0.45f)
        else -> Color(0xFF93C5FD).copy(alpha = 0.35f)
    }
    drawLine(
        color = horizonGlow,
        start = Offset(0f, horizonY),
        end = Offset(w, horizonY),
        strokeWidth = 2.5f
    )

    // 2. Ground Plane (Tesla Dark Slate Asphalt Universe)
    val groundColors = if (isNight) {
        listOf(Color(0xFF09101E), Color(0xFF0D1626), Color(0xFF111C30))
    } else {
        listOf(Color(0xFF142033), Color(0xFF1A283F), Color(0xFF1F304A))
    }
    drawRect(
        brush = Brush.verticalGradient(colors = groundColors, startY = horizonY, endY = h),
        topLeft = Offset(0f, horizonY),
        size = Size(w, h - horizonY)
    )

    // Helper mapping perspective depth t in [0 = horizon .. 1 = bottom foreground]
    fun roadCenterX(t: Float): Float {
        val inv = 1f - t
        return w * 0.5f + curveBias * w * 0.22f * inv * inv
    }

    fun roadHalfWidth(t: Float): Float {
        return w * (0.045f + 0.50f * t.pow(1.28f))
    }

    fun roadY(t: Float): Float {
        return horizonY + (h - horizonY) * t.pow(1.55f)
    }

    // 3. Curved 3-Lane Highway Surface Polygon
    val samples = 24
    val roadPath = Path().apply {
        val x0L = roadCenterX(0f) - roadHalfWidth(0f)
        moveTo(x0L, roadY(0f))
        for (i in 1..samples) {
            val t = i / samples.toFloat()
            lineTo(roadCenterX(t) - roadHalfWidth(t), roadY(t))
        }
        for (i in samples downTo 0) {
            val t = i / samples.toFloat()
            lineTo(roadCenterX(t) + roadHalfWidth(t), roadY(t))
        }
        close()
    }
    drawPath(
        path = roadPath,
        brush = Brush.verticalGradient(
            colors = if (isNight) {
                listOf(Color(0xFF131D31), Color(0xFF1B273D), Color(0xFF212F47))
            } else {
                listOf(Color(0xFF1E2D45), Color(0xFF263752), Color(0xFF2E4261))
            },
            startY = horizonY,
            endY = h
        )
    )

    // 4. Outer Road Boundary Lines (Crisp Tesla White-Cyan Edges)
    val leftEdge = Path()
    val rightEdge = Path()
    for (i in 0..samples) {
        val t = i / samples.toFloat()
        val cx = roadCenterX(t)
        val hw = roadHalfWidth(t)
        val y = roadY(t)
        if (i == 0) {
            leftEdge.moveTo(cx - hw, y)
            rightEdge.moveTo(cx + hw, y)
        } else {
            leftEdge.lineTo(cx - hw, y)
            rightEdge.lineTo(cx + hw, y)
        }
    }
    val edgeColor = Color(0xFFCBD5E1).copy(alpha = if (isNight) 0.52f else 0.72f)
    drawPath(leftEdge, color = edgeColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
    drawPath(rightEdge, color = edgeColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))

    // 5. Animated 3-Lane Dashed Dividers (at -1/3 and +1/3 road width)
    val dashCount = 9
    for (laneFrac in floatArrayOf(-0.33f, 0.33f)) {
        for (d in 0 until dashCount) {
            val tStart = ((d + roadPhase) / dashCount).coerceIn(0.02f, 0.99f)
            val tEnd = (tStart + 0.048f).coerceAtMost(1f)
            if (tEnd <= tStart) continue
            val x1 = roadCenterX(tStart) + roadHalfWidth(tStart) * laneFrac
            val y1 = roadY(tStart)
            val x2 = roadCenterX(tEnd) + roadHalfWidth(tEnd) * laneFrac
            val y2 = roadY(tEnd)
            val strokeW = (1.5f + 4.5f * tStart).coerceAtMost(6f)
            val alpha = (tStart * 1.35f).coerceIn(0.12f, 0.78f)
            drawLine(
                color = Color.White.copy(alpha = alpha),
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }

    // 6. Tesla Glowing Autopilot / Navigation Path Ribbon + Animated Chevrons
    val ribbonHalfFactor = if (navActive) 0.24f else 0.14f
    val ribbonPath = Path().apply {
        val x0L = roadCenterX(0.04f) - roadHalfWidth(0.04f) * ribbonHalfFactor
        moveTo(x0L, roadY(0.04f))
        for (i in 1..samples) {
            val t = 0.04f + (0.82f * i / samples)
            lineTo(roadCenterX(t) - roadHalfWidth(t) * ribbonHalfFactor, roadY(t))
        }
        for (i in samples downTo 0) {
            val t = 0.04f + (0.82f * i / samples)
            lineTo(roadCenterX(t) + roadHalfWidth(t) * ribbonHalfFactor, roadY(t))
        }
        close()
    }
    drawPath(
        path = ribbonPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                navRibbonColor.copy(alpha = 0.04f),
                navRibbonColor.copy(alpha = if (navActive) 0.38f else 0.16f),
                navRibbonColor.copy(alpha = if (navActive) 0.56f else 0.22f)
            ),
            startY = horizonY,
            endY = h * 0.85f
        )
    )
    if (navActive) {
        for (c in 0 until 5) {
            val t = ((c + roadPhase) / 5f).coerceIn(0.10f, 0.76f)
            val cx = roadCenterX(t)
            val cy = roadY(t)
            val span = roadHalfWidth(t) * 0.18f
            val lift = 6f + 12f * t
            val chev = Path().apply {
                moveTo(cx - span, cy + lift * 0.5f)
                lineTo(cx, cy - lift * 0.5f)
                lineTo(cx + span, cy + lift * 0.5f)
            }
            drawPath(
                path = chev,
                color = Color.White.copy(alpha = (0.25f + 0.65f * t).coerceAtMost(0.88f)),
                style = Stroke(width = (2f + 2.5f * t), cap = StrokeCap.Round)
            )
        }
    }

    // 7. Projected Real Road Hazards & Real Convoy SUVs Ahead
    projectedObjects.forEach { obj ->
        // depthNorm 0 = close, 1 = horizon -> convert to screen t in [0.08..0.68]
        val t = (1f - obj.depthNorm).coerceIn(0.08f, 0.68f)
        val cx = roadCenterX(t) + roadHalfWidth(t) * obj.lateralNorm * 0.68f
        val cy = roadY(t)
        val scale = (0.35f + 0.85f * t)
        if (obj.isConvoy) {
            // Draw 3D companion Convoy SUV silhouette
            val cw = 46f * scale
            val ch = 26f * scale
            drawOval(
                color = Color.Black.copy(alpha = 0.45f),
                topLeft = Offset(cx - cw * 0.58f, cy - ch * 0.12f),
                size = Size(cw * 1.16f, ch * 0.42f)
            )
            drawRoundRect(
                color = obj.color.copy(alpha = 0.92f),
                topLeft = Offset(cx - cw * 0.5f, cy - ch),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(7f * scale, 7f * scale)
            )
            drawRoundRect(
                color = Color(0xFF0F172A).copy(alpha = 0.82f),
                topLeft = Offset(cx - cw * 0.36f, cy - ch * 0.86f),
                size = Size(cw * 0.72f, ch * 0.36f),
                cornerRadius = CornerRadius(4f * scale, 4f * scale)
            )
            // Taillights
            drawCircle(Color(0xFFEF4444), radius = 3.2f * scale, center = Offset(cx - cw * 0.36f, cy - ch * 0.32f))
            drawCircle(Color(0xFFEF4444), radius = 3.2f * scale, center = Offset(cx + cw * 0.36f, cy - ch * 0.32f))
        } else {
            // Draw pulsing road hazard ground beacon
            val r = 16f * scale
            drawOval(
                color = obj.color.copy(alpha = 0.28f),
                topLeft = Offset(cx - r * 1.5f, cy - r * 0.55f),
                size = Size(r * 3f, r * 1.1f)
            )
            drawOval(
                color = obj.color,
                topLeft = Offset(cx - r * 0.7f, cy - r * 0.28f),
                size = Size(r * 1.4f, r * 0.56f)
            )
            drawLine(
                color = obj.color,
                start = Offset(cx, cy),
                end = Offset(cx, cy - 22f * scale),
                strokeWidth = 2.6f * scale,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = obj.color,
                radius = 5.5f * scale,
                center = Offset(cx, cy - 24f * scale)
            )
        }
    }

    // 8. Night Volumetric LED Headlight Cones projecting forward from our Haval H9 SUV
    val carCenterX = w * 0.5f
    val carBottomY = h * 0.79f
    val carW = (w * 0.34f).coerceIn(96f, 168f)
    val carH = carW * 0.74f

    if (isNight) {
        val leftBeam = Path().apply {
            moveTo(carCenterX - carW * 0.36f, carBottomY - carH * 0.35f)
            lineTo(vanishX - w * 0.26f, horizonY + (h - horizonY) * 0.14f)
            lineTo(vanishX + w * 0.04f, horizonY + (h - horizonY) * 0.14f)
            lineTo(carCenterX - carW * 0.12f, carBottomY - carH * 0.35f)
            close()
        }
        val rightBeam = Path().apply {
            moveTo(carCenterX + carW * 0.12f, carBottomY - carH * 0.35f)
            lineTo(vanishX - w * 0.04f, horizonY + (h - horizonY) * 0.14f)
            lineTo(vanishX + w * 0.26f, horizonY + (h - horizonY) * 0.14f)
            lineTo(carCenterX + carW * 0.36f, carBottomY - carH * 0.35f)
            close()
        }
        val beamBrush = Brush.verticalGradient(
            colors = listOf(Color(0x00E0F2FE), Color(0x36E0F2FE)),
            startY = horizonY + (h - horizonY) * 0.14f,
            endY = carBottomY - carH * 0.35f
        )
        drawPath(leftBeam, brush = beamBrush)
        drawPath(rightBeam, brush = beamBrush)
    }

    // 9. Interactive 3D-Styled Haval H9 SUV (Rear-3/4 Tesla Perspective)
    drawHavalH9Suv(
        cx = carCenterX,
        bottomY = carBottomY,
        carW = carW,
        carH = carH,
        isNight = isNight,
        isBraking = isBraking,
        turnSignal = turnSignal,
        blinkerAlpha = blinkerAlpha
    )
}

private fun DrawScope.drawHavalH9Suv(
    cx: Float,
    bottomY: Float,
    carW: Float,
    carH: Float,
    isNight: Boolean,
    isBraking: Boolean,
    turnSignal: Int,
    blinkerAlpha: Float
) {
    val left = cx - carW * 0.5f
    val top = bottomY - carH

    // Ground cast shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.58f),
        topLeft = Offset(left - carW * 0.08f, bottomY - carH * 0.14f),
        size = Size(carW * 1.16f, carH * 0.28f)
    )

    // Crimson asphalt bounce glow when braking
    if (isBraking) {
        drawOval(
            color = Color(0xFFEF4444).copy(alpha = 0.34f),
            topLeft = Offset(left - carW * 0.12f, bottomY - carH * 0.10f),
            size = Size(carW * 1.24f, carH * 0.30f)
        )
    }

    // Wide SUV tires
    val tireW = carW * 0.18f
    val tireH = carH * 0.26f
    drawRoundRect(
        color = Color(0xFF090D14),
        topLeft = Offset(left + carW * 0.04f, bottomY - tireH * 0.85f),
        size = Size(tireW, tireH),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawRoundRect(
        color = Color(0xFF090D14),
        topLeft = Offset(left + carW * 0.78f, bottomY - tireH * 0.85f),
        size = Size(tireW, tireH),
        cornerRadius = CornerRadius(6f, 6f)
    )

    // Lower SUV Metallic Body (Pearl Silver / Pearl White Haval H9)
    val bodyBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFFF1F5F9), Color(0xFFCBD5E1), Color(0xFF94A3B8)),
        startY = top + carH * 0.25f,
        endY = bottomY - carH * 0.08f
    )
    drawRoundRect(
        brush = bodyBrush,
        topLeft = Offset(left, top + carH * 0.32f),
        size = Size(carW, carH * 0.58f),
        cornerRadius = CornerRadius(14f, 14f)
    )

    // Upper Cabin Trapezoid (Boxy 4x4 SUV Greenhouse)
    val cabinPath = Path().apply {
        moveTo(left + carW * 0.07f, top + carH * 0.40f)
        lineTo(left + carW * 0.14f, top + carH * 0.05f)
        lineTo(left + carW * 0.86f, top + carH * 0.05f)
        lineTo(left + carW * 0.93f, top + carH * 0.40f)
        close()
    }
    drawPath(
        path = cabinPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1)),
            startY = top,
            endY = top + carH * 0.42f
        )
    )

    // Roof rails (Signature Haval H9 4x4 look)
    drawLine(
        color = Color(0xFF475569),
        start = Offset(left + carW * 0.18f, top + carH * 0.05f),
        end = Offset(left + carW * 0.22f, top),
        strokeWidth = 3.5f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFF475569),
        start = Offset(left + carW * 0.82f, top + carH * 0.05f),
        end = Offset(left + carW * 0.78f, top),
        strokeWidth = 3.5f,
        cap = StrokeCap.Round
    )

    // Rear Tinted Windshield Glass
    val glassPath = Path().apply {
        moveTo(left + carW * 0.13f, top + carH * 0.38f)
        lineTo(left + carW * 0.18f, top + carH * 0.11f)
        lineTo(left + carW * 0.82f, top + carH * 0.11f)
        lineTo(left + carW * 0.87f, top + carH * 0.38f)
        close()
    }
    drawPath(
        path = glassPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B)),
            startY = top + carH * 0.11f,
            endY = top + carH * 0.38f
        )
    )

    // Rear Tailgate Spare-Cover / Center Accent (Haval H9 rear emblem detail)
    drawRoundRect(
        color = Color(0xFF64748B).copy(alpha = 0.25f),
        topLeft = Offset(cx - carW * 0.16f, top + carH * 0.46f),
        size = Size(carW * 0.32f, carH * 0.24f),
        cornerRadius = CornerRadius(10f, 10f)
    )

    // Dark Rear Bumper & Skid Plate
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(left + carW * 0.02f, bottomY - carH * 0.22f),
        size = Size(carW * 0.96f, carH * 0.14f),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset(cx - carW * 0.22f, bottomY - carH * 0.16f),
        size = Size(carW * 0.44f, carH * 0.06f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // Reactive LED Vertical SUV Taillights + Third Brake Light
    val tailAlpha = when {
        isBraking -> 1f
        isNight -> 0.85f
        else -> 0.55f
    }
    val tailColor = if (isBraking) Color(0xFFFF1E38) else Color(0xFFDC2626)
    val lightW = carW * 0.095f
    val lightH = carH * 0.27f

    // Glow halo when braking or night driving
    if (isBraking || isNight) {
        val glowAlpha = if (isBraking) 0.55f else 0.25f
        drawCircle(
            color = tailColor.copy(alpha = glowAlpha),
            radius = carW * 0.14f,
            center = Offset(left + carW * 0.09f, top + carH * 0.54f)
        )
        drawCircle(
            color = tailColor.copy(alpha = glowAlpha),
            radius = carW * 0.14f,
            center = Offset(left + carW * 0.91f, top + carH * 0.54f)
        )
    }

    drawRoundRect(
        color = tailColor.copy(alpha = tailAlpha),
        topLeft = Offset(left + carW * 0.045f, top + carH * 0.40f),
        size = Size(lightW, lightH),
        cornerRadius = CornerRadius(5f, 5f)
    )
    drawRoundRect(
        color = tailColor.copy(alpha = tailAlpha),
        topLeft = Offset(left + carW * 0.955f - lightW, top + carH * 0.40f),
        size = Size(lightW, lightH),
        cornerRadius = CornerRadius(5f, 5f)
    )

    // High-mounted 3rd LED brake strip above rear glass
    if (isBraking) {
        drawRoundRect(
            color = Color(0xFFFF2A40),
            topLeft = Offset(cx - carW * 0.16f, top + carH * 0.065f),
            size = Size(carW * 0.32f, carH * 0.036f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }

    // Animated Amber Turn Signal Indicator (Left or Right)
    if (turnSignal != 0) {
        val amber = Color(0xFFF59E0B)
        val bx = if (turnSignal < 0) left + carW * 0.085f else left + carW * 0.915f
        val by = top + carH * 0.65f
        drawCircle(
            color = amber.copy(alpha = blinkerAlpha * 0.55f),
            radius = carW * 0.15f,
            center = Offset(bx, by)
        )
        drawCircle(
            color = amber.copy(alpha = blinkerAlpha),
            radius = carW * 0.055f,
            center = Offset(bx, by)
        )
    }
}
