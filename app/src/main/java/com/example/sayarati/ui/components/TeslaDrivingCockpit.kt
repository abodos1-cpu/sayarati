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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.ConvoyMemberDoc
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.TrafficSeverity
import com.example.sayarati.service.DashcamCatalog
import com.example.sayarati.service.DashcamConfig
import com.example.sayarati.service.DashcamSourceMode
import com.example.sayarati.service.DashcamViewStyle
import com.example.sayarati.service.DetectedRoadVehicle
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.viewmodel.NavUiState
import com.example.sayarati.ui.viewmodel.SpeedUiState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class ProjectedRoadObject(
    val id: String,
    val label: String,
    val distanceM: Int,
    val lateralNorm: Float, // -1f = far left lane, 0f = center lane, +1f = far right lane
    val depthNorm: Float,   // 0f = right ahead of bumper, 1f = horizon
    val color: Color,
    val isConvoy: Boolean,
    val isDetectedVehicle: Boolean = false
)

/**
 * Pure geometry & telemetry math for the Tesla 3D Virtual Driving Cockpit.
 */
object TeslaCockpitMath {
    fun shortestAngleDeltaDeg(fromDeg: Double, toDeg: Double): Double {
        var d = (toDeg - fromDeg) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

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

    fun detectTurnSignal(stepText: String?, stepIcon: String?, distMeters: Double?): Int {
        if (distMeters == null || distMeters < 0.0 || distMeters > 350.0) return 0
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

    fun detectBraking(prevSpeedKmh: Int, curSpeedKmh: Int): Boolean {
        val drop = prevSpeedKmh - curSpeedKmh
        return drop >= 4 || (prevSpeedKmh >= 3 && curSpeedKmh == 0)
    }

    fun roadCyclesPerSecond(speedKmh: Int): Float =
        if (speedKmh <= 1) 0f else (0.45f + speedKmh * 0.042f).coerceAtMost(6.0f)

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

/**
 * Redesigned Tesla FSD-Style Full-Screen / Split-Screen Driving Vision Cockpit:
 * - Realistic 3D highway & Live Dashcam AR feed with floating holographic turn chevrons (`>>>>` / `<<<<`)
 *   and glowing electric-blue Autopilot path carpet.
 * - Translucent, non-obstructive floating HUD telemetry (P R N D, Speed, Speed Limit, Turn Sign).
 * - Smoked frosted-glass floating bottom cards (Map, Quick Advisor/Dashcam, Trip ETA) + sleek translucent taskbar.
 */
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
    dashcamConfig: DashcamConfig = DashcamConfig(),
    onOpenDashcamSetup: () -> Unit = {},
    onUpdateDashcamConfig: (DashcamConfig) -> Unit = {},
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onVoiceAdvisor: () -> Unit = {},
    onStopNavigation: () -> Unit = {},
    onToggleDayNight: () -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onFindCar: () -> Unit = {},
    onOpenMoreTools: () -> Unit = {},
    onOpenLayoutStudio: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Optional interactive turn-chevron preview toggle when idle (0 = off, +1 = right >>>>, -1 = left <<<<)
    var demoTurnDir by remember { mutableIntStateOf(0) }

    val rawCurveBias = remember(myLat, myLng, headingDeg, nav.route, demoTurnDir) {
        val la = myLat
        val lo = myLng
        val pts = nav.route?.pts
        when {
            la != null && lo != null && !pts.isNullOrEmpty() ->
                TeslaCockpitMath.computeRoadCurveBias(la, lo, headingDeg, pts)
            demoTurnDir != 0 -> demoTurnDir * 0.45f
            else -> 0f
        }
    }
    val curveBias by animateFloatAsState(
        targetValue = rawCurveBias,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "tesla_curve_bias"
    )

    val turnSignal = remember(nav.active, nav.next, nav.toNext, demoTurnDir) {
        when {
            nav.active -> TeslaCockpitMath.detectTurnSignal(nav.next?.text, nav.next?.icon, nav.toNext)
            else -> demoTurnDir
        }
    }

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

    // 60 FPS road scroll synchronized strictly to real GPS speed (0 when parked!)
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

    // Continuous neon wave animation for floating holographic turn chevrons (`>>>>` / `<<<<`) & blinker
    val infinite = rememberInfiniteTransition(label = "tesla_fsd_signals")
    val blinkerAlpha by infinite.animateFloat(
        initialValue = 0.20f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "blinker_alpha"
    )
    val chevronWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_150, easing = LinearEasing), RepeatMode.Restart),
        label = "chevron_wave"
    )

    val navRibbonColor = remember(nav.route?.overallTrafficSeverity) {
        when (nav.route?.overallTrafficSeverity) {
            TrafficSeverity.MODERATE -> Color(0xFFFACC15)
            TrafficSeverity.HEAVY -> Color(0xFFEF4444)
            TrafficSeverity.SEVERE -> Color(0xFFDC2626)
            else -> Color(0xFF2589FF) // Iconic Tesla FSD Electric Blue
        }
    }

    var detectedVehicles by remember { mutableStateOf<List<DetectedRoadVehicle>>(emptyList()) }
    var dashcamFeedStatus by remember { mutableStateOf(DashcamFeedStatus.IDLE) }
    var dashcamStatusText by remember { mutableStateOf("") }
    val cameraEnabled = dashcamConfig.source != DashcamSourceMode.VIRTUAL_ONLY
    val isArOverlayActive = cameraEnabled && dashcamConfig.viewStyle == DashcamViewStyle.AR_OVERLAY
    val activePreset = remember(dashcamConfig.modelId) { DashcamCatalog.presetById(dashcamConfig.modelId) }

    val combined3dObjects = remember(projectedObjects, detectedVehicles) {
        if (detectedVehicles.isEmpty()) projectedObjects
        else {
            val visionObjs = detectedVehicles.map { v ->
                ProjectedRoadObject(
                    id = v.id,
                    label = v.label,
                    distanceM = v.distanceM,
                    lateralNorm = v.lateralNorm,
                    depthNorm = v.depthNorm,
                    color = if (v.closeWarning) SayRed else Color(0xFFE2E8F0),
                    isConvoy = false,
                    isDetectedVehicle = true
                )
            }
            (projectedObjects + visionObjs).sortedByDescending { it.depthNorm }.take(9)
        }
    }

    val activeGear = if (speedKmh >= 2) "D" else "P"
    val frostedGlassBg = Color(0x8E0D1118)
    val frostedBorder = Color(0x38FFFFFF)
    val softShadow = Shadow(color = Color(0xCC000000), offset = Offset(0f, 2f), blurRadius = 8f)

    Surface(
        shape = if (isFullScreen) RoundedCornerShape(0.dp) else RoundedCornerShape(22.dp),
        color = Color(0xFF070C14),
        border = if (isFullScreen) null else BorderStroke(1.dp, Color(0x38FFFFFF)),
        shadowElevation = if (isFullScreen) 0.dp else 12.dp,
        modifier = modifier.testTag("tesla_3d_cockpit_panel")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // ================= LAYER 1: FULL-BLEED LIVE AR CAMERA OR PHOTOREALISTIC TESLA 3D SCENE =================
            if (isArOverlayActive) {
                DashcamLiveFeedLayer(
                    config = dashcamConfig,
                    onVehiclesDetected = { detectedVehicles = it },
                    onStatusChanged = { st, msg ->
                        dashcamFeedStatus = st
                        dashcamStatusText = msg
                    },
                    onOpenSetup = onOpenDashcamSetup,
                    onSwitchToDeviceCamera = {
                        onUpdateDashcamConfig(dashcamConfig.copy(source = DashcamSourceMode.DEVICE_CAMERA))
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTeslaFsdArOverlay(
                        roadPhase = roadPhase,
                        chevronWave = chevronWave,
                        curveBias = curveBias,
                        navActive = nav.active || demoTurnDir != 0,
                        turnSignal = turnSignal,
                        navRibbonColor = navRibbonColor,
                        detectedVehicles = detectedVehicles,
                        pulseAlpha = blinkerAlpha
                    )
                }
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTeslaFsdVirtualScene(
                        roadPhase = roadPhase,
                        chevronWave = chevronWave,
                        curveBias = curveBias,
                        isNight = isNight,
                        isSunset = isSunset,
                        navActive = nav.active || demoTurnDir != 0,
                        navRibbonColor = navRibbonColor,
                        isBraking = isBraking,
                        turnSignal = turnSignal,
                        blinkerAlpha = blinkerAlpha,
                        projectedObjects = combined3dObjects
                    )
                }
                if (cameraEnabled) {
                    if (dashcamConfig.showMiniPipIn3d) {
                        Surface(
                            onClick = { onUpdateDashcamConfig(dashcamConfig.copy(viewStyle = DashcamViewStyle.AR_OVERLAY)) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF060B14),
                            border = BorderStroke(1.2.dp, if (dashcamFeedStatus == DashcamFeedStatus.LIVE) SayGreen else frostedBorder),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .let { if (isFullScreen) it.statusBarsPadding() else it }
                                .padding(top = 66.dp, end = 12.dp)
                                .size(width = 120.dp, height = 70.dp)
                                .testTag("tesla_dashcam_pip")
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                DashcamLiveFeedLayer(
                                    config = dashcamConfig,
                                    onVehiclesDetected = { detectedVehicles = it },
                                    onStatusChanged = { st, msg ->
                                        dashcamFeedStatus = st
                                        dashcamStatusText = msg
                                    },
                                    onOpenSetup = onOpenDashcamSetup,
                                    onSwitchToDeviceCamera = {
                                        onUpdateDashcamConfig(dashcamConfig.copy(source = DashcamSourceMode.DEVICE_CAMERA))
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                                    color = Color(0xAA070D19),
                                    modifier = Modifier.align(Alignment.TopStart)
                                ) {
                                    Text(
                                        text = if (dashcamFeedStatus == DashcamFeedStatus.LIVE) "LIVE" else "CAM",
                                        color = if (dashcamFeedStatus == DashcamFeedStatus.LIVE) SayGreen else SayAmber,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.align(Alignment.TopEnd).size(56.dp, 32.dp).alpha(0.01f)) {
                            DashcamLiveFeedLayer(
                                config = dashcamConfig,
                                onVehiclesDetected = { detectedVehicles = it },
                                onStatusChanged = { st, msg ->
                                    dashcamFeedStatus = st
                                    dashcamStatusText = msg
                                },
                                onOpenSetup = onOpenDashcamSetup,
                                onSwitchToDeviceCamera = {
                                    onUpdateDashcamConfig(dashcamConfig.copy(source = DashcamSourceMode.DEVICE_CAMERA))
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // ================= LAYER 2: TRANSLUCENT FLOATING TESLA HUD (TOP-START TELEMETRY — ZERO HEAVY BOXES!) =================
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .let { if (isFullScreen) it.statusBarsPadding() else it }
                    .padding(start = 14.dp, top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Row 1: P R N D gear strip + glowing green turn signal indicator (matching Photo 1!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("P", "R", "N", "D").forEach { g ->
                            Text(
                                text = g,
                                style = TextStyle(
                                    color = if (g == activeGear) Color.White else Color.White.copy(alpha = 0.38f),
                                    fontSize = 12.sp,
                                    fontWeight = if (g == activeGear) FontWeight.Black else FontWeight.Medium,
                                    shadow = softShadow
                                )
                            )
                        }
                    }
                    if (turnSignal != 0) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "إشارة الانعطاف",
                            tint = Color(0xFF22C55E).copy(alpha = blinkerAlpha),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Row 2: Crisp Floating Speedometer + Side-by-Side Turn Direction Banner (exact match to Photo 1!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = speedKmh.toString(),
                            style = TextStyle(
                                color = if (speedState.over) Color(0xFFF87171) else Color.White,
                                fontSize = if (isFullScreen) 48.sp else 38.sp,
                                lineHeight = if (isFullScreen) 48.sp else 38.sp,
                                fontWeight = FontWeight.Light,
                                shadow = softShadow
                            )
                        )
                        Text(
                            text = "كم/س",
                            style = TextStyle(
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = softShadow
                            )
                        )
                    }

                    // Clean floating Turn-by-Turn instruction right beside speedometer (or demo turn label)
                    if (nav.active && nav.next != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.widthIn(max = 220.dp)
                        ) {
                            Text(
                                text = nav.next.icon.ifBlank { "↱" },
                                style = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, shadow = softShadow)
                            )
                            Column {
                                Text(
                                    text = if (nav.toNext < 35.0) "الآن" else GeoMath.fmtDist(nav.toNext),
                                    style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, shadow = softShadow)
                                )
                                Text(
                                    text = nav.next.text,
                                    style = TextStyle(color = Color.White.copy(alpha = 0.88f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, shadow = softShadow),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (demoTurnDir != 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (demoTurnDir > 0) "↱" else "↰",
                                style = TextStyle(color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, shadow = softShadow)
                            )
                            Column {
                                Text(
                                    text = "الآن • معاينة منعطف",
                                    style = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, shadow = softShadow)
                                )
                                Text(
                                    text = if (demoTurnDir > 0) "انعطف يميناً" else "انعطف يساراً",
                                    style = TextStyle(color = Color(0xFFBAE6FD), fontSize = 11.sp, fontWeight = FontWeight.Bold, shadow = softShadow)
                                )
                            }
                        }
                    }
                }

                // Row 3: Translucent Autopilot Mode Text + Crisp White Speed Limit Sign (matching Photo 1!)
                Text(
                    text = if (isArOverlayActive) "الواقع المعزز • ${activePreset.brand}" else "القيادة الذكية • ${carLabel.ifBlank { "سيارتي" }}",
                    style = TextStyle(
                        color = Color(0xFF60A5FA),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = softShadow
                    )
                )

                val shownLimit = speedState.limit ?: 120
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(2.dp, Color(0xFF1E293B)),
                    modifier = Modifier.size(width = 36.dp, height = 40.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("حد", color = Color(0xFF334155), fontSize = 7.5.sp, fontWeight = FontWeight.Black, lineHeight = 8.sp)
                        Text(shownLimit.toString(), color = Color(0xFF0F172A), fontSize = 13.5.sp, fontWeight = FontWeight.Black, lineHeight = 14.sp)
                    }
                }
            }

            // ================= LAYER 3: ULTRA-CLEAN TRANSLUCENT TOP-END UTILITY CONTROLS =================
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .let { if (isFullScreen) it.statusBarsPadding() else it }
                    .padding(end = 12.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Quick Turn-Chevron Preview Toggle when not actively navigating
                if (!nav.active) {
                    Surface(
                        onClick = {
                            demoTurnDir = when (demoTurnDir) {
                                0 -> 1
                                1 -> -1
                                else -> 0
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (demoTurnDir != 0) Color(0xCC0284C7) else frostedGlassBg,
                        border = BorderStroke(1.dp, if (demoTurnDir != 0) Color(0xFF7DD3FC) else frostedBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tesla_demo_turn_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.TurnRight, contentDescription = "معاينة علامات المنعطف", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = when (demoTurnDir) {
                                    1 -> "يمين ≫"
                                    -1 -> "≪ يسار"
                                    else -> "منعطف"
                                },
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (cameraEnabled) {
                    Surface(
                        onClick = {
                            val nextStyle = if (isArOverlayActive) DashcamViewStyle.TESLA_3D_VISION else DashcamViewStyle.AR_OVERLAY
                            onUpdateDashcamConfig(dashcamConfig.copy(viewStyle = nextStyle))
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (isArOverlayActive) Color(0xCC0284C7) else frostedGlassBg,
                        border = BorderStroke(1.dp, if (isArOverlayActive) Color(0xFF7DD3FC) else frostedBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tesla_ar_toggle_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 11.dp)) {
                            Text(if (isArOverlayActive) "AR" else "3D", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                // Built-in Dashcam App Button (48.dp)
                Surface(
                    shape = CircleShape,
                    color = if (cameraEnabled && dashcamFeedStatus == DashcamFeedStatus.LIVE) Color(0xCC064E3B) else frostedGlassBg,
                    border = BorderStroke(1.dp, if (cameraEnabled && dashcamFeedStatus == DashcamFeedStatus.LIVE) SayGreen else frostedBorder)
                ) {
                    IconButton(onClick = onOpenDashcamSetup, modifier = Modifier.testTag("tesla_dashcam_btn")) {
                        Icon(
                            Icons.Filled.Videocam,
                            contentDescription = "تطبيق الداش كام المدمج",
                            tint = if (cameraEnabled && dashcamFeedStatus == DashcamFeedStatus.LIVE) SayGreen else Color(0xFF7DD3FC),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Full-screen / Split Toggle Button (48.dp)
                Surface(
                    shape = CircleShape,
                    color = frostedGlassBg,
                    border = BorderStroke(1.dp, frostedBorder)
                ) {
                    IconButton(onClick = onToggleFullScreen, modifier = Modifier.testTag("tesla_fullscreen_toggle_btn")) {
                        Icon(
                            if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = if (isFullScreen) "عرض مقسّم مع الخريطة" else "ملء الشاشة",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Close Tesla Mode Button (48.dp)
                Surface(
                    shape = CircleShape,
                    color = frostedGlassBg,
                    border = BorderStroke(1.dp, frostedBorder)
                ) {
                    IconButton(onClick = onExitTeslaMode, modifier = Modifier.testTag("tesla_exit_btn")) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق وضع تسلا", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // ================= LAYER 4: DETECTED VEHICLES / HAZARDS PILLS (SUBTLE FROSTED) =================
            val alertPills = remember(projectedObjects, detectedVehicles) {
                val closeCar = detectedVehicles.take(1).map { v ->
                    ProjectedRoadObject(
                        id = v.id, label = v.label, distanceM = v.distanceM,
                        lateralNorm = v.lateralNorm, depthNorm = v.depthNorm,
                        color = if (v.closeWarning) SayRed else Color(0xFF38BDF8),
                        isConvoy = false, isDetectedVehicle = true
                    )
                }
                (closeCar + projectedObjects).take(2)
            }
            if (alertPills.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .let { if (isFullScreen) it.statusBarsPadding() else it }
                        .padding(top = 64.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    alertPills.forEach { obj ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = frostedGlassBg,
                            border = BorderStroke(1.dp, obj.color.copy(alpha = 0.75f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        obj.isConvoy -> Icons.Filled.Groups
                                        obj.isDetectedVehicle -> Icons.Filled.DirectionsCar
                                        else -> Icons.Filled.Warning
                                    },
                                    contentDescription = obj.label,
                                    tint = obj.color,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${obj.label} • ${GeoMath.fmtDist(obj.distanceM.toDouble())}",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // ================= LAYER 5: FLOATING TRANSLUCENT TESLA BOTTOM CARDS & ULTRA-SLIM TASKBAR (MATCHING PHOTO 1!) =================
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .let { if (isFullScreen) it.navigationBarsPadding() else it },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Row of Sleek Smoked-Glass Floating Cards over the bottom of the road
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // 1. Bottom-Start Translucent "الخريطة" + Day/Night Pills (just like Photo 1's "Map" + Moon!)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = onExitTeslaMode,
                            shape = RoundedCornerShape(14.dp),
                            color = frostedGlassBg,
                            border = BorderStroke(0.9.dp, frostedBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tesla_map_pill_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = "الخريطة", tint = SayAccent, modifier = Modifier.size(17.dp))
                                Text("الخريطة", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (isFullScreen) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = frostedGlassBg,
                                border = BorderStroke(0.9.dp, frostedBorder)
                            ) {
                                IconButton(onClick = onToggleDayNight, modifier = Modifier.testTag("tesla_theme_pill_btn")) {
                                    Icon(
                                        imageVector = if (isNight) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                        contentDescription = "تبديل النهاري والليلي",
                                        tint = Color(0xFFFDE68A),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. Center Frosted Quick Control Card (Voice Advisor + Dashcam Gallery + Search — replaces empty media card!)
                    if (isFullScreen) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = frostedGlassBg,
                            border = BorderStroke(0.9.dp, frostedBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("tesla_frosted_quick_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconButton(onClick = onVoiceAdvisor, modifier = Modifier.testTag("tesla_card_voice_btn")) {
                                        Icon(Icons.Filled.Mic, contentDescription = "المستشار الصوتي", tint = SayAccent, modifier = Modifier.size(19.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (dashcamStatusText.isNotBlank()) dashcamStatusText else "مستشار سيارتي والداش كام",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${activePreset.brand} • اضغط للمعرض أو البحث",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onOpenDashcamSetup, modifier = Modifier.testTag("tesla_card_gallery_btn")) {
                                        Icon(Icons.Filled.PhotoLibrary, contentDescription = "معرض الداش كام", tint = Color(0xFF7DD3FC), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("tesla_card_search_btn")) {
                                        Icon(Icons.Filled.Search, contentDescription = "بحث عن وجهة", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    // 3. Bottom-End Frosted Trip ETA Card (exact match to Photo 1's right-side ETA / End Trip card!)
                    Surface(
                        onClick = { if (nav.active) onStopNavigation() else onOpenSearch() },
                        shape = RoundedCornerShape(16.dp),
                        color = frostedGlassBg,
                        border = BorderStroke(0.9.dp, if (nav.active) navRibbonColor.copy(alpha = 0.65f) else frostedBorder),
                        modifier = Modifier
                            .then(if (isFullScreen) Modifier.widthIn(min = 165.dp, max = 235.dp) else Modifier.weight(1f))
                            .heightIn(min = 52.dp)
                            .testTag("tesla_frosted_trip_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (nav.active) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = nav.etaClock.ifBlank { "جاري التوجيه" },
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        text = GeoMath.fmtDist(nav.remaining),
                                        color = Color(0xFF93C5FD),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = nav.dest?.name.orEmpty().ifBlank { "الوجهة الحالية" },
                                    color = Color.White.copy(alpha = 0.80f),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "إنهاء الرحلة",
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            } else {
                                Text(
                                    text = "إلى أين؟ ابحث عن وجهة",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (detectedVehicles.isNotEmpty()) {
                                        "رصد حي: ${detectedVehicles.size} مركبة أمامك"
                                    } else {
                                        "اضغط لتحديد المسار وتفعيل علامات المنعطف"
                                    },
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Ultra-Slim Translucent Tesla Bottom Taskbar Dock (in Full-Screen mode — exact match to Photo 1!)
                if (isFullScreen) {
                    Surface(
                        color = Color(0xB8080C14),
                        border = BorderStroke(0.6.dp, Color(0x28FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tesla_translucent_taskbar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TeslaDockIconBtn(Icons.Filled.Add, "تكبير", Color.White, onZoomIn, "tesla_dock_zoom_in")
                            TeslaDockIconBtn(Icons.Filled.Remove, "تصغير", Color.White, onZoomOut, "tesla_dock_zoom_out")
                            TeslaDockIconBtn(Icons.Filled.Map, "الخريطة", SayBlue, onExitTeslaMode, "tesla_dock_map")
                            TeslaDockIconBtn(
                                Icons.Filled.Videocam,
                                "تطبيق الداش كام",
                                if (dashcamFeedStatus == DashcamFeedStatus.LIVE) SayGreen else Color(0xFF38BDF8),
                                onOpenDashcamSetup,
                                "tesla_dock_dashcam"
                            )
                            TeslaDockIconBtn(Icons.Filled.Mic, "المستشار الصوتي", SayAccent, onVoiceAdvisor, "tesla_dock_voice")
                            TeslaDockIconBtn(Icons.Filled.DirectionsCar, "وين سيارتي", Color(0xFF34D399), onFindCar, "tesla_dock_find_car")
                            TeslaDockIconBtn(Icons.Filled.Style, "الواجهات", Color(0xFFC084FC), onOpenLayoutStudio, "tesla_dock_layouts")
                            TeslaDockIconBtn(Icons.Filled.Apps, "المزيد", Color(0xFFCBD5E1), onOpenMoreTools, "tesla_dock_more")
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun TeslaDockIconBtn(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    tag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}
