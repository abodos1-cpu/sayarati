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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-craft real-time 3D sculpted automotive & navigation pointer renderer.
 *
 * Uses smooth multi-segment rounded lofted hulls, luminous sky-cyan reflective automotive glass,
 * 16-segment chunky rubber tires with concave metallic silver alloy rims, studio Blinn-Phong +
 * hemisphere shading (zero harsh black polygon outlines), and live MapLibre perspective sync
 * (0°..66° camera pitch, 360° yaw, adaptive zoom scaling).
 */
class Car3DRenderer {

    private data class V3(val x: Float, val y: Float, val z: Float)

    private enum class MatType {
        PAINT,       // Smooth studio-lit glossy automotive paint (rich clearcoat specular)
        GLASS,       // Luminous sky-cyan reflective automotive glass (Google Maps 3D avatar style)
        TRIM_DARK,   // Smooth matte charcoal rubber, rugged bumpers, wheel arches, roll-bar
        CHROME,      // Bright brushed metallic silver alloy rims, spotlights, exhausts, roof rails
        PORCELAIN,   // Crisp icy pearl-white cap / protective pointer bevel
        EMISSIVE     // Self-lit crystal LED headlights & crimson taillights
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

    private val faces = ArrayList<Face3D>(260)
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
    private val fovDist = 6.8f

    // Soft bright upper-front-left studio key light (clean showroom look)
    private val lightX = -0.34f
    private val lightY = 0.42f
    private val lightZ = 0.84f

    companion object {
        /** Smooth adaptive scale factor based on map zoom (compact zoomed-out, bold zoomed-in). */
        fun zoomScaleFactor(zoom: Double): Float {
            val z = zoom.toFloat()
            return when {
                z <= 6f -> 0.56f
                z <= 10f -> lerp(0.56f, 0.74f, (z - 6f) / 4f)
                z <= 14f -> lerp(0.74f, 0.98f, (z - 10f) / 4f)
                z <= 16.5f -> lerp(0.98f, 1.20f, (z - 14f) / 2.5f)
                z <= 18.5f -> lerp(1.20f, 1.38f, (z - 16.5f) / 2f)
                z <= 20.5f -> lerp(1.38f, 1.50f, (z - 18.5f) / 2f)
                else -> 1.50f
            }
        }

        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

        /**
         * Renders a crisp high-resolution 3/4 3D showroom avatar bitmap (with clean translucent
         * teal pedestal halo) for the vehicle customization carousel & hero preview.
         */
        fun renderPreviewBitmap(
            modelId: String,
            hexColor: String,
            autoHex: String,
            showCone: Boolean,
            sizePx: Int = 280,
            showPedestalRing: Boolean = true
        ): Bitmap {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val renderer = Car3DRenderer()
            val body = runCatching {
                Color.parseColor(if (hexColor == "auto") autoHex else hexColor)
            }.getOrDefault(0xFFF8FAFC.toInt())
            val isPointer = modelId == "arrow" || modelId == "puck"
            // Classic front-3/4 showroom camera angle matching studio vehicle avatars
            val yaw = if (isPointer) 0f else 144f
            val pitch = if (isPointer) 46f else 66f
            val unit = sizePx * (if (showCone && isPointer) 0.25f else 0.31f)
            val cyOffset = if (isPointer) sizePx * 0.56f else sizePx * 0.60f
            renderer.draw(
                canvas = canvas,
                screenX = sizePx * 0.50f,
                screenY = cyOffset,
                modelId = modelId,
                bodyColor = body,
                relYawDeg = yaw,
                pitchDeg = pitch,
                unitScalePx = unit,
                showCone = showCone && isPointer,
                showPedestalRing = showPedestalRing
            )
            return bmp
        }
    }

