package com.example.sayarati.ui.components

import android.graphics.BitmapFactory
import android.view.TextureView
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.sayarati.service.DashcamCatalog
import com.example.sayarati.service.DashcamConfig
import com.example.sayarati.service.DashcamHubClient
import com.example.sayarati.service.DashcamMediaItem
import com.example.sayarati.service.DashcamMediaKind
import com.example.sayarati.service.DashcamSourceMode
import com.example.sayarati.service.DashcamViewStyle
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Built-in Dashcam Companion App ("تطبيق الداش كام المدمج داخل سيارتي"):
 * - Direct in-app Wi-Fi connection (WifiNetworkSpecifier) to 70mai A810 & 8+ brands without leaving Sayarati
 * - Live View preview + 1-tap remote Snapshot + 1-tap Launch into Full-Screen Tesla AR Driving View
 * - Built-in Photos & Videos Gallery querying the dashcam's real HTTP/CGI recordings & playing them in-app
 * - Multi-Model selector (70mai A810, A800S, A510, DDPAI, Viofo, AZDOME, BlackVue, Yi, Custom RTSP/HTTP)
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashcamHubSheetContent(
    current: DashcamConfig,
    onApply: (DashcamConfig) -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by DashcamHubClient.session.collectAsState()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = ربط وبث مباشر, 1 = الصور والفيديو, 2 = الموديلات والإعدادات
    var source by remember(current) { mutableStateOf(current.source) }
    var viewStyle by remember(current) { mutableStateOf(current.viewStyle) }
    var modelId by remember(current) { mutableStateOf(current.modelId) }
    var customUrl by remember(current) { mutableStateOf(current.customUrl) }
    var wifiSsid by remember(current) { mutableStateOf(current.wifiSsid.ifBlank { DashcamCatalog.presetById(current.modelId).ssidHint }) }
    var wifiPassword by remember(current) { mutableStateOf(current.wifiPassword.ifBlank { "12345678" }) }
    var aiVision by remember(current) { mutableStateOf(current.aiVisionEnabled) }
    var preferTcp by remember(current) { mutableStateOf(current.preferTcp) }
    var showMiniPip by remember(current) { mutableStateOf(current.showMiniPipIn3d) }
    var preferUsb by remember(current) { mutableStateOf(current.preferExternalUsbCamera) }
    var fullScreenTesla by remember(current) { mutableStateOf(current.fullScreenTesla) }

    var mediaFilter by remember { mutableStateOf<DashcamMediaKind?>(null) }
    var activeMediaPreview by remember { mutableStateOf<DashcamMediaItem?>(null) }
    var livePreviewOpen by remember { mutableStateOf(false) }

    val selectedPreset = remember(modelId) { DashcamCatalog.presetById(modelId) }
    val customUrlValid = customUrl.isBlank() || DashcamCatalog.validateStreamUrl(customUrl) != null

    fun currentDraftConfig(): DashcamConfig = DashcamConfig(
        source = source,
        viewStyle = viewStyle,
        modelId = modelId,
        customUrl = customUrl.trim(),
        wifiSsid = wifiSsid.trim(),
        wifiPassword = wifiPassword.trim(),
        aiVisionEnabled = aiVision,
        preferTcp = preferTcp,
        showMiniPipIn3d = showMiniPip,
        preferExternalUsbCamera = preferUsb,
        fullScreenTesla = fullScreenTesla
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("dashcam_setup_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SayBlue.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = "تطبيق الداش كام المدمج", tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                }
                Column {
                    Text("تطبيق الداش كام المدمج", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Black)
                    Text("${selectedPreset.name} • بث LIVE ومعرض الصور والفيديو", color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                }
            }
            if (session.handshakeOk || session.wifiBound) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SayGreen.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = if (session.activeStreamUrl.isNotBlank()) "LIVE متصل" else "Wi-Fi متصل",
                        color = SayGreen,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 3-Tab Built-In Companion App Switcher
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0B1220),
            border = BorderStroke(1.dp, Color(0xFF23324A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HubTabButton(
                    icon = Icons.Filled.Wifi,
                    label = "الربط و LIVE",
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    tag = "dashcam_tab_live",
                    modifier = Modifier.weight(1f)
                )
                HubTabButton(
                    icon = Icons.Filled.PhotoLibrary,
                    label = if (session.mediaItems.isNotEmpty()) "المعرض (${session.mediaItems.size})" else "الصور والفيديو",
                    selected = activeTab == 1,
                    onClick = {
                        activeTab = 1
                        if (session.mediaItems.isEmpty() && !session.mediaLoading) {
                            scope.launch { DashcamHubClient.fetchMediaGallery(context, currentDraftConfig()) }
                        }
                    },
                    tag = "dashcam_tab_gallery",
                    modifier = Modifier.weight(1f)
                )
                HubTabButton(
                    icon = Icons.Filled.Settings,
                    label = "الموديلات",
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    tag = "dashcam_tab_models",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (activeTab) {
            // ================= TAB 0: DIRECT WIFI CONNECT + LIVE VIEW =================
            0 -> {
                // Quick Source Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashcamSourceMode.entries.forEach { mode ->
                        val selected = source == mode
                        Surface(
                            onClick = { source = mode },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) SayBlue.copy(alpha = 0.28f) else Color(0xFF131D2E),
                            border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) SayBlue else Color(0xFF334155)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 54.dp)
                                .testTag("dashcam_source_${mode.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = when (mode) {
                                        DashcamSourceMode.VIRTUAL_ONLY -> Icons.Filled.DirectionsCar
                                        DashcamSourceMode.WIFI_DASHCAM -> Icons.Filled.Wifi
                                        DashcamSourceMode.DEVICE_CAMERA -> Icons.Filled.CameraAlt
                                    },
                                    contentDescription = mode.label,
                                    tint = if (selected) Color(0xFF7DD3FC) else Color(0xFF94A3B8),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = mode.label,
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Direct In-App Wi-Fi Dashcam Connector Card (replaces needing an external app!)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E1A2B),
                    border = BorderStroke(1.2.dp, if (session.handshakeOk) SayGreen.copy(alpha = 0.7f) else Color(0xFF2B4162)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("الاتصال المباشر بالداش كام (Wi-Fi)", color = Color(0xFF7DD3FC), fontSize = 13.sp, fontWeight = FontWeight.Black)
                            if (session.detectedGateway.isNotBlank()) {
                                Text(session.detectedGateway, color = Color(0xFF94A3B8), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = wifiSsid,
                                onValueChange = { wifiSsid = it },
                                label = { Text("اسم شبكة الكاميرا (SSID)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("dashcam_ssid_input")
                            )
                            OutlinedTextField(
                                value = wifiPassword,
                                onValueChange = { wifiPassword = it },
                                label = { Text("الرمز", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.75f)
                                    .testTag("dashcam_pass_input")
                            )
                        }

                        // Live Status + Diagnostics
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF08101C),
                            border = BorderStroke(1.dp, Color(0xFF1F304A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (session.connecting) {
                                        CircularProgressIndicator(color = SayAccent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(
                                            imageVector = if (session.activeStreamUrl.isNotBlank()) Icons.Filled.CheckCircle else Icons.Filled.Wifi,
                                            contentDescription = null,
                                            tint = if (session.activeStreamUrl.isNotBlank()) SayGreen else SayAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = session.statusMessage,
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                session.diagnosticLog.takeLast(2).forEach { logLine ->
                                    Text("• $logLine", color = Color(0xFF94A3B8), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        // Action Buttons: Direct In-App Wi-Fi Connect + Auto Scan
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = !session.connecting,
                                onClick = {
                                    source = DashcamSourceMode.WIFI_DASHCAM
                                    val cfg = currentDraftConfig().copy(source = DashcamSourceMode.WIFI_DASHCAM)
                                    scope.launch {
                                        val res = DashcamHubClient.connectToDashcamWifi(context, wifiSsid, wifiPassword, cfg)
                                        if (res.activeStreamUrl.isNotBlank()) {
                                            livePreviewOpen = true
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_direct_wifi_connect_btn")
                            ) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("اتصال مباشر بالداش كام", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = !session.connecting,
                                onClick = {
                                    source = DashcamSourceMode.WIFI_DASHCAM
                                    val cfg = currentDraftConfig().copy(source = DashcamSourceMode.WIFI_DASHCAM)
                                    scope.launch {
                                        val res = DashcamHubClient.probeAndHandshake(context, cfg)
                                        if (res.activeStreamUrl.isNotBlank()) {
                                            livePreviewOpen = true
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(0.75f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_auto_scan_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("فحص LIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        // Secondary Row: Live Preview Toggle + Remote Snapshot + System Wi-Fi fallback
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { livePreviewOpen = !livePreviewOpen },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_toggle_inline_live_btn")
                            ) {
                                Icon(Icons.Filled.Videocam, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (livePreviewOpen) "إخفاء البث" else "معاينة LIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val ok = DashcamHubClient.triggerRemoteSnapshot(context, currentDraftConfig())
                                        onToast(if (ok) "تم التقاط صورة وحفظها في الداش كام 📸" else "اتصل بشبكة الداش كام أولاً لالتقاط صورة")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_remote_snap_btn")
                            ) {
                                Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = SayAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("التقاط صورة", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { DashcamCatalog.openWifiSettings(context) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(0.85f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("واي فاي", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        // Embedded In-Hub Live Video Monitor
                        if (livePreviewOpen && source != DashcamSourceMode.VIRTUAL_ONLY) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF040810),
                                border = BorderStroke(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(186.dp)
                                    .testTag("dashcam_hub_inline_player")
                            ) {
                                InlineDashcamStreamPreview(
                                    config = currentDraftConfig(),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Quick Preset Selector Chips visible right on Tab 0 for 1-tap switching!
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DashcamCatalog.presets.take(5).forEach { preset ->
                        val selected = modelId == preset.id
                        Surface(
                            onClick = {
                                modelId = preset.id
                                preferTcp = preset.preferTcp
                                if (wifiSsid.isBlank() || DashcamCatalog.presets.any { it.ssidHint == wifiSsid }) {
                                    wifiSsid = preset.ssidHint
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) SayAccent.copy(alpha = 0.22f) else Color(0xFF131D2E),
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) SayAccent else Color(0xFF334155)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dashcam_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (selected) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SayAccent, modifier = Modifier.size(14.dp))
                                }
                                Text(preset.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // ================= TAB 1: BUILT-IN PHOTOS & VIDEOS GALLERY =================
            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GalleryFilterChip("الكل", mediaFilter == null) { mediaFilter = null }
                        GalleryFilterChip("فيديو", mediaFilter == DashcamMediaKind.VIDEO) { mediaFilter = DashcamMediaKind.VIDEO }
                        GalleryFilterChip("طوارئ", mediaFilter == DashcamMediaKind.EVENT) { mediaFilter = DashcamMediaKind.EVENT }
                        GalleryFilterChip("صور", mediaFilter == DashcamMediaKind.PHOTO) { mediaFilter = DashcamMediaKind.PHOTO }
                    }
                    OutlinedButton(
                        enabled = !session.mediaLoading,
                        onClick = {
                            scope.launch { DashcamHubClient.fetchMediaGallery(context, currentDraftConfig()) }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dashcam_refresh_gallery_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "تحديث المعرض", modifier = Modifier.size(16.dp))
                    }
                }

                val filtered = remember(session.mediaItems, mediaFilter) {
                    if (mediaFilter == null) session.mediaItems else session.mediaItems.filter { it.kind == mediaFilter }
                }

                if (session.mediaLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = SayAccent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Text("جاري قراءة الصور والفيديوهات من الداش كام…", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        }
                    }
                } else if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0E1A2B),
                        border = BorderStroke(1.dp, Color(0xFF283A56)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashcam_gallery_empty")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color(0xFF64748B), modifier = Modifier.size(34.dp))
                            Text(
                                text = "لم يتم العثور على ملفات بعد",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "1) شغّل نقطة Wi-Fi من شاشة الداش كام (70mai A810)\n2) اضغط «اتصال مباشر» في تبويب الربط\n3) اضغط «تحديث» لعرض الصور ومقاطع الفيديو هنا مباشرة",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    activeTab = 0
                                    scope.launch {
                                        DashcamHubClient.connectToDashcamWifi(context, wifiSsid, wifiPassword, currentDraftConfig())
                                        DashcamHubClient.fetchMediaGallery(context, currentDraftConfig())
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("اتصال وقراءة ملفات الداش كام", fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.take(30).forEach { item ->
                            Surface(
                                onClick = { activeMediaPreview = item },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF111C2D),
                                border = BorderStroke(
                                    1.dp,
                                    when (item.kind) {
                                        DashcamMediaKind.EVENT -> SayRed.copy(alpha = 0.6f)
                                        DashcamMediaKind.PHOTO -> SayAccent.copy(alpha = 0.55f)
                                        DashcamMediaKind.VIDEO -> Color(0xFF283A56)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when (item.kind) {
                                                    DashcamMediaKind.EVENT -> SayRed.copy(alpha = 0.22f)
                                                    DashcamMediaKind.PHOTO -> SayAccent.copy(alpha = 0.22f)
                                                    DashcamMediaKind.VIDEO -> SayBlue.copy(alpha = 0.22f)
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (item.kind == DashcamMediaKind.PHOTO) Icons.Filled.PhotoCamera else Icons.Filled.PlayArrow,
                                            contentDescription = item.kind.labelAr,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val meta = listOf(item.kind.labelAr, item.sizeText, item.timeText).filter { it.isNotBlank() }.joinToString(" • ")
                                        Text(meta, color = Color(0xFF94A3B8), fontSize = 10.5.sp, maxLines = 1)
                                    }
                                    Text("فتح", color = Color(0xFF38BDF8), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 2: ALL MODELS & ADVANCED SETTINGS =================
            2 -> {
                Text("اختر موديل الداش كام (يدعم 9 موديلات وأكثر)", color = Color(0xFFCBD5E1), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashcamCatalog.presets.forEach { preset ->
                        val selected = modelId == preset.id
                        Surface(
                            onClick = {
                                modelId = preset.id
                                preferTcp = preset.preferTcp
                                wifiSsid = preset.ssidHint
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) SayAccent.copy(alpha = 0.22f) else Color(0xFF131D2E),
                            border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) SayAccent else Color(0xFF334155)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dashcam_model_all_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (selected) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SayAccent, modifier = Modifier.size(15.dp))
                                }
                                Text(preset.name, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // View Style & Full-screen Tesla switches
                Text("طريقة العرض في وضع تسلا", color = Color(0xFFCBD5E1), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashcamViewStyle.entries.forEach { style ->
                        val selected = viewStyle == style
                        Surface(
                            onClick = { viewStyle = style },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) Color(0xFF0E3A53) else Color(0xFF131D2E),
                            border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF334155)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                Text(style.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                HubSwitchRow(
                    title = "شاشة تسلا الكاملة (مثل تحديث تسلا الجديد)",
                    subtitle = "عرض كامل للطريق والسيارات وعلامات التوجيه مع شريط شفاف سفلي",
                    checked = fullScreenTesla,
                    onCheckedChange = { fullScreenTesla = it }
                )
                HubSwitchRow(
                    title = "رصد السيارات بالذكاء الاصطناعي (بدون إنترنت)",
                    subtitle = "يرصد السيارات أمامك ويرسم إطاراتها ومجسماتها ثلاثية الأبعاد",
                    checked = aiVision,
                    onCheckedChange = { aiVision = it }
                )
                HubSwitchRow(
                    title = "بروتوكول TCP المستقر (موصى به لـ 70mai A810)",
                    subtitle = "يمنع تقطع بث RTSP على شبكة الواي فاي المحلية",
                    checked = preferTcp,
                    onCheckedChange = { preferTcp = it }
                )
                HubSwitchRow(
                    title = "تفضيل كاميرا USB خارجية (مدخل المرآة / الشاشة)",
                    subtitle = "للكاميرات المتصلة عبر USB بيانات على شاشات الأندرويد",
                    checked = preferUsb,
                    onCheckedChange = { preferUsb = it }
                )

                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("رابط بث مخصص (RTSP / HTTP محلي)") },
                    placeholder = { Text(selectedPreset.candidateUrls.firstOrNull() ?: "rtsp://192.168.0.1/live") },
                    singleLine = true,
                    isError = !customUrlValid,
                    supportingText = if (!customUrlValid) {
                        { Text("أدخل رابط rtsp:// أو http:// لشبكة الداش كام المحلية فقط", color = SayRed) }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashcam_custom_url_input")
                )

                if (DashcamCatalog.isAppInstalled(context, selectedPreset.companionPackage)) {
                    OutlinedButton(
                        onClick = { DashcamCatalog.launchCompanionApp(context, selectedPreset.companionPackage) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("فتح ${selectedPreset.companionAppName ?: "التطبيق الرسمي"} (اختياري)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Primary Save & Launch Tesla AR/3D Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier
                    .weight(0.36f)
                    .heightIn(min = 48.dp)
            ) {
                Text("إغلاق", fontWeight = FontWeight.Bold)
            }
            Button(
                enabled = customUrlValid,
                onClick = { onApply(currentDraftConfig()) },
                colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                modifier = Modifier
                    .weight(0.64f)
                    .heightIn(min = 48.dp)
                    .testTag("dashcam_save_apply_btn")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تشغيل في شاشة تسلا AR", fontWeight = FontWeight.Black)
            }
        }
    }

    // In-App Media Viewer / Video Player Dialog (bound to dashcam Wi-Fi Network!)
    activeMediaPreview?.let { item ->
        DashcamMediaPreviewDialog(
            item = item,
            onDismiss = { activeMediaPreview = null }
        )
    }
}

@Composable
private fun HubTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) SayBlue else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) Color.White else Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = if (selected) Color.White else Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GalleryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) SayAccent else Color(0xFF131D2E),
        border = BorderStroke(1.dp, if (selected) Color.White else Color(0xFF334155)),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                color = if (selected) Color(0xFF0F172A) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun HubSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF131D2E),
        border = BorderStroke(1.dp, Color(0xFF283A56)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color(0xFF94A3B8), fontSize = 10.5.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SayBlue)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun DashcamMediaPreviewDialog(
    item: DashcamMediaItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A111D),
            border = BorderStroke(1.2.dp, Color(0xFF334155)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.name,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق", tint = Color.White)
                    }
                }

                if (item.kind == DashcamMediaKind.PHOTO) {
                    var bmp by remember(item.url) { mutableStateOf<android.graphics.Bitmap?>(null) }
                    var loading by remember(item.url) { mutableStateOf(true) }
                    LaunchedEffect(item.url) {
                        loading = true
                        bmp = withContext(Dispatchers.IO) {
                            runCatching {
                                val net = DashcamHubClient.activeWifiNetwork(context)
                                val url = URL(item.url)
                                val conn = (if (net != null) net.openConnection(url) else url.openConnection()) as HttpURLConnection
                                conn.connectTimeout = 4_000
                                conn.readTimeout = 6_000
                                try {
                                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                                } finally {
                                    conn.disconnect()
                                }
                            }.getOrNull()
                        }
                        loading = false
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF040810)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            loading -> CircularProgressIndicator(color = SayAccent)
                            bmp != null -> Image(
                                bitmap = bmp!!.asImageBitmap(),
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> Text("تعذّر تحميل الصورة من الداش كام", color = SayAmber, fontSize = 12.sp)
                        }
                    }
                } else {
                    val player = remember(context, item.url) {
                        ExoPlayer.Builder(context).build().apply {
                            setMediaItem(MediaItem.fromUri(item.url))
                            prepare()
                            playWhenReady = true
                        }
                    }
                    DisposableEffect(player) {
                        onDispose { runCatching { player.release() } }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                TextureView(ctx).also { tv -> player.setVideoTextureView(tv) }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InlineDashcamStreamPreview(
    config: DashcamConfig,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val streamUrl = remember(config) {
        config.customUrl.trim().ifBlank {
            DashcamCatalog.presetById(config.modelId).candidateUrls.firstOrNull().orEmpty()
        }
    }
    if (streamUrl.isBlank()) {
        Box(modifier = modifier.background(Color(0xFF040810)), contentAlignment = Alignment.Center) {
            Text("اختر موديل الداش كام أو أدخل رابط البث", color = SayAmber, fontSize = 12.sp)
        }
        return
    }
    val player = remember(context, streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(streamUrl))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { runCatching { player.release() } }
    }
    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv -> player.setVideoTextureView(tv) }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

