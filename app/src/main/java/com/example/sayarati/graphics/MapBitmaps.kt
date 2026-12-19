package com.example.sayarati.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
        CarModelDef("sedan", "سيدان", "sedan", 152f, 68f, 0.20f, 0.40f),
        CarModelDef("small", "سيارة صغيرة", "small", 108f, 62f, 0.18f, 0.52f),
        CarModelDef("sport", "سبورت", "sport", 150f, 76f, 0.34f, 0.30f),
        CarModelDef("suv", "جيب", "suv", 142f, 80f, 0.18f, 0.60f),
        CarModelDef("x4", "جيب كبير", "x4", 152f, 88f, 0.16f, 0.62f),
        CarModelDef("pickup", "بكب", "pickup", 172f, 78f, 0.20f, 0.30f),
        CarModelDef("arrow", "سهم", "arrow", 120f, 84f, 0f, 0f)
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
        hsl[2] = (hsl[2] + delta).coerceIn(0f, 1f)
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

        if (m.kind == "arrow") {
            if (showCone) drawCone(c, cx, cy - 66f, body)
            val p = Path().apply {
                moveTo(cx, cy - 66f)
                lineTo(cx + 56f, cy + 58f)
                lineTo(cx, cy + 32f)
                lineTo(cx - 56f, cy + 58f)
                close()
            }
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = 12f
                color = 0xF2FFFFFF.toInt()
            })
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(cx - 56f, cy, cx + 56f, cy,
                    intArrayOf(shiftLightness(body, 0.2f), body, shiftLightness(body, -0.22f)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            })
        } else {
            val l = m.len; val w = m.wid
            val top = cy - l / 2f; val bottom = cy + l / 2f
            val r = when (m.kind) {
                "sedan" -> w * 0.36f
                "small" -> w * 0.42f
                "sport" -> w * 0.30f
                "suv" -> w * 0.20f
                "x4" -> w * 0.13f
                "pickup" -> w * 0.16f
                else -> w * 0.30f
            }
            val rect = RectF(cx - w / 2f, top, cx + w / 2f, bottom)
            if (showCone) drawCone(c, cx, top - 2f, body)

            // Wheels
            val big = m.kind in setOf("x4", "pickup", "suv")
            val ww = if (big) 12f else 9f
            val wh = if (big) 26f else 22f
            val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B0B0B.toInt() }
            for (dy in listOf(-l * 0.30f, l * 0.30f)) {
                for (side in listOf(-1f, 1f)) {
                    val wx = cx + side * (w / 2f - 1f)
                    val wy = cy + dy
                    c.drawRoundRect(RectF(wx - ww / 2f, wy - wh / 2f, wx + ww / 2f, wy + wh / 2f), 3f, 3f, wheelPaint)
                }
            }

            // White outline halo
            c.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = 0xE6FFFFFF.toInt()
            })

            // Body gradient
            c.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(cx - w / 2f, cy, cx + w / 2f, cy,
                    intArrayOf(shiftLightness(body, 0.22f), body, shiftLightness(body, -0.26f)),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            })

            val cabTop = top + l * m.hood
            val cabH = l * m.cab

            // Pickup bed
            if (m.kind == "pickup") {
                val bedTop = cabTop + cabH + 3f
                c.drawRoundRect(RectF(cx - w * 0.41f, bedTop, cx + w * 0.41f, bottom - 6f), 4f, 4f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F2937.toInt() })
            }

            // Windshield & cabin glass
            c.drawRoundRect(RectF(cx - w * 0.41f, cabTop, cx + w * 0.41f, cabTop + cabH), w * 0.16f, w * 0.16f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B2733.toInt() })

            // Roof
            val roofTop = cabTop + cabH * (if (m.kind == "sport") 0.30f else 0.24f)
            val roofH = cabH * when (m.kind) {
                "sport" -> 0.42f
                "suv", "x4" -> 0.58f
                else -> 0.50f
            }
            c.drawRoundRect(RectF(cx - w * 0.36f, roofTop, cx + w * 0.36f, roofTop + roofH), w * 0.10f, w * 0.10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shiftLightness(body, 0.12f) })

            // Headlights & taillights
            val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF3B0.toInt() }
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEF4444.toInt() }
            for (side in listOf(-1f, 1f)) {
                val hx = cx + side * w * 0.27f
                val hy = top + if (m.kind == "x4") 13f else 7f
                c.drawRoundRect(RectF(hx - 6.5f, hy - 2.5f, hx + 6.5f, hy + 2.5f), 2.5f, 2.5f, hp)
                val ty = bottom - 4f
                c.drawRoundRect(RectF(hx - 6.5f, ty - 2.2f, hx + 6.5f, ty + 2.2f), 2f, 2f, tp)
            }
        }
        return bmp
    }

    private fun drawCone(c: Canvas, cx: Float, frontY: Float, body: Int) {
        val path = Path().apply {
            moveTo(cx, frontY)
            lineTo(cx - 90f, 6f)
            lineTo(cx + 90f, 6f)
            close()
        }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(cx, frontY, cx, 6f,
                intArrayOf(withAlpha(body, 0.9f), withAlpha(body, 0.45f), withAlpha(body, 0f)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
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