    /**
     * Draw the sculpted 3D vehicle or navigation pointer onto [canvas] at ([screenX], [screenY]).
     *
     * @param relYawDeg Vehicle heading minus camera bearing in degrees (0° = heading straight UP).
     * @param pitchDeg Map camera tilt in degrees (0° = flat 2D top-down, 60° = 3D driving view).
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
        showCone: Boolean,
        showPedestalRing: Boolean = false
    ) {
        if (unitScalePx <= 2f) return
        originX = screenX
        originY = screenY
        unitPx = unitScalePx

        val yawRad = (relYawDeg * PI / 180.0).toFloat()
        val clampedPitch = pitchDeg.coerceIn(0f, 68f)
        val pitchRad = (clampedPitch * PI / 180.0).toFloat()
        cosYaw = cos(yawRad)
        sinYaw = sin(yawRad)
        cosPitch = cos(pitchRad)
        sinPitch = sin(pitchRad)

        val model = MapBitmaps.carModelById(modelId)

        // 1. Optional clean translucent teal/cyan ground pedestal halo (avatar showroom)
        if (showPedestalRing) {
            drawPedestalRing3D(canvas, model.kind)
        }

        // 2. Ground-plane 3D directional radar beam (flat on road plane z = 0.01)
        if (showCone) {
            val noseY = when (model.kind) {
                "arrow" -> 0.58f
                "puck" -> 0.50f
                "pickup", "cyber", "safari_pickup" -> 1.12f
                "rally" -> 1.08f
                "small" -> 0.84f
                else -> 1.04f
            }
            drawGroundCone3D(canvas, noseY, bodyColor, if (model.kind == "arrow" || model.kind == "puck") 76f else 82f)
        }

        // 3. Soft multi-layer ambient occlusion ground shadow
        drawGroundShadow3D(canvas, model.kind, clampedPitch)

        // 4. Build sculpted 3D geometry
        faces.clear()
        when (model.kind) {
            "arrow" -> buildNavArrow3D(bodyColor, clampedPitch)
            "puck" -> buildNavPuck3D(bodyColor, clampedPitch)
            "cyber" -> buildCyberTruck3D(bodyColor)
            else -> buildSculptedVehicle3D(model.kind, bodyColor)
        }

        // 5. Painter's sort back-to-front
        faces.sortBy { it.depth }

        // 6. Rasterize cleanly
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

    // ---- Pedestal Ring, Heading Beam & Soft Ground Shadow ----

    private fun drawPedestalRing3D(canvas: Canvas, kind: String) {
        val r = if (kind == "arrow" || kind == "puck") 1.12f else 1.24f
        val segs = 36
        path.reset()
        for (i in 0 until segs) {
            val a = (2.0 * PI * i / segs).toFloat()
            val (px, py) = groundPt(cos(a) * r, sin(a) * r, -0.01f)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fillPaint.shader = null
        fillPaint.color = 0x4022D3EE // Translucent studio cyan fill
        canvas.drawPath(path, fillPaint)
        strokePaint.shader = null
        strokePaint.color = 0xCC0F766E.toInt() // Crisp deep teal perimeter ring
        strokePaint.strokeWidth = (unitPx * 0.045f).coerceIn(1.8f, 4.0f)
        canvas.drawPath(path, strokePaint)
    }

    private fun drawGroundCone3D(canvas: Canvas, frontY: Float, body: Int, spreadDeg: Float) {
        val beamLen = 2.55f
        val beamTint = shiftLightness(body, 0.10f)
        val blended = ColorUtils.blendARGB(beamTint, 0xFF38BDF8.toInt(), 0.50f)

        val (apexX, apexY) = groundPt(0f, frontY, 0.015f)
        val (tipX, tipY) = groundPt(0f, frontY + beamLen, 0.015f)
        val screenLen = sqrt((tipX - apexX) * (tipX - apexX) + (tipY - apexY) * (tipY - apexY)).coerceAtLeast(12f)

        val steps = 16
        val halfRad = (spreadDeg * 0.5f * PI / 180.0).toFloat()
        path.reset()
        path.moveTo(apexX, apexY)
        for (i in 0..steps) {
            val a = -halfRad + (2f * halfRad * i / steps)
            val (px, py) = groundPt(sin(a) * beamLen, frontY + cos(a) * beamLen, 0.015f)
            path.lineTo(px, py)
        }
        path.close()
        fillPaint.shader = RadialGradient(
            apexX, apexY, screenLen * 1.12f,
            intArrayOf(
                withAlpha(blended, 0.72f),
                withAlpha(blended, 0.38f),
                withAlpha(beamTint, 0.12f),
                withAlpha(beamTint, 0f)
            ),
            floatArrayOf(0f, 0.36f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)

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
                withAlpha(blended, 0.50f),
                withAlpha(blended, 0.10f),
                0x00FFFFFF
            ),
            floatArrayOf(0f, 0.28f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)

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
        val hoverShift = if (kind == "arrow" || kind == "puck") 0.10f + (pitchDeg / 60f) * 0.14f else 0.04f
        val (rx, ry) = when (kind) {
            "arrow" -> 0.86f to 0.98f
            "puck" -> 0.88f to 0.88f
            "pickup", "cyber", "safari_pickup" -> 0.72f to 1.22f
            "rally" -> 0.76f to 1.18f
            "x4", "luxury" -> 0.72f to 1.16f
            "suv", "classic" -> 0.70f to 1.12f
            "hyper" -> 0.74f to 1.14f
            "sport" -> 0.68f to 1.10f
            "small" -> 0.60f to 0.94f
            else -> 0.66f to 1.12f
        }
        // Soft diffused outer AO shadow
        drawProjectedOval(canvas, 0.06f, -hoverShift, rx * 1.14f, ry * 1.10f, 0x28020617)
        // Rich under-chassis contact shadow
        drawProjectedOval(canvas, 0.02f, -hoverShift * 0.5f, rx * 0.90f, ry * 0.88f, 0x52020617)
    }

    private fun drawProjectedOval(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        val segs = 24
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

        val cam = Array(n) { toCamera(verts[it].x, verts[it].y, verts[it].z) }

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

        var fx = 0f; var fy = 0f; var fz = 0f
        for (c in cam) { fx += c.x; fy += c.y; fz += c.z }
        fx /= n; fy /= n; fz /= n

        val vx = -fx
        val vy = -fy
        val vz = fovDist - fz
        val vLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-4f)
        val vnx = vx / vLen; val vny = vy / vLen; val vnz = vz / vLen

        val facing = nx * vnx + ny * vny + nz * vnz
        if (!doubleSided && facing <= -0.015f) return
        if (doubleSided && facing < 0f) {
            nx = -nx; ny = -ny; nz = -nz
        }

        val shaded = shadeColor(baseColor, mat, nx, ny, nz, vnx, vny, vnz)

        val sx = FloatArray(n)
        val sy = FloatArray(n)
        for (i in 0 until n) {
            sx[i] = projectX(cam[i])
            sy[i] = projectY(cam[i])
        }

        // Ultra-subtle self-fill anti-seam hairline prevents sub-pixel gaps between smooth curved facets
        val finalStrokeCol: Int
        val finalStrokeW: Float
        if (strokeScale > 0f && Color.alpha(strokeColor) > 0) {
            finalStrokeCol = strokeColor
            finalStrokeW = (unitPx * strokeScale).coerceIn(0.6f, 4.0f)
        } else {
            finalStrokeCol = shaded
            finalStrokeW = 0.65f
        }
        faces.add(Face3D(sx, sy, n, fz + layerBias, shaded, finalStrokeCol, finalStrokeW))
    }

    private fun shadeColor(
        baseColor: Int,
        mat: MatType,
        nx: Float, ny: Float, nz: Float,
        vx: Float, vy: Float, vz: Float
    ): Int {
        if (mat == MatType.EMISSIVE) return baseColor

        val ndotl = max(0f, nx * lightX + ny * lightY + nz * lightZ)
        var hx = lightX + vx
        var hy = lightY + vy
        var hz = lightZ + vz
        val hLen = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-4f)
        hx /= hLen; hy /= hLen; hz /= hLen
        val ndoth = max(0f, nx * hx + ny * hy + nz * hz)

        val skyFactor = ((ny * 0.42f + nz * 0.58f) + 1f) * 0.5f

        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(baseColor, hsl)

        return when (mat) {
            MatType.PAINT -> {
                // Smooth studio porcelain-metallic shading (extra graceful on Icy White AND deep Black!)
                val isVeryLight = hsl[2] > 0.80f
                val isVeryDark = hsl[2] < 0.16f
                val shadeDelta = if (isVeryLight) {
                    (ndotl - 0.68f) * 0.24f + (skyFactor - 0.55f) * 0.12f
                } else if (isVeryDark) {
                    (ndotl - 0.35f) * 0.18f + (skyFactor - 0.45f) * 0.08f
                } else {
                    (ndotl - 0.48f) * 0.34f + (skyFactor - 0.50f) * 0.15f
                }
                val spec = ndoth.pow(14f) * (if (isVeryLight) 0.16f else 0.34f)
                hsl[2] = (hsl[2] + shadeDelta + spec).coerceIn(0.06f, 0.99f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.GLASS -> {
                // Iconic luminous Google-Maps sky-cyan reflective automotive glass!
                val deepTeal = 0xFF0E6085.toInt()
                val vibrantCyan = 0xFF38BDF8.toInt()
                val skyGlare = 0xFFE0F2FE.toInt()
                val diffuseT = (ndotl * 0.72f + skyFactor * 0.28f).coerceIn(0.08f, 0.95f)
                val mid = ColorUtils.blendARGB(deepTeal, vibrantCyan, diffuseT)
                val specT = (ndoth.pow(9f) * 0.72f).coerceIn(0f, 0.78f)
                ColorUtils.blendARGB(mid, skyGlare, specT)
            }
            MatType.TRIM_DARK -> {
                val shadeDelta = (ndotl - 0.52f) * 0.18f + (skyFactor - 0.5f) * 0.06f
                hsl[2] = (hsl[2] + shadeDelta).coerceIn(0.08f, 0.38f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.CHROME -> {
                val shadeDelta = (ndotl - 0.42f) * 0.26f + ndoth.pow(12f) * 0.32f
                hsl[2] = (hsl[2] + shadeDelta).coerceIn(0.42f, 0.98f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.PORCELAIN -> {
                val shadeDelta = (ndotl - 0.58f) * 0.20f + ndoth.pow(14f) * 0.14f
                hsl[2] = (hsl[2] + shadeDelta).coerceIn(0.68f, 0.99f)
                ColorUtils.HSLToColor(hsl)
            }
            MatType.EMISSIVE -> baseColor
        }
    }

    // ---- 1. Sculpted Floating 3D Navigation Arrow ("سهم 3D") ----

    private fun buildNavArrow3D(body: Int, pitchDeg: Float) {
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

        val oTip = V3(0f, tipY + 0.10f, zBot)
        val oR = V3(wingX + 0.10f, wingY - 0.07f, zBot)
        val oN = V3(0f, notchY - 0.08f, zBot)
        val oL = V3(-wingX - 0.10f, wingY - 0.07f, zBot)

        val oTipTop = V3(0f, tipY + 0.08f, zBot + 0.07f)
        val oRTop = V3(wingX + 0.08f, wingY - 0.05f, zBot + 0.07f)
        val oNTop = V3(0f, notchY - 0.06f, zBot + 0.07f)
        val oLTop = V3(-wingX - 0.08f, wingY - 0.05f, zBot + 0.07f)

        addPoly(arrayOf(oTip, oTipTop, oRTop, oR), 0xFFE2E8F0.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oL, oLTop, oTipTop, oTip), 0xFFF1F5F9.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oR, oRTop, oNTop, oN), 0xFFCBD5E1.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oN, oNTop, oLTop, oL), 0xFFCBD5E1.toInt(), MatType.PORCELAIN, layerBias = -0.04f)
        addPoly(arrayOf(oTipTop, oLTop, oNTop), 0xFFFFFFFF.toInt(), MatType.PORCELAIN, layerBias = -0.02f)
        addPoly(arrayOf(oTipTop, oNTop, oRTop), 0xFFF8FAFC.toInt(), MatType.PORCELAIN, layerBias = -0.02f)

        val bTip = V3(0f, tipY, zBot + 0.07f)
        val bR = V3(wingX, wingY, zBot + 0.07f)
        val bN = V3(0f, notchY, zBot + 0.07f)
        val bL = V3(-wingX, wingY, zBot + 0.07f)

        val tTip = V3(0f, tipY - 0.05f, zEdge + 0.06f)
        val tR = V3(wingX - 0.04f, wingY + 0.03f, zEdge)
        val tN = V3(0f, notchY + 0.04f, zSpine - 0.06f)
        val tL = V3(-wingX + 0.04f, wingY + 0.03f, zEdge)
        val tApexRidge = V3(0f, 0.14f, zSpine)

        addPoly(arrayOf(bTip, tTip, tR, bR), bevelColor, MatType.PAINT, layerBias = 0.05f)
        addPoly(arrayOf(bL, tL, tTip, bTip), shiftLightness(body, -0.10f), MatType.PAINT, layerBias = 0.05f)
        addPoly(arrayOf(bR, tR, tN, bN), shiftLightness(body, -0.26f), MatType.PAINT, layerBias = 0.08f)
        addPoly(arrayOf(bN, tN, tL, bL), shiftLightness(body, -0.20f), MatType.PAINT, layerBias = 0.08f)

        addPoly(arrayOf(tTip, tL, tApexRidge), topLeftColor, MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.55f), strokeScale = 0.024f)
        addPoly(arrayOf(tApexRidge, tL, tN), shiftLightness(body, 0.08f), MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.45f), strokeScale = 0.020f)
        addPoly(arrayOf(tTip, tApexRidge, tR), topRightColor, MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.55f), strokeScale = 0.024f)
        addPoly(arrayOf(tApexRidge, tN, tR), shiftLightness(body, -0.12f), MatType.PAINT, layerBias = 0.14f, strokeColor = withAlpha(rimStroke, 0.45f), strokeScale = 0.020f)
    }

    // ---- 2. Raised 3D Circular Navigation Puck ("مؤشر دائري") ----

    private fun buildNavPuck3D(body: Int, pitchDeg: Float) {
        val lift = 0.08f + (pitchDeg / 60f) * 0.06f
        val zBot = lift
        val zTop = lift + 0.24f
        val r = 0.84f
        val segs = 28

        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val x0 = cos(a0) * r; val y0 = sin(a0) * r
            val x1 = cos(a1) * r; val y1 = sin(a1) * r
            addPoly(
                arrayOf(V3(x0, y0, zBot), V3(x1, y1, zBot), V3(x1, y1, zTop), V3(x0, y0, zTop)),
                0xFFCBD5E1.toInt(),
                MatType.CHROME,
                layerBias = 0.0f
            )
        }

        val topRing = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            V3(cos(a) * r, sin(a) * r, zTop)
        }
        addPoly(topRing, 0xFFF8FAFC.toInt(), MatType.PORCELAIN, layerBias = 0.06f, strokeColor = withAlpha(body, 0.55f), strokeScale = 0.030f)

        val innerR = r * 0.84f
        val innerRing = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            V3(cos(a) * innerR, sin(a) * innerR, zTop + 0.015f)
        }
        addPoly(innerRing, 0xFFFFFFFF.toInt(), MatType.PORCELAIN, layerBias = 0.08f, strokeColor = withAlpha(body, 0.28f), strokeScale = 0.022f)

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

    // ---- 3. Smooth Sculpted Rounded Multi-Part 3D Vehicles ----

    private data class VehicleSpec(
        val halfW: Float,
        val halfL: Float,
        val groundZ: Float,
        val beltZ: Float,
        val hoodZ: Float,
        val roofZ: Float,
        val noseTaper: Float,
        val tailTaper: Float,
        val cornerRoundF: Float,  // Rounded front bumper corner radius fraction
        val cornerRoundR: Float,  // Rounded rear corner radius fraction
        val cabFrontY: Float,
        val roofFrontY: Float,
        val roofRearY: Float,
        val cabRearY: Float,
        val cabTopWFrac: Float,
        val wheelR: Float,
        val wheelW: Float,
        val frontWheelY: Float,
        val rearWheelY: Float,
        val hasFenderFlares: Boolean = false
    )

    private fun specFor(kind: String): VehicleSpec = when (kind) {
        // Photo 1 Center Hero: Chunky Sculpted Off-Road Safari Pickup w/ 3 Roof Spotlights & Sport Roll-Bar!
        "safari_pickup" -> VehicleSpec(
            halfW = 0.54f, halfL = 1.08f,
            groundZ = 0.19f, beltZ = 0.54f, hoodZ = 0.50f, roofZ = 0.96f,
            noseTaper = 0.88f, tailTaper = 0.94f,
            cornerRoundF = 0.26f, cornerRoundR = 0.20f,
            cabFrontY = 0.34f, roofFrontY = 0.10f, roofRearY = -0.34f, cabRearY = -0.40f,
            cabTopWFrac = 0.78f,
            wheelR = 0.28f, wheelW = 0.19f, frontWheelY = 0.62f, rearWheelY = -0.62f,
            hasFenderFlares = true
        )
        // Photo 1 Left Hero: Smooth Rounded Modern Luxury SUV w/ Luminous Sky-Cyan Panoramic Windows!
        "suv" -> VehicleSpec(
            halfW = 0.52f, halfL = 1.06f,
            groundZ = 0.15f, beltZ = 0.50f, hoodZ = 0.45f, roofZ = 0.90f,
            noseTaper = 0.88f, tailTaper = 0.92f,
            cornerRoundF = 0.30f, cornerRoundR = 0.24f,
            cabFrontY = 0.42f, roofFrontY = 0.12f, roofRearY = -0.82f, cabRearY = -0.98f,
            cabTopWFrac = 0.78f,
            wheelR = 0.24f, wheelW = 0.16f, frontWheelY = 0.64f, rearWheelY = -0.64f,
            hasFenderFlares = true
        )
        // Photo 1 Right Hero: Sleek Aerodynamic Sports Sedan w/ Swept Curved Nose & Sky-Cyan Glass!
        "sedan" -> VehicleSpec(
            halfW = 0.50f, halfL = 1.08f,
            groundZ = 0.10f, beltZ = 0.40f, hoodZ = 0.34f, roofZ = 0.72f,
            noseTaper = 0.82f, tailTaper = 0.88f,
            cornerRoundF = 0.34f, cornerRoundR = 0.28f,
            cabFrontY = 0.36f, roofFrontY = 0.02f, roofRearY = -0.44f, cabRearY = -0.80f,
            cabTopWFrac = 0.74f,
            wheelR = 0.20f, wheelW = 0.14f, frontWheelY = 0.65f, rearWheelY = -0.65f
        )
        // Flagship Executive Range Rover SUV (Black floating roof & pillars)
        "luxury" -> VehicleSpec(
            halfW = 0.53f, halfL = 1.08f,
            groundZ = 0.15f, beltZ = 0.50f, hoodZ = 0.47f, roofZ = 0.90f,
            noseTaper = 0.90f, tailTaper = 0.94f,
            cornerRoundF = 0.26f, cornerRoundR = 0.22f,
            cabFrontY = 0.38f, roofFrontY = 0.12f, roofRearY = -0.82f, cabRearY = -0.98f,
            cabTopWFrac = 0.78f,
            wheelR = 0.24f, wheelW = 0.16f, frontWheelY = 0.66f, rearWheelY = -0.66f,
            hasFenderFlares = true
        )
        // Rugged Overland 4x4 (Defender / G-Class stance)
        "x4" -> VehicleSpec(
            halfW = 0.53f, halfL = 1.05f,
            groundZ = 0.19f, beltZ = 0.53f, hoodZ = 0.50f, roofZ = 0.95f,
            noseTaper = 0.92f, tailTaper = 0.95f,
            cornerRoundF = 0.22f, cornerRoundR = 0.18f,
            cabFrontY = 0.42f, roofFrontY = 0.22f, roofRearY = -0.88f, cabRearY = -0.98f,
            cabTopWFrac = 0.82f,
            wheelR = 0.27f, wheelW = 0.18f, frontWheelY = 0.62f, rearWheelY = -0.62f,
            hasFenderFlares = true
        )
        // Dakar Desert Raid / Baja Raptor 4x4
        "rally" -> VehicleSpec(
            halfW = 0.55f, halfL = 1.08f,
            groundZ = 0.22f, beltZ = 0.54f, hoodZ = 0.50f, roofZ = 0.95f,
            noseTaper = 0.86f, tailTaper = 0.92f,
            cornerRoundF = 0.24f, cornerRoundR = 0.20f,
            cabFrontY = 0.40f, roofFrontY = 0.18f, roofRearY = -0.34f, cabRearY = -0.44f,
            cabTopWFrac = 0.78f,
            wheelR = 0.29f, wheelW = 0.19f, frontWheelY = 0.68f, rearWheelY = -0.66f,
            hasFenderFlares = true
        )
        // Classic Iconic Safari Jeep (FJ40 / Land Cruiser 70 w/ pearl-white roof)
        "classic" -> VehicleSpec(
            halfW = 0.50f, halfL = 1.00f,
            groundZ = 0.18f, beltZ = 0.50f, hoodZ = 0.48f, roofZ = 0.94f,
            noseTaper = 0.86f, tailTaper = 0.95f,
            cornerRoundF = 0.22f, cornerRoundR = 0.18f,
            cabFrontY = 0.34f, roofFrontY = 0.24f, roofRearY = -0.88f, cabRearY = -0.94f,
            cabTopWFrac = 0.84f,
            wheelR = 0.26f, wheelW = 0.17f, frontWheelY = 0.60f, rearWheelY = -0.60f,
            hasFenderFlares = true
        )
        // Crew-Cab Pickup / Shas
        "pickup" -> VehicleSpec(
            halfW = 0.51f, halfL = 1.14f,
            groundZ = 0.17f, beltZ = 0.50f, hoodZ = 0.47f, roofZ = 0.90f,
            noseTaper = 0.88f, tailTaper = 0.94f,
            cornerRoundF = 0.24f, cornerRoundR = 0.18f,
            cabFrontY = 0.46f, roofFrontY = 0.22f, roofRearY = -0.22f, cabRearY = -0.28f,
            cabTopWFrac = 0.80f,
            wheelR = 0.25f, wheelW = 0.17f, frontWheelY = 0.72f, rearWheelY = -0.68f,
            hasFenderFlares = true
        )
        // Exotic Hypercar / Supercar GT
        "hyper" -> VehicleSpec(
            halfW = 0.56f, halfL = 1.08f,
            groundZ = 0.07f, beltZ = 0.33f, hoodZ = 0.25f, roofZ = 0.59f,
            noseTaper = 0.78f, tailTaper = 0.94f,
            cornerRoundF = 0.36f, cornerRoundR = 0.24f,
            cabFrontY = 0.34f, roofFrontY = 0.02f, roofRearY = -0.36f, cabRearY = -0.86f,
            cabTopWFrac = 0.66f,
            wheelR = 0.20f, wheelW = 0.17f, frontWheelY = 0.66f, rearWheelY = -0.64f
        )
        // Wide Low-Slung Sports Coupe
        "sport" -> VehicleSpec(
            halfW = 0.52f, halfL = 1.04f,
            groundZ = 0.08f, beltZ = 0.37f, hoodZ = 0.31f, roofZ = 0.66f,
            noseTaper = 0.80f, tailTaper = 0.90f,
            cornerRoundF = 0.34f, cornerRoundR = 0.26f,
            cabFrontY = 0.24f, roofFrontY = -0.08f, roofRearY = -0.50f, cabRearY = -0.84f,
            cabTopWFrac = 0.70f,
            wheelR = 0.20f, wheelW = 0.15f, frontWheelY = 0.62f, rearWheelY = -0.62f
        )
        // Compact Agile Urban Hatchback
        else -> VehicleSpec(
            halfW = 0.46f, halfL = 0.88f,
            groundZ = 0.10f, beltZ = 0.42f, hoodZ = 0.37f, roofZ = 0.77f,
            noseTaper = 0.84f, tailTaper = 0.88f,
            cornerRoundF = 0.34f, cornerRoundR = 0.30f,
            cabFrontY = 0.30f, roofFrontY = 0.04f, roofRearY = -0.66f, cabRearY = -0.80f,
            cabTopWFrac = 0.76f,
            wheelR = 0.19f, wheelW = 0.13f, frontWheelY = 0.50f, rearWheelY = -0.52f
        )
    }

    /**
     * Generates a smooth 12-vertex counter-clockwise rounded-rectangle horizontal ring.
     * Supports gently sloped z from rear (-y) to front (+y) for sleek curved automotive hoods!
     */
    private fun roundedLoop(
        halfWFront: Float,
        halfWRear: Float,
        yFront: Float,
        yRear: Float,
        zRear: Float,
        zFront: Float,
        radF: Float,
        radR: Float
    ): Array<V3> {
        val maxRf = min(halfWFront * 0.48f, (yFront - yRear) * 0.35f).coerceAtLeast(0.04f)
        val maxRr = min(halfWRear * 0.48f, (yFront - yRear) * 0.35f).coerceAtLeast(0.04f)
        val rf = radF.coerceIn(0.04f, maxRf)
        val rr = radR.coerceIn(0.04f, maxRr)
        fun zAt(y: Float): Float {
            val t = ((y - yRear) / (yFront - yRear).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
            return lerp(zRear, zFront, t)
        }
        val d45 = 0.7071f
        val cfX = halfWFront - rf; val cfY = yFront - rf
        val crX = halfWRear - rr; val crY = yRear + rr
        // 12 CCW points around perimeter: Right-Front -> Front -> Left-Front -> Left-Rear -> Rear -> Right-Rear
        return arrayOf(
            V3(halfWFront, cfY, zAt(cfY)),
            V3(cfX + rf * d45, cfY + rf * d45, zAt(cfY + rf * d45)),
            V3(cfX, yFront, zAt(yFront)),
            V3(-cfX, yFront, zAt(yFront)),
            V3(-cfX - rf * d45, cfY + rf * d45, zAt(cfY + rf * d45)),
            V3(-halfWFront, cfY, zAt(cfY)),
            V3(-halfWRear, crY, zAt(crY)),
            V3(-crX - rr * d45, crY - rr * d45, zAt(crY - rr * d45)),
            V3(-crX, yRear, zAt(yRear)),
            V3(crX, yRear, zAt(yRear)),
            V3(crX + rr * d45, crY - rr * d45, zAt(crY - rr * d45)),
            V3(halfWRear, crY, zAt(crY))
        )
    }

    /** Connects two matching CCW horizontal loops into smooth outward-facing perimeter quads. */
    private fun loftRings(
        bot: Array<V3>,
        top: Array<V3>,
        color: Int,
        mat: MatType,
        layerBias: Float,
        capTop: Boolean = false,
        topColor: Int = color
    ) {
        val n = bot.size
        for (i in 0 until n) {
            val next = (i + 1) % n
            addPoly(
                arrayOf(bot[i], bot[next], top[next], top[i]),
                color,
                mat,
                layerBias = layerBias
            )
        }
        if (capTop) {
            addPoly(top, topColor, mat, layerBias = layerBias + 0.01f)
        }
    }

    private fun buildSculptedVehicle3D(kind: String, body: Int) {
        val sp = specFor(kind)
        val w = sp.halfW
        val l = sp.halfL
        val charcoal = 0xFF2B3442.toInt()
        val deepRubber = 0xFF1A202C.toInt()
        val isPickupStyle = kind == "pickup" || kind == "safari_pickup"

        // 1. Four Chunky 16-Segment Smooth Rounded 3D Wheels + Bright Metallic Silver Alloy Rims
        for (wy in listOf(sp.frontWheelY, sp.rearWheelY)) {
            addWheel3D(cx = w * 0.94f, cy = wy, r = sp.wheelR, width = sp.wheelW, isRight = true)
            addWheel3D(cx = -w * 0.94f, cy = wy, r = sp.wheelR, width = sp.wheelW, isRight = false)
            if (sp.hasFenderFlares) {
                addFenderFlare3D(cx = w * 0.99f, cy = wy, r = sp.wheelR * 1.15f, isRight = true, color = charcoal)
                addFenderFlare3D(cx = -w * 0.99f, cy = wy, r = sp.wheelR * 1.15f, isRight = false, color = charcoal)
            }
        }

        // 2. Smooth Rounded Dark-Charcoal Lower Rocker Skirt & Bumper Cladding
        val skirtTop = sp.groundZ + 0.11f
        val noseW = w * sp.noseTaper
        val tailW = w * sp.tailTaper
        val rF = w * sp.cornerRoundF
        val rR = w * sp.cornerRoundR

        val ringGround = roundedLoop(noseW * 0.94f, tailW * 0.95f, l * 0.97f, -l * 0.97f, sp.groundZ, sp.groundZ, rF, rR)
        val ringSkirt = roundedLoop(noseW * 1.00f, tailW * 1.00f, l, -l, skirtTop, skirtTop, rF, rR)
        loftRings(ringGround, ringSkirt, charcoal, MatType.TRIM_DARK, layerBias = 0.03f)

        // 3. Smooth Sculpted Multi-Tier Rounded Main Body Shell (Zero Harsh Boxy Corners!)
        val midZ = lerp(skirtTop, sp.beltZ, 0.56f)
        val midHoodZ = lerp(skirtTop, sp.hoodZ, 0.56f)
        val ringMid = roundedLoop(noseW * 1.02f, tailW * 1.01f, l * 1.005f, -l * 1.005f, midZ, midHoodZ, rF, rR)
        val ringBelt = roundedLoop(noseW * 0.94f, tailW * 0.95f, l * 0.96f, -l * 0.97f, sp.beltZ, sp.hoodZ, rF * 0.95f, rR * 0.95f)
        val ringShoulder = roundedLoop(noseW * 0.85f, tailW * 0.88f, l * 0.89f, -l * 0.92f, sp.beltZ + 0.035f, sp.hoodZ + 0.032f, rF * 0.88f, rR * 0.88f)

        // Lower curved body flare -> upper rounded shoulder bevel -> domed top hood/deck
        loftRings(ringSkirt, ringMid, body, MatType.PAINT, layerBias = 0.06f)
        loftRings(ringMid, ringBelt, body, MatType.PAINT, layerBias = 0.07f)
        loftRings(ringBelt, ringShoulder, shiftLightness(body, 0.04f), MatType.PAINT, layerBias = 0.08f, capTop = !isPickupStyle, topColor = shiftLightness(body, 0.05f))

        // Pickup hood + deep sculpted open cargo bed
        if (isPickupStyle) {
            // Smooth front hood cap in front of windshield
            val hoodRing = roundedLoop(noseW * 0.85f, w * 0.89f, l * 0.89f, sp.cabFrontY - 0.02f, sp.beltZ + 0.035f, sp.hoodZ + 0.032f, rF * 0.85f, 0.05f)
            addPoly(hoodRing, shiftLightness(body, 0.05f), MatType.PAINT, layerBias = 0.09f)
            buildPickupCargoBed3D(sp, body, w * 0.88f, tailW * 0.88f, l * 0.93f, isSafari = kind == "safari_pickup")
        }

        // 4. Sculpted Smooth Rounded Greenhouse Cabin (Luminous Sky-Cyan Glass + Crisp Body Pillars!)
        val cabBotW = w * 0.88f
        val cabTopW = w * sp.cabTopWFrac * 0.96f
        val cabBotZ = sp.beltZ + 0.02f
        val cabTopZ = sp.roofZ

        val pillarColor = when (kind) {
            "luxury" -> 0xFF141C2B.toInt()
            "classic" -> 0xFFF8FAFC.toInt()
            else -> body
        }
        val pillarMat = when (kind) {
            "luxury" -> MatType.TRIM_DARK
            "classic" -> MatType.PORCELAIN
            else -> MatType.PAINT
        }

        val cBF_L = V3(-cabBotW * 0.93f, sp.cabFrontY, cabBotZ)
        val cBF_R = V3(cabBotW * 0.93f, sp.cabFrontY, cabBotZ)
        val cBR_L = V3(-cabBotW * 0.94f, sp.cabRearY, cabBotZ)
        val cBR_R = V3(cabBotW * 0.94f, sp.cabRearY, cabBotZ)

        val cTF_L = V3(-cabTopW, sp.roofFrontY, cabTopZ - 0.035f)
        val cTF_R = V3(cabTopW, sp.roofFrontY, cabTopZ - 0.035f)
        val cTR_L = V3(-cabTopW, sp.roofRearY, cabTopZ - 0.035f)
        val cTR_R = V3(cabTopW, sp.roofRearY, cabTopZ - 0.035f)

        // Outer structural pillar shell
        addPoly(arrayOf(cBF_R, cBF_L, cTF_L, cTF_R), pillarColor, pillarMat, layerBias = 0.14f)
        addPoly(arrayOf(cBR_L, cBR_R, cTR_R, cTR_L), pillarColor, pillarMat, layerBias = 0.14f)
        addPoly(arrayOf(cBR_R, cBF_R, cTF_R, cTR_R), pillarColor, pillarMat, layerBias = 0.14f)
        addPoly(arrayOf(cBF_L, cBR_L, cTR_L, cTF_L), pillarColor, pillarMat, layerBias = 0.14f)

        // Luminous Sky-Cyan Reflective Glass Windows (Front Windshield, Rear Glass, Side Windows)
        addInsetGlassQuad(cBF_R, cBF_L, cTF_L, cTF_R, insetU = 0.08f, insetV = 0.07f, popOut = 0.015f, layerBias = 0.18f)
        addInsetGlassQuad(cBR_L, cBR_R, cTR_R, cTR_L, insetU = 0.09f, insetV = 0.10f, popOut = 0.015f, layerBias = 0.18f)
        addInsetGlassQuad(cBR_R, cBF_R, cTF_R, cTR_R, insetU = 0.07f, insetV = 0.10f, popOut = 0.015f, layerBias = 0.18f)
        addInsetGlassQuad(cBF_L, cBR_L, cTR_L, cTF_L, insetU = 0.07f, insetV = 0.10f, popOut = 0.015f, layerBias = 0.18f)

        // Crisp automotive B-pillar vertical divider on side windows (SUV, Luxury, Sedan, 4x4, Classic)
        if (kind in setOf("suv", "luxury", "sedan", "x4", "classic")) {
            val bYBot = lerp(sp.cabFrontY, sp.cabRearY, 0.44f)
            val bYTop = lerp(sp.roofFrontY, sp.roofRearY, 0.44f)
            val bHalf = 0.032f
            for (side in listOf(-1f, 1f)) {
                val xB = side * (cabBotW * 0.945f + 0.016f)
                val xT = side * (cabTopW + 0.016f)
                val v0 = V3(xB, bYBot - bHalf, cabBotZ + 0.02f)
                val v1 = V3(xB, bYBot + bHalf, cabBotZ + 0.02f)
                val v2 = V3(xT, bYTop + bHalf, cabTopZ - 0.04f)
                val v3 = V3(xT, bYTop - bHalf, cabTopZ - 0.04f)
                val quad = if (side > 0f) arrayOf(v0, v1, v2, v3) else arrayOf(v1, v0, v3, v2)
                addPoly(quad, if (kind == "suv") shiftLightness(body, 0.02f) else pillarColor, pillarMat, layerBias = 0.20f)
            }
        }

        // Smooth Rounded Beveled Roof Cap (subtle domed curvature catches studio light!)
        val roofCol = when (kind) {
            "luxury" -> 0xFF141C2B.toInt()
            "classic" -> 0xFFFFFFFF.toInt()
            else -> shiftLightness(body, 0.04f)
        }
        val roofMat = when (kind) {
            "luxury" -> MatType.TRIM_DARK
            "classic" -> MatType.PORCELAIN
            else -> MatType.PAINT
        }
        val roofBaseLoop = roundedLoop(cabTopW, cabTopW, sp.roofFrontY, sp.roofRearY, cabTopZ - 0.035f, cabTopZ - 0.035f, cabTopW * 0.24f, cabTopW * 0.24f)
        val roofCrownLoop = roundedLoop(cabTopW * 0.88f, cabTopW * 0.88f, sp.roofFrontY - 0.05f, sp.roofRearY + 0.05f, cabTopZ + 0.02f, cabTopZ + 0.02f, cabTopW * 0.22f, cabTopW * 0.22f)
        loftRings(roofBaseLoop, roofCrownLoop, roofCol, roofMat, layerBias = 0.21f, capTop = true, topColor = shiftLightness(roofCol, 0.03f))

        // Panoramic Sunroof on Luxury & Hypercar
        if (kind == "luxury" || kind == "hyper") {
            val srW = cabTopW * 0.68f
            val srF = lerp(sp.roofFrontY, sp.roofRearY, 0.14f)
            val srR = lerp(sp.roofFrontY, sp.roofRearY, 0.74f)
            val srZ = cabTopZ + 0.026f
            addPoly(
                arrayOf(V3(-srW, srR, srZ), V3(srW, srR, srZ), V3(srW, srF, srZ), V3(-srW, srF, srZ)),
                0xFF0E6085.toInt(),
                MatType.GLASS,
                layerBias = 0.24f
            )
        }

        // 5. Sculpted Side Wing Mirrors
        val mirY = sp.cabFrontY - 0.08f
        val mirZ = sp.beltZ + 0.04f
        val mirCol = if (kind == "safari_pickup" || kind == "x4" || kind == "rally") charcoal else body
        val mirMat = if (kind == "safari_pickup" || kind == "x4" || kind == "rally") MatType.TRIM_DARK else MatType.PAINT
        for (side in listOf(-1f, 1f)) {
            val mx0 = side * (cabBotW - 0.02f)
            val mx1 = side * (cabBotW + 0.14f)
            addBox(min(mx0, mx1), max(mx0, mx1), mirY - 0.055f, mirY + 0.045f, mirZ, mirZ + 0.095f, mirCol, mirMat, layerBias = 0.20f)
        }

        // 6. Signature Sculpted Front Fascia (Grille + Bumper + Crystal LED Headlights!)
        val frontY = l + 0.010f
        val grilleW = noseW * if (kind == "sedan" || kind == "sport" || kind == "hyper") 0.42f else 0.46f
        val grilleZ0 = skirtTop + 0.03f
        val grilleZ1 = sp.hoodZ - 0.05f
        addPoly(
            arrayOf(V3(grilleW, frontY, grilleZ0), V3(-grilleW, frontY, grilleZ0), V3(-grilleW, frontY, grilleZ1), V3(grilleW, frontY, grilleZ1)),
            0xFF1E293B.toInt(),
            MatType.TRIM_DARK,
            layerBias = 0.13f
        )

        // Rugged sculpted front charcoal bumper guard on Safari Pickup & Off-Roaders (Photo 1 center!)
        if (kind == "safari_pickup" || kind == "x4" || kind == "rally") {
            addBox(-noseW * 0.88f, noseW * 0.88f, l - 0.03f, l + 0.085f, sp.groundZ + 0.02f, skirtTop + 0.10f, charcoal, MatType.TRIM_DARK, layerBias = 0.14f)
            // Lower central skid plate accent
            addBox(-noseW * 0.34f, noseW * 0.34f, l + 0.05f, l + 0.105f, sp.groundZ + 0.03f, skirtTop + 0.06f, 0xFF94A3B8.toInt(), MatType.CHROME, layerBias = 0.15f)
        }

        // Crystal LED Headlights (U-shaped signature LEDs on Safari Pickup, twin crystal lamps on Sedan/SUV!)
        val hlZ0 = sp.hoodZ - 0.13f
        val hlZ1 = sp.hoodZ - 0.02f
        for (side in listOf(-1f, 1f)) {
            val xIn = side * noseW * 0.46f
            val xOut = side * noseW * 0.84f
            val xMin = min(xIn, xOut)
            val xMax = max(xIn, xOut)
            if (kind == "safari_pickup") {
                // Dark recessed headlight housing + luminous white U-shaped LED ring (exact Photo 1 detail!)
                addPoly(
                    arrayOf(V3(xMax, frontY + 0.004f, hlZ0 - 0.02f), V3(xMin, frontY + 0.004f, hlZ0 - 0.02f), V3(xMin, frontY + 0.004f, hlZ1 + 0.01f), V3(xMax, frontY + 0.004f, hlZ1 + 0.01f)),
                    0xFF1E293B.toInt(),
                    MatType.TRIM_DARK,
                    layerBias = 0.14f
                )
                addPoly(
                    arrayOf(V3(xMax - 0.015f, frontY + 0.010f, hlZ0), V3(xMin + 0.015f, frontY + 0.010f, hlZ0), V3(xMin + 0.015f, frontY + 0.010f, hlZ1), V3(xMax - 0.015f, frontY + 0.010f, hlZ1)),
                    0xFFFFFFFF.toInt(),
                    MatType.EMISSIVE,
                    layerBias = 0.16f
                )
            } else {
                addPoly(
                    arrayOf(V3(xMax, frontY + 0.006f, hlZ0), V3(xMin, frontY + 0.006f, hlZ0), V3(xMin, frontY + 0.006f, hlZ1), V3(xMax, frontY + 0.006f, hlZ1)),
                    0xFFFEFCE8.toInt(),
                    MatType.EMISSIVE,
                    layerBias = 0.16f
                )
            }
            // Sleek top-visible crystal headlight wrap for crisp 2D/3D readability
            val topHlZ = sp.hoodZ + 0.036f
            addPoly(
                arrayOf(V3(xMin * 0.90f, l * 0.83f, topHlZ + 0.006f), V3(xMax * 0.90f, l * 0.83f, topHlZ + 0.006f), V3(xMax * 0.86f, l * 0.93f, topHlZ - 0.006f), V3(xMin * 0.86f, l * 0.93f, topHlZ - 0.006f)),
                0xFFFEF9C3.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.16f
            )
        }

        // 7. Signature Rear Crimson LED Taillights (Hero 3D Chase View!)
        val rearY = -l - 0.010f
        val tlZ0 = sp.beltZ - 0.13f
        val tlZ1 = sp.beltZ - 0.035f
        if (kind in setOf("suv", "luxury", "sedan", "sport", "hyper")) {
            val barW = tailW * 0.84f
            addPoly(
                arrayOf(V3(-barW, rearY, tlZ0), V3(barW, rearY, tlZ0), V3(barW, rearY, tlZ1), V3(-barW, rearY, tlZ1)),
                0xFFDC2626.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.16f
            )
            val coreMid = (tlZ0 + tlZ1) * 0.5f
            val coreH = (tlZ1 - tlZ0) * 0.28f
            addPoly(
                arrayOf(V3(-barW * 0.88f, rearY - 0.005f, coreMid - coreH), V3(barW * 0.88f, rearY - 0.005f, coreMid - coreH), V3(barW * 0.88f, rearY - 0.005f, coreMid + coreH), V3(-barW * 0.88f, rearY - 0.005f, coreMid + coreH)),
                0xFFFCA5A5.toInt(),
                MatType.EMISSIVE,
                layerBias = 0.18f
            )
        } else {
            for (side in listOf(-1f, 1f)) {
                val xIn = side * tailW * 0.54f
                val xOut = side * tailW * 0.88f
                val xMin = min(xIn, xOut)
                val xMax = max(xIn, xOut)
                addPoly(
                    arrayOf(V3(xMin, rearY, tlZ0 - 0.02f), V3(xMax, rearY, tlZ0 - 0.02f), V3(xMax, rearY, tlZ1 + 0.02f), V3(xMin, rearY, tlZ1 + 0.02f)),
                    0xFFEF4444.toInt(),
                    MatType.EMISSIVE,
                    layerBias = 0.16f
                )
            }
        }
        // Subtle rear top-edge taillight wrap for 2D clarity
        val topTlZ = sp.beltZ + 0.036f
        val topTlW = tailW * 0.78f
        addPoly(
            arrayOf(V3(-topTlW, -l * 0.94f, topTlZ), V3(topTlW, -l * 0.94f, topTlZ), V3(topTlW, -l * 0.87f, topTlZ), V3(-topTlW, -l * 0.87f, topTlZ)),
            0xFFEF4444.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.17f
        )

        // 8. Model-Specific Sculpted 3D Hero Accessories
        when (kind) {
            "safari_pickup" -> {
                // Photo 1 Center Signature: 3 Round Chrome & Crystal Safari Spotlights Mounted Above Roof/Rollbar!
                val barZ = cabTopZ + 0.05f
                val barY = sp.roofRearY + 0.12f
                // Light mounting crossbar
                addBox(-cabTopW * 0.64f, cabTopW * 0.64f, barY - 0.025f, barY + 0.025f, cabTopZ + 0.01f, barZ, charcoal, MatType.TRIM_DARK, layerBias = 0.28f)
                // Three round chrome-bezel safari lights (Left, Center, Right)
                for (lx in listOf(-0.20f, 0f, 0.20f)) {
                    addRoundSpotlight3D(cx = lx, cy = barY + 0.02f, cz = barZ + 0.085f, r = 0.075f)
                }
            }
            "luxury" -> {
                for (side in listOf(-1f, 1f)) {
                    val ex = side * tailW * 0.50f
                    addBox(ex - 0.09f, ex + 0.09f, -l - 0.03f, -l + 0.02f, sp.groundZ + 0.02f, sp.groundZ + 0.09f, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.15f)
                }
                addBox(-0.025f, 0.025f, sp.roofRearY + 0.08f, sp.roofRearY + 0.22f, cabTopZ + 0.02f, cabTopZ + 0.10f, 0xFF141C2B.toInt(), MatType.TRIM_DARK, layerBias = 0.28f)
            }
            "suv" -> {
                // Sleek flush metallic silver roof rails
                val railZ0 = cabTopZ + 0.01f
                val railZ1 = cabTopZ + 0.055f
                for (side in listOf(-1f, 1f)) {
                    val rx = side * cabTopW * 0.80f
                    addBox(rx - 0.022f, rx + 0.022f, sp.roofRearY + 0.10f, sp.roofFrontY - 0.06f, railZ0, railZ1, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.28f)
                }
            }
            "x4" -> {
                val rz0 = cabTopZ + 0.02f
                val rz1 = cabTopZ + 0.085f
                for (side in listOf(-1f, 1f)) {
                    val rx = side * cabTopW * 0.84f
                    addBox(rx - 0.028f, rx + 0.028f, sp.roofRearY + 0.06f, sp.roofFrontY - 0.06f, rz0, rz1, charcoal, MatType.TRIM_DARK, layerBias = 0.28f)
                }
                for (f in listOf(0.20f, 0.50f, 0.80f)) {
                    val ry = lerp(sp.roofRearY, sp.roofFrontY, f)
                    addBox(-cabTopW * 0.84f, cabTopW * 0.84f, ry - 0.022f, ry + 0.022f, rz0 + 0.01f, rz1, 0xFF475569.toInt(), MatType.TRIM_DARK, layerBias = 0.29f)
                }
                // Rear tailgate spare tire
                addBox(-0.22f, 0.22f, -l - 0.15f, -l + 0.01f, sp.groundZ + 0.14f, sp.beltZ + 0.18f, deepRubber, MatType.TRIM_DARK, layerBias = 0.24f)
                addPoly(
                    arrayOf(V3(-0.13f, -l - 0.158f, sp.groundZ + 0.22f), V3(0.13f, -l - 0.158f, sp.groundZ + 0.22f), V3(0.13f, -l - 0.158f, sp.beltZ + 0.10f), V3(-0.13f, -l - 0.158f, sp.beltZ + 0.10f)),
                    shiftLightness(body, 0.04f),
                    MatType.PAINT,
                    layerBias = 0.26f
                )
            }
            "rally" -> {
                val lbY = sp.roofFrontY + 0.02f
                addBox(-cabTopW * 0.80f, cabTopW * 0.80f, lbY - 0.04f, lbY + 0.05f, cabTopZ + 0.02f, cabTopZ + 0.10f, charcoal, MatType.TRIM_DARK, layerBias = 0.28f)
                addPoly(
                    arrayOf(V3(cabTopW * 0.74f, lbY + 0.056f, cabTopZ + 0.03f), V3(-cabTopW * 0.74f, lbY + 0.056f, cabTopZ + 0.03f), V3(-cabTopW * 0.74f, lbY + 0.056f, cabTopZ + 0.09f), V3(cabTopW * 0.74f, lbY + 0.056f, cabTopZ + 0.09f)),
                    0xFFFEF08A.toInt(),
                    MatType.EMISSIVE,
                    layerBias = 0.30f
                )
                for (side in listOf(-1f, 1f)) {
                    val sx = side * 0.21f
                    addBox(sx - 0.16f, sx + 0.16f, -l + 0.14f, sp.cabRearY - 0.06f, sp.beltZ, sp.beltZ + 0.23f, deepRubber, MatType.TRIM_DARK, layerBias = 0.24f)
                    addBox(sx - 0.08f, sx + 0.08f, -l + 0.22f, sp.cabRearY - 0.14f, sp.beltZ + 0.21f, sp.beltZ + 0.25f, 0xFFF97316.toInt(), MatType.CHROME, layerBias = 0.26f)
                }
                addPoly(
                    arrayOf(V3(-0.22f, sp.roofRearY - 0.01f, cabTopZ - 0.02f), V3(0.22f, sp.roofRearY - 0.01f, cabTopZ - 0.02f), V3(0.22f, sp.roofRearY - 0.01f, cabTopZ + 0.03f), V3(-0.22f, sp.roofRearY - 0.01f, cabTopZ + 0.03f)),
                    0xFFF59E0B.toInt(),
                    MatType.EMISSIVE,
                    layerBias = 0.30f
                )
            }
            "classic" -> {
                addBox(-noseW * 0.90f, noseW * 0.90f, l, l + 0.085f, sp.groundZ + 0.03f, skirtTop + 0.05f, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.16f)
                addBox(-0.23f, 0.23f, -l - 0.14f, -l + 0.01f, sp.groundZ + 0.16f, sp.beltZ + 0.20f, deepRubber, MatType.TRIM_DARK, layerBias = 0.24f)
                addPoly(
                    arrayOf(V3(-0.12f, -l - 0.148f, sp.groundZ + 0.25f), V3(0.12f, -l - 0.148f, sp.groundZ + 0.25f), V3(0.12f, -l - 0.148f, sp.beltZ + 0.08f), V3(-0.12f, -l - 0.148f, sp.beltZ + 0.08f)),
                    0xFFF8FAFC.toInt(),
                    MatType.PORCELAIN,
                    layerBias = 0.26f
                )
            }
            "hyper" -> {
                for (i in 0..2) {
                    val ly = lerp(sp.cabRearY + 0.38f, -l + 0.24f, i / 2f)
                    addBox(-tailW * 0.54f, tailW * 0.54f, ly - 0.04f, ly + 0.04f, sp.beltZ + 0.035f, sp.beltZ + 0.068f, charcoal, MatType.TRIM_DARK, layerBias = 0.20f)
                }
                val wingY0 = -l - 0.02f
                val wingY1 = -l + 0.18f
                val wingZ0 = sp.beltZ + 0.18f
                val wingZ1 = sp.beltZ + 0.23f
                for (side in listOf(-1f, 1f)) {
                    val sx = side * tailW * 0.42f
                    addBox(sx - 0.025f, sx + 0.025f, wingY0 + 0.04f, wingY1 - 0.03f, sp.beltZ, wingZ0, charcoal, MatType.TRIM_DARK, layerBias = 0.24f)
                    val epX = side * tailW * 0.98f
                    addBox(epX - 0.022f, epX + 0.022f, wingY0 - 0.02f, wingY1 + 0.02f, wingZ0 - 0.05f, wingZ1 + 0.03f, body, MatType.PAINT, layerBias = 0.29f)
                }
                addBox(-tailW * 0.98f, tailW * 0.98f, wingY0, wingY1, wingZ0, wingZ1, charcoal, MatType.TRIM_DARK, layerBias = 0.28f)
                for (ex in listOf(-0.22f, -0.08f, 0.08f, 0.22f)) {
                    addBox(ex - 0.035f, ex + 0.035f, -l - 0.05f, -l + 0.01f, sp.groundZ + 0.02f, sp.groundZ + 0.08f, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.16f)
                }
            }
            "sport" -> {
                val wingY0 = -l + 0.02f
                val wingY1 = -l + 0.17f
                val wingZ0 = sp.beltZ + 0.13f
                val wingZ1 = sp.beltZ + 0.175f
                for (side in listOf(-1f, 1f)) {
                    val sx = side * tailW * 0.42f
                    addBox(sx - 0.025f, sx + 0.025f, wingY0 + 0.03f, wingY1 - 0.03f, sp.beltZ, wingZ0, charcoal, MatType.TRIM_DARK, layerBias = 0.22f)
                }
                addBox(-tailW * 0.92f, tailW * 0.92f, wingY0, wingY1, wingZ0, wingZ1, charcoal, MatType.TRIM_DARK, layerBias = 0.28f)
                for (side in listOf(-1f, 1f)) {
                    val ex = side * tailW * 0.44f
                    addBox(ex - 0.06f, ex + 0.06f, -l - 0.03f, -l + 0.02f, sp.groundZ + 0.01f, sp.groundZ + 0.08f, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.14f)
                }
            }
        }
    }

    /** Round 3D chrome-bezel roof safari spotlight facing forward (+Y). */
    private fun addRoundSpotlight3D(cx: Float, cy: Float, cz: Float, r: Float) {
        val segs = 12
        val depth = 0.075f
        val yBack = cy - depth * 0.6f
        val yFront = cy + depth * 0.4f
        // Metallic housing barrel
        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val x0 = cx + cos(a0) * r; val z0 = cz + sin(a0) * r
            val x1 = cx + cos(a1) * r; val z1 = cz + sin(a1) * r
            addPoly(
                arrayOf(V3(x0, yFront, z0), V3(x1, yFront, z1), V3(x1, yBack, z1), V3(x0, yBack, z0)),
                0xFF94A3B8.toInt(),
                MatType.CHROME,
                layerBias = 0.30f
            )
        }
        // Bright crystal lens facing forward (+Y)
        val lensFace = Array(segs) { i ->
            val a = (2.0 * PI * (segs - 1 - i) / segs).toFloat()
            V3(cx + cos(a) * r * 0.80f, yFront + 0.008f, cz + sin(a) * r * 0.80f)
        }
        addPoly(lensFace, 0xFFFEFCE8.toInt(), MatType.EMISSIVE, layerBias = 0.32f, strokeColor = 0xFFCBD5E1.toInt(), strokeScale = 0.02f)
        // Rear chrome cap (-Y)
        val backFace = Array(segs) { i ->
            val a = (2.0 * PI * i / segs).toFloat()
            V3(cx + cos(a) * r * 0.92f, yBack - 0.004f, cz + sin(a) * r * 0.92f)
        }
        addPoly(backFace, 0xFF475569.toInt(), MatType.TRIM_DARK, layerBias = 0.30f)
    }

