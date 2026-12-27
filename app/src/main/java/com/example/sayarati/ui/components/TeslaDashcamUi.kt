package com.example.sayarati.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import com.example.sayarati.service.DashcamCatalog
import com.example.sayarati.service.DashcamConfig
import com.example.sayarati.service.DashcamNetworkBinder
import com.example.sayarati.service.DashcamSourceMode
import com.example.sayarati.service.DashcamViewStyle
import com.example.sayarati.service.DetectedRoadVehicle
import com.example.sayarati.service.RoadVisionAnalyzer
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayAmber
import com.example.sayarati.ui.theme.SayBlue
import com.example.sayarati.ui.theme.SayGreen
import com.example.sayarati.ui.theme.SayRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.concurrent.Executors

enum class DashcamFeedStatus {
    IDLE, CONNECTING, LIVE, ERROR, PERMISSION_NEEDED
}

/**
 * Renders the live road camera background inside Tesla 3D Mode:
 * - [DashcamSourceMode.WIFI_DASHCAM]: Low-latency Media3 ExoPlayer RTSP/HTTP bound to the Wi-Fi
 *   SocketFactory so 4G/5G mobile internet keeps maps & AI advisor online simultaneously!
 * - [DashcamSourceMode.DEVICE_CAMERA]: CameraX Preview + ImageAnalysis (supports phone rear camera
 *   AND Android head-unit external USB UVC cameras).
 * Both modes optionally run offline ML Kit Object Detection via [RoadVisionAnalyzer].
 */
