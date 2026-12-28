package com.example.sayarati.ui.sheets

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.sayarati.model.ConvoyEmergencyType
import com.example.sayarati.model.ConvoyProtocolCodec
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvoySheetContent(
    vm: SayaratiViewModel,
    onCopyCode: (String) -> Unit,
    onJumpToMember: (ConvoyMemberDoc) -> Unit,
    onNavigateToMember: (ConvoyMemberDoc) -> Unit,
    onOpenDesertGuide: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val st by vm.convoy.collectAsState()
    val advisor by vm.advisor.collectAsState()
    val customQuickMsgs by AppPrefs.customConvoyMessages.collectAsState()
    val savedCamp by AppPrefs.savedCampSpot.collectAsState()
    val activeCamp = st.campSpot ?: savedCamp
    val myOrigin = vm.currentUserOrigin()

    var displayName by remember {
        mutableStateOf(AppPrefs.convoyDisplayName.ifBlank { AppPrefs.carName })
    }
    var convoyName by remember { mutableStateOf("قافلة الكشتة") }
    var joinCode by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var newQuickMsgText by remember { mutableStateOf("") }
    var campNameInput by remember { mutableStateOf(activeCamp?.name ?: "موقع التخييم") }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = الطوارئ والرسائل, 1 = الأعضاء والمخيم, 2 = العوائق والذكاء

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("convoy_sheet_root"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Groups, contentDescription = null, tint = SayAccent, modifier = Modifier.size(24.dp))
                Column {
                    Text(
                        "القافلة ومجموعات الكشتة",
                        color = Color.White,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "خريطة المدينة والبر • إنقاذ فوري • رسائل سريعة",
                        color = SayTextSecondary,
                        fontSize = 11.sp
                    )
                }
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

        // Camp Spot Quick Card (works BOTH inside convoy AND solo offline!)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0E1D2F),
            border = BorderStroke(1.2.dp, if (activeCamp != null) SayGreen.copy(alpha = 0.65f) else SayBlue.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("convoy_camp_spot_card")
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (activeCamp != null) "⛺ ${activeCamp.name}" else "⛺ موقع التخييم (ملاحة + بوصلة)",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black
                    )
                    if (activeCamp != null && myOrigin != null) {
                        val d = GeoMath.meters(myOrigin.first, myOrigin.second, activeCamp.lat, activeCamp.lng)
                        val b = GeoMath.bearing(myOrigin.first, myOrigin.second, activeCamp.lat, activeCamp.lng)
                        Text(
                            "${GeoMath.fmtDist(d)} • ${GeoMath.dirName(b)}",
                            color = Color(0xFF7DD3FC),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { vm.setConvoyCampSpotHere(campNameInput.ifBlank { "موقع التخييم" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("convoy_set_camp_here_btn")
                    ) {
                        Text("تثبيت المخيم هنا ⛺", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                    Button(
                        enabled = activeCamp != null,
                        onClick = { vm.navigateToCampSpot() },
                        colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("convoy_nav_to_camp_btn")
                    ) {
                        Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("توجيه للمخيم", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                    if (onOpenDesertGuide != null) {
                        OutlinedButton(
                            onClick = onOpenDesertGuide,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("convoy_open_compass_btn")
                        ) {
                            Icon(Icons.Filled.Explore, contentDescription = "بوصلة الكشتة", tint = SayAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (!st.active) {
            Text(
                "أنشئ قافلة برمز مؤقت أو انضم لقافلة أصدقائك لمتابعة كل السيارات على خريطة المدينة والبر وإرسال نداءات الغراز والأعطال والرسائل السريعة.",
                color = SayTextSecondary,
                fontSize = 13.sp
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(40) },
                label = { Text("اسمك أو سيارتك في القافلة") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("convoy_display_name_input")
            )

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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("convoy_name_input")
                    )
                    Button(
                        onClick = { vm.createConvoy(convoyName, displayName) },
                        enabled = !st.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("convoy_create_btn")
                    ) {
                        if (st.busy) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text("إنشاء القافلة وإصدار الرمز", color = Color.White, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("convoy_join_code_input")
                        )
                    }
                    Button(
                        onClick = { vm.joinConvoy(joinCode, displayName) },
                        enabled = !st.busy && joinCode.length == 6,
                        colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("convoy_join_btn")
                    ) {
                        Text("دخول القافلة", color = Color.White, fontWeight = FontWeight.Black)
                    }
                }
            }

            // Still allow managing custom quick message shortcuts offline before joining!
            QuickMessagesManagerSection(
                isConvoyActive = false,
                customMessages = customQuickMsgs,
                newQuickMsgText = newQuickMsgText,
                onNewQuickMsgChange = { newQuickMsgText = it.take(64) },
                onAddCustom = {
                    AppPrefs.addCustomConvoyMessage(newQuickMsgText)
                    newQuickMsgText = ""
                },
                onDeleteCustom = { AppPrefs.removeCustomConvoyMessage(it) },
                onSendQuickMessage = { msg, type -> vm.sendConvoyQuickMessage(msg, type) }
            )
        } else {
            // Active Convoy Header Card with Code, Fit-All & Share
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SayTileBg,
                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(st.roomName, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text("الرمز: ${st.code}", color = SayAccent, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { vm.fitAllConvoyOnMap() },
                            modifier = Modifier.testTag("convoy_fit_all_btn")
                        ) {
                            Icon(Icons.Filled.CenterFocusStrong, contentDescription = "إظهار كامل القافلة", tint = SayGreen)
                        }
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

            // Active SOS Rescue Banner if any teammate triggered an emergency!
            st.latestSosMember?.let { sos ->
                val dec = ConvoyProtocolCodec.decode(sos.status, sos.statusNote)
                val distTxt = myOrigin?.let { (la, lo) ->
                    "${GeoMath.fmtDist(GeoMath.meters(la, lo, sos.lat, sos.lng))} • ${GeoMath.dirName(GeoMath.bearing(la, lo, sos.lat, sos.lng))}"
                } ?: ""
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SayRed.copy(alpha = 0.24f),
                    border = BorderStroke(1.6.dp, SayRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("convoy_active_sos_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${dec.type.label} — ${sos.displayName}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                            if (dec.cleanNote.isNotBlank()) {
                                Text("«${dec.cleanNote}»", color = Color(0xFFFECACA), fontSize = 12.sp)
                            }
                            if (distTxt.isNotBlank()) {
                                Text(distTxt, color = Color(0xFFFCA5A5), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            onClick = { onNavigateToMember(sos) },
                            colors = ButtonDefaults.buttonColors(containerColor = SayRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("convoy_sos_rescue_btn")
                        ) {
                            Text("توجيه للإنقاذ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Separation Warning Banner
            if (st.separatedMembers.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x33F59E0B),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "⚠️ ابتعاد عن القافلة: ${st.separatedMembers.joinToString(" • ")}",
                        color = Color(0xFFFDE68A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // 3-Tab Switcher
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0A1220),
                border = BorderStroke(1.dp, Color(0xFF22324A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConvoyTabPill("طوارئ ورسائل", activeTab == 0, { activeTab = 0 }, "convoy_tab_sos", Modifier.weight(1f))
                    ConvoyTabPill("الأعضاء (${st.members.size})", activeTab == 1, { activeTab = 1 }, "convoy_tab_members", Modifier.weight(1f))
                    ConvoyTabPill("عوائق وذكاء", activeTab == 2, { activeTab = 2 }, "convoy_tab_tools", Modifier.weight(1f))
                }
            }

            when (activeTab) {
                // ================= TAB 0: EMERGENCIES & QUICK MESSAGES =================
                0 -> {
                    Text("نداءات الحالة والطوارئ السريعة", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it.take(64) },
                        placeholder = { Text("ملاحظة قصيرة اختيارية مع النداء…") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("convoy_note_input")
                    )

                    val emergencyGrid = listOf(
                        ConvoyEmergencyType.OK,
                        ConvoyEmergencyType.STUCK,
                        ConvoyEmergencyType.BROKEN,
                        ConvoyEmergencyType.LOST,
                        ConvoyEmergencyType.CRASH,
                        ConvoyEmergencyType.TOW,
                        ConvoyEmergencyType.FUEL,
                        ConvoyEmergencyType.COFFEE
                    )
                    val myDecoded = ConvoyProtocolCodec.decode(st.myStatus, st.myNote)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        emergencyGrid.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { item ->
                                    val selected = myDecoded.type == item
                                    Surface(
                                        onClick = { vm.sendConvoyEmergency(item, noteText) },
                                        shape = RoundedCornerShape(13.dp),
                                        color = if (selected) item.color.copy(alpha = 0.34f) else SayTileBg,
                                        border = BorderStroke(if (selected) 2.dp else 1.dp, item.color.copy(alpha = 0.78f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("convoy_alert_${item.id}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                                            Text(item.label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                    QuickMessagesManagerSection(
                        isConvoyActive = true,
                        customMessages = customQuickMsgs,
                        newQuickMsgText = newQuickMsgText,
                        onNewQuickMsgChange = { newQuickMsgText = it.take(64) },
                        onAddCustom = {
                            AppPrefs.addCustomConvoyMessage(newQuickMsgText)
                            newQuickMsgText = ""
                        },
                        onDeleteCustom = { AppPrefs.removeCustomConvoyMessage(it) },
                        onSendQuickMessage = { msg, type -> vm.sendConvoyQuickMessage(msg, type) }
                    )
                }

                // ================= TAB 1: MEMBERS RADAR =================
                1 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("رادار أعضاء القافلة (${st.members.size})", color = SayTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = { vm.fitAllConvoyOnMap() },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, tint = SayGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إظهار الكل", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (st.members.isEmpty()) {
                        Text("جاري مزامنة مواقع أعضاء القافلة…", color = SayMuted, fontSize = 13.sp)
                    } else {
                        st.members.forEach { m ->
                            val decoded = ConvoyProtocolCodec.decode(m.status, m.statusNote)
                            val isLeader = st.creatorUid.isNotBlank() && m.uid == st.creatorUid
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
                                color = if (decoded.isUrgentSos) SayRed.copy(alpha = 0.16f) else SayTileBg,
                                border = BorderStroke(if (decoded.isUrgentSos) 1.6.dp else 1.dp, decoded.type.color.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(modifier = Modifier.size(12.dp).background(decoded.type.color, CircleShape))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${if (isLeader) "👑 " else ""}${m.displayName} • ${m.spd} كم/س • $ago",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(decoded.type.label, color = decoded.type.color, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                        if (decoded.cleanNote.isNotBlank()) {
                                            Text("«${decoded.cleanNote}»", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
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
                }

                // ================= TAB 2: HAZARDS, AI & LEAVE =================
                else -> {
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("convoy_ai_analyze_btn")
                            ) {
                                if (advisor.convoyLoading) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("المستشار يحلل حالة القافلة…", color = Color.White, fontWeight = FontWeight.Black)
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("تحليل القافلة ونقطة التجمع بالذكاء الاصطناعي", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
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

                    OutlinedTextField(
                        value = campNameInput,
                        onValueChange = { campNameInput = it.take(40) },
                        label = { Text("اسم موقع التخييم عند التثبيت") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Offline Safe Desert Trail GPX Sharing & Import for Convoy
                    val gpxImportLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        if (uri != null) {
                            runCatching {
                                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            }.getOrNull()?.let { xml ->
                                vm.importGpxTrailFromXml(xml)
                            } ?: vm.emitToast("تعذّر قراءة ملف GPX")
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0E2220),
                        border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("convoy_gpx_trail_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "🧭 مسار الكشتة الآمن (GPX بدون إنترنت)",
                                color = SayGreen,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                "شارك مسارك البري الآمن وموقع المخيم لربعك كملف GPX خفيف ليمشوا على نفس الأثر حتى بدون أبراج.",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val name = campNameInput.ifBlank { "مسار قافلة ${st.code}" }
                                        vm.shareCurrentTrailAsGpx(context, name)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SayGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("convoy_gpx_export_btn")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("تصدير مساري GPX", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { gpxImportLauncher.launch(arrayOf("*/*")) },
                                    border = BorderStroke(1.dp, SayGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("convoy_gpx_import_btn")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, tint = SayGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("استيراد GPX", color = SayGreen, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { vm.leaveConvoy() },
                        border = BorderStroke(1.dp, SayRed.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("convoy_leave_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = SayRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("مغادرة القافلة", color = SayRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickMessagesManagerSection(
    isConvoyActive: Boolean,
    customMessages: List<String>,
    newQuickMsgText: String,
    onNewQuickMsgChange: (String) -> Unit,
    onAddCustom: () -> Unit,
    onDeleteCustom: (String) -> Unit,
    onSendQuickMessage: (String, ConvoyEmergencyType) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Campaign, contentDescription = null, tint = SayAccent, modifier = Modifier.size(18.dp))
            Text(
                if (isConvoyActive) "رسائل قافلة سريعة بضغطة زر (تُقرأ صوتياً للجميع)" else "رسائلك المختصرة الجاهزة للقافلة (احفظها مسبقاً)",
                color = SayTextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Built-in Saudi Convoy & Desert Quick Messages
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            ConvoyProtocolCodec.defaultQuickMessages.forEach { preset ->
                Surface(
                    onClick = { onSendQuickMessage(preset.text, preset.type) },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF132236),
                    border = BorderStroke(1.dp, preset.type.color.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("convoy_quick_msg_${preset.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(preset.emoji, fontSize = 14.sp)
                        Text(preset.text, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Saved Custom Shortcuts
        if (customMessages.isNotEmpty()) {
            Text("⭐ اختصاراتك المحفوظة", color = SayAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                customMessages.forEachIndexed { idx, msg ->
                    Surface(
                        onClick = { onSendQuickMessage(msg, ConvoyEmergencyType.OK) },
                        shape = RoundedCornerShape(12.dp),
                        color = SayAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("convoy_custom_msg_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("📌 $msg", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = { onDeleteCustom(msg) },
                                modifier = Modifier.testTag("convoy_custom_msg_del_$idx")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "حذف الاختصار", tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Add & Save Custom Shortcut Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newQuickMsgText,
                onValueChange = onNewQuickMsgChange,
                placeholder = { Text("أضف رسالة مختصرة لحفظها (مثل: جهّزوا الدلة)") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("convoy_custom_msg_input")
            )
            Button(
                enabled = newQuickMsgText.trim().isNotEmpty(),
                onClick = onAddCustom,
                colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("convoy_custom_msg_add_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "حفظ الاختصار", tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(3.dp))
                Text("حفظ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ConvoyTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SayAccent else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(
                text = label,
                color = if (selected) Color.White else Color(0xFF94A3B8),
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
