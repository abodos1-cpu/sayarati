package com.example.sayarati.ui.sheets

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.ConvoyMemberDoc
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.RoadHazardType
import com.example.sayarati.ui.components.hazardColor
import com.example.sayarati.ui.components.hazardIcon
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayMuted
import com.example.sayarati.ui.theme.SayRed
import com.example.sayarati.ui.theme.SayTextSecondary
import com.example.sayarati.ui.theme.SayTileBg
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import java.util.Locale

@Composable
fun ConvoySheetContent(
    vm: SayaratiViewModel,
    onCopyCode: (String) -> Unit,
    onJumpToMember: (ConvoyMemberDoc) -> Unit,
    onNavigateToMember: (ConvoyMemberDoc) -> Unit
) {
    val context = LocalContext.current
    val st by vm.convoy.collectAsState()
    val advisor by vm.advisor.collectAsState()
    val myOrigin = vm.currentUserOrigin()

    var displayName by remember {
        mutableStateOf(AppPrefs.convoyDisplayName.ifBlank { AppPrefs.carName })
    }
    var convoyName by remember { mutableStateOf("قافلة الكشتة") }
    var joinCode by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                Icon(Icons.Filled.Groups, contentDescription = null, tint = SayAccent, modifier = Modifier.size(24.dp))
                Text(
                    "القافلة ومجموعات الكشتة",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (st.active) {
                Surface(color = SayGreen.copy(alpha = 0.2f), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        "${st.members.size} متصل",
                        color = SayGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (st.error != null) {
            Surface(
                color = SayRed.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, SayRed.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(st.error!!, color = Color(0xFFFCA5A5), fontSize = 13.sp, modifier = Modifier.padding(10.dp))
            }
        }

        if (!st.active) {
            Text(
                "أنشئ مجموعة رحلة برمز مؤقت أو انضم لقافلة أصدقائك لمتابعة مواقع السيارات وتنبيهات الغراز والتجمع مباشرة على الخريطة.",
                color = SayTextSecondary,
                fontSize = 13.sp
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(40) },
                label = { Text("اسمك أو سيارتك في القافلة") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("convoy_display_name_input")
            )

            // Create new convoy card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إنشاء قافلة جديدة", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    OutlinedTextField(
                        value = convoyName,
                        onValueChange = { convoyName = it.take(60) },
                        label = { Text("اسم الرحلة أو الكشتة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("convoy_name_input")
                    )
                    Button(
                        onClick = { vm.createConvoy(convoyName, displayName) },
                        enabled = !st.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("convoy_create_btn")
                    ) {
                        if (st.busy) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text("إنشاء القافلة وإصدار الرمز", color = Color.White, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            // Join existing convoy card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, SayBlue.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الانضمام لقافلة موجودة", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { raw ->
                                joinCode = raw.uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)
                            },
                            label = { Text("رمز القافلة (6 أحرف/أرقام)") },
                            placeholder = { Text("مثال: K7M4P2") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("convoy_join_code_input")
                        )
                    }
                    Button(
                        onClick = { vm.joinConvoy(joinCode, displayName) },
                        enabled = !st.busy && joinCode.length == 6,
                        colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("convoy_join_btn")
                    ) {
                        Text("دخول القافلة", color = Color.White, fontWeight = FontWeight.Black)
                    }
                }
            }
        } else {
            // Active Convoy Header Card with Code & Share
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(st.roomName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text("الرمز: ${st.code}", color = SayAccent, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Row {
                            IconButton(
                                onClick = { onCopyCode(st.code) },
                                modifier = Modifier.testTag("convoy_copy_code_btn")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ الرمز", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    val msg = "🚙 انضم لقافلتنا «${st.roomName}» في تطبيق سيارتي\n🔑 رمز القافلة: ${st.code}"
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "مشاركة رمز القافلة")) }
                                },
                                modifier = Modifier.testTag("convoy_share_code_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "مشاركة الرمز", tint = SayAccent)
                            }
                        }
                    }
                }
            }

            // 1-Tap AI Convoy Coordinator
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF122334),
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.analyzeLiveConvoy() },
                        enabled = !advisor.convoyLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("convoy_ai_analyze_btn")
                    ) {
                        if (advisor.convoyLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("المستشار يحلل حالة القافلة…", color = Color.White, fontWeight = FontWeight.Black)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تحليل القافلة ونقطة التجمع بالذكاء الاصطناعي", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.5.sp)
                        }
                    }
                    advisor.convoyAdvice?.let { ca ->
                        Text(ca.statusHeadline, color = SayGreen, fontSize = 13.5.sp, fontWeight = FontWeight.Black)
                        Text(ca.regroupAdvice, color = Color.White, fontSize = 12.5.sp, lineHeight = 18.sp)
                        ca.alerts.forEach { al ->
                            Text("⚠️ $al", color = SayAccent, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Quick Alert Buttons (تمام / توقف / غراز / تجمع)
            Text("إرسال تنبيه سريع للقافلة", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(80) },
                placeholder = { Text("ملاحظة قصيرة اختيارية (مثل: نوقف عند المحطة)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val alerts = listOf(
                Triple("ok", "✅ الوضع تمام", SayGreen),
                Triple("stop", "🛑 توقف مؤقت", Color(0xFFF59E0B)),
                Triple("stuck", "🆘 غراز / فزعة", SayRed),
                Triple("gather", "⛺ تجمع هنا", SayBlue)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                alerts.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (code, label, col) ->
                            val selected = st.myStatus == code
                            Surface(
                                onClick = { vm.sendConvoyStatus(code, noteText) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) col.copy(alpha = 0.35f) else SayTileBg,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, col.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("convoy_alert_$code")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            // 1-Tap Convoy Road Hazard Broadcast (instantly saved on map & voiced to all convoy teammates!)
            Text("⚠️ بلّغ القافلة عن عائق بالطريق (تنبيه صوتي فوري للجميع)", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoadHazardType.entries.forEach { type ->
                    val col = hazardColor(type)
                    Surface(
                        onClick = { vm.reportRoadHazard(type, note = noteText) },
                        shape = RoundedCornerShape(14.dp),
                        color = col.copy(alpha = 0.22f),
                        border = BorderStroke(1.2.dp, col),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("convoy_hazard_drop_${type.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(hazardIcon(type), contentDescription = type.label, tint = col, modifier = Modifier.size(18.dp))
                            Text(type.shortLabel, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Text("أعضاء القافلة (${st.members.size})", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

            if (st.members.isEmpty()) {
                Text("جاري مزامنة مواقع أعضاء القافلة…", color = SayMuted, fontSize = 13.sp)
            } else {
                st.members.forEach { m ->
                    val statusColor = when (m.status) {
                        "stuck" -> SayRed
                        "stop" -> Color(0xFFF59E0B)
                        "gather" -> SayBlue
                        else -> SayGreen
                    }
                    val statusLabel = when (m.status) {
                        "stuck" -> "🆘 غراز / يحتاج مساعدة"
                        "stop" -> "🛑 متوقف"
                        "gather" -> "⛺ نقطة تجمع"
                        else -> "✅ يسير بشكل طبيعي"
                    }
                    val distStr = myOrigin?.let { (la, lo) ->
                        val d = GeoMath.meters(la, lo, m.lat, m.lng)
                        val b = GeoMath.bearing(la, lo, m.lat, m.lng)
                        if (d < 25.0) "قريب جداً منك" else "${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}"
                    } ?: ""
                    val minsAgo = ((System.currentTimeMillis() - m.recordedAt) / 60_000L).coerceAtLeast(0L)
                    val ago = if (minsAgo == 0L) "الآن" else "قبل $minsAgo د"

                    Surface(
                        onClick = { onJumpToMember(m) },
                        shape = RoundedCornerShape(14.dp),
                        color = SayTileBg,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(12.dp).background(statusColor, CircleShape)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${m.displayName} • ${m.spd} كم/س • $ago",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(statusLabel, color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                if (m.statusNote.isNotBlank()) {
                                    Text("«${m.statusNote}»", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                                }
                                if (distStr.isNotBlank()) {
                                    Text(distStr, color = SayMuted, fontSize = 11.sp)
                                }
                            }
                            IconButton(onClick = { onJumpToMember(m) }) {
                                Icon(Icons.Filled.MyLocation, contentDescription = "عرض على الخريطة", tint = SayAccent)
                            }
                            IconButton(onClick = { onNavigateToMember(m) }) {
                                Icon(Icons.Filled.Directions, contentDescription = "توجيه إليه", tint = SayGreen)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { vm.leaveConvoy() },
                border = BorderStroke(1.dp, SayRed.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("convoy_leave_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = SayRed, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("مغادرة القافلة", color = SayRed, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
