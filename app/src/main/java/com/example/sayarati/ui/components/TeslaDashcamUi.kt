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
import com.example.sayarati.service.DashcamHubClient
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

    // Bind, run manufacturer CGI wake-up handshake on first candidate, and prepare stream via bound Wi-Fi SocketFactory
    LaunchedEffect(candidates, candidateIdx, config.preferTcp, retryNonce) {
        val activeFromHub = DashcamHubClient.session.value.activeStreamUrl
        val effectiveCandidates = if (activeFromHub.isNotBlank() && DashcamCatalog.validateStreamUrl(activeFromHub) != null) {
            (listOf(activeFromHub) + candidates).distinct()
        } else candidates
        if (effectiveCandidates.isEmpty()) {
            status = DashcamFeedStatus.ERROR
            statusDetail = "لا يوجد رابط بث صالح — افتح تطبيق الداش كام المدمج"
            onStatusChanged(status, statusDetail)
            return@LaunchedEffect
        }
        if (candidateIdx == 0) {
            // Wake up 70mai / Novatek / DDPAI live-view CGI endpoint before opening RTSP!
            runCatching { DashcamHubClient.probeAndHandshake(context, config) }
        }
        val url = effectiveCandidates[candidateIdx.coerceIn(0, effectiveCandidates.lastIndex)]
        status = DashcamFeedStatus.CONNECTING
        statusDetail = "جاري الاتصال (${candidateIdx + 1}/${effectiveCandidates.size}) • ${preset.name}…"
        onStatusChanged(status, statusDetail)

        val wifiSf = DashcamHubClient.activeSocketFactory(context)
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
@Composable
fun DashcamSetupSheetContent(
    current: DashcamConfig,
    onApply: (DashcamConfig) -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit = {}
) {
    DashcamHubSheetContent(
        current = current,
        onApply = onApply,
        onClose = onClose,
        onToast = onToast
    )
}

