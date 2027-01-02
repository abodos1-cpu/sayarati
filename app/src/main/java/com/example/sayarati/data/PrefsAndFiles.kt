package com.example.sayarati.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.sayarati.model.AppMode
import com.example.sayarati.model.ConvoyCampSpot
import com.example.sayarati.model.ConvoyProtocolCodec
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.model.DrivingEnvMode
import com.example.sayarati.model.FollowMode
import com.example.sayarati.model.ParkingSpotRecord
import com.example.sayarati.model.Pin
import com.example.sayarati.model.Pt
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.UiLayoutStyle
import com.example.sayarati.service.DashcamConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

data class UiAppearance(
    val opacity: Float = 0.94f,
    val tone: Float = 0.0f
) {
    val cardColor: Color
        get() = lerp(Color(0xFF0A0F16), Color(0xFF5B6B80), tone.coerceIn(0f, 1f))
            .copy(alpha = opacity.coerceIn(0.15f, 1f))
}

data class CarIconConfig(
    val modelId: String = "sedan",
    val colorHex: String = "auto",
    val size: Float = 1.0f,
    val rotate: Boolean = true,
    val cone: Boolean = true
)

data class MapVisualConfig(
    val searchPinScale: Float = 1.45f,
    val searchPinColor: String = "auto",
    val savedPinScale: Float = 1.45f,
    val routeColorHex: String = "#2563EB",
    val routePassedColorHex: String = "#94A3B8",
    val routeWidth: Float = 8.5f
)

data class TabDef(
    val id: String,
    val label: String,
    val icon: ImageVector
)

data class HudAnchor(
    val xFrac: Float,
    val yFrac: Float,
    val scale: Float = 1.0f
)

data class CustomShortcutPin(
    val id: String,
    val xFrac: Float,
    val yFrac: Float,
    val scale: Float = 1.0f
)

data class HudLayoutState(
    val widgets: Map<String, HudAnchor> = emptyMap(),
    val shortcuts: List<CustomShortcutPin> = emptyList(),
    val coreRailDetached: Boolean = false
)

object FileStore {
    private lateinit var rootDir: File
    var appContext: Context? = null
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        rootDir = app.filesDir
    }

    fun isInitialized(): Boolean = ::rootDir.isInitialized

    fun file(name: String): File {
        val safeName = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            .ifBlank { "data.jsonl" }
        val baseDir = if (::rootDir.isInitialized) rootDir else File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        val candidate = File(baseDir, safeName)
        val basePath = baseDir.canonicalPath + File.separator
        require(candidate.canonicalPath.startsWith(basePath)) { "Invalid file path" }
        return candidate
    }

    /** Returns true only if [path] points to a file strictly inside the app's private filesDir. */
    fun isConfinedInsideFilesDir(path: String): Boolean {
        if (path.isBlank() || !::rootDir.isInitialized) return false
        return runCatching {
            val basePath = rootDir.canonicalPath + File.separator
            File(path).canonicalPath.startsWith(basePath)
        }.getOrDefault(false)
    }

    @Synchronized
    fun append(name: String, row: JSONObject) {
        if (!::rootDir.isInitialized) return
        runCatching {
            file(name).appendText("${row}\n")
        }
    }

    @Synchronized
    fun readAll(name: String): List<JSONObject> {
        if (!::rootDir.isInitialized) return emptyList()
        val f = file(name)
        if (!f.exists()) return emptyList()
        val out = mutableListOf<JSONObject>()
        runCatching {
            f.forEachLine { line ->
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) {
                    runCatching { out.add(JSONObject(trimmed)) }
                }
            }
        }
        return out
    }

    @Synchronized
    fun writeAll(name: String, rows: List<JSONObject>) {
        if (!::rootDir.isInitialized) return
        runCatching {
            file(name).writeText(rows.joinToString("\n") { it.toString() } + if (rows.isNotEmpty()) "\n" else "")
        }
    }
}

object AppPrefs {
    private lateinit var prefs: SharedPreferences

    private val _mode = MutableStateFlow(AppMode.PICKER)
    val mode: StateFlow<AppMode> = _mode.asStateFlow()

    private val _ui = MutableStateFlow(UiAppearance())
    val ui: StateFlow<UiAppearance> = _ui.asStateFlow()

    private val _carIcon = MutableStateFlow(CarIconConfig())
    val carIcon: StateFlow<CarIconConfig> = _carIcon.asStateFlow()

    private val _gpsRaw = MutableStateFlow(false)
    val gpsRaw: StateFlow<Boolean> = _gpsRaw.asStateFlow()

    private val _awakeAlways = MutableStateFlow(false)
    val awakeAlways: StateFlow<Boolean> = _awakeAlways.asStateFlow()

    private val _tabsRev = MutableStateFlow(0)
    val tabsRev: StateFlow<Int> = _tabsRev.asStateFlow()

    private val _pins = MutableStateFlow<List<Pin>>(emptyList())
    val pins: StateFlow<List<Pin>> = _pins.asStateFlow()

    private val _meshEnabled = MutableStateFlow(true)
    val meshEnabled: StateFlow<Boolean> = _meshEnabled.asStateFlow()

    private val _meshHelpedCount = MutableStateFlow(0)
    val meshHelpedCount: StateFlow<Int> = _meshHelpedCount.asStateFlow()

    private val _emergencyPhone = MutableStateFlow("")
    val emergencyPhone: StateFlow<String> = _emergencyPhone.asStateFlow()

    data class BleTagConfig(
        val address: String,
        val name: String,
        val tagType: String = "ble",
        val beaconKey: String = "",
        val pairedAt: Long = 0L
    )

    private val _pairedBleTag = MutableStateFlow<BleTagConfig?>(null)
    val pairedBleTag: StateFlow<BleTagConfig?> = _pairedBleTag.asStateFlow()

    data class TraccarConfig(
        val enabled: Boolean = false,
        val serverUrl: String = "",
        val token: String = "",
        val email: String = "",
        val password: String = "",
        val deviceId: String = ""
    ) {
        val isConfigured: Boolean
            get() = enabled &&
                serverUrl.trim().isNotEmpty() &&
                deviceId.trim().isNotEmpty() &&
                (token.trim().isNotEmpty() || (email.trim().isNotEmpty() && password.isNotEmpty()))
    }

    private val _traccarConfig = MutableStateFlow(TraccarConfig())
    val traccarConfig: StateFlow<TraccarConfig> = _traccarConfig.asStateFlow()

    private val _hasSecurityPin = MutableStateFlow(false)
    val hasSecurityPin: StateFlow<Boolean> = _hasSecurityPin.asStateFlow()

    private val _carStolenModeActive = MutableStateFlow(false)
    val carStolenModeActive: StateFlow<Boolean> = _carStolenModeActive.asStateFlow()

    private val _guardEnabled = MutableStateFlow(false)
    val guardEnabled: StateFlow<Boolean> = _guardEnabled.asStateFlow()

    private val _autoGuardOnPark = MutableStateFlow(true)
    val autoGuardOnPark: StateFlow<Boolean> = _autoGuardOnPark.asStateFlow()

    private val _hudLayoutCar = MutableStateFlow(defaultHudLayout(phone = false))
    val hudLayoutCar: StateFlow<HudLayoutState> = _hudLayoutCar.asStateFlow()

    private val _hudLayoutPhone = MutableStateFlow(defaultHudLayout(phone = true))
    val hudLayoutPhone: StateFlow<HudLayoutState> = _hudLayoutPhone.asStateFlow()

    private val _displayMode = MutableStateFlow(DisplayMode.AUTO)
    val displayMode: StateFlow<DisplayMode> = _displayMode.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _mapVisual = MutableStateFlow(MapVisualConfig())
    val mapVisual: StateFlow<MapVisualConfig> = _mapVisual.asStateFlow()

