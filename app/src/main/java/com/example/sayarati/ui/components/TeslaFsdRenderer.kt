package com.example.sayarati.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.sayarati.service.DetectedRoadVehicle
import com.example.sayarati.ui.theme.SayRed
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * High-realism Tesla FSD-inspired 3D Road & AR Guidance Canvas Renderer:
 * - Atmospheric horizon with layered misty evergreen/desert ridge silhouettes
 * - Shaded realistic asphalt road with yellow/red curb edging, crisp lane dividers, and yellow intersection stop bar
 * - Iconic glowing electric-blue Autopilot Path Carpet with animated internal guidance arrow
 * - Floating holographic neon-white/cyan Turn Chevrons (`>>>>` right / `<<<<` left) hovering above intersections & curves
 * - Realistic 3D rear-elevated ego SUV (with LED taillight bar, turn blinkers, rear glass sheen & shadow)
 *   plus 3D surrounding detected vehicles & ADAS corner brackets
 */
internal fun DrawScope.drawTeslaFsdArOverlay(
    roadPhase: Float,
    chevronWave: Float,
    curveBias: Float,
    navActive: Boolean,
    turnSignal: Int,
    navRibbonColor: Color,
    detectedVehicles: List<DetectedRoadVehicle>,
    pulseAlpha: Float
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.43f

    // Whisper-soft top & bottom contrast scrims (transparent — never obstructs street view!)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0x6E060A12), Color.Transparent),
            startY = 0f,
            endY = h * 0.24f
        ),
        topLeft = Offset.Zero,
        size = Size(w, h * 0.24f)
    )
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0x88060A12)),
            startY = h * 0.74f,
            endY = h
        ),
        topLeft = Offset(0f, h * 0.74f),
        size = Size(w, h * 0.26f)
    )

    fun arCenterX(t: Float): Float {
        val inv = 1f - t
        return w * 0.5f + curveBias * w * 0.26f * inv * inv
    }

    fun arHalfW(t: Float): Float = w * (0.042f + 0.34f * t.pow(1.32f))
    fun arY(t: Float): Float = horizonY + (h - horizonY) * t.pow(1.40f)

    // 1. Glowing Electric-Blue Autopilot Path Carpet projected onto the real road
    drawAutopilotBlueCarpet(
        centerX = ::arCenterX,
        halfW = ::arHalfW,
        roadY = ::arY,
        roadPhase = roadPhase,
        navActive = navActive,
        ribbonColor = navRibbonColor,
        horizonY = horizonY,
        bottomY = h * 0.88f,
        tStart = 0.10f,
        tEnd = 0.84f,
        widthFactor = if (navActive) 0.48f else 0.28f
    )

    // 2. Iconic Floating Holographic Turn Chevrons (>>>> or <<<<) at upcoming turns / curves!
    val effectiveTurnDir = resolveChevronDirection(turnSignal, curveBias)
    if (effectiveTurnDir != 0) {
        val chevAnchorX = (w * 0.5f + effectiveTurnDir * w * 0.04f + curveBias * w * 0.14f)
            .coerceIn(w * 0.28f, w * 0.72f)
        val chevAnchorY = horizonY * 0.86f
        drawTeslaHolographicTurnChevrons(
            center = Offset(chevAnchorX, chevAnchorY),
            direction = effectiveTurnDir,
            scale = (minOf(w, h) / 420f).coerceIn(0.65f, 1.45f),
            wavePhase = chevronWave
        )
    }

    // 3. Sleek Tesla ADAS Corner Brackets around real AI-detected vehicles
    detectedVehicles.forEach { v ->
        val left = v.leftNorm * w
        val top = v.topNorm * h
        val right = v.rightNorm * w
        val bottom = v.bottomNorm * h
        val bw = (right - left).coerceAtLeast(24f)
        val bh = (bottom - top).coerceAtLeast(20f)
        val corner = (minOf(bw, bh) * 0.24f).coerceIn(10f, 26f)
        val boxColor = if (v.closeWarning) {
            SayRed.copy(alpha = 0.65f + 0.35f * pulseAlpha)
        } else {
            Color(0xFF38BDF8).copy(alpha = 0.92f)
        }
        val stroke = if (v.closeWarning) 4.0f else 2.8f

        drawRoundRect(
            color = boxColor.copy(alpha = if (v.closeWarning) 0.15f else 0.07f),
            topLeft = Offset(left, top),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(8f, 8f)
        )
        drawLine(boxColor, Offset(left, top), Offset(left + corner, top), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(left, top), Offset(left, top + corner), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(right, top), Offset(right - corner, top), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(right, top), Offset(right, top + corner), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(left, bottom), Offset(left + corner, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(left, bottom), Offset(left, bottom - corner), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(right, bottom), Offset(right - corner, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(boxColor, Offset(right, bottom), Offset(right, bottom - corner), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

internal fun DrawScope.drawTeslaFsdVirtualScene(
    roadPhase: Float,
    chevronWave: Float,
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
    val horizonY = h * 0.36f
    val effectiveTurnDir = resolveChevronDirection(turnSignal, curveBias)
    val effectiveCurve = if (abs(curveBias) < 0.05f && effectiveTurnDir != 0) {
        effectiveTurnDir * 0.38f
    } else {
        curveBias
    }

    // 1. Photorealistic Atmospheric Sky & Misty Horizon
    val skyColors = when {
        isNight -> listOf(Color(0xFF060B14), Color(0xFF101C30), Color(0xFF1B2B45))
        isSunset -> listOf(Color(0xFF28263F), Color(0xFF7B4457), Color(0xFFCA8356))
        else -> listOf(Color(0xFF7E8A97), Color(0xFFAAB4BE), Color(0xFFCFD6DC)) // Overcast realistic daylight matching reference!
    }
    drawRect(
        brush = Brush.verticalGradient(colors = skyColors, startY = 0f, endY = horizonY + 14f),
        topLeft = Offset.Zero,
        size = Size(w, horizonY + 14f)
    )

    // Distant Layered Horizon Hills & Soft Evergreen/Terrain Silhouettes
    drawHorizonSilhouette(w, horizonY, isNight, isSunset)

    // 2. Surrounding Terrain Ground Plane (soft realistic earth/concrete shoulder)
    val terrainColors = when {
        isNight -> listOf(Color(0xFF0D141F), Color(0xFF131C2B), Color(0xFF182233))
        isSunset -> listOf(Color(0xFF312E34), Color(0xFF3E3839), Color(0xFF2F2D32))
        else -> listOf(Color(0xFF535D54), Color(0xFF646C61), Color(0xFF4A524C))
    }
    drawRect(
        brush = Brush.verticalGradient(colors = terrainColors, startY = horizonY, endY = h),
        topLeft = Offset(0f, horizonY),
        size = Size(w, h - horizonY)
    )

    // Perspective projection helpers
    fun roadCenterX(t: Float): Float {
        val inv = 1f - t
        return w * 0.5f + effectiveCurve * w * 0.26f * inv * inv
    }

    fun roadHalfWidth(t: Float): Float = w * (0.045f + 0.44f * t.pow(1.26f))
    fun roadY(t: Float): Float = horizonY + (h - horizonY) * t.pow(1.52f)

    // 3. Cross-Road Intersection Strip at horizon when approaching a turn (just like Photo 1!)
    if (effectiveTurnDir != 0) {
        val crossYTop = roadY(0.08f)
        val crossYBot = roadY(0.24f)
        drawRect(
            brush = Brush.verticalGradient(
                colors = if (isNight) listOf(Color(0xFF1E293B), Color(0xFF273449)) else listOf(Color(0xFF494F57), Color(0xFF5A616A)),
                startY = crossYTop,
                endY = crossYBot
            ),
            topLeft = Offset(0f, crossYTop),
            size = Size(w, crossYBot - crossYTop)
        )
        // Subtle intersection lane line
        drawLine(
            color = Color.White.copy(alpha = 0.45f),
            start = Offset(0f, (crossYTop + crossYBot) * 0.5f),
            end = Offset(w, (crossYTop + crossYBot) * 0.5f),
            strokeWidth = 2f
        )
    }

    val samples = 26

    // 4. Outer Concrete Sidewalk + Iconic Red/Yellow Curb Border (matching Photo 1's crisp realism!)
    fun buildBandPath(innerMult: Float, outerMult: Float, sideSign: Float): Path = Path().apply {
        moveTo(roadCenterX(0.03f) + sideSign * roadHalfWidth(0.03f) * innerMult, roadY(0.03f))
        for (i in 1..samples) {
            val t = 0.03f + 0.97f * (i / samples.toFloat())
            lineTo(roadCenterX(t) + sideSign * roadHalfWidth(t) * innerMult, roadY(t))
        }
        for (i in samples downTo 0) {
            val t = 0.03f + 0.97f * (i / samples.toFloat())
            lineTo(roadCenterX(t) + sideSign * roadHalfWidth(t) * outerMult, roadY(t))
        }
        close()
    }

    val sidewalkColor = if (isNight) Color(0xFF253042) else Color(0xFFB5A482)
    val curbAccentColor = if (isNight) Color(0xFF991B1B).copy(alpha = 0.72f) else Color(0xFFD14B3A)
    drawPath(buildBandPath(1.04f, 1.24f, -1f), color = sidewalkColor)
    drawPath(buildBandPath(1.04f, 1.24f, 1f), color = sidewalkColor)
    drawPath(buildBandPath(1.0f, 1.05f, -1f), color = curbAccentColor)
    drawPath(buildBandPath(1.0f, 1.05f, 1f), color = curbAccentColor)

    // 5. Realistic Shaded Asphalt Highway Surface
    val roadPath = Path().apply {
        moveTo(roadCenterX(0.02f) - roadHalfWidth(0.02f), roadY(0.02f))
        for (i in 1..samples) {
            val t = 0.02f + 0.98f * (i / samples.toFloat())
            lineTo(roadCenterX(t) - roadHalfWidth(t), roadY(t))
        }
        for (i in samples downTo 0) {
            val t = 0.02f + 0.98f * (i / samples.toFloat())
            lineTo(roadCenterX(t) + roadHalfWidth(t), roadY(t))
        }
        close()
    }
    drawPath(
        path = roadPath,
        brush = Brush.verticalGradient(
            colors = if (isNight) {
                listOf(Color(0xFF151E2E), Color(0xFF1F2B40), Color(0xFF26344D))
            } else {
                listOf(Color(0xFF474E56), Color(0xFF565D66), Color(0xFF3E444D))
            },
            startY = horizonY,
            endY = h
        )
    )

    // Subtle specular asphalt center sheen (makes the road look wet/glossy & realistic like Photo 1 & 2!)
    val sheenPath = Path().apply {
        moveTo(roadCenterX(0.05f) - roadHalfWidth(0.05f) * 0.45f, roadY(0.05f))
        for (i in 1..samples) {
            val t = 0.05f + 0.95f * (i / samples.toFloat())
            lineTo(roadCenterX(t) - roadHalfWidth(t) * 0.45f, roadY(t))
        }
        for (i in samples downTo 0) {
            val t = 0.05f + 0.95f * (i / samples.toFloat())
            lineTo(roadCenterX(t) + roadHalfWidth(t) * 0.45f, roadY(t))
        }
        close()
    }
    drawPath(
        path = sheenPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isNight) 0.03f else 0.14f),
                Color.White.copy(alpha = if (isNight) 0.06f else 0.09f),
                Color.Transparent
            ),
            startY = horizonY,
            endY = h
        )
    )

    // 6. Crisp Outer Lane Edge Lines + Animated Dashed Lane Dividers
    val leftEdge = Path()
    val rightEdge = Path()
    for (i in 0..samples) {
        val t = 0.02f + 0.98f * (i / samples.toFloat())
        val lx = roadCenterX(t) - roadHalfWidth(t) * 0.96f
        val rx = roadCenterX(t) + roadHalfWidth(t) * 0.96f
        val y = roadY(t)
        if (i == 0) {
            leftEdge.moveTo(lx, y)
            rightEdge.moveTo(rx, y)
        } else {
            leftEdge.lineTo(lx, y)
            rightEdge.lineTo(rx, y)
        }
    }
    val edgeColor = Color.White.copy(alpha = if (isNight) 0.72f else 0.85f)
    drawPath(leftEdge, color = edgeColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
    drawPath(rightEdge, color = edgeColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))

    // Animated 3-lane dashed dividers synchronized strictly to real GPS speed (0 when parked!)
    val dashCount = 7
    for (laneSign in listOf(-0.33f, 0.33f)) {
        for (d in 0 until dashCount) {
            val t0 = ((d + roadPhase) / dashCount).coerceIn(0.04f, 0.99f)
            val t1 = (t0 + 0.065f).coerceAtMost(0.995f)
            if (t1 - t0 < 0.01f) continue
            val x0 = roadCenterX(t0) + roadHalfWidth(t0) * laneSign
            val x1 = roadCenterX(t1) + roadHalfWidth(t1) * laneSign
            drawLine(
                color = Color.White.copy(alpha = (0.18f + 0.62f * t0).coerceAtMost(0.82f)),
                start = Offset(x0, roadY(t0)),
                end = Offset(x1, roadY(t1)),
                strokeWidth = 1.6f + 2.8f * t0,
                cap = StrokeCap.Round
            )
        }
    }

    // Yellow Stop/Yield Bar right before intersection when approaching a turn (just like Photo 1!)
    if (effectiveTurnDir != 0) {
        val stopT = 0.34f
        val stopY = roadY(stopT)
        val stopHalf = roadHalfWidth(stopT) * 0.90f
        drawLine(
            color = Color(0xFFEAB308).copy(alpha = 0.85f),
            start = Offset(roadCenterX(stopT) - stopHalf, stopY),
            end = Offset(roadCenterX(stopT) + stopHalf, stopY),
            strokeWidth = 6.5f,
            cap = StrokeCap.Round
        )
    }

    // 7. Signature Glowing Electric-Blue Autopilot Path Carpet + Internal Guidance Arrow (exact match to Photo 2!)
    drawAutopilotBlueCarpet(
        centerX = ::roadCenterX,
        halfW = ::roadHalfWidth,
        roadY = ::roadY,
        roadPhase = roadPhase,
        navActive = navActive || effectiveTurnDir != 0,
        ribbonColor = navRibbonColor,
        horizonY = horizonY,
        bottomY = h * 0.72f,
        tStart = 0.14f,
        tEnd = 0.68f,
        widthFactor = 0.34f
    )

    // 8. Real Projected Vehicles (AI-Detected or Convoy) & Road Hazards on the 3D Highway
    projectedObjects.forEach { obj ->
        val t = (1f - obj.depthNorm).coerceIn(0.08f, 0.64f)
        val ox = roadCenterX(t) + obj.lateralNorm * roadHalfWidth(t) * 0.82f
        val oy = roadY(t)
        val sc = (0.30f + 0.85f * t).coerceIn(0.28f, 1.15f)
        if (obj.isConvoy || obj.isDetectedVehicle) {
            drawRealistic3dTrafficCar(
                center = Offset(ox, oy),
                scale = sc,
                bodyColor = if (obj.isConvoy) obj.color else Color(0xFFE2E8F0),
                isCloseWarning = obj.color == SayRed
            )
        } else {
            // Road hazard glowing cone/beacon
            val r = 13f * sc
            drawCircle(obj.color.copy(alpha = 0.28f), radius = r * 1.9f, center = Offset(ox, oy))
            drawCircle(obj.color, radius = r, center = Offset(ox, oy))
            drawCircle(Color.White, radius = r * 0.38f, center = Offset(ox, oy))
        }
    }

    // 9. Realistic 3D Rear-Elevated Ego Car (matching Photo 1 & Photo 2's metallic grey rear-quarter perspective!)
    drawRealistic3dEgoCar(
        center = Offset(w * 0.5f, h * 0.66f),
        scale = (minOf(w, h) / 360f).coerceIn(0.75f, 1.38f),
        isBraking = isBraking,
        turnSignal = turnSignal,
        blinkerAlpha = blinkerAlpha,
        isNight = isNight
    )

    // 10. Iconic Floating Holographic Turn Chevrons (`>>>>` / `<<<<`) Hovering Above Intersection!
    if (effectiveTurnDir != 0) {
        val chevX = (roadCenterX(0.12f) + effectiveTurnDir * w * 0.03f).coerceIn(w * 0.28f, w * 0.72f)
        val chevY = horizonY * 0.88f
        drawTeslaHolographicTurnChevrons(
            center = Offset(chevX, chevY),
            direction = effectiveTurnDir,
            scale = (minOf(w, h) / 410f).coerceIn(0.68f, 1.42f),
            wavePhase = chevronWave
        )
    }
}

internal fun resolveChevronDirection(turnSignal: Int, curveBias: Float): Int = when {
    turnSignal != 0 -> if (turnSignal > 0) 1 else -1
    curveBias >= 0.28f -> 1
    curveBias <= -0.28f -> -1
    else -> 0
}

/**
 * Draws the exact Tesla FSD glowing blue Autopilot lane path carpet with an animated white
 * forward guidance chevron floating inside it (matching Photo 2!).
 */
private fun DrawScope.drawAutopilotBlueCarpet(
    centerX: (Float) -> Float,
    halfW: (Float) -> Float,
    roadY: (Float) -> Float,
    roadPhase: Float,
    navActive: Boolean,
    ribbonColor: Color,
    horizonY: Float,
    bottomY: Float,
    tStart: Float,
    tEnd: Float,
    widthFactor: Float
) {
    val samples = 18
    val path = Path().apply {
        moveTo(centerX(tStart) - halfW(tStart) * widthFactor, roadY(tStart))
        for (i in 1..samples) {
            val t = tStart + (tEnd - tStart) * (i / samples.toFloat())
            lineTo(centerX(t) - halfW(t) * widthFactor, roadY(t))
        }
        for (i in samples downTo 0) {
            val t = tStart + (tEnd - tStart) * (i / samples.toFloat())
            lineTo(centerX(t) + halfW(t) * widthFactor, roadY(t))
        }
        close()
    }
    val primaryBlue = if (navActive) Color(0xFF2589FF) else ribbonColor
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(
                primaryBlue.copy(alpha = 0.06f),
                primaryBlue.copy(alpha = if (navActive) 0.56f else 0.24f),
                primaryBlue.copy(alpha = if (navActive) 0.78f else 0.36f)
            ),
            startY = horizonY,
            endY = bottomY
        )
    )
    // Bright cyan inner core edge glow
    val corePath = Path().apply {
        val coreW = widthFactor * 0.62f
        moveTo(centerX(tStart + 0.05f) - halfW(tStart + 0.05f) * coreW, roadY(tStart + 0.05f))
        for (i in 1..12) {
            val t = (tStart + 0.05f) + (tEnd - tStart - 0.05f) * (i / 12f)
            lineTo(centerX(t) - halfW(t) * coreW, roadY(t))
        }
        for (i in 12 downTo 0) {
            val t = (tStart + 0.05f) + (tEnd - tStart - 0.05f) * (i / 12f)
            lineTo(centerX(t) + halfW(t) * coreW, roadY(t))
        }
        close()
    }
    drawPath(
        path = corePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFF7DD3FC).copy(alpha = if (navActive) 0.32f else 0.14f)
            ),
            startY = horizonY,
            endY = bottomY
        )
    )

    // Animated white directional arrow floating INSIDE the blue carpet (just like Photo 2!)
    val arrowT = (tEnd - 0.14f - roadPhase * 0.28f).coerceIn(tStart + 0.08f, tEnd - 0.08f)
    val ax = centerX(arrowT)
    val ay = roadY(arrowT)
    val span = halfW(arrowT) * widthFactor * 0.42f
    val arrowPath = Path().apply {
        moveTo(ax - span, ay + span * 0.55f)
        lineTo(ax, ay - span * 0.55f)
        lineTo(ax + span, ay + span * 0.55f)
    }
    drawPath(
        path = arrowPath,
        color = Color.White.copy(alpha = if (navActive) 0.90f else 0.50f),
        style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Draws the iconic Tesla FSD floating holographic glowing turn chevron stack (`>>>>` or `<<<<`)
 * directly matching BOTH reference photos!
 */
internal fun DrawScope.drawTeslaHolographicTurnChevrons(
    center: Offset,
    direction: Int, // +1 = right (>>>>), -1 = left (<<<<)
    scale: Float,
    wavePhase: Float
) {
    val count = 4
    val spacing = 22f * scale
    val chevW = 19f * scale
    val chevH = 38f * scale
    val dir = if (direction >= 0) 1f else -1f
    val startX = center.x - (count - 1) * spacing * 0.5f * dir

    for (i in 0 until count) {
        val x = startX + i * spacing * dir
        val y = center.y
        // Sequential traveling light pulse from first chevron to last chevron in turn direction
        val waveDist = abs(((wavePhase * count) - i + count) % count)
        val glowStrength = (1f - (waveDist.coerceAtMost(1.8f) / 1.8f)).coerceIn(0.30f, 1f)

        val chev = Path().apply {
            moveTo(x - chevW * 0.55f * dir, y - chevH * 0.5f)
            lineTo(x + chevW * 0.55f * dir, y)
            lineTo(x - chevW * 0.55f * dir, y + chevH * 0.5f)
        }

        // Layer 1: Wide holographic cyan-blue outer halo
        drawPath(
            path = chev,
            color = Color(0xFF38BDF8).copy(alpha = 0.24f * glowStrength),
            style = Stroke(width = 16f * scale, cap = StrokeCap.Round, join = StrokeJoin.Miter)
        )
        // Layer 2: Mid cyan-white bloom
        drawPath(
            path = chev,
            color = Color(0xFFBAE6FD).copy(alpha = 0.55f * glowStrength),
            style = Stroke(width = 9.5f * scale, cap = StrokeCap.Round, join = StrokeJoin.Miter)
        )
        // Layer 3: Crisp neon-white core outline (hollow holographic chevron look!)
        drawPath(
            path = chev,
            color = Color.White.copy(alpha = 0.65f + 0.35f * glowStrength),
            style = Stroke(width = 4.2f * scale, cap = StrokeCap.Round, join = StrokeJoin.Miter)
        )
    }
}

private fun DrawScope.drawHorizonSilhouette(w: Float, horizonY: Float, isNight: Boolean, isSunset: Boolean) {
    val farColor = when {
        isNight -> Color(0xFF0A1324)
        isSunset -> Color(0xFF423149)
        else -> Color(0xFF6B7780)
    }
    val treeColor = when {
        isNight -> Color(0xFF08101C)
        isSunset -> Color(0xFF282433)
        else -> Color(0xFF37423B)
    }
    // Distant mountain ridge
    val ridge = Path().apply {
        moveTo(0f, horizonY)
        lineTo(0f, horizonY - 26f)
        lineTo(w * 0.18f, horizonY - 40f)
        lineTo(w * 0.38f, horizonY - 24f)
        lineTo(w * 0.62f, horizonY - 46f)
        lineTo(w * 0.84f, horizonY - 28f)
        lineTo(w, horizonY - 35f)
        lineTo(w, horizonY)
        close()
    }
    drawPath(ridge, color = farColor.copy(alpha = 0.65f))

    // Soft tree canopy silhouette along the horizon
    val trees = Path().apply {
        moveTo(0f, horizonY)
        val steps = 22
        for (i in 0..steps) {
            val x = w * (i / steps.toFloat())
            val peak = 12f + 18f * abs(sin(i * 1.7f)) * (if (i in 7..14) 0.55f else 1.0f)
            lineTo(x, horizonY - peak)
        }
        lineTo(w, horizonY)
        close()
    }
    drawPath(trees, color = treeColor.copy(alpha = 0.82f))
}

private fun DrawScope.drawRealistic3dEgoCar(
    center: Offset,
    scale: Float,
    isBraking: Boolean,
    turnSignal: Int,
    blinkerAlpha: Float,
    isNight: Boolean
) {
    val carW = 68f * scale
    val carH = 88f * scale
    val left = center.x - carW * 0.5f
    val top = center.y - carH * 0.5f

    // 1. Soft ambient ground contact shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.54f),
        topLeft = Offset(left - 10f * scale, top + carH * 0.12f),
        size = Size(carW + 20f * scale, carH * 0.96f)
    )

    // 2. Subtle front headlight beam cones (especially visible at night)
    if (isNight) {
        val beam = Path().apply {
            moveTo(left + 10f * scale, top + 6f * scale)
            lineTo(left - 22f * scale, top - 88f * scale)
            lineTo(left + carW + 22f * scale, top - 88f * scale)
            lineTo(left + carW - 10f * scale, top + 6f * scale)
            close()
        }
        drawPath(
            path = beam,
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0x38E0F2FE)),
                startY = top - 88f * scale,
                endY = top + 6f * scale
            )
        )
    }

    // 3. Sculpted Metallic Charcoal SUV Body (rear-elevated perspective)
    val bodyPath = Path().apply {
        moveTo(left + 9f * scale, top + 4f * scale)
        lineTo(left + carW - 9f * scale, top + 4f * scale)
        lineTo(left + carW, top + carH * 0.32f)
        lineTo(left + carW - 2f * scale, top + carH * 0.90f)
        lineTo(left + carW - 10f * scale, top + carH)
        lineTo(left + 10f * scale, top + carH)
        lineTo(left + 2f * scale, top + carH * 0.90f)
        lineTo(left, top + carH * 0.32f)
        close()
    }
    drawPath(
        path = bodyPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF475569), Color(0xFF334155), Color(0xFF1E293B)),
            startY = top,
            endY = top + carH
        )
    )
    drawPath(
        path = bodyPath,
        color = Color(0x55CBD5E1),
        style = Stroke(width = 1.6f * scale)
    )

    // 4. Panoramic Roof & Rear Glass Reflection
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF0B111E)),
            startY = top + carH * 0.16f,
            endY = top + carH * 0.68f
        ),
        topLeft = Offset(left + 10f * scale, top + carH * 0.16f),
        size = Size(carW - 20f * scale, carH * 0.50f),
        cornerRadius = CornerRadius(10f * scale, 10f * scale)
    )
    // Glossy sky reflection streak on rear glass
    drawLine(
        color = Color.White.copy(alpha = 0.25f),
        start = Offset(left + 15f * scale, top + carH * 0.24f),
        end = Offset(left + carW - 15f * scale, top + carH * 0.24f),
        strokeWidth = 2.2f * scale,
        cap = StrokeCap.Round
    )

    // 5. Rear Bumper & Signature LED Taillights (glow bright red when braking!)
    val tailAlpha = if (isBraking) 1f else 0.78f
    val tailGlow = if (isBraking) Color(0xFFFF1E38) else Color(0xFFDC2626)
    val tailY = top + carH * 0.86f
    // Left taillight + glow
    if (isBraking) {
        drawCircle(Color(0x66FF1E38), radius = 14f * scale, center = Offset(left + 12f * scale, tailY))
        drawCircle(Color(0x66FF1E38), radius = 14f * scale, center = Offset(left + carW - 12f * scale, tailY))
    }
    drawLine(
        color = tailGlow.copy(alpha = tailAlpha),
        start = Offset(left + 7f * scale, tailY),
        end = Offset(left + 21f * scale, tailY),
        strokeWidth = 4.5f * scale,
        cap = StrokeCap.Round
    )
    drawLine(
        color = tailGlow.copy(alpha = tailAlpha),
        start = Offset(left + carW - 21f * scale, tailY),
        end = Offset(left + carW - 7f * scale, tailY),
        strokeWidth = 4.5f * scale,
        cap = StrokeCap.Round
    )

    // 6. Animated Amber Turn Blinker Glow on Left or Right Rear Corner
    if (turnSignal != 0) {
        val bx = if (turnSignal < 0) left + 6f * scale else left + carW - 6f * scale
        drawCircle(
            color = Color(0xFFF59E0B).copy(alpha = 0.45f * blinkerAlpha),
            radius = 12f * scale,
            center = Offset(bx, tailY - 2f * scale)
        )
        drawCircle(
            color = Color(0xFFFBBF24).copy(alpha = blinkerAlpha),
            radius = 4.2f * scale,
            center = Offset(bx, tailY - 2f * scale)
        )
    }
}

