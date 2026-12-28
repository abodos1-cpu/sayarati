package com.example.sayarati.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.viewmodel.NavUiState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class TurnChevronKind {
    NONE,
    RIGHT,
    SLIGHT_RIGHT,
    LEFT,
    SLIGHT_LEFT,
    EXIT_RIGHT,
    EXIT_LEFT,
    UTURN,
    ROUNDABOUT
}

enum class LaneArrowDir {
    LEFT,
    STRAIGHT,
    RIGHT,
    UTURN
}

data class LaneSlot(
    val dir: LaneArrowDir,
    val recommended: Boolean
)

data class LaneGuidanceSpec(
    val lanes: List<LaneSlot>,
    val hintAr: String
)

object Nav3dGuidanceMath {

    /**
     * Detects Tesla-style glowing 3D turn chevron direction from maneuver text/icon & distance.
     * Activates smoothly within <= 450 meters of an upcoming turn, exit, roundabout, or U-turn.
     */
    fun detectTurnChevron(text: String, icon: String, distMeters: Double): TurnChevronKind {
        if (!distMeters.isFinite() || distMeters < 0.0 || distMeters > 450.0) return TurnChevronKind.NONE
        val t = text.lowercase(Locale.ROOT)
        val isExit = t.contains("مخرج") || t.contains("اخرج") || t.contains("exit") || t.contains("ramp")
        val isRoundabout = t.contains("دوار") || t.contains("roundabout") || icon == "↻" || icon == "↺"
        val isUturn = t.contains("دوران") || t.contains("للخلف") || t.contains("u-turn") || t.contains("uturn") || icon == "↶" || icon == "↷" || icon == "↩" || icon == "↪"
        val isRight = t.contains("يمين") || t.contains("right") || icon == "➡" || icon == "↱" || icon == "↗" || icon == "→"
        val isLeft = t.contains("يسار") || t.contains("شمال") || t.contains("left") || icon == "⬅" || icon == "↰" || icon == "↖" || icon == "←"
        val isSlight = t.contains("خفيف") || t.contains("بسيط") || t.contains("الزم") || t.contains("slight") || t.contains("keep") || icon == "↗" || icon == "↖"

        return when {
            isRoundabout -> TurnChevronKind.ROUNDABOUT
            isUturn -> TurnChevronKind.UTURN
            isExit && isLeft -> TurnChevronKind.EXIT_LEFT
            isExit -> TurnChevronKind.EXIT_RIGHT
            isRight && isSlight -> TurnChevronKind.SLIGHT_RIGHT
            isRight -> TurnChevronKind.RIGHT
            isLeft && isSlight -> TurnChevronKind.SLIGHT_LEFT
            isLeft -> TurnChevronKind.LEFT
            else -> TurnChevronKind.NONE
        }
    }

    /**
     * Computes clean multi-lane guidance within <= 550 meters of a turn/exit/roundabout.
     */
    fun computeLaneGuidance(text: String, icon: String, distMeters: Double): LaneGuidanceSpec? {
        if (!distMeters.isFinite() || distMeters < 0.0 || distMeters > 550.0) return null
        val kind = detectTurnChevron(text, icon, distMeters.coerceAtMost(450.0))
        return when (kind) {
            TurnChevronKind.RIGHT -> LaneGuidanceSpec(
                lanes = listOf(
                    LaneSlot(LaneArrowDir.LEFT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.RIGHT, true)
                ),
                hintAr = "الزم المسار الأيمن للانعطاف"
            )
            TurnChevronKind.EXIT_RIGHT, TurnChevronKind.SLIGHT_RIGHT -> LaneGuidanceSpec(
                lanes = listOf(
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.RIGHT, true)
                ),
                hintAr = "الزم المسار الأيمن للمخرج"
            )
            TurnChevronKind.LEFT -> LaneGuidanceSpec(
                lanes = listOf(
                    LaneSlot(LaneArrowDir.LEFT, true),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.RIGHT, false)
                ),
                hintAr = "الزم المسار الأيسر للانعطاف"
            )
            TurnChevronKind.EXIT_LEFT, TurnChevronKind.SLIGHT_LEFT -> LaneGuidanceSpec(
                lanes = listOf(
                    LaneSlot(LaneArrowDir.LEFT, true),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, false)
                ),
                hintAr = "الزم المسار الأيسر"
            )
            TurnChevronKind.UTURN -> LaneGuidanceSpec(
                lanes = listOf(
                    LaneSlot(LaneArrowDir.UTURN, true),
                    LaneSlot(LaneArrowDir.STRAIGHT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, false)
                ),
                hintAr = "الزم أقصى اليسار للدوران"
            )
            TurnChevronKind.ROUNDABOUT -> LaneGuidanceSpec(
                lanes = listOf(
                    LaneSlot(LaneArrowDir.LEFT, false),
                    LaneSlot(LaneArrowDir.STRAIGHT, true),
                    LaneSlot(LaneArrowDir.RIGHT, true)
                ),
                hintAr = "استعد للدخول للدوار"
            )
            TurnChevronKind.NONE -> null
        }
    }

    fun formatCompactDistance(distMeters: Double): String = when {
        distMeters < 1000.0 -> "${distMeters.toInt().coerceAtLeast(10)} م"
        else -> String.format(Locale.US, "%.1f كم", distMeters / 1000.0)
    }
}