    private val _drivingEnvMode = MutableStateFlow(DrivingEnvMode.CITY)
    val drivingEnvMode: StateFlow<DrivingEnvMode> = _drivingEnvMode.asStateFlow()

    private val _autoHideHud = MutableStateFlow(true)
    val autoHideHud: StateFlow<Boolean> = _autoHideHud.asStateFlow()

    private val _carCockpitMode = MutableStateFlow(false)
    val carCockpitMode: StateFlow<Boolean> = _carCockpitMode.asStateFlow()

    private val _autoParkOnBtDisconnect = MutableStateFlow(true)
    val autoParkOnBtDisconnect: StateFlow<Boolean> = _autoParkOnBtDisconnect.asStateFlow()

    private val _parkingSpot = MutableStateFlow<ParkingSpotRecord?>(null)
    val parkingSpot: StateFlow<ParkingSpotRecord?> = _parkingSpot.asStateFlow()

    private val _dashcamConfig = MutableStateFlow(DashcamConfig())
    val dashcamConfig: StateFlow<DashcamConfig> = _dashcamConfig.asStateFlow()

    private val _uiLayoutStyle = MutableStateFlow(UiLayoutStyle.MINIMAL_CLEAN)
    val uiLayoutStyle: StateFlow<UiLayoutStyle> = _uiLayoutStyle.asStateFlow()

    private val _customConvoyMessages = MutableStateFlow<List<String>>(emptyList())
    val customConvoyMessages: StateFlow<List<String>> = _customConvoyMessages.asStateFlow()

    private val _savedCampSpot = MutableStateFlow<ConvoyCampSpot?>(null)
    val savedCampSpot: StateFlow<ConvoyCampSpot?> = _savedCampSpot.asStateFlow()

    private val _towerOperatorFilter = MutableStateFlow(0)
    val towerOperatorFilter: StateFlow<Int> = _towerOperatorFilter.asStateFlow()

    private val _nightRoadDimmer = MutableStateFlow(false)
    val nightRoadDimmer: StateFlow<Boolean> = _nightRoadDimmer.asStateFlow()

    private val _hiddenDesertCategories = MutableStateFlow<Set<String>>(emptySet())
    val hiddenDesertCategories: StateFlow<Set<String>> = _hiddenDesertCategories.asStateFlow()

    private val _useMetricUnits = MutableStateFlow(true)
    val useMetricUnits: StateFlow<Boolean> = _useMetricUnits.asStateFlow()

    private val _autoScreenLock = MutableStateFlow(false)
    val autoScreenLock: StateFlow<Boolean> = _autoScreenLock.asStateFlow()

    private val _lockNorthUpOnRaster = MutableStateFlow(true)
    val lockNorthUpOnRaster: StateFlow<Boolean> = _lockNorthUpOnRaster.asStateFlow()

    private val _showSpeedElevationBar = MutableStateFlow(true)
    val showSpeedElevationBar: StateFlow<Boolean> = _showSpeedElevationBar.asStateFlow()

    val carTabs = listOf(
        TabDef("trip", "الرحلة", Icons.Filled.Route),
        TabDef("history", "السجل", Icons.Filled.History),
        TabDef("wild", "البر", Icons.Filled.Terrain),
        TabDef("map", "الخرائط", Icons.Filled.Layers),
        TabDef("search", "بحث", Icons.Filled.Search),
        TabDef("locate", "موقعي", Icons.Filled.MyLocation),
        TabDef("pin", "ثبّت كشتة", Icons.Filled.AddLocationAlt),
        TabDef("tower", "أقرب برج", Icons.Filled.CellTower),
        TabDef("gnss", "الأقمار", Icons.Filled.SatelliteAlt),
        TabDef("mesh", "شبكة الأمان", Icons.Filled.Hub),
        TabDef("more", "المزيد", Icons.Filled.Apps)
    )

    val phoneTabs = listOf(
        TabDef("trip", "الرحلة", Icons.Filled.Route),
        TabDef("history", "السجل", Icons.Filled.History),
        TabDef("wild", "البر", Icons.Filled.Terrain),
        TabDef("map", "الخرائط", Icons.Filled.Layers),
        TabDef("mesh", "شبكة الأمان", Icons.Filled.Hub),
        TabDef("gocar", "ودّني لها", Icons.AutoMirrored.Filled.DirectionsWalk),
        TabDef("bt", "بلوتوث", Icons.Filled.Bluetooth),
        TabDef("guard", "تنبيه الحركة", Icons.Outlined.Shield),
        TabDef("findcar", "وين سيارتي", Icons.Filled.DirectionsCar),
        TabDef("search", "بحث", Icons.Filled.Search),
        TabDef("locate", "موقعي", Icons.Filled.MyLocation),
        TabDef("pin", "ثبّت كشتة", Icons.Filled.AddLocationAlt),
        TabDef("tower", "أقرب برج", Icons.Filled.CellTower),
        TabDef("gnss", "الأقمار", Icons.Filled.SatelliteAlt),
        TabDef("more", "المزيد", Icons.Filled.Apps)
    )

    const val MAX_TABS = 5

    private fun safePrefs(): SharedPreferences? = if (::prefs.isInitialized) prefs else null

    private fun safeGetString(key: String, def: String?): String? =
        runCatching { safePrefs()?.getString(key, def) ?: def }.getOrDefault(def)

    private fun safeGetFloat(key: String, def: Float): Float =
        runCatching { safePrefs()?.getFloat(key, def) ?: def }.getOrDefault(def)

    private fun safeGetBoolean(key: String, def: Boolean): Boolean =
        runCatching { safePrefs()?.getBoolean(key, def) ?: def }.getOrDefault(def)

    private fun safeGetInt(key: String, def: Int): Int =
        runCatching { safePrefs()?.getInt(key, def) ?: def }.getOrDefault(def)

    private fun safeGetLong(key: String, def: Long): Long =
        runCatching { safePrefs()?.getLong(key, def) ?: def }.getOrDefault(def)

    private inline fun editPrefs(block: SharedPreferences.Editor.() -> Unit) {
        safePrefs()?.edit()?.apply(block)?.apply()
    }

    fun isInitialized(): Boolean = ::prefs.isInitialized