@Composable
fun DashcamLiveFeedLayer(
    config: DashcamConfig,
    onVehiclesDetected: (List<DetectedRoadVehicle>) -> Unit,
    onStatusChanged: (DashcamFeedStatus, String) -> Unit,
    onOpenSetup: () -> Unit,
    onSwitchToDeviceCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (config.source) {
        DashcamSourceMode.VIRTUAL_ONLY -> {
            LaunchedEffect(Unit) {
                onVehiclesDetected(emptyList())
                onStatusChanged(DashcamFeedStatus.IDLE, "")
            }
        }
        DashcamSourceMode.WIFI_DASHCAM -> {
            WifiRtspDashcamFeed(
                config = config,
                onVehiclesDetected = onVehiclesDetected,
                onStatusChanged = onStatusChanged,
                onOpenSetup = onOpenSetup,
                onSwitchToDeviceCamera = onSwitchToDeviceCamera,
                modifier = modifier
            )
        }
        DashcamSourceMode.DEVICE_CAMERA -> {
            DeviceCameraXFeed(
                config = config,
                onVehiclesDetected = onVehiclesDetected,
                onStatusChanged = onStatusChanged,
                modifier = modifier
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun WifiRtspDashcamFeed(
    config: DashcamConfig,
    onVehiclesDetected: (List<DetectedRoadVehicle>) -> Unit,
    onStatusChanged: (DashcamFeedStatus, String) -> Unit,
    onOpenSetup: () -> Unit,
    onSwitchToDeviceCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preset = remember(config.modelId) { DashcamCatalog.presetById(config.modelId) }
    val candidates = remember(config.modelId, config.customUrl) { DashcamCatalog.candidateUrlsFor(config) }

    var retryNonce by remember { mutableIntStateOf(0) }
    var candidateIdx by remember(config.modelId, config.customUrl, retryNonce) { mutableIntStateOf(0) }
    var status by remember { mutableStateOf(DashcamFeedStatus.CONNECTING) }
    var statusDetail by remember { mutableStateOf("جاري الاتصال بـ ${preset.name}…") }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val analyzer = remember { RoadVisionAnalyzer(minIntervalMs = 230L) }
    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            onVehiclesDetected(emptyList())
        }
    }

    val player = remember(context) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(400, 1_800, 250, 400)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                playWhenReady = true
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        status = DashcamFeedStatus.LIVE
                        statusDetail = "بث مباشر • ${preset.name}"
                        onStatusChanged(status, statusDetail)
                    }
                    Player.STATE_BUFFERING -> {
                        if (status != DashcamFeedStatus.LIVE) {
                            status = DashcamFeedStatus.CONNECTING
                            statusDetail = "جاري الاتصال بـ ${preset.name}…"
                            onStatusChanged(status, statusDetail)
                        }
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (candidateIdx + 1 < candidates.size) {
                    candidateIdx += 1
                } else {
                    status = DashcamFeedStatus.ERROR
                    statusDetail = "تعذّر فتح البث من ${preset.name} — تأكد من الاتصال بواي فاي الكاميرا (${preset.ssidHint})"
                    onStatusChanged(status, statusDetail)
                    onVehiclesDetected(emptyList())
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            runCatching { player.setVideoTextureView(null) }
            runCatching { player.release() }
        }
    }

    // Bind and prepare current candidate stream URL using Wi-Fi SocketFactory
    LaunchedEffect(candidates, candidateIdx, config.preferTcp, retryNonce) {
        if (candidates.isEmpty()) {
            status = DashcamFeedStatus.ERROR
            statusDetail = "لا يوجد رابط بث صالح — افتح إعدادات الداش كام"
            onStatusChanged(status, statusDetail)
            return@LaunchedEffect
        }
        val url = candidates[candidateIdx.coerceIn(0, candidates.lastIndex)]
        status = DashcamFeedStatus.CONNECTING
        statusDetail = "جاري الاتصال (${candidateIdx + 1}/${candidates.size}) • ${preset.name}…"
        onStatusChanged(status, statusDetail)

        val wifiSf = DashcamNetworkBinder.wifiSocketFactoryOrDefault(context)
        val item = MediaItem.fromUri(url)
        runCatching {
            player.stop()
            if (url.startsWith("rtsp://", true) || url.startsWith("rtsps://", true)) {
                val src = RtspMediaSource.Factory()
                    .setForceUseRtpTcp(config.preferTcp)
                    .setTimeoutMs(6_000L)
                    .setSocketFactory(wifiSf)
                    .createMediaSource(item)
                player.setMediaSource(src)
            } else {
                player.setMediaItem(item)
            }
            player.prepare()
            player.playWhenReady = true
        }.onFailure {
            if (candidateIdx + 1 < candidates.size) {
                candidateIdx += 1
            } else {
                status = DashcamFeedStatus.ERROR
                statusDetail = "تعذّر تهيئة البث المباشر من ${preset.name}"
                onStatusChanged(status, statusDetail)
            }
        }
    }

    // Sample TextureView frames for offline ML Kit vehicle detection when LIVE & AI Vision enabled
    LaunchedEffect(status, config.aiVisionEnabled, textureViewRef) {
        if (status != DashcamFeedStatus.LIVE || !config.aiVisionEnabled) {
            onVehiclesDetected(emptyList())
            return@LaunchedEffect
        }
        while (isActive) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                val bmp = runCatching { tv.getBitmap(480, 270) }.getOrNull()
                if (bmp != null) {
                    analyzer.analyzeBitmap(bmp, onVehiclesDetected)
                }
            }
            delay(240L)
        }
    }

    Box(modifier = modifier.background(Color(0xFF060B14))) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    textureViewRef = tv
                    player.setVideoTextureView(tv)
                }
            },
            update = { tv ->
                if (textureViewRef !== tv) {
                    textureViewRef = tv
                    player.setVideoTextureView(tv)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle connecting or actionable fallback overlay (never leaves a dead black screen!)
        if (status == DashcamFeedStatus.CONNECTING || status == DashcamFeedStatus.ERROR) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC070D19))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status == DashcamFeedStatus.CONNECTING) {
                        CircularProgressIndicator(
                            color = SayAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Wifi,
                            contentDescription = "حالة اتصال الداش كام",
                            tint = SayAmber,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = statusDetail,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 3
                    )
                    if (status == DashcamFeedStatus.ERROR) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    candidateIdx = 0
                                    retryNonce++
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = SayBlue,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_retry_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "إعادة المحاولة", tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text("إعادة", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Surface(
                                onClick = { DashcamCatalog.openWifiSettings(context) },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF475569)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_open_wifi_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Wifi, contentDescription = "الواي فاي", tint = SayAccent, modifier = Modifier.size(16.dp))
                                    Text("الواي فاي", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Surface(
                                onClick = onSwitchToDeviceCamera,
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0F2A24),
                                border = BorderStroke(1.dp, SayGreen.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dashcam_fallback_device_cam_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = "كاميرا الجهاز", tint = SayGreen, modifier = Modifier.size(16.dp))
                                    Text("كاميرا الجهاز", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (DashcamCatalog.isAppInstalled(context, preset.companionPackage)) {
                            Surface(
                                onClick = { DashcamCatalog.launchCompanionApp(context, preset.companionPackage) },
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, SayAccent.copy(alpha = 0.65f)),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = preset.companionAppName, tint = SayAccent, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = "فتح ${preset.companionAppName ?: "تطبيق الكاميرا"}",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = onOpenSetup,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text("تغيير الموديل أو الرابط", color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
@Composable
private fun DeviceCameraXFeed(
    config: DashcamConfig,
    onVehiclesDetected: (List<DetectedRoadVehicle>) -> Unit,
    onStatusChanged: (DashcamFeedStatus, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }

    val analyzer = remember { RoadVisionAnalyzer(minIntervalMs = 160L) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            analysisExecutor.shutdown()
            onVehiclesDetected(emptyList())
        }
    }

    if (!hasPermission) {
        LaunchedEffect(Unit) {
            onStatusChanged(DashcamFeedStatus.PERMISSION_NEEDED, "يتطلب إذن الكاميرا")
        }
        Box(
            modifier = modifier
                .background(Color(0xFF070D19))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "إذن الكاميرا", tint = SayAccent, modifier = Modifier.size(30.dp))
                Text(
                    text = "اسمح بالوصول للكاميرا لتشغيل الواقع المعزز ورصد السيارات",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dashcam_request_cam_perm_btn")
                ) {
                    Text("تفعيل الكاميرا", fontWeight = FontWeight.Black)
                }
            }
        }
        return
    }

    DisposableEffect(previewViewRef, config.aiVisionEnabled, config.preferExternalUsbCamera, lifecycleOwner) {
        val pv = previewViewRef
        var boundProvider: ProcessCameraProvider? = null
        if (pv != null) {
            onStatusChanged(DashcamFeedStatus.CONNECTING, "جاري تشغيل الكاميرا…")
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    boundProvider = provider
                    provider.unbindAll()

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = pv.surfaceProvider
                    }
                    val selector = resolveCameraSelector(context, provider, config.preferExternalUsbCamera)
                    if (config.aiVisionEnabled) {
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            analyzer.analyzeImageProxy(proxy, onVehiclesDetected)
                        }
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    } else {
                        onVehiclesDetected(emptyList())
                        provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    }
                    onStatusChanged(DashcamFeedStatus.LIVE, "كاميرا مباشرة • رصد حي")
                }.onFailure {
                    onStatusChanged(DashcamFeedStatus.ERROR, "تعذّر تشغيل كاميرا الجهاز/USB")
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            runCatching { boundProvider?.unbindAll() }
        }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }.also { previewViewRef = it }
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalCamera2Interop::class)
private fun resolveCameraSelector(
    context: Context,
    provider: ProcessCameraProvider,
    preferExternalUsb: Boolean
): CameraSelector {
    if (preferExternalUsb) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val externalId = runCatching {
            cm?.cameraIdList?.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_EXTERNAL
            }
        }.getOrNull()
        if (externalId != null) {
            val extSelector = CameraSelector.Builder()
                .addCameraFilter { infos ->
                    infos.filter { Camera2CameraInfo.from(it).cameraId == externalId }
                }
                .build()
            if (runCatching { provider.hasCamera(extSelector) }.getOrDefault(false)) {
                return extSelector
            }
        }
    }
    return when {
        runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) ->
            CameraSelector.DEFAULT_BACK_CAMERA
        runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
            CameraSelector.DEFAULT_FRONT_CAMERA
        else -> CameraSelector.Builder().build()
    }
}

