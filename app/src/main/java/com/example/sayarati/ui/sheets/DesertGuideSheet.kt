package com.example.sayarati.ui.sheets

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.OpenableColumns
import android.view.Surface as AndroidSurface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.DesertGuideEngine
import com.example.sayarati.data.DesertPackImporter
import com.example.sayarati.data.DesertWeather
import com.example.sayarati.data.OsmNamesRepo
import com.example.sayarati.model.ConvoyCampSpot
import com.example.sayarati.ui.components.FireAndCampDiagramCard
import com.example.sayarati.ui.components.KashtaAllInOneCompassCard
import com.example.sayarati.ui.components.OffRoadPitchRollCard
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 4-Tab Kashta & Desert Command Center ("مركز الكشتة والطقس والقبلة"):
 * - Tab 0: البوصلة والميلان (All-In-One Compass + Qibla + Camp + Pitch/Roll + Moon/Stars)
 * - Tab 1: الطقس والرياح (Live site weather + 6-Hour Wind/Gust Radar + Full 7-Day Forecast)
 * - Tab 2: النار والتخييم (Interactive Wind/Tent/Fire Diagram + Camp Setter + Return-on-Trail)
 * - Tab 3: الصلاة والقبلة (High-precision offline Umm al-Qura prayers + Last Third + Pre-Sunset Prep)
 */
