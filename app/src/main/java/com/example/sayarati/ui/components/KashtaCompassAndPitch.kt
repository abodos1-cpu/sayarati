package com.example.sayarati.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.FireAndCampAdvice
import com.example.sayarati.data.SolarAndPrayerTimes
import com.example.sayarati.model.ConvoyCampSpot
import com.example.sayarati.model.GeoMath
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * All-in-one Desert Compass displaying simultaneously:
 * - True North live azimuth ring
 * - Qibla bearing arrow (Green) + distance to Makkah
 * - Camp Spot bearing arrow (Cyan) + 1-tap Navigate to Camp button
 * - Linked Car or Nearest Convoy Member arrow (Amber)
 * - Live Wind Direction vector (Sky Blue)
 */
@Composable
fun KashtaAllInOneCompassCard(
    lat: Double,
    lng: Double,
    deviceAzimuthDeg: Float,
    hasCompassSensor: Boolean,
    solar: SolarAndPrayerTimes,
    campSpot: ConvoyCampSpot?,
    carLat: Double?,
    carLng: Double?,
    carName: String?,
    windFromDeg: Int?,
    onNavigateToCamp: (() -> Unit)? = null
) {
    val normAzimuth = ((deviceAzimuthDeg % 360f) + 360f) % 360f
    val qiblaRel = ((solar.qiblaBearingDeg.toFloat() - normAzimuth) + 360f) % 360f
    val qiblaAligned = abs(((qiblaRel + 180f) % 360f) - 180f) <= 7f

    val campDist = campSpot?.let { GeoMath.meters(lat, lng, it.lat, it.lng) }
    val campBearing = campSpot?.let { GeoMath.bearing(lat, lng, it.lat, it.lng) }
    val carDist = if (carLat != null && carLng != null) GeoMath.meters(lat, lng, carLat, carLng) else null
    val carBearing = if (carLat != null && carLng != null) GeoMath.bearing(lat, lng, carLat, carLng) else null

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SayTileBg,
        border = BorderStroke(1.2.dp, if (qiblaAligned) SayGreen else Color(0xFF283A52)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kashta_all_in_one_compass")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Explore, contentDescription = "البوصلة الشاملة", tint = SayAccent, modifier = Modifier.size(20.dp))
                    Text("البوصلة الشاملة والقبلة", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (qiblaAligned) SayGreen.copy(alpha = 0.22f) else Color(0xFF0E1828),
                    border = BorderStroke(1.dp, if (qiblaAligned) SayGreen else Color(0xFF334155))
                ) {
                    Text(
                        text = if (qiblaAligned) "🕋 باتجاه القبلة تماماً" else "${normAzimuth.roundToInt()}° ${GeoMath.dirName(normAzimuth.toDouble())}",
                        color = if (qiblaAligned) SayGreen else Color(0xFF7DD3FC),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Box(
                modifier = Modifier.size(216.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension * 0.45f

                    // Outer dark compass dial
                    drawCircle(color = Color(0xFF070E1A), radius = r)
                    drawCircle(
                        color = if (qiblaAligned) SayGreen else Color(0xFF334155),
                        radius = r,
                        style = Stroke(width = 3.5f)
                    )
                    drawCircle(
                        color = Color(0xFF1E293B),
                        radius = r * 0.72f,
                        style = Stroke(width = 1.5f)
                    )

                    // Rotating degree ticks & North needle
                    rotate(degrees = -normAzimuth, pivot = Offset(cx, cy)) {
                        for (deg in 0 until 360 step 15) {
                            val rad = Math.toRadians((deg - 90).toDouble())
                            val major = deg % 90 == 0
                            val inner = r * (if (major) 0.80f else 0.89f)
                            val p1 = Offset(cx + (cos(rad) * inner).toFloat(), cy + (sin(rad) * inner).toFloat())
                            val p2 = Offset(cx + (cos(rad) * r * 0.96f).toFloat(), cy + (sin(rad) * r * 0.96f).toFloat())
                            drawLine(
                                color = when (deg) {
                                    0 -> SayRed
                                    90, 180, 270 -> Color(0xFFCBD5E1)
                                    else -> Color(0xFF475569)
                                },
                                start = p1,
                                end = p2,
                                strokeWidth = if (major) 3.5f else 1.5f,
                                cap = StrokeCap.Round
                            )
                        }

                        // Wind direction arrow (from windFromDeg toward center)
                        if (windFromDeg != null) {
                            rotate(degrees = windFromDeg.toFloat(), pivot = Offset(cx, cy)) {
                                drawLine(
                                    color = Color(0xFF38BDF8),
                                    start = Offset(cx, cy - r * 0.92f),
                                    end = Offset(cx, cy - r * 0.46f),
                                    strokeWidth = 4f,
                                    cap = StrokeCap.Round
                                )
                                drawCircle(color = Color(0xFF38BDF8), radius = 6f, center = Offset(cx, cy - r * 0.92f))
                            }
                        }

                        // Car / Convoy target arrow (Amber)
                        if (carBearing != null) {
                            rotate(degrees = carBearing.toFloat(), pivot = Offset(cx, cy)) {
                                val carPath = Path().apply {
                                    moveTo(cx, cy - r * 0.76f)
                                    lineTo(cx - 8f, cy - r * 0.56f)
                                    lineTo(cx + 8f, cy - r * 0.56f)
                                    close()
                                }
                                drawPath(carPath, color = SayAmber)
                            }
                        }

                        // Camp Spot arrow (Cyan)
                        if (campBearing != null) {
                            rotate(degrees = campBearing.toFloat(), pivot = Offset(cx, cy)) {
                                drawLine(
                                    color = Color(0xFF06B6D4),
                                    start = Offset(cx, cy),
                                    end = Offset(cx, cy - r * 0.78f),
                                    strokeWidth = 4.5f,
                                    cap = StrokeCap.Round
                                )
                                val campHead = Path().apply {
                                    moveTo(cx, cy - r * 0.88f)
                                    lineTo(cx - 10f, cy - r * 0.70f)
                                    lineTo(cx + 10f, cy - r * 0.70f)
                                    close()
                                }
                                drawPath(campHead, color = Color(0xFF06B6D4))
                            }
                        }

                        // Qibla golden-green arrow
                        rotate(degrees = solar.qiblaBearingDeg.toFloat(), pivot = Offset(cx, cy)) {
                            drawLine(
                                color = SayGreen,
                                start = Offset(cx, cy),
                                end = Offset(cx, cy - r * 0.82f),
                                strokeWidth = 5.5f,
                                cap = StrokeCap.Round
                            )
                            val qHead = Path().apply {
                                moveTo(cx, cy - r * 0.94f)
                                lineTo(cx - 12f, cy - r * 0.74f)
                                lineTo(cx + 12f, cy - r * 0.74f)
                                close()
                            }
                            drawPath(qHead, color = SayGreen)
                        }
                    }

                    // Center pivot dot
                    drawCircle(color = Color.White, radius = 6f, center = Offset(cx, cy))
                }
            }

            // Legend pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompassLegendTile(
                    title = "🕋 القبلة",
                    value = "${solar.qiblaBearingDeg.roundToInt()}° ${solar.qiblaDirArabic}",
                    sub = "${solar.distToMakkahKm} كم لمكة",
                    accent = SayGreen,
                    modifier = Modifier.weight(1f)
                )
                CompassLegendTile(
                    title = "⛺ المخيم",
                    value = if (campDist != null && campBearing != null) GeoMath.fmtDist(campDist) else "غير محدد",
                    sub = if (campBearing != null) GeoMath.dirName(campBearing) else "ثبّت موقعك",
                    accent = Color(0xFF06B6D4),
                    modifier = Modifier.weight(1f)
                )
                if (carDist != null && carBearing != null) {
                    CompassLegendTile(
                        title = "🚙 ${carName ?: "السيارة"}",
                        value = GeoMath.fmtDist(carDist),
                        sub = GeoMath.dirName(carBearing),
                        accent = SayAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (campSpot != null && onNavigateToCamp != null) {
                Button(
                    onClick = onNavigateToCamp,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0891B2)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("kashta_compass_nav_camp_btn")
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ملاحة وتوجيه إلى ${campSpot.name} ⛺", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.5.sp)
                }
            }

            if (!hasCompassSensor) {
                Text(
                    "ملاحظة: شاشة الجهاز لا تحتوي على حساس بوصلة مغناطيسية — الزوايا معروضة نسبة للشمال الحقيقي.",
                    color = SayMuted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CompassLegendTile(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0B1322),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(sub, color = SayTextSecondary, fontSize = 10.sp, maxLines = 1)
        }
    }
}

/**
 * Engineering-grade visual diagram showing exact Wind, Tent/Rawaq windbreak, and Fire Pit (شب النار) orientation
 * so smoke never blows onto the seating area!
 */
@Composable
fun FireAndCampDiagramCard(advice: FireAndCampAdvice) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SayTileBg,
        border = BorderStroke(1.2.dp, if (advice.isHighWindHazard) SayRed.copy(alpha = 0.8f) else SayAccent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kashta_fire_camp_diagram")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.LocalFireDepartment, contentDescription = "مخطط شب النار والخيمة", tint = SayAccent, modifier = Modifier.size(20.dp))
                    Text("مخطط شب النار وموقع التخييم", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when {
                        advice.campSuitabilityScore >= 75 -> SayGreen.copy(alpha = 0.22f)
                        advice.campSuitabilityScore >= 55 -> SayAmber.copy(alpha = 0.22f)
                        else -> SayRed.copy(alpha = 0.22f)
                    }
                ) {
                    Text(
                        "${advice.campSuitabilityScore}/100",
                        color = when {
                            advice.campSuitabilityScore >= 75 -> SayGreen
                            advice.campSuitabilityScore >= 55 -> SayAmber
                            else -> SayRed
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Text(advice.campVerdict, color = Color(0xFFBAE6FD), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)

            // Circular interactive wind-tent-fire diagram
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(168.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension * 0.45f

                    drawCircle(color = Color(0xFF070F1C), radius = r)
                    drawCircle(color = Color(0xFF334155), radius = r, style = Stroke(width = 2.5f))

                    // Wind direction flow (from windFromDeg -> through camp -> smokeBlowsToDeg)
                    rotate(degrees = advice.windFromDeg.toFloat(), pivot = Offset(cx, cy)) {
                        // Wind incoming arrow (Blue at top of rotated frame)
                        drawLine(
                            color = Color(0xFF38BDF8),
                            start = Offset(cx, cy - r * 0.94f),
                            end = Offset(cx, cy - r * 0.42f),
                            strokeWidth = 5f,
                            cap = StrokeCap.Round
                        )
                        val wHead = Path().apply {
                            moveTo(cx, cy - r * 0.34f)
                            lineTo(cx - 9f, cy - r * 0.50f)
                            lineTo(cx + 9f, cy - r * 0.50f)
                            close()
                        }
                        drawPath(wHead, color = Color(0xFF38BDF8))

                        // Tent / Rawaq windbreak arc behind seating (Emerald)
                        drawArc(
                            color = SayGreen,
                            startAngle = 215f,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(cx - r * 0.42f, cy - r * 0.42f),
                            size = Size(r * 0.84f, r * 0.84f),
                            style = Stroke(width = 8f, cap = StrokeCap.Round)
                        )

                        // Seating center dot
                        drawCircle(color = Color(0xFFE2E8F0), radius = 8f, center = Offset(cx, cy))

                        // Fire Pit downwind (Orange/Red glow at bottom of rotated frame = leeward!)
                        val fireY = cy + r * 0.58f
                        drawCircle(color = SayAccent.copy(alpha = 0.28f), radius = 22f, center = Offset(cx, fireY))
                        drawCircle(color = SayAccent, radius = 11f, center = Offset(cx, fireY))
                        // Smoke drift line away from camp
                        drawLine(
                            color = Color(0x9994A3B8),
                            start = Offset(cx, fireY + 12f),
                            end = Offset(cx, cy + r * 0.94f),
                            strokeWidth = 4f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Clear 3-point placement breakdown
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("💨 اتجاه الريح الآن: ${advice.windFromArabic} (${advice.windFromDeg}°) ← ينسحب الدخان نحو ${advice.smokeBlowsToArabic}", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("⛺ ظهر الخيمة والرواق: باتجاه ${advice.windFromArabic} (وفتحة الجلسة باتجاه ${advice.tentOpeningArabic})", color = SayGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("🔥 مكان شب النار المثالي: جهة ${advice.firePitArabic} عن الجلسة حتى لا يرجع الدخان عليكم", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (advice.isHighWindHazard) SayRed.copy(alpha = 0.18f) else Color(0xFF0B1424),
                border = BorderStroke(1.dp, if (advice.isHighWindHazard) SayRed else Color(0xFF283B55)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(advice.fireSafetyLabel, color = if (advice.isHighWindHazard) Color(0xFFFCA5A5) else SayAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                    Text(advice.fireSafetyAdvice, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }

            advice.windShiftWarning?.let { warn ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x28F59E0B),
                    border = BorderStroke(1.dp, SayAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = SayAmber, modifier = Modifier.size(18.dp))
                        Text(warn, color = Color(0xFFFDE68A), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
                    }
                }
            }

            advice.valleyFloodWarning?.let { flood ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SayRed.copy(alpha = 0.2f),
                    border = BorderStroke(1.2.dp, SayRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(flood, color = Color(0xFFFECACA), fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(10.dp))
                }
            }

            advice.nightColdWarning?.let { cold ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SayBlue.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(cold, color = Color(0xFFBFDBFE), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp))
                }
            }
        }
    }
}

/**
 * Live 4x4 Off-Road Pitch & Roll inclinometer gauge (ideal for Haval H9 dunes & trails).
 */
@Composable
fun OffRoadPitchRollCard(
    pitchDeg: Float,
    rollDeg: Float
) {
    val pitchInt = pitchDeg.roundToInt().coerceIn(-45, 45)
    val rollInt = rollDeg.roundToInt().coerceIn(-45, 45)
    val warnRoll = abs(rollInt) >= 20
    val warnPitch = abs(pitchInt) >= 22
    val danger = warnRoll || warnPitch

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SayTileBg,
        border = BorderStroke(1.2.dp, if (danger) SayRed else Color(0xFF283A52)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kashta_pitch_roll_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🚙 مقياس ميلان السيارة (النفود والطعوس)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                Text(
                    if (danger) "⚠️ ميلان شديد!" else "متوازن ✅",
                    color = if (danger) SayRed else SayGreen,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TiltDialBox(
                    title = "الميلان الجانبي (Roll)",
                    angleDeg = rollInt,
                    warn = warnRoll,
                    modifier = Modifier.weight(1f)
                )
                TiltDialBox(
                    title = "الصعود / النزول (Pitch)",
                    angleDeg = pitchInt,
                    warn = warnPitch,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TiltDialBox(
    title: String,
    angleDeg: Int,
    warn: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0A1322),
        border = BorderStroke(1.dp, if (warn) SayRed else Color(0xFF22334C)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = SayTextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension * 0.44f
                    drawCircle(color = Color(0xFF1E293B), radius = r, style = Stroke(width = 3f))
                    // Reference horizontal line
                    drawLine(
                        color = Color(0xFF475569),
                        start = Offset(cx - r, cy),
                        end = Offset(cx + r, cy),
                        strokeWidth = 1.8f
                    )
                    // Tilted vehicle silhouette bar
                    rotate(degrees = angleDeg.toFloat(), pivot = Offset(cx, cy)) {
                        val barColor = if (warn) SayRed else SayAccent
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(cx - r * 0.62f, cy - 8f),
                            size = Size(r * 1.24f, 16f),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        drawCircle(color = Color.White, radius = 4f, center = Offset(cx - r * 0.42f, cy + 9f))
                        drawCircle(color = Color.White, radius = 4f, center = Offset(cx + r * 0.42f, cy + 9f))
                    }
                }
            }
            Text(
                "${abs(angleDeg)}°",
                color = if (warn) SayRed else Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
