package com.example.sayarati.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * True real-time 3D automotive & navigation pointer renderer.
 *
 * Projects sculpted multi-part 3D vehicles (SUV, 4x4, Pickup, Sedan, Sport, Compact),
 * a raised 3D beveled crystal navigation arrow, and a 3D cylindrical navigation puck
 * using the live MapLibre camera pitch (0°..65°), relative heading yaw (0°..360°),
 * and zoom level so the vehicle physically stands UP off the road in 3D mode,
 * turns smoothly in 3D perspective, and adapts cleanly to zoom-in and zoom-out.
 */
class Car3DRenderer {

    private data class V3(val x: Float, val y: Float, val z: Float)

    private enum class MatType {
        PAINT,       // Glossy metallic car body paint (strong specular + clearcoat)
        GLASS,       // Smoked automotive glass (deep navy-slate + crisp sky reflection)
        TRIM_DARK,   // Matte dark rubber, bumpers, grille, bed liner
        CHROME,      // Bright metallic alloy rims, roll-bar, roof rails, bevels
        PORCELAIN,   // Crisp white-pearl disc / protective bevel rim
        EMISSIVE     // Self-lit LED headlights / crimson taillights
    }

    private class Face3D(
        val sx: FloatArray,
        val sy: FloatArray,
        val count: Int,
        val depth: Float,
        val fillColor: Int,
        val strokeColor: Int,
        val strokeWidth: Float
    )

    private val faces = ArrayList<Face3D>(128)
    private val path = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    // Active projection state for the current draw call
    private var originX = 0f
    private var originY = 0f
    private var unitPx = 60f
    private var cosYaw = 1f
    private var sinYaw = 0f
    private var cosPitch = 1f
    private var sinPitch = 0f
    private val fovDist = 6.6f

    // Directional studio sunlight in camera-relative upper-front-left space
    private val lightX = -0.38f
    private val lightY = 0.44f
    private val lightZ = 0.81f

    companion object {
        /** Smooth adaptive scale factor based on map zoom (compact zoomed-out, bold zoomed-in). */
        fun zoomScaleFactor(zoom: Double): Float {
            val z = zoom.toFloat()
            return when {
                z <= 6f -> 0.54f
                z <= 10f -> lerp(0.54f, 0.72f, (z - 6f) / 4f)
                z <= 14f -> lerp(0.72f, 0.96f, (z - 10f) / 4f)
                z <= 16.5f -> lerp(0.96f, 1.18f, (z - 14f) / 2.5f)
                z <= 18.5f -> lerp(1.18f, 1.36f, (z - 16.5f) / 2f)
                z <= 20.5f -> lerp(1.36f, 1.48f, (z - 18.5f) / 2f)
                else -> 1.48f
            }
        }

        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

        /** Renders a crisp 3/4 3D showroom preview bitmap for the vehicle customization sheet. */
        fun renderPreviewBitmap(
            modelId: String,
            hexColor: String,
            autoHex: String,
            showCone: Boolean,
            sizePx: Int = 220
        ): Bitmap {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val renderer = Car3DRenderer()
            val body = runCatching {
                Color.parseColor(if (hexColor == "auto") autoHex else hexColor)
            }.getOrDefault(0xFF2563EB.toInt())
            // Iconic 3/4 raised showroom camera angle
            val yaw = if (modelId == "arrow" || modelId == "puck") 0f else -32f
            val pitch = if (modelId == "arrow" || modelId == "puck") 46f else 48f
            val unit = sizePx * (if (showCone) 0.25f else 0.30f)
            val cyOffset = if (showCone) sizePx * 0.59f else sizePx * 0.55f
            renderer.draw(
                canvas = canvas,
                screenX = sizePx * 0.50f,
                screenY = cyOffset,
                modelId = modelId,
                bodyColor = body,
                relYawDeg = yaw,
                pitchDeg = pitch,
                unitScalePx = unit,
                showCone = showCone
            )
            return bmp
        }
    }