@Composable
fun DesertGuideSheetContent(
    lat: Double,
    lng: Double,
    locationLabel: String,
    carLat: Double? = null,
    carLng: Double? = null,
    carName: String? = null,
    campSpot: ConvoyCampSpot? = null,
    onSetCampHere: (() -> Unit)? = null,
    onNavigateToCamp: (() -> Unit)? = null,
    onToggleBackTrail: (() -> Unit)? = null,
    backTrailActive: Boolean = false,
    onDesertPackChanged: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val savedCamp by AppPrefs.savedCampSpot.collectAsState()
    val effectiveCamp = campSpot ?: savedCamp

    val solar = remember(lat, lng) { DesertGuideEngine.computeSolarAndPrayer(lat, lng) }
    var weather by remember(lat, lng) { mutableStateOf<DesertWeather?>(null) }
    var loadingWeather by remember(lat, lng) { mutableStateOf(true) }
    var activeTab by remember { mutableIntStateOf(0) }

    // Custom offline desert names pack importer (GPX / KML / GeoJSON / CSV via zero-permission SAF)
    var totalDesertNames by remember { mutableIntStateOf(OsmNamesRepo.totalCount()) }
    var customPackCount by remember { mutableIntStateOf(OsmNamesRepo.customPackCount()) }
    var importingPack by remember { mutableStateOf(false) }
    var packStatusMsg by remember { mutableStateOf<String?>(null) }

    val packPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importingPack = true
        packStatusMsg = null
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val fileName = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull().orEmpty()
                runCatching {
                    context.contentResolver.openInputStream(uri)?.let { stream ->
                        DesertPackImporter.importStream(stream, fileName)
                    } ?: DesertPackImporter.ImportResult(0, 0, OsmNamesRepo.customPackCount(), "", "تعذر قراءة الملف المختار")
                }.getOrElse {
                    DesertPackImporter.ImportResult(0, 0, OsmNamesRepo.customPackCount(), "", "حدث خطأ أثناء قراءة الملف")
                }
            }
            importingPack = false
            totalDesertNames = OsmNamesRepo.totalCount()
            customPackCount = res.totalCustomCount
            packStatusMsg = res.message
            if (res.importedCount > 0) {
                onDesertPackChanged?.invoke()
            }
        }
    }

    var deviceAzimuth by remember { mutableFloatStateOf(0f) }
    var devicePitch by remember { mutableFloatStateOf(0f) }
    var deviceRoll by remember { mutableFloatStateOf(0f) }
    var hasCompassSensor by remember { mutableStateOf(true) }

    LaunchedEffect(lat, lng) {
        loadingWeather = true
        weather = DesertGuideEngine.fetchWeather(lat, lng)
        loadingWeather = false
    }

    // Live hardware compass + 4x4 Pitch & Roll sensors with display-rotation axis remapping
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotSensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val rMat = FloatArray(9)
        val remappedR = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                var ready = false
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rMat, event.values)
                    ready = true
                } else {
                    if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                    } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                    }
                    if (SensorManager.getRotationMatrix(rMat, null, gravity, geomagnetic)) {
                        ready = true
                    }
                }
                if (ready) {
                    val rot = view.display?.rotation ?: AndroidSurface.ROTATION_0
                    val (axX, axY) = when (rot) {
                        AndroidSurface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        AndroidSurface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        AndroidSurface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    if (SensorManager.remapCoordinateSystem(rMat, axX, axY, remappedR)) {
                        SensorManager.getOrientation(remappedR, orientation)
                    } else {
                        SensorManager.getOrientation(rMat, orientation)
                    }
                    val az = ((Math.toDegrees(orientation[0].toDouble()).toFloat() % 360f) + 360f) % 360f
                    val p = Math.toDegrees(orientation[1].toDouble()).toFloat()
                    val r = Math.toDegrees(orientation[2].toDouble()).toFloat()
                    deviceAzimuth = az
                    devicePitch = p
                    deviceRoll = r
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sm != null && rotSensor != null) {
            sm.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else if (sm != null && accelSensor != null && magSensor != null) {
            sm.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sm.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            hasCompassSensor = false
        }

        onDispose { sm?.unregisterListener(listener) }
    }

    val fireAdvice = remember(weather) { weather?.let { DesertGuideEngine.computeFireAndCampAdvice(it) } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("desert_guide_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Explore, contentDescription = null, tint = SayAccent, modifier = Modifier.size(24.dp))
                Column {
                    Text("مركز الكشتة ورادار البر", color = Color.White, fontSize = 17.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$locationLabel • ${solar.daylightHint}", color = SayTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(
                onClick = {
                    scope.launch {
                        loadingWeather = true
                        weather = DesertGuideEngine.fetchWeather(lat, lng)
                        loadingWeather = false
                    }
                },
                modifier = Modifier.testTag("kashta_refresh_weather_btn")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "تحديث الطقس والرياح", tint = SayAccent)
            }
        }

        // Pre-sunset camp preparation alert (when within 45 mins before sunset)
        solar.sunsetPrepWarning?.let { warn ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SayAccent.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, SayAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(warn, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp))
            }
        }

        // 4-Tab Kashta Switcher
        Surface(
            shape = RoundedCornerShape(15.dp),
            color = Color(0xFF0A1220),
            border = BorderStroke(1.dp, Color(0xFF22324A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KashtaTabBtn(Icons.Filled.Explore, "البوصلة", activeTab == 0, { activeTab = 0 }, "kashta_tab_compass", Modifier.weight(1f))
                KashtaTabBtn(Icons.Filled.Air, "الطقس", activeTab == 1, { activeTab = 1 }, "kashta_tab_weather", Modifier.weight(1f))
                KashtaTabBtn(Icons.Filled.LocalFireDepartment, "النار", activeTab == 2, { activeTab = 2 }, "kashta_tab_fire", Modifier.weight(1f))
                KashtaTabBtn(Icons.Filled.Mosque, "الصلاة", activeTab == 3, { activeTab = 3 }, "kashta_tab_prayer", Modifier.weight(1f))
            }
        }

        when (activeTab) {
            // ================= TAB 0: ALL-IN-ONE COMPASS + PITCH/ROLL + MOON =================
            0 -> {
                KashtaAllInOneCompassCard(
                    lat = lat,
                    lng = lng,
                    deviceAzimuthDeg = deviceAzimuth,
                    hasCompassSensor = hasCompassSensor,
                    solar = solar,
                    campSpot = effectiveCamp,
                    carLat = carLat,
                    carLng = carLng,
                    carName = carName,
                    windFromDeg = weather?.windDirDeg,
                    onNavigateToCamp = onNavigateToCamp
                )

                OffRoadPitchRollCard(pitchDeg = devicePitch, rollDeg = deviceRoll)

                // Moon Phase & Stargazing Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SayTileBg,
                    border = BorderStroke(1.dp, Color(0xFF334155)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kashta_moon_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(solar.moon.emoji, fontSize = 32.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "القمر والنجوم • ${solar.moon.phaseNameArabic} (${solar.moon.illuminationPct}%)",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(solar.moon.stargazingHint, color = Color(0xFFBAE6FD), fontSize = 12.sp)
                        }
                    }
                }
            }

            // ================= TAB 1: 6-HOUR WIND RADAR + 7-DAY WEEKLY FORECAST =================
            1 -> {
                if (loadingWeather) {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SayAccent)
                    }
                } else if (weather == null) {
                    Surface(shape = RoundedCornerShape(14.dp), color = SayTileBg, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "لا يتوفر اتصال إنترنت لجلب رادار الطقس حالياً — البوصلة والقبلة وأوقات الصلاة وموقع المخيم تعمل 100% بدون إنترنت ✅",
                            color = SayTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    val w = weather!!
                    // Current site weather hero card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SayTileBg,
                        border = BorderStroke(1.2.dp, SayBlue.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kashta_weather_now_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(w.icon, fontSize = 34.sp)
                                    Column {
                                        Text("${w.tempC}°م • ${w.description}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                        Text("محسوسة ${w.feelsLikeC}°م • الرطوبة ${w.humidityPct}% • الارتفاع ${w.elevationMeters}م", color = SayTextSecondary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WeatherStatPill("💨 الرياح", "${w.windKmh} كم/س", w.windDirArabic, Color(0xFF38BDF8), Modifier.weight(1f))
                                WeatherStatPill("🌪️ الهبّات", "${w.windGustsKmh} كم/س", if (w.windGustsKmh >= 30) "قوية ⚠️" else "معتدلة", if (w.windGustsKmh >= 30) SayRed else SayGreen, Modifier.weight(1f))
                                WeatherStatPill("🌧️ المطر", "${w.rainProbPct}%", if (w.rainProbPct >= 30) "احذر الأودية" else "جاف", if (w.rainProbPct >= 30) SayAmber else SayBlue, Modifier.weight(1f))
                            }
                        }
                    }

                    // 6-Hour Detailed Wind & Weather Radar
                    Text("رادار الرياح والطقس للـ 6 ساعات القادمة (ساعة بساعة)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("kashta_6h_wind_radar"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        w.upcoming.forEach { slot ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF0D1727),
                                border = BorderStroke(1.dp, if (slot.windGustsKmh >= 32 || slot.rainProb >= 35) SayAmber else Color(0xFF263852)),
                                modifier = Modifier.width(104.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(slot.hourLabel, color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Black)
                                    Text(slot.icon, fontSize = 22.sp)
                                    Text("${slot.tempC}°م", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                                    Text("💨 ${slot.windKmh} كم/س", color = Color(0xFF38BDF8), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    Text("هبّات ${slot.windGustsKmh}", color = SayTextSecondary, fontSize = 9.5.sp)
                                    Text(slot.windDirArabic, color = SayAccent, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (slot.rainProb > 0) {
                                        Text("🌧️ ${slot.rainProb}%", color = SayBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Full 7-Day Weekly Forecast with Camp Suitability Score
                    if (w.weekly.isNotEmpty()) {
                        Text("توقعات الأسبوع كامل (7 أيام للكشتة)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        Column(
                            modifier = Modifier.testTag("kashta_7day_forecast"),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            w.weekly.forEach { day ->
                                val scoreColor = when {
                                    day.campScore >= 78 -> SayGreen
                                    day.campScore >= 58 -> SayAmber
                                    else -> SayRed
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SayTileBg,
                                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(day.icon, fontSize = 22.sp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${day.dayLabelArabic} • ${day.description}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("💨 ${day.windMaxKmh} كم/س (${day.windDirArabic}) • 🌧️ ${day.rainProbPct}%", color = SayTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("${day.tempMaxC}° / ${day.tempMinC}°", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                            Text("كشتة ${day.campScore}%", color = scoreColor, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 2: FIRE PIT & CAMPING ADVISOR + TRAIL RETURN =================
            2 -> {
                if (fireAdvice != null) {
                    FireAndCampDiagramCard(advice = fireAdvice)
                } else if (loadingWeather) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SayAccent)
                    }
                } else {
                    Surface(shape = RoundedCornerShape(14.dp), color = SayTileBg, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "تأكد من توفر الإنترنت لحساب اتجاه الرياح الدقيق لمخطط شب النار والخيمة.",
                            color = SayTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // Quick Camp Spot + Return on My Trail actions
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E1B2D),
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("⛺ أدوات التخييم وأثر العودة (تعمل بدون إنترنت)", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onSetCampHere != null) {
                                Button(
                                    onClick = onSetCampHere,
                                    colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("kashta_set_camp_btn")
                                ) {
                                    Text("تثبيت المخيم هنا ⛺", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                            }
                            if (onToggleBackTrail != null) {
                                OutlinedButton(
                                    onClick = onToggleBackTrail,
                                    border = BorderStroke(1.2.dp, if (backTrailActive) SayGreen else SayAccent),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("kashta_return_trail_btn")
                                ) {
                                    Icon(Icons.Filled.Route, contentDescription = null, tint = if (backTrailActive) SayGreen else SayAccent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (backTrailActive) "العودة مفعّلة ✅" else "ارجع على أثري", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 3: PRAYER TIMES & QIBLA (OFFLINE UMM AL-QURA) =================
            else -> {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E2326),
                    border = BorderStroke(1.2.dp, SayGreen.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kashta_prayer_next_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("الصلاة القادمة (تقويم أم القرى)", color = SayTextSecondary, fontSize = 11.5.sp)
                            Text("${solar.nextPrayerName} • ${solar.nextPrayerTime}", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                            Text(solar.nextPrayerCountdown, color = SayGreen, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("🕋 القبلة", color = SayAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("${solar.qiblaBearingDeg.roundToInt()}°", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text("${solar.qiblaDirArabic} • ${solar.distToMakkahKm} كم", color = SayTextSecondary, fontSize = 10.5.sp)
                        }
                    }
                }

                val rows = listOf(
                    Triple("🌙 الفجر", solar.fajr, solar.nextPrayerName == "الفجر"),
                    Triple("🌅 الشروق", solar.sunrise, false),
                    Triple("☀️ الظهر", solar.dhuhr, solar.nextPrayerName == "الظهر"),
                    Triple("🌤️ العصر", solar.asr, solar.nextPrayerName == "العصر"),
                    Triple("🌇 المغرب", solar.maghrib, solar.nextPrayerName == "المغرب"),
                    Triple("🌌 العشاء", solar.isha, solar.nextPrayerName == "العشاء"),
                    Triple("✨ الثلث الأخير من الليل", solar.lastThirdOfNight, false)
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    rows.forEach { (title, clock, isNext) ->
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = if (isNext) SayGreen.copy(alpha = 0.22f) else SayTileBg,
                            border = BorderStroke(if (isNext) 1.5.dp else 1.dp, if (isNext) SayGreen else Color(0xFF233249)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = if (isNext) FontWeight.Black else FontWeight.Bold)
                                Text(clock, color = if (isNext) SayGreen else Color(0xFFBAE6FD), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                Text(
                    "محسوبة فلكياً بدقة لإحداثيات موقع الكشتة (${String.format(java.util.Locale.US, "%.4f, %.4f", lat, lng)}) وتعمل 100% بدون إنترنت.",
                    color = SayMuted,
                    fontSize = 11.sp
                )
            }
        }

        // Offline Desert Names Pack Card (GPX / KML / GeoJSON / CSV — Zero-Permission SAF)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "🗺️ حزم أسماء البر (أودية، فياض، شعبان، آبار)",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SayGreen.copy(alpha = 0.18f)
                    ) {
                        Text(
                            "$totalDesertNames معلم",
                            color = SayGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    "استورد ملفات مواقع برية جاهزة بصيغة GPX أو KML أو GeoJSON أو CSV لتظهر فوراً على الخريطة وفي البحث بدون إنترنت.",
                    color = SayTextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
                if (customPackCount > 0) {
                    Text(
                        "الحزمة المخصصة المستوردة حالياً: $customPackCount معلم بري محفوظ بدون نت ✅",
                        color = Color(0xFF86EFAC),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                packStatusMsg?.let { msg ->
                    Text(
                        msg,
                        color = if (msg.contains("✅")) SayGreen else SayAmber,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (!importingPack) {
                                packPickerLauncher.launch(arrayOf("*/*"))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("desert_pack_import_btn")
                    ) {
                        if (importingPack) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Filled.UploadFile, contentDescription = "استيراد حزمة أسماء بر", tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("استيراد حزمة أسماء بر", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                    }
                    if (customPackCount > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { OsmNamesRepo.clearCustomPack() }
                                    totalDesertNames = OsmNamesRepo.totalCount()
                                    customPackCount = OsmNamesRepo.customPackCount()
                                    packStatusMsg = "تم مسح الحزمة المخصصة والعودة للقاعدة الأساسية"
                                    onDesertPackChanged?.invoke()
                                }
                            },
                            border = BorderStroke(1.dp, SayRed.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("desert_pack_clear_btn")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "مسح الحزمة المخصصة", tint = SayRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مسح", color = SayRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun KashtaTabBtn(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) SayAccent else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) Color.White else Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(3.dp))
            Text(label, color = if (selected) Color.White else Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = if (selected) FontWeight.Black else FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun WeatherStatPill(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0A1322),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = SayTextSecondary, fontSize = 10.sp)
            Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(sub, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
