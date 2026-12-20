package com.example.sayarati.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

data class CarModelDef(
    val id: String,
    val name: String,
    val kind: String,
    val len: Float,
    val wid: Float,
    val hood: Float,
    val cab: Float
)

data class PinShapeDef(
    val id: String,
    val name: String,
    val symbol: String,
    val colorInt: Int
)

object MapBitmaps {
    val carModels = listOf(
        CarModelDef("arrow", "سهم 3D", "arrow", 132f, 108f, 0f, 0f),
        CarModelDef("puck", "مؤشر دائري", "puck", 128f, 128f, 0f, 0f),
        CarModelDef("suv", "جيب فاخر", "suv", 156f, 84f, 0.21f, 0.57f),
        CarModelDef("x4", "جيب برّي 4x4", "x4", 162f, 90f, 0.19f, 0.59f),
        CarModelDef("pickup", "بكب / شاص", "pickup", 176f, 82f, 0.20f, 0.30f),
        CarModelDef("sedan", "سيدان", "sedan", 158f, 74f, 0.23f, 0.42f),
        CarModelDef("sport", "سبورت كوبيه", "sport", 156f, 82f, 0.33f, 0.33f),
        CarModelDef("small", "مدمجة", "small", 122f, 68f, 0.19f, 0.54f)
    )

    val carColorPresets = listOf(
        "auto" to "تلقائي",
        "#2563EB" to "أزرق",
        "#38BDF8" to "سماوي",
        "#14B8A6" to "تركوازي",
        "#22C55E" to "أخضر",
        "#A3E635" to "ليموني",
        "#FACC15" to "أصفر",
        "#F97316" to "برتقالي",
        "#EF4444" to "أحمر",
        "#EC4899" to "وردي",
        "#8B5CF6" to "بنفسجي",
        "#92400E" to "بني",
        "#D2B48C" to "رملي",
        "#B8860B" to "ذهبي",
        "#F5F5F5" to "أبيض",
        "#9CA3AF" to "فضي",
        "#4B5563" to "رمادي",
        "#111827" to "أسود"
    )

    val pinShapes = listOf(
        PinShapeDef("pin", "دبوس", "📍", 0xFFF97316.toInt()),
        PinShapeDef("tent", "مخيم", "⛺", 0xFF0F766E.toInt()),
        PinShapeDef("house", "بيت", "🏠", 0xFF2563EB.toInt()),
        PinShapeDef("office", "شركة", "🏢", 0xFF475569.toInt()),
        PinShapeDef("fire", "مشب / نار", "🔥", 0xFFDC2626.toInt()),
        PinShapeDef("flag", "علم", "🚩", 0xFF9333EA.toInt()),
        PinShapeDef("star", "نجمة", "⭐", 0xFFCA8A04.toInt()),
        PinShapeDef("water", "بئر / ماء", "💧", 0xFF0284C7.toInt()),
        PinShapeDef("tree", "روضة", "🌳", 0xFF15803D.toInt()),
        PinShapeDef("parking", "موقف", "P", 0xFF1D4ED8.toInt())
    )

    fun carModelById(id: String): CarModelDef = carModels.firstOrNull { it.id == id } ?: carModels.first()
    fun pinShapeById(id: String?): PinShapeDef = pinShapes.firstOrNull { it.id == id } ?: pinShapes.first()

