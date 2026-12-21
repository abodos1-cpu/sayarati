package com.example.sayarati.ui.sheets

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.DesertGuideEngine
import com.example.sayarati.data.DesertWeather
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

import com.example.sayarati.model.GeoMath
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DesertGuideSheetContent(
    lat: Double,
    lng: Double,
    locationLabel: String,
    carLat: Double? = null,
    carLng: Double? = null,
    carName: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val solar = remember(lat, lng) { DesertGuideEngine.computeSolarAndPrayer(lat, lng) }
    var weather by remember(lat, lng) { mutableStateOf<DesertWeather?>(null) }
    var loadingWeather by remember(lat, lng) { mutableStateOf(true) }
    var deviceAzimuth by remember { mutableFloatStateOf(0f) }
    var hasCompassSensor by remember { mutableStateOf(true) }

    LaunchedEffect(lat, lng) {
        loadingWeather = true
        weather = DesertGuideEngine.fetchWeather(lat, lng)
        loadingWeather = false
    }

    // Live hardware compass sensor for Qibla alignment
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val rMat = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                var deg: Float? = null
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rMat, event.values)
                    SensorManager.getOrientation(rMat, orientation)
                    deg = Math.toDegrees(orientation[0].toDouble()).toFloat()
                } else {
                    if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                    } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                    }
                    if (SensorManager.getRotationMatrix(rMat, null, gravity, geomagnetic)) {
                        SensorManager.getOrientation(rMat, orientation)
                        deg = Math.toDegrees(orientation[0].toDouble()).toFloat()
                    }
                }
                if (deg != null && !deg.isNaN()) {
                    val norm = ((deg % 360f) + 360f) % 360f
                    // Smooth low-pass filter handling wrap-around at 0/360
                    val diff = ((norm - deviceAzimuth + 540f) % 360f) - 180f
                    deviceAzimuth = ((deviceAzimuth + diff * 0.22f) % 360f + 360f) % 360f
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (sm != null && rotSensor != null) {
            sm.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else if (sm != null && accelSensor != null && magSensor != null) {
            sm.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            hasCompassSensor = false
        }

        onDispose {
            runCatching { sm?.unregisterListener(listener) }
        }
    }

    val qiblaRelDeg = ((solar.qiblaBearingDeg.toFloat() - deviceAzimuth + 540f) % 360f) - 180f
    val aligned = hasCompassSensor && abs(qiblaRelDeg) <= 6f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("دليل البر والطقس والقبلة", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text(locationLabel, color = SayAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(
                onClick = {
                    scope.launch {
                        loadingWeather = true
                        weather = DesertGuideEngine.fetchWeather(lat, lng)
                        loadingWeather = false
                    }
                },
                modifier = Modifier.testTag("desert_guide_refresh_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "تحديث الطقس", tint = Color.White)
            }
        }

        // 1. Weather, Wind & Elevation Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (loadingWeather) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = SayAccent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("جاري جلب حالة الطقس والرياح…", color = SayTextSecondary, fontSize = 13.sp)
                    }
                } else if (weather == null) {
                    Text(
                        "تعذّر تحديث الطقس لعدم توفر الإنترنت — أوقات الصلاة والشروق والغروب والقبلة بالأسفل تعمل بدون نت بالكامل ✅",
                        color = SayTextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    val w = weather!!
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(w.icon, fontSize = 34.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${w.tempC}° م",
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    w.description,
                                    color = SayTextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "المحسوسة ${w.feelsLikeC}°",
                                color = SayMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                "⛰️ الارتفاع ${w.elevationMeters} م",
                                color = SayAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricMiniBox("💨 الرياح", "${w.windKmh} كم/س", w.windDirArabic, Modifier.weight(1f))
                        MetricMiniBox("🌧️ المطر", "${w.rainProbPct}%", if (w.rainMm > 0) "${w.rainMm} ملم" else "جاف", Modifier.weight(1f))
                        MetricMiniBox("💧 الرطوبة", "${w.humidityPct}%", if (w.windKmh >= 35) "هواء قوي" else "مناسب", Modifier.weight(1f))
                    }

                    if (w.upcoming.isNotEmpty()) {
                        Text("الساعات القادمة", color = SayMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            w.upcoming.forEach { slot ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0E1621),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                                    ) {
                                        Text(slot.hourLabel, color = SayMuted, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                        Text(slot.icon, fontSize = 18.sp)
                                        Text("${slot.tempC}°", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        Text("🌧️ ${slot.rainProb}%", color = Color(0xFF93C5FD), fontSize = 10.5.sp, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Pro Live Compass & Qibla + Car Bearing Card (100% Offline)
        val carBearingDeg = remember(lat, lng, carLat, carLng) {
            if (carLat != null && carLng != null) GeoMath.bearing(lat, lng, carLat, carLng) else null
        }
        val carDistMeters = remember(lat, lng, carLat, carLng) {
            if (carLat != null && carLng != null) GeoMath.meters(lat, lng, carLat, carLng) else null
        }
        val headingInt = ((deviceAzimuth % 360f) + 360f).roundToInt() % 360
        val headingArabic = GeoMath.dirName(deviceAzimuth.toDouble())
        val qiblaDegInt = solar.qiblaBearingDeg.roundToInt()

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SayTileBg,
            border = BorderStroke(1.5.dp, if (aligned) SayGreen else SayAccent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Explore, contentDescription = null, tint = if (aligned) SayGreen else SayAccent, modifier = Modifier.size(20.dp))
                        Text(
                            "البوصلة والقبلة (بدون نت)",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0B1220),
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "\u2066${headingInt}°\u2069 • $headingArabic",
                            color = SayAccent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.size(134.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = size.minDimension / 2f - 6f

                            drawCircle(
                                color = if (aligned) Color(0xFF10B981).copy(alpha = 0.16f) else Color(0xFF0A111D),
                                radius = r
                            )
                            drawCircle(
                                color = if (aligned) Color(0xFF22C55E) else SayAccent.copy(alpha = 0.5f),
                                radius = r,
                                style = Stroke(width = 3f)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.12f),
                                radius = r - 18f,
                                style = Stroke(width = 1.2f)
                            )

                            // Fixed top lubber triangle
                            val lubber = Path().apply {
                                moveTo(cx, cy - r + 8f)
                                lineTo(cx - 6f, cy - r - 3f)
                                lineTo(cx + 6f, cy - r - 3f)
                                close()
                            }
                            drawPath(lubber, SayAccent)

                            // 72 precision ticks (every 5°) rotating with device azimuth
                            rotate(degrees = -deviceAzimuth, pivot = Offset(cx, cy)) {
                                for (i in 0 until 72) {
                                    val deg = i * 5.0
                                    val rad = Math.toRadians(deg - 90.0)
                                    val isCard = i % 18 == 0
                                    val isInter = i % 9 == 0 && !isCard
                                    val is15 = i % 3 == 0 && !isCard && !isInter
                                    val len = when {
                                        isCard -> 13f
                                        isInter -> 9f
                                        is15 -> 6.5f
                                        else -> 3.5f
                                    }
                                    val col = when {
                                        i == 0 -> Color(0xFFEF4444)
                                        isCard -> SayAccent
                                        isInter -> Color.White.copy(alpha = 0.8f)
                                        else -> Color.White.copy(alpha = 0.35f)
                                    }
                                    val cA = cos(rad).toFloat()
                                    val sA = sin(rad).toFloat()
                                    drawLine(
                                        color = col,
                                        start = Offset(cx + (r - len) * cA, cy + (r - len) * sA),
                                        end = Offset(cx + (r - 2f) * cA, cy + (r - 2f) * sA),
                                        strokeWidth = if (isCard) 3f else if (isInter) 2f else 1.2f
                                    )
                                }

                                // Classic crimson/silver North-South reference needle
                                val nsLen = r * 0.42f
                                val nsW = 6f
                                drawPath(
                                    Path().apply {
                                        moveTo(cx, cy - nsLen)
                                        lineTo(cx - nsW, cy)
                                        lineTo(cx + nsW, cy)
                                        close()
                                    },
                                    color = Color(0xFFEF4444).copy(alpha = 0.85f)
                                )
                                drawPath(
                                    Path().apply {
                                        moveTo(cx, cy + nsLen)
                                        lineTo(cx - nsW, cy)
                                        lineTo(cx + nsW, cy)
                                        close()
                                    },
                                    color = Color.White.copy(alpha = 0.45f)
                                )
                            }

                            // Optional linked Car vector arrow (Blue)
                            if (carBearingDeg != null) {
                                val carRel = if (hasCompassSensor) {
                                    ((carBearingDeg.toFloat() - deviceAzimuth + 540f) % 360f) - 180f
                                } else carBearingDeg.toFloat()
                                rotate(degrees = carRel, pivot = Offset(cx, cy)) {
                                    val carArrow = Path().apply {
                                        moveTo(cx, cy - r + 20f)
                                        lineTo(cx - 7f, cy - r + 34f)
                                        lineTo(cx + 7f, cy - r + 34f)
                                        close()
                                    }
                                    drawPath(carArrow, color = Color(0xFF38BDF8))
                                }
                            }

                            // Qibla needle pointing toward Kaaba relative to device heading
                            val needleDeg = if (hasCompassSensor) qiblaRelDeg else solar.qiblaBearingDeg.toFloat()
                            rotate(degrees = needleDeg, pivot = Offset(cx, cy)) {
                                val arrow = Path().apply {
                                    moveTo(cx, cy - r + 10f)
                                    lineTo(cx - 10f, cy + 6f)
                                    lineTo(cx, cy - 2f)
                                    lineTo(cx + 10f, cy + 6f)
                                    close()
                                }
                                drawPath(arrow, color = if (aligned) Color(0xFF22C55E) else Color(0xFFF59E0B))
                            }
                            drawCircle(color = Color.White, radius = 5.5f)
                            drawCircle(color = Color(0xFF0A111D), radius = 2.2f)
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "🕋 القبلة: ${solar.qiblaDirArabic}",
                            color = if (aligned) SayGreen else SayAccent,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 2
                        )
                        Text(
                            "الزاوية: \u2066${qiblaDegInt}°\u2069 • مكة: ${solar.distToMakkahKm} كم",
                            color = SayTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        if (carBearingDeg != null && carDistMeters != null) {
                            val carDegInt = carBearingDeg.roundToInt()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0B1220),
                                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        "🚗 ${carName ?: "السيارة"}: ${GeoMath.fmtDist(carDistMeters)}",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "الاتجاه: ${GeoMath.dirName(carBearingDeg)} • \u2066${carDegInt}°\u2069",
                                        color = SayTextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        Text(
                            when {
                                !hasCompassSensor -> "جهازك لا يحتوي مستشعر بوصلة — اتبع زاوية \u2066${qiblaDegInt}°\u2069 من الشمال"
                                aligned -> "🕋 أنت متجه نحو القبلة تماماً ✅"
                                else -> "وجّه الجهاز أفقياً حتى يطابق السهم الذهبي العلامة العليا بالأخضر"
                            },
                            color = if (aligned) SayGreen else SayMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (aligned) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // 3. Sunrise, Sunset & Umm al-Qura Prayer Times (100% Offline)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.WbSunny, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                    Text(
                        "مواقيت الصلاة والشمس (تقويم أم القرى)",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Text(solar.daylightHint, color = Color(0xFFFDE68A), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                val rows = listOf(
                    listOf("الفجر" to solar.fajr, "الشروق" to solar.sunrise, "الظهر" to solar.dhuhr),
                    listOf("العصر" to solar.asr, "المغرب" to solar.maghrib, "العشاء" to solar.isha)
                )
                rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (name, time) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF0E1621),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    Text(name, color = SayMuted, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        time,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MetricMiniBox(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0E1621),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(label, color = SayMuted, fontSize = 11.sp, maxLines = 1, softWrap = false)
            Spacer(Modifier.height(3.dp))
            Text(
                value,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            Text(
                sub,
                color = SayTextSecondary,
                fontSize = 10.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}
