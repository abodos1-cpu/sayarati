package com.example.sayarati.ui.sheets

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.sayarati.data.Keys
import com.example.sayarati.service.BundledArabicVoicePack
import com.example.sayarati.service.CustomSaudiVoicePack
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.PremiumSaudiVoiceClients
import com.example.sayarati.service.SaudiVoiceSource
import com.example.sayarati.service.VoiceCueSlot
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg

@Composable
fun VoiceAlertsSheetContent(
    speedLimitFallback: Int,
    onEditSpeedLimit: () -> Unit
) {
    val context = LocalContext.current
    val masterOn by VoiceEngine.enabled.collectAsState()
    val speedOn by VoiceEngine.speedAlert.collectAsState()
    val offTrailOn by VoiceEngine.offTrailAlert.collectAsState()
    val convoyOn by VoiceEngine.convoyAlert.collectAsState()
    val hazardOn by VoiceEngine.hazardAlert.collectAsState()

    val humorOn by HumanArabicVoiceService.humorEnabled.collectAsState()
    val selectedSource by HumanArabicVoiceService.selectedSource.collectAsState()
    val humanStatus by HumanArabicVoiceService.statusNote.collectAsState()
    val activeEngine by HumanArabicVoiceService.activeEngineBadge.collectAsState()
    val prewarmProgress by HumanArabicVoiceService.prewarmProgress.collectAsState()
    val cachedCount by HumanArabicVoiceService.cachedCount.collectAsState()
    val totalCommon = HumanArabicVoiceService.commonNavPhrases.size

    val recordedIds by CustomSaudiVoicePack.recordedIds.collectAsState()
    val activeRecordingId by CustomSaudiVoicePack.activeRecordingSlotId.collectAsState()

    // 0 = Cloud Human Voice (Gemini / ElevenLabs / Lahajati), 1 = Waze-style Offline Voice Pack Studio (ZIP / Record / URL)
    var activeTab by remember { mutableIntStateOf(0) }
    var studioMessage by remember { mutableStateOf<String?>(null) }
    var showUrlDownloadBox by remember { mutableStateOf(false) }
    var zipDownloadUrl by remember { mutableStateOf("") }
    var zipDownloading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // API key fields for ElevenLabs & Lahajati (entered optionally by user — never hardcoded)
    var elevenKey by remember { mutableStateOf(Keys.elevenLabs) }
    var elevenVoiceId by remember { mutableStateOf(Keys.elevenLabsVoiceId) }
    var lahajatiKey by remember { mutableStateOf(Keys.lahajati) }
    var lahajatiVoiceId by remember { mutableStateOf(Keys.lahajatiVoiceId) }
    var showApiKeyPanel by remember { mutableStateOf(false) }

    // Pending slot for permission or file import
    var pendingRecordSlot by remember { mutableStateOf<VoiceCueSlot?>(null) }
    var pendingImportSlot by remember { mutableStateOf<VoiceCueSlot?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val slot = pendingRecordSlot
        pendingRecordSlot = null
        if (granted && slot != null) {
            if (CustomSaudiVoicePack.startRecording(slot)) {
                studioMessage = "🎙️ جاري التسجيل لعبارة: ${slot.title} — اضغط إيقاف عند الانتهاء"
            } else {
                studioMessage = "⚠️ تعذّر فتح الميكروفون على هذا الجهاز"
            }
        } else if (!granted) {
            studioMessage = "⚠️ يرجى السماح بصلاحية الميكروفون للتسجيل"
        }
    }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val slot = pendingImportSlot
        pendingImportSlot = null
        if (uri != null && slot != null) {
            val ok = CustomSaudiVoicePack.importAudioFromUri(context, slot, uri)
            studioMessage = if (ok) {
                "✅ تم استيراد الصوت السعودي لعبارة «${slot.title}» ويعمل الآن بدون نت!"
            } else {
                "⚠️ الملف المختار ليس ملف صوت صالح (MP3 / M4A / WAV / OGG)"
            }
        }
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val (_, msg) = CustomSaudiVoicePack.importVoicePackZip(context, uri)
                studioMessage = msg
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            val exported = CustomSaudiVoicePack.exportVoicePackZip(context, uri)
            studioMessage = if (exported > 0) {
                "✅ تم تصدير حزمتك ($exported عبارة) كملف ZIP جاهز للمشاركة أو النقل لشاشة السيارة!"
            } else {
                "⚠️ سجّل أو استورد عبارة واحدة على الأقل قبل التصدير"
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (CustomSaudiVoicePack.activeRecordingSlotId.value != null) {
                CustomSaudiVoicePack.stopRecording(save = false)
            }
        }
    }

    fun triggerRecord(slot: VoiceCueSlot) {
        if (activeRecordingId == slot.id) {
            val saved = CustomSaudiVoicePack.stopRecording(save = true)
            studioMessage = if (saved != null) {
                "✅ تم حفظ تسجيل «${slot.title}» وسيشتغل بدون نت في الملاحة!"
            } else {
                "⚠️ التسجيل قصير جداً، حاول مرة ثانية"
            }
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            if (CustomSaudiVoicePack.startRecording(slot)) {
                studioMessage = "🎙️ جاري التسجيل لعبارة: ${slot.title} — انطق العبارة ثم اضغط إيقاف"
            } else {
                studioMessage = "⚠️ تعذّر فتح الميكروفون حالياً"
            }
        } else {
            pendingRecordSlot = slot
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = SayAccent, modifier = Modifier.size(24.dp))
            Text("الصوت السعودي البشري وتنبيهات الطريق", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }

        VoiceToggleRow(
            title = "تفعيل التوجيه بالصوت السعودي البشري",
            sub = if (masterOn) "النشط: $activeEngine • مسجّل مخصص: ${recordedIds.size}/${VoiceCueSlot.entries.size}" else "الصوت مكتوم حالياً",
            checked = masterOn,
            onToggle = { VoiceEngine.toggle() },
            tag = "voice_master_switch"
        )

        // Two focused tabs: Cloud Human Voice (ElevenLabs/Lahajati/Auto) vs Waze-style Offline Voice Studio
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { activeTab = 0 },
                shape = RoundedCornerShape(12.dp),
                color = if (activeTab == 0) SayAccent else SayTileBg,
                border = BorderStroke(1.dp, if (activeTab == 0) SayAccent else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("voice_tab_cloud")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("صوت سحابي / API", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Surface(
                onClick = { activeTab = 1 },
                shape = RoundedCornerShape(12.dp),
                color = if (activeTab == 1) SayGreen else SayTileBg,
                border = BorderStroke(1.dp, if (activeTab == 1) SayGreen else Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("voice_tab_studio")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "حزمة ZIP / تسجيل (${recordedIds.size}/${VoiceCueSlot.entries.size})",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        if (activeTab == 1) {
            // ---- TAB 2: Waze-Style 100% Offline Saudi Voice Pack Studio (ZIP / URL / Record / MP3) ----
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF142420),
                border = BorderStroke(1.5.dp, SayGreen.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("custom_voice_studio_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "حزمة الصوت السعودية (مثل Waze — بدون نت وصفر صوت آلي)",
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        "استورد حزمة ZIP دفعة واحدة، أو حمّلها من رابط مباشر، أو سجّل العبارات بصوتك/صوت ربعك. تعمل فوراً بدون نت وبسرعة 0 مللي ثانية!",
                        color = SayTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )

                    // Row 1: 1-Tap Import ZIP + Export ZIP
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = SayGreen,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_voice_zip_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.FolderZip, contentDescription = "استيراد حزمة ZIP", tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("استيراد ZIP", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                        Surface(
                            onClick = {
                                exportZipLauncher.launch("sayarati_saudi_voice_pack.zip")
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = SayBlue.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_voice_zip_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "تصدير الحزمة ZIP", tint = SayBlue, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تصدير ZIP", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    // Row 2: Download from Direct URL + Copy Saudi Scripts List
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = { showUrlDownloadBox = !showUrlDownloadBox },
                            shape = RoundedCornerShape(12.dp),
                            color = SayAccent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("toggle_zip_url_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Link, contentDescription = "تحميل حزمة من رابط", tint = SayAccent, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تحميل من رابط", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        Surface(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("sayarati_saudi_scripts", CustomSaudiVoicePack.buildCopyableScriptsText()))
                                studioMessage = "✅ تم نسخ قائمة الـ 14 عبارة السعودية وأسماء ملفاتها — الصقها في لهجتي أو ElevenLabs!"
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("copy_saudi_scripts_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ قائمة العبارات", tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("نسخ العبارات", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    if (showUrlDownloadBox) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0E1B18),
                            border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "الصق رابط ملف ZIP مباشر (Google Drive أو GitHub أو OsmAnd):",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedTextField(
                                    value = zipDownloadUrl,
                                    onValueChange = { zipDownloadUrl = it },
                                    singleLine = true,
                                    placeholder = { Text("https://.../saudi_voice.zip", color = SayMuted, fontSize = 12.sp) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SayAccent,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("zip_url_input")
                                )
                                Button(
                                    onClick = {
                                        if (!zipDownloading && zipDownloadUrl.isNotBlank()) {
                                            zipDownloading = true
                                            studioMessage = "⏳ جاري تحميل وفك حزمة الصوت من الرابط…"
                                            coroutineScope.launch {
                                                val (_, msg) = CustomSaudiVoicePack.downloadVoicePackFromUrl(context, zipDownloadUrl)
                                                studioMessage = msg
                                                zipDownloading = false
                                                showUrlDownloadBox = false
                                            }
                                        }
                                    },
                                    enabled = !zipDownloading && zipDownloadUrl.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("download_zip_url_confirm_btn")
                                ) {
                                    Text(
                                        if (zipDownloading) "جاري التحميل…" else "تحميل وتثبيت الحزمة الآن",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    studioMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                msg,
                                color = SayGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }

                    VoiceCueSlot.entries.forEach { slot ->
                        val isRecorded = slot.id in recordedIds
                        val isRecordingThis = activeRecordingId == slot.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isRecordingThis) SayRed.copy(alpha = 0.22f)
                            else if (isRecorded) SayGreen.copy(alpha = 0.14f)
                            else Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(
                                1.dp,
                                if (isRecordingThis) SayRed else if (isRecorded) SayGreen.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.1f)
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("voice_slot_${slot.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            slot.title + if (isRecorded) " ✓" else "",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "«${slot.saudiScript}»",
                                            color = SayTextSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isRecorded && !isRecordingThis) {
                                        IconButton(
                                            onClick = { HumanArabicVoiceService.playCustomClip(slot) },
                                            modifier = Modifier.testTag("play_slot_${slot.id}")
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "تشغيل ${slot.title}", tint = SayGreen)
                                        }
                                        IconButton(
                                            onClick = {
                                                CustomSaudiVoicePack.deleteClip(slot)
                                                studioMessage = "تم حذف تسجيل «${slot.title}»"
                                            },
                                            modifier = Modifier.testTag("delete_slot_${slot.id}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف ${slot.title}", tint = SayMuted)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = { triggerRecord(slot) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isRecordingThis) SayRed else SayAccent.copy(alpha = 0.22f),
                                        border = BorderStroke(1.dp, if (isRecordingThis) Color.White else SayAccent),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("record_slot_${slot.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                if (isRecordingThis) Icons.Filled.Stop else Icons.Filled.Mic,
                                                contentDescription = if (isRecordingThis) "إيقاف التسجيل" else "تسجيل بصوتك",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                if (isRecordingThis) "إيقاف وحفظ" else "سجّل بصوتك",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            pendingImportSlot = slot
                                            importAudioLauncher.launch(arrayOf("audio/*"))
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = SayBlue.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.6f)),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_slot_${slot.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                Icons.Filled.AudioFile,
                                                contentDescription = "استيراد ملف صوتي",
                                                tint = SayBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                "استيراد MP3",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // ---- TAB 1: ElevenLabs / Lahajati / Smart Saudi Human Voice Card ----
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF152235),
                border = BorderStroke(1.5.dp, if (masterOn) SayAccent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth().testTag("human_ai_voice_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SayAccent, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                HumanArabicVoiceService.saudiVoice.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                when {
                                    selectedSource == SaudiVoiceSource.BUNDLED_OFFLINE ->
                                        "✅ مدمج وجاهز (${BundledArabicVoicePack.CLIP_COUNT} مقطع صوتي بشري بدون نت 100%)"
                                    PremiumSaudiVoiceClients.hasElevenLabsKey() ->
                                        "✅ مربوط مع ElevenLabs (صوت بشري سعودي حقيقي)"
                                    PremiumSaudiVoiceClients.hasLahajatiKey() ->
                                        "✅ مربوط مع لهجتي (سعودي نجدي أصيل)"
                                    else ->
                                        "✅ الحزمة البشرية المدمجة (${BundledArabicVoicePack.CLIP_COUNT} مقطع) تعمل بدون نت"
                                },
                                color = SayGreen,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { HumanArabicVoiceService.prewarmCommonNavPhrases(forceRedownload = true) },
                            enabled = prewarmProgress == null,
                            modifier = Modifier.testTag("saudi_voice_redownload_btn")
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "إعادة تحميل الصوت السعودي",
                                tint = if (prewarmProgress == null) SayTextSecondary else SayMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Expandable ElevenLabs & Lahajati API Key Setup Panel
                    Surface(
                        onClick = { showApiKeyPanel = !showApiKeyPanel },
                        shape = RoundedCornerShape(12.dp),
                        color = SayBlue.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("voice_api_keys_toggle_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = SayBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (showApiKeyPanel) "إخفاء إعدادات مفتاح ElevenLabs / لهجتي"
                                else "ربط ElevenLabs (مجاني) أو لهجتي لصوت بشري 100%",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (showApiKeyPanel) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("1) ElevenLabs API Key (يعطيك 10,000 حرف مجاني شهرياً)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = elevenKey,
                                    onValueChange = { elevenKey = it },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    placeholder = { Text("sk_...", color = SayMuted, fontSize = 12.sp) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SayAccent,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("elevenlabs_key_input")
                                )
                                Text("اختر صوت ElevenLabs أو الصق Voice ID سعودي:", color = SayTextSecondary, fontSize = 11.sp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PremiumSaudiVoiceClients.elevenLabsPresets.take(3).forEach { preset ->
                                        val sel = elevenVoiceId == preset.id
                                        Surface(
                                            onClick = { elevenVoiceId = preset.id },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (sel) SayAccent.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.06f),
                                            border = BorderStroke(1.dp, if (sel) SayAccent else Color.White.copy(alpha = 0.14f)),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(preset.label.substringBefore(" •"), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = elevenVoiceId,
                                    onValueChange = { elevenVoiceId = it },
                                    singleLine = true,
                                    label = { Text("ElevenLabs Voice ID", color = SayMuted, fontSize = 11.sp) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SayAccent,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(Modifier.height(4.dp))
                                Text("2) مفتاح لهجتي (Lahajati.ai — سعودي نجدي اختياري)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = lahajatiKey,
                                    onValueChange = { lahajatiKey = it },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    placeholder = { Text("Bearer API Key", color = SayMuted, fontSize = 12.sp) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SayGreen,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("lahajati_key_input")
                                )
                                OutlinedTextField(
                                    value = lahajatiVoiceId,
                                    onValueChange = { lahajatiVoiceId = it },
                                    singleLine = true,
                                    label = { Text("Lahajati Voice ID (اختياري)", color = SayMuted, fontSize = 11.sp) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = SayGreen,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        Keys.set("elevenlabs", elevenKey)
                                        Keys.set("elevenlabs_voice", elevenVoiceId)
                                        Keys.set("lahajati", lahajatiKey)
                                        Keys.set("lahajati_voice", lahajatiVoiceId)
                                        val targetSource = when {
                                            elevenKey.isNotBlank() -> SaudiVoiceSource.ELEVEN_LABS
                                            lahajatiKey.isNotBlank() -> SaudiVoiceSource.LAHAJATI
                                            else -> SaudiVoiceSource.AUTO
                                        }
                                        HumanArabicVoiceService.setVoiceSource(targetSource, preview = masterOn)
                                        showApiKeyPanel = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_voice_api_keys_btn")
                                ) {
                                    Text("حفظ المفاتيح وتجربة الصوت البشري", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Live engine status & permanently saved count pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            humanStatus,
                            color = SayTextSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SayGreen.copy(alpha = 0.16f)
                        ) {
                            Text(
                                if (selectedSource == SaudiVoiceSource.BUNDLED_OFFLINE) {
                                    "مدمج: ${BundledArabicVoicePack.CLIP_COUNT} مقطع"
                                } else {
                                    "محفوظ: $cachedCount / $totalCommon"
                                },
                                color = SayGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Human Saudi / Gulf Voice Engine Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SaudiVoiceSource.entries.forEach { source ->
                            val isSel = source == selectedSource
                            Surface(
                                onClick = {
                                    HumanArabicVoiceService.setVoiceSource(source, preview = masterOn)
                                },
                                shape = RoundedCornerShape(11.dp),
                                color = if (isSel) SayAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
                                border = BorderStroke(
                                    if (isSel) 1.4.dp else 1.dp,
                                    if (isSel) SayAccent else Color.White.copy(alpha = 0.10f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("saudi_source_${source.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSel) Icons.Filled.CheckCircle else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        tint = if (isSel) SayAccent else SayMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            source.title,
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isSel) FontWeight.Black else FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            source.subtitle,
                                            color = SayTextSecondary,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 1-tap Permanent Download of all 24 Saudi Colloquial Clips
                    val prog = prewarmProgress
                    if (prog != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                "جاري تحميل اللهجة السعودية للعمل بدون نت (${prog.first}/${prog.second})…",
                                color = SayAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            LinearProgressIndicator(
                                progress = { if (prog.second > 0) prog.first.toFloat() / prog.second.toFloat() else 0f },
                                color = SayAccent,
                                trackColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = { HumanArabicVoiceService.prewarmCommonNavPhrases(forceRedownload = false) },
                                shape = RoundedCornerShape(12.dp),
                                color = SayGreen.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("human_voice_prewarm_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = SayGreen, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (cachedCount >= totalCommon) {
                                            "✅ محمّل بالكامل ($cachedCount)"
                                        } else {
                                            "تحميل العبارات البشرية ($totalCommon)"
                                        },
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (cachedCount > 0) {
                                Surface(
                                    onClick = { HumanArabicVoiceService.clearSavedCloudClips() },
                                    shape = RoundedCornerShape(12.dp),
                                    color = SayRed.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, SayRed.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("clear_cloud_voice_cache_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "مسح الكاش الصوتي", tint = SayRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Light Saudi Colloquial Humor Toggle (occasional, non-annoying) + Preview button
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.05f),
                        border = BorderStroke(
                            1.dp,
                            if (humorOn && masterOn) SayAccent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.1f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = { if (masterOn) HumanArabicVoiceService.setHumorEnabled(!humorOn) },
                                color = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("saudi_humor_switch")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "روح الدعابة والمزاح السعودي (أحياناً)",
                                            color = if (masterOn) Color.White else SayMuted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "مزحات خفيفة أحياناً مثل: خذ يمين درب الغانمين، قدامك مطب فتّح عيونك",
                                            color = SayTextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Switch(
                                        checked = humorOn && masterOn,
                                        enabled = masterOn,
                                        onCheckedChange = { HumanArabicVoiceService.setHumorEnabled(it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = SayAccent
                                        )
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    if (masterOn) {
                                        HumanArabicVoiceService.previewRandomHumor()
                                    }
                                },
                                enabled = masterOn,
                                shape = RoundedCornerShape(10.dp),
                                color = if (masterOn) SayAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f),
                                border = BorderStroke(
                                    1.dp,
                                    if (masterOn) SayAccent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("saudi_humor_preview_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "تجربة مزحة سعودية",
                                        tint = if (masterOn) SayAccent else SayMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "جرّب مزحة سعودية",
                                        color = if (masterOn) Color.White else SayMuted,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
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

        VoiceToggleRow(
            title = "تنبيه الانحراف عن مسار العودة في البر",
            sub = "ينبّهك صوتياً بالاتجاه الصحيح إذا ابتعدت أكثر من 120 متر عن أثرك",
            checked = offTrailOn && masterOn,
            enabled = masterOn,
            onToggle = { VoiceEngine.setOffTrailAlert(it) },
            tag = "voice_offtrail_switch"
        )
        VoiceToggleRow(
            title = "تنبيه تجاوز السرعة وكاميرات ساهر",
            sub = "الحد الافتراضي الحالي: $speedLimitFallback كم/س (اضغط للتعديل بالأسفل)",
            checked = speedOn && masterOn,
            enabled = masterOn,
            onToggle = { VoiceEngine.setSpeedAlert(it) },
            tag = "voice_speed_switch"
        )
        VoiceToggleRow(
            title = "تنبيه نقاط التحذير (مطبات / حفر / رادارات)",
            sub = "ينبّهك صوتياً تلقائياً قبل الوصول بـ 300–400 متر في طريقك",
            checked = hazardOn && masterOn,
            enabled = masterOn,
            onToggle = { VoiceEngine.setHazardAlert(it) },
            tag = "voice_hazard_switch"
        )
        VoiceToggleRow(
            title = "تنبيهات طوارئ القافلة (غراز / توقف / تجمع)",
            sub = "ينطق فوراً اسم العضو ونوع التنبيه عند إرساله في القافلة",
            checked = convoyOn && masterOn,
            enabled = masterOn,
            onToggle = { VoiceEngine.setConvoyAlert(it) },
            tag = "voice_convoy_switch"
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { HumanArabicVoiceService.previewSaudiVoice() },
                enabled = masterOn,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("voice_test_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تجربة الصوت السعودي", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Surface(
                onClick = onEditSpeedLimit,
                shape = RoundedCornerShape(14.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Text(
                        "حد السرعة ($speedLimitFallback)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun VoiceToggleRow(
    title: String,
    sub: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit,
    tag: String
) {
    Surface(
        onClick = { if (enabled) onToggle(!checked) },
        shape = RoundedCornerShape(14.dp),
        color = SayTileBg,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = if (enabled) Color.White else SayMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = SayMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayAccent)
            )
        }
    }
}