    private fun shiftLightness(color: Int, delta: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        hsl[2] = (hsl[2] + delta).coerceIn(0.04f, 0.97f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun renderCar(modelId: String, hexColor: String, autoHex: String, showCone: Boolean, scale: Float = 1.5f): Bitmap {
        val m = carModelById(modelId)
        val body = runCatching { Color.parseColor(if (hexColor == "auto") autoHex else hexColor) }.getOrDefault(0xFF2563EB.toInt())
        val s = 280f
        val sizePx = (s * scale).toInt()
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        val cx = s / 2f
        val cy = s / 2f

        when (m.kind) {
            "arrow" -> drawProNavArrow(c, cx, cy, body, showCone)
            "puck" -> drawProNavPuck(c, cx, cy, body, showCone)
            else -> drawProVehicle(c, cx, cy, m, body, showCone)
        }
        return bmp
    }

    /**
     * Pro split-facet 3D navigation arrow (sleek sunlit left facet + deep shaded right facet,
     * crisp white rim, grounded ambient shadow, and subtle center ridge gleam).
     */
    private fun drawProNavArrow(c: Canvas, cx: Float, cy: Float, body: Int, showCone: Boolean) {
        if (showCone) drawCone(c, cx, cy - 58f, body)

        val tipY = cy - 72f
        val wingY = cy + 62f
        val wingX = 58f
        val notchY = cy + 32f

        // Soft ambient ground shadow
        val shadowPath = Path().apply {
            moveTo(cx, tipY + 12f)
            lineTo(cx + wingX + 4f, wingY + 11f)
            lineTo(cx, notchY + 11f)
            lineTo(cx - wingX - 4f, wingY + 11f)
            close()
        }
        c.drawPath(shadowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x38050C1A
            style = Paint.Style.FILL
        })

        // Full arrow silhouette for crisp white outer halo
        val full = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx + wingX, wingY)
            lineTo(cx, notchY)
            lineTo(cx - wingX, wingY)
            close()
        }
        c.drawPath(full, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 11f
            color = 0xF7FFFFFF.toInt()
        })

        // Left lit 3D facet
        val leftFacet = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx, notchY)
            lineTo(cx - wingX, wingY)
            close()
        }
        c.drawPath(leftFacet, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - wingX, wingY, cx, tipY,
                intArrayOf(shiftLightness(body, 0.10f), shiftLightness(body, 0.24f)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Right deeper 3D facet
        val rightFacet = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx + wingX, wingY)
            lineTo(cx, notchY)
            close()
        }
        c.drawPath(rightFacet, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, tipY, cx + wingX, wingY,
                intArrayOf(shiftLightness(body, -0.04f), shiftLightness(body, -0.24f)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Subtle luminous specular spine ridge down the center
        c.drawLine(cx, tipY + 6f, cx, notchY - 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x80FFFFFF.toInt()
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
        })
    }

    /**
     * Pro circular navigation puck (crisp white medallion disc + subtle silver bezel +
     * glowing directional chevron inside + grounded drop shadow).
     */
    private fun drawProNavPuck(c: Canvas, cx: Float, cy: Float, body: Int, showCone: Boolean) {
        if (showCone) drawCone(c, cx, cy - 52f, body)

        val outerR = 58f
        // Ground shadow
        c.drawCircle(cx, cy + 7f, outerR + 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy + 7f, outerR + 8f,
                intArrayOf(0x4D050C1A, 0x1F050C1A, 0x00050C1A),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Crisp white disc with subtle metallic sheen
        c.drawCircle(cx, cy, outerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFF1F5F9.toInt()),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // Refined accent ring border
        c.drawCircle(cx, cy, outerR - 1.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = withAlpha(body, 0.32f)
        })

        // Directional chevron inside disc
        val chevLeft = Path().apply {
            moveTo(cx, cy - 36f)
            lineTo(cx, cy + 16f)
            lineTo(cx - 32f, cy + 32f)
            close()
        }
        val chevRight = Path().apply {
            moveTo(cx, cy - 36f)
            lineTo(cx + 32f, cy + 32f)
            lineTo(cx, cy + 16f)
            close()
        }
        c.drawPath(chevLeft, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shiftLightness(body, 0.14f)
        })
        c.drawPath(chevRight, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shiftLightness(body, -0.14f)
        })
        c.drawLine(cx, cy - 32f, cx, cy + 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x70FFFFFF.toInt()
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
        })
    }

    /**
     * Studio-shaded top-down automotive renderer for SUV, 4x4, Pickup, Sedan, Sport, Compact.
     */
    private fun drawProVehicle(c: Canvas, cx: Float, cy: Float, m: CarModelDef, body: Int, showCone: Boolean) {
        val l = m.len
        val w = m.wid
        val top = cy - l / 2f
        val bottom = cy + l / 2f
        val cornerR = when (m.kind) {
            "sedan" -> w * 0.34f
            "small" -> w * 0.38f
            "sport" -> w * 0.32f
            "suv" -> w * 0.22f
            "x4" -> w * 0.15f
            "pickup" -> w * 0.17f
            else -> w * 0.26f
        }

        if (showCone) drawCone(c, cx, top - 2f, body)

        // 1. Soft grounded under-chassis ambient shadow
        val shadowRect = RectF(cx - w * 0.56f, top + 6f, cx + w * 0.56f, bottom + 10f)
        c.drawRoundRect(shadowRect, cornerR + 4f, cornerR + 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x45040A14
        })

        // 2. Sculpted tires (chunkier treaded look on x4 & pickup)
        val rugged = m.kind in setOf("x4", "pickup")
        val bigTire = rugged || m.kind == "suv"
        val tireW = if (rugged) 14f else if (bigTire) 11f else 9f
        val tireH = if (rugged) 30f else if (bigTire) 26f else 22f
        val tirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111827.toInt() }
        val tireHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF334155.toInt() }
        for (dy in listOf(-l * 0.29f, l * 0.29f)) {
            for (side in listOf(-1f, 1f)) {
                val wx = cx + side * (w / 2f - 0.5f)
                val wy = cy + dy
                val tr = RectF(wx - tireW / 2f, wy - tireH / 2f, wx + tireW / 2f, wy + tireH / 2f)
                c.drawRoundRect(tr, 4f, 4f, tirePaint)
                c.drawRoundRect(RectF(tr.left + 2f, tr.top + 3f, tr.right - 2f, tr.bottom - 3f), 2f, 2f, tireHighlight)
            }
        }

        // 3. Side wing mirrors
        val mirrorY = top + l * (m.hood + 0.055f)
        val mirrorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, -0.10f) }
        val mirrorStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = 0xE6FFFFFF.toInt()
        }
        for (side in listOf(-1f, 1f)) {
            val mx = cx + side * (w / 2f + 5.5f)
            val mRect = RectF(mx - 5.5f, mirrorY - 3.8f, mx + 5.5f, mirrorY + 3.8f)
            c.drawRoundRect(mRect, 3f, 3f, mirrorStroke)
            c.drawRoundRect(mRect, 3f, 3f, mirrorPaint)
        }

        // 4. Rugged front steel bullbar on 4x4
        if (m.kind == "x4") {
            val bullRect = RectF(cx - w * 0.40f, top - 6f, cx + w * 0.40f, top + 3f)
            c.drawRoundRect(bullRect, 3.5f, 3.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F2937.toInt() })
            c.drawRoundRect(
                RectF(cx - w * 0.28f, top - 7.5f, cx + w * 0.28f, top - 2.5f),
                2f, 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF475569.toInt() }
            )
        }

        // 5. Rear-mounted spare tire on 4x4 tailgate
        if (m.kind == "x4") {
            val spareRect = RectF(cx - 15f, bottom - 3f, cx + 15f, bottom + 9f)
            c.drawRoundRect(spareRect, 4.5f, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F172A.toInt() })
            c.drawRoundRect(
                RectF(cx - 10f, bottom - 1f, cx + 10f, bottom + 7f),
                3f, 3f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, -0.15f) }
            )
        }

        // 6. Main sculpted vehicle body with crisp white map-contrast contour
        val bodyRect = RectF(cx - w / 2f, top, cx + w / 2f, bottom)
        c.drawRoundRect(bodyRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
            color = 0xF2FFFFFF.toInt()
        })

        // Multi-stop studio metallic body paint gradient
        c.drawRoundRect(bodyRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - w / 2f, cy, cx + w / 2f, cy,
                intArrayOf(
                    shiftLightness(body, -0.22f),
                    shiftLightness(body, 0.16f),
                    shiftLightness(body, 0.24f),
                    body,
                    shiftLightness(body, -0.26f)
                ),
                floatArrayOf(0f, 0.22f, 0.42f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Subtle longitudinal body highlight & fender crease lines
        val creasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = withAlpha(shiftLightness(body, 0.34f), 0.50f)
        }
        val cabTop = top + l * m.hood
        val cabH = l * m.cab
        val hoodEnd = cabTop - 3f
        // Sculpted twin hood power-dome lines
        c.drawLine(cx - w * 0.21f, top + 11f, cx - w * 0.26f, hoodEnd, creasePaint)
        c.drawLine(cx + w * 0.21f, top + 11f, cx + w * 0.26f, hoodEnd, creasePaint)

        // Hood vents for Sport & 4x4
        if (m.kind == "sport" || m.kind == "x4") {
            val ventPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x990F172A.toInt() }
            val vy = top + l * 0.11f
            c.drawRoundRect(RectF(cx - w * 0.15f, vy, cx - w * 0.04f, vy + 10f), 2f, 2f, ventPaint)
            c.drawRoundRect(RectF(cx + w * 0.04f, vy, cx + w * 0.15f, vy + 10f), 2f, 2f, ventPaint)
        }

        // 7. Pickup textured cargo bed + chrome roll-bar + tucked spare
        if (m.kind == "pickup") {
            val bedTop = cabTop + cabH + 3f
            val bedBottom = bottom - 7f
            val bedRect = RectF(cx - w * 0.40f, bedTop, cx + w * 0.40f, bedBottom)
            c.drawRoundRect(bedRect, 4.5f, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx - w * 0.40f, bedTop, cx + w * 0.40f, bedTop,
                    intArrayOf(0xFF111827.toInt(), 0xFF1F2937.toInt(), 0xFF111827.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            })
            // Bed floor ribs
            val ribPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x55334155
                strokeWidth = 1.6f
            }
            for (rx in listOf(-0.24f, -0.12f, 0f, 0.12f, 0.24f)) {
                c.drawLine(cx + w * rx, bedTop + 5f, cx + w * rx, bedBottom - 4f, ribPaint)
            }
            // Steel roll bar right behind the cab
            c.drawRoundRect(
                RectF(cx - w * 0.41f, bedTop - 1f, cx + w * 0.41f, bedTop + 5.5f),
                2.5f, 2.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCBD5E1.toInt() }
            )
            // Tucked spare wheel in pickup bed
            c.drawCircle(cx, bedBottom - 15f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090D14.toInt() })
            c.drawCircle(cx, bedBottom - 15f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF64748B.toInt() })
        }

        // 8. Curved smoked glass cabin canopy + realistic diagonal glass reflection
        val glassRect = RectF(cx - w * 0.40f, cabTop, cx + w * 0.40f, cabTop + cabH)
        val glassR = w * 0.18f
        c.drawRoundRect(glassRect, glassR, glassR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cabTop, cx, cabTop + cabH,
                intArrayOf(0xFF1E3A5F.toInt(), 0xFF0F172A.toInt(), 0xFF172554.toInt()),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // Specular windshield reflection strip
        val glare = Path().apply {
            moveTo(cx - w * 0.30f, cabTop + 4f)
            lineTo(cx + w * 0.24f, cabTop + 4f)
            lineTo(cx + w * 0.16f, cabTop + cabH * 0.22f)
            lineTo(cx - w * 0.34f, cabTop + cabH * 0.22f)
            close()
        }
        c.drawPath(glare, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cabTop + 4f, cx, cabTop + cabH * 0.22f,
                intArrayOf(0x52FFFFFF, 0x05FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 9. Sculpted roof panel + panoramic sunroof / roof rails
        val roofTop = cabTop + cabH * when (m.kind) {
            "sport" -> 0.33f
            "pickup" -> 0.28f
            else -> 0.24f
        }
        val roofH = cabH * when (m.kind) {
            "sport" -> 0.38f
            "suv", "x4" -> 0.59f
            "pickup" -> 0.56f
            else -> 0.48f
        }
        val roofRect = RectF(cx - w * 0.34f, roofTop, cx + w * 0.34f, roofTop + roofH)
        c.drawRoundRect(roofRect, w * 0.10f, w * 0.10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - w * 0.34f, roofTop, cx + w * 0.34f, roofTop,
                intArrayOf(shiftLightness(body, 0.04f), shiftLightness(body, 0.18f), shiftLightness(body, -0.06f)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Panoramic glass sunroof on Luxury SUV & Sedan
        if (m.kind == "suv" || m.kind == "sedan") {
            val sunRect = RectF(
                cx - w * 0.23f,
                roofTop + roofH * 0.14f,
                cx + w * 0.23f,
                roofTop + roofH * 0.62f
            )
            c.drawRoundRect(sunRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0F172A.toInt() })
        }

        // Silver roof luggage rails on SUV & rugged rack crossbars on 4x4
        if (m.kind == "suv" || m.kind == "x4") {
            val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (m.kind == "x4") 0xFF334155.toInt() else 0xFFE2E8F0.toInt()
                strokeWidth = if (m.kind == "x4") 3.2f else 2.6f
                strokeCap = Paint.Cap.ROUND
            }
            c.drawLine(cx - w * 0.29f, roofTop + 5f, cx - w * 0.29f, roofTop + roofH - 5f, railPaint)
            c.drawLine(cx + w * 0.29f, roofTop + 5f, cx + w * 0.29f, roofTop + roofH - 5f, railPaint)
            if (m.kind == "x4") {
                for (f in listOf(0.22f, 0.50f, 0.78f)) {
                    val ry = roofTop + roofH * f
                    c.drawLine(cx - w * 0.29f, ry, cx + w * 0.29f, ry, railPaint)
                }
            }
        }

        // Rear sport wing on Sport Coupe
        if (m.kind == "sport") {
            c.drawRoundRect(
                RectF(cx - w * 0.44f, bottom - 12f, cx + w * 0.44f, bottom - 5f),
                2.5f, 2.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F172A.toInt() }
            )
        }

        // 10. Crystal LED Headlights with subtle warm forward glow
        val headGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x45FEF08A }
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFBEB.toInt() }
        val drlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFDE047.toInt() }
        val hy = top + if (m.kind == "x4") 7.5f else 6.5f
        for (side in listOf(-1f, 1f)) {
            val hx = cx + side * w * 0.28f
            // Subtle headlight beam halo
            c.drawOval(RectF(hx - 11f, hy - 12f, hx + 11f, hy + 4f), headGlowPaint)
            c.drawRoundRect(RectF(hx - 8f, hy - 2.6f, hx + 8f, hy + 2.8f), 2.5f, 2.5f, headPaint)
            if (m.kind == "x4" || m.kind == "suv") {
                c.drawCircle(hx + side * 6.5f, hy + 1f, 2.2f, drlPaint)
            }
        }

        // 11. Modern Crimson LED Taillights (full-width lightbar on SUV & Sedan!)
        val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEF4444.toInt() }
        val tailCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFCA5A5.toInt() }
        val ty = bottom - 4.8f
        if (m.kind == "suv" || m.kind == "sedan") {
            c.drawRoundRect(RectF(cx - w * 0.36f, ty - 2.3f, cx + w * 0.36f, ty + 2.3f), 2.2f, 2.2f, tailPaint)
            c.drawRoundRect(RectF(cx - w * 0.30f, ty - 1.0f, cx + w * 0.30f, ty + 1.0f), 1f, 1f, tailCorePaint)
        } else {
            for (side in listOf(-1f, 1f)) {
                val tx = cx + side * w * 0.28f
                c.drawRoundRect(RectF(tx - 8f, ty - 2.4f, tx + 8f, ty + 2.4f), 2f, 2f, tailPaint)
                c.drawRoundRect(RectF(tx - 4.5f, ty - 1.0f, tx + 4.5f, ty + 1.0f), 1f, 1f, tailCorePaint)
            }
        }
    }

    /** Sleek soft radial heading beam aligned with the 3D road plane (no harsh flat top cut-off). */
    private fun drawCone(c: Canvas, cx: Float, frontY: Float, body: Int) {
        val radius = (frontY - 6f).coerceAtLeast(48f)
        val arcRect = RectF(cx - radius, frontY - radius, cx + radius, frontY + radius)
        val path = Path().apply {
            moveTo(cx, frontY)
            arcTo(arcRect, -124f, 68f)
            close()
        }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, frontY, radius,
                intArrayOf(withAlpha(body, 0.58f), withAlpha(body, 0.24f), withAlpha(body, 0f)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        })
    }

    fun renderPin(shapeId: String?): Bitmap {
        val s = pinShapeById(shapeId)
        val w = 96; val h = 108
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = 48f; val cy = 44f

        // Tail
        val tail = Path().apply {
            moveTo(cx - 17f, cy + 28f)
            lineTo(cx + 17f, cy + 28f)
            lineTo(cx, h - 4f)
            close()
        }
        c.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val tailIn = Path().apply {
            moveTo(cx - 11f, cy + 29f)
            lineTo(cx + 11f, cy + 29f)
            lineTo(cx, h - 11f)
            close()
        }
        c.drawPath(tailIn, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colorInt })

        // Circle badge
        c.drawCircle(cx, cy, 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(cx, cy, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colorInt })

        if (s.id == "tent") {
            val tent = Path().apply {
                moveTo(cx, cy - 18f); lineTo(cx + 20f, cy + 15f); lineTo(cx - 20f, cy + 15f); close()
            }
            c.drawPath(tent, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            val door = Path().apply {
                moveTo(cx, cy - 2f); lineTo(cx + 7f, cy + 15f); lineTo(cx - 7f, cy + 15f); close()
            }
            c.drawPath(door, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colorInt })
        } else {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            c.drawText(s.symbol, cx, cy + 13f, tp)
        }
        return bmp
    }

    fun renderTower(colorHex: String, label: String, withLabel: Boolean): Bitmap {
        val color = runCatching { Color.parseColor(colorHex) }.getOrDefault(0xFFF97316.toInt())
        val w = 240; val h = 176
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = 60f

        // 1. Dark outer contrast shadow halo (makes marker pop on bright sand & bright maps)
        c.drawCircle(cx, cy + 2f, 45f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0xD9050911.toInt()
        })
        // 2. Crisp thick pure-white ring (makes marker pop unmistakably on Google Satellite & Night maps)
        c.drawCircle(cx, cy, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
        })
        // 3. Vivid operator-colored core circle
        c.drawCircle(cx, cy, 34.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
        })
        // Subtle glossy top highlight inside core
        c.drawArc(
            RectF(cx - 32f, cy - 32f, cx + 32f, cy + 32f),
            200f, 140f, false,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = 0x55FFFFFF
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
                strokeCap = Paint.Cap.ROUND
            }
        )

        fun stroke(col: Int, wd: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = col
            style = Paint.Style.STROKE
            strokeWidth = wd
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // 4. Bold white lattice antenna mast centered inside the radar badge
        val apex = cy - 17f
        val baseY = cy + 20f
        val half = 12.5f
        val mast = Path().apply {
            moveTo(cx, apex); lineTo(cx - half, baseY)
            moveTo(cx, apex); lineTo(cx + half, baseY)
            moveTo(cx - half * 0.58f, cy + 3f); lineTo(cx + half * 0.58f, cy + 3f)
            moveTo(cx - half * 0.85f, cy + 13f); lineTo(cx + half * 0.85f, cy + 13f)
        }
        c.drawPath(mast, stroke(0x99050911.toInt(), 6.5f))
        c.drawPath(mast, stroke(Color.WHITE, 4.0f))

        // 5. Glowing signal waves left & right
        for (r in listOf(10f, 17.5f)) {
            val oval = RectF(cx - r, apex - r + 2f, cx + r, apex + r + 2f)
            c.drawArc(oval, -36f, 72f, false, stroke(Color.WHITE, 3.4f))
            c.drawArc(oval, 144f, 72f, false, stroke(Color.WHITE, 3.4f))
        }
        // Bright apex beacon dot
        c.drawCircle(cx, apex + 1f, 5.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFEF08A.toInt() })
        c.drawCircle(cx, apex + 1f, 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })

        // 6. High-contrast dark-backed pill label below badge (100% readable on Satellite & Desert)
        if (withLabel && label.isNotEmpty()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
                textSize = 23f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            val tw = (tp.measureText(label) + 30f).coerceAtMost(w - 12f)
            val pillTop = cy + 45f
            val pillBot = pillTop + 38f
            val outerRect = RectF(cx - tw / 2f, pillTop, cx + tw / 2f, pillBot)
            // White outer outline
            c.drawRoundRect(outerRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
            // Operator-colored accent border
            val midRect = RectF(outerRect).apply { inset(2.2f, 2.2f) }
            c.drawRoundRect(midRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            // Deep navy-black interior so Arabic/English text has maximum contrast on every map
            val innerRect = RectF(midRect).apply { inset(2.6f, 2.6f) }
            c.drawRoundRect(innerRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xF2080E18.toInt() })
            c.drawText(label, cx, pillTop + 26.5f, tp)
        }
        return bmp
    }

    /** High-contrast road warning sign badge (triangle/diamond with white outline & clear vector symbol) visible on all maps. */
    fun renderHazard(typeId: String, isConvoy: Boolean = false): Bitmap {
        val color = when (typeId) {
            "bump" -> 0xFFF59E0B.toInt()
            "pothole" -> 0xFFEA580C.toInt()
            "radar" -> 0xFFEF4444.toInt()
            "sand" -> 0xFFCA8A04.toInt()
            "camel" -> 0xFF9333EA.toInt()
            "flood" -> 0xFF0284C7.toInt()
            "police" -> 0xFF2563EB.toInt()
            else -> 0xFFF59E0B.toInt()
        }
        val size = 120
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f + 4f

        // 1. Optional convoy live ring (emerald-cyan halo so convoy alerts stand out immediately)
        if (isConvoy) {
            c.drawCircle(cx, cy - 2f, 54f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = 0x5522C55E
            })
            c.drawCircle(cx, cy - 2f, 50f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = 0xFF22C55E.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 4.5f
            })
        }

        // 2. Rounded warning triangle (classic road sign silhouette)
        fun trianglePath(scale: Float, yOff: Float = 0f): Path {
            val topY = cy - 42f * scale + yOff
            val botY = cy + 34f * scale + yOff
            val halfW = 44f * scale
            return Path().apply {
                moveTo(cx, topY)
                lineTo(cx + halfW, botY)
                lineTo(cx - halfW, botY)
                close()
            }
        }

        val joinPaint = { col: Int, strokeW: Float, fill: Boolean ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = col
                style = if (fill) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                strokeWidth = strokeW
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
        }

        // Soft drop shadow
        c.drawPath(trianglePath(1.04f, 4f), joinPaint(0x70050911, 14f, true))
        // Crisp thick white road-sign outer frame
        c.drawPath(trianglePath(1.0f), joinPaint(Color.WHITE, 16f, true))
        // Vivid hazard-colored sign body
        c.drawPath(trianglePath(0.84f), joinPaint(color, 10f, true))

        // 3. Crisp white inner pictogram for each hazard type
        val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.FILL
        }

        when (typeId) {
            "bump" -> {
                // Road surface + bold speed bump hump
                val hump = Path().apply {
                    moveTo(cx - 22f, cy + 20f)
                    lineTo(cx - 12f, cy + 20f)
                    quadTo(cx, cy - 5f, cx + 12f, cy + 20f)
                    lineTo(cx + 22f, cy + 20f)
                }
                c.drawPath(hump, iconStroke)
                // Warning dot above hump
                c.drawCircle(cx, cy - 8f, 4.2f, iconFill)
            }
            "pothole" -> {
                // Road surface + dip crater + exclamation
                val dip = Path().apply {
                    moveTo(cx - 22f, cy + 12f)
                    lineTo(cx - 11f, cy + 12f)
                    quadTo(cx, cy + 30f, cx + 11f, cy + 12f)
                    lineTo(cx + 22f, cy + 12f)
                }
                c.drawPath(dip, iconStroke)
                c.drawLine(cx, cy - 11f, cx, cy + 4f, iconStroke)
            }
            "radar" -> {
                // Camera lens + radar waves
                c.drawRoundRect(RectF(cx - 13f, cy + 2f, cx + 13f, cy + 20f), 4f, 4f, iconFill)
                c.drawCircle(cx, cy + 11f, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
                c.drawArc(RectF(cx - 12f, cy - 14f, cx + 12f, cy + 6f), 215f, 110f, false, iconStroke)
                c.drawArc(RectF(cx - 19f, cy - 22f, cx + 19f, cy + 12f), 220f, 100f, false, Paint(iconStroke).apply { strokeWidth = 3.8f })
            }
            "sand" -> {
                // Soft sand dune waves
                val dune1 = Path().apply {
                    moveTo(cx - 22f, cy + 20f)
                    quadTo(cx - 8f, cy + 2f, cx + 4f, cy + 16f)
                    quadTo(cx + 14f, cy + 6f, cx + 22f, cy + 20f)
                }
                c.drawPath(dune1, iconStroke)
                c.drawCircle(cx - 8f, cy - 4f, 3f, iconFill)
                c.drawCircle(cx + 7f, cy - 7f, 3f, iconFill)
                c.drawCircle(cx, cy + 1f, 2.5f, iconFill)
            }
            "camel" -> {
                // Stylized desert camel hump silhouette + legs
                val camel = Path().apply {
                    moveTo(cx - 16f, cy + 20f)
                    lineTo(cx - 14f, cy + 6f)
                    quadTo(cx - 4f, cy - 11f, cx + 6f, cy + 6f)
                    lineTo(cx + 13f, cy + 2f)
                    lineTo(cx + 17f, cy - 4f)
                }
                c.drawPath(camel, iconStroke)
                c.drawLine(cx - 6f, cy + 9f, cx - 6f, cy + 21f, iconStroke)
                c.drawLine(cx + 6f, cy + 9f, cx + 8f, cy + 21f, iconStroke)
            }
            "flood" -> {
                // Double water waves
                for (wy in listOf(cy + 4f, cy + 17f)) {
                    val w = Path().apply {
                        moveTo(cx - 19f, wy)
                        quadTo(cx - 10f, wy - 8f, cx, wy)
                        quadTo(cx + 10f, wy + 8f, cx + 19f, wy)
                    }
                    c.drawPath(w, iconStroke)
                }
            }
            "police" -> {
                // Shield / checkpoint badge
                val shield = Path().apply {
                    moveTo(cx, cy - 12f)
                    lineTo(cx + 15f, cy - 4f)
                    lineTo(cx + 12f, cy + 13f)
                    lineTo(cx, cy + 22f)
                    lineTo(cx - 12f, cy + 13f)
                    lineTo(cx - 15f, cy - 4f)
                    close()
                }
                c.drawPath(shield, iconStroke)
                c.drawCircle(cx, cy + 4f, 4f, iconFill)
            }
            else -> {
                c.drawLine(cx, cy - 10f, cx, cy + 9f, iconStroke)
                c.drawCircle(cx, cy + 19f, 3.6f, iconFill)
            }
        }

        return bmp
    }

    fun generateQr(data: String, size: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
        val matrix = QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, size, size, hints)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }
}
