package com.example.sayarati.ui.sheets

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.service.BleBeaconHelper
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.service.DiscoveredBleTag
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.viewmodel.BleTagRadarState
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import java.util.Locale

private val MeshPurple = Color(0xFF8B5CF6)
private val TagTeal = Color(0xFF14B8A6)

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
    val pairedTag by AppPrefs.pairedBleTag.collectAsState()
    val traccarCfg by AppPrefs.traccarConfig.collectAsState()
    val phoneState by vm.phone.collectAsState()
    val carStatus by CarTrackingService.status.collectAsState()
    val discoveredTags by vm.discoveredBleTags.collectAsState()
    val isDiscoveringTags by vm.isDiscoveringBleTags.collectAsState()
    val tagRadar by vm.tagRadar.collectAsState()

    val longRangeSupported = remember { vm.isLongRangeBleSupported() }
    val stolenActive = if (isPhone) phoneState.stolenMode else carStatus.stolenMode
    var showStolenConfirm by remember { mutableStateOf(false) }
    var phoneInput by remember(savedPhone) { mutableStateOf(savedPhone) }
    var showTagScanner by remember { mutableStateOf(false) }
    var pendingStartTagScan by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { vm.stopBleTagDiscovery() }
    }

    val primaryTag = remember(phoneState.carId, phoneState.pairedUid) { vm.myPrimaryMeshTag() }
    val tagPreview = if (primaryTag.length >= 10) "${primaryTag.take(6)}…${primaryTag.takeLast(4)}" else "جاهز"

    fun checkBlePerms(): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else true

    var blePermsOk by remember { mutableStateOf(checkBlePerms()) }
    val blePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        blePermsOk = checkBlePerms()
        if (blePermsOk) {
            vm.onMapScreenEntered(isPhone)
            if (pendingStartTagScan) {
                pendingStartTagScan = false
                showTagScanner = true
                vm.startBleTagDiscovery()
            } else {
                vm.emitToast("✅ تم تفعيل صلاحيات البلوتوث لشبكة سيارتي")
            }
        } else {
            pendingStartTagScan = false
        }
    }

    fun requestBleAndScanTags() {
        if (blePermsOk || Build.VERSION.SDK_INT < 31) {
            showTagScanner = true
            vm.startBleTagDiscovery()
        } else {
            pendingStartTagScan = true
            blePermLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            )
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

        // 0. Emergency Anti-Theft Stolen Mode Card
        Surface(
            color = if (stolenActive) SayRed.copy(alpha = 0.22f) else SayRed.copy(alpha = 0.09f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(if (stolenActive) 1.5.dp else 1.dp, SayRed.copy(alpha = if (stolenActive) 0.85f else 0.4f)),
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
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = "وضع السرقة الطارئ",
                        tint = if (stolenActive) Color(0xFFFCA5A5) else SayRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "وضع الطوارئ: السيارة مسروقة",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            if (stolenActive) "نشط الآن — تتبع كل ثانية + BLE مدى طويل + قفل الشاشة"
                            else "يرفع التتبع لأقصى سرعة ويقفل إعدادات شاشة السيارة بـ PIN",
                            color = if (stolenActive) Color(0xFFFECACA) else SayTextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    Surface(
                        color = (if (stolenActive) SayRed else Color.White).copy(alpha = if (stolenActive) 0.35f else 0.10f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            if (stolenActive) "طوارئ نشطة" else "جاهز",
                            color = if (stolenActive) Color.White else SayTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                if (isPhone) {
                    Button(
                        onClick = { showStolenConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (stolenActive) Color(0xFF1E293B) else SayRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("toggle_stolen_mode_btn")
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (stolenActive) "إلغاء وضع السرقة والعودة للوضع الطبيعي" else "تفعيل وضع السرقة الآن",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                } else if (stolenActive) {
                    Text(
                        "🔒 الشاشة في وضع الحماية الطارئ: البث السحابي كل ثانية وبلوتوث المدى الطويل يعملان بأقصى طاقة، ولا يمكن إيقاف التتبع إلا برمز PIN المالك أو من جوال المالك.",
                        color = Color(0xFFFECACA),
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        if (showStolenConfirm) {
            AlertDialog(
                onDismissRequest = { showStolenConfirm = false },
                containerColor = Color(0xFF111827),
                titleContentColor = Color.White,
                textContentColor = SayTextSecondary,
                title = {
                    Text(
                        if (stolenActive) "إلغاء وضع السرقة؟" else "تفعيل وضع «السيارة مسروقة»؟",
                        fontWeight = FontWeight.Black
                    )
                },
                text = {
                    Text(
                        if (stolenActive) {
                            "سيعود تطبيق شاشة السيارة لوضع التتبع الطبيعي ويُفك قفل الطوارئ عن الإعدادات."
                        } else {
                            "سيتم إرسال أمر فوري لشاشة سيارتك لرفع الموقع كل ثانية بأقصى سرعة، وتشغيل بث BLE طويل المدى بأعلى معدل، وقفل الإعدادات وإيقاف التتبع برمز PIN المالك، وتفعيل التبديل التلقائي لقطعة OBD-II."
                        },
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showStolenConfirm = false
                            vm.setStolenMode(!stolenActive)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (stolenActive) SayGreen else SayRed
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_stolen_mode_btn")
                    ) {
                        Text(
                            if (stolenActive) "نعم، إلغاء" else "نعم، تفعيل الطوارئ",
                            color = Color.White,
                            fontWeight = FontWeight.Black
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showStolenConfirm = false },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("تراجع", color = SayTextSecondary, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // 1. Free Community Find-My Mesh Hero Card (Dual-PHY + Encrypted S2)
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
                    "أي جوال أو شاشة سيارة فيها تطبيق سيارتي تمر قرب سيارتك تلتقط إشارة البلوتوث المشفّرة وترسل لك موقعها تلقائياً وبسرّية تامة (الإحداثيات الداخلية مشفّرة لمفتاحك فقط).",
                    color = SayTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )

                // Long-Range Coded PHY & Privacy status badge
                Surface(
                    color = Color(0xFF0B121C),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        (if (longRangeSupported) TagTeal else SayBlue).copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (longRangeSupported) TagTeal else SayBlue)
                        )
                        Text(
                            if (longRangeSupported) {
                                "بث مزدوج نشط: قياسي (1M) + مدى طويل (BLE 5.0 Coded PHY) • إحداثيات مشفّرة"
                            } else {
                                "بث قياسي متوافق (1M PHY) • إحداثيات S2 مشفّرة بمفتاح السيارة"
                            },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp
                        )
                    }
                }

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

        // 2. External Hidden BLE Tag (iBeacon / Air-style tag) + Live RSSI Proximity Radar
        BleTagSectionCard(
            pairedTag = pairedTag,
            tagRadar = tagRadar,
            isDiscovering = isDiscoveringTags,
            discoveredTags = discoveredTags,
            showScanner = showTagScanner || pairedTag == null && isDiscoveringTags,
            onStartScan = { requestBleAndScanTags() },
            onStopScan = {
                vm.stopBleTagDiscovery()
                if (pairedTag != null) showTagScanner = false
            },
            onPairTag = { tag ->
                vm.pairBleTag(tag)
                showTagScanner = false
            },
            onRemoveTag = {
                vm.unpairBleTag()
                showTagScanner = false
            },
            onStartRadar = {
                if (blePermsOk || Build.VERSION.SDK_INT < 31) {
                    vm.startTagRadarBoost()
                } else {
                    blePermLauncher.launch(
                        arrayOf(
                            Manifest.permission.BLUETOOTH_SCAN,
                            Manifest.permission.BLUETOOTH_ADVERTISE,
                            Manifest.permission.BLUETOOTH_CONNECT
                        )
                    )
                }
            }
        )

        // 3. 4-Channel Automatic Fallback Priority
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
                val obdActive = isPhone && phoneState.source == "obd"
                val btActive = if (isPhone) {
                    phoneState.source == "bt" || phoneState.source == "both" || tagRadar.active
                } else {
                    carStatus.btOk
                }
                val meshActive = if (isPhone) phoneState.source == "mesh" else (carStatus.btOk && meshEnabled)

                ChannelStepRow(
                    step = "1",
                    icon = Icons.Filled.CloudDone,
                    title = "شاشة السيارة (إنترنت مباشر)",
                    subtitle = "تحديث حي ومستمر مع مزامنة الرحلات وكشتاتك",
                    color = SayGreen,
                    active = netActive
                )
                ChannelStepRow(
                    step = "2",
                    icon = Icons.Filled.Router,
                    title = if (traccarCfg.isConfigured) "قطعة OBD-II المخفية (Traccar)" else "قطعة OBD-II المخفية (اختياري)",
                    subtitle = when {
                        obdActive -> "نشطة الآن على الخريطة بدلاً من الشاشة${phoneState.obdBatteryPct?.let { " • البطارية $it%" }.orEmpty()}"
                        traccarCfg.isConfigured -> "مجهّزة — تتولى التتبع تلقائياً إذا انقطعت الشاشة أكثر من 60 ثانية"
                        else -> "يمكنك ربطها من الإعدادات للتتبع الاحتياطي عند إطفاء الشاشة"
                    },
                    color = Color(0xFF06B6D4),
                    active = obdActive || traccarCfg.isConfigured
                )
                ChannelStepRow(
                    step = "3",
                    icon = Icons.Filled.Bluetooth,
                    title = if (pairedTag != null) "بلوتوث مباشر + قطعة ${pairedTag!!.name}" else "بلوتوث مباشر (بدون نت)",
                    subtitle = if (pairedTag != null) {
                        "يربط جوالك بالشاشة أو بقطعة التتبع المخفية حتى لو الشاشة طافية"
                    } else {
                        "يربط جوالك بالسيارة مباشرة (مدى قياسي وطويل) إذا كنت قريب منها"
                    },
                    color = SayBlue,
                    active = btActive
                )
                ChannelStepRow(
                    step = "4",
                    icon = Icons.Filled.Hub,
                    title = "شبكة مستخدمي سيارتي (بدون نت)",
                    subtitle = "أقرب مستخدم سيارتي يمر بالسيارة يرسل لك موقعها فوراً",
                    color = MeshPurple,
                    active = meshActive
                )
                ChannelStepRow(
                    step = "5",
                    icon = Icons.Filled.Sms,
                    title = "رسالة طوارئ SMS (بدون نت)",
                    subtitle = "إرسال فوري للإحداثيات ورابط الخريطة عبر شبكة الجوال",
                    color = SayAccent,
                    active = savedPhone.isNotBlank()
                )
            }
        }

        // 4. Emergency SMS Section (Play-compliant zero-permission ACTION_SENDTO smsto:)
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

        // 5. Share App to Grow the Community Mesh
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
private fun BleTagSectionCard(
    pairedTag: AppPrefs.BleTagConfig?,
    tagRadar: BleTagRadarState,
    isDiscovering: Boolean,
    discoveredTags: List<DiscoveredBleTag>,
    showScanner: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairTag: (DiscoveredBleTag) -> Unit,
    onRemoveTag: () -> Unit,
    onStartRadar: () -> Unit
) {
    Surface(
        color = TagTeal.copy(alpha = 0.11f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TagTeal.copy(alpha = 0.42f)),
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
                Icon(
                    Icons.Filled.Radar,
                    contentDescription = "قطعة تتبع بلوتوث",
                    tint = TagTeal,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "قطعة تتبع بلوتوث مخفية (BLE Tag)",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "تعمل مع رادار القرب (RSSI) حتى لو طُفيت شاشة السيارة",
                        color = SayTextSecondary,
                        fontSize = 11.sp
                    )
                }
                if (pairedTag != null) {
                    Surface(
                        color = (if (tagRadar.active) SayGreen else TagTeal).copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            if (tagRadar.active) "إشارة حية" else "مربوطة",
                            color = if (tagRadar.active) SayGreen else TagTeal,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (pairedTag != null && !showScanner) {
                // Saved BLE Tag details + live RSSI Proximity Radar
                Surface(
                    color = Color(0xFF0B121C),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TagTeal.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    pairedTag.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append(tagTypeLabelArabic(pairedTag.tagType))
                                        if (pairedTag.address.isNotBlank()) append(" • ${pairedTag.address}")
                                    },
                                    color = SayTextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = TagTeal.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    tagTypeBadgeShort(pairedTag.tagType),
                                    color = TagTeal,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Live RSSI Proximity Radar Meter
                        val rssi = tagRadar.smoothedRssi?.toInt() ?: tagRadar.rssi
                        val normalizedStrength = if (tagRadar.active && rssi != null) {
                            ((rssi + 100f) / 55f).coerceIn(0.08f, 1f)
                        } else {
                            0f
                        }
                        val animatedProgress by animateFloatAsState(
                            targetValue = normalizedStrength,
                            label = "ble_tag_radar_progress"
                        )
                        val meterColor = when {
                            !tagRadar.active || rssi == null -> SayTextSecondary
                            rssi >= -65 -> SayGreen
                            rssi >= -80 -> SayAccent
                            else -> SayBlue
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    if (tagRadar.active && rssi != null) {
                                        tagRadar.proximityLabel.ifBlank { BleBeaconHelper.proximityCueArabic(rssi) }
                                    } else {
                                        "بانتظار إشارة القطعة — اضغط «رادار القرب» واقترب"
                                    },
                                    color = if (tagRadar.active) Color.White else SayTextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (tagRadar.active && rssi != null) {
                                    val distStr = tagRadar.distanceMeters?.let {
                                        String.format(Locale.US, "~%.1f م", it)
                                    }.orEmpty()
                                    Text(
                                        "$rssi dBm ${if (distStr.isNotBlank()) "• $distStr" else ""}",
                                        color = meterColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = meterColor,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("ble_tag_rssi_meter")
                            )
                        }
                    }
                }

                // Radar Boost + Change + Remove Buttons (all >= 48.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartRadar,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TagTeal,
                            contentColor = Color(0xFF061316)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ble_tag_radar_btn")
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("رادار القرب (RSSI)", fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                    OutlinedButton(
                        onClick = onStartScan,
                        border = BorderStroke(1.dp, TagTeal.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rescan_ble_tag_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "تغيير القطعة", tint = TagTeal, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = onRemoveTag,
                        border = BorderStroke(1.dp, SayRed.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("remove_ble_tag_btn")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "إزالة القطعة", tint = SayRed, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                // Unpaired OR Actively Scanning for Nearby BLE Tags
                Text(
                    "اربط قطعة تتبع صغيرة (iBeacon / AirTag / SmartTag / Tile) مخفية داخل السيارة ليقرأ جوالك قوة إشارتها (RSSI) ويعثر عليها حتى لو كانت الشاشة مطفية تماماً.",
                    color = SayTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )

                Button(
                    onClick = { if (isDiscovering) onStopScan() else onStartScan() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDiscovering) Color(0xFF1E293B) else TagTeal,
                        contentColor = if (isDiscovering) Color.White else Color(0xFF061316)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_ble_tag_btn")
                ) {
                    if (isDiscovering) {
                        CircularProgressIndicator(
                            color = TagTeal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("جاري مسح الأجهزة القريبة… (اضغط للإيقاف)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة قطعة تتبع بلوتوث (BLE Tag)", fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }

                if (showScanner || isDiscovering || discoveredTags.isNotEmpty()) {
                    if (discoveredTags.isEmpty() && isDiscovering) {
                        Surface(
                            color = Color(0xFF0B121C),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.BluetoothSearching,
                                    contentDescription = null,
                                    tint = TagTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    "قرّب الجوال من قطعة التتبع (iBeacon أو AirTag أو SmartTag) لتظهر هنا فوراً…",
                                    color = SayTextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    } else if (discoveredTags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "الأجهزة والقطع القريبة (اضغط للربط):",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            discoveredTags.take(8).forEach { tag ->
                                DiscoveredTagRow(
                                    tag = tag,
                                    onPair = { onPairTag(tag) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredTagRow(
    tag: DiscoveredBleTag,
    onPair: () -> Unit
) {
    val signalColor = when {
        tag.rssi >= -65 -> SayGreen
        tag.rssi >= -80 -> SayAccent
        else -> SayBlue
    }
    Surface(
        color = Color(0xFF0B121C),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onPair)
            .testTag("pair_ble_tag_item_${tag.address}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = signalColor.copy(alpha = 0.18f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    tagTypeBadgeShort(tag.tagType),
                    color = signalColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tag.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${tag.address} • ${tag.rssi} dBm (${BleBeaconHelper.rssiQualityArabic(tag.rssi)})",
                    color = SayTextSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = TagTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    "ربط",
                    color = TagTeal,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

private fun tagTypeBadgeShort(tagType: String): String = when (tagType) {
    "ibeacon" -> "iBeacon"
    "findmy" -> "Air/Find"
    "smarttag" -> "SmartTag"
    "tile" -> "Tile"
    else -> "BLE"
}

private fun tagTypeLabelArabic(tagType: String): String = when (tagType) {
    "ibeacon" -> "قطعة iBeacon"
    "findmy" -> "قطعة AirTag / Find My"
    "smarttag" -> "Samsung SmartTag"
    "tile" -> "قطعة Tile"
    else -> "قطعة بلوتوث BLE"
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