/**
 * Tesla-style glowing 3D sequential turn chevrons overlaid directly on the real MapLibre 3D map
 * during active 3D navigation. Completely non-blocking so map gestures remain fluid.
 */
@Composable
fun Nav3dTurnChevronOverlay(
    nav: NavUiState,
    is3dMode: Boolean,
    modifier: Modifier = Modifier
) {
    val stepText = nav.next?.text.orEmpty()
    val stepIcon = nav.next?.icon.orEmpty()
    val kind = if (is3dMode && nav.active) {
        Nav3dGuidanceMath.detectTurnChevron(stepText, stepIcon, nav.toNext)
    } else {
        TurnChevronKind.NONE
    }

    AnimatedVisibility(
        visible = kind != TurnChevronKind.NONE,
        enter = fadeIn() + scaleIn(initialScale = 0.88f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
        modifier = modifier
    ) {
        val urgent = nav.toNext <= 140.0
        val infinite = rememberInfiniteTransition(label = "nav3d_chevrons")
        val wavePhase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (urgent) 720 else 1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "chevron_wave"
        )

        val primaryGlow = when {
            urgent -> Color(0xFF22D3EE)
            kind == TurnChevronKind.UTURN || kind == TurnChevronKind.ROUNDABOUT -> SayAccent
            else -> Color(0xFF38BDF8)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.testTag("nav_3d_turn_chevron_overlay")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(230.dp)
                    .height(82.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cy = h * 0.50f
                    val chevronCount = 5

                    when (kind) {
                        TurnChevronKind.RIGHT, TurnChevronKind.SLIGHT_RIGHT, TurnChevronKind.EXIT_RIGHT -> {
                            drawSequentialChevrons(
                                count = chevronCount,
                                directionRight = true,
                                slight = kind == TurnChevronKind.SLIGHT_RIGHT || kind == TurnChevronKind.EXIT_RIGHT,
                                wavePhase = wavePhase,
                                glowColor = primaryGlow,
                                width = w,
                                height = h
                            )
                        }
                        TurnChevronKind.LEFT, TurnChevronKind.SLIGHT_LEFT, TurnChevronKind.EXIT_LEFT -> {
                            drawSequentialChevrons(
                                count = chevronCount,
                                directionRight = false,
                                slight = kind == TurnChevronKind.SLIGHT_LEFT || kind == TurnChevronKind.EXIT_LEFT,
                                wavePhase = wavePhase,
                                glowColor = primaryGlow,
                                width = w,
                                height = h
                            )
                        }
                        TurnChevronKind.ROUNDABOUT -> {
                            val r = h * 0.34f
                            val cx = w * 0.5f
                            drawCircle(
                                color = primaryGlow.copy(alpha = 0.22f),
                                radius = r + 7f,
                                center = Offset(cx, cy),
                                style = Stroke(width = 11f)
                            )
                            drawCircle(
                                color = primaryGlow.copy(alpha = 0.85f),
                                radius = r,
                                center = Offset(cx, cy),
                                style = Stroke(width = 5.5f)
                            )
                            // Orbiting luminous pulse dot
                            val angle = (wavePhase * 2.0 * PI) - PI / 2.0
                            val px = cx + (r * cos(angle)).toFloat()
                            val py = cy + (r * sin(angle)).toFloat()
                            drawCircle(color = Color.White, radius = 6.5f, center = Offset(px, py))
                            drawCircle(color = primaryGlow.copy(alpha = 0.45f), radius = 14f, center = Offset(px, py))
                        }
                        TurnChevronKind.UTURN -> {
                            val path = Path().apply {
                                moveTo(w * 0.62f, h * 0.82f)
                                lineTo(w * 0.62f, h * 0.34f)
                                cubicTo(w * 0.62f, h * 0.12f, w * 0.38f, h * 0.12f, w * 0.38f, h * 0.34f)
                                lineTo(w * 0.38f, h * 0.72f)
                            }
                            drawPath(
                                path = path,
                                color = primaryGlow.copy(alpha = 0.30f + 0.25f * sin(wavePhase * PI).toFloat()),
                                style = Stroke(width = 15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = path,
                                color = Color.White,
                                style = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            // Arrowhead at bottom-left
                            val head = Path().apply {
                                moveTo(w * 0.31f, h * 0.58f)
                                lineTo(w * 0.38f, h * 0.78f)
                                lineTo(w * 0.45f, h * 0.58f)
                            }
                            drawPath(
                                path = head,
                                color = primaryGlow,
                                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        TurnChevronKind.NONE -> Unit
                    }
                }
            }

            // Compact translucent distance pill beneath the 3D chevrons
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xC807101E),
                border = BorderStroke(1.dp, primaryGlow.copy(alpha = 0.75f))
            ) {
                Text(
                    text = "بعد ${Nav3dGuidanceMath.formatCompactDistance(nav.toNext)} • ${stepText.take(28)}",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSequentialChevrons(
    count: Int,
    directionRight: Boolean,
    slight: Boolean,
    wavePhase: Float,
    glowColor: Color,
    width: Float,
    height: Float
) {
    val startX = width * 0.14f
    val endX = width * 0.86f
    val stepX = (endX - startX) / (count - 1).coerceAtLeast(1)
    val cy = height * 0.50f
    val armH = height * 0.30f
    val armW = stepX * 0.52f
    val ySlope = if (slight) -height * 0.055f else 0f

    for (i in 0 until count) {
        val logicalIndex = if (directionRight) i else (count - 1 - i)
        val normPos = logicalIndex.toFloat() / count.toFloat()
        val distFromWave = ((wavePhase - normPos + 1f) % 1f)
        val intensity = (1f - (distFromWave * 1.65f)).coerceIn(0.22f, 1f)

        val cx = startX + i * stepX
        val yOffset = logicalIndex * ySlope
        val sign = if (directionRight) 1f else -1f

        val chevron = Path().apply {
            moveTo(cx - sign * armW * 0.5f, cy - armH + yOffset)
            lineTo(cx + sign * armW * 0.5f, cy + yOffset)
            lineTo(cx - sign * armW * 0.5f, cy + armH + yOffset)
        }

        // Outer neon halo
        drawPath(
            path = chevron,
            color = glowColor.copy(alpha = intensity * 0.42f),
            style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Inner bright core
        drawPath(
            path = chevron,
            color = Color.White.copy(alpha = 0.45f + intensity * 0.55f),
            style = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Translucent Lane Guidance strip shown within 550m of turns/exits/roundabouts.
 */
@Composable
fun LaneGuidanceStrip(
    nav: NavUiState,
    modifier: Modifier = Modifier
) {
    val spec = if (nav.active) {
        Nav3dGuidanceMath.computeLaneGuidance(nav.next?.text.orEmpty(), nav.next?.icon.orEmpty(), nav.toNext)
    } else null

    AnimatedVisibility(
        visible = spec != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (spec != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xDC081120),
                border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.55f)),
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("nav_lane_guidance_strip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        spec.lanes.forEachIndexed { idx, slot ->
                            LaneArrowGlyph(
                                dir = slot.dir,
                                recommended = slot.recommended,
                                modifier = Modifier.size(22.dp)
                            )
                            if (idx < spec.lanes.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(16.dp)
                                        .background(Color.White.copy(alpha = 0.20f))
                                )
                            }
                        }
                    }
                    Text(
                        text = spec.hintAr,
                        color = Color(0xFFE0F2FE),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LaneArrowGlyph(
    dir: LaneArrowDir,
    recommended: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (recommended) SayGreen else Color.White.copy(alpha = 0.34f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = if (recommended) 3.6f else 2.2f
        val path = Path()
        when (dir) {
            LaneArrowDir.STRAIGHT -> {
                path.moveTo(w * 0.5f, h * 0.88f)
                path.lineTo(w * 0.5f, h * 0.16f)
                path.moveTo(w * 0.28f, h * 0.38f)
                path.lineTo(w * 0.5f, h * 0.16f)
                path.lineTo(w * 0.72f, h * 0.38f)
            }
            LaneArrowDir.RIGHT -> {
                path.moveTo(w * 0.35f, h * 0.88f)
                path.lineTo(w * 0.35f, h * 0.44f)
                path.lineTo(w * 0.78f, h * 0.44f)
                path.moveTo(w * 0.58f, h * 0.24f)
                path.lineTo(w * 0.80f, h * 0.44f)
                path.lineTo(w * 0.58f, h * 0.64f)
            }
            LaneArrowDir.LEFT -> {
                path.moveTo(w * 0.65f, h * 0.88f)
                path.lineTo(w * 0.65f, h * 0.44f)
                path.lineTo(w * 0.22f, h * 0.44f)
                path.moveTo(w * 0.42f, h * 0.24f)
                path.lineTo(w * 0.20f, h * 0.44f)
                path.lineTo(w * 0.42f, h * 0.64f)
            }
            LaneArrowDir.UTURN -> {
                path.moveTo(w * 0.70f, h * 0.86f)
                path.lineTo(w * 0.70f, h * 0.36f)
                path.cubicTo(w * 0.70f, h * 0.12f, w * 0.30f, h * 0.12f, w * 0.30f, h * 0.36f)
                path.lineTo(w * 0.30f, h * 0.70f)
                path.moveTo(w * 0.16f, h * 0.56f)
                path.lineTo(w * 0.30f, h * 0.74f)
                path.lineTo(w * 0.44f, h * 0.56f)
            }
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Non-blocking Night Road Dimmer filter that softens map glare on dark highways & desert nights
 * while leaving essential speed, turn chevrons, and alerts crisp above it.
 */
@Composable
fun NightRoadDimmerOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = enabled,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(260)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x9A020612),
                            Color(0x78020612),
                            Color(0x9A020612)
                        )
                    )
                )
                .testTag("night_road_dimmer_overlay")
        )
    }
}
