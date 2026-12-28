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
        CarModelDef("safari_pickup", "بيك أب سفاري", "safari_pickup", 168f, 92f, 0.25f, 0.34f),
        CarModelDef("suv", "جيب فاخر", "suv", 158f, 88f, 0.21f, 0.58f),
        CarModelDef("sedan", "سيدان سبورت", "sedan", 160f, 80f, 0.25f, 0.42f),
        CarModelDef("arrow", "سهم 3D", "arrow", 132f, 108f, 0f, 0f),
        CarModelDef("puck", "مؤشر دائري", "puck", 128f, 128f, 0f, 0f),
        CarModelDef("luxury", "رنج فخمة", "luxury", 160f, 88f, 0.22f, 0.56f),
        CarModelDef("x4", "جيب برّي 4x4", "x4", 162f, 90f, 0.19f, 0.59f),
        CarModelDef("rally", "رالي دكار", "rally", 166f, 94f, 0.20f, 0.54f),
        CarModelDef("classic", "جيب كلاسيك", "classic", 152f, 84f, 0.23f, 0.55f),
        CarModelDef("pickup", "شاص / بكب", "pickup", 176f, 82f, 0.20f, 0.30f),
        CarModelDef("cyber", "سايبر 4x4", "cyber", 174f, 88f, 0.26f, 0.40f),
        CarModelDef("hyper", "سوبركار GT", "hyper", 162f, 90f, 0.34f, 0.34f),
        CarModelDef("sport", "سبورت كوبيه", "sport", 156f, 82f, 0.33f, 0.33f),
        CarModelDef("small", "مدمجة", "small", 122f, 68f, 0.19f, 0.54f)
    )

    val carColorPresets = listOf(
        "#F8FAFC" to "أبيض جليدي",
        "#111827" to "أسود ملكي",
        "#78909C" to "رمادي معدني",
        "#EF4444" to "أحمر رياضي",
        "#0EA5E9" to "أزرق سماوي",
        "#0F766E" to "تركوازي",
        "#FACC15" to "أصفر",
        "#A855F7" to "بنفسجي",
        "auto" to "تلقائي",
        "#2563EB" to "أزرق ملكي",
        "#22C55E" to "أخضر",
        "#F97316" to "برتقالي",
        "#D2B48C" to "رملي",
        "#B8860B" to "ذهبي",
        "#9CA3AF" to "فضي",
        "#4B5563" to "رمادي داكن"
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
        val sizePx = (240f * scale).toInt().coerceIn(120, 480)
        return Car3DRenderer.renderPreviewBitmap(modelId, hexColor, autoHex, showCone, sizePx)
    }

    /**
     * Pro sculpted 3D split-facet navigation arrow (3D extruded underside thickness,
     * sunlit left facet + deep shaded right facet, luminous ridge, and large directional beam).
     */
    private fun drawProNavArrow(c: Canvas, cx: Float, cy: Float, body: Int, showCone: Boolean) {
        if (showCone) drawCone(c, cx, cy - 52f, body, spreadDeg = 82f)

        val tipY = cy - 78f
        val wingY = cy + 68f
        val wingX = 64f
        val notchY = cy + 34f

        // 1. Soft directional 3D ground shadow
        val shadowPath = Path().apply {
            moveTo(cx + 3f, tipY + 18f)
            lineTo(cx + wingX + 10f, wingY + 18f)
            lineTo(cx + 3f, notchY + 18f)
            lineTo(cx - wingX - 4f, wingY + 18f)
            close()
        }
        c.drawPath(shadowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x52030712
            style = Paint.Style.FILL
        })

        // 2. 3D extruded lower bevel thickness (gives solid floating 3D object depth)
        val extrudePath = Path().apply {
            moveTo(cx, tipY + 9f)
            lineTo(cx + wingX, wingY + 9f)
            lineTo(cx, notchY + 9f)
            lineTo(cx - wingX, wingY + 9f)
            close()
        }
        c.drawPath(extrudePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shiftLightness(body, -0.34f)
            style = Paint.Style.FILL
        })

        // 3. Crisp white high-contrast rim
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
            color = 0xFAFFFFFF.toInt()
        })

        // 4. Left sunlit 3D facet
        val leftFacet = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx, notchY)
            lineTo(cx - wingX, wingY)
            close()
        }
        c.drawPath(leftFacet, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - wingX, wingY, cx, tipY,
                intArrayOf(shiftLightness(body, 0.14f), shiftLightness(body, 0.30f)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 5. Right shaded 3D facet
        val rightFacet = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx + wingX, wingY)
            lineTo(cx, notchY)
            close()
        }
        c.drawPath(rightFacet, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, tipY, cx + wingX, wingY,
                intArrayOf(shiftLightness(body, -0.02f), shiftLightness(body, -0.26f)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 6. Luminous central 3D ridge gleam
        c.drawLine(cx, tipY + 7f, cx, notchY - 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xA8FFFFFF.toInt()
            strokeWidth = 3.0f
            strokeCap = Paint.Cap.ROUND
        })
    }

    /**
     * Pro 3D circular navigation puck (extruded metallic bezel disc + 3D raised directional chevron + large beam).
     */
    private fun drawProNavPuck(c: Canvas, cx: Float, cy: Float, body: Int, showCone: Boolean) {
        if (showCone) drawCone(c, cx, cy - 42f, body, spreadDeg = 84f)

        val outerR = 64f
        // Directional 3D ground shadow
        c.drawCircle(cx + 2f, cy + 12f, outerR + 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx + 2f, cy + 12f, outerR + 10f,
                intArrayOf(0x66030712, 0x26030712, 0x00030712),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // 3D metallic rim extrusion beneath disc
        c.drawCircle(cx, cy + 6f, outerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
        })

        // Crisp porcelain-white top disc
        c.drawCircle(cx, cy, outerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - outerR, cy - outerR, cx + outerR, cy + outerR,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFFE2E8F0.toInt()),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        c.drawCircle(cx, cy, outerR - 2.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            color = withAlpha(body, 0.42f)
        })

        // Raised 3D chevron shadow + facets inside disc
        val chevShadow = Path().apply {
            moveTo(cx, cy - 35f)
            lineTo(cx + 35f, cy + 37f)
            lineTo(cx, cy + 20f)
            lineTo(cx - 35f, cy + 37f)
            close()
        }
        c.drawPath(chevShadow, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x330F172A })

        val chevLeft = Path().apply {
            moveTo(cx, cy - 40f)
            lineTo(cx, cy + 16f)
            lineTo(cx - 35f, cy + 34f)
            close()
        }
        val chevRight = Path().apply {
            moveTo(cx, cy - 40f)
            lineTo(cx + 35f, cy + 34f)
            lineTo(cx, cy + 16f)
            close()
        }
        c.drawPath(chevLeft, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, 0.16f) })
        c.drawPath(chevRight, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, -0.16f) })
        c.drawLine(cx, cy - 36f, cx, cy + 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
        })
    }

    /**
     * High-definition 3D sculptural automotive renderer (SUV, 4x4, Pickup, Sedan, Sport, Compact)
     * with real 3D chassis thickness extrusion, directional cast shadow, elevated 3D cabin & roof,
     * sculpted A/B/C pillars, recessed front grille, metallic fenders, and vivid LED optics.
     */
    private fun drawProVehicle(c: Canvas, cx: Float, cy: Float, m: CarModelDef, body: Int, showCone: Boolean) {
        val l = m.len * 1.06f
        val w = m.wid * 1.06f
        val top = cy - l / 2f
        val bottom = cy + l / 2f
        val cornerR = when (m.kind) {
            "sedan" -> w * 0.34f
            "small" -> w * 0.38f
            "sport" -> w * 0.31f
            "suv" -> w * 0.21f
            "x4" -> w * 0.15f
            "pickup" -> w * 0.17f
            else -> w * 0.25f
        }

        // Large, luminous directional radar beam flowing ahead of the nose
        if (showCone) drawCone(c, cx, top + 8f, body, spreadDeg = 86f)

        // 1. Multi-layer 3D ground contact + directional elevation shadow
        val softShadow = RectF(cx - w * 0.58f, top + 10f, cx + w * 0.64f, bottom + 22f)
        c.drawRoundRect(softShadow, cornerR + 8f, cornerR + 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x3D020617
        })
        val contactShadow = RectF(cx - w * 0.54f, top + 6f, cx + w * 0.56f, bottom + 14f)
        c.drawRoundRect(contactShadow, cornerR + 4f, cornerR + 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x6B020617
        })

        // 2. Chunky 3D wheels with tread bevels (deeply grounded beneath fenders)
        val rugged = m.kind in setOf("x4", "pickup")
        val bigTire = rugged || m.kind == "suv"
        val tireW = if (rugged) 16f else if (bigTire) 12.5f else 10f
        val tireH = if (rugged) 33f else if (bigTire) 28f else 24f
        val tirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090D16.toInt() }
        val tireHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF334155.toInt() }
        for (dy in listOf(-l * 0.28f, l * 0.30f)) {
            for (side in listOf(-1f, 1f)) {
                val wx = cx + side * (w / 2f - 0.5f)
                val wy = cy + dy + 2f
                val tr = RectF(wx - tireW / 2f, wy - tireH / 2f, wx + tireW / 2f, wy + tireH / 2f)
                c.drawRoundRect(tr, 4.5f, 4.5f, tirePaint)
                c.drawRoundRect(RectF(tr.left + 2.5f, tr.top + 3.5f, tr.right - 2.5f, tr.bottom - 3.5f), 2f, 2f, tireHighlight)
            }
        }

        // 3. 3D Lower Chassis Extrusion Skirt (visible vertical height/depth at rear bumper & lower flanks)
        val skirtRect = RectF(cx - w * 0.505f, top + 4f, cx + w * 0.505f, bottom + 9.5f)
        c.drawRoundRect(skirtRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6.5f
            color = 0xEEFFFFFF.toInt()
        })
        c.drawRoundRect(skirtRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - w / 2f, bottom, cx + w / 2f, bottom,
                intArrayOf(
                    shiftLightness(body, -0.40f),
                    shiftLightness(body, -0.24f),
                    shiftLightness(body, -0.44f)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 4. Side wing mirrors (3D shaded with crisp edge)
        val mirrorY = top + l * (m.hood + 0.055f)
        val mirrorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, -0.06f) }
        val mirrorStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = 0xF0FFFFFF.toInt()
        }
        for (side in listOf(-1f, 1f)) {
            val mx = cx + side * (w / 2f + 6f)
            c.drawRoundRect(RectF(mx - 6f, mirrorY - 2f, mx + 6f, mirrorY + 6f), 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55020617 })
            val mRect = RectF(mx - 6f, mirrorY - 4.2f, mx + 6f, mirrorY + 3.8f)
            c.drawRoundRect(mRect, 3.2f, 3.2f, mirrorStroke)
            c.drawRoundRect(mRect, 3.2f, 3.2f, mirrorPaint)
        }

        // 5. Rugged steel 3D bullbar & skid plate on 4x4
        if (m.kind == "x4") {
            val bullRect = RectF(cx - w * 0.43f, top - 7.5f, cx + w * 0.43f, top + 3.5f)
            c.drawRoundRect(bullRect, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111827.toInt() })
            c.drawRoundRect(
                RectF(cx - w * 0.30f, top - 9f, cx + w * 0.30f, top - 3f),
                2.5f, 2.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF64748B.toInt() }
            )
        }

        // 6. 3D Rear-mounted spare tire on 4x4 tailgate
        if (m.kind == "x4") {
            val spareRect = RectF(cx - 17f, bottom - 1f, cx + 17f, bottom + 13.5f)
            c.drawRoundRect(spareRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090D16.toInt() })
            c.drawRoundRect(
                RectF(cx - 11.5f, bottom + 1.5f, cx + 11.5f, bottom + 11f),
                3.5f, 3.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, -0.10f) }
            )
        }

        // 7. Main 3D sculpted upper body shell with high-contrast outer contour
        val bodyRect = RectF(cx - w / 2f, top, cx + w / 2f, bottom)
        c.drawRoundRect(bodyRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            color = 0xF5FFFFFF.toInt()
        })
        // Cylindrical metallic cross-body paint shader
        c.drawRoundRect(bodyRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - w / 2f, cy, cx + w / 2f, cy,
                intArrayOf(
                    shiftLightness(body, -0.28f),
                    shiftLightness(body, 0.14f),
                    shiftLightness(body, 0.28f),
                    body,
                    shiftLightness(body, -0.32f)
                ),
                floatArrayOf(0f, 0.20f, 0.42f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // Subtle front-to-back 3D vertical light falloff (brighter nose/hood, deeper tail)
        c.drawRoundRect(bodyRect, cornerR, cornerR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, top, cx, bottom,
                intArrayOf(0x28FFFFFF, 0x00FFFFFF, 0x30020617),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 8. Recessed 3D front grille & bumper lip
        val grilleW = w * 0.44f
        c.drawRoundRect(
            RectF(cx - grilleW / 2f, top + 1.5f, cx + grilleW / 2f, top + 7f),
            3f, 3f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0B1120.toInt() }
        )
        c.drawLine(
            cx - grilleW * 0.42f, top + 4.2f,
            cx + grilleW * 0.42f, top + 4.2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA94A3B8.toInt(); strokeWidth = 1.6f }
        )

        // 9. Sculpted 3D hood character ridges & power-dome
        val cabTop = top + l * m.hood
        val cabH = l * m.cab
        val hoodEnd = cabTop - 3f
        val ridgeHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = withAlpha(shiftLightness(body, 0.42f), 0.72f)
            strokeCap = Paint.Cap.ROUND
        }
        val ridgeShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = withAlpha(shiftLightness(body, -0.35f), 0.45f)
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx - w * 0.21f, top + 11f, cx - w * 0.27f, hoodEnd, ridgeHighlight)
        c.drawLine(cx - w * 0.19f, top + 11f, cx - w * 0.25f, hoodEnd, ridgeShadow)
        c.drawLine(cx + w * 0.21f, top + 11f, cx + w * 0.27f, hoodEnd, ridgeHighlight)
        c.drawLine(cx + w * 0.23f, top + 11f, cx + w * 0.29f, hoodEnd, ridgeShadow)

        // Sculpted side fender shoulder creases
        val shoulderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            color = withAlpha(shiftLightness(body, 0.36f), 0.42f)
        }
        c.drawLine(cx - w * 0.43f, top + l * 0.18f, cx - w * 0.43f, bottom - l * 0.16f, shoulderPaint)
        c.drawLine(cx + w * 0.43f, top + l * 0.18f, cx + w * 0.43f, bottom - l * 0.16f, shoulderPaint)

        // Hood vents for Sport & 4x4
        if (m.kind == "sport" || m.kind == "x4") {
            val ventPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xBB090D16.toInt() }
            val vy = top + l * 0.11f
            c.drawRoundRect(RectF(cx - w * 0.16f, vy, cx - w * 0.04f, vy + 11f), 2.5f, 2.5f, ventPaint)
            c.drawRoundRect(RectF(cx + w * 0.04f, vy, cx + w * 0.16f, vy + 11f), 2.5f, 2.5f, ventPaint)
        }

        // 10. Pickup deep 3D cargo bed + chrome roll-bar + spare tire
        if (m.kind == "pickup") {
            val bedTop = cabTop + cabH + 3f
            val bedBottom = bottom - 7f
            val bedRect = RectF(cx - w * 0.41f, bedTop, cx + w * 0.41f, bedBottom)
            // Recessed 3D inner bed depth shadow
            c.drawRoundRect(bedRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx - w * 0.41f, bedTop, cx + w * 0.41f, bedTop,
                    intArrayOf(0xFF090D16.toInt(), 0xFF1E293B.toInt(), 0xFF090D16.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            })
            val ribPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x66475569
                strokeWidth = 1.8f
            }
            for (rx in listOf(-0.24f, -0.12f, 0f, 0.12f, 0.24f)) {
                c.drawLine(cx + w * rx, bedTop + 5f, cx + w * rx, bedBottom - 4f, ribPaint)
            }
            // Metallic 3D roll bar
            c.drawRoundRect(
                RectF(cx - w * 0.42f, bedTop - 1f, cx + w * 0.42f, bedTop + 6f),
                3f, 3f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        cx, bedTop - 1f, cx, bedTop + 6f,
                        intArrayOf(0xFFF8FAFC.toInt(), 0xFF64748B.toInt()),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
            )
            c.drawCircle(cx, bedBottom - 16f, 13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090D14.toInt() })
            c.drawCircle(cx, bedBottom - 16f, 6.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF94A3B8.toInt() })
        }

        // 11. 3D Curved smoked glass greenhouse + sloped windshield reflection
        val glassRect = RectF(cx - w * 0.41f, cabTop, cx + w * 0.41f, cabTop + cabH)
        val glassR = w * 0.18f
        c.drawRoundRect(glassRect, glassR, glassR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cabTop, cx, cabTop + cabH,
                intArrayOf(0xFF254B7A.toInt(), 0xFF0A1222.toInt(), 0xFF172554.toInt()),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // Specular curved windshield reflection
        val glare = Path().apply {
            moveTo(cx - w * 0.31f, cabTop + 3.5f)
            lineTo(cx + w * 0.26f, cabTop + 3.5f)
            lineTo(cx + w * 0.17f, cabTop + cabH * 0.23f)
            lineTo(cx - w * 0.34f, cabTop + cabH * 0.23f)
            close()
        }
        c.drawPath(glare, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cabTop + 3.5f, cx, cabTop + cabH * 0.23f,
                intArrayOf(0x78FFFFFF, 0x08FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // 12. Elevated 3D Roof Panel (shifted slightly up for true 3D cabin elevation + roof drop shadow & pillars)
        val roofTop = cabTop + cabH * when (m.kind) {
            "sport" -> 0.31f
            "pickup" -> 0.26f
            else -> 0.23f
        } - 2.5f
        val roofH = cabH * when (m.kind) {
            "sport" -> 0.38f
            "suv", "x4" -> 0.59f
            "pickup" -> 0.56f
            else -> 0.48f
        }
        val roofRect = RectF(cx - w * 0.335f, roofTop, cx + w * 0.335f, roofTop + roofH)

        // 3D A-pillars & C-pillars connecting elevated roof down to lower body shoulders
        val pillarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shiftLightness(body, -0.05f)
            strokeWidth = 4.2f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(roofRect.left + 3f, roofRect.top + 3f, glassRect.left + 2f, cabTop + 5f, pillarPaint)
        c.drawLine(roofRect.right - 3f, roofRect.top + 3f, glassRect.right - 2f, cabTop + 5f, pillarPaint)
        c.drawLine(roofRect.left + 3f, roofRect.bottom - 3f, glassRect.left + 2f, cabTop + cabH - 5f, pillarPaint)
        c.drawLine(roofRect.right - 3f, roofRect.bottom - 3f, glassRect.right - 2f, cabTop + cabH - 5f, pillarPaint)

        // Roof elevation rim shadow (makes roof visibly float above glass!)
        c.drawRoundRect(
            RectF(roofRect.left + 1f, roofRect.top + 4f, roofRect.right + 2f, roofRect.bottom + 5f),
            w * 0.10f, w * 0.10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66020617 }
        )

        // Sculpted glossy 3D roof surface
        c.drawRoundRect(roofRect, w * 0.10f, w * 0.10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - w * 0.34f, roofTop, cx + w * 0.34f, roofTop,
                intArrayOf(shiftLightness(body, 0.08f), shiftLightness(body, 0.28f), shiftLightness(body, -0.08f)),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        })
        // Crisp sunlit roof front-edge specular highlight
        c.drawRoundRect(roofRect, w * 0.10f, w * 0.10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = 0x55FFFFFF
        })

        // Panoramic tinted 3D sunroof on Luxury SUV & Sedan
        if (m.kind == "suv" || m.kind == "sedan") {
            val sunRect = RectF(
                cx - w * 0.23f,
                roofTop + roofH * 0.14f,
                cx + w * 0.23f,
                roofTop + roofH * 0.62f
            )
            c.drawRoundRect(sunRect, 5.5f, 5.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx, sunRect.top, cx, sunRect.bottom,
                    intArrayOf(0xE61E3A5F.toInt(), 0xEE090D16.toInt()),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            })
        }

        // Raised metallic roof rails on SUV & overland rack crossbars on 4x4
        if (m.kind == "suv" || m.kind == "x4") {
            val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (m.kind == "x4") 0xFF1E293B.toInt() else 0xFFF1F5F9.toInt()
                strokeWidth = if (m.kind == "x4") 3.6f else 2.8f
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

        // 3D Carbon rear wing on Sport Coupe
        if (m.kind == "sport") {
            c.drawRoundRect(
                RectF(cx - w * 0.45f, bottom - 11f, cx + w * 0.45f, bottom - 3.5f),
                3f, 3f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090D16.toInt() }
            )
            c.drawLine(
                cx - w * 0.42f, bottom - 9.5f,
                cx + w * 0.42f, bottom - 9.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF; strokeWidth = 1.4f }
            )
        }

        // 13. High-Intensity Crystal LED Headlights with luminous forward glow
        val headGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x70FEF08A }
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val drlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFDE047.toInt() }
        val hy = top + if (m.kind == "x4") 7.5f else 6.5f
        for (side in listOf(-1f, 1f)) {
            val hx = cx + side * w * 0.29f
            c.drawOval(RectF(hx - 14f, hy - 16f, hx + 14f, hy + 5f), headGlowPaint)
            c.drawRoundRect(RectF(hx - 9f, hy - 2.8f, hx + 9f, hy + 3.0f), 2.8f, 2.8f, headPaint)
            if (m.kind == "x4" || m.kind == "suv") {
                c.drawCircle(hx + side * 7f, hy + 1f, 2.4f, drlPaint)
            }
        }

        // 14. Glowing 3D Crimson LED Taillights (full-width lightbar on SUV & Sedan)
        val tailGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55EF4444 }
        val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEF4444.toInt() }
        val tailCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFECACA.toInt() }
        val ty = bottom - 4.8f
        if (m.kind == "suv" || m.kind == "sedan") {
            c.drawOval(RectF(cx - w * 0.42f, ty - 6f, cx + w * 0.42f, ty + 8f), tailGlowPaint)
            c.drawRoundRect(RectF(cx - w * 0.37f, ty - 2.5f, cx + w * 0.37f, ty + 2.5f), 2.4f, 2.4f, tailPaint)
            c.drawRoundRect(RectF(cx - w * 0.31f, ty - 1.1f, cx + w * 0.31f, ty + 1.1f), 1.1f, 1.1f, tailCorePaint)
        } else {
            for (side in listOf(-1f, 1f)) {
                val tx = cx + side * w * 0.29f
                c.drawOval(RectF(tx - 11f, ty - 5f, tx + 11f, ty + 7f), tailGlowPaint)
                c.drawRoundRect(RectF(tx - 8.5f, ty - 2.6f, tx + 8.5f, ty + 2.6f), 2.2f, 2.2f, tailPaint)
                c.drawRoundRect(RectF(tx - 5f, ty - 1.1f, tx + 5f, ty + 1.1f), 1.1f, 1.1f, tailCorePaint)
            }
        }
    }

    /**
     * Large, high-visibility luminous 3D heading radar beam aligned with the map road plane.
     * Uses a vivid multi-layer fan (wide outer radar aura + intense bright inner core + crisp luminous edge rays)
     * so vehicle/pointer direction is unmistakably visible on bright desert sand AND dark satellite maps.
     */
    private fun drawCone(c: Canvas, cx: Float, frontY: Float, body: Int, spreadDeg: Float = 84f) {
        val radius = (frontY - 4f).coerceIn(115f, 165f)
        val beamColor = shiftLightness(body, 0.14f)
        val coreTint = 0xFF38BDF8.toInt() // Crisp sky-cyan blend for instant contrast on sand & dark maps
        val blendedCore = ColorUtils.blendARGB(beamColor, coreTint, 0.38f)

        // Layer 1: Wide luminous outer heading sector
        val outerArc = RectF(cx - radius, frontY - radius, cx + radius, frontY + radius)
        val outerPath = Path().apply {
            moveTo(cx, frontY)
            arcTo(outerArc, -90f - spreadDeg / 2f, spreadDeg)
            close()
        }
        c.drawPath(outerPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, frontY, radius,
                intArrayOf(
                    withAlpha(blendedCore, 0.78f),
                    withAlpha(blendedCore, 0.48f),
                    withAlpha(beamColor, 0.20f),
                    withAlpha(beamColor, 0f)
                ),
                floatArrayOf(0f, 0.38f, 0.74f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Layer 2: Focused intense inner directional beam (bright white-tinted core)
        val innerR = radius * 0.88f
        val innerSpread = spreadDeg * 0.56f
        val innerArc = RectF(cx - innerR, frontY - innerR, cx + innerR, frontY + innerR)
        val innerPath = Path().apply {
            moveTo(cx, frontY)
            arcTo(innerArc, -90f - innerSpread / 2f, innerSpread)
            close()
        }
        c.drawPath(innerPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, frontY, innerR,
                intArrayOf(
                    0xCCFFFFFF.toInt(),
                    withAlpha(blendedCore, 0.58f),
                    withAlpha(blendedCore, 0.16f),
                    0x00FFFFFF
                ),
                floatArrayOf(0f, 0.28f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        })

        // Layer 3: Crisp luminous side boundary rays so the cone edges pop even in bright sunlight
        val halfRad = Math.toRadians((spreadDeg / 2.0))
        val rayLen = radius * 0.90f
        for (side in listOf(-1.0, 1.0)) {
            val endX = cx + (side * kotlin.math.sin(halfRad) * rayLen).toFloat()
            val endY = frontY - (kotlin.math.cos(halfRad) * rayLen).toFloat()
            c.drawLine(cx, frontY, endX, endY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 3.0f
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(
                    cx, frontY, endX, endY,
                    intArrayOf(0xB8FFFFFF.toInt(), withAlpha(blendedCore, 0.52f), 0x00FFFFFF),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            })
        }

        // Layer 4: Soft luminous apex flare right in front of vehicle nose / pointer tip
        c.drawCircle(cx, frontY - 4f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, frontY - 4f, 22f,
                intArrayOf(0x99FFFFFF.toInt(), withAlpha(blendedCore, 0.35f), 0x00FFFFFF),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        })
    }

    fun renderPin(shapeId: String?): Bitmap {
        val s = pinShapeById(shapeId)
        val w = 124; val h = 142
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f; val cy = 54f
        val tipY = h - 8f

        // Ground shadow ellipse
        c.drawOval(
            RectF(cx - 24f, tipY - 6f, cx + 24f, tipY + 7f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x45000000 }
        )

        // Tail
        val tail = Path().apply {
            moveTo(cx - 24f, cy + 32f)
            lineTo(cx + 24f, cy + 32f)
            lineTo(cx, tipY)
            close()
        }
        c.drawPath(tail, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val tailIn = Path().apply {
            moveTo(cx - 16f, cy + 33f)
            lineTo(cx + 16f, cy + 33f)
            lineTo(cx, tipY - 10f)
            close()
        }
        c.drawPath(tailIn, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colorInt })

        // High-contrast circle badge with outer shadow ring
        c.drawCircle(cx, cy, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26000000 })
        c.drawCircle(cx, cy, 45f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        c.drawCircle(cx, cy, 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colorInt })

        if (s.id == "tent") {
            val tent = Path().apply {
                moveTo(cx, cy - 22f); lineTo(cx + 24f, cy + 18f); lineTo(cx - 24f, cy + 18f); close()
            }
            c.drawPath(tent, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            val door = Path().apply {
                moveTo(cx, cy - 3f); lineTo(cx + 9f, cy + 18f); lineTo(cx - 9f, cy + 18f); close()
            }
            c.drawPath(door, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.colorInt })
        } else {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 44f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            c.drawText(s.symbol, cx, cy + 16f, tp)
        }
        return bmp
    }

    /**
     * Realistic miniature 3D steel lattice telecom tower icon anchored at its ground base:
     * - Soft dark ground shadow + carrier-colored base ring (with extra golden radar pulse if isNearest)
     * - Tapered brushed-steel 3D truss structure with X cross-bracing
     * - Carrier-colored directional antenna sector panels + crisp subtle signal arcs
     * - Glowing red aviation warning beacon at the mast apex
     * - Optional compact dark frosted label pill below base
     */
    fun renderTower(
        colorHex: String,
        label: String,
        withLabel: Boolean,
        isNearest: Boolean = false
    ): Bitmap {
        val accent = runCatching { Color.parseColor(colorHex) }.getOrDefault(0xFFA855F7.toInt())
        val w = 188
        val h = if (withLabel || isNearest) 216 else 172
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val baseY = 148f
        val topY = 26f
        val antennaY = 50f

        fun strokePaint(col: Int, wd: Float, cap: Paint.Cap = Paint.Cap.ROUND) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = col
            style = Paint.Style.STROKE
            strokeWidth = wd
            strokeCap = cap
            strokeJoin = Paint.Join.ROUND
        }

        // 1. Soft elliptical ground shadow + subtle carrier base halo (zero giant cluttered circle!)
        if (isNearest) {
            // Golden/carrier radar focus ring on ground for nearest/selected tower
            val ringRect = RectF(cx - 46f, baseY - 17f, cx + 46f, baseY + 17f)
            c.drawOval(ringRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (accent and 0x00FFFFFF) or 0x33000000
            })
            c.drawOval(ringRect, strokePaint(0xFFFBBF24.toInt(), 3.6f))
        }
        val groundGlow = RectF(cx - 32f, baseY - 11f, cx + 32f, baseY + 11f)
        c.drawOval(groundGlow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99050911.toInt()
        })
        c.drawOval(
            RectF(cx - 26f, baseY - 8.5f, cx + 26f, baseY + 8.5f),
            strokePaint((accent and 0x00FFFFFF) or 0xCC000000.toInt(), 2.6f)
        )

        // 2. Subtle directional signal arcs radiating from upper antenna array
        for ((idx, r) in listOf(18f, 29f).withIndex()) {
            val alpha = if (idx == 0) 0xE6 else 0x94
            val waveColor = (accent and 0x00FFFFFF) or (alpha shl 24)
            val oval = RectF(cx - r, antennaY - r, cx + r, antennaY + r)
            // Dark halo behind arcs for daylight desert contrast
            c.drawArc(oval, -34f, 68f, false, strokePaint(0x88050911.toInt(), 5.2f))
            c.drawArc(oval, 146f, 68f, false, strokePaint(0x88050911.toInt(), 5.2f))
            // Vivid carrier arcs
            c.drawArc(oval, -34f, 68f, false, strokePaint(waveColor, 3.0f))
            c.drawArc(oval, 146f, 68f, false, strokePaint(waveColor, 3.0f))
        }

        // 3. 3D Steel Lattice Truss Structure (tapered legs + 4-tier X cross-bracing)
        val halfBot = 24f
        val halfTop = 6.5f
        val mastTopY = 42f

        fun xLeft(t: Float): Float = cx - (halfTop + (halfBot - halfTop) * t)
        fun xRight(t: Float): Float = cx + (halfTop + (halfBot - halfTop) * t)
        fun yAt(t: Float): Float = mastTopY + (baseY - mastTopY) * t

        val lattice = Path().apply {
            // Left & right primary legs + subtle center depth spine (gives authentic 3D pyramid look)
            moveTo(xLeft(0f), yAt(0f)); lineTo(xLeft(1f), yAt(1f))
            moveTo(xRight(0f), yAt(0f)); lineTo(xRight(1f), yAt(1f))
            moveTo(cx, topY + 6f); lineTo(cx, baseY - 2f)

            // 4 tiers of X cross-bracing and horizontal struts
            val tiers = floatArrayOf(0.12f, 0.34f, 0.56f, 0.78f, 0.96f)
            for (i in 0 until tiers.size - 1) {
                val t0 = tiers[i]
                val t1 = tiers[i + 1]
                // Horizontal bar at t0
                moveTo(xLeft(t0), yAt(t0)); lineTo(xRight(t0), yAt(t0))
                // X diagonal bracing
                moveTo(xLeft(t0), yAt(t0)); lineTo(xRight(t1), yAt(t1))
                moveTo(xRight(t0), yAt(t0)); lineTo(xLeft(t1), yAt(t1))
            }
            // Bottom base strut
            moveTo(xLeft(0.96f), yAt(0.96f)); lineTo(xRight(0.96f), yAt(0.96f))
        }
        // Dark outer outline so thin metallic struts stay crisp on both desert sand and dark satellite
        c.drawPath(lattice, strokePaint(0xE6070B14.toInt(), 6.8f))
        // Brushed metallic steel finish (vertical gradient)
        val steelPaint = strokePaint(0xFFE2E8F0.toInt(), 3.2f).apply {
            shader = LinearGradient(
                cx - 18f, mastTopY, cx + 18f, baseY,
                intArrayOf(0xFFF8FAFC.toInt(), 0xFFCBD5E1.toInt(), 0xFF94A3B8.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(lattice, steelPaint)

        // Metallic plinth footing blocks at the two legs
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF334155.toInt() }
        c.drawRoundRect(RectF(cx - halfBot - 4f, baseY - 4f, cx - halfBot + 5f, baseY + 3f), 2f, 2f, footPaint)
        c.drawRoundRect(RectF(cx + halfBot - 5f, baseY - 4f, cx + halfBot + 4f, baseY + 3f), 2f, 2f, footPaint)

        // 4. Carrier-colored Cellular Sector Antenna Panels (mounted near upper mast)
        val boomY = antennaY + 2f
        c.drawLine(cx - 19f, boomY, cx + 19f, boomY, strokePaint(0xE6070B14.toInt(), 6.5f))
        c.drawLine(cx - 19f, boomY, cx + 19f, boomY, strokePaint(0xFFE2E8F0.toInt(), 3.2f))

        val panelOffsets = floatArrayOf(-15.5f, 0f, 15.5f)
        for (dx in panelOffsets) {
            val pr = RectF(cx + dx - 4.4f, antennaY - 12f, cx + dx + 4.4f, antennaY + 13f)
            c.drawRoundRect(pr, 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF070B14.toInt() })
            val inner = RectF(pr).apply { inset(1.4f, 1.4f) }
            c.drawRoundRect(inner, 2.2f, 2.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
            // Glossy white edge highlight on each cellular panel
            c.drawLine(
                inner.left + 1.4f, inner.top + 2f,
                inner.left + 1.4f, inner.bottom - 2f,
                strokePaint(0xAAFFFFFF.toInt(), 1.4f)
            )
        }

        // 5. Pinnacle lightning spire + glowing red aviation warning beacon at the very apex
        c.drawLine(cx, topY + 2f, cx, mastTopY, strokePaint(0xE6070B14.toInt(), 5.6f))
        c.drawLine(cx, topY + 2f, cx, mastTopY, strokePaint(0xFFF8FAFC.toInt(), 2.8f))
        // Red beacon outer glow + solid red lens + specular core
        c.drawCircle(cx, topY, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55EF4444 })
        c.drawCircle(cx, topY, 6.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEF4444.toInt() })
        c.drawCircle(cx - 1.2f, topY - 1.2f, 2.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFEE2E2.toInt() })

        // 6. Compact frosted label pill below ground base (only when zoomed in or nearest tower)
        val effectiveLabel = when {
            isNearest && label.isNotEmpty() -> "★ $label"
            isNearest -> "★ أقرب برج"
            else -> label
        }
        if ((withLabel || isNearest) && effectiveLabel.isNotEmpty()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 21f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            val tw = (tp.measureText(effectiveLabel) + 28f).coerceAtMost(w - 10f)
            val pillTop = baseY + 17f
            val pillBot = pillTop + 34f
            val outer = RectF(cx - tw / 2f, pillTop, cx + tw / 2f, pillBot)
            val borderCol = if (isNearest) 0xFFFBBF24.toInt() else accent
            c.drawRoundRect(outer, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderCol })
            val inner = RectF(outer).apply { inset(2.2f, 2.2f) }
            c.drawRoundRect(inner, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEB090F1B.toInt() })
            c.drawText(effectiveLabel, cx, pillTop + 24f, tp)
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
            "avg_radar" -> {
                // Twin speed gates / stopwatch dial for Saher average-speed zone
                c.drawCircle(cx, cy + 6f, 14f, iconStroke)
                c.drawLine(cx, cy + 6f, cx + 7f, cy - 2f, iconStroke)
                c.drawLine(cx - 5f, cy - 12f, cx + 5f, cy - 12f, iconStroke)
            }
            "dust" -> {
                // Swirling wind / sandstorm streaks
                val wind1 = Path().apply {
                    moveTo(cx - 19f, cy + 2f)
                    quadTo(cx - 2f, cy - 8f, cx + 16f, cy + 2f)
                }
                val wind2 = Path().apply {
                    moveTo(cx - 16f, cy + 14f)
                    quadTo(cx + 2f, cy + 6f, cx + 18f, cy + 15f)
                }
                c.drawPath(wind1, iconStroke)
                c.drawPath(wind2, iconStroke)
                c.drawCircle(cx - 8f, cy - 10f, 2.8f, iconFill)
                c.drawCircle(cx + 9f, cy - 9f, 2.5f, iconFill)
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

    /**
     * Renders a crisp, high-contrast numbered teardrop search pin for plotting all nearby/search
     * results simultaneously on the map. Selected pins get an elevated glow ring and bolder scale.
     */
    fun renderSearchPin(
        catId: String,
        selected: Boolean,
        rank: Int,
        customColorHex: String = "auto"
    ): Bitmap {
        val w = if (selected) 136 else 112
        val h = if (selected) 158 else 130
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = w / 2f
        val cy = if (selected) 58f else 48f
        val r = if (selected) 43f else 34f
        val tipY = if (selected) 144f else 118f

        val autoColor = when (catId) {
            "cafe" -> 0xFFB45309.toInt()
            "restaurant" -> 0xFFEA580C.toInt()
            "fuel" -> 0xFF059669.toInt()
            "mosque" -> 0xFF0D9488.toInt()
            "pharmacy", "hospital" -> 0xFFDC2626.toInt()
            "mall", "market" -> 0xFF4F46E5.toInt()
            "atm" -> 0xFF0284C7.toInt()
            "hotel" -> 0xFF7C3AED.toInt()
            "landmark" -> 0xFFD97706.toInt()
            else -> 0xFF2563EB.toInt()
        }
        val baseColor = if (customColorHex != "auto" && customColorHex.startsWith("#")) {
            runCatching { Color.parseColor(customColorHex) }.getOrDefault(autoColor)
        } else {
            autoColor
        }
        val fillColor = if (selected) 0xFF0F172A.toInt() else baseColor
        val ringColor = if (selected) baseColor else 0xFFFFFFFF.toInt()

        // Crisp ground shadow ellipse at tip
        c.drawOval(
            RectF(cx - r * 0.65f, tipY - 7f, cx + r * 0.65f, tipY + 8f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x52000000 }
        )

        // Elevated halo glow for selected pin
        if (selected) {
            c.drawCircle(cx, cy, r + 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (baseColor and 0x00FFFFFF) or 0x4E000000
            })
        }

        // Teardrop silhouette
        val pinPath = Path().apply {
            addCircle(cx, cy, r, Path.Direction.CW)
            moveTo(cx - r * 0.72f, cy + r * 0.52f)
            lineTo(cx, tipY)
            lineTo(cx + r * 0.72f, cy + r * 0.52f)
            close()
        }
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        })
        c.drawPath(pinPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (selected) 7.5f else 5.5f
            strokeJoin = Paint.Join.ROUND
            color = ringColor
        })

        // Inner circular accent disc when selected
        if (selected) {
            c.drawCircle(cx, cy, r - 7.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = baseColor
            })
        }

        // Bold high-legibility rank number inside pin
        val label = if (rank in 1..99) "$rank" else "•"
        val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textAlign = Paint.Align.CENTER
            textSize = if (selected) 44f else 35f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = txtPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        c.drawText(label, cx, baseline, txtPaint)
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
