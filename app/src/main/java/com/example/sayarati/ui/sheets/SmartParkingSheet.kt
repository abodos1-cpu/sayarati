package com.example.sayarati.ui.sheets

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.GeoMath
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import java.io.File
import java.io.FileOutputStream

private val kFloorPresets = listOf("B2", "B1", "أرضي G", "الدور 1", "الدور 2", "الدور 3", "السطح")

private fun saveParkingBitmap(context: Context, bmp: Bitmap): String? = runCatching {
    val dst = File(context.filesDir, "parking_spot_photo.jpg")
    FileOutputStream(dst).use { out ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
    }
    dst.absolutePath
}.getOrNull()

private fun copyParkingPhotoFromUri(context: Context, uri: Uri): String? = runCatching {
    val maxSide = 1280
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    var sample = 1
    val rawMax = maxOf(bounds.outWidth, bounds.outHeight)
    while (rawMax > 0 && rawMax / sample > maxSide * 2) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: return null
    val scale = minOf(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
    val resized = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * scale).toInt().coerceAtLeast(1),
            (bmp.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else bmp
    val path = saveParkingBitmap(context, resized)
    if (resized !== bmp) bmp.recycle()
    resized.recycle()
    path
}.getOrNull()

private fun formatParkedAgo(savedAtMs: Long): String {
    val mins = ((System.currentTimeMillis() - savedAtMs).coerceAtLeast(0L) / 60_000L).toInt()
    return when {
        mins < 1 -> "الآن"
        mins < 60 -> "قبل $mins دقيقة"
        else -> {
            val h = mins / 60
            val m = mins % 60
            if (m == 0) "قبل $h ساعة" else "قبل $h س و $m د"
        }
    }
}

/**
 * Zero-Effort Smart Parking Sheet:
 * - Auto-saves parking spot on Car Bluetooth disconnect OR 1-tap manual save
 * - Quick floor & pillar/gate selector (ideal for malls, airports, towers)
 * - Play-Policy-compliant photo attachment via Camera snapshot or Zero-Permission Photo Picker
 * - 1-tap walking/driving navigation back to the car
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartParkingSheetContent(
    userOrigin: Pair<Double, Double>?,
    onSaveNow: (floorLabel: String, pillarCode: String, note: String) -> Boolean,
    onNavigateToCar: () -> Unit,
    onClearSpot: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val spot by AppPrefs.parkingSpot.collectAsState()
    val autoParkBt by AppPrefs.autoParkOnBtDisconnect.collectAsState()

    var floorLabel by remember(spot?.savedAtMs) { mutableStateOf(spot?.floorLabel.orEmpty()) }
    var pillarCode by remember(spot?.savedAtMs) { mutableStateOf(spot?.pillarCode.orEmpty()) }
    var note by remember(spot?.savedAtMs) { mutableStateOf(spot?.note.orEmpty()) }
    var photoVersion by remember { mutableStateOf(0) }

    LaunchedEffect(spot?.floorLabel, spot?.pillarCode, spot?.note) {
        spot?.let {
            if (floorLabel.isEmpty() && it.floorLabel.isNotEmpty()) floorLabel = it.floorLabel
            if (pillarCode.isEmpty() && it.pillarCode.isNotEmpty()) pillarCode = it.pillarCode
            if (note.isEmpty() && it.note.isNotEmpty()) note = it.note
        }
    }

    val photoBitmap = remember(spot?.photoPath, photoVersion) {
        val path = spot?.photoPath.orEmpty()
        val confined = runCatching {
            val base = context.filesDir.canonicalPath + File.separator
            path.isNotBlank() && File(path).canonicalPath.startsWith(base) && File(path).exists()
        }.getOrDefault(false)
        if (confined) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        } else null
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            if (AppPrefs.parkingSpot.value == null) {
                onSaveNow(floorLabel, pillarCode, note)
            }
            val savedPath = saveParkingBitmap(context, bmp)
            if (savedPath != null) {
                AppPrefs.updateParkingDetails(floorLabel, pillarCode, note, photoPath = savedPath)
                photoVersion++
                onToast("📷 تم إرفاق صورة الموقف بنجاح ✅")
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching { cameraLauncher.launch(null) }
                .onFailure { onToast("لا تتوفر كاميرا على هذا الجهاز — يمكنك كتابة رقم الدور والعمود") }
        } else {
            onToast("يلزم إذن الكاميرا لالتقاط صورة الموقف، أو اختر صورة من المعرض")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (AppPrefs.parkingSpot.value == null) {
                onSaveNow(floorLabel, pillarCode, note)
            }
            val savedPath = copyParkingPhotoFromUri(context, uri)
            if (savedPath != null) {
                AppPrefs.updateParkingDetails(floorLabel, pillarCode, note, photoPath = savedPath)
                photoVersion++
                onToast("🖼️ تم إرفاق صورة الموقف بنجاح ✅")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("smart_parking_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SayBlue.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.55f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.LocalParking, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(26.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("مواقف سيارتي الذكي", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                Text(
                    "احفظ الموقف مع رقم الدور والعمود وصورة سريعة",
                    color = SayTextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        val activeSpot = spot
        if (activeSpot != null) {
            val distText = userOrigin?.let {
                GeoMath.fmtDist(GeoMath.meters(it.first, it.second, activeSpot.lat, activeSpot.lng))
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0F2537),
                border = BorderStroke(1.2.dp, SayBlue.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("parking_active_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeSpot.autoSaved) "🅿️ محفوظ تلقائياً (بلوتوث)" else "🅿️ موقفك الحالي محفوظ",
                                color = Color(0xFF93C5FD),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = buildList {
                                    add(formatParkedAgo(activeSpot.savedAtMs))
                                    if (!distText.isNullOrBlank()) add("يبعد عنك $distText")
                                    if (activeSpot.btDeviceName.isNotBlank()) add(activeSpot.btDeviceName)
                                }.joinToString(" • "),
                                color = SayTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        if (activeSpot.floorLabel.isNotBlank() || activeSpot.pillarCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SayAccent.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    text = listOf(activeSpot.floorLabel, activeSpot.pillarCode)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    color = SayAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (photoBitmap != null) {
                        Image(
                            bitmap = photoBitmap.asImageBitmap(),
                            contentDescription = "صورة موقف السيارة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onNavigateToCar,
                            colors = ButtonDefaults.buttonColors(containerColor = SayGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("parking_go_car_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ودّني لسيارتي", fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                        OutlinedButton(
                            onClick = {
                                floorLabel = ""
                                pillarCode = ""
                                note = ""
                                onClearSpot()
                            },
                            border = BorderStroke(1.dp, SayRed.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(0.75f)
                                .heightIn(min = 48.dp)
                                .testTag("parking_clear_btn")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "مسح الموقف", tint = SayRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مسح", color = SayRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Button(
                onClick = { onSaveNow(floorLabel, pillarCode, note) },
                colors = ButtonDefaults.buttonColors(containerColor = SayBlue, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("parking_save_now_btn")
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("احفظ موقفي الحالي الآن 🅿️", fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
        }

        // Floor presets
        Text("رقم الدور / الطابق (اختياري)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            kFloorPresets.forEach { preset ->
                val selected = floorLabel == preset
                Surface(
                    onClick = {
                        floorLabel = if (selected) "" else preset
                        if (AppPrefs.parkingSpot.value != null) {
                            AppPrefs.updateParkingDetails(floorLabel, pillarCode, note)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) SayBlue else SayTileBg,
                    border = BorderStroke(1.dp, if (selected) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text(
                            preset,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Pillar / Gate + Note
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = pillarCode,
                onValueChange = {
                    pillarCode = it.take(24)
                    if (AppPrefs.parkingSpot.value != null) {
                        AppPrefs.updateParkingDetails(floorLabel, pillarCode, note)
                    }
                },
                label = { Text("رقم العمود / البوابة", fontSize = 12.sp) },
                placeholder = { Text("مثل: C-14 أو بوابة 3", fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = SayBlue,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.weight(1f).testTag("parking_pillar_input")
            )
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it.take(80)
                    if (AppPrefs.parkingSpot.value != null) {
                        AppPrefs.updateParkingDetails(floorLabel, pillarCode, note)
                    }
                },
                label = { Text("ملاحظة سريعة", fontSize = 12.sp) },
                placeholder = { Text("قريب من المصعد", fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = SayBlue,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.weight(1f).testTag("parking_note_input")
            )
        }

        // Play-Policy-Compliant Photo Attachment (Camera + Zero-Permission Photo Picker)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (hasCam) {
                        runCatching { cameraLauncher.launch(null) }
                            .onFailure { onToast("لا تتوفر كاميرا على هذا الجهاز — يمكنك كتابة رقم الدور والعمود") }
                    } else {
                        cameraPermLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("parking_camera_btn")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تصوير الموقف", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    runCatching {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }.onFailure {
                        onToast("معرض الصور غير متاح على هذا الجهاز")
                    }
                },
                border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("parking_gallery_btn")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("من المعرض", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (activeSpot != null) {
            OutlinedButton(
                onClick = { onSaveNow(floorLabel, pillarCode, note) },
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("تحديث موقع الموقف لإحداثياتي الحالية", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Auto-save on Bluetooth disconnect toggle
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("حفظ الموقف تلقائياً عند فصل البلوتوث", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text("يحفظ مكان سيارتك فور إطفائها مع إشعار صامت", color = SayTextSecondary, fontSize = 11.5.sp)
                }
                Switch(
                    checked = autoParkBt,
                    onCheckedChange = { AppPrefs.setAutoParkOnBtDisconnect(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = SayGreen),
                    modifier = Modifier.testTag("parking_auto_bt_switch")
                )
            }
        }
    }
}