/**
 * Multi-model Dashcam & Tesla AR/3D Vision Setup Sheet.
 * Supports 70mai A810, 70mai A800S/A500S/A510/M300/Omni, DDPAI, Viofo, AZDOME, BlackVue, Yi,
 * Custom RTSP/HTTP URLs, and Phone/USB CameraX.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashcamSetupSheetContent(
    current: DashcamConfig,
    onApply: (DashcamConfig) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var source by remember(current) { mutableStateOf(current.source) }
    var viewStyle by remember(current) { mutableStateOf(current.viewStyle) }
    var modelId by remember(current) { mutableStateOf(current.modelId) }
    var customUrl by remember(current) { mutableStateOf(current.customUrl) }
    var aiVision by remember(current) { mutableStateOf(current.aiVisionEnabled) }
    var preferTcp by remember(current) { mutableStateOf(current.preferTcp) }
    var showMiniPip by remember(current) { mutableStateOf(current.showMiniPipIn3d) }
    var preferUsb by remember(current) { mutableStateOf(current.preferExternalUsbCamera) }

    val selectedPreset = remember(modelId) { DashcamCatalog.presetById(modelId) }
    val customUrlValid = customUrl.isBlank() || DashcamCatalog.validateStreamUrl(customUrl) != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("dashcam_setup_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Videocam, contentDescription = "الداش كام", tint = SayAccent)
                Column {
                    Text("ربط الداش كام مع مود تيسلا", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("واقع معزز AR + رصد السيارات 3D بدون إنترنت", color = Color(0xFF94A3B8), fontSize = 11.5.sp)
                }
            }
        }

        // 1. Source Mode Selector
        Text("مصدر الرؤية", color = Color(0xFFCBD5E1), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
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
                        .heightIn(min = 56.dp)
                        .testTag("dashcam_source_${mode.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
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
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.height(3.dp))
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

        // 2. Display Mode (AR Overlay vs Tesla 3D + Vision) when camera active
        if (source != DashcamSourceMode.VIRTUAL_ONLY) {
            Text("طريقة العرض داخل مود تيسلا", color = Color(0xFFCBD5E1), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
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
                            .testTag("dashcam_style_${style.id}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                            Text(
                                text = style.label,
                                color = if (selected) Color.White else Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // 3. Multi-Model Dashcam Picker (when Wi-Fi Dashcam is selected)
        if (source == DashcamSourceMode.WIFI_DASHCAM) {
            Text("اختر موديل الداش كام (يدعم عدة موديلات)", color = Color(0xFFCBD5E1), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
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
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) SayAccent.copy(alpha = 0.22f) else Color(0xFF131D2E),
                        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) SayAccent else Color(0xFF334155)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dashcam_preset_${preset.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SayAccent, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                text = preset.name,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Helpful model connection hint card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0E1A2B),
                border = BorderStroke(1.dp, Color(0xFF283A56)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${selectedPreset.name} • الشبكة: ${selectedPreset.ssidHint}",
                        color = Color(0xFF7DD3FC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black
                    )
                    if (selectedPreset.notesAr.isNotBlank()) {
                        Text(selectedPreset.notesAr, color = Color(0xFFCBD5E1), fontSize = 11.5.sp)
                    }
                    Text(
                        text = "الرابط الافتراضي: ${selectedPreset.candidateUrls.firstOrNull().orEmpty()}",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { DashcamCatalog.openWifiSettings(context) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Wifi, contentDescription = "إعدادات الواي فاي", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إعدادات الواي فاي", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        if (DashcamCatalog.isAppInstalled(context, selectedPreset.companionPackage)) {
                            OutlinedButton(
                                onClick = { DashcamCatalog.launchCompanionApp(context, selectedPreset.companionPackage) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(selectedPreset.companionAppName ?: "التطبيق", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it },
                label = { Text("رابط بث مخصص (اختياري — RTSP / HTTP محلي)") },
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
        }

        // 4. Smart Vision & Transport Toggles
        if (source != DashcamSourceMode.VIRTUAL_ONLY) {
            DashcamSwitchRow(
                title = "رصد السيارات بالذكاء الاصطناعي (بدون إنترنت)",
                subtitle = "يكتشف السيارات أمامك ويرسمها في الواقع المعزز أو كمجسمات 3D",
                checked = aiVision,
                onCheckedChange = { aiVision = it }
            )
            if (viewStyle == DashcamViewStyle.TESLA_3D_VISION) {
                DashcamSwitchRow(
                    title = "نافذة مصغرة للبث المباشر داخل وضع 3D",
                    subtitle = "يعرض زاوية مصغرة للطريق الحقيقي فوق طريق تيسلا 3D",
                    checked = showMiniPip,
                    onCheckedChange = { showMiniPip = it }
                )
            }
            if (source == DashcamSourceMode.WIFI_DASHCAM) {
                DashcamSwitchRow(
                    title = "بروتوكول TCP المستقر (موصى به لـ 70mai)",
                    subtitle = "يمنع تقطع الصورة على شبكات الواي فاي المحلية للداش كام",
                    checked = preferTcp,
                    onCheckedChange = { preferTcp = it }
                )
            }
            if (source == DashcamSourceMode.DEVICE_CAMERA) {
                DashcamSwitchRow(
                    title = "تفضيل كاميرا USB خارجية (لشاشات الأندرويد)",
                    subtitle = "يستخدم كاميرا USB بيانات إن وُجدت، وإلا الكاميرا الخلفية",
                    checked = preferUsb,
                    onCheckedChange = { preferUsb = it }
                )
            }
        }

        // 5. Save & Apply Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier
                    .weight(0.4f)
                    .heightIn(min = 48.dp)
            ) {
                Text("إلغاء", fontWeight = FontWeight.Bold)
            }
            Button(
                enabled = customUrlValid,
                onClick = {
                    onApply(
                        DashcamConfig(
                            source = source,
                            viewStyle = viewStyle,
                            modelId = modelId,
                            customUrl = customUrl.trim(),
                            aiVisionEnabled = aiVision,
                            preferTcp = preferTcp,
                            showMiniPipIn3d = showMiniPip,
                            preferExternalUsbCamera = preferUsb
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SayBlue),
                modifier = Modifier
                    .weight(0.6f)
                    .heightIn(min = 48.dp)
                    .testTag("dashcam_save_apply_btn")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("حفظ وتشغيل", fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun DashcamSwitchRow(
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
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SayBlue
                )
            )
        }
    }
}
