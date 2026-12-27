package com.example.sayarati.service

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Normalized bounding box of a detected object in [0..1] camera frame coordinates.
 */
data class NormalizedVisionBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val trackingId: Int? = null
)

/**
 * Real-time road vehicle/obstacle detected on-device via ML Kit Object Detection
 * (works 100% offline on both Wi-Fi Dashcam RTSP frames and Phone/USB CameraX frames).
 */
data class DetectedRoadVehicle(
    val id: String,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val lateralNorm: Float,   // -1.2 (left lane) .. 0 (our lane) .. +1.2 (right lane)
    val depthNorm: Float,     // 0.05 (very close) .. 1.0 (far horizon)
    val distanceM: Int,       // Estimated real-world distance ahead in meters
    val closeWarning: Boolean,
    val label: String
)

/**
 * Pure geometry & filtering mapper turning raw ML Kit bounding boxes into road vehicles
 * suitable for BOTH AR HUD boxes and Tesla 3D Virtual Highway vehicle projection.
 */
object RoadVisionMapper {
    fun mapBoxesToVehicles(
        boxes: List<NormalizedVisionBox>,
        maxVehicles: Int = 5
    ): List<DetectedRoadVehicle> {
        val out = ArrayList<DetectedRoadVehicle>()
        for ((idx, b) in boxes.withIndex()) {
            val l = b.left.coerceIn(0f, 1f)
            val r = b.right.coerceIn(0f, 1f)
            val t = b.top.coerceIn(0f, 1f)
            val bot = b.bottom.coerceIn(0f, 1f)
            val w = r - l
            val h = bot - t

            // Filter out tiny distant specks, full-frame artifacts, sky objects, and own car hood
            if (w < 0.055f || w > 0.78f) continue
            if (h < 0.05f || h > 0.75f) continue
            if (bot < 0.24f || bot > 0.96f) continue
            if (t < 0.06f && bot < 0.34f) continue // high sky / overhead sign
            val aspect = w / h
            if (aspect < 0.35f || aspect > 3.6f) continue

            val cx = (l + r) * 0.5f
            val lateralNorm = ((cx - 0.5f) * 2.35f).coerceIn(-1.2f, 1.2f)

            // Perspective distance estimate calibrated for wide-angle dashcam/phone lenses (~105–135 deg FOV):
            // a ~1.9m wide vehicle subtends width w ~= 4.2 / distanceM, fused with vertical horizon position.
            val distByWidth = 4.2f / w
            val horizonFactor = ((0.94f - bot) / 0.62f).coerceIn(0.05f, 1.0f)
            val distByHorizon = 4f + horizonFactor * 68f
            val estDistM = (distByWidth * 0.72f + distByHorizon * 0.28f).roundToInt().coerceIn(3, 140)
            val depthNorm = (estDistM / 80f).coerceIn(0.06f, 0.96f)

            val inOwnLane = abs(lateralNorm) < 0.42f
            val closeWarning = inOwnLane && estDistM <= 15
            val label = when {
                closeWarning -> "انتبه • قريب"
                w > 0.28f && h > 0.26f -> "شاحنة / دفع رباعي"
                else -> "مركبة"
            }

            out.add(
                DetectedRoadVehicle(
                    id = "vis_${b.trackingId ?: idx}",
                    leftNorm = l,
                    topNorm = t,
                    rightNorm = r,
                    bottomNorm = bot,
                    lateralNorm = lateralNorm,
                    depthNorm = depthNorm,
                    distanceM = estDistM,
                    closeWarning = closeWarning,
                    label = label
                )
            )
        }
        return out.sortedBy { it.distanceM }.take(maxVehicles)
    }
}

/**
 * Offline ML Kit Object Detector wrapper with rate-limiting and short persistence smoothing
 * so Tesla 3D & AR bounding overlays stay fluid and light on car head-unit CPUs.
 */
class RoadVisionAnalyzer(
    private val minIntervalMs: Long = 180L
) {
    private val detector: ObjectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .build()
    )
    private val busy = AtomicBoolean(false)
    @Volatile private var lastRunMs: Long = 0L
    @Volatile private var lastNonEmptyAtMs: Long = 0L
    @Volatile private var cachedVehicles: List<DetectedRoadVehicle> = emptyList()

    @OptIn(ExperimentalGetImage::class)
    fun analyzeImageProxy(
        imageProxy: ImageProxy,
        onVehicles: (List<DetectedRoadVehicle>) -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRunMs < minIntervalMs || !busy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            busy.set(false)
            imageProxy.close()
            return
        }
        lastRunMs = now
        val rot = imageProxy.imageInfo.rotationDegrees
        val uprightW = if (rot == 90 || rot == 270) imageProxy.height else imageProxy.width
        val uprightH = if (rot == 90 || rot == 270) imageProxy.width else imageProxy.height
        val input = InputImage.fromMediaImage(mediaImage, rot)
        detector.process(input)
            .addOnSuccessListener { objs ->
                emitMapped(objs, uprightW, uprightH, onVehicles)
            }
            .addOnCompleteListener {
                busy.set(false)
                imageProxy.close()
            }
    }

    fun analyzeBitmap(
        bitmap: Bitmap,
        onVehicles: (List<DetectedRoadVehicle>) -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRunMs < minIntervalMs || !busy.compareAndSet(false, true)) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        lastRunMs = now
        val w = bitmap.width
        val h = bitmap.height
        val input = InputImage.fromBitmap(bitmap, 0)
        detector.process(input)
            .addOnSuccessListener { objs ->
                emitMapped(objs, w, h, onVehicles)
            }
            .addOnCompleteListener {
                busy.set(false)
                if (!bitmap.isRecycled) bitmap.recycle()
            }
    }

    private fun emitMapped(
        objects: List<DetectedObject>,
        frameW: Int,
        frameH: Int,
        onVehicles: (List<DetectedRoadVehicle>) -> Unit
    ) {
        if (frameW <= 0 || frameH <= 0) return
        val boxes = objects.map { obj ->
            val r = obj.boundingBox
            NormalizedVisionBox(
                left = r.left.toFloat() / frameW.toFloat(),
                top = r.top.toFloat() / frameH.toFloat(),
                right = r.right.toFloat() / frameW.toFloat(),
                bottom = r.bottom.toFloat() / frameH.toFloat(),
                trackingId = obj.trackingId
            )
        }
        val mapped = RoadVisionMapper.mapBoxesToVehicles(boxes)
        val now = SystemClock.elapsedRealtime()
        if (mapped.isNotEmpty()) {
            cachedVehicles = mapped
            lastNonEmptyAtMs = now
            onVehicles(mapped)
        } else if (now - lastNonEmptyAtMs < 550L) {
            // Brief persistence prevents flicker between consecutive frames
            onVehicles(cachedVehicles)
        } else {
            cachedVehicles = emptyList()
            onVehicles(emptyList())
        }
    }

    fun close() {
        runCatching { detector.close() }
    }
}