    /** Sculpted curved charcoal fender wheel-arch flare framing off-road tires cleanly. */
    private fun addFenderFlare3D(cx: Float, cy: Float, r: Float, isRight: Boolean, color: Int) {
        val segs = 8
        val xIn = if (isRight) cx - 0.10f else cx + 0.10f
        val xOut = if (isRight) cx + 0.06f else cx - 0.06f
        val xMin = min(xIn, xOut)
        val xMax = max(xIn, xOut)
        val cz = r * 0.86f
        for (i in 0 until segs) {
            val a0 = (0.12 * PI + 0.76 * PI * i / segs).toFloat()
            val a1 = (0.12 * PI + 0.76 * PI * (i + 1) / segs).toFloat()
            val y0 = cy + cos(a0) * r; val z0 = cz + sin(a0) * r
            val y1 = cy + cos(a1) * r; val z1 = cz + sin(a1) * r
            addPoly(
                arrayOf(V3(xMin, y0, z0), V3(xMin, y1, z1), V3(xMax, y1, z1), V3(xMax, y0, z0)),
                color,
                MatType.TRIM_DARK,
                layerBias = 0.09f
            )
        }
    }

    /**
     * Futuristic Angular Wedge Electric 4x4 ("سايبر 4x4" — Cybertruck faceted armored exoskeleton).
     */
    private fun buildCyberTruck3D(body: Int) {
        val w = 0.54f
        val l = 1.14f
        val groundZ = 0.18f
        val beltZ = 0.56f
        val noseZ = 0.46f
        val peakY = 0.10f
        val peakZ = 0.95f
        val rearTopZ = 0.62f
        val cabTopW = w * 0.78f
        val darkTrim = 0xFF1E293B.toInt()

        for (wy in listOf(0.72f, -0.68f)) {
            addWheel3D(cx = w * 0.95f, cy = wy, r = 0.27f, width = 0.18f, isRight = true)
            addWheel3D(cx = -w * 0.95f, cy = wy, r = 0.27f, width = 0.18f, isRight = false)
        }

        val skirtTop = groundZ + 0.12f
        addFrustum(
            wBotF = w * 0.90f, wBotR = w * 0.94f,
            yBotF = l * 0.98f, yBotR = -l * 0.98f, zBot = groundZ,
            wTopF = w * 0.94f, wTopR = w * 0.98f,
            yTopF = l, yTopR = -l, zTop = skirtTop,
            topCol = darkTrim, sideCol = darkTrim, frontCol = darkTrim, backCol = darkTrim,
            matTop = MatType.TRIM_DARK, matSides = MatType.TRIM_DARK,
            includeTop = false, layerBias = 0.02f
        )

        val fBL = V3(-w * 0.94f, l, skirtTop)
        val fBR = V3(w * 0.94f, l, skirtTop)
        val rBL = V3(-w * 0.98f, -l, skirtTop)
        val rBR = V3(w * 0.98f, -l, skirtTop)

        val fTL = V3(-w * 0.90f, l * 0.98f, noseZ)
        val fTR = V3(w * 0.90f, l * 0.98f, noseZ)
        val mTL = V3(-w * 0.94f, peakY, beltZ)
        val mTR = V3(w * 0.94f, peakY, beltZ)
        val rTL = V3(-w * 0.94f, -l * 0.98f, rearTopZ)
        val rTR = V3(w * 0.94f, -l * 0.98f, rearTopZ)

        addPoly(arrayOf(fBR, fBL, fTL, fTR), shiftLightness(body, -0.04f), MatType.CHROME, layerBias = 0.06f)
        addPoly(arrayOf(rBL, rBR, rTR, rTL), shiftLightness(body, -0.08f), MatType.CHROME, layerBias = 0.07f)
        addPoly(arrayOf(rBR, fBR, fTR, mTR, rTR), body, MatType.CHROME, layerBias = 0.06f)
        addPoly(arrayOf(fBL, rBL, rTL, mTL, fTL), body, MatType.CHROME, layerBias = 0.06f)

        val pFL = V3(-cabTopW, peakY + 0.06f, peakZ)
        val pFR = V3(cabTopW, peakY + 0.06f, peakZ)
        val pRL = V3(-cabTopW, peakY - 0.14f, peakZ)
        val pRR = V3(cabTopW, peakY - 0.14f, peakZ)
        addPoly(arrayOf(pRL, pRR, pFR, pFL), 0xFF38BDF8.toInt(), MatType.GLASS, layerBias = 0.18f)

        val wsSplitY = 0.68f
        val wsSplitZ = lerp(noseZ, peakZ, 0.34f)
        val wsL = V3(-w * 0.88f, wsSplitY, wsSplitZ)
        val wsR = V3(w * 0.88f, wsSplitY, wsSplitZ)
        addPoly(arrayOf(wsL, wsR, fTR, fTL), shiftLightness(body, 0.06f), MatType.CHROME, layerBias = 0.10f)
        addPoly(arrayOf(pFL, pFR, wsR, wsL), 0xFF38BDF8.toInt(), MatType.GLASS, layerBias = 0.15f)

        val bedTopY = -0.34f
        val bedTopZ = lerp(peakZ, rearTopZ, 0.42f)
        val btL = V3(-w * 0.86f, bedTopY, bedTopZ)
        val btR = V3(w * 0.86f, bedTopY, bedTopZ)
        addPoly(arrayOf(btL, btR, pRR, pRL), 0xFF38BDF8.toInt(), MatType.GLASS, layerBias = 0.15f)
        addPoly(arrayOf(rTL, rTR, btR, btL), darkTrim, MatType.TRIM_DARK, layerBias = 0.14f)

        addPoly(arrayOf(mTR, wsR, pFR, pRR, btR), 0xFF38BDF8.toInt(), MatType.GLASS, layerBias = 0.15f)
        addPoly(arrayOf(wsL, mTL, btL, pRL, pFL), 0xFF38BDF8.toInt(), MatType.GLASS, layerBias = 0.15f)

        val frontY = l + 0.012f
        addPoly(
            arrayOf(V3(w * 0.88f, frontY, noseZ - 0.07f), V3(-w * 0.88f, frontY, noseZ - 0.07f), V3(-w * 0.88f, frontY, noseZ - 0.015f), V3(w * 0.88f, frontY, noseZ - 0.015f)),
            0xFFFFFFFF.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.18f
        )
        addPoly(
            arrayOf(V3(-w * 0.86f, l * 0.92f, noseZ + 0.02f), V3(w * 0.86f, l * 0.92f, noseZ + 0.02f), V3(w * 0.88f, l * 0.98f, noseZ + 0.01f), V3(-w * 0.88f, l * 0.98f, noseZ + 0.01f)),
            0xFFFEF9C3.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.19f
        )

        val rearY = -l - 0.012f
        val barW = w * 0.92f
        addPoly(
            arrayOf(V3(-barW, rearY, rearTopZ - 0.08f), V3(barW, rearY, rearTopZ - 0.08f), V3(barW, rearY, rearTopZ - 0.015f), V3(-barW, rearY, rearTopZ - 0.015f)),
            0xFFEF4444.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.18f
        )
        addPoly(
            arrayOf(V3(-barW * 0.92f, rearY - 0.005f, rearTopZ - 0.058f), V3(barW * 0.92f, rearY - 0.005f, rearTopZ - 0.058f), V3(barW * 0.92f, rearY - 0.005f, rearTopZ - 0.036f), V3(-barW * 0.92f, rearY - 0.005f, rearTopZ - 0.036f)),
            0xFFFECACA.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.20f
        )
        addPoly(
            arrayOf(V3(-barW * 0.90f, -l * 0.98f, rearTopZ + 0.015f), V3(barW * 0.90f, -l * 0.98f, rearTopZ + 0.015f), V3(barW * 0.90f, -l * 0.92f, rearTopZ + 0.015f), V3(-barW * 0.90f, -l * 0.92f, rearTopZ + 0.015f)),
            0xFFEF4444.toInt(),
            MatType.EMISSIVE,
            layerBias = 0.19f
        )
    }

