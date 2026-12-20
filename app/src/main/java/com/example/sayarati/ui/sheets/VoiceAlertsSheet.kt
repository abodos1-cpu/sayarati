package com.example.sayarati.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.theme.SayAccent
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
            "تحكّم في التنبيهات الصوتية العربية أثناء القيادة في المدينة أو عند العودة عبر مسارك في البر.",
            color = SayTextSecondary,
            fontSize = 13.sp
        )

        VoiceToggleRow(
            title = "تفعيل الصوت والتوجيه العربي",
            sub = "نطق المسافات والمنعطفات وإعادة حساب المسار بوضوح",
            checked = masterOn,
            onToggle = { VoiceEngine.toggle() },
            tag = "voice_master_switch"
        )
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
                onClick = { VoiceEngine.say("التوجيه الصوتي في تطبيق سيارتي جاهز لرحلتك، رافقتك السلامة", urgent = true) },
                enabled = masterOn,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("voice_test_btn")
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تجربة الصوت", color = Color.White, fontWeight = FontWeight.Bold)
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
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text("تعديل حد السرعة ($speedLimitFallback)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
