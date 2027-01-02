package com.example.sayarati.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serializable HUD button position & visibility record for the Custom Draggable HUD.
 * Coordinates are normalized (0.0..1.0) within the safe drawing viewport.
 */
data class HudButtonSlot(
    val id: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val visible: Boolean = true
)

/**
 * Manages per-button draggable HUD coordinates and visibility in [SharedPreferences],
 * with magnetic edge snapping, safe-area clamping, and one-tap reset to defaults.
 */
object HudLayoutManager {
    private const val PREFS_NAME = "sayarati_hud_draggable_v1"
    private const val KEY_PHONE = "hud_buttons_phone_v1"
    private const val KEY_CAR = "hud_buttons_car_v1"

    const val MIN_X = 0.065f
    const val MAX_X = 0.935f
    const val MIN_Y = 0.11f
    const val MAX_Y = 0.80f

    const val BTN_LAYERS = "layers"
    const val BTN_COMPASS = "compass"
    const val BTN_SEARCH = "search"
    const val BTN_ROUTE = "route"
    const val BTN_RECORD_TRAIL = "record_trail"
    const val BTN_SAVED_GPX = "saved_gpx"
    const val BTN_SETTINGS = "settings"
    const val BTN_AI_ADVISOR = "ai_advisor"
    const val BTN_DASHCAM = "dashcam"
    const val BTN_CONVOY = "convoy"
    const val BTN_FIND_CAR = "find_car"
    const val BTN_ELEVATION = "elevation"

    private var prefs: SharedPreferences? = null

    private val _slotsPhone = MutableStateFlow(defaultSlots(isPhone = true))
    val slotsPhone: StateFlow<List<HudButtonSlot>> = _slotsPhone.asStateFlow()