    private fun buildPickupCargoBed3D(
        sp: VehicleSpec,
        body: Int,
        frontW: Float,
        rearW: Float,
        rearY: Float,
        isSafari: Boolean
    ) {
        val bedFrontY = sp.cabRearY - 0.01f
        val bedRearY = -rearY
        val wallThick = 0.085f
        val bedFloorZ = sp.beltZ - 0.15f
        val topZ = sp.beltZ + 0.035f
        val charcoal = 0xFF1F2937.toInt()

        val inFW = frontW - wallThick
        val inRW = rearW - wallThick
        addPoly(
            arrayOf(V3(-inRW, bedRearY + wallThick, bedFloorZ), V3(inRW, bedRearY + wallThick, bedFloorZ), V3(inFW, bedFrontY, bedFloorZ), V3(-inFW, bedFrontY, bedFloorZ)),
            0xFF1A2230.toInt(),
            MatType.TRIM_DARK,
            layerBias = 0.09f
        )
        addPoly(
            arrayOf(V3(inFW, bedFrontY, bedFloorZ), V3(inRW, bedRearY + wallThick, bedFloorZ), V3(inRW, bedRearY + wallThick, topZ), V3(inFW, bedFrontY, topZ)),
            0xFF283446.toInt(), MatType.TRIM_DARK, layerBias = 0.10f
        )
        addPoly(
            arrayOf(V3(-inRW, bedRearY + wallThick, bedFloorZ), V3(-inFW, bedFrontY, bedFloorZ), V3(-inFW, bedFrontY, topZ), V3(-inRW, bedRearY + wallThick, topZ)),
            0xFF283446.toInt(), MatType.TRIM_DARK, layerBias = 0.10f
        )
        addPoly(
            arrayOf(V3(-rearW, bedRearY, topZ), V3(-inRW, bedRearY, topZ), V3(-inFW, bedFrontY, topZ), V3(-frontW, bedFrontY, topZ)),
            shiftLightness(body, 0.04f), MatType.PAINT, layerBias = 0.11f
        )
        addPoly(
            arrayOf(V3(inRW, bedRearY, topZ), V3(rearW, bedRearY, topZ), V3(frontW, bedFrontY, topZ), V3(inFW, bedFrontY, topZ)),
            shiftLightness(body, 0.04f), MatType.PAINT, layerBias = 0.11f
        )
        addPoly(
            arrayOf(V3(-rearW, bedRearY, topZ), V3(rearW, bedRearY, topZ), V3(inRW, bedRearY + wallThick, topZ), V3(-inRW, bedRearY + wallThick, topZ)),
            shiftLightness(body, 0.03f), MatType.PAINT, layerBias = 0.11f
        )

        // Matte-Black Sport Roll Bar (Safari Pickup) or Chrome Roll Bar (Classic Shas Pickup)
        val rbCol = if (isSafari) charcoal else 0xFFE2E8F0.toInt()
        val rbMat = if (isSafari) MatType.TRIM_DARK else MatType.CHROME
        val rbY = bedFrontY - 0.05f
        val rbTopZ = sp.roofZ + (if (isSafari) 0.03f else -0.02f)
        addBox(-inFW, inFW, rbY - 0.036f, rbY + 0.036f, rbTopZ - 0.06f, rbTopZ, rbCol, rbMat, layerBias = 0.25f)
        for (side in listOf(-1f, 1f)) {
            val sx = side * (inFW - 0.025f)
            // Vertical main hoops
            addBox(sx - 0.034f, sx + 0.034f, rbY - 0.036f, rbY + 0.036f, topZ - 0.02f, rbTopZ - 0.03f, rbCol, rbMat, layerBias = 0.24f)
            // Angled sport chase brace sloping back onto bed rails (Photo 1 center hero signature!)
            if (isSafari) {
                val braceRearY = bedRearY + 0.26f
                val t0 = V3(sx - 0.028f, rbY, rbTopZ - 0.05f)
                val t1 = V3(sx + 0.028f, rbY, rbTopZ - 0.05f)
                val b0 = V3(sx - 0.028f, braceRearY, topZ + 0.01f)
                val b1 = V3(sx + 0.028f, braceRearY, topZ + 0.01f)
                val b2 = V3(sx + 0.028f, braceRearY + 0.08f, topZ + 0.01f)
                val b3 = V3(sx - 0.028f, braceRearY + 0.08f, topZ + 0.01f)
                addPoly(arrayOf(b0, b1, t1, t0), rbCol, rbMat, layerBias = 0.23f, doubleSided = true)
                addPoly(arrayOf(b1, b2, t1), rbCol, rbMat, layerBias = 0.23f, doubleSided = true)
                addPoly(arrayOf(b3, b0, t0), rbCol, rbMat, layerBias = 0.23f, doubleSided = true)
            }
        }

        if (!isSafari) {
            addBox(-0.20f, 0.20f, bedRearY + 0.16f, bedRearY + 0.56f, bedFloorZ, bedFloorZ + 0.13f, 0xFF141B26.toInt(), MatType.TRIM_DARK, layerBias = 0.12f)
        }
    }

