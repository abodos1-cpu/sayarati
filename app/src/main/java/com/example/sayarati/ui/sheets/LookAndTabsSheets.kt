package com.example.sayarati.ui.sheets

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.example.sayarati.data.AppPrefs
import com.google.firebase.auth.FirebaseAuth
import com.example.sayarati.data.Keys
import com.example.sayarati.graphics.MapBitmaps
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.Pin
import com.example.sayarati.model.TripRecord
import com.example.sayarati.ui.components.GlassCard
import com.example.sayarati.ui.components.LightMinimalBg
import com.example.sayarati.ui.components.LightMinimalBlue
import com.example.sayarati.ui.components.LightMinimalCard
import com.example.sayarati.ui.components.LightMinimalDivider
import com.example.sayarati.ui.components.LightMinimalTextPrimary
import com.example.sayarati.ui.components.LightMinimalTextSecondary
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ---- 1. Look & Car Icon Customization Sheet ----
@Composable
fun LookSheetContent(vm: SayaratiViewModel) {
    val carCfg by AppPrefs.carIcon.collectAsState()
    val ui by AppPrefs.ui.collectAsState()
    val mapVis by AppPrefs.mapVisual.collectAsState()

    var customHue by remember { mutableFloatStateOf(210f) }
    var customLight by remember { mutableFloatStateOf(0.5f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("اختيار أفاتار المركبة والمظهر", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)

        // Hero 3D Showroom Stage (live preview of selected 3D vehicle on teal pedestal ring)
        val activeModel = remember(carCfg.modelId) { MapBitmaps.carModelById(carCfg.modelId) }
        val activeColorLabel = remember(carCfg.colorHex) {
            MapBitmaps.carColorPresets.firstOrNull { it.first.equals(carCfg.colorHex, ignoreCase = true) }?.second
                ?: "لون مخصص"
        }
        val heroBmp = remember(carCfg.modelId, carCfg.colorHex, carCfg.cone) {
            com.example.sayarati.graphics.Car3DRenderer.renderPreviewBitmap(
                modelId = carCfg.modelId,
                hexColor = carCfg.colorHex,
                autoHex = "#F8FAFC",
                showCone = carCfg.cone,
                sizePx = 360,
                showPedestalRing = true
            ).asImageBitmap()
        }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1A2535),
            border = BorderStroke(1.dp, Color(0xFF22D3EE).copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 12.dp)
            ) {
                Image(
                    bitmap = heroBmp,
                    contentDescription = activeModel.name,
                    modifier = Modifier.size(164.dp)
                )
                Text(
                    text = activeModel.name,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "اللون: $activeColorLabel",
                    color = Color(0xFF67E8F9),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Car Models Horizontal Carousel
        Text("اختر شكل السيارة أو المؤشر", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        var committedThumbHex by remember { mutableStateOf(carCfg.colorHex) }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MapBitmaps.carModels.forEach { m ->
                val selected = carCfg.modelId == m.id
                val thumbHex = if (selected) carCfg.colorHex else committedThumbHex
                val bmp = remember(m.id, thumbHex, carCfg.cone, selected) {
                    com.example.sayarati.graphics.Car3DRenderer.renderPreviewBitmap(
                        modelId = m.id,
                        hexColor = thumbHex,
                        autoHex = "#F8FAFC",
                        showCone = carCfg.cone,
                        sizePx = 220,
                        showPedestalRing = selected
                    ).asImageBitmap()
                }
                Surface(
                    onClick = {
                        AppPrefs.updateCarIcon(modelId = m.id)
                        vm.pushLookToCloud()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) Color(0xFF0F766E).copy(alpha = 0.28f) else SayTileBg,
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) Color(0xFF22D3EE) else Color.White.copy(alpha = 0.10f)
                    ),
                    modifier = Modifier.width(106.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Image(bitmap = bmp, contentDescription = m.name, modifier = Modifier.size(78.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(m.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }

        // Color Presets (Clean circular swatches with active outer ring)
        Text("اللون", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MapBitmaps.carColorPresets.forEach { (hex, label) ->
                val selected = carCfg.colorHex.equals(hex, ignoreCase = true)
                val swatch = if (hex == "auto") SayBlue else runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(SayBlue)
                val isLightSwatch = hex.equals("#F8FAFC", true) || hex.equals("#FACC15", true) || hex.equals("#D2B48C", true)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            committedThumbHex = hex
                            AppPrefs.updateCarIcon(colorHex = hex)
                            vm.pushLookToCloud()
                        }
                        .padding(4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(
                            if (selected) 2.5.dp else 1.dp,
                            if (selected) Color(0xFF22D3EE) else Color.White.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(4.dp)
                                .background(swatch, CircleShape)
                        ) {
                            if (selected) {
                                Text(
                                    "✓",
                                    color = if (isLightSwatch) Color(0xFF0F172A) else Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(label, color = if (selected) Color(0xFF67E8F9) else SayMuted, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        // Custom Color Sliders (Hue + Lightness)
        Surface(shape = RoundedCornerShape(14.dp), color = SayTileBg) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("لون مخصص دقيق", color = SayTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Slider(
                    value = customHue,
                    onValueChange = {
                        customHue = it
                        val cInt = ColorUtils.HSLToColor(floatArrayOf(customHue, 0.85f, customLight))
                        AppPrefs.updateCarIcon(colorHex = String.format("#%06X", 0xFFFFFF and cInt))
                    },
                    onValueChangeFinished = {
                        committedThumbHex = carCfg.colorHex
                        vm.pushLookToCloud()
                    },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
                )
                Slider(
                    value = customLight,
                    onValueChange = {
                        customLight = it
                        val cInt = ColorUtils.HSLToColor(floatArrayOf(customHue, 0.85f, customLight))
                        AppPrefs.updateCarIcon(colorHex = String.format("#%06X", 0xFFFFFF and cInt))
                    },
                    onValueChangeFinished = {
                        committedThumbHex = carCfg.colorHex
                        vm.pushLookToCloud()
                    },
                    valueRange = 0.15f..0.9f,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                )
            }
        }

        // Size & Switches
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("حجم السيارة", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${(carCfg.size * 100).roundToInt()}%", color = SayAccent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Slider(
                value = carCfg.size,
                onValueChange = { AppPrefs.updateCarIcon(size = it) },
                onValueChangeFinished = { vm.pushLookToCloud() },
                valueRange = 0.5f..2.2f,
                colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
            )
        }

        ToggleRow("تدوير السيارة مع اتجاه القيادة", carCfg.rotate) {
            AppPrefs.updateCarIcon(rotate = it); vm.pushLookToCloud()
        }
        ToggleRow("إظهار مخروط الاتجاه أمام السيارة", carCfg.cone) {
            AppPrefs.updateCarIcon(cone = it); vm.pushLookToCloud()
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        Text("شفافية ولون البطاقات", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

        // Live GlassCard preview
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("معاينة فورية لشكل البطاقات العائمة", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("شفافية ${(ui.opacity * 100).roundToInt()}% • درجة اللون ${(ui.tone * 100).roundToInt()}%", color = SayTextSecondary, fontSize = 12.sp)
        }

        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("الشفافية", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${(ui.opacity * 100).roundToInt()}%", color = SayAccent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Slider(
                value = ui.opacity,
                onValueChange = { AppPrefs.updateUi(opacity = it) },
                onValueChangeFinished = { vm.pushLookToCloud() },
                valueRange = 0.25f..1.0f,
                colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("درجة السطوع (غامق ← فاتح)", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${(ui.tone * 100).roundToInt()}%", color = SayAccent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Slider(
                value = ui.tone,
                onValueChange = { AppPrefs.updateUi(tone = it) },
                onValueChangeFinished = { vm.pushLookToCloud() },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
            )
        }

        // ---- Navigation Route Line Customization (Remaining vs Passed) ----
        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        Text("خط الملاحة (تلوين وسماكة المسار)", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

        // Live preview of Passed -> Remaining Route split!
        Surface(shape = RoundedCornerShape(14.dp), color = SayTileBg, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("معاينة خط الملاحة (الجزء المقطوع ← المتبقي أمامك)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hidePassed = mapVis.routePassedColorHex.equals("none", true)
                    val passedClr = if (hidePassed) Color.Transparent else runCatching { Color(android.graphics.Color.parseColor(mapVis.routePassedColorHex)) }.getOrDefault(Color(0xFF94A3B8))
                    val activeClr = runCatching { Color(android.graphics.Color.parseColor(mapVis.routeColorHex)) }.getOrDefault(SayBlue)
                    Box(
                        modifier = Modifier
                            .weight(0.42f)
                            .height((mapVis.routeWidth * 0.8f).dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(passedClr.copy(alpha = if (hidePassed) 0.12f else 0.65f))
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(Color.White, CircleShape)
                            .padding(2.dp)
                            .background(activeClr, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.58f)
                            .height(mapVis.routeWidth.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(activeClr)
                    )
                }
                Text("لون المسار المتبقي أمامك:", color = SayTextSecondary, fontSize = 12.sp)
                val routeColors = listOf(
                    "#2563EB" to "أزرق",
                    "#10B981" to "أخضر",
                    "#F97316" to "برتقالي",
                    "#8B5CF6" to "بنفسجي",
                    "#EF4444" to "أحمر",
                    "#EAB308" to "ذهبي"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    routeColors.forEach { (hex, label) ->
                        val sel = mapVis.routeColorHex.equals(hex, ignoreCase = true)
                        val swatch = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(SayBlue)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { AppPrefs.updateMapVisual(routeColorHex = hex) }
                                .padding(4.dp)
                                .testTag("route_color_${hex.removePrefix("#")}")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = BorderStroke(if (sel) 2.5.dp else 1.dp, if (sel) Color.White else Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(4.dp).background(swatch, CircleShape)
                                ) {
                                    if (sel) Text("✓", color = Color.White, fontWeight = FontWeight.Black)
                                }
                            }
                            Text(label, color = if (sel) Color.White else SayMuted, fontSize = 11.sp)
                        }
                    }
                }

                Text("المسار الذي تعديته (خلفك):", color = SayTextSecondary, fontSize = 12.sp)
                val passedStyles = listOf(
                    "#94A3B8" to "رمادي مظلّل",
                    "#475569" to "رمادي غامق",
                    "#4ADE80" to "أخضر باهت",
                    "none" to "إخفاء بعد المرور"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    passedStyles.forEach { (hex, label) ->
                        val sel = mapVis.routePassedColorHex.equals(hex, ignoreCase = true)
                        Surface(
                            onClick = { AppPrefs.updateMapVisual(routePassedColorHex = hex) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) SayAccent else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, if (sel) SayAccent else Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("route_passed_$hex")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(label, color = Color.White, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Black else FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("سماكة خط الملاحة", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${mapVis.routeWidth.roundToInt()} dp", color = SayAccent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Slider(
                    value = mapVis.routeWidth,
                    onValueChange = { AppPrefs.updateMapVisual(routeWidth = it) },
                    valueRange = 5.0f..13.0f,
                    colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
                )
            }
        }

        // ---- Map Pins Customization (Search Pins + Saved Pins: Home / Work / Kashtat) ----
        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        Text("حجم وألوان الدبابيس على الخريطة", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(14.dp), color = SayTileBg, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("حجم دبابيس نتائج البحث", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${(mapVis.searchPinScale * 100).roundToInt()}%", color = SayAccent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Slider(
                    value = mapVis.searchPinScale,
                    onValueChange = { AppPrefs.updateMapVisual(searchPinScale = it) },
                    valueRange = 0.9f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
                )

                Text("لون دبابيس البحث:", color = SayTextSecondary, fontSize = 12.sp)
                val pinColors = listOf(
                    "auto" to "تلقائي",
                    "#EA580C" to "برتقالي",
                    "#059669" to "أخضر",
                    "#2563EB" to "أزرق",
                    "#DC2626" to "أحمر",
                    "#7C3AED" to "بنفسجي"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pinColors.forEach { (hex, label) ->
                        val sel = mapVis.searchPinColor.equals(hex, ignoreCase = true)
                        val swatch = if (hex == "auto") SayAccent else runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(SayAccent)
                        Surface(
                            onClick = { AppPrefs.updateMapVisual(searchPinColor = hex) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) swatch else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.2.dp, if (sel) Color.White else swatch.copy(alpha = 0.55f)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("search_pin_color_$hex")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("حجم دبابيس الأماكن المحفوظة (البيت/العمل/الكشتات)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${(mapVis.savedPinScale * 100).roundToInt()}%", color = SayAccent, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Slider(
                    value = mapVis.savedPinScale,
                    onValueChange = { AppPrefs.updateMapVisual(savedPinScale = it) },
                    valueRange = 0.9f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChanged,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayAccent)
        )
    }
}

// ---- 2. Bottom Tabs Customization Sheet ----
@Composable
fun TabsSheetContent(phone: Boolean, vm: SayaratiViewModel) {
    val rev by AppPrefs.tabsRev.collectAsState()
    val order = remember(rev, phone) { AppPrefs.tabOrder(phone) }
    val enabled = remember(rev, phone) { AppPrefs.tabEnabled(phone) }
    val allById = remember(phone) { AppPrefs.allTabs(phone).associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "تخصيص الشريط السفلي",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { AppPrefs.resetTabs(phone); vm.emitToast("تم استعادة الافتراضي") }) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("افتراضي", color = SayAccent, maxLines = 1, softWrap = false)
            }
        }
        Text("اختر حتى ${AppPrefs.MAX_TABS} أزرار ورتّبها بالأسهم (المزيد ثابت)", color = SayTextSecondary, fontSize = 13.sp)

        order.forEachIndexed { idx, id ->
            val def = allById[id] ?: return@forEachIndexed
            val isOn = id in enabled
            val locked = id == "more"
            Surface(shape = RoundedCornerShape(14.dp), color = SayTileBg) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(def.icon, contentDescription = null, tint = if (isOn) SayAccent else SayMuted)
                    Spacer(Modifier.width(10.dp))
                    Text(def.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (idx > 0) AppPrefs.moveTab(phone, idx, idx - 1) }, enabled = idx > 0) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "أعلى", tint = if (idx > 0) Color.White else SayMuted)
                    }
                    IconButton(onClick = { if (idx < order.lastIndex) AppPrefs.moveTab(phone, idx, idx + 1) }, enabled = idx < order.lastIndex) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "أسفل", tint = if (idx < order.lastIndex) Color.White else SayMuted)
                    }
                    Switch(
                        checked = isOn,
                        enabled = !locked,
                        onCheckedChange = { on ->
                            if (!AppPrefs.toggleTab(phone, id, on)) {
                                vm.emitToast("الحد الأقصى ${AppPrefs.MAX_TABS} أزرار في الشريط")
                            }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayAccent)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

private data class PinCategorySpec(
    val id: String,
    val label: String,
    val defaultIcon: String
)

private val kPinCategories = listOf(
    PinCategorySpec("home", "بيتي", "house"),
    PinCategorySpec("work", "عملي", "office"),
    PinCategorySpec("kashta", "كشتة", "fire"),
    PinCategorySpec("camp", "مخيم", "tent"),
    PinCategorySpec("general", "عام", "pin")
)

fun shareSavedPinLocation(context: Context, pin: Pin) {
    val coords = String.format(Locale.US, "%.6f, %.6f", pin.lat, pin.lng)
    val mapsUrl = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", pin.lat, pin.lng)
    val body = buildString {
        append("📍 ${pin.name} (${pin.categoryLabelAr()})\n")
        if (pin.notes.isNotBlank()) append("📝 ${pin.notes}\n")
        append("الإحداثيات: $coords\n")
        append(mapsUrl)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, pin.name)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "مشاركة الموقع المحفوظ"))
    }
}

// ---- 3. Save / Full Edit Pin Dialog (Light Minimal) ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavePinDialog(
    initialName: String,
    initialIcon: String = "pin",
    initialCategory: String = "kashta",
    initialNotes: String = "",
    isEdit: Boolean = false,
    isEditIconOnly: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (name: String, iconId: String) -> Unit = { _, _ -> },
    onConfirmFull: ((name: String, iconId: String, category: String, notes: String) -> Unit)? = null
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedIcon by remember { mutableStateOf(initialIcon.ifBlank { "pin" }) }
    var selectedCategory by remember { mutableStateOf(initialCategory.ifBlank { "kashta" }) }
    var notes by remember { mutableStateOf(initialNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LightMinimalCard,
        title = {
            Text(
                text = when {
                    isEditIconOnly -> "تغيير أيقونة المكان"
                    isEdit -> "تعديل المكان المحفوظ"
                    else -> "إضافة مكان جديد"
                },
                color = LightMinimalTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isEditIconOnly) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        label = { Text("اسم المكان (مثال: بيتي، فيضة خريم)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LightMinimalTextPrimary,
                            unfocusedTextColor = LightMinimalTextPrimary,
                            focusedBorderColor = LightMinimalBlue,
                            unfocusedBorderColor = LightMinimalDivider,
                            focusedLabelColor = LightMinimalBlue,
                            unfocusedLabelColor = LightMinimalTextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_name_input")
                    )

                    Text(
                        text = "التصنيف",
                        color = LightMinimalTextSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        kPinCategories.forEach { cat ->
                            val active = selectedCategory == cat.id
                            Surface(
                                onClick = {
                                    selectedCategory = cat.id
                                    selectedIcon = cat.defaultIcon
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) LightMinimalBlue.copy(alpha = 0.14f) else LightMinimalBg,
                                border = BorderStroke(
                                    if (active) 1.5.dp else 0.7.dp,
                                    if (active) LightMinimalBlue else LightMinimalDivider
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pin_cat_${cat.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = cat.label,
                                        color = if (active) LightMinimalBlue else LightMinimalTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(180) },
                        label = { Text("ملاحظات (اختياري)") },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LightMinimalTextPrimary,
                            unfocusedTextColor = LightMinimalTextPrimary,
                            focusedBorderColor = LightMinimalBlue,
                            unfocusedBorderColor = LightMinimalDivider,
                            focusedLabelColor = LightMinimalBlue,
                            unfocusedLabelColor = LightMinimalTextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_notes_input")
                    )
                }

                Text(
                    text = "الأيقونة على الخريطة",
                    color = LightMinimalTextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MapBitmaps.pinShapes.forEach { shape ->
                        val active = selectedIcon == shape.id
                        Surface(
                            onClick = { selectedIcon = shape.id },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) Color(shape.colorInt).copy(alpha = 0.18f) else LightMinimalBg,
                            border = BorderStroke(
                                if (active) 1.6.dp else 0.7.dp,
                                if (active) Color(shape.colorInt) else LightMinimalDivider
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(shape.symbol, fontSize = 18.sp)
                                Text(shape.name, color = LightMinimalTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim().ifEmpty {
                        kPinCategories.firstOrNull { it.id == selectedCategory }?.label ?: "مكان محفوظ"
                    }
                    if (onConfirmFull != null) {
                        onConfirmFull(cleanName, selectedIcon, selectedCategory, notes.trim())
                    } else {
                        onConfirm(cleanName, selectedIcon)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_save_pin_btn")
            ) {
                Text("حفظ", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("إلغاء", color = LightMinimalTextSecondary, fontWeight = FontWeight.Medium)
            }
        }
    )
}

// ---- 3B. Saved Pin Detail Sheet (Navigate / Edit / Delete w/ Confirm / Share) ----
@Composable
fun PinDetailSheetContent(
    pin: Pin,
    vm: SayaratiViewModel,
    onNavigate: (Pin) -> Unit,
    onShowOnMap: (Pin) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val shape = MapBitmaps.pinShapeById(pin.icon)
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LightMinimalCard)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("pin_detail_sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color(shape.colorInt).copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            ) {
                Text(shape.symbol, fontSize = 24.sp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = pin.name,
                    color = LightMinimalTextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LightMinimalBlue.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = pin.categoryLabelAr(),
                            color = LightMinimalBlue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.5f, %.5f", pin.lat, pin.lng),
                        color = LightMinimalTextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        if (pin.notes.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LightMinimalBg,
                border = BorderStroke(0.7.dp, LightMinimalDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = pin.notes,
                    color = LightMinimalTextPrimary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Primary CTA: التوجيه إليه
        Button(
            onClick = { onNavigate(pin) },
            colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("pin_detail_nav_btn")
        ) {
            Icon(Icons.Filled.Directions, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("التوجيه إليه", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }

        // Secondary Actions Row: تعديل | مشاركة الموقع | حذف
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { showEditDialog = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.7.dp, LightMinimalDivider),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("pin_detail_edit_btn")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = LightMinimalBlue, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("تعديل", color = LightMinimalTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = { shareSavedPinLocation(context, pin) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.7.dp, LightMinimalDivider),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("pin_detail_share_btn")
            ) {
                Icon(Icons.Filled.Share, contentDescription = "مشاركة الموقع", tint = LightMinimalBlue, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("مشاركة", color = LightMinimalTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.7.dp, SayRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("pin_detail_delete_btn")
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = SayRed, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text("حذف", color = SayRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }

        TextButton(
            onClick = { onShowOnMap(pin) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("pin_detail_map_btn")
        ) {
            Icon(Icons.Filled.Map, contentDescription = null, tint = LightMinimalTextSecondary, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("عرض الموقع على الخريطة", color = LightMinimalTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }

    if (showEditDialog) {
        SavePinDialog(
            initialName = pin.name,
            initialIcon = pin.icon,
            initialCategory = pin.resolvedCategory(),
            initialNotes = pin.notes,
            isEdit = true,
            onDismiss = { showEditDialog = false },
            onConfirmFull = { newName, newIcon, newCat, newNotes ->
                vm.updatePin(pin.id, newName, newIcon, newCat, newNotes)
                showEditDialog = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = LightMinimalCard,
            title = {
                Text("تأكيد حذف المكان", color = LightMinimalTextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل تريد حذف «${pin.name}» من الأماكن المحفوظة نهائياً؟",
                    color = LightMinimalTextSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        vm.removePin(pin.id)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_pin_btn")
                ) {
                    Text("حذف نهائي", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إلغاء", color = LightMinimalTextSecondary)
                }
            }
        )
    }
}

// ---- 4. Saved Places & My Tracks Sheet ("المحفوظات وكشتاتي") ----
@Composable
fun PinsListSheetContent(
    vm: SayaratiViewModel,
    onGoToPin: (Pin) -> Unit,
    onNavToPin: (Pin) -> Unit,
    initialFilter: Int = 0,
    onAddNewPlace: () -> Unit = {},
    onPreviewTrip: (TripRecord) -> Unit = {},
    onStartNewTrip: () -> Unit = {}
) {
    val context = LocalContext.current
    val pins by AppPrefs.pins.collectAsState()
    val trips by vm.trips.collectAsState()
    var selectedFilter by remember(initialFilter) { mutableIntStateOf(initialFilter.coerceIn(0, 3)) }
    var activeDetailPinId by remember { mutableStateOf<String?>(null) }
    var editingPin by remember { mutableStateOf<Pin?>(null) }
    var deletingPin by remember { mutableStateOf<Pin?>(null) }
    var renamingTrip by remember { mutableStateOf<TripRecord?>(null) }
    var renameTripInput by remember { mutableStateOf("") }
    var deletingTrip by remember { mutableStateOf<TripRecord?>(null) }

    val activeDetailPin = remember(activeDetailPinId, pins) {
        activeDetailPinId?.let { id -> pins.firstOrNull { it.id == id } }
    }

    if (activeDetailPin != null) {
        PinDetailSheetContent(
            pin = activeDetailPin,
            vm = vm,
            onNavigate = { p ->
                activeDetailPinId = null
                onNavToPin(p)
            },
            onShowOnMap = { p ->
                activeDetailPinId = null
                onGoToPin(p)
            },
            onDismiss = { activeDetailPinId = null }
        )
        return
    }

    val filteredPins = remember(pins, selectedFilter) {
        when (selectedFilter) {
            1 -> pins.filter { it.resolvedCategory() in setOf("home", "work") }
            2 -> pins.filter { it.resolvedCategory() in setOf("kashta", "camp") }
            else -> pins
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.86f)
            .background(LightMinimalCard)
            .navigationBarsPadding()
            .testTag("saved_places_sheet")
    ) {
        // Header + "+ إضافة مكان جديد"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "الأماكن المحفوظة والكشتات",
                    color = LightMinimalTextPrimary,
                    fontSize = 18.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${pins.size} مكان محفوظ • ${trips.size} مسار",
                    color = LightMinimalTextSecondary,
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = onAddNewPlace,
                colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_new_saved_place_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("إضافة مكان جديد", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        // 4 Quick Filter Chips: الكل | بيتي وعملي | كشتات ومخيمات | مساراتي
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                Triple(0, "الكل", "pins_filter_all"),
                Triple(1, "بيتي وعملي", "pins_filter_home_work"),
                Triple(2, "كشتات ومخيمات", "pins_filter_kashta"),
                Triple(3, "مساراتي", "pins_filter_tracks")
            )
            filters.forEach { (idx, label, tag) ->
                val active = selectedFilter == idx
                Surface(
                    onClick = { selectedFilter = idx },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) LightMinimalBlue else LightMinimalBg,
                    border = BorderStroke(
                        width = if (active) 0.dp else 0.7.dp,
                        color = if (active) Color.Transparent else LightMinimalDivider
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(tag)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else LightMinimalTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        HorizontalDivider(
            thickness = 0.7.dp,
            color = LightMinimalDivider,
            modifier = Modifier.padding(top = 6.dp)
        )

        if (selectedFilter == 3) {
            // ── TAB: مساراتي ───────────────────────────────────────────
            if (trips.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Route, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("لا توجد مسارات مسجّلة حتى الآن", color = LightMinimalTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "ابدأ تسجيل مسار جديد ليُحفظ هنا تلقائياً مع إمكانية إعادة التسمية وتصدير GPX.",
                        color = LightMinimalTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onStartNewTrip,
                        colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("بدء تسجيل مسار جديد", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(trips, key = { it.id }) { trip ->
                        val dateText = remember(trip.startMs) {
                            SimpleDateFormat("d MMM • hh:mm a", Locale("ar")).format(Date(trip.startMs))
                        }
                        val title = trip.customName.ifBlank { "مسار $dateText" }
                        Surface(
                            onClick = { onPreviewTrip(trip) },
                            shape = RoundedCornerShape(14.dp),
                            color = LightMinimalBg,
                            border = BorderStroke(0.7.dp, LightMinimalDivider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("saved_track_row_${trip.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(LightMinimalBlue.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                    ) {
                                        Icon(Icons.Filled.Route, contentDescription = null, tint = LightMinimalBlue, modifier = Modifier.size(22.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            color = LightMinimalTextPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${GeoMath.fmtDist(trip.distanceMeters)} • ${trip.durationMinutes} د • ${trip.pts.size} نقطة",
                                            color = LightMinimalTextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onPreviewTrip(trip) },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.7.dp, LightMinimalDivider),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("عرض", color = LightMinimalBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    IconButton(
                                        onClick = {
                                            renamingTrip = trip
                                            renameTripInput = trip.customName
                                        }
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "إعادة تسمية", tint = LightMinimalTextPrimary)
                                    }
                                    IconButton(onClick = { vm.exportTripGpx(context, trip) }) {
                                        Icon(Icons.Filled.Share, contentDescription = "تصدير GPX", tint = LightMinimalBlue)
                                    }
                                    IconButton(onClick = { deletingTrip = trip }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "حذف المسار", tint = SayRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (filteredPins.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (pins.isEmpty()) "لا توجد أماكن محفوظة حالياً" else "لا توجد أماكن ضمن هذا التصنيف",
                    color = LightMinimalTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "اضغط «+ إضافة مكان جديد» لحفظ موقعك الحالي أو منتصف الخريطة، أو اضغط مطوّلاً على أي نقطة بالخريطة.",
                    color = LightMinimalTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredPins, key = { it.id }) { p ->
                    val shape = MapBitmaps.pinShapeById(p.icon)
                    Surface(
                        onClick = { activeDetailPinId = p.id },
                        shape = RoundedCornerShape(14.dp),
                        color = LightMinimalBg,
                        border = BorderStroke(0.7.dp, LightMinimalDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("saved_pin_row_${p.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(Color(shape.colorInt).copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            ) {
                                Text(shape.symbol, fontSize = 20.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p.name,
                                    color = LightMinimalTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(p.categoryLabelAr())
                                        if (p.notes.isNotBlank()) {
                                            append(" • ")
                                            append(p.notes)
                                        }
                                    },
                                    color = LightMinimalTextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onNavToPin(p) }) {
                                Icon(Icons.Filled.Directions, contentDescription = "التوجيه إليه", tint = LightMinimalBlue)
                            }
                            IconButton(onClick = { editingPin = p }) {
                                Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = LightMinimalTextSecondary)
                            }
                            IconButton(onClick = { deletingPin = p }) {
                                Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = SayRed)
                            }
                        }
                    }
                }
            }
        }
    }

    editingPin?.let { p ->
        SavePinDialog(
            initialName = p.name,
            initialIcon = p.icon,
            initialCategory = p.resolvedCategory(),
            initialNotes = p.notes,
            isEdit = true,
            onDismiss = { editingPin = null },
            onConfirmFull = { newName, newIcon, newCat, newNotes ->
                vm.updatePin(p.id, newName, newIcon, newCat, newNotes)
                editingPin = null
            }
        )
    }

    deletingPin?.let { p ->
        AlertDialog(
            onDismissRequest = { deletingPin = null },
            containerColor = LightMinimalCard,
            title = { Text("تأكيد حذف المكان", color = LightMinimalTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف «${p.name}» من المحفوظات؟", color = LightMinimalTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.removePin(p.id)
                        deletingPin = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("حذف", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPin = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إلغاء", color = LightMinimalTextSecondary)
                }
            }
        )
    }

    renamingTrip?.let { tr ->
        AlertDialog(
            onDismissRequest = { renamingTrip = null },
            containerColor = LightMinimalCard,
            title = { Text("إعادة تسمية المسار", color = LightMinimalTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameTripInput,
                    onValueChange = { renameTripInput = it.take(60) },
                    label = { Text("اسم المسار (مثال: كشتة الصمان)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LightMinimalTextPrimary,
                        unfocusedTextColor = LightMinimalTextPrimary,
                        focusedBorderColor = LightMinimalBlue,
                        unfocusedBorderColor = LightMinimalDivider
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.renameTrip(tr.id, renameTripInput)
                        renamingTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LightMinimalBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("حفظ", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingTrip = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إلغاء", color = LightMinimalTextSecondary)
                }
            }
        )
    }

    deletingTrip?.let { tr ->
        AlertDialog(
            onDismissRequest = { deletingTrip = null },
            containerColor = LightMinimalCard,
            title = { Text("تأكيد حذف المسار", color = LightMinimalTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد حذف هذا المسار نهائياً من سجلك؟", color = LightMinimalTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteTrip(tr)
                        deletingTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("حذف", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTrip = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("إلغاء", color = LightMinimalTextSecondary)
                }
            }
        )
    }
}

// ---- 5. Car QR Pairing Dialog ----
@Composable
fun QrPairingDialog(
    onCopyCode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val payload = remember {
        JSONObject().apply {
            put("db", Keys.firebaseUrl)
            put("id", AppPrefs.ensureCarId())
            put("uid", FirebaseAuth.getInstance().currentUser?.uid ?: "")
            put("n", AppPrefs.carName)
        }.toString()
    }
    val qrBmp = remember(payload) { MapBitmaps.generateQr(payload, 512).asImageBitmap() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF162130),
        title = { Text("ربط جوالك بالسيارة (اختياري)", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "سجّل الدخول بنفس حساب Google على الجهازين للترابط التلقائي (نت + بلوتوث)، أو امسح هذا الرمز للربط السريع:",
                    color = SayTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .background(Color.White, RoundedCornerShape(16.dp))
                        .padding(10.dp)
                ) {
                    Image(bitmap = qrBmp, contentDescription = "رمز QR للربط", modifier = Modifier.matchParentSize())
                }
                Text(
                    "✅ التتبع يعمل تلقائياً بالإنترنت أو البلوتوث (أيهما توفر)، مع مزامنة الأماكن المحفوظة ومسارات الرحلات.",
                    color = SayGreen,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = { onCopyCode(payload) },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("نسخ كود الربط نصياً", color = Color.White, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = SayAccent)) {
                Text("تم", color = Color.White)
            }
        }
    )
}

// ---- 6. GPS Source, Speed Limit, About Dialogs ----
@Composable
fun GpsSourceDialog(onDismiss: () -> Unit, onChanged: (Boolean) -> Unit) {
    val raw by AppPrefs.gpsRaw.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF162130),
        title = { Text("مصدر الموقع (GPS)", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onChanged(true); onDismiss() }
                ) {
                    RadioButton(selected = raw, onClick = { onChanged(true); onDismiss() })
                    Column {
                        Text("أقمار صناعية مباشرة فقط (الأفضل للبر)", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("يمنع القفزات الكاذبة من أبراج الجوال", color = SayMuted, fontSize = 12.sp)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { onChanged(false); onDismiss() }
                ) {
                    RadioButton(selected = !raw, onClick = { onChanged(false); onDismiss() })
                    Column {
                        Text("مدمج (أقمار + شبكة)", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("أسرع داخل المدن والمواقف المغطاة", color = SayMuted, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", color = SayAccent) } }
    )
}

@Composable
fun SpeedLimitDialog(currentFallback: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableFloatStateOf(currentFallback.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF162130),
        title = { Text("حد تنبيه السرعة الافتراضي", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "يُستخدم إذا لم تتوفر سرعة الطريق في الخريطة:",
                    color = SayTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text("${v.roundToInt()} كم/س", color = SayAccent, fontSize = 28.sp, fontWeight = FontWeight.Black)
                Slider(
                    value = v,
                    onValueChange = { v = (it / 10f).roundToInt() * 10f },
                    valueRange = 60f..180f,
                    colors = SliderDefaults.colors(thumbColor = SayAccent, activeTrackColor = SayAccent)
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(v.roundToInt()); onDismiss() }, colors = ButtonDefaults.buttonColors(containerColor = SayAccent)) {
                Text("حفظ", color = Color.White)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = SayTextSecondary) } }
    )
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF162130),
        title = { Text("عن تطبيق سيارتي", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "سيارتي — رفيق السيارة والكشتات والبر\nالإصدار 1.0 (نسخة أندرويد أصلية)\n\n• خرائط صحراء وستلايت وتضاريس تعمل بدون نت\n• ملاحة صوتية بالعربي وتنبيه ساهر والسرعة\n• مسميات الفياض والأودية والرياض وأبراج الاتصالات\n• تتبع السيارة عن بُعد ومستشعر بلوتوث والأقمار الصناعية",
                color = SayTextSecondary,
                fontSize = 14.sp,
                lineHeight = 22.sp
            )
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = SayAccent)) {
                Text("حسناً", color = Color.White)
            }
        }
    )
}
