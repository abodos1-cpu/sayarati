package com.example.sayarati.ui.sheets

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.viewmodel.SayaratiViewModel

private val MeshPurple = Color(0xFF8B5CF6)

@Composable
fun MeshSecuritySheetContent(
    vm: SayaratiViewModel,
    isPhone: Boolean,
    onSendEmergencySms: (String) -> Unit
) {
    val context = LocalContext.current
    val meshEnabled by AppPrefs.meshEnabled.collectAsState()
    val meshHelped by AppPrefs.meshHelpedCount.collectAsState()
    val savedPhone by AppPrefs.emergencyPhone.collectAsState()
    val phoneState by vm.phone.collectAsState()
    val carStatus by CarTrackingService.status.collectAsState()

    var phoneInput by remember(savedPhone) { mutableStateOf(savedPhone) }
    val primaryTag = remember(phoneState.carId, phoneState.pairedUid) { vm.myPrimaryMeshTag() }
    val tagPreview = if (primaryTag.length >= 10) "${primaryTag.take(6)}…${primaryTag.takeLast(4)}" else "جاهز"

    fun checkBlePerms(): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
    } else true

    var blePermsOk by remember { mutableStateOf(checkBlePerms()) }
    val blePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        blePermsOk = checkBlePerms()
        if (blePermsOk) {
            vm.onMapScreenEntered(isPhone)
            vm.emitToast("✅ تم تفعيل صلاحيات البلوتوث لشبكة سيارتي")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "شبكة سيارتي والأمان",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )

        // 1. Free Community Find-My Mesh Hero Card (AirTag / Moto Tag Style)
        Surface(
            color = MeshPurple.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MeshPurple.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Filled.Hub,
                            contentDescription = "شبكة سيارتي",
                            tint = MeshPurple,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            "شبكة العثور المجانية (مثل AirTag)",
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Surface(
                        color = SayGreen.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            "مجاني",
                            color = SayGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    "أي جوال أو شاشة سيارة فيها تطبيق سيارتي تمر قرب سيارتك تلتقط إشارة البلوتوث المشفّرة وترسل لك موقعها تلقائياً وبسرّية تامة — حتى لو السيارة بدون إنترنت.",
                    color = SayTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "المشاركة التلقائية في الشبكة",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (meshEnabled) "شغال — جهازك يساعد الآخرين ويستفيد منهم" else "متوقف حالياً",
                            color = if (meshEnabled) SayGreen else SayTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = meshEnabled,
                        onCheckedChange = {
                            AppPrefs.setMeshEnabled(it)
                            vm.emitToast(
                                if (it) "🌐 تم تفعيل شبكة سيارتي المجانية"
                                else "تم إيقاف المشاركة في الشبكة"
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MeshPurple
                        ),
                        modifier = Modifier.testTag("mesh_enabled_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MeshStatPill(
                        label = "رمز سيارتك المشفّر",
                        value = tagPreview,
                        accent = MeshPurple,
                        modifier = Modifier.weight(1f)
                    )
                    MeshStatPill(
                        label = "بلاغات ساهمت بها",
                        value = "$meshHelped رصد",
                        accent = SayGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!blePermsOk && Build.VERSION.SDK_INT >= 31) {
                    Button(
                        onClick = {
                            blePermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.BLUETOOTH_SCAN,
                                    Manifest.permission.BLUETOOTH_ADVERTISE,
                                    Manifest.permission.BLUETOOTH_CONNECT
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MeshPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("grant_ble_mesh_perm_btn")
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("منح صلاحية البلوتوث لتشغيل الشبكة", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2. 4-Channel Automatic Fallback Priority
        Surface(
            color = Color.White.copy(alpha = 0.05f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "قنوات التتبع التلقائي (أي خيار متاح يشتغل فوراً)",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                val netActive = if (isPhone) phoneState.source == "net" || phoneState.source == "both" else carStatus.netOk
                val btActive = if (isPhone) phoneState.source == "bt" || phoneState.source == "both" else carStatus.btOk
                val meshActive = if (isPhone) phoneState.source == "mesh" else (carStatus.btOk && meshEnabled)

                ChannelStepRow(
                    step = "1",
                    icon = Icons.Filled.CloudDone,
                    title = "الإنترنت المباشر",
                    subtitle = "تحديث حي ومستمر مع مزامنة الرحلات وكشتاتك",
                    color = SayGreen,
                    active = netActive
                )
                ChannelStepRow(
                    step = "2",
                    icon = Icons.Filled.Bluetooth,
                    title = "بلوتوث مباشر (بدون نت)",
                    subtitle = "يربط جوالك بالسيارة مباشرة إذا كنت قريب منها",
                    color = SayBlue,
                    active = btActive
                )
                ChannelStepRow(
                    step = "3",
                    icon = Icons.Filled.Hub,
                    title = "شبكة مستخدمي سيارتي (بدون نت)",
                    subtitle = "أقرب مستخدم سيارتي يمر بالسيارة يرسل لك موقعها فوراً",
                    color = MeshPurple,
                    active = meshActive
                )
                ChannelStepRow(
                    step = "4",
                    icon = Icons.Filled.Sms,
                    title = "رسالة طوارئ SMS (بدون نت)",
                    subtitle = "إرسال فوري للإحداثيات ورابط الخريطة عبر شبكة الجوال",
                    color = SayAccent,
                    active = savedPhone.isNotBlank()
                )
            }
        }

        // 3. Emergency SMS Section (Play-compliant zero-permission ACTION_SENDTO smsto:)
        Surface(
            color = SayAccent.copy(alpha = 0.10f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Sms,
                        contentDescription = "رسالة طوارئ SMS",
                        tint = SayAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "إرسال الموقع عبر SMS بدون إنترنت",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    "احفظ رقم جوالك أو رقم الطوارئ لإرسال إحداثيات الموقع والسرعة ورابط الخريطة بضغطة واحدة عبر رسالة نصية عند انقطاع النت.",
                    color = SayTextSecondary,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("رقم الطوارئ أو المالك") },
                        placeholder = { Text("05XXXXXXXX") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = SayAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedLabelColor = SayAccent,
                            unfocusedLabelColor = SayTextSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("emergency_phone_input")
                    )
                    OutlinedButton(
                        onClick = {
                            AppPrefs.setEmergencyPhone(phoneInput)
                            vm.emitToast("تم حفظ رقم الطوارئ ✅")
                        },
                        border = BorderStroke(1.dp, SayAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("save_emergency_phone_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = "حفظ", tint = SayAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حفظ", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = {
                        val target = phoneInput.trim()
                        if (target.isNotEmpty() && target != savedPhone) {
                            AppPrefs.setEmergencyPhone(target)
                        }
                        onSendEmergencySms(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SayAccent,
                        contentColor = Color(0xFF0A0F16)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("send_emergency_sms_btn")
                ) {
                    Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "إرسال الموقع الآن عبر SMS (بدون نت)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        // 4. Share App to Grow the Community Mesh
        OutlinedButton(
            onClick = {
                val shareBody = "جرّب تطبيق «سيارتي» المجاني! خرائط بر وكشتات سعودية دقيقة + تتبع سيارتك بالنت والبلوتوث + شبكة عثور مجانية مثل AirTag بدون اشتراك. كل ما كثر مستخدمي التطبيق صارت شبكة حماية السيارات أقوى للجميع!"
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "تطبيق سيارتي — شبكة حماية السيارات وخرائط البر")
                    putExtra(Intent.EXTRA_TEXT, shareBody)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "شارك تطبيق سيارتي لتكبير الشبكة"))
                }
            },
            border = BorderStroke(1.dp, MeshPurple.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("share_mesh_network_btn")
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, tint = MeshPurple, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "شارك التطبيق مع أصحابك لتقوية شبكة العثور المجانية",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun MeshStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF0B121C),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, color = SayTextSecondary, fontSize = 10.sp, maxLines = 1, softWrap = false)
            Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun ChannelStepRow(
    step: String,
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Color,
    active: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = if (active) color.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (active) color else Color.White.copy(alpha = 0.12f))
        ) {
            Icon(
                icon,
                contentDescription = title,
                tint = if (active) color else SayTextSecondary,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "$step. $title",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (active) {
                    Surface(
                        color = color.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            "نشط",
                            color = color,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(subtitle, color = SayTextSecondary, fontSize = 11.sp)
        }
    }
}