    // ---- 3D Geometric Building Blocks ----

    /** Smooth 16-segment chunky rubber wheel + bright concave metallic silver alloy rim + chrome hubcap! */
    private fun addWheel3D(cx: Float, cy: Float, r: Float, width: Float, isRight: Boolean) {
        val segs = 16
        val cz = r
        val xIn = if (isRight) cx - width * 0.5f else cx + width * 0.5f
        val xOut = if (isRight) cx + width * 0.5f else cx - width * 0.5f
        val xMin = min(xIn, xOut)
        val xMax = max(xIn, xOut)
        val tireCol = 0xFF232B38.toInt()

        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val y0 = cy + cos(a0) * r; val z0 = cz + sin(a0) * r
            val y1 = cy + cos(a1) * r; val z1 = cz + sin(a1) * r
            addPoly(
                arrayOf(V3(xMin, y0, z0), V3(xMin, y1, z1), V3(xMax, y1, z1), V3(xMax, y0, z0)),
                tireCol,
                MatType.TRIM_DARK,
                layerBias = -0.02f
            )
        }

        // Smooth rubber sidewall disc
        val outerFace = Array(segs) { i ->
            val idx = if (isRight) i else (segs - 1 - i)
            val a = (2.0 * PI * idx / segs).toFloat()
            V3(xOut, cy + cos(a) * r, cz + sin(a) * r)
        }
        addPoly(outerFace, 0xFF283140.toInt(), MatType.TRIM_DARK, layerBias = 0.01f)

