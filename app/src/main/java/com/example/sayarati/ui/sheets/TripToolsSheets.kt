package com.example.sayarati.ui.sheets

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.GeoAndRouting
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Place
import com.example.sayarati.model.TripRecord
import com.example.sayarati.model.kNearbyCats
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.DesertSosSnapshot
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Multi-Stop Trip Planner:
 * Add up to 5 ordered stops from saved pins, quick categories, or text search;
 * reorder freely or optimize into shortest order with 1 tap, then compute & start route!
 */
@Composable
fun MultiStopPlannerSheetContent(
    vm: SayaratiViewModel,
    onStartRoute: (List<Place>) -> Unit
) {
    val scope = rememberCoroutineScope()
    val savedPins by AppPrefs.pins.collectAsState()
    val stops = remember { mutableStateListOf<Place>() }
    var searchText by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<Place>>(emptyList()) }
    val origin = vm.currentUserOrigin()

    fun addStop(p: Place) {
        if (stops.size >= 5) {
            vm.emitToast("الحد الأقصى 5 محطات في الرحلة الواحدة")
            return
        }
        if (stops.any { abs(it.lat - p.lat) < 0.0002 && abs(it.lng - p.lng) < 0.0002 }) {
            vm.emitToast("هذه المحطة مضافة مسبقاً")
            return
        }
        stops.add(p)
        suggestions = emptyList()
        searchText = ""
    }

    fun optimizeOrder() {
        if (stops.size < 2) return
        val remaining = stops.toMutableList()
        val ordered = mutableListOf<Place>()
        var curLat = origin?.first ?: remaining.first().lat
        var curLng = origin?.second ?: remaining.first().lng
        while (remaining.isNotEmpty()) {
            val bestIdx = remaining.indices.minByOrNull { i ->
                GeoMath.meters(curLat, curLng, remaining[i].lat, remaining[i].lng)
            } ?: 0
            val next = remaining.removeAt(bestIdx)
            ordered.add(next)
            curLat = next.lat
            curLng = next.lng
        }
        stops.clear()
        stops.addAll(ordered)
        vm.emitToast("✨ تم ترتيب المحطات بأقصر مسار ممكن")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("multi_stop_planner_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Route, contentDescription = null, tint = SayAccent, modifier = Modifier.size(24.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("مخطط الرحلة بعدة محطات", color = Color.White, fontSize = 18.5.sp, fontWeight = FontWeight.Black)
                Text("أضف محطاتك بالترتيب ورتّبها بأقصر مسار بضغطة واحدة", color = SayTextSecondary, fontSize = 12.sp)
            }
        }

        // Search input for adding a stop
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it.take(80) },
                placeholder = { Text("ابحث عن محطة (مثل: مطعم، كوفي، حي…)", fontSize = 12.5.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = SayAccent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.weight(1f).testTag("planner_search_input")
            )
            Button(
                onClick = {
                    val q = searchText.trim()
                    if (q.length < 2) return@Button
                    scope.launch {
                        searching = true
                        val c = origin ?: (vm.mapController.camera.value.lat to vm.mapController.camera.value.lng)
                        suggestions = GeoAndRouting.search(q, c.first, c.second).take(5)
                        searching = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(52.dp).testTag("planner_search_btn")
            ) {
                if (searching) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(Icons.Filled.Search, contentDescription = "بحث عن محطة", tint = Color.White)
                }
            }
        }

        // Quick Category Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            kNearbyCats.take(6).forEach { cat ->
                Surface(
                    onClick = {
                        scope.launch {
                            searching = true
                            val c = origin ?: (vm.mapController.camera.value.lat to vm.mapController.camera.value.lng)
                            suggestions = GeoAndRouting.findNearby(cat, c.first, c.second).take(5)
                            searching = false
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = SayTileBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(cat.icon, fontSize = 14.sp)
                        Text(cat.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Saved Pins quick add
        if (savedPins.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedPins.take(8).forEach { pin ->
                    Surface(
                        onClick = { addStop(Place(pin.name, "موقع محفوظ", pin.lat, pin.lng, icon = pin.icon)) },
                        shape = RoundedCornerShape(999.dp),
                        color = SayBlue.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.45f)),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(pin.icon, fontSize = 13.sp)
                            Text(pin.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            Icon(Icons.Filled.Add, contentDescription = null, tint = SayBlue, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Live Search Suggestions
        if (suggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("اختر لإضافتها للرحلة:", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
                suggestions.forEach { p ->
                    Surface(
                        onClick = { addStop(p) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1A2636),
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(p.icon, fontSize = 16.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.dist != null) {
                                    Text(GeoMath.fmtDist(p.dist), color = SayGreen, fontSize = 11.sp)
                                }
                            }
                            Icon(Icons.Filled.Add, contentDescription = "إضافة المحطة", tint = SayGreen)
                        }
                    }
                }
            }
        }

        // Ordered Stops List
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("محطات رحلتك (${stops.size}/5)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    if (stops.size >= 2) {
                        OutlinedButton(
                            onClick = { optimizeOrder() },
                            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("planner_optimize_btn")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("رتّب بأقصر مسار", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }
                }

                if (stops.isEmpty()) {
                    Text(
                        "لم تضف أي محطة بعد — ابحث بالاسم أو اضغط أحد التصنيفات أو مواقعك المحفوظة بالأعلى.",
                        color = SayTextSecondary,
                        fontSize = 12.5.sp
                    )
                } else {
                    stops.forEachIndexed { idx, stop ->
                        val isLast = idx == stops.lastIndex
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.05f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(if (isLast) SayGreen else SayAccent, CircleShape)
                                ) {
                                    Text("${idx + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stop.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (isLast) "الوجهة النهائية" else "محطة توقف #${idx + 1}", color = SayMuted, fontSize = 11.sp)
                                }
                                if (idx > 0) {
                                    IconButton(onClick = {
                                        val item = stops.removeAt(idx)
                                        stops.add(idx - 1, item)
                                    }) {
                                        Icon(Icons.Filled.ArrowUpward, contentDescription = "رفع للأعلى", tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < stops.lastIndex) {
                                    IconButton(onClick = {
                                        val item = stops.removeAt(idx)
                                        stops.add(idx + 1, item)
                                    }) {
                                        Icon(Icons.Filled.ArrowDownward, contentDescription = "إنزال للأسفل", tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { stops.removeAt(idx) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف المحطة", tint = SayRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { onStartRoute(stops.toList()) },
            enabled = stops.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("planner_start_nav_btn")
        ) {
            Icon(Icons.Filled.Directions, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("احسب المسار وابدأ الملاحة (${stops.size} محطة)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * High-contrast offline-first Desert Emergency SOS Mode sheet.
 */
@Composable
fun DesertSosSheetContent(
    snapshot: DesertSosSnapshot,
    onSendSms: () -> Unit,
    onShareCard: (String) -> Unit,
    onCopyCard: (String) -> Unit,
    onActivateBackMode: () -> Unit,
    onFindNearestTower: () -> Unit
) {
    val shareText = remember(snapshot) {
        buildString {
            appendLine("🆘 نداء طوارئ من تطبيق سيارتي")
            appendLine("📍 الإحداثيات: ${snapshot.ddCoords}")
            appendLine("🧭 درجات: ${snapshot.dmsCoords}")
            appendLine("🔗 خريطة: https://maps.google.com/?q=${snapshot.lat},${snapshot.lng}")
            if (snapshot.nearestTowerLine != null) appendLine("📡 أقرب برج: ${snapshot.nearestTowerLine}")
            if (snapshot.tripStartLine != null) appendLine("🏁 نقطة البداية: ${snapshot.tripStartLine}")
        }.trim()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("desert_sos_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF3A1219),
            border = BorderStroke(1.8.dp, SayRed),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Sos, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("وضع طوارئ البر (يعمل بدون نت)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Text("إحداثياتك الدقيقة وأقرب برج اتصال للوصول للتغطية", color = Color(0xFFFCA5A5), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("📍 ${snapshot.ddCoords}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text("🧭 ${snapshot.dmsCoords}", color = Color(0xFFE2E8F0), fontSize = 12.5.sp)
                Text("🛰️ دقة الإشارة: ${snapshot.accuracyLabel}", color = SayGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Nearest Tower & Return Guidance Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "📡 أقرب برج اتصال: ${snapshot.nearestTowerLine ?: "اضغط بالأسفل للبحث عن أقرب برج"}",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (snapshot.tripStartLine != null) {
                    Text("🏁 المسافة لنقطة البداية: ${snapshot.tripStartLine}", color = SayGreen, fontSize = 13.sp)
                }
                if (snapshot.nearestPinLine != null) {
                    Text("📌 أقرب موقع محفوظ: ${snapshot.nearestPinLine}", color = SayBlue, fontSize = 13.sp)
                }
            }
        }

        // Primary Emergency Actions
        Button(
            onClick = onSendSms,
            colors = ButtonDefaults.buttonColors(containerColor = SayRed),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("sos_send_sms_btn")
        ) {
            Icon(Icons.Filled.Sms, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("إرسال موقعي فوراً عبر رسالة SMS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.5.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onShareCard(shareText) },
                colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("sos_share_btn")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text("مشاركة واتساب", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { onCopyCard(shareText) },
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("sos_copy_btn")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = SayAccent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text("نسخ البطاقة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onFindNearestTower,
                border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.CellTower, contentDescription = null, tint = Color(0xFFA78BFA), modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("اتجاه أقرب برج", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onActivateBackMode,
                border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = SayGreen, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("رجّعني للبداية", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }

        OutlinedButton(
            onClick = {
                val spoken = "موقعك الحالي خط عرض ${"%.4f".format(Locale.US, snapshot.lat)}، وخط طول ${"%.4f".format(Locale.US, snapshot.lng)}." +
                    (snapshot.nearestTowerLine?.let { " أقرب برج اتصال: $it" } ?: "")
                VoiceEngine.say(spoken, urgent = true)
            },
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("نطق الإحداثيات وأقرب برج بالصوت البشري", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * Stylized visual Trip & Kashta Summary Dialog with Canvas route path preview + AI Trip Summary + 1-tap Share.
 */
@Composable
fun TripSummaryDialog(
    trip: TripRecord,
    aiText: String,
    aiLoading: Boolean,
    onGenerateAiSummary: () -> Unit,
    onPreviewOnMap: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val dateText = remember(trip.startMs) {
        SimpleDateFormat("EEEE d MMM • hh:mm a", Locale("ar")).format(Date(trip.startMs))
    }
    val avgKmh = remember(trip) {
        val hrs = (trip.durationMinutes.coerceAtLeast(1)) / 60.0
        ((trip.distanceMeters / 1000.0) / hrs).toInt().coerceAtMost(trip.maxSpeedKmh.coerceAtLeast(120))
    }
    val durText = remember(trip.durationMinutes) {
        val m = trip.durationMinutes
        if (m < 60) "$m دقيقة" else "${m / 60} س ${m % 60} د"
    }

    LaunchedEffect(trip.id) {
        if (aiText.isBlank() && !aiLoading) {
            onGenerateAiSummary()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E1726),
            border = BorderStroke(1.4.dp, SayAccent.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().testTag("trip_summary_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ملخص الرحلة والكشتة", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Text(dateText, color = SayTextSecondary, fontSize = 11.5.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = SayTextSecondary)
                    }
                }

                // Stylized Route Path Mini-Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .background(Color(0xFF09101A), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pts = trip.pts
                        if (pts.size >= 2) {
                            val minLat = pts.minOf { it.lat }
                            val maxLat = pts.maxOf { it.lat }
                            val minLng = pts.minOf { it.lng }
                            val maxLng = pts.maxOf { it.lng }
                            val spanLat = (maxLat - minLat).coerceAtLeast(0.0004)
                            val spanLng = (maxLng - minLng).coerceAtLeast(0.0004)
                            val path = Path()
                            pts.forEachIndexed { idx, p ->
                                val x = (((p.lng - minLng) / spanLng) * size.width).toFloat()
                                val y = ((1.0 - (p.lat - minLat) / spanLat) * size.height).toFloat()
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = SayGreen,
                                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            val s = pts.first()
                            val e = pts.last()
                            val sx = (((s.lng - minLng) / spanLng) * size.width).toFloat()
                            val sy = ((1.0 - (s.lat - minLat) / spanLat) * size.height).toFloat()
                            val ex = (((e.lng - minLng) / spanLng) * size.width).toFloat()
                            val ey = ((1.0 - (e.lat - minLat) / spanLat) * size.height).toFloat()
                            drawCircle(SayGreen, radius = 9f, center = Offset(sx, sy))
                            drawCircle(SayRed, radius = 9f, center = Offset(ex, ey))
                        }
                    }
                }

                // KPI Grid
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TripKpiPill("المسافة", GeoMath.fmtDist(trip.distanceMeters), SayGreen, Modifier.weight(1f))
                    TripKpiPill("المدة", durText, SayBlue, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TripKpiPill("أقصى سرعة", "${trip.maxSpeedKmh} كم/س", SayAccent, Modifier.weight(1f))
                    TripKpiPill("المتوسط", "$avgKmh كم/س", Color(0xFF38BDF8), Modifier.weight(1f))
                }

                // AI Trip Insight Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SayTileBg,
                    border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(16.dp))
                            Text("قراءة المستشار الذكي للرحلة", color = SayAccent, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                        }
                        if (aiLoading && aiText.isBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = SayAccent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Text("جاري تلخيص رحلتك…", color = SayTextSecondary, fontSize = 12.sp)
                            }
                        } else {
                            Text(
                                aiText.ifBlank { "اضغط لتوليد ملخص ذكي لهذه الرحلة." },
                                color = Color.White,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }

                // Actions
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val card = buildString {
                                appendLine("🚙 ملخص رحلتي في تطبيق سيارتي")
                                appendLine("📅 $dateText")
                                appendLine("🛣️ المسافة: ${GeoMath.fmtDist(trip.distanceMeters)} • المدة: $durText")
                                appendLine("⚡ أقصى سرعة: ${trip.maxSpeedKmh} كم/س • المتوسط: $avgKmh كم/س")
                                if (aiText.isNotBlank()) {
                                    appendLine()
                                    appendLine(aiText)
                                }
                            }.trim()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, card)
                            }
                            runCatching { context.startActivity(Intent.createChooser(sendIntent, "مشاركة ملخص الرحلة")) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("trip_summary_share_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("مشاركة الملخص", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onPreviewOnMap,
                        border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("عرض على الخريطة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun TripKpiPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SayTileBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = accent, fontSize = 14.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            Text(label, color = SayTextSecondary, fontSize = 11.sp, maxLines = 1, softWrap = false)
        }
    }
}