    fun init(context: Context) {
        FileStore.init(context)
        prefs = context.applicationContext.getSharedPreferences("sayarati_prefs", Context.MODE_PRIVATE)
        _mode.value = when (safeGetString("mode", null)) {
            "car" -> AppMode.CAR
            "phone" -> AppMode.PHONE
            else -> AppMode.PICKER
        }
        _ui.value = UiAppearance(
            opacity = safeGetFloat("ui_opacity", 0.94f).coerceIn(0.4f, 1.0f),
            tone = safeGetFloat("ui_tone", 0.0f).coerceIn(-1.0f, 1.0f)
        )
        _carIcon.value = CarIconConfig(
            modelId = safeGetString("car_icon_model", "sedan") ?: "sedan",
            colorHex = safeGetString("car_icon_color", "auto") ?: "auto",
            size = safeGetFloat("car_icon_size", 1.0f).coerceIn(0.6f, 2.0f),
            rotate = safeGetBoolean("car_icon_rotate", true),
            cone = safeGetBoolean("car_icon_cone", true)
        )
        _gpsRaw.value = safeGetBoolean("gps_raw_v2", false)
        _awakeAlways.value = safeGetBoolean("awake_always", false)
        _pins.value = runCatching { loadPinsFromPrefs() }.getOrDefault(emptyList())
        _meshEnabled.value = safeGetBoolean("mesh_enabled", true)
        _meshHelpedCount.value = safeGetInt("mesh_helped_count", 0)
        _emergencyPhone.value = safeGetString("emergency_phone", "") ?: ""
        _pairedBleTag.value = runCatching { loadPairedBleTagFromPrefs() }.getOrNull()
        _traccarConfig.value = runCatching { loadTraccarConfigFromPrefs() }.getOrDefault(TraccarConfig())
        _hasSecurityPin.value = !safeGetString("security_pin_hash_v1", null).isNullOrBlank()
        _carStolenModeActive.value = safeGetBoolean("car_stolen_mode_v1", false)
        _guardEnabled.value = safeGetBoolean("guard_enabled", false)
        _autoGuardOnPark.value = safeGetBoolean("auto_guard_on_park", true)
        _hudLayoutCar.value = runCatching { loadHudLayout(phone = false) }.getOrDefault(defaultHudLayout(phone = false))
        _hudLayoutPhone.value = runCatching { loadHudLayout(phone = true) }.getOrDefault(defaultHudLayout(phone = true))
        _displayMode.value = when (safeGetString("display_mode", "auto")) {
            "day" -> DisplayMode.DAY
            "night" -> DisplayMode.NIGHT
            else -> DisplayMode.AUTO
        }
        _recentSearches.value = runCatching { loadRecentSearchesFromPrefs() }.getOrDefault(emptyList())
        _mapVisual.value = MapVisualConfig(
            searchPinScale = safeGetFloat("vis_search_pin_scale", 1.45f).coerceIn(0.9f, 2.0f),
            searchPinColor = safeGetString("vis_search_pin_color", "auto") ?: "auto",
            savedPinScale = safeGetFloat("vis_saved_pin_scale", 1.45f).coerceIn(0.9f, 2.0f),
            routeColorHex = safeGetString("vis_route_color", "#2563EB") ?: "#2563EB",
            routePassedColorHex = safeGetString("vis_route_passed_color", "#94A3B8") ?: "#94A3B8",
            routeWidth = safeGetFloat("vis_route_width", 8.5f).coerceIn(5.0f, 13.0f)
        )
        _drivingEnvMode.value = DrivingEnvMode.fromId(safeGetString("driving_env_mode", "city"))
        _autoHideHud.value = safeGetBoolean("auto_hide_hud", true)
        _carCockpitMode.value = safeGetBoolean("car_cockpit_mode", false)
        _autoParkOnBtDisconnect.value = safeGetBoolean("auto_park_bt", true)
        _parkingSpot.value = runCatching {
            val raw = safeGetString("parking_spot_v1", null)
            if (!raw.isNullOrBlank()) ParkingSpotRecord.fromJson(JSONObject(raw)) else null
        }.getOrNull()
        _dashcamConfig.value = DashcamConfig.fromJson(safeGetString("dashcam_config_v1", null))
        _uiLayoutStyle.value = UiLayoutStyle.fromId(safeGetString("ui_layout_style_v1", UiLayoutStyle.MINIMAL_CLEAN.id))
        _customConvoyMessages.value = ConvoyProtocolCodec.parseCustomMessages(safeGetString("convoy_custom_msgs_v1", "") ?: "")
        _savedCampSpot.value = runCatching {
            val raw = safeGetString("convoy_camp_spot_v1", null)
            if (!raw.isNullOrBlank()) ConvoyCampSpot.fromJson(JSONObject(raw)) else null
        }.getOrNull()
        _nightRoadDimmer.value = safeGetBoolean("night_road_dimmer_v1", false)
        _towerOperatorFilter.value = safeGetInt("tower_operator_filter_v1", 0)
        _hiddenDesertCategories.value = safePrefs()?.getStringSet("hidden_desert_cats_v1", emptySet())?.toSet() ?: emptySet()
        _useMetricUnits.value = safeGetBoolean("use_metric_units_v1", true)
        _autoScreenLock.value = safeGetBoolean("auto_screen_lock_v1", false)
        _lockNorthUpOnRaster.value = safeGetBoolean("lock_north_up_raster_v1", true)
        _showSpeedElevationBar.value = safeGetBoolean("show_speed_elevation_bar_v1", true)
    }

    fun setUseMetricUnits(metric: Boolean) {
        _useMetricUnits.value = metric
        editPrefs { putBoolean("use_metric_units_v1", metric) }
    }

    fun setAutoScreenLock(autoLock: Boolean) {
        _autoScreenLock.value = autoLock
        editPrefs { putBoolean("auto_screen_lock_v1", autoLock) }
    }

    fun setLockNorthUpOnRaster(locked: Boolean) {
        _lockNorthUpOnRaster.value = locked
        editPrefs { putBoolean("lock_north_up_raster_v1", locked) }
    }

    fun setShowSpeedElevationBar(show: Boolean) {
        _showSpeedElevationBar.value = show
        editPrefs { putBoolean("show_speed_elevation_bar_v1", show) }
    }

    fun setDesertCategoryVisible(groupId: String, visible: Boolean) {
        val next = if (visible) _hiddenDesertCategories.value - groupId else _hiddenDesertCategories.value + groupId
        _hiddenDesertCategories.value = next
        editPrefs { putStringSet("hidden_desert_cats_v1", next) }
    }

    fun toggleDesertCategory(groupId: String) {
        setDesertCategoryVisible(groupId, groupId in _hiddenDesertCategories.value)
    }

    fun setTowerOperatorFilter(net: Int) {
        _towerOperatorFilter.value = net
        editPrefs { putInt("tower_operator_filter_v1", net) }
    }

    fun setNightRoadDimmer(enabled: Boolean) {
        _nightRoadDimmer.value = enabled
        editPrefs { putBoolean("night_road_dimmer_v1", enabled) }
    }

    fun addCustomConvoyMessage(text: String) {
        val clean = text.trim().take(64)
        if (clean.isEmpty()) return
        val next = (_customConvoyMessages.value + clean).distinct().take(24)
        _customConvoyMessages.value = next
        editPrefs { putString("convoy_custom_msgs_v1", ConvoyProtocolCodec.serializeCustomMessages(next)) }
    }

    fun removeCustomConvoyMessage(text: String) {
        val next = _customConvoyMessages.value.filterNot { it == text }
        _customConvoyMessages.value = next
        editPrefs { putString("convoy_custom_msgs_v1", ConvoyProtocolCodec.serializeCustomMessages(next)) }
    }

    fun setSavedCampSpot(spot: ConvoyCampSpot?) {
        _savedCampSpot.value = spot
        editPrefs {
            if (spot == null) remove("convoy_camp_spot_v1")
            else putString("convoy_camp_spot_v1", spot.toJson().toString())
        }
    }

    var convoyOfflineMembersJson: String
        get() = safeGetString("convoy_offline_members_v1", "") ?: ""
        set(v) = editPrefs { putString("convoy_offline_members_v1", v) }

    var convoySeparationAlertMeters: Int
        get() = safeGetInt("convoy_sep_alert_m", 2000).coerceIn(300, 20_000)
        set(v) = editPrefs { putInt("convoy_sep_alert_m", v.coerceIn(300, 20_000)) }

    fun updateDashcamConfig(cfg: DashcamConfig) {
        _dashcamConfig.value = cfg
        editPrefs { putString("dashcam_config_v1", cfg.toJson().toString()) }
    }

    fun setUiLayoutStyle(style: UiLayoutStyle) {
        _uiLayoutStyle.value = style
        editPrefs { putString("ui_layout_style_v1", style.id) }
    }

    fun setDrivingEnvMode(env: DrivingEnvMode) {
        _drivingEnvMode.value = env
        if (::prefs.isInitialized) {
            prefs.edit().putString("driving_env_mode", env.id).apply()
        }
    }

