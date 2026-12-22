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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.SaudiVoiceSource
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg

@Composable
fun VoiceAlertsSheetContent(
    speedLimitFallback: Int,
    onEditSpeedLimit: () -> Unit
) {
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
            Text("الصوت السعودي البشري وتنبيهات الطريق", color = Color.White, fontSize = 18.5.sp, fontWeight = FontWeight.Black)
        }
        Text(
            "تم حذف جميع الأصوات الآلية بالكامل — يعمل التطبيق الآن بصوت بشري باللهجة السعودية العامية فقط مع حفظ العبارات على الجهاز للعمل بدون إنترنت.",
            color = SayTextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        VoiceToggleRow(
            title = "تفعيل التوجيه بالصوت السعودي البشري",
            sub = if (masterOn) "النشط: $activeEngine" else "الصوت مكتوم حالياً",
            checked = masterOn,
            onToggle = { VoiceEngine.toggle() },
            tag = "voice_master_switch"
        )

        // ---- Single Pure Saudi Human Voice Card (No robotic TTS, no extra voices) ----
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
                            "خذ يمين، كمّل سيده، قدامك ساهر، درب السلامة — بدون صوت روبوت",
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
                            "محفوظ: $cachedCount / $totalCommon",
                            color = SayGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                // Human Saudi / Gulf Voice Engine Selector (with automatic failover)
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
                    Surface(
                        onClick = { HumanArabicVoiceService.prewarmCommonNavPhrases(forceRedownload = false) },
                        shape = RoundedCornerShape(12.dp),
                        color = SayGreen.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.6f)),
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
                                if (cachedCount >= totalCommon) {
                                    "✅ تم تحميل جميع عبارات اللهجة السعودية ($cachedCount بدون نت)"
                                } else {
                                    "تحميل اللهجة السعودية ($totalCommon عبارة للعمل بدون نت)"
                                },
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
