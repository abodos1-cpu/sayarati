package com.example.sayarati.ui.sheets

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import kotlin.math.roundToInt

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
    val voices by VoiceEngine.availableVoices.collectAsState()
    val selectedVoice by VoiceEngine.selectedVoiceName.collectAsState()
    val activeVoiceLabel by VoiceEngine.activeVoiceLabel.collectAsState()
    val speechRate by VoiceEngine.speechRate.collectAsState()

    val humanAiOn by HumanArabicVoiceService.enabled.collectAsState()
    val selectedHumanId by HumanArabicVoiceService.selectedPersonaId.collectAsState()
    val colloquialSaudi by HumanArabicVoiceService.colloquialSaudi.collectAsState()
    val humorOn by HumanArabicVoiceService.humorEnabled.collectAsState()
    val humanStatus by HumanArabicVoiceService.statusNote.collectAsState()
    val prewarmProgress by HumanArabicVoiceService.prewarmProgress.collectAsState()
    val cachedCount by HumanArabicVoiceService.cachedCount.collectAsState()

    LaunchedEffect(Unit) {
        VoiceEngine.ensureReady()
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
            Text("التوجيه الصوتي وتنبيهات الطريق", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
        }
        Text(
            "صوت بشري عربي حقيقي وواضح للملاحة مع حفظ العبارات للعمل بدون إنترنت في البر، وتخفيض تلقائي لصوت المسجل.",
            color = SayTextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        VoiceToggleRow(
            title = "تفعيل الصوت والتوجيه العربي",
            sub = if (humanAiOn) "الوضع النشط: ${HumanArabicVoiceService.currentPersona().title}" else "الصوت المحلي: $activeVoiceLabel",
            checked = masterOn,
            onToggle = { VoiceEngine.toggle() },
            tag = "voice_master_switch"
        )

        // ---- Featured Card: Natural Human-Like Arabic AI Voice ----
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF152235),
            border = BorderStroke(1.5.dp, if (humanAiOn && masterOn) SayAccent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.12f)),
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
                            "صوت نماء السعودي البشري",
                            color = Color.White,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "لهجة سعودية عامية طبيعية 100% — مجاني ومفتوح المصدر",
                            color = SayGreen,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Switch(
                        checked = humanAiOn && masterOn,
                        enabled = masterOn,
                        onCheckedChange = { HumanArabicVoiceService.setEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayAccent),
                        modifier = Modifier.testTag("human_ai_voice_switch")
                    )
                }

                // Status & offline cache pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        humanStatus,
                        color = SayTextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SayGreen.copy(alpha = 0.16f)
                    ) {
                        Text(
                            "محفوظ بدون نت: $cachedCount",
                            color = SayGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                // Saudi Colloquial Dialect Toggle (ON by default)
                Surface(
                    onClick = { HumanArabicVoiceService.setColloquialSaudi(!colloquialSaudi) },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, if (colloquialSaudi) SayGreen.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth().testTag("saudi_colloquial_switch")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "التوجيه باللهجة السعودية العامية",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "خذ يمين، كمّل سيده، انتبه قدامك ساهر، درب السلامة",
                                color = SayTextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = colloquialSaudi,
                            onCheckedChange = { HumanArabicVoiceService.setColloquialSaudi(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayGreen)
                        )
                    }
                }

                // Light Saudi Colloquial Humor Toggle (occasional, non-annoying) + Preview button
                val humorInteractive = colloquialSaudi && humanAiOn && masterOn
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.05f),
                    border = BorderStroke(
                        1.dp,
                        if (humorOn && humorInteractive) SayAccent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.1f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { if (humorInteractive) HumanArabicVoiceService.setHumorEnabled(!humorOn) },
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
                                        color = if (humorInteractive) Color.White else SayMuted,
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
                                    checked = humorOn && humorInteractive,
                                    enabled = humorInteractive,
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
                                    if (!humanAiOn) HumanArabicVoiceService.setEnabled(true)
                                    if (!colloquialSaudi) HumanArabicVoiceService.setColloquialSaudi(true)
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
                                    Icons.Filled.VolumeUp,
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

                // 4 Curated Human Arabic Personas
                HumanArabicVoiceService.personas.forEach { persona ->
                    val isSel = persona.id == selectedHumanId
                    Surface(
                        onClick = {
                            if (!humanAiOn) HumanArabicVoiceService.setEnabled(true)
                            HumanArabicVoiceService.selectPersona(persona.id, preview = masterOn)
                        },
                        shape = RoundedCornerShape(13.dp),
                        color = if (isSel && humanAiOn) SayAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
                        border = BorderStroke(
                            if (isSel && humanAiOn) 1.5.dp else 1.dp,
                            if (isSel && humanAiOn) SayAccent else Color.White.copy(alpha = 0.10f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("human_persona_${persona.id.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isSel && humanAiOn) Icons.Filled.CheckCircle else Icons.Filled.VolumeUp,
                                contentDescription = null,
                                tint = if (isSel && humanAiOn) SayAccent else SayMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    persona.title,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSel) FontWeight.Black else FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    persona.subtitle,
                                    color = SayTextSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                "تجربة",
                                color = if (isSel && humanAiOn) SayAccent else SayBlue,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // 1-tap Offline Pre-warm for Desert & Highway Navigation
                val prog = prewarmProgress
                if (prog != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "جاري تجهيز عبارات الملاحة للعمل بدون إنترنت (${prog.first}/${prog.second})…",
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
                    Surface(
                        onClick = {
                            if (!humanAiOn) HumanArabicVoiceService.setEnabled(true)
                            HumanArabicVoiceService.prewarmCommonNavPhrases()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = SayGreen.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("human_voice_prewarm_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = SayGreen, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "تحميل ${HumanArabicVoiceService.commonNavPhrases.size} عبارة سعودية للعمل بدون نت",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Offline Fallback Device TTS Picker Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SayTileBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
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
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = SayBlue, modifier = Modifier.size(20.dp))
                        Text(
                            "الصوت الاحتياطي المحلي (عند انقطاع النت)",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { VoiceEngine.refreshVoices() },
                        modifier = Modifier.testTag("voice_refresh_btn")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "تحديث قائمة الأصوات العربية",
                            tint = SayTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (voices.isEmpty()) {
                    Text(
                        "إذا انقطع الإنترنت عن عبارة جديدة لم تُحفظ بعد، يستخدم التطبيق صوت الجهاز. اضغط بالأسفل لتحسين الصوت الاحتياطي.",
                        color = SayTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                } else {
                    voices.take(4).forEach { v ->
                        val isSel = v.name == selectedVoice
                        Surface(
                            onClick = { VoiceEngine.selectVoice(v.name, preview = true) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) SayBlue.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(
                                if (isSel) 1.4.dp else 1.dp,
                                if (isSel) SayBlue else Color.White.copy(alpha = 0.09f)
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSel) Icons.Filled.CheckCircle else Icons.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = if (isSel) SayBlue else SayMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        v.label,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSel) FontWeight.Black else FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        v.subtitle,
                                        color = if (v.isHighQuality) SayGreen else SayMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("سرعة الصوت الاحتياطي", color = SayTextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            "${(speechRate * 100).roundToInt()}%",
                            color = SayAccent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Slider(
                        value = speechRate,
                        onValueChange = { VoiceEngine.setSpeechRate(it) },
                        valueRange = 0.78f..1.18f,
                        colors = SliderDefaults.colors(
                            thumbColor = SayAccent,
                            activeTrackColor = SayAccent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.testTag("voice_rate_slider")
                    )
                }

                Surface(
                    onClick = { VoiceEngine.openSystemTtsSettings(context) },
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("voice_system_tts_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.SettingsVoice, contentDescription = null, tint = SayGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "إعدادات صوت الجهاز الاحتياطي",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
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
                onClick = {
                    VoiceEngine.say(
                        "يا هلا والله في سيارتي، بعد ثلاثمية متر خذ يمين، وانتبه قدامك ساهر، درب السلامة",
                        urgent = true
                    )
                },
                enabled = masterOn,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("voice_test_btn")
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تجربة الصوت", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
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