    fun setAutoHideHud(enabled: Boolean) {
        _autoHideHud.value = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("auto_hide_hud", enabled).apply()
        }
    }

    fun setCarCockpitMode(enabled: Boolean) {
        _carCockpitMode.value = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("car_cockpit_mode", enabled).apply()
        }
    }

    fun setAutoParkOnBtDisconnect(enabled: Boolean) {
        _autoParkOnBtDisconnect.value = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("auto_park_bt", enabled).apply()
        }
    }

    fun saveParkingSpot(record: ParkingSpotRecord) {
        _parkingSpot.value = record
        if (::prefs.isInitialized) {
            prefs.edit().putString("parking_spot_v1", record.toJson().toString()).apply()
        }
    }

    fun updateParkingDetails(floorLabel: String, pillarCode: String, note: String, photoPath: String? = null) {
        val cur = _parkingSpot.value ?: return
        val next = cur.copy(
            floorLabel = floorLabel.trim().take(24),
            pillarCode = pillarCode.trim().take(24),
            note = note.trim().take(120),
            photoPath = photoPath ?: cur.photoPath
        )
        saveParkingSpot(next)
    }

    fun clearParkingSpot() {
        val oldPhoto = _parkingSpot.value?.photoPath.orEmpty()
        if (oldPhoto.isNotBlank() && FileStore.isConfinedInsideFilesDir(oldPhoto)) {
            runCatching { File(oldPhoto).delete() }
        }
        _parkingSpot.value = null
        editPrefs { remove("parking_spot_v1") }
    }

    fun setMode(m: AppMode) {
        _mode.value = m
        val str = when (m) {
            AppMode.CAR -> "car"
            AppMode.PHONE -> "phone"
            AppMode.PICKER -> null
        }
        editPrefs { putString("mode", str) }
    }

    fun ensureCarId(): String {
        val existing = safeGetString("car_id", null)
        if (!existing.isNullOrBlank()) return existing
        val rnd = SecureRandom()
        val hex = "0123456789abcdef"
        val id = buildString(40) {
            repeat(40) { append(hex[rnd.nextInt(16)]) }
        }
        editPrefs { putString("car_id", id) }
        return id
    }

    var carId: String
        get() = safeGetString("car_id", "") ?: ""
        set(value) = editPrefs { putString("car_id", value) }

    var carName: String
        get() = safeGetString("car_name", "سيارتي") ?: "سيارتي"
        set(value) = editPrefs { putString("car_name", value.ifBlank { "سيارتي" }) }

    var pairJson: String?
        get() = safeGetString("pair", null)
        set(value) = editPrefs { putString("pair", value) }

    var activeConvoyCode: String?
        get() = safeGetString("active_convoy_code", null)
        set(value) = editPrefs { putString("active_convoy_code", value) }

    var convoyDisplayName: String
        get() = safeGetString("convoy_display_name", "") ?: ""
        set(value) = editPrefs { putString("convoy_display_name", value.take(40)) }

    var updateRepo: String
        get() {
            val saved = safeGetString("update_repo", null)?.trim().orEmpty()
            return if (saved.isNotEmpty()) saved else com.example.sayarati.BuildConfig.UPDATE_REPO
        }
        set(value) = editPrefs { putString("update_repo", value.trim().take(120)) }

    fun armGuard(lat: Double, lng: Double, armedAtMs: Long = System.currentTimeMillis()) {
        _guardEnabled.value = true
        editPrefs {
            putBoolean("guard_enabled", true)
            putString("guard_lat", lat.toString())
            putString("guard_lng", lng.toString())
            putLong("guard_armed_at", armedAtMs)
        }
    }

    fun disarmGuard() {
        _guardEnabled.value = false
        editPrefs {
            putBoolean("guard_enabled", false)
            remove("guard_lat")
            remove("guard_lng")
            putLong("guard_armed_at", 0L)
        }
    }

    fun setAutoGuardOnPark(on: Boolean) {
        _autoGuardOnPark.value = on
        editPrefs { putBoolean("auto_guard_on_park", on) }
    }

    val guardAnchor: Pt?
        get() {
            if (!_guardEnabled.value) return null
            val la = safeGetString("guard_lat", null)?.toDoubleOrNull() ?: return null
            val lo = safeGetString("guard_lng", null)?.toDoubleOrNull() ?: return null
            val t = safeGetLong("guard_armed_at", 0L)
            return Pt(la, lo, t)
        }

    val guardArmedAt: Long
        get() = safeGetLong("guard_armed_at", 0L)

    var lastHandledIgnitionAt: Long
        get() = safeGetLong("last_handled_ignition_at", 0L)
        set(value) = editPrefs { putLong("last_handled_ignition_at", value) }

    var lastHandledMotionAt: Long
        get() = safeGetLong("last_handled_motion_at", 0L)
        set(value) = editPrefs { putLong("last_handled_motion_at", value) }

    var tripStartMs: Long
        get() {
            val saved = safeGetLong("trip_start", -1L)
            return if (saved > 0) saved else System.currentTimeMillis() - 12L * 3600L * 1000L
        }
        set(value) = editPrefs { putLong("trip_start", value) }

    var followModeIndex: Int
        get() = safeGetInt("follow_mode", FollowMode.FIXED.ordinal).coerceIn(1, 3)
        set(value) = editPrefs { putInt("follow_mode", value.coerceIn(1, 3)) }

    var speedFallback: Int
        get() = safeGetInt("speed_fallback", 140).coerceIn(40, 220)
        set(value) = editPrefs { putInt("speed_fallback", value.coerceIn(40, 220)) }

    var mapTheme: String
        get() = safeGetString("map_theme", "sahara") ?: "sahara"
        set(value) = editPrefs { putString("map_theme", value) }

    var dayMapTheme: String
        get() = safeGetString("day_map_theme", null)?.takeIf { it != "night" }
            ?: mapTheme.takeIf { it != "night" } ?: "sahara"
        set(value) {
            if (value != "night") editPrefs { putString("day_map_theme", value) }
        }

    fun setDisplayMode(mode: DisplayMode) {
        _displayMode.value = mode
        val str = when (mode) {
            DisplayMode.AUTO -> "auto"
            DisplayMode.DAY -> "day"
            DisplayMode.NIGHT -> "night"
        }
        editPrefs { putString("display_mode", str) }
    }

    var mapBase: String
        get() = safeGetString("map_base", null) ?: "openfreemap_vector"
        set(value) = editPrefs { putString("map_base", value) }

    var googleRoadDirectTiles: Boolean
        get() = safeGetBoolean("google_road_direct_tiles", true)
        set(value) = editPrefs { putBoolean("google_road_direct_tiles", value) }

    var mapOverlays: Set<String>
        get() {
            val saved = safePrefs()?.getStringSet("map_overlays_v2", null)
                ?: return setOf("trail", "pins", "names", "tracks", "hazards")
            return if (!safeGetBoolean("hazards_overlay_migrated", false)) {
                saved + "hazards"
            } else saved
        }
        set(value) {
            editPrefs {
                putStringSet("map_overlays_v2", value)
                putBoolean("hazards_overlay_migrated", true)
            }
        }

    var lastHazardType: String
        get() = safeGetString("last_hazard_type", "bump") ?: "bump"
        set(value) = editPrefs { putString("last_hazard_type", value) }

    fun loadCachedHazards(): List<RoadHazard> {
        val out = mutableListOf<RoadHazard>()
        FileStore.readAll("road_hazards_cache.jsonl").forEach { o ->
            runCatching { out.add(RoadHazard.fromJson(o)) }
        }
        return out
    }

    fun saveCachedHazards(list: List<RoadHazard>) {
        FileStore.writeAll("road_hazards_cache.jsonl", list.take(500).map { it.toJson() })
    }

    private fun loadRecentSearchesFromPrefs(): List<String> {
        val raw = safeGetString("recent_searches_v1", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).trim().takeIf { it.isNotEmpty() }
            }.distinct().take(6)
        }.getOrDefault(emptyList())
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim().take(60)
        if (clean.length < 2) return
        val next = (listOf(clean) + _recentSearches.value.filterNot { it.equals(clean, ignoreCase = true) }).take(6)
        _recentSearches.value = next
        val arr = JSONArray()
        next.forEach { arr.put(it) }
        editPrefs { putString("recent_searches_v1", arr.toString()) }
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        editPrefs { remove("recent_searches_v1") }
    }

    var customMapsJson: String
        get() = safeGetString("custom_maps", "[]") ?: "[]"
        set(value) = editPrefs { putString("custom_maps", value) }

    var namesCells: Set<String>
        get() = safePrefs()?.getStringSet("names_cells4", emptySet()) ?: emptySet()
        set(value) = editPrefs { putStringSet("names_cells4", value) }

    var majorPoiCells: Set<String>
        get() = safePrefs()?.getStringSet("poi_cells1", emptySet()) ?: emptySet()
        set(value) = editPrefs { putStringSet("poi_cells1", value) }

    fun updateUi(opacity: Float = _ui.value.opacity, tone: Float = _ui.value.tone) {
        val next = UiAppearance(opacity.coerceIn(0.15f, 1f), tone.coerceIn(0f, 1f))
        _ui.value = next
        editPrefs {
            putFloat("ui_opacity", next.opacity)
            putFloat("ui_tone", next.tone)
        }
    }

    fun updateCarIcon(
        modelId: String = _carIcon.value.modelId,
        colorHex: String = _carIcon.value.colorHex,
        size: Float = _carIcon.value.size,
        rotate: Boolean = _carIcon.value.rotate,
        cone: Boolean = _carIcon.value.cone
    ) {
        val next = CarIconConfig(modelId, colorHex, size.coerceIn(0.5f, 2.5f), rotate, cone)
        _carIcon.value = next
        editPrefs {
            putString("car_icon_model", next.modelId)
            putString("car_icon_color", next.colorHex)
            putFloat("car_icon_size", next.size)
            putBoolean("car_icon_rotate", next.rotate)
            putBoolean("car_icon_cone", next.cone)
        }
    }

    fun updateMapVisual(
        searchPinScale: Float = _mapVisual.value.searchPinScale,
        searchPinColor: String = _mapVisual.value.searchPinColor,
        savedPinScale: Float = _mapVisual.value.savedPinScale,
        routeColorHex: String = _mapVisual.value.routeColorHex,
        routePassedColorHex: String = _mapVisual.value.routePassedColorHex,
        routeWidth: Float = _mapVisual.value.routeWidth
    ) {
        val next = MapVisualConfig(
            searchPinScale = searchPinScale.coerceIn(0.9f, 2.0f),
            searchPinColor = searchPinColor,
            savedPinScale = savedPinScale.coerceIn(0.9f, 2.0f),
            routeColorHex = routeColorHex,
            routePassedColorHex = routePassedColorHex,
            routeWidth = routeWidth.coerceIn(5.0f, 13.0f)
        )
        _mapVisual.value = next
        editPrefs {
            putFloat("vis_search_pin_scale", next.searchPinScale)
            putString("vis_search_pin_color", next.searchPinColor)
            putFloat("vis_saved_pin_scale", next.savedPinScale)
            putString("vis_route_color", next.routeColorHex)
            putString("vis_route_passed_color", next.routePassedColorHex)
            putFloat("vis_route_width", next.routeWidth)
        }
    }

    fun setGpsRaw(raw: Boolean) {
        _gpsRaw.value = raw
        editPrefs { putBoolean("gps_raw_v2", raw) }
    }

    fun setAwakeAlways(always: Boolean) {
        _awakeAlways.value = always
        editPrefs { putBoolean("awake_always", always) }
    }

    fun setMeshEnabled(enabled: Boolean) {
        _meshEnabled.value = enabled
        editPrefs { putBoolean("mesh_enabled", enabled) }
    }

    fun incrementMeshHelped() {
        val next = _meshHelpedCount.value + 1
        _meshHelpedCount.value = next
        editPrefs { putInt("mesh_helped_count", next) }
    }

    fun setEmergencyPhone(phone: String) {
        val clean = phone.trim().take(24)
        _emergencyPhone.value = clean
        editPrefs { putString("emergency_phone", clean) }
    }

    private fun loadPairedBleTagFromPrefs(): BleTagConfig? {
        val raw = safeGetString("paired_ble_tag_json", null) ?: return null
        if (raw.isBlank()) return null
        val o = JSONObject(raw)
        val addr = o.optString("address", "").trim().uppercase()
        val key = o.optString("beaconKey", "").trim().lowercase()
        if (addr.isBlank() && key.isBlank()) return null
        return BleTagConfig(
            address = addr,
            name = o.optString("name", "قطعة التتبع").trim().ifBlank { "قطعة التتبع" },
            tagType = o.optString("tagType", "ble").trim().ifBlank { "ble" },
            beaconKey = key,
            pairedAt = o.optLong("pairedAt", 0L)
        )
    }

    fun setPairedBleTag(tag: BleTagConfig?) {
        _pairedBleTag.value = tag
        if (tag == null) {
            editPrefs { remove("paired_ble_tag_json") }
        } else {
            val json = JSONObject().apply {
                put("address", tag.address.trim().uppercase())
                put("name", tag.name.trim().take(48).ifBlank { "قطعة التتبع" })
                put("tagType", tag.tagType.trim().ifBlank { "ble" })
                put("beaconKey", tag.beaconKey.trim().lowercase())
                put("pairedAt", if (tag.pairedAt > 0L) tag.pairedAt else System.currentTimeMillis())
            }.toString()
            editPrefs { putString("paired_ble_tag_json", json) }
        }
    }

    fun clearPairedBleTag() = setPairedBleTag(null)

    // ---- External OBD-II / Traccar Backup Tracker ----
    private fun loadTraccarConfigFromPrefs(): TraccarConfig {
        val raw = safeGetString("traccar_config_json_v1", null) ?: return TraccarConfig()
        if (raw.isBlank()) return TraccarConfig()
        val o = JSONObject(raw)
        return TraccarConfig(
            enabled = o.optBoolean("enabled", false),
            serverUrl = o.optString("serverUrl", "").trim(),
            token = o.optString("token", "").trim(),
            email = o.optString("email", "").trim(),
            password = o.optString("password", ""),
            deviceId = o.optString("deviceId", "").trim()
        )
    }

    fun updateTraccarConfig(cfg: TraccarConfig) {
        val normalized = cfg.copy(
            serverUrl = cfg.serverUrl.trim().trimEnd('/'),
            token = cfg.token.trim(),
            email = cfg.email.trim(),
            deviceId = cfg.deviceId.trim()
        )
        _traccarConfig.value = normalized
        val json = JSONObject().apply {
            put("enabled", normalized.enabled)
            put("serverUrl", normalized.serverUrl)
            put("token", normalized.token)
            put("email", normalized.email)
            put("password", normalized.password)
            put("deviceId", normalized.deviceId)
        }.toString()
        editPrefs { putString("traccar_config_json_v1", json) }
    }

    fun clearTraccarConfig() {
        _traccarConfig.value = TraccarConfig()
        editPrefs { remove("traccar_config_json_v1") }
    }

    // ---- Owner Anti-Theft PIN Lock & Stolen Mode Persistence ----
    private fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("sayarati_pin_v1:${pin.trim()}".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun setSecurityPin(rawPin: String): Boolean {
        val digits = rawPin.trim()
        if (digits.length !in 4..8 || !digits.all { it.isDigit() }) return false
        val hashed = hashPin(digits)
        editPrefs { putString("security_pin_hash_v1", hashed) }
        _hasSecurityPin.value = true
        return true
    }

    fun clearSecurityPin() {
        editPrefs { remove("security_pin_hash_v1") }
        _hasSecurityPin.value = false
    }

    fun verifySecurityPin(input: String): Boolean {
        val stored = safeGetString("security_pin_hash_v1", null)
        if (stored.isNullOrBlank()) return false
        val candidate = hashPin(input)
        return MessageDigest.isEqual(
            stored.toByteArray(Charsets.UTF_8),
            candidate.toByteArray(Charsets.UTF_8)
        )
    }

    fun setCarStolenModeActive(active: Boolean) {
        _carStolenModeActive.value = active
        editPrefs { putBoolean("car_stolen_mode_v1", active) }
    }

    // ---- Customizable Bottom Tabs ----
    fun allTabs(phone: Boolean): List<TabDef> = if (phone) phoneTabs else carTabs

    private fun defaultOnTabs(phone: Boolean): Set<String> =
        if (phone) setOf("trip", "wild", "map", "search", "more")
        else setOf("trip", "history", "wild", "map", "more")

    fun tabOrder(phone: Boolean): List<String> {
        val all = allTabs(phone)
        val key = if (phone) "tabs_order_phone" else "tabs_order_car"
        val raw = safeGetString(key, null)
        if (raw.isNullOrBlank()) return all.map { it.id }
        val known = raw.split(",").filter { id -> all.any { it.id == id } }.toMutableList()
        for (t in all) if (t.id !in known) known.add(t.id)
        return known
    }

    fun tabEnabled(phone: Boolean): Set<String> {
        val all = allTabs(phone)
        val key = if (phone) "tabs_on_phone_v2" else "tabs_on_car"
        val set = safePrefs()?.getStringSet(key, null)
        val out = (set?.filter { id -> all.any { it.id == id } }?.toMutableSet())
            ?: defaultOnTabs(phone).toMutableSet()
        out.add("more")
        return out
    }

    fun visibleTabs(phone: Boolean): List<TabDef> {
        val all = allTabs(phone).associateBy { it.id }
        val enabled = tabEnabled(phone)
        return tabOrder(phone).filter { it in enabled }.mapNotNull { all[it] }
    }

    fun toggleTab(phone: Boolean, id: String, value: Boolean): Boolean {
        if (id == "more") return false
        val enabled = tabEnabled(phone).toMutableSet()
        if (value && enabled.size >= MAX_TABS) return false
        if (value) enabled.add(id) else enabled.remove(id)
        val key = if (phone) "tabs_on_phone_v2" else "tabs_on_car"
        editPrefs { putStringSet(key, enabled) }
        _tabsRev.value++
        return true
    }

    fun moveTab(phone: Boolean, from: Int, to: Int) {
        val order = tabOrder(phone).toMutableList()
        if (from !in order.indices || to !in order.indices) return
        val item = order.removeAt(from)
        order.add(to, item)
        val key = if (phone) "tabs_order_phone" else "tabs_order_car"
        editPrefs { putString(key, order.joinToString(",")) }
        _tabsRev.value++
    }

    fun resetTabs(phone: Boolean) {
        val orderKey = if (phone) "tabs_order_phone" else "tabs_order_car"
        val onKey = if (phone) "tabs_on_phone_v2" else "tabs_on_car"
        editPrefs { remove(orderKey); remove(onKey) }
        _tabsRev.value++
    }

    // ---- Free-Move & Resizable HUD Layout & Custom Pinned Shortcuts (Car & Phone Independently) ----
    val coreDetachedKeys: List<String> = listOf(
        "core_zoom_in",
        "core_zoom_out",
        "core_3d",
        "core_locate",
        "core_car",
        "core_hazard"
    )

    fun defaultHudLayout(phone: Boolean): HudLayoutState {
        val coreX = if (phone) 0.095f else 0.925f
        val coreBaseY = if (phone) 0.30f else 0.32f
        val stepY = if (phone) 0.072f else 0.076f
        return HudLayoutState(
            widgets = mapOf(
                "top_header" to HudAnchor(xFrac = 0.50f, yFrac = if (phone) 0.085f else 0.075f, scale = 1.0f),
                "coords" to HudAnchor(xFrac = 0.50f, yFrac = if (phone) 0.175f else 0.17f, scale = 1.0f),
                "top_bar" to HudAnchor(xFrac = 0.50f, yFrac = if (phone) 0.125f else 0.115f, scale = 1.0f),
                "bottom_bar" to HudAnchor(xFrac = 0.50f, yFrac = 0.895f, scale = 1.0f),
                "compass" to HudAnchor(xFrac = if (phone) 0.11f else 0.24f, yFrac = if (phone) 0.20f else 0.20f, scale = 1.0f),
                "core_controls" to HudAnchor(xFrac = coreX, yFrac = if (phone) 0.49f else 0.52f, scale = 1.0f),
                "core_zoom_in" to HudAnchor(xFrac = coreX, yFrac = (coreBaseY + stepY * 0).coerceIn(0.16f, 0.82f), scale = 1.0f),
                "core_zoom_out" to HudAnchor(xFrac = coreX, yFrac = (coreBaseY + stepY * 1).coerceIn(0.16f, 0.82f), scale = 1.0f),
                "core_3d" to HudAnchor(xFrac = coreX, yFrac = (coreBaseY + stepY * 2).coerceIn(0.16f, 0.82f), scale = 1.0f),
                "core_locate" to HudAnchor(xFrac = coreX, yFrac = (coreBaseY + stepY * 3).coerceIn(0.16f, 0.82f), scale = 1.0f),
                "core_car" to HudAnchor(xFrac = coreX, yFrac = (coreBaseY + stepY * 4).coerceIn(0.16f, 0.82f), scale = 1.0f),
                "core_hazard" to HudAnchor(xFrac = coreX, yFrac = (coreBaseY + stepY * 5).coerceIn(0.16f, 0.82f), scale = 1.0f),
                "side_controls" to HudAnchor(xFrac = if (phone) 0.905f else 0.82f, yFrac = if (phone) 0.54f else 0.56f, scale = 1.0f),
                "speed" to HudAnchor(xFrac = if (phone) 0.14f else 0.18f, yFrac = if (phone) 0.77f else 0.78f, scale = 1.0f),
                "ai_advisor" to HudAnchor(xFrac = if (phone) 0.905f else 0.82f, yFrac = if (phone) 0.27f else 0.23f, scale = 1.0f)
            ),
            shortcuts = emptyList(),
            coreRailDetached = false
        )
    }

    fun hudLayoutFlow(phone: Boolean): StateFlow<HudLayoutState> =
        if (phone) _hudLayoutPhone else _hudLayoutCar

    private fun hudPrefKey(phone: Boolean): String =
        if (phone) "hud_layout_phone_v4" else "hud_layout_car_v4"

    private fun hudLegacyPrefKey(phone: Boolean): String =
        if (phone) "hud_layout_phone_v3" else "hud_layout_car_v3"

    private fun loadHudLayout(phone: Boolean): HudLayoutState {
        val defaults = defaultHudLayout(phone)
        val raw = safeGetString(hudPrefKey(phone), null)
        if (raw == null) {
            // Migrate any user-pinned shortcuts cleanly from v3/v2 while applying fresh non-overlapping v4 widget positions
            val legacyRaw = safeGetString(hudLegacyPrefKey(phone), null)
                ?: safeGetString(if (phone) "hud_layout_phone_v2" else "hud_layout_car_v2", null)
                ?: return defaults
            return runCatching {
                val root = JSONObject(legacyRaw)
                val sList = mutableListOf<CustomShortcutPin>()
                val sArr = root.optJSONArray("shortcuts")
                if (sArr != null) {
                    for (i in 0 until sArr.length()) {
                        val o = sArr.optJSONObject(i) ?: continue
                        val id = o.optString("id", "").trim()
                        if (id.isNotEmpty()) {
                            val xF = o.optDouble("x", if (i < 5) 0.25 else 0.42).toFloat().coerceIn(0.0f, 1.0f)
                            val yF = o.optDouble("y", (0.34 + (i % 5) * 0.11)).toFloat().coerceIn(0.0f, 1.0f)
                            val sc = o.optDouble("s", 1.0).toFloat().coerceIn(0.55f, 1.65f)
                            sList.add(CustomShortcutPin(id = id, xFrac = xF, yFrac = yF, scale = sc))
                        }
                    }
                }
                defaults.copy(shortcuts = sList)
            }.getOrDefault(defaults)
        }
        return runCatching {
            val root = JSONObject(raw)
            val wMap = defaults.widgets.toMutableMap()
            val wObj = root.optJSONObject("widgets")
            if (wObj != null) {
                val it = wObj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val o = wObj.optJSONObject(k) ?: continue
                    val x = o.optDouble("x", Double.NaN)
                    val y = o.optDouble("y", Double.NaN)
                    val s = o.optDouble("s", 1.0).toFloat().coerceIn(0.55f, 1.65f)
                    if (!x.isNaN() && !y.isNaN()) {
                        wMap[k] = HudAnchor(
                            xFrac = x.toFloat().coerceIn(0.0f, 1.0f),
                            yFrac = y.toFloat().coerceIn(0.0f, 1.0f),
                            scale = s
                        )
                    }
                }
            }
            val sList = mutableListOf<CustomShortcutPin>()
            val sArr = root.optJSONArray("shortcuts")
            if (sArr != null) {
                for (i in 0 until sArr.length()) {
                    val o = sArr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    if (id.isNotEmpty()) {
                        sList.add(
                            CustomShortcutPin(
                                id = id,
                                xFrac = o.optDouble("x", 0.25).toFloat().coerceIn(0.0f, 1.0f),
                                yFrac = o.optDouble("y", 0.45).toFloat().coerceIn(0.0f, 1.0f),
                                scale = o.optDouble("s", 1.0).toFloat().coerceIn(0.55f, 1.65f)
                            )
                        )
                    }
                }
            }
            val coreDetached = root.optBoolean("coreDetached", false)
            HudLayoutState(widgets = wMap, shortcuts = sList, coreRailDetached = coreDetached)
        }.getOrDefault(defaults)
    }

    private fun saveHudLayout(phone: Boolean, state: HudLayoutState) {
        val root = JSONObject()
        val wObj = JSONObject()
        state.widgets.forEach { (k, v) ->
            wObj.put(
                k,
                JSONObject()
                    .put("x", v.xFrac.toDouble())
                    .put("y", v.yFrac.toDouble())
                    .put("s", v.scale.toDouble())
            )
        }
        val sArr = JSONArray()
        state.shortcuts.forEach { s ->
            sArr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("x", s.xFrac.toDouble())
                    .put("y", s.yFrac.toDouble())
                    .put("s", s.scale.toDouble())
            )
        }
        root.put("widgets", wObj)
            .put("shortcuts", sArr)
            .put("coreDetached", state.coreRailDetached)
        editPrefs { putString(hudPrefKey(phone), root.toString()) }
        if (phone) _hudLayoutPhone.value = state else _hudLayoutCar.value = state
    }

    fun toggleCoreRailDetached(phone: Boolean): Boolean {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val nextDetached = !cur.coreRailDetached
        val nextWidgets = cur.widgets.toMutableMap()
        if (nextDetached) {
            // Seed the 6 individual core buttons cleanly centered along the unified rail's current position
            val rail = cur.widgets["core_controls"] ?: defaultHudLayout(phone).widgets["core_controls"]
                ?: HudAnchor(if (phone) 0.095f else 0.925f, 0.49f, 1.0f)
            val stepY = (0.072f * rail.scale).coerceIn(0.055f, 0.095f)
            val startY = (rail.yFrac - stepY * 2.5f).coerceIn(0.16f, 0.44f)
            coreDetachedKeys.forEachIndexed { idx, key ->
                nextWidgets[key] = HudAnchor(
                    xFrac = rail.xFrac.coerceIn(0.05f, 0.95f),
                    yFrac = (startY + stepY * idx).coerceIn(0.14f, 0.84f),
                    scale = rail.scale
                )
            }
        }
        saveHudLayout(phone, cur.copy(widgets = nextWidgets, coreRailDetached = nextDetached))
        return nextDetached
    }

    fun moveHudWidget(phone: Boolean, key: String, xFrac: Float, yFrac: Float) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val existingScale = cur.widgets[key]?.scale ?: 1.0f
        val nextWidgets = cur.widgets.toMutableMap()
        nextWidgets[key] = HudAnchor(xFrac.coerceIn(0.0f, 1.0f), yFrac.coerceIn(0.0f, 1.0f), existingScale)
        saveHudLayout(phone, cur.copy(widgets = nextWidgets))
    }

    fun scaleHudWidget(phone: Boolean, key: String, scale: Float) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val existing = cur.widgets[key] ?: defaultHudLayout(phone).widgets[key] ?: HudAnchor(0.5f, 0.5f, 1.0f)
        val nextWidgets = cur.widgets.toMutableMap()
        nextWidgets[key] = existing.copy(scale = scale.coerceIn(0.55f, 1.65f))
        saveHudLayout(phone, cur.copy(widgets = nextWidgets))
    }

    fun addHudShortcut(phone: Boolean, shortcutId: String) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        if (cur.shortcuts.any { it.id == shortcutId }) return
        val idx = cur.shortcuts.size
        val xFrac = if (idx < 5) 0.25f else if (idx < 10) 0.42f else 0.58f
        val yFrac = (0.34f + (idx % 5) * 0.11f).coerceIn(0.20f, 0.76f)
        val next = cur.copy(shortcuts = cur.shortcuts + CustomShortcutPin(shortcutId, xFrac, yFrac, 1.0f))
        saveHudLayout(phone, next)
    }

    fun moveHudShortcut(phone: Boolean, shortcutId: String, xFrac: Float, yFrac: Float) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val next = cur.copy(
            shortcuts = cur.shortcuts.map {
                if (it.id == shortcutId) it.copy(
                    xFrac = xFrac.coerceIn(0.0f, 1.0f),
                    yFrac = yFrac.coerceIn(0.0f, 1.0f)
                ) else it
            }
        )
        saveHudLayout(phone, next)
    }

    fun scaleHudShortcut(phone: Boolean, shortcutId: String, scale: Float) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val next = cur.copy(
            shortcuts = cur.shortcuts.map {
                if (it.id == shortcutId) it.copy(scale = scale.coerceIn(0.55f, 1.65f)) else it
            }
        )
        saveHudLayout(phone, next)
    }

    fun removeHudShortcut(phone: Boolean, shortcutId: String) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val next = cur.copy(shortcuts = cur.shortcuts.filterNot { it.id == shortcutId })
        saveHudLayout(phone, next)
    }

    fun resetHudLayout(phone: Boolean) {
        val cur = if (phone) _hudLayoutPhone.value else _hudLayoutCar.value
        val defaults = defaultHudLayout(phone)
        val tidyShortcuts = cur.shortcuts.mapIndexed { idx, s ->
            val xFrac = if (idx < 5) 0.25f else 0.42f
            val yFrac = (0.34f + (idx % 5) * 0.11f).coerceIn(0.20f, 0.76f)
            s.copy(xFrac = xFrac, yFrac = yFrac, scale = 1.0f)
        }
        saveHudLayout(phone, defaults.copy(shortcuts = tidyShortcuts))
    }

    // ---- Pins & Sync ----
    private fun loadPinsFromPrefs(): List<Pin> {
        val out = mutableListOf<Pin>()
        runCatching {
            val arr = JSONArray(safeGetString("pins", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                out.add(Pin.fromJson(arr.getJSONObject(i)))
            }
        }
        return out
    }

    private fun savePinsToPrefs(list: List<Pin>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        editPrefs { putString("pins", arr.toString()) }
        _pins.value = list
    }

    private fun loadTombs(): MutableMap<String, Long> {
        val out = mutableMapOf<String, Long>()
        runCatching {
            val obj = JSONObject(safeGetString("pins_del", "{}") ?: "{}")
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                out[k] = obj.optLong(k, 0L)
            }
        }
        return out
    }

    private fun saveTombs(tombs: Map<String, Long>) {
        val obj = JSONObject()
        tombs.forEach { (k, v) -> obj.put(k, v) }
        editPrefs { putString("pins_del", obj.toString()) }
    }

    fun addPin(
        name: String,
        lat: Double,
        lng: Double,
        icon: String,
        category: String = "",
        notes: String = ""
    ): Pin {
        val now = System.currentTimeMillis()
        val id = "p${now.toString(36)}${SecureRandom().nextInt(1 shl 30).toString(36)}"
        val pin = Pin(
            id = id,
            name = name.trim().ifEmpty { "مكان محفوظ" },
            icon = icon.ifBlank { "pin" },
            lat = lat,
            lng = lng,
            t = now,
            u = now,
            category = category.trim(),
            notes = notes.trim()
        )
        savePinsToPrefs(_pins.value + pin)
        return pin
    }

    fun updatePin(
        id: String,
        name: String,
        icon: String,
        category: String,
        notes: String
    ): Pin? {
        val now = System.currentTimeMillis()
        var updated: Pin? = null
        val next = _pins.value.map { p ->
            if (p.id == id) {
                p.copy(
                    name = name.trim().ifEmpty { p.name },
                    icon = icon.ifBlank { p.icon },
                    category = category.trim(),
                    notes = notes.trim(),
                    u = now
                ).also { updated = it }
            } else p
        }
        savePinsToPrefs(next)
        return updated
    }

    fun updatePinIcon(id: String, icon: String) {
        val now = System.currentTimeMillis()
        val next = _pins.value.map { if (it.id == id) it.copy(icon = icon, u = now) else it }
        savePinsToPrefs(next)
    }

    fun removePin(id: String) {
        val tombs = loadTombs()
        tombs[id] = System.currentTimeMillis()
        saveTombs(tombs)
        savePinsToPrefs(_pins.value.filterNot { it.id == id })
    }

    fun replacePinsFromCloud(cloudPins: List<Pin>) {
        val localById = _pins.value.associateBy { it.id }
        val enriched = cloudPins.map { cp ->
            val local = localById[cp.id]
            if (local != null) {
                cp.copy(
                    category = cp.category.ifBlank { local.category },
                    notes = cp.notes.ifBlank { local.notes }
                )
            } else cp
        }
        if (enriched != _pins.value) {
            savePinsToPrefs(enriched)
        }
    }

    // ---- Trip Custom Names & Deleted Trips Persistence ----
    fun getTripCustomNames(): Map<String, String> {
        val out = mutableMapOf<String, String>()
        runCatching {
            val obj = JSONObject(safeGetString("trip_custom_names_v1", "{}") ?: "{}")
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (v.isNotEmpty()) out[k] = v
            }
        }
        return out
    }

    fun setTripCustomName(tripId: String, name: String) {
        val map = getTripCustomNames().toMutableMap()
        val clean = name.trim().take(60)
        if (clean.isEmpty()) map.remove(tripId) else map[tripId] = clean
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        editPrefs { putString("trip_custom_names_v1", obj.toString()) }
    }

    fun getDeletedTripIds(): Set<String> {
        return runCatching {
            safePrefs()?.getStringSet("deleted_trip_ids_v1", emptySet())?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())
    }

    fun markTripDeleted(tripId: String) {
        val next = getDeletedTripIds() + tripId
        editPrefs { putStringSet("deleted_trip_ids_v1", next) }
    }

    private val syncMutex = Mutex()

    suspend fun syncPinsAndLook(cloud: CloudClient?): Boolean = syncMutex.withLock {
        if (cloud == null) return false
        return withContext(Dispatchers.IO) {
            var changed = false
            runCatching {
                val remote = cloud.getMap("pins")
                if (remote != null) {
                    val tombs = loadTombs()
                    val win = mutableMapOf<String, JSONObject>()
                    fun uOf(o: JSONObject): Long = o.optLong("u", o.optLong("t", 0L))
                    fun consider(o: JSONObject) {
                        val id = o.optString("id")
                        if (id.isEmpty()) return
                        val cur = win[id]
                        if (cur == null || uOf(o) > uOf(cur)) win[id] = o
                    }
                    _pins.value.forEach { consider(it.toJson()) }
                    tombs.forEach { (id, u) ->
                        consider(JSONObject().put("id", id).put("del", true).put("u", u))
                    }
                    val rKeys = remote.keys()
                    while (rKeys.hasNext()) {
                        val rk = rKeys.next()
                        remote.optJSONObject(rk)?.let { consider(it) }
                    }

                    val push = JSONObject()
                    for (w in win.values) {
                        val wid = w.optString("id")
                        val r = remote.optJSONObject(wid)
                        if (r == null || uOf(r) < uOf(w)) push.put(wid, w)
                    }
                    if (push.length() > 0) cloud.patchMap("pins", push)

                    val live = win.values
                        .filter { !it.optBoolean("del", false) }
                        .map { Pin.fromJson(it) }
                        .sortedBy { it.t }
                    val newTombs = win.values
                        .filter { it.optBoolean("del", false) }
                        .associate { it.optString("id") to uOf(it) }
                    if (live != _pins.value) {
                        savePinsToPrefs(live)
                        changed = true
                    }
                    saveTombs(newTombs)
                }

                // Sync Look (pull if remote newer)
                val remoteLook = cloud.getMap("look")
                if (remoteLook != null && remoteLook.length() > 0) {
                    val ru = remoteLook.optLong("u", 0L)
                    val localU = safeGetLong("look_u", 0L)
                    if (ru > localU) {
                        updateCarIcon(
                            modelId = remoteLook.optString("model", _carIcon.value.modelId),
                            colorHex = remoteLook.optString("color", _carIcon.value.colorHex),
                            size = remoteLook.optDouble("size", _carIcon.value.size.toDouble()).toFloat(),
                            rotate = remoteLook.optBoolean("rot", _carIcon.value.rotate),
                            cone = remoteLook.optBoolean("cone", _carIcon.value.cone)
                        )
                        updateUi(
                            opacity = remoteLook.optDouble("opacity", _ui.value.opacity.toDouble()).toFloat(),
                            tone = remoteLook.optDouble("tone", _ui.value.tone.toDouble()).toFloat()
                        )
                        editPrefs { putLong("look_u", ru) }
                        changed = true
                    }
                }
            }
            changed
        }
    }

    suspend fun pushLook(cloud: CloudClient?) {
        if (cloud == null) return
        withContext(Dispatchers.IO) {
            runCatching {
                val u = System.currentTimeMillis()
                val c = _carIcon.value
                val ui = _ui.value
                val body = JSONObject().apply {
                    put("model", c.modelId)
                    put("color", c.colorHex)
                    put("size", c.size.toDouble())
                    put("rot", c.rotate)
                    put("cone", c.cone)
                    put("opacity", ui.opacity.toDouble())
                    put("tone", ui.tone.toDouble())
                    put("u", u)
                }
                if (cloud.putMap("look", body)) {
                    editPrefs { putLong("look_u", u) }
                }
            }
        }
    }

    var towersLastSyncMs: Long
        get() = safeGetLong("towers_last_sync_ms", 0L)
        set(v) = editPrefs { putLong("towers_last_sync_ms", v) }

    var towersOcidSyncMs: Long
        get() = safeGetLong("towers_ocid_sync_ms", 0L)
        set(v) = editPrefs { putLong("towers_ocid_sync_ms", v) }

    var towersTileTimestampsJson: String
        get() = safeGetString("towers_tile_ts_v2", "") ?: ""
        set(v) = editPrefs { putString("towers_tile_ts_v2", v) }
}
