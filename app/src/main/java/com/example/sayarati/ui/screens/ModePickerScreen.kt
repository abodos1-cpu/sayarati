package com.example.sayarati.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.model.AppMode
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBg
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg

@Composable
fun ModePickerScreen(
    onCarPicked: () -> Unit,
    onPhonePicked: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showCarNameDialog by remember { mutableStateOf(false) }
    var carNameInput by remember { mutableStateOf(AppPrefs.carName) }
    var pendingMode by remember { mutableStateOf<AppMode?>(null) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        when (pendingMode) {
            AppMode.CAR -> {
                AppPrefs.ensureCarId()
                AppPrefs.carName = carNameInput.trim().ifEmpty { "سيارتي" }
                AppPrefs.setMode(AppMode.CAR)
                onCarPicked()
            }
            AppMode.PHONE -> {
                AppPrefs.setMode(AppMode.PHONE)
                onPhonePicked()
            }
            else -> Unit
        }
        pendingMode = null
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF162232), SayBg, Color(0xFF0A1018))
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        val isWideCarScreen = maxWidth >= 600.dp
        val isCompactHeight = maxHeight < 520.dp
        Column(
            modifier = Modifier
                .widthIn(max = if (isWideCarScreen) 860.dp else 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (isCompactHeight) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(if (isCompactHeight) 58.dp else 84.dp)
                    .background(SayAccent.copy(alpha = 0.16f), CircleShape)
            ) {
                Icon(
                    Icons.Filled.DirectionsCar,
                    contentDescription = "شعار سيارتي",
                    tint = SayAccent,
                    modifier = Modifier.size(if (isCompactHeight) 32.dp else 46.dp)
                )
            }
            Spacer(Modifier.height(if (isCompactHeight) 8.dp else 16.dp))
            Text(
                "سيارتي",
                color = Color.White,
                fontSize = if (isCompactHeight) 26.sp else 36.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "تتبع سيارتك وخرائط البر والكشتات والملاحة بالعربي",
                color = SayTextSecondary,
                fontSize = if (isCompactHeight) 13.sp else 15.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(if (isCompactHeight) 12.dp else 24.dp))
            Text(
                "يعمل مستقل على جوالك أو شاشة السيارة — والربط بينهما اختياري",
                color = SayTextSecondary,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(if (isCompactHeight) 10.dp else 16.dp))

            if (isWideCarScreen) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        RoleCard(
                            icon = Icons.Filled.DirectionsCar,
                            accent = SayAccent,
                            title = "وضع السيارة (شاشة السيارة)",
                            subtitle = "يسجّل مسار الرحلات ويبث إشارة شبكة سيارتي + إرسال تلقائي عبر الإنترنت أو البلوتوث مع خرائط البر وعداد السرعة",
                            tag = "pick_car_mode_btn",
                            onClick = { showCarNameDialog = true }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        RoleCard(
                            icon = Icons.Filled.PhoneAndroid,
                            accent = SayBlue,
                            title = "وضع الجوال (مستقل + متابعة)",
                            subtitle = "يعمل كامل بخرائط البر وعداد السرعة، ويستقبل موقع سيارتك تلقائياً عبر النت أو البلوتوث أو شبكة سيارتي + طوارئ SMS",
                            tag = "pick_phone_mode_btn",
                            onClick = {
                                pendingMode = AppMode.PHONE
                                permLauncher.launch(permissions)
                            }
                        )
                    }
                }
            } else {
                RoleCard(
                    icon = Icons.Filled.DirectionsCar,
                    accent = SayAccent,
                    title = "وضع السيارة (شاشة أو جوال مستقل)",
                    subtitle = "يسجّل مسار الرحلات ويبث إشارة شبكة سيارتي المجانية (مثل AirTag) + إرسال تلقائي عبر الإنترنت أو البلوتوث أو طوارئ SMS، مع خرائط البر وعداد السرعة",
                    tag = "pick_car_mode_btn",
                    onClick = { showCarNameDialog = true }
                )
                Spacer(Modifier.height(14.dp))
                RoleCard(
                    icon = Icons.Filled.PhoneAndroid,
                    accent = SayBlue,
                    title = "وضع الجوال (مستقل + متابعة السيارة)",
                    subtitle = "يعمل كامل بخرائط البر وتسجيل المسار وعداد السرعة، ويستقبل موقع سيارتك تلقائياً عبر النت أو البلوتوث أو شبكة مستخدمي سيارتي + طوارئ SMS",
                    tag = "pick_phone_mode_btn",
                    onClick = {
                        pendingMode = AppMode.PHONE
                        permLauncher.launch(permissions)
                    }
                )
            }
            Spacer(Modifier.height(if (isCompactHeight) 14.dp else 24.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("picker_settings_btn"),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = SayTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("المفاتيح والإعدادات (اختياري)", color = SayTextSecondary)
            }
        }
    }

    if (showCarNameDialog) {
        AlertDialog(
            onDismissRequest = { showCarNameDialog = false },
            containerColor = Color(0xFF162130),
            title = { Text("اسم سيارتك", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "هذا الاسم بيظهر على جوالك لما تربطه بالسيارة:",
                        color = SayTextSecondary,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = carNameInput,
                        onValueChange = { carNameInput = it },
                        singleLine = true,
                        label = { Text("مثال: باترول / لاندكروزر") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("car_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCarNameDialog = false
                        pendingMode = AppMode.CAR
                        permLauncher.launch(permissions)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                    modifier = Modifier.testTag("confirm_car_mode_btn")
                ) {
                    Text("تشغيل وضع السيارة", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCarNameDialog = false }) {
                    Text("إلغاء", color = SayTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun RoleCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(22.dp),
        color = SayTileBg,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .background(accent.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(32.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, color = SayTextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}