        // Bright silver alloy rim outer ring
        val rimR = r * 0.62f
        val rimX = xOut + (if (isRight) 0.008f else -0.008f)
        val rimFace = Array(segs) { i ->
            val idx = if (isRight) i else (segs - 1 - i)
            val a = (2.0 * PI * idx / segs).toFloat()
            V3(rimX, cy + cos(a) * rimR, cz + sin(a) * rimR)
        }
        addPoly(rimFace, 0xFFE2E8F0.toInt(), MatType.CHROME, layerBias = 0.03f)

        // Recessed metallic inner dish + bright center hubcap
        val dishR = r * 0.44f
        val dishX = xOut + (if (isRight) 0.013f else -0.013f)
        val dishFace = Array(segs) { i ->
            val idx = if (isRight) i else (segs - 1 - i)
            val a = (2.0 * PI * idx / segs).toFloat()
            V3(dishX, cy + cos(a) * dishR, cz + sin(a) * dishR)
        }
        addPoly(dishFace, 0xFFB8C4D4.toInt(), MatType.CHROME, layerBias = 0.04f)

        val hubR = r * 0.18f
        val hubX = xOut + (if (isRight) 0.018f else -0.018f)
        val hubFace = Array(8) { i ->
            val idx = if (isRight) i else (7 - i)
            val a = (2.0 * PI * idx / 8).toFloat()
            V3(hubX, cy + cos(a) * hubR, cz + sin(a) * hubR)
        }
        addPoly(hubFace, 0xFFF8FAFC.toInt(), MatType.PORCELAIN, layerBias = 0.05f)
    }

    private fun addInsetGlassQuad(
        v0: V3, v1: V3, v2: V3, v3: V3,
        insetU: Float, insetV: Float, popOut: Float, layerBias: Float
    ) {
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
        addPoly(arrayOf(g0, g1, g2, g3), 0xFF38BDF8.toInt(), MatType.GLASS, layerBias = layerBias)
    }

    private fun addBox(
        x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float,
        color: Int, mat: MatType, layerBias: Float
    ) {
        val b0 = V3(x0, y0, z0); val b1 = V3(x1, y0, z0); val b2 = V3(x1, y1, z0); val b3 = V3(x0, y1, z0)
        val t0 = V3(x0, y0, z1); val t1 = V3(x1, y0, z1); val t2 = V3(x1, y1, z1); val t3 = V3(x0, y1, z1)
        addPoly(arrayOf(t0, t1, t2, t3), color, mat, layerBias)
        addPoly(arrayOf(b0, b1, t1, t0), color, mat, layerBias)
        addPoly(arrayOf(b2, b3, t3, t2), color, mat, layerBias)
        addPoly(arrayOf(b1, b2, t2, t1), color, mat, layerBias)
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
        hsl[2] = (hsl[2] + delta).coerceIn(0.04f, 0.98f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