    private val _slotsCar = MutableStateFlow(defaultSlots(isPhone = false))
    val slotsCar: StateFlow<List<HudButtonSlot>> = _slotsCar.asStateFlow()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        initWithPrefs(sp)
    }

    internal fun initWithPrefs(sharedPreferences: SharedPreferences) {
        prefs = sharedPreferences
        _slotsPhone.value = loadFromPrefs(isPhone = true)
        _slotsCar.value = loadFromPrefs(isPhone = false)
    }

    fun slotsFlow(isPhone: Boolean): StateFlow<List<HudButtonSlot>> =
        if (isPhone) slotsPhone else slotsCar

    fun defaultSlots(isPhone: Boolean): List<HudButtonSlot> {
        val rightEdge = if (isPhone) 0.92f else 0.08f
        val leftEdge = if (isPhone) 0.08f else 0.92f
        return listOf(
            // Top-left Layers button (cleanly below the top search bar)
            HudButtonSlot(BTN_LAYERS, normalizedX = leftEdge, normalizedY = 0.165f, visible = true),
            // Right-side clean vertical cluster (8dp spacing rhythm: Compass, Search, Route, REC, Saved/GPX, Settings)
            HudButtonSlot(BTN_COMPASS, normalizedX = rightEdge, normalizedY = 0.225f, visible = true),
            HudButtonSlot(BTN_SEARCH, normalizedX = rightEdge, normalizedY = 0.295f, visible = true),
            HudButtonSlot(BTN_ROUTE, normalizedX = rightEdge, normalizedY = 0.365f, visible = true),
            HudButtonSlot(BTN_RECORD_TRAIL, normalizedX = rightEdge, normalizedY = 0.435f, visible = true),
            HudButtonSlot(BTN_SAVED_GPX, normalizedX = rightEdge, normalizedY = 0.505f, visible = true),
            HudButtonSlot(BTN_SETTINGS, normalizedX = rightEdge, normalizedY = 0.575f, visible = true),
            // Toggleable extra shortcuts (managed in Edit Mode)
            HudButtonSlot(BTN_AI_ADVISOR, normalizedX = rightEdge, normalizedY = 0.645f, visible = true),
            HudButtonSlot(BTN_DASHCAM, normalizedX = 0.79f, normalizedY = 0.575f, visible = false),
            HudButtonSlot(BTN_CONVOY, normalizedX = 0.79f, normalizedY = 0.645f, visible = false),
            HudButtonSlot(BTN_FIND_CAR, normalizedX = 0.79f, normalizedY = 0.505f, visible = false),
            // Controls altitude readout inside the top Speed+Elevation capsule
            HudButtonSlot(BTN_ELEVATION, normalizedX = 0.84f, normalizedY = 0.165f, visible = true)
        )
    }

    /**
     * Clamps normalized coordinates strictly inside the safe drawing area and applies
     * gentle magnetic snapping toward the left/right/top/bottom edges.
     */
    fun snapToEdge(x: Float, y: Float, threshold: Float = 0.075f): Pair<Float, Float> {
        val cx = x.coerceIn(MIN_X, MAX_X)
        val cy = y.coerceIn(MIN_Y, MAX_Y)
        val snappedX = when {
            cx <= MIN_X + threshold -> 0.08f
            cx >= MAX_X - threshold -> 0.92f
            else -> cx
        }
        val snappedY = when {
            cy <= MIN_Y + threshold * 0.65f -> 0.145f
            cy >= MAX_Y - threshold * 0.65f -> 0.78f
            else -> cy
        }
        return snappedX to snappedY
    }

    fun moveButton(
        isPhone: Boolean,
        id: String,
        normalizedX: Float,
        normalizedY: Float,
        snap: Boolean = true
    ) {
        val (nx, ny) = if (snap) snapToEdge(normalizedX, normalizedY) else (
            normalizedX.coerceIn(MIN_X, MAX_X) to normalizedY.coerceIn(MIN_Y, MAX_Y)
            )
        val flow = if (isPhone) _slotsPhone else _slotsCar
        val updated = flow.value.map { slot ->
            if (slot.id == id) slot.copy(normalizedX = nx, normalizedY = ny) else slot
        }
        flow.value = updated
        saveToPrefs(isPhone, updated)
    }

    fun setVisible(isPhone: Boolean, id: String, visible: Boolean) {
        val flow = if (isPhone) _slotsPhone else _slotsCar
        val updated = flow.value.map { slot ->
            if (slot.id == id) slot.copy(visible = visible) else slot
        }
        flow.value = updated
        saveToPrefs(isPhone, updated)
    }

    fun resetToDefault(isPhone: Boolean) {
        val defaults = defaultSlots(isPhone)
        if (isPhone) _slotsPhone.value = defaults else _slotsCar.value = defaults
        prefs?.edit()?.remove(if (isPhone) KEY_PHONE else KEY_CAR)?.apply()
    }

    fun labelArabic(id: String): String = when (id) {
        BTN_LAYERS -> "الطبقات"
        BTN_COMPASS -> "البوصلة"
        BTN_SEARCH -> "البحث"
        BTN_ROUTE -> "مسار وتوجيه"
        BTN_RECORD_TRAIL -> "تسجيل مسار"
        BTN_SAVED_GPX -> "المحفوظات وGPX"
        BTN_SETTINGS -> "الإعدادات"
        BTN_AI_ADVISOR -> "المستشار الذكي"
        BTN_DASHCAM -> "الداش كام"
        BTN_CONVOY -> "القافلة"
        BTN_FIND_CAR -> "العودة للسيارة"
        BTN_ELEVATION -> "مقياس الارتفاع"
        else -> id
    }

    private fun saveToPrefs(isPhone: Boolean, slots: List<HudButtonSlot>) {
        val sp = prefs ?: return
        val arr = JSONArray()
        slots.forEach { slot ->
            arr.put(
                JSONObject().apply {
                    put("id", slot.id)
                    put("x", slot.normalizedX.toDouble())
                    put("y", slot.normalizedY.toDouble())
                    put("v", slot.visible)
                }
            )
        }
        sp.edit().putString(if (isPhone) KEY_PHONE else KEY_CAR, arr.toString()).apply()
    }

    private fun loadFromPrefs(isPhone: Boolean): List<HudButtonSlot> {
        val defaults = defaultSlots(isPhone)
        val raw = prefs?.getString(if (isPhone) KEY_PHONE else KEY_CAR, null) ?: return defaults
        return runCatching {
            val arr = JSONArray(raw)
            val savedById = LinkedHashMap<String, HudButtonSlot>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                if (id.isNotEmpty()) {
                    val x = o.optDouble("x", Double.NaN)
                    val y = o.optDouble("y", Double.NaN)
                    if (!x.isNaN() && !y.isNaN()) {
                        savedById[id] = HudButtonSlot(
                            id = id,
                            normalizedX = x.toFloat().coerceIn(MIN_X, MAX_X),
                            normalizedY = y.toFloat().coerceIn(MIN_Y, MAX_Y),
                            visible = o.optBoolean("v", true)
                        )
                    }
                }
            }
            defaults.map { def -> savedById[def.id] ?: def }
        }.getOrDefault(defaults)
    }
}