private fun DrawScope.drawRealistic3dTrafficCar(
    center: Offset,
    scale: Float,
    bodyColor: Color,
    isCloseWarning: Boolean
) {
    val cw = 52f * scale
    val ch = 46f * scale
    val l = center.x - cw * 0.5f
    val t = center.y - ch * 0.5f

    // Ground shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.45f),
        topLeft = Offset(l - 6f * scale, t + ch * 0.45f),
        size = Size(cw + 12f * scale, ch * 0.65f)
    )
    // Car body
    drawRoundRect(
        color = bodyColor,
        topLeft = Offset(l, t),
        size = Size(cw, ch),
        cornerRadius = CornerRadius(10f * scale, 10f * scale)
    )
    // Rear window
    drawRoundRect(
        color = Color(0xFF0F172A),
        topLeft = Offset(l + 7f * scale, t + 6f * scale),
        size = Size(cw - 14f * scale, ch * 0.42f),
        cornerRadius = CornerRadius(6f * scale, 6f * scale)
    )
    // Red taillights
    val tlColor = if (isCloseWarning) Color(0xFFFF1E38) else Color(0xFFEF4444)
    drawLine(tlColor, Offset(l + 5f * scale, t + ch * 0.78f), Offset(l + 15f * scale, t + ch * 0.78f), strokeWidth = 3.2f * scale, cap = StrokeCap.Round)
    drawLine(tlColor, Offset(l + cw - 15f * scale, t + ch * 0.78f), Offset(l + cw - 5f * scale, t + ch * 0.78f), strokeWidth = 3.2f * scale, cap = StrokeCap.Round)

    if (isCloseWarning) {
        drawRoundRect(
            color = SayRed,
            topLeft = Offset(l - 4f * scale, t - 4f * scale),
            size = Size(cw + 8f * scale, ch + 8f * scale),
            cornerRadius = CornerRadius(12f * scale, 12f * scale),
            style = Stroke(width = 2.6f * scale)
        )
    }
}
