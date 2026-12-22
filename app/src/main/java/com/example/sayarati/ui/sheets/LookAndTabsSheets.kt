package com.example.sayarati.ui.sheets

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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.example.sayarati.data.AppPrefs
import com.google.firebase.auth.FirebaseAuth
import com.example.sayarati.data.Keys
import com.example.sayarati.graphics.MapBitmaps
import com.example.sayarati.model.Pin
import com.example.sayarati.ui.components.GlassCard
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import org.json.JSONObject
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

// ---- 3. Save / Edit Pin Shape Dialog ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavePinDialog(
    initialName: String,
    initialIcon: String = "pin",
    isEditIconOnly: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (name: String, iconId: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedIcon by remember { mutableStateOf(initialIcon) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF162130),
        title = {
            Text(
                if (isEditIconOnly) "تغيير شكل الدبوس" else "حفظ كشتة / موقع",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isEditIconOnly) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم المكان (مثال: فيضة خريم)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pin_name_input")
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapBitmaps.pinShapes.forEach { shape ->
                        val active = selectedIcon == shape.id
                        Surface(
                            onClick = { selectedIcon = shape.id },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) Color(shape.colorInt).copy(alpha = 0.35f) else SayTileBg,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Color(shape.colorInt) else Color.White.copy(alpha = 0.1f))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(shape.symbol, fontSize = 20.sp)
                                Text(shape.name, color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim().ifEmpty { "كشتة" }, selectedIcon) },
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                modifier = Modifier.testTag("confirm_save_pin_btn")
            ) {
                Text("حفظ", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = SayTextSecondary) } }
    )
}

// ---- 4. Pins List ("كشتاتي") Sheet ----
@Composable
fun PinsListSheetContent(
    vm: SayaratiViewModel,
    onGoToPin: (Pin) -> Unit,
    onNavToPin: (Pin) -> Unit
) {
    val pins by AppPrefs.pins.collectAsState()
    var editingPin by remember { mutableStateOf<Pin?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .heightIn(min = 240.dp, max = 520.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("كشتاتي ومواقعي (${pins.size})", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        if (pins.isEmpty()) {
            Text(
                "ما فيه مواقع محفوظة للحين.\nاضغط مطوّلاً على أي نقطة في الخريطة أو استخدم «ثبّت كشتة».",
                color = SayTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 20.dp)
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pins, key = { it.id }) { p ->
                    val shape = MapBitmaps.pinShapeById(p.icon)
                    Surface(
                        onClick = { onGoToPin(p) },
                        shape = RoundedCornerShape(14.dp),
                        color = SayTileBg
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(40.dp).background(Color(shape.colorInt), CircleShape)
                            ) {
                                Text(shape.symbol, fontSize = 18.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(shape.name, color = SayMuted, fontSize = 12.sp)
                            }
                            IconButton(onClick = { onNavToPin(p) }) {
                                Icon(Icons.Filled.Directions, contentDescription = "ملاحة", tint = SayGreen)
                            }
                            IconButton(onClick = { editingPin = p }) {
                                Icon(Icons.Filled.Edit, contentDescription = "تغيير الشكل", tint = SayTextSecondary)
                            }
                            IconButton(onClick = { vm.removePin(p.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = Color(0xFFF87171))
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
            isEditIconOnly = true,
            onDismiss = { editingPin = null },
            onConfirm = { _, icon ->
                vm.updatePinIcon(p.id, icon)
                editingPin = null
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