    /**
     * Draw the 3D vehicle or navigation pointer directly onto [canvas] at ([screenX], [screenY]).
     *
     * @param relYawDeg Vehicle heading minus camera bearing in degrees (0° = heading straight UP on screen).
     * @param pitchDeg Map camera tilt in degrees (0° = 2D flat top-down, 60° = MapLibre 3D navigation tilt).
     * @param unitScalePx Pixels per 1.0 car coordinate unit (already incorporates density, zoom, tilt, and user size).
     */
    fun draw(
        canvas: Canvas,
        screenX: Float,
        screenY: Float,
        modelId: String,
        bodyColor: Int,
        relYawDeg: Float,
        pitchDeg: Float,
        unitScalePx: Float,
        showCone: Boolean
    ) {
        if (unitScalePx <= 2f) return
        originX = screenX
        originY = screenY
        unitPx = unitScalePx

        val yawRad = (relYawDeg * PI / 180.0).toFloat()
        val clampedPitch = pitchDeg.coerceIn(0f, 66f)
        val pitchRad = (clampedPitch * PI / 180.0).toFloat()
        cosYaw = cos(yawRad)
        sinYaw = sin(yawRad)
        cosPitch = cos(pitchRad)
        sinPitch = sin(pitchRad)

        val model = MapBitmaps.carModelById(modelId)

        // 1. Ground-plane 3D directional radar beam (projected flat onto the tilted road plane z = 0.01)
        if (showCone) {
            val noseY = when (model.kind) {
                "arrow" -> 0.58f
                "puck" -> 0.50f
                "pickup" -> 1.12f
                "small" -> 0.84f
                else -> 1.02f
            }
            drawGroundCone3D(canvas, noseY, bodyColor, if (model.kind == "arrow" || model.kind == "puck") 76f else 82f)
        }

        // 2. Grounded 3D cast shadow on road surface z = 0.00
        drawGroundShadow3D(canvas, model.kind, clampedPitch)

        // 3. Build 3D solid geometry into face list
        faces.clear()
        when (model.kind) {
            "arrow" -> buildNavArrow3D(bodyColor, clampedPitch)
            "puck" -> buildNavPuck3D(bodyColor, clampedPitch)
            else -> buildVehicle3D(model.kind, bodyColor)
        }

        // 4. Painter's algorithm sort (farther cz first, closer cz last)
        faces.sortBy { it.depth }

        // 5. Rasterize sorted 3D polygons cleanly
        for (i in 0 until faces.size) {
            val f = faces[i]
            path.reset()
            path.moveTo(f.sx[0], f.sy[0])
            for (j in 1 until f.count) {
                path.lineTo(f.sx[j], f.sy[j])
            }
            path.close()
            fillPaint.shader = null
            fillPaint.color = f.fillColor
            canvas.drawPath(path, fillPaint)
            if (f.strokeWidth > 0f && Color.alpha(f.strokeColor) > 0) {
                strokePaint.color = f.strokeColor
                strokePaint.strokeWidth = f.strokeWidth
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    // ---- 3D Projection Math ----

    private fun toCamera(x: Float, y: Float, z: Float): V3 {
        val rx = x * cosYaw + y * sinYaw
        val ry = -x * sinYaw + y * cosYaw
        val cy = ry * cosPitch + z * sinPitch
        val cz = -ry * sinPitch + z * cosPitch
        return V3(rx, cy, cz)
    }

    private fun projectX(cam: V3): Float {
        val persp = fovDist / (fovDist - cam.z).coerceAtLeast(1.8f)
        return originX + cam.x * persp * unitPx
    }

    private fun projectY(cam: V3): Float {
        val persp = fovDist / (fovDist - cam.z).coerceAtLeast(1.8f)
        return originY - cam.y * persp * unitPx
    }

    private fun groundPt(x: Float, y: Float, z: Float = 0.01f): Pair<Float, Float> {
        val c = toCamera(x, y, z)
        return projectX(c) to projectY(c)
    }

    // ---- Ground-Plane 3D Heading Beam & Ground Shadow ----

    private fun drawGroundCone3D(canvas: Canvas, frontY: Float, body: Int, spreadDeg: Float) {
        val beamLen = 2.55f
        val beamTint = shiftLightness(body, 0.14f)
        val blended = ColorUtils.blendARGB(beamTint, 0xFF38BDF8.toInt(), 0.42f)

        val (apexX, apexY) = groundPt(0f, frontY, 0.015f)
        val (tipX, tipY) = groundPt(0f, frontY + beamLen, 0.015f)
        val screenLen = sqrt((tipX - apexX) * (tipX - apexX) + (tipY - apexY) * (tipY - apexY)).coerceAtLeast(12f)

        // Outer wide luminous sector on 3D road plane
        val steps = 16
        val halfRad = (spreadDeg * 0.5f * PI / 180.0).toFloat()
        path.reset()
        path.moveTo(apexX, apexY)
        for (i in 0..steps) {
            val a = -halfRad + (2f * halfRad * i / steps)
            val gx = sin(a) * beamLen
            val gy = frontY + cos(a) * beamLen
            val (px, py) = groundPt(gx, gy, 0.015f)
            path.lineTo(px, py)
        }
        path.close()
        fillPaint.shader = RadialGradient(
            apexX, apexY, screenLen * 1.12f,
            intArrayOf(
                withAlpha(blended, 0.72f),
                withAlpha(blended, 0.40f),
                withAlpha(beamTint, 0.14f),
                withAlpha(beamTint, 0f)
            ),
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)

        // Focused intense inner white-cyan directional core
        val innerLen = beamLen * 0.86f
        val innerHalf = halfRad * 0.52f
        path.reset()
        path.moveTo(apexX, apexY)
        for (i in 0..10) {
            val a = -innerHalf + (2f * innerHalf * i / 10)
            val (px, py) = groundPt(sin(a) * innerLen, frontY + cos(a) * innerLen, 0.02f)
            path.lineTo(px, py)
        }
        path.close()
        fillPaint.shader = RadialGradient(
            apexX, apexY, screenLen * 0.92f,
            intArrayOf(
                0xC8FFFFFF.toInt(),
                withAlpha(blended, 0.52f),
                withAlpha(blended, 0.10f),
                0x00FFFFFF
            ),
            floatArrayOf(0f, 0.28f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)

        // Crisp luminous side edge rays
        val rayLen = beamLen * 0.88f
        for (side in listOf(-1f, 1f)) {
            val (ex, ey) = groundPt(side * sin(halfRad) * rayLen, frontY + cos(halfRad) * rayLen, 0.02f)
            strokePaint.strokeWidth = (unitPx * 0.036f).coerceIn(1.6f, 3.6f)
            strokePaint.shader = LinearGradient(
                apexX, apexY, ex, ey,
                intArrayOf(0xB5FFFFFF.toInt(), withAlpha(blended, 0.45f), 0x00FFFFFF),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawLine(apexX, apexY, ex, ey, strokePaint)
        }
        strokePaint.shader = null
        fillPaint.shader = null
    }

    private fun drawGroundShadow3D(canvas: Canvas, kind: String, pitchDeg: Float) {
        val hoverShift = if (kind == "arrow" || kind == "puck") 0.10f + (pitchDeg / 60f) * 0.14f else 0.05f
        val sxOff = 0.08f
        val syOff = -hoverShift
        val (rx, ry) = when (kind) {
            "arrow" -> 0.86f to 0.98f
            "puck" -> 0.88f to 0.88f
            "pickup" -> 0.68f to 1.24f
            "x4" -> 0.72f to 1.14f
            "suv" -> 0.68f to 1.12f
            "sport" -> 0.68f to 1.10f
            "small" -> 0.60f to 0.94f
            else -> 0.64f to 1.12f
        }

        // Soft outer ambient shadow on z = 0
        drawProjectedOval(canvas, sxOff, syOff, rx * 1.14f, ry * 1.10f, 0x36020617)
        // Tight contact shadow directly beneath wheels / pointer
        drawProjectedOval(canvas, sxOff * 0.4f, syOff * 0.45f, rx * 0.92f, ry * 0.90f, 0x5E020617)
    }

    private fun drawProjectedOval(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        val segs = 20
        path.reset()
        for (i in 0 until segs) {
            val a = (2.0 * PI * i / segs).toFloat()
            val (px, py) = groundPt(cx + cos(a) * rx, cy + sin(a) * ry, 0.0f)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fillPaint.shader = null
        fillPaint.color = color
        canvas.drawPath(path, fillPaint)
    }

    // ---- Core 3D Polygon & Studio Lighting Pipeline ----

    private fun addPoly(
        verts: Array<V3>,
        baseColor: Int,
        mat: MatType,
        layerBias: Float = 0f,
        strokeColor: Int = 0,
        strokeScale: Float = 0f,
        doubleSided: Boolean = false
    ) {
        val n = verts.size
        if (n < 3) return

        // Transform all vertices to camera space
        val cam = Array(n) { toCamera(verts[it].x, verts[it].y, verts[it].z) }

        // Compute outward face normal in camera space
        val e1x = cam[1].x - cam[0].x
        val e1y = cam[1].y - cam[0].y
        val e1z = cam[1].z - cam[0].z
        val e2x = cam[2].x - cam[0].x
        val e2y = cam[2].y - cam[0].y
        val e2z = cam[2].z - cam[0].z

        var nx = e1y * e2z - e1z * e2y
        var ny = e1z * e2x - e1x * e2z
        var nz = e1x * e2y - e1y * e2x
        val nLen = sqrt(nx * nx + ny * ny + nz * nz)
        if (nLen < 1e-5f) return
        nx /= nLen; ny /= nLen; nz /= nLen

        // Face centroid in camera space
        var fx = 0f; var fy = 0f; var fz = 0f
        for (c in cam) { fx += c.x; fy += c.y; fz += c.z }
        fx /= n; fy /= n; fz /= n

        // View vector from face toward perspective camera (0, 0, fovDist)
        val vx = -fx
        val vy = -fy
        val vz = fovDist - fz
        val vLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-4f)
        val vnx = vx / vLen; val vny = vy / vLen; val vnz = vz / vLen

        val facing = nx * vnx + ny * vny + nz * vnz
        if (!doubleSided && facing <= -0.01f) return
        if (doubleSided && facing < 0f) {
            nx = -nx; ny = -ny; nz = -nz
        }

        // Studio automotive Blinn-Phong + hemisphere lighting
        val shaded = shadeColor(baseColor, mat, nx, ny, nz, vnx, vny, vnz)

        val sx = FloatArray(n)
        val sy = FloatArray(n)
        for (i in 0 until n) {
            sx[i] = projectX(cam[i])
            sy[i] = projectY(cam[i])
        }

        val sw = if (strokeScale > 0f) (unitPx * strokeScale).coerceIn(0.6f, 4.2f) else 0f
        faces.add(Face3D(sx, sy, n, fz + layerBias, shaded, strokeColor, sw))
    }

    private fun shadeColor(
        baseColor: Int,
        mat: MatType,
        nx: Float, ny: Float, nz: Float,
        vx: Float, vy: Float, vz: Float
    ): Int {
        if (mat == MatType.EMISSIVE) return baseColor

        val ndotl = max(0f, nx * lightX + ny * lightY + nz * lightZ)
        // Halfway vector for Blinn-Phong specular gloss
        var hx = lightX + vx
        var hy = lightY + vy
        var hz = lightZ + vz
        val hLen = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-4f)
        hx /= hLen; hy /= hLen; hz /= hLen
        val ndoth = max(0f, nx * hx + ny * hy + nz * hz)

        // Hemisphere vertical fill (sky from +Y/+Z, road bounce from -Y)
        val skyFactor = ((ny * 0.45f + nz * 0.55f) + 1f) * 0.5f

        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(baseColor, hsl)

        return when (mat) {
            MatType.PAINT -> {
                val shadeDelta = (ndotl - 0.50f) * 0.36f + (skyFactor - 0.5f) * 0.14f
                val spec = ndoth.pow(18f) * 0.34f
                hsl[2] = (hsl[2] + shadeDelta + spec).coerceIn(0.06f, 0.96f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.GLASS -> {
                // Deep dark smoked automotive glass with sharp crisp sky glare
                val skyGlare = ndoth.pow(12f) * 0.42f + ndotl * 0.14f
                val darkBlue = 0xFF0B192E.toInt()
                val skyTint = 0xFF7DD3FC.toInt()
                ColorUtils.blendARGB(darkBlue, skyTint, skyGlare.coerceIn(0.05f, 0.72f))
            }
            MatType.TRIM_DARK -> {
                val shadeDelta = (ndotl - 0.55f) * 0.22f
                hsl[2] = (hsl[2] + shadeDelta).coerceIn(0.04f, 0.42f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.CHROME -> {
                val shadeDelta = (ndotl - 0.45f) * 0.30f + ndoth.pow(14f) * 0.35f
                hsl[2] = (hsl[2] + shadeDelta).coerceIn(0.28f, 0.98f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.PORCELAIN -> {
                val shadeDelta = (ndotl - 0.52f) * 0.22f + ndoth.pow(16f) * 0.16f
                hsl[2] = (hsl[2] + shadeDelta).coerceIn(0.55f, 0.99f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.EMISSIVE -> baseColor
        }
    }

    // ---- 1. Sculpted Floating 3D Navigation Arrow ("سهم 3D") ----

    private fun buildNavArrow3D(body: Int, pitchDeg: Float) {
        // Floats slightly above road plane so its 3D bevels & shadow pop dramatically in 3D view
        val lift = 0.12f + (pitchDeg / 60f) * 0.08f
        val zBot = lift
        val zEdge = lift + 0.22f
        val zSpine = lift + 0.44f

        val tipY = 0.98f
        val wingX = 0.80f
        val wingY = -0.78f
        val notchY = -0.34f

        val rimStroke = 0xF5FFFFFF.toInt()
        val bevelColor = shiftLightness(body, -0.22f)
        val topLeftColor = shiftLightness(body, 0.14f)
        val topRightColor = shiftLightness(body, -0.05f)

        // Outer white protective floating base plate (thin 3D porcelain collar underneath)
        val oTip = V3(0f, tipY + 0.10f, zBot)
        val oR = V3(wingX + 0.10f, wingY - 0.07f, zBot)
        val oN = V3(0f, notchY - 0.08f, zBot)
        val oL = V3(-wingX - 0.10f, wingY - 0.07f, zBot)

        val oTipTop = V3(0f, tipY + 0.08f, zBot + 0.07f)
        val oRTop = V3(wingX + 0.08f, wingY - 0.05f, zBot + 0.07f)
        val oNTop = V3(0f, notchY - 0.06f, zBot + 0.07f)
        val oLTop = V3(-wingX - 0.08f, wingY - 0.05f, zBot + 0.07f)

        // White porcelain outer collar walls (gives super clean separation on satellite & bright sand!)
        addPoly(arrayOf(oTip, oTipTop, oRTop, oR), 0xFFE2E8F0.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oL, oLTop, oTipTop, oTip), 0xFFF1F5F9.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oR, oRTop, oNTop, oN), 0xFFCBD5E1.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oN, oNTop, oLTop, oL), 0xFFCBD5E1.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        // Porcelain top ledge
        addPoly(arrayOf(oTipTop, oLTop, oNTop), 0xFFFFFFFF.toInt(), MatType.PORCELAIN, layerBias = -0.02f)
        addPoly(arrayOf(oTipTop, oNTop, oRTop), 0xFFF8FAFC.toInt(), MatType.PORCELAIN, layerBias = -0.02f)

        // Inner colored 3D crystal arrow body (thick vertical extruded side walls + raised central 3D ridge)
        val bTip = V3(0f, tipY, zBot + 0.07f)
        val bR = V3(wingX, wingY, zBot + 0.07f)
        val bN = V3(0f, notchY, zBot + 0.07f)
        val bL = V3(-wingX, wingY, zBot + 0.07f)

        val tTip = V3(0f, tipY - 0.05f, zEdge + 0.06f)
        val tR = V3(wingX - 0.04f, wingY + 0.03f, zEdge)
        val tN = V3(0f, notchY + 0.04f, zSpine - 0.06f)
        val tL = V3(-wingX + 0.04f, wingY + 0.03f, zEdge)
        val tApexRidge = V3(0f, 0.14f, zSpine)

        // Vertical 3D beveled side walls (CCW from outside!)
        addPoly(arrayOf(bTip, tTip, tR, bR), bevelColor, MatType.PAINT, layerBias = 0.05f)
        addPoly(arrayOf(bL, tL, tTip, bTip), shiftLightness(body, -0.10f), MatType.PAINT, layerBias = 0.05f)
        addPoly(arrayOf(bR, tR, tN, bN), shiftLightness(body, -0.26f), MatType.PAINT, layerBias = 0.08f)
        addPoly(arrayOf(bN, tN, tL, bL), shiftLightness(body, -0.20f), MatType.PAINT, layerBias = 0.08f)

        // Raised 3D faceted top crystal roof (4 sculpted triangular facets rising to the central spine!)
        addPoly(arrayOf(tTip, tL, tApexRidge), topLeftColor, MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.55f), strokeScale = 0.025f)
        addPoly(arrayOf(tApexRidge, tL, tN), shiftLightness(body, 0.08f), MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.45f), strokeScale = 0.022f)
        addPoly(arrayOf(tTip, tApexRidge, tR), topRightColor, MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.55f), strokeScale = 0.025f)
        addPoly(arrayOf(tApexRidge, tN, tR), shiftLightness(body, -0.12f), MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.45f), strokeScale = 0.022f)
    }

    // ---- 2. Raised 3D Circular Navigation Puck ("مؤشر دائري") ----

    private fun buildNavPuck3D(body: Int, pitchDeg: Float) {
        val lift = 0.08f + (pitchDeg / 60f) * 0.06f
        val zBot = lift
        val zTop = lift + 0.24f
        val r = 0.84f
        val segs = 24

        // 3D cylindrical side wall segments (true metallic 3D puck edge when tilted!)
        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val x0 = cos(a0) * r; val y0 = sin(a0) * r
            val x1 = cos(a1) * r; val y1 = sin(a1) * r
            // Outward CCW: (x0,y0,zBot) -> (x1,y1,zBot) -> (x1,y1,zTop) -> (x0,y0,zTop)
            addPoly(
                arrayOf(V3(x0, y0, zBot), V3(x1, y1, zBot), V3(x1, y1, zTop), V3(x0, y0, zTop)),
                0xFFCBD5E1.toInt(),
                MatType.CHROME,
                layerBias = 0.0f
            )
        }

        // Porcelain-white top disc
        val topRing = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            V3(cos(a) * r, sin(a) * r, zTop)
        }
        addPoly(topRing, 0xFFF8FAFC.toInt(), MatType.PORCELAIN, layerBias = 0.06f, strokeColor = withAlpha(body, 0.55f), strokeScale = 0.032f)

        // Subtle inner colored bezel ring
        val innerR = r * 0.84f
        val innerRing = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            V3(cos(a) * innerR, sin(a) * innerR, zTop + 0.015f)
        }
        addPoly(innerRing, 0xFFFFFFFF.toInt(), MatType.PORCELAIN, layerBias = 0.08f, strokeColor = withAlpha(body, 0.28f), strokeScale = 0.024f)

        // Raised 3D faceted chevron mounted cleanly atop the puck
        val zChevBot = zTop + 0.02f
        val zChevEdge = zTop + 0.14f
        val zChevRidge = zTop + 0.24f

        val bTip = V3(0f, 0.54f, zChevBot)
        val bR = V3(0.46f, -0.44f, zChevBot)
        val bN = V3(0f, -0.18f, zChevBot)
        val bL = V3(-0.46f, -0.44f, zChevBot)

        val tTip = V3(0f, 0.50f, zChevEdge + 0.04f)
        val tR = V3(0.43f, -0.41f, zChevEdge)
        val tN = V3(0f, -0.16f, zChevRidge - 0.04f)
        val tL = V3(-0.43f, -0.41f, zChevEdge)
        val tMid = V3(0f, 0.06f, zChevRidge)

        addPoly(arrayOf(bTip, tTip, tR, bR), shiftLightness(body, -0.22f), MatType.PAINT, layerBias = 0.14f)
        addPoly(arrayOf(bL, tL, tTip, bTip), shiftLightness(body, -0.12f), MatType.PAINT, layerBias = 0.14f)
        addPoly(arrayOf(bR, tR, tN, bN), shiftLightness(body, -0.28f), MatType.PAINT, layerBias = 0.16f)
        addPoly(arrayOf(bN, tN, tL, bL), shiftLightness(body, -0.20f), MatType.PAINT, layerBias = 0.16f)

        addPoly(arrayOf(tTip, tL, tMid), shiftLightness(body, 0.16f), MatType.PAINT, layerBias = 0.20f)
        addPoly(arrayOf(tMid, tL, tN), shiftLightness(body, 0.06f), MatType.PAINT, layerBias = 0.20f)
        addPoly(arrayOf(tTip, tMid, tR), shiftLightness(body, -0.04f), MatType.PAINT, layerBias = 0.20f)
        addPoly(arrayOf(tMid, tN, tR), shiftLightness(body, -0.14f), MatType.PAINT, layerBias = 0.20f)
    }

    // ---- 3. Sculpted Multi-Part 3D Automotive Models ----

    private data class VehicleSpec(
        val halfW: Float,
        val halfL: Float,
        val groundZ: Float,
        val beltZ: Float,
        val hoodZ: Float,
        val roofZ: Float,
        val noseTaper: Float,
        val tailTaper: Float,
        val cabFrontY: Float,     // base of windshield
        val roofFrontY: Float,    // top of windshield
        val roofRearY: Float,     // top of rear glass
        val cabRearY: Float,      // base of rear glass
        val cabTopWFrac: Float,   // roof width / body width
        val wheelR: Float,
        val wheelW: Float,
        val frontWheelY: Float,
        val rearWheelY: Float
    )

    private fun specFor(kind: String): VehicleSpec = when (kind) {
        // Luxury SUV (Land Cruiser / Patrol / Range Rover stance — commanding height & clean lines)
        "suv" -> VehicleSpec(
            halfW = 0.50f, halfL = 1.04f,
            groundZ = 0.14f, beltZ = 0.48f, hoodZ = 0.45f, roofZ = 0.88f,
            noseTaper = 0.88f, tailTaper = 0.94f,
            cabFrontY = 0.40f, roofFrontY = 0.14f, roofRearY = -0.84f, cabRearY = -0.96f,
            cabTopWFrac = 0.78f,
            wheelR = 0.22f, wheelW = 0.14f, frontWheelY = 0.62f, rearWheelY = -0.64f
        )
        // Rugged Overland 4x4 (Defender / G-Class / FJ stance — tall, muscular, chunky tires)
        "x4" -> VehicleSpec(
            halfW = 0.52f, halfL = 1.04f,
            groundZ = 0.18f, beltZ = 0.52f, hoodZ = 0.50f, roofZ = 0.94f,
            noseTaper = 0.92f, tailTaper = 0.96f,
            cabFrontY = 0.42f, roofFrontY = 0.24f, roofRearY = -0.88f, cabRearY = -0.98f,
            cabTopWFrac = 0.82f,
            wheelR = 0.26f, wheelW = 0.17f, frontWheelY = 0.62f, rearWheelY = -0.62f
        )
        // Crew-Cab Pickup / Shas (Hilux / Land Cruiser Pickup / F-150)
        "pickup" -> VehicleSpec(
            halfW = 0.50f, halfL = 1.14f,
            groundZ = 0.17f, beltZ = 0.50f, hoodZ = 0.47f, roofZ = 0.90f,
            noseTaper = 0.88f, tailTaper = 0.95f,
            cabFrontY = 0.46f, roofFrontY = 0.22f, roofRearY = -0.22f, cabRearY = -0.28f,
            cabTopWFrac = 0.80f,
            wheelR = 0.24f, wheelW = 0.16f, frontWheelY = 0.72f, rearWheelY = -0.68f
        )
        // Executive Sedan (Camry / Lexus ES / Mercedes E-Class — sleek & long)
        "sedan" -> VehicleSpec(
            halfW = 0.48f, halfL = 1.06f,
            groundZ = 0.10f, beltZ = 0.40f, hoodZ = 0.36f, roofZ = 0.72f,
            noseTaper = 0.82f, tailTaper = 0.86f,
            cabFrontY = 0.36f, roofFrontY = 0.04f, roofRearY = -0.44f, cabRearY = -0.78f,
            cabTopWFrac = 0.74f,
            wheelR = 0.19f, wheelW = 0.13f, frontWheelY = 0.64f, rearWheelY = -0.64f
        )
        // Wide Low-Slung Sports Coupe (Porsche / Ferrari / Mustang GT vibe)
        "sport" -> VehicleSpec(
            halfW = 0.52f, halfL = 1.04f,
            groundZ = 0.08f, beltZ = 0.36f, hoodZ = 0.30f, roofZ = 0.64f,
            noseTaper = 0.78f, tailTaper = 0.90f,
            cabFrontY = 0.22f, roofFrontY = -0.10f, roofRearY = -0.52f, cabRearY = -0.84f,
            cabTopWFrac = 0.68f,
            wheelR = 0.19f, wheelW = 0.15f, frontWheelY = 0.62f, rearWheelY = -0.62f
        )
        // Compact Agile Urban Hatchback
        else -> VehicleSpec(
            halfW = 0.45f, halfL = 0.86f,
            groundZ = 0.10f, beltZ = 0.41f, hoodZ = 0.37f, roofZ = 0.76f,
            noseTaper = 0.82f, tailTaper = 0.88f,
            cabFrontY = 0.30f, roofFrontY = 0.04f, roofRearY = -0.66f, cabRearY = -0.80f,
            cabTopWFrac = 0.76f,
            wheelR = 0.18f, wheelW = 0.12f, frontWheelY = 0.50f, rearWheelY = -0.52f
        )
    }

    private fun buildVehicle3D(kind: String, body: Int) {
        val sp = specFor(kind)
        val w = sp.halfW
        val l = sp.halfL
        val darkTrim = 0xFF1E293B.toInt()
        val rubber = 0xFF0F172A.toInt()
        val bodyStroke = withAlpha(shiftLightness(body, -0.38f), 0.32f)

        // 1. Four True 3D Cylindrical Wheels + Metallic Alloy Rims
        for (wy in listOf(sp.frontWheelY, sp.rearWheelY)) {
            addWheel3D(cx = w * 0.94f, cy = wy, r = sp.wheelR, width = sp.wheelW, isRight = true)
            addWheel3D(cx = -w * 0.94f, cy = wy, r = sp.wheelR, width = sp.wheelW, isRight = false)
        }

        // 2. Dark 3D Lower Rocker / Bumper Skirt (z = groundZ .. groundZ + 0.11)
        val skirtTop = sp.groundZ + 0.11f
        addFrustum(
            wBotF = w * sp.noseTaper * 0.97f, wBotR = w * sp.tailTaper * 0.98f,
            yBotF = l * 0.98f, yBotR = -l * 0.98f, zBot = sp.groundZ,
            wTopF = w * sp.noseTaper, wTopR = w * sp.tailTaper,
            yTopF = l, yTopR = -l, zTop = skirtTop,
            topCol = darkTrim, sideCol = darkTrim, frontCol = darkTrim, backCol = darkTrim,
            matTop = MatType.TRIM_DARK, matSides = MatType.TRIM_DARK,
            includeTop = false, layerBias = 0.02f
        )

        // 3. Sculpted 3D Main Lower Body Shell (2-section automotive profile: Nose/Hood + Main Mid-Rear Body)
        val noseSplitY = sp.cabFrontY + 0.06f
        val midW = w
        val noseW = w * sp.noseTaper
        val tailW = w * sp.tailTaper
        val shoulderTopW = w * 0.94f

        // 3a. Front Hood Section (sloping gently forward from cowl beltZ down to hoodZ at front bumper)
        val nBF_L = V3(-noseW, l, skirtTop)
        val nBF_R = V3(noseW, l, skirtTop)
        val nBM_L = V3(-midW, noseSplitY, skirtTop)
        val nBM_R = V3(midW, noseSplitY, skirtTop)

        val nTF_L = V3(-noseW * 0.92f, l * 0.97f, sp.hoodZ)
        val nTF_R = V3(noseW * 0.92f, l * 0.97f, sp.hoodZ)
        val nTM_L = V3(-shoulderTopW, noseSplitY, sp.beltZ)
        val nTM_R = V3(shoulderTopW, noseSplitY, sp.beltZ)

        // Front bumper face
        addPoly(arrayOf(nBF_R, nBF_L, nTF_L, nTF_R), shiftLightness(body, -0.06f), MatType.PAINT, layerBias = 0.06f, strokeColor = bodyStroke, strokeScale = 0.015f)
        // Front right & left fenders
        addPoly(arrayOf(nBM_R, nBF_R, nTF_R, nTM_R), body, MatType.PAINT, layerBias = 0.06f, strokeColor = bodyStroke, strokeScale = 0.014f)
        addPoly(arrayOf(nBF_L, nBM_L, nTM_L, nTF_L), body, MatType.PAINT, layerBias = 0.06f, strokeColor = bodyStroke, strokeScale = 0.014f)

        // Sculpted 3D Hood with slight central power-dome crown (2 smooth angled hood panels!)
        val crownLift = if (kind == "sport" || kind == "x4") 0.055f else 0.035f
        val hCF = V3(0f, l * 0.96f, sp.hoodZ + crownLift * 0.7f)
        val hCM = V3(0f, noseSplitY, sp.beltZ + crownLift)
        addPoly(arrayOf(nTM_L, hCM, hCF, nTF_L), shiftLightness(body, 0.06f), MatType.PAINT, layerBias = 0.08f)
        addPoly(arrayOf(hCM, nTM_R, nTF_R, hCF), shiftLightness(body, 0.02f), MatType.PAINT, layerBias = 0.08f)

        // 3b. Main Mid-to-Rear Body Section (from noseSplitY to rear bumper -l)
        val rBR_L = V3(-tailW, -l, skirtTop)
        val rBR_R = V3(tailW, -l, skirtTop)
        val rTR_L = V3(-tailW * 0.94f, -l * 0.98f, sp.beltZ - 0.01f)
        val rTR_R = V3(tailW * 0.94f, -l * 0.98f, sp.beltZ - 0.01f)

        // Right & Left sculpted doors/rear quarters
        addPoly(arrayOf(rBR_R, nBM_R, nTM_R, rTR_R), body, MatType.PAINT, layerBias = 0.06f, strokeColor = bodyStroke, strokeScale = 0.014f)
        addPoly(arrayOf(nBM_L, rBR_L, rTR_L, nTM_L), body, MatType.PAINT, layerBias = 0.06f, strokeColor = bodyStroke, strokeScale = 0.014f)
        // Rear bumper / tailgate lower panel (super prominent in 3D driving view!)
        addPoly(arrayOf(rBR_L, rBR_R, rTR_R, rTR_L), shiftLightness(body, -0.08f), MatType.PAINT, layerBias = 0.07f, strokeColor = bodyStroke, strokeScale = 0.016f)

        // Top deck / trunk / pickup bed behind cabin
        if (kind == "pickup") {
            buildPickupCargoBed3D(sp, body, shoulderTopW, tailW * 0.94f, l * 0.98f)
        } else {
            // Flat/slightly sloped rear deck / trunk lid
            addPoly(
                arrayOf(rTR_L, rTR_R, nTM_R, nTM_L),
                shiftLightness(body, 0.04f),
                MatType.PAINT,
                layerBias = 0.07f
            )
        }

        // 4. Sculpted 3D Greenhouse Cabin (Tinted Glass Windshield, Side Windows, Rear Glass + Elevated Glossy Roof)
        val cabBotW = shoulderTopW * 0.96f
        val cabTopW = shoulderTopW * sp.cabTopWFrac
        val cabBotZ = sp.beltZ - 0.005f
        val cabTopZ = sp.roofZ

        val cBF_L = V3(-cabBotW * 0.94f, sp.cabFrontY, cabBotZ)
        val cBF_R = V3(cabBotW * 0.94f, sp.cabFrontY, cabBotZ)
        val cBR_L = V3(-cabBotW * 0.95f, sp.cabRearY, cabBotZ)
        val cBR_R = V3(cabBotW * 0.95f, sp.cabRearY, cabBotZ)

        val cTF_L = V3(-cabTopW, sp.roofFrontY, cabTopZ)
        val cTF_R = V3(cabTopW, sp.roofFrontY, cabTopZ)
        val cTR_L = V3(-cabTopW, sp.roofRearY, cabTopZ)
        val cTR_R = V3(cabTopW, sp.roofRearY, cabTopZ)

        // Body-colored outer pillar shell frame (drawn first, then glass panels inset slightly outward for clean A/B/C pillars!)
        addPoly(arrayOf(cBF_R, cBF_L, cTF_L, cTF_R), shiftLightness(body, -0.05f), MatType.PAINT, layerBias = 0.14f)
        addPoly(arrayOf(cBR_L, cBR_R, cTR_R, cTR_L), shiftLightness(body, -0.08f), MatType.PAINT, layerBias = 0.14f)
        addPoly(arrayOf(cBR_R, cBF_R, cTF_R, cTR_R), shiftLightness(body, -0.02f), MatType.PAINT, layerBias = 0.14f)
        addPoly(arrayOf(cBF_L, cBR_L, cTR_L, cTF_L), shiftLightness(body, -0.02f), MatType.PAINT, layerBias = 0.14f)

        // Inset Smoked 3D Glass Windows (front windshield, rear glass, left/right side glass)
        addInsetGlassQuad(cBF_R, cBF_L, cTF_L, cTF_R, insetU = 0.09f, insetV = 0.07f, popOut = 0.012f, layerBias = 0.18f)
        addInsetGlassQuad(cBR_L, cBR_R, cTR_R, cTR_L, insetU = 0.10f, insetV = 0.10f, popOut = 0.012f, layerBias = 0.18f)
        addInsetGlassQuad(cBR_R, cBF_R, cTF_R, cTR_R, insetU = 0.08f, insetV = 0.10f, popOut = 0.012f, layerBias = 0.18f)
        addInsetGlassQuad(cBF_L, cBR_L, cTR_L, cTF_L, insetU = 0.08f, insetV = 0.10f, popOut = 0.012f, layerBias = 0.18f)

        // Elevated Glossy 3D Roof Panel (with subtle double-panel crown so roof catches sunlight cleanly!)
        val roofCrown = 0.028f
        val rMidF = V3(0f, sp.roofFrontY, cabTopZ + roofCrown)
        val rMidR = V3(0f, sp.roofRearY, cabTopZ + roofCrown)
        addPoly(arrayOf(cTR_L, rMidR, rMidF, cTF_L), shiftLightness(body, 0.12f), MatType.PAINT, layerBias = 0.20f, strokeColor = 0x44FFFFFF, strokeScale = 0.012f)
        addPoly(arrayOf(rMidR, cTR_R, cTF_R, rMidF), shiftLightness(body, 0.06f), MatType.PAINT, layerBias = 0.20f, strokeColor = 0x33FFFFFF, strokeScale = 0.012f)

        // Panoramic Dark Glass Sunroof (SUV & Sedan)
        if (kind == "suv" || kind == "sedan") {
            val srW = cabTopW * 0.66f
            val srF = lerp(sp.roofFrontY, sp.roofRearY, 0.14f)
            val srR = lerp(sp.roofFrontY, sp.roofRearY, 0.66f)
            val srZ = cabTopZ + roofCrown + 0.01f
            addPoly(
                arrayOf(V3(-srW, srR, srZ), V3(srW, srR, srZ), V3(srW, srF, srZ), V3(-srW, srF, srZ)),
                0xFF0B192E.toInt(),
                MatType.GLASS,
                layerBias = 0.24f
            )
        }

        // 5. 3D Side Wing Mirrors protruding from front doors
        val mirY = sp.cabFrontY - 0.08f
        val mirZ = sp.beltZ + 0.02f
        for (side in listOf(-1f, 1f)) {
            val mx0 = side * (shoulderTopW - 0.01f)
            val mx1 = side * (shoulderTopW + 0.12f)
            addBox(
                min(mx0, mx1), max(mx0, mx1),
                mirY - 0.06f, mirY + 0.05f,
                mirZ, mirZ + 0.09f,
                shiftLightness(body, 0.05f),
                MatType.PAINT,
                layerBias = 0.16f
            )
        }

        // 6. Signature Front Grille + Crystal LED Headlights (visible whenever front faces viewer)
        val frontY = l + 0.012f
        val grilleW = noseW * 0.44f
        val grilleZ0 = skirtTop + 0.03f
        val grilleZ1 = sp.hoodZ - 0.04f
        addPoly(
            arrayOf(V3(grilleW, frontY, grilleZ0), V3(-grilleW, frontY, grilleZ0), V3(-grilleW, frontY, grilleZ1), V3(grilleW, frontY, grilleZ1)),
            0xFF090D16.toInt(),
            MatType.TRIM_DARK,
            layerBias = 0.12f
        )
        // Bright crystal LED headlights on front left & right
        val hlZ0 = sp.hoodZ - 0.11f
        val hlZ1 = sp.hoodZ - 0.025f
        for (side in listOf(-1f, 1f)) {
            val xIn = side * noseW * 0.46f
            val xOut = side * noseW * 0.88f
            val xMin = min(xIn, xOut)
            val xMax = max(xIn, xOut)
            addPoly(
                arrayOf(V3(xMax, frontY + 0.006f, hlZ0), V3(xMin, frontY + 0.006f, hlZ0), V3(xMin, frontY + 0.006f, hlZ1), V3(xMax, frontY + 0.006f, hlZ1)),
                0xFFFEF9C3.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.15f,
                strokeColor = 0xFFFFFFFF.toInt(),
                strokeScale = 0.014f
            )
            // Wrap-around crystal LED eyebrow on hood corner (visible in both 2D top-down & 3D views!)
            val topHlZ = sp.hoodZ + 0.016f
            addPoly(
                arrayOf(V3(xMin * 0.94f, l * 0.86f, topHlZ + 0.015f), V3(xMax * 0.94f, l * 0.86f, topHlZ + 0.015f), V3(xMax * 0.92f, l * 0.97f, topHlZ), V3(xMin * 0.92f, l * 0.97f, topHlZ)),
                0xFFFEF9C3.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.16f
            )
        }

        // 7. Signature Rear Crimson LED Taillights + Rear Diffuser (HERO VIEW in 3D navigation!)
        val rearY = -l - 0.012f
        val tlZ0 = sp.beltZ - 0.13f
        val tlZ1 = sp.beltZ - 0.045f
        if (kind == "suv" || kind == "sedan" || kind == "sport") {
            // Iconic modern full-width 3D crimson LED lightbar!
            val barW = tailW * 0.86f
            addPoly(
                arrayOf(V3(-barW, rearY, tlZ0), V3(barW, rearY, tlZ0), V3(barW, rearY, tlZ1), V3(-barW, rearY, tlZ1)),
                0xFFDC2626.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.16f
            )
            // Bright glowing inner LED filament core
            val coreMid = (tlZ0 + tlZ1) * 0.5f
            val coreH = (tlZ1 - tlZ0) * 0.26f
            addPoly(
                arrayOf(V3(-barW * 0.88f, rearY - 0.005f, coreMid - coreH), V3(barW * 0.88f, rearY - 0.005f, coreMid - coreH), V3(barW * 0.88f, rearY - 0.005f, coreMid + coreH), V3(-barW * 0.88f, rearY - 0.005f, coreMid + coreH)),
                0xFFFCA5A5.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.18f
            )
        } else {
            // Twin bold vertical/rectangular crimson taillights (4x4, Pickup, Compact)
            for (side in listOf(-1f, 1f)) {
                val xIn = side * tailW * 0.52f
                val xOut = side * tailW * 0.90f
                val xMin = min(xIn, xOut)
                val xMax = max(xIn, xOut)
                addPoly(
                    arrayOf(V3(xMin, rearY, tlZ0 - 0.02f), V3(xMax, rearY, tlZ0 - 0.02f), V3(xMax, rearY, tlZ1 + 0.01f), V3(xMin, rearY, tlZ1 + 0.01f)),
                    0xFFEF4444.toInt(),
                    MatType.EMISSIVE,
                    layerBias = 0.16f
                )
            }
        }
        // Subtle white license plate accent on rear tailgate/bumper + top-edge crimson taillight wrap for 2D clarity
        val topTlZ = sp.beltZ + 0.012f
        val topTlW = tailW * 0.82f
        addPoly(
            arrayOf(V3(-topTlW, -l * 0.98f, topTlZ), V3(topTlW, -l * 0.98f, topTlZ), V3(topTlW, -l * 0.90f, topTlZ), V3(-topTlW, -l * 0.90f, topTlZ)),
            0xFFEF4444.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.17f
        )
        val lpW = tailW * 0.28f
        val lpZ0 = skirtTop + 0.05f
        val lpZ1 = skirtTop + 0.14f
        if (kind != "x4") {
            addPoly(
                arrayOf(V3(-lpW, rearY - 0.004f, lpZ0), V3(lpW, rearY - 0.004f, lpZ0), V3(lpW, rearY - 0.004f, lpZ1), V3(-lpW, rearY - 0.004f, lpZ1)),
                0xFFE2E8F0.toInt(),
                MatType.PORCELAIN,
                layerBias = 0.15f
            )
        }

        // 8. Model-Specific Sculpted 3D Hero Accessories
        when (kind) {
            "suv" -> {
                // Raised metallic silver roof rails
                val railZ0 = cabTopZ + 0.01f
                val railZ1 = cabTopZ + 0.065f
                for (side in listOf(-1f, 1f)) {
                    val rx = side * cabTopW * 0.84f
                    addBox(rx - 0.025f, rx + 0.025f, sp.roofRearY + 0.08f, sp.roofFrontY - 0.06f, railZ0, railZ1, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.28f)
                }
            }
            "x4" -> {
                // Heavy steel front bullbar
                addBox(-noseW * 0.82f, noseW * 0.82f, l, l + 0.10f, sp.groundZ + 0.04f, sp.hoodZ - 0.02f, 0xFF1E293B.toInt(), MatType.TRIM_DARK, layerBias = 0.16f)
                // Overland 3D roof rack + crossbars
                val rz0 = cabTopZ + 0.02f
                val rz1 = cabTopZ + 0.09f
                for (side in listOf(-1f, 1f)) {
                    val rx = side * cabTopW * 0.86f
                    addBox(rx - 0.03f, rx + 0.03f, sp.roofRearY + 0.05f, sp.roofFrontY - 0.05f, rz0, rz1, 0xFF1E293B.toInt(), MatType.TRIM_DARK, layerBias = 0.28f)
                }
                for (f in listOf(0.18f, 0.50f, 0.82f)) {
                    val ry = lerp(sp.roofRearY, sp.roofFrontY, f)
                    addBox(-cabTopW * 0.86f, cabTopW * 0.86f, ry - 0.025f, ry + 0.025f, rz0 + 0.01f, rz1, 0xFF334155.toInt(), MatType.TRIM_DARK, layerBias = 0.29f)
                }
                // Chunky 3D rear-mounted spare tire on tailgate!
                addBox(-0.22f, 0.22f, -l - 0.16f, -l + 0.01f, sp.groundZ + 0.14f, sp.beltZ + 0.18f, rubber, MatType.TRIM_DARK, layerBias = 0.24f)
                addPoly(
                    arrayOf(V3(-0.14f, -l - 0.168f, sp.groundZ + 0.22f), V3(0.14f, -l - 0.168f, sp.groundZ + 0.22f), V3(0.14f, -l - 0.168f, sp.beltZ + 0.10f), V3(-0.14f, -l - 0.168f, sp.beltZ + 0.10f)),
                    shiftLightness(body, 0.05f),
                    MatType.PAINT,
                    layerBias = 0.26f
                )
            }
            "sport" -> {
                // Raised 3D Carbon-Black Rear Wing Spoiler (super iconic in 3D chase view!)
                val wingY0 = -l + 0.02f
                val wingY1 = -l + 0.18f
                val wingZ0 = sp.beltZ + 0.12f
                val wingZ1 = sp.beltZ + 0.165f
                // Twin wing struts
                for (side in listOf(-1f, 1f)) {
                    val sx = side * tailW * 0.44f
                    addBox(sx - 0.025f, sx + 0.025f, wingY0 + 0.03f, wingY1 - 0.03f, sp.beltZ - 0.02f, wingZ0, 0xFF0F172A.toInt(), MatType.TRIM_DARK, layerBias = 0.22f)
                }
                // Carbon spoiler blade
                addBox(-tailW * 0.96f, tailW * 0.96f, wingY0, wingY1, wingZ0, wingZ1, 0xFF0F172A.toInt(), MatType.TRIM_DARK, layerBias = 0.28f)
                // Dual metallic exhaust tips at rear diffuser
                for (side in listOf(-1f, 1f)) {
                    val ex = side * tailW * 0.44f
                    addBox(ex - 0.06f, ex + 0.06f, -l - 0.03f, -l + 0.02f, sp.groundZ + 0.01f, sp.groundZ + 0.08f, 0xFFCBD5E1.toInt(), MatType.CHROME, layerBias = 0.14f)
                }
            }
        }
    }

    private fun buildPickupCargoBed3D(sp: VehicleSpec, body: Int, frontW: Float, rearW: Float, rearY: Float) {
        val bedFrontY = sp.cabRearY - 0.02f
        val bedRearY = -rearY
        val wallThick = 0.085f
        val bedFloorZ = sp.beltZ - 0.16f
        val topZ = sp.beltZ

        // Recessed dark cargo bed floor
        val inFW = frontW - wallThick
        val inRW = rearW - wallThick
        addPoly(
            arrayOf(
                V3(-inRW, bedRearY + wallThick, bedFloorZ),
                V3(inRW, bedRearY + wallThick, bedFloorZ),
                V3(inFW, bedFrontY, bedFloorZ),
                V3(-inFW, bedFrontY, bedFloorZ)
            ),
            0xFF111827.toInt(),
            MatType.TRIM_DARK,
            layerBias = 0.08f
        )
        // Inner dark bed side walls (so looking into the pickup bed in 3D shows real depth!)
        addPoly(
            arrayOf(V3(inFW, bedFrontY, bedFloorZ), V3(inRW, bedRearY + wallThick, bedFloorZ), V3(inRW, bedRearY + wallThick, topZ), V3(inFW, bedFrontY, topZ)),
            0xFF1E293B.toInt(), MatType.TRIM_DARK, layerBias = 0.09f
        )
        addPoly(
            arrayOf(V3(-inRW, bedRearY + wallThick, bedFloorZ), V3(-inFW, bedFrontY, bedFloorZ), V3(-inFW, bedFrontY, topZ), V3(-inRW, bedRearY + wallThick, topZ)),
            0xFF1E293B.toInt(), MatType.TRIM_DARK, layerBias = 0.09f
        )
        // Top body-colored bed rails (left, right, and rear tailgate cap)
        addPoly(
            arrayOf(V3(-rearW, bedRearY, topZ), V3(-inRW, bedRearY, topZ), V3(-inFW, bedFrontY, topZ), V3(-frontW, bedFrontY, topZ)),
            shiftLightness(body, 0.06f), MatType.PAINT, layerBias = 0.11f
        )
        addPoly(
            arrayOf(V3(inRW, bedRearY, topZ), V3(rearW, bedRearY, topZ), V3(frontW, bedFrontY, topZ), V3(inFW, bedFrontY, topZ)),
            shiftLightness(body, 0.06f), MatType.PAINT, layerBias = 0.11f
        )
        addPoly(
            arrayOf(V3(-rearW, bedRearY, topZ), V3(rearW, bedRearY, topZ), V3(inRW, bedRearY + wallThick, topZ), V3(-inRW, bedRearY + wallThick, topZ)),
            shiftLightness(body, 0.04f), MatType.PAINT, layerBias = 0.11f
        )

        // Chrome 3D Roll Bar behind cabin
        val rbY = bedFrontY - 0.05f
        val rbTopZ = sp.roofZ - 0.04f
        addBox(-inFW, inFW, rbY - 0.035f, rbY + 0.035f, rbTopZ - 0.055f, rbTopZ, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.25f)
        for (side in listOf(-1f, 1f)) {
            val sx = side * (inFW - 0.03f)
            addBox(sx - 0.03f, sx + 0.03f, rbY - 0.035f, rbY + 0.035f, topZ - 0.02f, rbTopZ - 0.04f, 0xFFCBD5E1.toInt(), MatType.CHROME, layerBias = 0.24f)
        }

        // Spare tire lying flat inside the cargo bed
        addBox(-0.20f, 0.20f, bedRearY + 0.16f, bedRearY + 0.56f, bedFloorZ, bedFloorZ + 0.13f, 0xFF090D16.toInt(), MatType.TRIM_DARK, layerBias = 0.12f)
    }

    // ---- 3D Geometric Building Blocks ----

    private fun addWheel3D(cx: Float, cy: Float, r: Float, width: Float, isRight: Boolean) {
        val segs = 10
        val cz = r // Tire rests cleanly on z = 0 ground plane!
        val xIn = if (isRight) cx - width * 0.5f else cx + width * 0.5f
        val xOut = if (isRight) cx + width * 0.5f else cx - width * 0.5f
        val xMin = min(xIn, xOut)
        val xMax = max(xIn, xOut)

        // Tread drum segments around cylinder
        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val y0 = cy + cos(a0) * r; val z0 = cz + sin(a0) * r
            val y1 = cy + cos(a1) * r; val z1 = cz + sin(a1) * r
            // Outward CCW from tread outside
            addPoly(
                arrayOf(V3(xMin, y0, z0), V3(xMin, y1, z1), V3(xMax, y1, z1), V3(xMax, y0, z0)),
                0xFF0F172A.toInt(),
                MatType.TRIM_DARK,
                layerBias = -0.02f
            )
        }

        // Outer tire rubber disc + shining alloy wheel rim
        val outerFace = Array(segs) { i ->
            val idx = if (isRight) i else (segs - 1 - i)
            val a = (2.0 * PI * idx / segs).toFloat()
            V3(xOut, cy + cos(a) * r, cz + sin(a) * r)
        }
        addPoly(outerFace, 0xFF111827.toInt(), MatType.TRIM_DARK, layerBias = 0.01f)

        val rimR = r * 0.56f
        val rimX = xOut + (if (isRight) 0.008f else -0.008f)
        val rimFace = Array(segs) { i ->
            val idx = if (isRight) i else (segs - 1 - i)
            val a = (2.0 * PI * idx / segs).toFloat()
            V3(rimX, cy + cos(a) * rimR, cz + sin(a) * rimR)
        }
        addPoly(rimFace, 0xFFCBD5E1.toInt(), MatType.CHROME, layerBias = 0.03f, strokeColor = 0xFF475569.toInt(), strokeScale = 0.014f)
    }

    private fun addInsetGlassQuad(
        v0: V3, v1: V3, v2: V3, v3: V3,
        insetU: Float, insetV: Float, popOut: Float, layerBias: Float
    ) {
        // Compute local face outward normal to pop glass slightly proud of pillar frame
        val e1x = v1.x - v0.x; val e1y = v1.y - v0.y; val e1z = v1.z - v0.z
        val e2x = v2.x - v0.x; val e2y = v2.y - v0.y; val e2z = v2.z - v0.z
        var nx = e1y * e2z - e1z * e2y
        var ny = e1z * e2x - e1x * e2z
        var nz = e1x * e2y - e1y * e2x
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        nx = nx / len * popOut; ny = ny / len * popOut; nz = nz / len * popOut

        fun bilerp(u: Float, v: Float): V3 {
            val bx = lerp(v0.x, v1.x, u); val by = lerp(v0.y, v1.y, u); val bz = lerp(v0.z, v1.z, u)
            val tx = lerp(v3.x, v2.x, u); val ty = lerp(v3.y, v2.y, u); val tz = lerp(v3.z, v2.z, u)
            return V3(lerp(bx, tx, v) + nx, lerp(by, ty, v) + ny, lerp(bz, tz, v) + nz)
        }

        val g0 = bilerp(insetU, insetV)
        val g1 = bilerp(1f - insetU, insetV)
        val g2 = bilerp(1f - insetU, 1f - insetV)
        val g3 = bilerp(insetU, 1f - insetV)
        addPoly(arrayOf(g0, g1, g2, g3), 0xFF0F294A.toInt(), MatType.GLASS, layerBias = layerBias)
    }

    private fun addBox(
        x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float,
        color: Int, mat: MatType, layerBias: Float
    ) {
        val b0 = V3(x0, y0, z0); val b1 = V3(x1, y0, z0); val b2 = V3(x1, y1, z0); val b3 = V3(x0, y1, z0)
        val t0 = V3(x0, y0, z1); val t1 = V3(x1, y0, z1); val t2 = V3(x1, y1, z1); val t3 = V3(x0, y1, z1)
        // Top (+Z)
        addPoly(arrayOf(t0, t1, t2, t3), color, mat, layerBias)
        // Rear (-Y)
        addPoly(arrayOf(b0, b1, t1, t0), color, mat, layerBias)
        // Front (+Y)
        addPoly(arrayOf(b2, b3, t3, t2), color, mat, layerBias)
        // Right (+X)
        addPoly(arrayOf(b1, b2, t2, t1), color, mat, layerBias)
        // Left (-X)
        addPoly(arrayOf(b3, b0, t0, t3), color, mat, layerBias)
    }

    private fun addFrustum(
        wBotF: Float, wBotR: Float, yBotF: Float, yBotR: Float, zBot: Float,
        wTopF: Float, wTopR: Float, yTopF: Float, yTopR: Float, zTop: Float,
        topCol: Int, sideCol: Int, frontCol: Int, backCol: Int,
        matTop: MatType, matSides: MatType,
        includeTop: Boolean = true, layerBias: Float = 0f
    ) {
        val bRL = V3(-wBotR, yBotR, zBot)
        val bRR = V3(wBotR, yBotR, zBot)
        val bFR = V3(wBotF, yBotF, zBot)
        val bFL = V3(-wBotF, yBotF, zBot)

        val tRL = V3(-wTopR, yTopR, zTop)
        val tRR = V3(wTopR, yTopR, zTop)
        val tFR = V3(wTopF, yTopF, zTop)
        val tFL = V3(-wTopF, yTopF, zTop)

        if (includeTop) addPoly(arrayOf(tRL, tRR, tFR, tFL), topCol, matTop, layerBias)
        addPoly(arrayOf(bRL, bRR, tRR, tRL), backCol, matSides, layerBias)
        addPoly(arrayOf(bFR, bFL, tFL, tFR), frontCol, matSides, layerBias)
        addPoly(arrayOf(bRR, bFR, tFR, tRR), sideCol, matSides, layerBias)
        addPoly(arrayOf(bFL, bRL, tRL, tFL), sideCol, matSides, layerBias)
    }

    private fun shiftLightness(color: Int, delta: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        hsl[2] = (hsl[2] + delta).coerceIn(0.04f, 0.97f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
