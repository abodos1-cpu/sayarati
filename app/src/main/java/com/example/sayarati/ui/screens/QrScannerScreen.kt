package com.example.sayarati.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sayarati.ui.theme.SayAccent
import com.example.sayarati.ui.theme.SayBg
import com.example.sayarati.ui.theme.SayTextSecondary
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Lightweight pure-Java ZXing QR decoder for CameraX YUV_420_888 frames.
 * Eliminates the ~10 MB ML Kit Barcode native binary while decoding QR codes accurately
 * in both normal and 90-degree rotated head-unit/phone camera orientations.
 */
internal class ZxingQrDecoder {
    private val reader = MultiFormatReader().apply {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
            put(DecodeHintType.TRY_HARDER, true)
        }
        setHints(hints)
    }

    fun decodeImageProxy(proxy: ImageProxy): String? {
        if (proxy.format != ImageFormat.YUV_420_888 || proxy.planes.isEmpty()) return null
        val yPlane = proxy.planes[0]
        val width = proxy.width
        val height = proxy.height
        if (width <= 0 || height <= 0) return null

        val yData = extractLuminance(
            buffer = yPlane.buffer,
            width = width,
            height = height,
            rowStride = yPlane.rowStride,
            pixelStride = yPlane.pixelStride
        )
        return decodeLuminance(yData, width, height)
    }

    fun decodeLuminance(yData: ByteArray, width: Int, height: Int): String? {
        if (yData.size < width * height || width <= 0 || height <= 0) return null
        // 1. Direct orientation pass (fastest — covers standard landscape & portrait QR codes)
        tryDecode(yData, width, height)?.let { return it }
        // 2. Rotated 90° pass for head-unit/sensor orientation mismatch
        val rotated = rotate90(yData, width, height)
        return tryDecode(rotated, height, width)
    }

    private fun tryDecode(data: ByteArray, width: Int, height: Int): String? {
        return try {
            val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            reader.decodeWithState(bitmap)?.text?.takeIf { it.isNotBlank() }
        } catch (_: NotFoundException) {
            null
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }

    private fun extractLuminance(
        buffer: java.nio.ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ): ByteArray {
        val dup = buffer.duplicate()
        dup.rewind()
        val out = ByteArray(width * height)
        if (pixelStride == 1 && rowStride == width) {
            dup.get(out, 0, out.size.coerceAtMost(dup.remaining()))
            return out
        }
        val rowBuf = ByteArray(rowStride)
        var dstOffset = 0
        for (row in 0 until height) {
            val remaining = dup.remaining()
            if (remaining <= 0) break
            val toRead = minOf(rowStride, remaining)
            dup.get(rowBuf, 0, toRead)
            if (pixelStride == 1) {
                System.arraycopy(rowBuf, 0, out, dstOffset, minOf(width, toRead))
            } else {
                var col = 0
                var srcIdx = 0
                while (col < width && srcIdx < toRead) {
                    out[dstOffset + col] = rowBuf[srcIdx]
                    col++
                    srcIdx += pixelStride
                }
            }
            dstOffset += width
        }
        return out
    }

    private fun rotate90(src: ByteArray, width: Int, height: Int): ByteArray {
        val dst = ByteArray(width * height)
        for (y in 0 until height) {
            val rowOff = y * width
            val dstCol = height - 1 - y
            for (x in 0 until width) {
                dst[x * height + dstCol] = src[rowOff + x]
            }
        }
        return dst
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    onScanned: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteInput by remember { mutableStateOf("") }
    var scannedOnce by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) launcher.launch(Manifest.permission.CAMERA)
    }

    Scaffold(
        containerColor = SayBg,
        topBar = {
            TopAppBar(
                title = { Text("مسح رمز ربط السيارة", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("qr_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF141E2B),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (hasCameraPerm) {
                CameraQrPreview(
                    onCodeDetected = { raw ->
                        if (!scannedOnce) {
                            scannedOnce = true
                            onScanned(raw)
                        }
                    }
                )
                // Viewfinder overlay
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(250.dp),
                        color = Color.Transparent,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(3.dp, SayAccent)
                    ) {}
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "نحتاج صلاحية الكاميرا لمسح رمز الربط من شاشة السيارة",
                        color = Color.White,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { launcher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = SayAccent)
                    ) {
                        Text("تفعيل الكاميرا", color = Color.White)
                    }
                }
            }

            // Bottom paste fallback
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xD90F1720))
                    .navigationBarsPadding()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "وجّه الكاميرا نحو رمز QR الظاهر في جهاز السيارة (المزيد ← ربط الجوال)",
                    color = SayTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showPasteDialog = true },
                    modifier = Modifier.testTag("qr_paste_fallback_btn"),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.size(8.dp))
                    Text("أو لصق كود الربط يدوياً", color = Color.White)
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            containerColor = Color(0xFF162130),
            title = { Text("لصق كود الربط", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = { pasteInput = it },
                        placeholder = { Text("""{"db":"...","id":"...","n":"سيارتي"}""", fontSize = 12.sp) },
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_paste_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasteDialog = false
                        onScanned(pasteInput.trim())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SayAccent),
                    modifier = Modifier.testTag("qr_paste_confirm_btn")
                ) {
                    Text("ربط", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("إلغاء", color = SayTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CameraQrPreview(onCodeDetected: (String) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val decoder = remember { ZxingQrDecoder() }
    val cameraProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderRef.getAndSet(null)?.unbindAll() }
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val mainExecutor = ContextCompat.getMainExecutor(ctx)
            val previewView = PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
                cameraProviderRef.set(provider)
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    try {
                        val raw = decoder.decodeImageProxy(proxy)
                        if (!raw.isNullOrBlank()) {
                            mainExecutor.execute { onCodeDetected(raw) }
                        }
                    } finally {
                        proxy.close()
                    }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, mainExecutor)
            previewView
        }
    )
}
