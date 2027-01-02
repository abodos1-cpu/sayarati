package com.example.sayarati.ui.map

import android.animation.ValueAnimator
import com.example.sayarati.model.ConvoyProtocolCodec
import android.content.Context
import android.graphics.RectF
import android.view.animation.LinearInterpolator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Water
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CarIconConfig
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.data.MapVisualConfig
import com.example.sayarati.data.OsmNamesRepo
import com.example.sayarati.graphics.Car3DRenderer
import com.example.sayarati.graphics.MapBitmaps
import com.example.sayarati.model.DrivingEnvMode
import com.example.sayarati.model.FollowMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.IdentifyHit
import com.example.sayarati.model.LiveViewportPoi
import com.example.sayarati.model.MajorPoi
import com.example.sayarati.model.NamedPlace
import com.example.sayarati.model.Pin
import com.example.sayarati.model.Place
import com.example.sayarati.model.Pt
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.Tower
import com.example.sayarati.model.TrafficSegment
import com.example.sayarati.model.TrafficSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource

data class CameraSnapshot(
    val lat: Double = 24.7136,
    val lng: Double = 46.6753,
    val zoom: Double = 11.0,
    val bearing: Float = 0f,
    val tilt: Double = 0.0
)

data class Car3DFrame(
    val visible: Boolean = false,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val relYawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val zoom: Double = 14.0,
    val modelId: String = "arrow",
    val colorInt: Int = 0xFF2563EB.toInt(),
    val sizeScale: Float = 1.0f,
    val showCone: Boolean = true,
    val label: String = ""
)

data class ConvoyMapPin(
    val uid: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val status: String,
    val statusNote: String = "",
    val spd: Long = 0L,
    val isLeader: Boolean = false,
    val isCamp: Boolean = false
)

data class SavedOfflineRegion(
    val id: Long,
    val name: String,
    val kind: String,
    val sizeBytes: Long,
    val isComplete: Boolean,
    val centerLat: Double,
    val centerLng: Double,
    val region: OfflineRegion
)

enum class MapFocusMode { NORMAL, SEARCH, NAVIGATION }

data class DynamicCameraTarget(val zoom: Double, val tilt: Double)

object Nav3dCameraMath {
    /**
     * Computes dynamic speed- and turn-responsive camera zoom and 3D tilt:
     * - Highway speeds pull back zoom and soften tilt for long horizon visibility.
     * - Approaching a turn zooms in and raises 3D tilt to frame the junction & 3D turn chevrons.
     */
    fun computeDynamicCamera(
        speedKmh: Int,
        distToTurnM: Double?,
        navActive: Boolean,
        is3dMode: Boolean
    ): DynamicCameraTarget {
        var zoom = when {
            speedKmh < 15 -> 17.5
            speedKmh < 40 -> 16.9
            speedKmh < 70 -> 16.2
            speedKmh < 100 -> 15.4
            speedKmh < 125 -> 14.8
            else -> 14.4
        }
        if (navActive && distToTurnM != null) {
            zoom += when {
                distToTurnM <= 120.0 -> 1.15
                distToTurnM <= 260.0 -> 0.75
                distToTurnM <= 420.0 -> 0.35
                else -> 0.0
            }
        }
        zoom = zoom.coerceIn(13.5, 18.4)
        val tilt = if (!is3dMode) {
            0.0
        } else when {
            navActive && distToTurnM != null && distToTurnM <= 180.0 -> 63.0
            navActive && distToTurnM != null && distToTurnM <= 360.0 -> 58.0
            speedKmh >= 100 -> 47.0
            speedKmh >= 65 -> 52.0
            else -> 56.0
        }
        return DynamicCameraTarget(zoom = zoom, tilt = tilt)
    }
}

class SayMapController {
    var map: MapLibreMap? = null
        private set
    private var style: Style? = null
    private val ctrlScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var desertRestoreJob: Job? = null

    private val _camera = MutableStateFlow(CameraSnapshot())
    val camera: StateFlow<CameraSnapshot> = _camera.asStateFlow()

    private val _is3dMode = MutableStateFlow(false)
    val is3dMode: StateFlow<Boolean> = _is3dMode.asStateFlow()

    private var buildingsNearTurnFaded: Boolean = false

    private val _car3DFrame = MutableStateFlow(Car3DFrame())
    val car3DFrame: StateFlow<Car3DFrame> = _car3DFrame.asStateFlow()

    private val _user3DFrame = MutableStateFlow(Car3DFrame())
    val user3DFrame: StateFlow<Car3DFrame> = _user3DFrame.asStateFlow()

    var carLat: Double? = null
        private set
    var carLng: Double? = null
        private set
    var userLat: Double? = null
        private set
    var userLng: Double? = null
        private set
    var heading: Double = 0.0
        private set
    var userHeading: Double = 0.0
        private set

    private var prevLat: Double? = null
    private var prevLng: Double? = null
    private var prevUserLat: Double? = null
    private var prevUserLng: Double? = null
    private var lastCarColor: String = "#2563EB"
    private var currentCarImageKey: String? = null
    private var routePts: List<Pair<Double, Double>>? = null
    private var routeTrafficSegs: List<TrafficSegment> = emptyList()
    private var routePassedPts: List<Pair<Double, Double>> = emptyList()
    private var routeRemainingPts: List<Pair<Double, Double>> = emptyList()
    private var routePassedStartIdx: Int = 0
    private var manualZoomTarget: Double? = null
    private var manualZoomHoldUntilMs: Long = 0L
    private var mapVisualCfg: MapVisualConfig = MapVisualConfig()
    private var focusMode: MapFocusMode = MapFocusMode.NORMAL
    private var cachedConvoyPins: List<ConvoyMapPin> = emptyList()
    private var cachedHazards: List<RoadHazard> = emptyList()
    private var cachedHazardConvoyCode: String = ""
    private var cachedSearchResults: List<Place> = emptyList()
    private var cachedSearchSelectedIdx: Int = -1
    private var cachedDesertNames: List<NamedPlace> = emptyList()
    private var cachedDesertDarkBase: Boolean = false
    private var cachedDesertThemeId: String = "sahara"
    private var lastDesertStyleIdentity: String = ""
    private val addedPinImages = mutableSetOf<String>()
    private val addedTowerImages = mutableSetOf<String>()
    private val addedHazardImages = mutableSetOf<String>()
    private val addedSearchImages = mutableSetOf<String>()

    // 60 FPS smooth marker animators (prevents choppy jumping during navigation)
    private var carAnimator: ValueAnimator? = null
    private var userAnimator: ValueAnimator? = null
    private var animCarLat: Double? = null
    private var animCarLng: Double? = null
    private var animCarHdg: Double = 0.0
    private var animUserLat: Double? = null
    private var animUserLng: Double? = null
    private var animUserHdg: Double = 0.0
    private var userUse3DArrow: Boolean = false
    private var userArrowModelId: String = "arrow"
    private var userArrowColorInt: Int = 0xFF0EA5E9.toInt()
    private var userArrowScale: Float = 1.08f
    private var userArrowShowCone: Boolean = true
    private var lastRenderedTilt: Double = 0.0
    private var lastRenderedBearing: Double = 0.0
    private var lastCarFixAtMs: Long = 0L
    private var lastUserFixAtMs: Long = 0L
    private var lastFollowAtMs: Long = 0L
    private var lastFollowLat: Double? = null
    private var lastFollowLng: Double? = null
    private var lastFollowBearing: Double = Double.NaN
    private val linearInterpolator = LinearInterpolator()

    fun attach(m: MapLibreMap) {
        map = m
        m.uiSettings.isCompassEnabled = false
        m.uiSettings.isAttributionEnabled = false
        m.uiSettings.isLogoEnabled = false
        syncRotationPolicyForActiveStyle()
        m.addOnCameraMoveListener {
            val pos = m.cameraPosition
            _camera.value = CameraSnapshot(
                lat = pos.target?.latitude ?: 24.7136,
                lng = pos.target?.longitude ?: 46.6753,
                zoom = pos.zoom,
                bearing = pos.bearing.toFloat(),
                tilt = pos.tilt
            )
            refreshCarProjection(AppPrefs.carIcon.value)
            refreshUserProjection()
        }
        m.addOnCameraIdleListener {
            refreshCarProjection(AppPrefs.carIcon.value)
            refreshUserProjection()
            style?.let { st ->
                applyTowerClusterZoomVisibility(st)
                val b = m.cameraPosition.bearing
                if (kotlin.math.abs(b - lastLabelSyncBearing) >= 15.0) {
                    lastLabelSyncBearing = b
                    enforceUprightArabicLabels(st)
                }
            }
        }
    }

    /** Enables/disables direct Google Maps Arabic street tiles (mt1.google.com/vt/lyrs=m&hl=ar) for google_road. */
    fun setGoogleRoadDirectTiles(enabled: Boolean) {
        MapStyleEngine.setGoogleRoadDirect(enabled)
    }

    /** Returns the direct Google Arabic street tiles MapLibre style JSON (100% Saudi city/street coverage, 0ms OpenFreeMap wait). */
    fun googleRoadDirectStyleJson(nightDim: Boolean = MapStyleEngine.config.value.nightDim): String =
        MapStyleEngine.googleRoadRasterStyle(nightDim)

    fun onStyleLoaded(s: Style) {
        style = s
        currentCarImageKey = null
        addedPinImages.clear()
        addedTowerImages.clear()
        addedHazardImages.clear()
        addedSearchImages.clear()
        ensureTopVectorRoadLabelsIfCourseUp(s)
        ensureBaseSourcesAndLayers(s)
        enforceUprightArabicLabels(s)
        syncRotationPolicyForActiveStyle()
        // Always immediately re-attach built-in Saudi gazetteer (saudi_gazetteer.tsv.gz) + imported GPX landmarks
        // on EVERY baseId or themeId change!
        val cfg = MapStyleEngine.config.value
        val curIdentity = "${cfg.baseId}/${cfg.themeId}"
        val styleIdentityChanged = curIdentity != lastDesertStyleIdentity
        lastDesertStyleIdentity = curIdentity
        restoreDesertNamesOnStyle(forceRefresh = styleIdentityChanged)
        sync3dBuildingsOverlay(s)
        mapVisualCfg = AppPrefs.mapVisual.value
        applyMapVisualToStyle(s)
        applyFocusModeToStyle(s)
        applyTowerClusterZoomVisibility(s)
        if (altRoutePts.isNotEmpty()) updateAlternativeRoutes(altRoutePts)
        if (routeRemainingPts.size >= 2 || routePassedPts.size >= 2) {
            updateRouteProgress(routePassedPts, routeRemainingPts, routePassedStartIdx)
        } else {
            routePts?.let { updateRoute(it, routeTrafficSegs) }
        }
        if (routeStopPts.isNotEmpty()) updateRouteStops(routeStopPts)
        val uLa = userLat
        val uLo = userLng
        if (uLa != null && uLo != null) {
            if (userUse3DArrow) {
                setGeoJson("say-user-src", emptyFc())
            } else {
                setGeoJson("say-user-src", pointFc(uLa, uLo, JSONObject()))
            }
        }
        if (cachedConvoyPins.isNotEmpty()) {
            updateConvoyMembers(cachedConvoyPins)
        }
        if (cachedHazards.isNotEmpty()) {
            updateHazards(cachedHazards, cachedHazardConvoyCode)
        }
        if (cachedSearchResults.isNotEmpty()) {
            updateSearchResults(cachedSearchResults, cachedSearchSelectedIdx)
        }
        refreshCarProjection(AppPrefs.carIcon.value)
        refreshUserProjection()
    }

    private var lastLabelSyncBearing: Double = 0.0

    /**
     * Re-asserts upright Arabic label orientation whenever Course-Up («التوجيه باتجاه السيارة»)
     * rotates the map so right-to-left street names never flip upside down.
     */
    fun syncLabelsForCourseUp(bearingDeg: Double) {
        if (kotlin.math.abs(bearingDeg - lastLabelSyncBearing) >= 15.0) {
            lastLabelSyncBearing = bearingDeg
            style?.let { enforceUprightArabicLabels(it) }
        }
    }

    /**
     * Enforces North-Up lock on static raster maps (Google Road/Hybrid/Satellite/Esri/etc.)
     * so baked-in raster street text never turns upside-down while the car/user marker arrow
     * continues rotating freely. On pure vector maps (`openfreemap_vector`), full 360° rotation
     * and Course-Up stay enabled with upright Arabic symbol labels.
     */
    fun syncRotationPolicyForActiveStyle() {
        val m = map ?: return
        val lockNorth = AppPrefs.lockNorthUpOnRaster.value && MapStyleEngine.isRasterBakedTextStyle()
        runCatching {
            m.uiSettings.isRotateGesturesEnabled = !lockNorth
            if (lockNorth && kotlin.math.abs(m.cameraPosition.bearing) > 0.5) {
                val cur = m.cameraPosition
                val pos = CameraPosition.Builder(cur).bearing(0.0).build()
                m.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 220)
            }
        }
    }

    /**
     * Post-enforces upright Arabic rendering across EVERY loaded SymbolLayer in MapLibre:
     * - Road/transportation layers use `text-keep-upright = true`, `text-rotation-alignment = auto`,
     *   `text-pitch-alignment = viewport`, `symbol-spacing = 320`, and crisp 2.2px halo.
     * - Place, POI, and desert name layers stay strictly `viewport`-aligned and upright at every bearing/tilt.
     */
    private fun enforceUprightArabicLabels(s: Style) {
        val isDark = MapStyleEngine.config.value.isDarkBase
        val haloColor = if (isDark) "#0B1220" else "#FFFFFF"
        val iconOnlyLayers = setOf("say-car-layer", "say-user-arrow", "say-tower-icon")
        s.layers.forEach { layer ->
            val sym = layer as? SymbolLayer ?: return@forEach
            val id = sym.id.lowercase(Locale.US)
            if (id in iconOnlyLayers) return@forEach
            val isRoadLayer = id.contains("road_label") ||
                id.contains("road-label") ||
                id.contains("transportation_name") ||
                id.contains("highway-name") ||
                id.contains("road-name") ||
                id.contains("road_name") ||
                id.contains("street")
            runCatching {
                if (isRoadLayer) {
                    sym.setProperties(
                        PropertyFactory.textKeepUpright(true),
                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_AUTO),
                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.symbolSpacing(320f),
                        PropertyFactory.textHaloColor(haloColor),
                        PropertyFactory.textHaloWidth(2.2f),
                        PropertyFactory.textLetterSpacing(0f)
                    )
                } else if (
                    id.contains("place") ||
                    id.contains("poi") ||
                    id.contains("desert") ||
                    id.contains("names") ||
                    id.contains("label")
                ) {
                    sym.setProperties(
                        PropertyFactory.textKeepUpright(true),
                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textLetterSpacing(0f)
                    )
                }
            }
        }
    }

    /**
     * When Course-Up rotation is enabled on a raster base (e.g., Satellite / Hybrid) without vector road names,
     * attaches a transparent top-level OpenMapTiles vector SymbolLayer strictly above roads, routes & traffic
     * with `text-keep-upright = true`, `text-rotation-alignment = auto`, and a 2.2px halo.
     */
    private fun ensureTopVectorRoadLabelsIfCourseUp(s: Style) {
        val cfg = MapStyleEngine.config.value
        if (!cfg.courseUpActive || AppPrefs.lockNorthUpOnRaster.value) return
        val hasRoadSymbol = s.layers.any { l ->
            l is SymbolLayer && (
                l.id.contains("road", ignoreCase = true) ||
                    l.id.contains("highway-name", ignoreCase = true) ||
                    l.id.contains("transportation_name", ignoreCase = true)
                )
        }
        if (hasRoadSymbol) return
        runCatching {
            if (s.getSource("openmaptiles") == null) {
                s.addSource(VectorSource("openmaptiles", "https://tiles.openfreemap.org/planet"))
            }
            if (s.getLayer("say-vec-road-labels-courseup") == null) {
                val isDark = cfg.isDarkBase
                val arabicName = Expression.coalesce(
                    Expression.get("name:ar"),
                    Expression.get("name_ar"),
                    Expression.get("name"),
                    Expression.get("name:latin"),
                    Expression.get("name:en")
                )
                val roadLabels = SymbolLayer("say-vec-road-labels-courseup", "openmaptiles").apply {
                    sourceLayer = "transportation_name"
                    minZoom = 11.5f
                    setProperties(
                        PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
                        PropertyFactory.textField(arabicName),
                        PropertyFactory.textFont(arrayOf("Noto Sans Bold", "Noto Sans Regular")),
                        PropertyFactory.textSize(12.5f),
                        PropertyFactory.textKeepUpright(true),
                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_AUTO),
                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textColor(if (isDark) "#F8FAFC" else "#111827"),
                        PropertyFactory.textHaloColor(if (isDark) "#0B1220" else "#FFFFFF"),
                        PropertyFactory.textHaloWidth(2.2f),
                        PropertyFactory.symbolSpacing(320f),
                        PropertyFactory.textLetterSpacing(0f)
                    )
                }
                s.addLayer(roadLabels)
            }
        }
    }

    /** Re-populates say-names-src from cached + live OsmNamesRepo (saudi_gazetteer.tsv.gz + custom GPX pack) on every style/theme switch. */
    private fun restoreDesertNamesOnStyle(forceRefresh: Boolean = false) {
        desertRestoreJob?.cancel()
        val cfg = MapStyleEngine.config.value
        if (!cfg.has("names")) {
            setGeoJson("say-names-src", emptyFc())
            return
        }
        // Instant 0ms redraw from cache to avoid any visual blink
        if (cachedDesertNames.isNotEmpty()) {
            updateNames(cachedDesertNames, darkBase = cfg.isDarkBase, themeId = cfg.themeId)
            if (!forceRefresh) return
        }
        val cam = _camera.value
        val bounds = visibleBounds()
        val s: Double; val w: Double; val n: Double; val e: Double
        if (bounds != null && bounds.latitudeNorth > bounds.latitudeSouth && bounds.longitudeEast > bounds.longitudeWest) {
            s = bounds.latitudeSouth; w = bounds.longitudeWest
            n = bounds.latitudeNorth; e = bounds.longitudeEast
        } else {
            val span = (360.0 / Math.pow(2.0, cam.zoom.coerceIn(4.0, 16.0))).coerceIn(0.08, 8.0)
            s = cam.lat - span; n = cam.lat + span
            w = cam.lng - span; e = cam.lng + span
        }
        val hidden = AppPrefs.hiddenDesertCategories.value
        desertRestoreJob = ctrlScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                OsmNamesRepo.inBounds(
                    s, w, n, e,
                    zoom = cam.zoom,
                    limit = 900,
                    hiddenGroups = hidden
                )
            }
            val latestCfg = MapStyleEngine.config.value
            if (style != null && latestCfg.has("names") && loaded.isNotEmpty()) {
                updateNames(loaded, darkBase = latestCfg.isDarkBase, themeId = latestCfg.themeId)
            }
        }
    }

    private fun applyTowerClusterZoomVisibility(s: Style) {
        val isCity = AppPrefs.drivingEnvMode.value == DrivingEnvMode.CITY
        val zoom = _camera.value.zoom
        val hideClusters = focusMode != MapFocusMode.NORMAL || (isCity && zoom >= 12.0)
        val vis = if (hideClusters) Property.NONE else Property.VISIBLE
        s.getLayer("say-towers-cluster-bg")?.setProperties(PropertyFactory.visibility(vis))
        s.getLayer("say-towers-cluster-count")?.setProperties(PropertyFactory.visibility(vis))
    }

    fun detach() {
        desertRestoreJob?.cancel()
        desertRestoreJob = null
        carAnimator?.cancel()
        carAnimator = null
        userAnimator?.cancel()
        userAnimator = null
        style = null
        map = null
        currentCarImageKey = null
        _car3DFrame.value = Car3DFrame(visible = false)
        _user3DFrame.value = Car3DFrame(visible = false)
        addedPinImages.clear()
        addedTowerImages.clear()
        addedHazardImages.clear()
        addedSearchImages.clear()
    }

    private fun emptyFc(): String = """{"type":"FeatureCollection","features":[]}"""

    private fun ensureBaseSourcesAndLayers(s: Style) {
        // Find first base-map symbol layer so trail & route lines draw cleanly UNDER upright Arabic street/shop names
        val firstLabelLayerId = s.layers.firstOrNull { layer ->
            layer is SymbolLayer && !layer.id.startsWith("say-car") && !layer.id.startsWith("say-pin") &&
                !layer.id.startsWith("say-dest") && !layer.id.startsWith("say-turn") && !layer.id.startsWith("say-convoy")
        }?.id
        fun addBelowLabels(layer: org.maplibre.android.style.layers.Layer) {
            if (firstLabelLayerId != null && s.getLayer(firstLabelLayerId) != null) {
                s.addLayerBelow(layer, firstLabelLayerId)
            } else {
                s.addLayer(layer)
            }
        }

        // 1. Trail line
        if (s.getSource("say-trail-src") == null) {
            s.addSource(GeoJsonSource("say-trail-src", emptyFc()))
            addBelowLabels(
                LineLayer("say-trail-layer", "say-trail-src").withProperties(
                    PropertyFactory.lineColor("#F97316"),
                    PropertyFactory.lineWidth(5f),
                    PropertyFactory.lineOpacity(0.76f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        // 2a. Alternative Navigation Routes (drawn underneath active route & strictly below street labels)
        if (s.getSource("say-alt-route-src") == null) {
            s.addSource(GeoJsonSource("say-alt-route-src", emptyFc()))
            addBelowLabels(
                LineLayer("say-alt-route-layer", "say-alt-route-src").withProperties(
                    PropertyFactory.lineColor("#64748B"),
                    PropertyFactory.lineWidth(5.5f),
                    PropertyFactory.lineOpacity(0.55f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        // 2b. Passed Navigation Route segment (shaded/dimmed behind the vehicle)
        if (s.getSource("say-route-passed-src") == null) {
            s.addSource(GeoJsonSource("say-route-passed-src", emptyFc()))
            addBelowLabels(
                LineLayer("say-route-passed-layer", "say-route-passed-src").withProperties(
                    PropertyFactory.lineColor("#94A3B8"),
                    PropertyFactory.lineWidth(6.5f),
                    PropertyFactory.lineOpacity(0.42f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        // 2c. Primary Remaining Navigation Route line + casing (drawn strictly below street names with clear readability!)
        if (s.getSource("say-route-src") == null) {
            s.addSource(GeoJsonSource("say-route-src", emptyFc()))
            addBelowLabels(
                LineLayer("say-route-casing", "say-route-src").withProperties(
                    PropertyFactory.lineColor("#0F172A"),
                    PropertyFactory.lineWidth(13.5f),
                    PropertyFactory.lineOpacity(0.72f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
            addBelowLabels(
                LineLayer("say-route-layer", "say-route-src").withProperties(
                    PropertyFactory.lineColor("#2563EB"),
                    PropertyFactory.lineWidth(9.0f),
                    PropertyFactory.lineOpacity(0.84f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        // 2c-2. Live Traffic Congestion Overlay Segments along Remaining Route (below symbol labels)
        if (s.getSource("say-route-traffic-src") == null) {
            s.addSource(GeoJsonSource("say-route-traffic-src", emptyFc()))
            addBelowLabels(
                LineLayer("say-route-traffic-layer", "say-route-traffic-src").withProperties(
                    PropertyFactory.lineColor(
                        Expression.match(
                            Expression.get("sev"),
                            Expression.literal("#2563EB"),
                            Expression.stop("free", "#2563EB"),
                            Expression.stop("moderate", "#FACC15"),
                            Expression.stop("heavy", "#EF4444"),
                            Expression.stop("severe", "#991B1B")
                        )
                    ),
                    PropertyFactory.lineWidth(9.2f),
                    PropertyFactory.lineOpacity(0.86f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
                )
            )
        }
        // 2d. Active Destination Pin Marker at route end
        if (s.getSource("say-dest-src") == null) {
            s.addSource(GeoJsonSource("say-dest-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-dest-halo", "say-dest-src").withProperties(
                    PropertyFactory.circleRadius(19f),
                    PropertyFactory.circleColor("#EF4444"),
                    PropertyFactory.circleOpacity(0.28f)
                )
            )
            s.addLayer(
                CircleLayer("say-dest-dot", "say-dest-src").withProperties(
                    PropertyFactory.circleRadius(9.5f),
                    PropertyFactory.circleColor("#DC2626"),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(3.2f)
                )
            )
        }
        // 2e. Mid-Trip Waypoint Stop markers
        if (s.getSource("say-stops-src") == null) {
            s.addSource(GeoJsonSource("say-stops-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-stops-layer", "say-stops-src").withProperties(
                    PropertyFactory.circleRadius(9.5f),
                    PropertyFactory.circleColor("#F59E0B"),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(2.8f)
                )
            )
        }
        // Register crisp cartographic icon badges for Live City Services + Desert Categories
        registerPoiAndDesertBadges(s)

        // 3. Desert names — professional per-category Arabic cartography across all of KSA
        if (s.getSource("say-names-src") == null) {
            s.addSource(GeoJsonSource("say-names-src", emptyFc()))
            val anchorChoices = arrayOf(
                Property.TEXT_ANCHOR_TOP,
                Property.TEXT_ANCHOR_BOTTOM,
                Property.TEXT_ANCHOR_RIGHT,
                Property.TEXT_ANCHOR_LEFT
            )
            fun addDesertCategoryLayer(
                id: String,
                minZoomVal: Float,
                filterExpr: Expression,
                textSizeExpr: Expression,
                iconId: String? = null,
                iconScale: Float = 1.0f,
                radialOffset: Float = 0.8f,
                maxWidthEm: Float = 12f
            ) {
                s.addLayer(
                    SymbolLayer(id, "say-names-src").apply {
                        minZoom = minZoomVal
                        setFilter(filterExpr)
                        val props = mutableListOf(
                            PropertyFactory.textField(Expression.get("name")),
                            PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                            PropertyFactory.symbolSortKey(Expression.get("rank")),
                            PropertyFactory.textSize(textSizeExpr),
                            PropertyFactory.textColor(Expression.get("color")),
                            PropertyFactory.textHaloColor("#FFFFFF"),
                            PropertyFactory.textHaloWidth(2.8f),
                            PropertyFactory.textHaloBlur(0.2f),
                            PropertyFactory.textMaxWidth(maxWidthEm),
                            PropertyFactory.textPadding(5f),
                            PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                            PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                            PropertyFactory.textKeepUpright(true),
                            PropertyFactory.textLetterSpacing(0f),
                            PropertyFactory.textAllowOverlap(false),
                            PropertyFactory.textIgnorePlacement(false),
                            PropertyFactory.textOptional(false)
                        )
                        if (iconId != null) {
                            props.add(PropertyFactory.iconImage(iconId))
                            props.add(PropertyFactory.iconSize(iconScale))
                            props.add(PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT))
                            props.add(PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT))
                            props.add(PropertyFactory.iconAllowOverlap(false))
                            props.add(PropertyFactory.textRadialOffset(radialOffset))
                            props.add(PropertyFactory.textVariableAnchor(anchorChoices))
                        }
                        setProperties(*props.toTypedArray())
                    }
                )
            }

            // 3a. Royal & Natural Reserves — dark green #2E7D32, large bold text, zoom >= 6.5
            addDesertCategoryLayer(
                id = "say-names-reserve",
                minZoomVal = 6.5f,
                filterExpr = Expression.eq(Expression.get("kind"), Expression.literal("reserve")),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(6.5, 14.5f),
                    Expression.stop(9.0, 17.5f),
                    Expression.stop(12.0, 20.5f),
                    Expression.stop(16.0, 22.5f)
                ),
                maxWidthEm = 13f
            )
            // 3b. Major Hijras, Towns & Centers — town_dot_red + crimson #C62828, zoom >= 7.0
            addDesertCategoryLayer(
                id = "say-names-hijra-major",
                minZoomVal = 7.0f,
                filterExpr = Expression.all(
                    Expression.eq(Expression.get("kind"), Expression.literal("hijra")),
                    Expression.lte(Expression.get("rank"), Expression.literal(2))
                ),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(7.0, 13.5f),
                    Expression.stop(10.0, 15.8f),
                    Expression.stop(14.0, 18.2f)
                ),
                iconId = CartographicBitmaps.ICON_TOWN_DOT_RED,
                iconScale = 1.0f,
                radialOffset = 0.85f
            )
            // 3c. Minor Hijras & Villages — town_dot_red + crimson #C62828, zoom >= 11.5
            addDesertCategoryLayer(
                id = "say-names-hijra-minor",
                minZoomVal = 11.5f,
                filterExpr = Expression.all(
                    Expression.eq(Expression.get("kind"), Expression.literal("hijra")),
                    Expression.gt(Expression.get("rank"), Expression.literal(2))
                ),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(11.5, 12.4f),
                    Expression.stop(14.0, 14.6f),
                    Expression.stop(17.0, 16.5f)
                ),
                iconId = CartographicBitmaps.ICON_TOWN_DOT_RED,
                iconScale = 0.88f,
                radialOffset = 0.75f
            )
            // 3d. Mountains, Peaks, Dahls & Lava Fields — peak_tri + #1B7A26 (topo_contour_3d) / #3E2723 (desert_reserves), zoom >= 8.0
            addDesertCategoryLayer(
                id = "say-names-jabal",
                minZoomVal = 8.0f,
                filterExpr = Expression.match(
                    Expression.get("kind"),
                    Expression.literal(false),
                    Expression.stop("jabal", true),
                    Expression.stop("dahl", true),
                    Expression.stop("laba", true)
                ),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(8.0, 12.8f),
                    Expression.stop(11.0, 15.2f),
                    Expression.stop(15.0, 17.6f)
                ),
                iconId = CartographicBitmaps.ICON_PEAK_TRI,
                iconScale = 0.95f,
                radialOffset = 0.85f
            )
            // 3e. Wadis, Sha'ibs & Sabkhas — charcoal #1A1A1A, zoom >= 9.0
            addDesertCategoryLayer(
                id = "say-names-wadi",
                minZoomVal = 9.0f,
                filterExpr = Expression.match(
                    Expression.get("kind"),
                    Expression.literal(false),
                    Expression.stop("wadi", true),
                    Expression.stop("sabkha", true)
                ),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(9.0, 12.6f),
                    Expression.stop(12.0, 15.0f),
                    Expression.stop(15.0, 17.2f)
                )
            )
            // 3f. Nafud & Sand Belts — charcoal #1A1A1A, zoom >= 10.0
            addDesertCategoryLayer(
                id = "say-names-nafud",
                minZoomVal = 10.0f,
                filterExpr = Expression.eq(Expression.get("kind"), Expression.literal("nafud")),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(10.0, 13.5f),
                    Expression.stop(13.0, 16.0f),
                    Expression.stop(16.0, 18.2f)
                )
            )
            // 3g. Fayads, Rawdas & Ta's — charcoal #1A1A1A, zoom >= 11.5
            addDesertCategoryLayer(
                id = "say-names-fayad",
                minZoomVal = 11.5f,
                filterExpr = Expression.match(
                    Expression.get("kind"),
                    Expression.literal(false),
                    Expression.stop("fayad", true),
                    Expression.stop("rawda", true),
                    Expression.stop("ta3s", true)
                ),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(11.5, 12.2f),
                    Expression.stop(14.0, 14.5f),
                    Expression.stop(17.0, 16.6f)
                )
            )
            // 3h. Wells & Water Sources — well_drop_blue + blue #1565C0, zoom >= 11.5
            addDesertCategoryLayer(
                id = "say-names-water",
                minZoomVal = 11.5f,
                filterExpr = Expression.eq(Expression.get("kind"), Expression.literal("water")),
                textSizeExpr = Expression.interpolate(
                    Expression.linear(), Expression.zoom(),
                    Expression.stop(11.5, 12.2f),
                    Expression.stop(14.0, 14.2f),
                    Expression.stop(17.0, 16.0f)
                ),
                iconId = CartographicBitmaps.ICON_WELL_DROP_BLUE,
                iconScale = 0.95f,
                radialOffset = 0.80f
            )
        }
        // 4. Major POIs
        if (s.getSource("say-major-src") == null) {
            s.addSource(GeoJsonSource("say-major-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-major-dot", "say-major-src").apply {
                    minZoom = 8f
                    maxZoom = 12.6f
                    setProperties(
                        PropertyFactory.circleRadius(4f),
                        PropertyFactory.circleColor(Expression.get("color")),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                        PropertyFactory.circleStrokeWidth(1.2f)
                    )
                }
            )
            s.addLayer(
                SymbolLayer("say-major-txt", "say-major-src").apply {
                    minZoom = 8f
                    maxZoom = 12.6f
                    setProperties(
                        PropertyFactory.textField(Expression.get("name")),
                        PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                        PropertyFactory.textSize(11f),
                        PropertyFactory.textColor(Expression.get("color")),
                        PropertyFactory.textHaloColor("#FFFFFF"),
                        PropertyFactory.textHaloWidth(2f),
                        PropertyFactory.textOffset(arrayOf(0f, 0.9f)),
                        PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textKeepUpright(true),
                        PropertyFactory.textLetterSpacing(0f),
                        PropertyFactory.textOptional(true)
                    )
                }
            )
        }
        // 4b. Live Everyday City Services (groceries, pharmacies, fuel, mosques, restaurants) at zoom >= 14.3
        if (s.getSource("say-live-pois-src") == null) {
            s.addSource(GeoJsonSource("say-live-pois-src", emptyFc()))
            s.addLayer(
                SymbolLayer("say-live-pois-layer", "say-live-pois-src").apply {
                    minZoom = 14.2f
                    setProperties(
                        PropertyFactory.iconImage(Expression.get("icon")),
                        PropertyFactory.iconSize(
                            Expression.interpolate(
                                Expression.linear(), Expression.zoom(),
                                Expression.stop(14.2, 0.56f),
                                Expression.stop(16.5, 0.72f),
                                Expression.stop(19.0, 0.86f)
                            )
                        ),
                        PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                        PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.symbolSortKey(Expression.get("rank")),
                        PropertyFactory.textField(Expression.get("name")),
                        PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                        PropertyFactory.textSize(
                            Expression.interpolate(
                                Expression.linear(), Expression.zoom(),
                                Expression.stop(14.2, 11.0f),
                                Expression.stop(16.5, 13.0f),
                                Expression.stop(19.0, 14.8f)
                            )
                        ),
                        PropertyFactory.textColor(Expression.get("color")),
                        PropertyFactory.textHaloColor(Expression.get("halo")),
                        PropertyFactory.textHaloWidth(2.4f),
                        PropertyFactory.textHaloBlur(0.25f),
                        PropertyFactory.textOffset(arrayOf(0f, 1.15f)),
                        PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                        PropertyFactory.textMaxWidth(9.5f),
                        PropertyFactory.textPadding(2.0f),
                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textKeepUpright(true),
                        PropertyFactory.textLetterSpacing(0f),
                        PropertyFactory.textOptional(false)
                    )
                }
            )
        }
        // 5. Cell towers: 3D Steel Lattice Towers + Smart Clustering + On-Tap Coverage Ring + Nearest Tower Guide
        if (s.getSource("say-tower-coverage-src") == null) {
            s.addSource(GeoJsonSource("say-tower-coverage-src", emptyFc()))
            s.addLayer(
                FillLayer("say-tower-coverage-fill", "say-tower-coverage-src").withProperties(
                    PropertyFactory.fillColor(Expression.get("color")),
                    PropertyFactory.fillOpacity(0.14f)
                )
            )
            s.addLayer(
                LineLayer("say-tower-coverage-line", "say-tower-coverage-src").withProperties(
                    PropertyFactory.lineColor(Expression.get("color")),
                    PropertyFactory.lineWidth(2.2f),
                    PropertyFactory.lineOpacity(0.84f),
                    PropertyFactory.lineDasharray(arrayOf(3.0f, 2.0f))
                )
            )
        }
        if (s.getSource("say-tower-guide-src") == null) {
            s.addSource(GeoJsonSource("say-tower-guide-src", emptyFc()))
            s.addLayer(
                LineLayer("say-tower-guide-line", "say-tower-guide-src").withProperties(
                    PropertyFactory.lineColor(Expression.get("color")),
                    PropertyFactory.lineWidth(2.6f),
                    PropertyFactory.lineOpacity(0.85f),
                    PropertyFactory.lineDasharray(arrayOf(2.4f, 2.0f)),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND)
                )
            )
        }
        if (s.getSource("say-towers-src") == null) {
            s.addSource(
                GeoJsonSource(
                    "say-towers-src",
                    emptyFc(),
                    GeoJsonOptions()
                        .withCluster(true)
                        .withClusterRadius(48)
                        .withClusterMaxZoom(11)
                )
            )
            // Subtle compact cluster badges capped below zoom 12 so street & shop labels in cities are never covered
            s.addLayer(
                CircleLayer("say-towers-cluster-bg", "say-towers-src").apply {
                    maxZoom = 12f
                    setFilter(Expression.has("point_count"))
                    setProperties(
                        PropertyFactory.circleRadius(
                            Expression.step(
                                Expression.get("point_count"),
                                Expression.literal(11.0f),
                                Expression.stop(15, 13.5f),
                                Expression.stop(50, 16.0f)
                            )
                        ),
                        PropertyFactory.circleColor("#0B1220"),
                        PropertyFactory.circleOpacity(0.65f),
                        PropertyFactory.circleStrokeWidth(1.6f),
                        PropertyFactory.circleStrokeColor(
                            Expression.step(
                                Expression.get("point_count"),
                                Expression.literal("#A855F7"),
                                Expression.stop(15, "#06B6D4"),
                                Expression.stop(50, "#F59E0B")
                            )
                        ),
                        PropertyFactory.circleStrokeOpacity(0.75f)
                    )
                }
            )
            s.addLayer(
                SymbolLayer("say-towers-cluster-count", "say-towers-src").apply {
                    maxZoom = 12f
                    setFilter(Expression.has("point_count"))
                    setProperties(
                        PropertyFactory.textField(Expression.get("point_count_abbreviated")),
                        PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                        PropertyFactory.textSize(10.5f),
                        PropertyFactory.textColor("#FFFFFF"),
                        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.textKeepUpright(true),
                        PropertyFactory.textLetterSpacing(0f),
                        PropertyFactory.textAllowOverlap(true),
                        PropertyFactory.textIgnorePlacement(true)
                    )
                }
            )
            // Individual unclustered 3D Steel Lattice Towers standing upright on ground base
            s.addLayer(
                SymbolLayer("say-towers-layer", "say-towers-src").apply {
                    setFilter(Expression.not(Expression.has("point_count")))
                    setProperties(
                        PropertyFactory.iconImage(Expression.get("img")),
                        PropertyFactory.iconSize(
                            Expression.interpolate(
                                Expression.linear(),
                                Expression.zoom(),
                                Expression.stop(6, 0.44f),
                                Expression.stop(10, 0.58f),
                                Expression.stop(13, 0.72f),
                                Expression.stop(16, 0.90f)
                            )
                        ),
                        PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                        PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                        PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                        PropertyFactory.iconAllowOverlap(false),
                        PropertyFactory.iconIgnorePlacement(false),
                        PropertyFactory.iconPadding(4f)
                    )
                }
            )
        }
        if (s.getSource("say-tower-focus-src") == null) {
            s.addSource(GeoJsonSource("say-tower-focus-src", emptyFc()))
            s.addLayer(
                SymbolLayer("say-tower-focus-layer", "say-tower-focus-src").withProperties(
                    PropertyFactory.iconImage(Expression.get("img")),
                    PropertyFactory.iconSize(
                        Expression.interpolate(
                            Expression.linear(),
                            Expression.zoom(),
                            Expression.stop(6, 0.56f),
                            Expression.stop(10, 0.72f),
                            Expression.stop(13, 0.86f),
                            Expression.stop(16, 1.02f)
                        )
                    ),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true)
                )
            )
        }
        // 6. Saved Pins ("كشتاتي، البيت، العمل") — large, clear & customizable
        if (s.getSource("say-pins-src") == null) {
            s.addSource(GeoJsonSource("say-pins-src", emptyFc()))
            s.addLayer(
                SymbolLayer("say-pins-layer", "say-pins-src").withProperties(
                    PropertyFactory.iconImage(Expression.get("img")),
                    PropertyFactory.iconSize(0.60f * mapVisualCfg.savedPinScale),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.textField(Expression.get("name")),
                    PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                    PropertyFactory.textSize(15.5f),
                    PropertyFactory.textColor("#7C2D12"),
                    PropertyFactory.textHaloColor("#FFFFFF"),
                    PropertyFactory.textHaloWidth(2.8f),
                    PropertyFactory.textOffset(arrayOf(0f, 0.45f)),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textKeepUpright(true),
                    PropertyFactory.textLetterSpacing(0f)
                )
            )
        }
        // 6b. Shared Community & Convoy Road Hazards ("نقاط التحذير على الطريق")
        if (s.getSource("say-hazards-src") == null) {
            s.addSource(GeoJsonSource("say-hazards-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-hazards-glow", "say-hazards-src").withProperties(
                    PropertyFactory.circleRadius(
                        Expression.interpolate(
                            Expression.linear(), Expression.zoom(),
                            Expression.stop(7, 8f),
                            Expression.stop(11, 14f),
                            Expression.stop(14, 19f),
                            Expression.stop(17, 24f)
                        )
                    ),
                    PropertyFactory.circleColor(Expression.get("color")),
                    PropertyFactory.circleOpacity(0.24f)
                )
            )
            s.addLayer(
                SymbolLayer("say-hazards-layer", "say-hazards-src").withProperties(
                    PropertyFactory.iconImage(Expression.get("img")),
                    PropertyFactory.iconSize(
                        Expression.interpolate(
                            Expression.linear(), Expression.zoom(),
                            Expression.stop(7, 0.36f),
                            Expression.stop(10, 0.48f),
                            Expression.stop(13, 0.62f),
                            Expression.stop(16, 0.78f)
                        )
                    ),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                    PropertyFactory.textSize(
                        Expression.interpolate(
                            Expression.linear(), Expression.zoom(),
                            Expression.stop(12.5, 0f),
                            Expression.stop(13.2, 11.5f),
                            Expression.stop(16, 13.5f)
                        )
                    ),
                    PropertyFactory.textColor("#FFFFFF"),
                    PropertyFactory.textHaloColor("#0F172A"),
                    PropertyFactory.textHaloWidth(2.4f),
                    PropertyFactory.textOffset(arrayOf(0f, 1.85f)),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textKeepUpright(true),
                    PropertyFactory.textLetterSpacing(0f),
                    PropertyFactory.textOptional(true)
                )
            )
        }
        // 7. Start marker (green dot for BackGuide)
        if (s.getSource("say-start-src") == null) {
            s.addSource(GeoJsonSource("say-start-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-start-layer", "say-start-src").withProperties(
                    PropertyFactory.circleRadius(9f),
                    PropertyFactory.circleColor("#22C55E"),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(3f)
                )
            )
        }
        // 8. Picked marker (red dot on tap/long press)
        if (s.getSource("say-picked-src") == null) {
            s.addSource(GeoJsonSource("say-picked-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-picked-layer", "say-picked-src").withProperties(
                    PropertyFactory.circleRadius(10f),
                    PropertyFactory.circleColor("#EF4444"),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(3f)
                )
            )
        }
        // 8a. Interactive Search & Nearby Results Pins ("نتائج البحث على الخريطة")
        if (s.getSource("say-search-src") == null) {
            s.addSource(GeoJsonSource("say-search-src", emptyFc()))
            s.addLayer(
                SymbolLayer("say-search-layer", "say-search-src").withProperties(
                    PropertyFactory.iconImage(Expression.get("img")),
                    PropertyFactory.iconSize(Expression.get("scale")),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                    PropertyFactory.textField(Expression.get("name")),
                    PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                    PropertyFactory.textSize(Expression.get("txtSize")),
                    PropertyFactory.textColor(Expression.get("txtColor")),
                    PropertyFactory.textHaloColor("#FFFFFF"),
                    PropertyFactory.textHaloWidth(2.4f),
                    PropertyFactory.textOffset(arrayOf(0f, 0.35f)),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textKeepUpright(true),
                    PropertyFactory.textLetterSpacing(0f),
                    PropertyFactory.textMaxWidth(9.5f),
                    PropertyFactory.textOptional(true)
                )
            )
        }
        // 8b. User GPS live dot (Phone Mode primary marker & Car pre-fix marker — pitch-aligned to 3D map plane)
        if (s.getSource("say-user-src") == null) {
            s.addSource(GeoJsonSource("say-user-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-user-halo", "say-user-src").withProperties(
                    PropertyFactory.circleRadius(22f),
                    PropertyFactory.circleColor("#3B82F6"),
                    PropertyFactory.circleOpacity(0.26f),
                    PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)
                )
            )
            s.addLayer(
                CircleLayer("say-user-dot", "say-user-src").withProperties(
                    PropertyFactory.circleRadius(8.5f),
                    PropertyFactory.circleColor("#2563EB"),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(3.2f),
                    PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_VIEWPORT)
                )
            )
        }
        // 9. Convoy members ("القافلة")
        if (s.getSource("say-convoy-src") == null) {
            s.addSource(GeoJsonSource("say-convoy-src", emptyFc()))
            s.addLayer(
                CircleLayer("say-convoy-halo", "say-convoy-src").withProperties(
                    PropertyFactory.circleRadius(18f),
                    PropertyFactory.circleColor(Expression.get("color")),
                    PropertyFactory.circleOpacity(0.28f)
                )
            )
            s.addLayer(
                CircleLayer("say-convoy-dot", "say-convoy-src").withProperties(
                    PropertyFactory.circleRadius(9f),
                    PropertyFactory.circleColor(Expression.get("color")),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(3f)
                )
            )
            s.addLayer(
                SymbolLayer("say-convoy-label", "say-convoy-src").withProperties(
                    PropertyFactory.textField(Expression.get("label")),
                    PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
                    PropertyFactory.textSize(13f),
                    PropertyFactory.textColor("#FFFFFF"),
                    PropertyFactory.textHaloColor("#0F172A"),
                    PropertyFactory.textHaloWidth(2.4f),
                    PropertyFactory.textOffset(arrayOf(0f, 1.3f)),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                    PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textPitchAlignment(Property.TEXT_PITCH_ALIGNMENT_VIEWPORT),
                    PropertyFactory.textKeepUpright(true),
                    PropertyFactory.textLetterSpacing(0f),
                    PropertyFactory.textAllowOverlap(true)
                )
            )
        }
        // 10. Car marker (adaptive 3D map-plane pitch & world-bearing rotation)
        if (s.getSource("say-car-src") == null) {
            s.addSource(GeoJsonSource("say-car-src", emptyFc()))
            s.addLayer(
                SymbolLayer("say-car-layer", "say-car-src").withProperties(
                    PropertyFactory.iconImage(Expression.get("img")),
                    PropertyFactory.iconSize(Expression.get("size")),
                    PropertyFactory.iconRotate(Expression.get("rot")),
                    PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                    PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true)
                )
            )
        }
    }

    private fun setGeoJson(sourceId: String, json: String) {
        val s = style ?: return
        runCatching {
            (s.getSource(sourceId) as? GeoJsonSource)?.setGeoJson(json)
        }
    }

    fun updateTrail(pts: List<Pt>, color: String = "#F97316") {
        val s = style ?: return
        (s.getLayer("say-trail-layer") as? LineLayer)?.setProperties(PropertyFactory.lineColor(color))
        if (pts.size < 2) {
            setGeoJson("say-trail-src", emptyFc())
            return
        }
        val coords = JSONArray()
        pts.forEach { coords.put(JSONArray().put(it.lng).put(it.lat)) }
        val fc = JSONObject().put("type", "FeatureCollection").put(
            "features", JSONArray().put(
                JSONObject().put("type", "Feature").put(
                    "geometry", JSONObject().put("type", "LineString").put("coordinates", coords)
                )
            )
        )
        setGeoJson("say-trail-src", fc.toString())
    }

    private var altRoutePts: List<List<Pair<Double, Double>>> = emptyList()
    private var routeStopPts: List<Pair<Double, Double>> = emptyList()

    fun updateAlternativeRoutes(routes: List<List<Pair<Double, Double>>>) {
        altRoutePts = routes
        if (routes.isEmpty()) {
            setGeoJson("say-alt-route-src", emptyFc())
            return
        }
        val features = JSONArray()
        for (pts in routes) {
            if (pts.size < 2) continue
            val coords = JSONArray()
            pts.forEach { coords.put(JSONArray().put(it.second).put(it.first)) }
            features.put(
                JSONObject().put("type", "Feature").put(
                    "geometry", JSONObject().put("type", "LineString").put("coordinates", coords)
                )
            )
        }
        setGeoJson("say-alt-route-src", JSONObject().put("type", "FeatureCollection").put("features", features).toString())
    }

    fun updateRouteStops(stops: List<Pair<Double, Double>>) {
        routeStopPts = stops
        if (stops.isEmpty()) {
            setGeoJson("say-stops-src", emptyFc())
            return
        }
        val features = JSONArray()
        stops.forEachIndexed { idx, (lat, lng) ->
            features.put(
                JSONObject()
                    .put("type", "Feature")
                    .put("properties", JSONObject().put("idx", idx + 1))
                    .put(
                        "geometry",
                        JSONObject().put("type", "Point").put("coordinates", JSONArray().put(lng).put(lat))
                    )
            )
        }
        setGeoJson("say-stops-src", JSONObject().put("type", "FeatureCollection").put("features", features).toString())
    }

    private fun lineStringFc(pts: List<Pair<Double, Double>>): String {
        if (pts.size < 2) return emptyFc()
        val coords = JSONArray()
        pts.forEach { coords.put(JSONArray().put(it.second).put(it.first)) }
        return JSONObject().put("type", "FeatureCollection").put(
            "features", JSONArray().put(
                JSONObject().put("type", "Feature").put(
                    "geometry", JSONObject().put("type", "LineString").put("coordinates", coords)
                )
            )
        ).toString()
    }

    private fun trafficSegmentsFc(
        pts: List<Pair<Double, Double>>,
        segs: List<TrafficSegment>,
        minIdx: Int = 0,
        anchorPt: Pair<Double, Double>? = null
    ): String {
        if (pts.size < 2 || segs.isEmpty()) return emptyFc()
        val features = JSONArray()
        var attachedAnchor = false
        for (seg in segs) {
            if (seg.endIdx < minIdx) continue
            val s = seg.startIdx.coerceAtLeast(minIdx).coerceIn(0, pts.lastIndex)
            val e = seg.endIdx.coerceIn(s, pts.lastIndex)
            val coords = JSONArray()
            if (!attachedAnchor && anchorPt != null && seg.startIdx <= minIdx) {
                coords.put(JSONArray().put(anchorPt.second).put(anchorPt.first))
                attachedAnchor = true
            }
            for (i in s..e) {
                coords.put(JSONArray().put(pts[i].second).put(pts[i].first))
            }
            if (coords.length() < 2) continue
            val sevKey = when (seg.severity) {
                TrafficSeverity.FREE -> "free"
                TrafficSeverity.MODERATE -> "moderate"
                TrafficSeverity.HEAVY -> "heavy"
                TrafficSeverity.SEVERE -> "severe"
            }
            features.put(
                JSONObject()
                    .put("type", "Feature")
                    .put(
                        "properties",
                        JSONObject()
                            .put("sev", sevKey)
                            .put("color", trafficColorHexFor(seg.severity))
                    )
                    .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
            )
        }
        if (features.length() == 0) return emptyFc()
        return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
    }

    fun updateRoute(
        pts: List<Pair<Double, Double>>?,
        trafficSegments: List<TrafficSegment> = emptyList()
    ) {
        routePts = pts
        routeTrafficSegs = trafficSegments
        routePassedPts = emptyList()
        routeRemainingPts = pts ?: emptyList()
        routePassedStartIdx = 0
        if (pts == null || pts.size < 2) {
            setGeoJson("say-route-passed-src", emptyFc())
            setGeoJson("say-route-src", emptyFc())
            setGeoJson("say-route-traffic-src", emptyFc())
            setGeoJson("say-dest-src", emptyFc())
            return
        }
        setGeoJson("say-route-passed-src", emptyFc())
        setGeoJson("say-route-src", lineStringFc(pts))
        setGeoJson("say-route-traffic-src", trafficSegmentsFc(pts, trafficSegments, minIdx = 0))
        val end = pts.last()
        setGeoJson("say-dest-src", pointFc(end.first, end.second, JSONObject()))
    }

    fun updateRouteProgress(
        passedPts: List<Pair<Double, Double>>,
        remainingPts: List<Pair<Double, Double>>,
        passedStartIdx: Int = 0
    ) {
        routePassedPts = passedPts
        routeRemainingPts = remainingPts
        routePassedStartIdx = passedStartIdx
        val hidePassed = mapVisualCfg.routePassedColorHex.equals("none", ignoreCase = true)
        setGeoJson("say-route-passed-src", if (hidePassed) emptyFc() else lineStringFc(passedPts))
        setGeoJson("say-route-src", lineStringFc(remainingPts))
        val fullPts = routePts
        if (fullPts != null && routeTrafficSegs.isNotEmpty()) {
            setGeoJson(
                "say-route-traffic-src",
                trafficSegmentsFc(
                    pts = fullPts,
                    segs = routeTrafficSegs,
                    minIdx = passedStartIdx,
                    anchorPt = remainingPts.firstOrNull()
                )
            )
        } else {
            setGeoJson("say-route-traffic-src", emptyFc())
        }
        val end = remainingPts.lastOrNull() ?: routePts?.lastOrNull()
        if (end != null) {
            setGeoJson("say-dest-src", pointFc(end.first, end.second, JSONObject()))
        }
    }

    fun applyMapVisualConfig(cfg: MapVisualConfig) {
        val searchChanged = cfg.searchPinScale != mapVisualCfg.searchPinScale ||
            cfg.searchPinColor != mapVisualCfg.searchPinColor
        mapVisualCfg = cfg
        val s = style ?: return
        applyMapVisualToStyle(s)
        if (searchChanged && cachedSearchResults.isNotEmpty()) {
            updateSearchResults(cachedSearchResults, cachedSearchSelectedIdx)
        }
        if (routePassedPts.size >= 2 || routeRemainingPts.size >= 2) {
            updateRouteProgress(routePassedPts, routeRemainingPts, routePassedStartIdx)
        }
    }

    private fun applyMapVisualToStyle(s: Style) {
        val cfg = mapVisualCfg
        val routeColor = if (cfg.routeColorHex.startsWith("#")) cfg.routeColorHex else "#2563EB"
        val hidePassed = cfg.routePassedColorHex.equals("none", ignoreCase = true)
        val passedColor = if (!hidePassed && cfg.routePassedColorHex.startsWith("#")) cfg.routePassedColorHex else "#94A3B8"
        val w = cfg.routeWidth.coerceIn(6.5f, 13.5f)

        (s.getLayer("say-route-casing") as? LineLayer)?.setProperties(
            PropertyFactory.lineWidth(w + 5.0f),
            PropertyFactory.lineOpacity(0.90f)
        )
        (s.getLayer("say-route-layer") as? LineLayer)?.setProperties(
            PropertyFactory.lineColor(routeColor),
            PropertyFactory.lineWidth(w)
        )
        (s.getLayer("say-route-traffic-layer") as? LineLayer)?.setProperties(
            PropertyFactory.lineWidth(w + 0.4f)
        )
        (s.getLayer("say-route-passed-layer") as? LineLayer)?.setProperties(
            PropertyFactory.lineColor(passedColor),
            PropertyFactory.lineWidth((w * 0.78f).coerceAtLeast(4.2f)),
            PropertyFactory.lineOpacity(if (hidePassed) 0f else 0.52f)
        )
        val pinFactor = if (focusMode == MapFocusMode.NAVIGATION) 0.74f else 1.0f
        (s.getLayer("say-pins-layer") as? SymbolLayer)?.setProperties(
            PropertyFactory.iconSize(0.60f * cfg.savedPinScale * pinFactor),
            PropertyFactory.textSize((14.0f + (cfg.savedPinScale - 1.0f) * 3.0f).coerceIn(13f, 18f))
        )
    }

    fun setFocusMode(mode: MapFocusMode) {
        if (focusMode == mode) return
        focusMode = mode
        val s = style ?: return
        applyFocusModeToStyle(s)
    }

    private fun applyFocusModeToStyle(s: Style) {
        fun setVis(layerId: String, visible: Boolean) {
            s.getLayer(layerId)?.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE)
            )
        }
        val desertNameLayers = listOf(
            "say-names-reserve",
            "say-names-hijra-major",
            "say-names-hijra-minor",
            "say-names-jabal",
            "say-names-wadi",
            "say-names-nafud",
            "say-names-fayad",
            "say-names-water"
        )
        when (focusMode) {
            MapFocusMode.NORMAL -> {
                setVis("say-tower-coverage-fill", true)
                setVis("say-tower-coverage-line", true)
                setVis("say-tower-guide-line", true)
                setVis("say-towers-cluster-bg", true)
                setVis("say-towers-cluster-count", true)
                setVis("say-towers-layer", true)
                setVis("say-tower-focus-layer", true)
                setVis("say-major-dot", true)
                setVis("say-major-txt", true)
                setVis("say-live-pois-layer", true)
                desertNameLayers.forEach { setVis(it, true) }
                setVis("say-hazards-glow", true)
                setVis("say-hazards-layer", true)
            }
            MapFocusMode.SEARCH -> {
                // Hide distracting cell towers, micro-landmarks, and hazards so search pins shine cleanly!
                setVis("say-tower-coverage-fill", false)
                setVis("say-tower-coverage-line", false)
                setVis("say-tower-guide-line", false)
                setVis("say-towers-cluster-bg", false)
                setVis("say-towers-cluster-count", false)
                setVis("say-towers-layer", false)
                setVis("say-tower-focus-layer", false)
                setVis("say-major-dot", false)
                setVis("say-major-txt", false)
                setVis("say-live-pois-layer", false)
                desertNameLayers.forEach { setVis(it, false) }
                setVis("say-hazards-glow", false)
                setVis("say-hazards-layer", false)
            }
            MapFocusMode.NAVIGATION -> {
                // Laser focus on the active route, destination, stops, and road hazards — zero tower/POI clutter!
                setVis("say-tower-coverage-fill", false)
                setVis("say-tower-coverage-line", false)
                setVis("say-tower-guide-line", false)
                setVis("say-towers-cluster-bg", false)
                setVis("say-towers-cluster-count", false)
                setVis("say-towers-layer", false)
                setVis("say-tower-focus-layer", false)
                setVis("say-major-dot", false)
                setVis("say-major-txt", false)
                setVis("say-live-pois-layer", false)
                desertNameLayers.forEach { setVis(it, false) }
                setVis("say-hazards-glow", true)
                setVis("say-hazards-layer", true)
            }
        }
        applyMapVisualToStyle(s)
        applyTowerClusterZoomVisibility(s)
    }

    fun updateStart(pt: Pt?) {
        if (pt == null) {
            setGeoJson("say-start-src", emptyFc())
            return
        }
        val fc = pointFc(pt.lat, pt.lng, JSONObject())
        setGeoJson("say-start-src", fc)
    }

    fun updatePicked(lat: Double?, lng: Double?) {
        if (lat == null || lng == null) {
            setGeoJson("say-picked-src", emptyFc())
            return
        }
        setGeoJson("say-picked-src", pointFc(lat, lng, JSONObject()))
    }

    private fun renderUserAt(lat: Double, lng: Double, hdgDeg: Double) {
        if (!userUse3DArrow) {
            if (_user3DFrame.value.visible) _user3DFrame.value = Car3DFrame(visible = false)
            return
        }
        val m = map ?: return
        val cam = m.cameraPosition
        val camBearing = cam.bearing
        val camTilt = cam.tilt.coerceIn(0.0, 66.0)
        val pt = runCatching { m.projection.toScreenLocation(LatLng(lat, lng)) }.getOrNull() ?: return
        val relYaw = (((hdgDeg - camBearing) % 360.0) + 360.0) % 360.0
        _user3DFrame.value = Car3DFrame(
            visible = true,
            screenX = pt.x,
            screenY = pt.y,
            relYawDeg = relYaw.toFloat(),
            pitchDeg = camTilt.toFloat(),
            zoom = cam.zoom,
            modelId = userArrowModelId,
            colorInt = userArrowColorInt,
            sizeScale = userArrowScale,
            showCone = userArrowShowCone
        )
    }

    private fun refreshUserProjection() {
        if (!userUse3DArrow) return
        val la = animUserLat ?: userLat ?: return
        val lo = animUserLng ?: userLng ?: return
        renderUserAt(la, lo, animUserHdg)
    }

    fun updateUserHeading(hdgDeg: Double) {
        if (!hdgDeg.isFinite()) return
        val norm = ((hdgDeg % 360.0) + 360.0) % 360.0
        userHeading = norm
        val delta = shortestAngleDelta(animUserHdg, norm)
        animUserHdg = ((animUserHdg + delta * 0.45) % 360.0 + 360.0) % 360.0
        refreshUserProjection()
    }

    fun updateUserLocation(
        lat: Double?,
        lng: Double?,
        hdgDeg: Double? = null,
        use3DArrow: Boolean = false,
        modelId: String = "arrow",
        colorInt: Int = 0xFF0EA5E9.toInt(),
        sizeScale: Float = 1.08f,
        showCone: Boolean = true
    ) {
        userLat = lat
        userLng = lng
        userUse3DArrow = use3DArrow
        userArrowModelId = modelId
        userArrowColorInt = colorInt
        userArrowScale = sizeScale
        userArrowShowCone = showCone

        if (lat == null || lng == null) {
            userAnimator?.cancel()
            animUserLat = null
            animUserLng = null
            prevUserLat = null
            prevUserLng = null
            setGeoJson("say-user-src", emptyFc())
            _user3DFrame.value = Car3DFrame(visible = false)
            return
        }

        if (hdgDeg != null && hdgDeg.isFinite() && hdgDeg >= 0.0) {
            userHeading = ((hdgDeg % 360.0) + 360.0) % 360.0
            prevUserLat = lat
            prevUserLng = lng
        } else if (prevUserLat == null || prevUserLng == null) {
            prevUserLat = lat
            prevUserLng = lng
        } else if (GeoMath.meters(prevUserLat!!, prevUserLng!!, lat, lng) > 4.5) {
            userHeading = GeoMath.bearing(prevUserLat!!, prevUserLng!!, lat, lng)
            prevUserLat = lat
            prevUserLng = lng
        }

        if (use3DArrow) {
            // Hide legacy flat blue circle when rendering the real-time 3D directional arrow + beam
            setGeoJson("say-user-src", emptyFc())
        } else {
            _user3DFrame.value = Car3DFrame(visible = false)
        }

        val startLat = animUserLat
        val startLng = animUserLng
        val startHdg = animUserHdg
        val targetHdg = userHeading
        val distM = if (startLat != null && startLng != null) GeoMath.meters(startLat, startLng, lat, lng) else 9999.0

        if (startLat == null || startLng == null || distM > 400.0 || distM < 0.35) {
            userAnimator?.cancel()
            animUserLat = lat
            animUserLng = lng
            animUserHdg = targetHdg
            if (use3DArrow) {
                renderUserAt(lat, lng, targetHdg)
            } else {
                setGeoJson("say-user-src", pointFc(lat, lng, JSONObject()))
            }
            return
        }

        val nowMs = android.os.SystemClock.elapsedRealtime()
        val adaptiveDur = if (lastUserFixAtMs > 0L) (nowMs - lastUserFixAtMs).coerceIn(360L, 1150L) else 720L
        lastUserFixAtMs = nowMs

        val hdgDelta = shortestAngleDelta(startHdg, targetHdg)
        userAnimator?.cancel()
        userAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = adaptiveDur
            interpolator = linearInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val curLat = startLat + (lat - startLat) * f
                val curLng = startLng + (lng - startLng) * f
                val curHdg = ((startHdg + hdgDelta * f) % 360.0 + 360.0) % 360.0
                animUserLat = curLat
                animUserLng = curLng
                animUserHdg = curHdg
                if (userUse3DArrow) {
                    renderUserAt(curLat, curLng, curHdg)
                } else {
                    setGeoJson("say-user-src", pointFc(curLat, curLng, JSONObject()))
                }
            }
            start()
        }
    }

    fun clearCar() {
        carAnimator?.cancel()
        carLat = null
        carLng = null
        animCarLat = null
        animCarLng = null
        _car3DFrame.value = Car3DFrame(visible = false)
        setGeoJson("say-car-src", emptyFc())
    }

    fun updateConvoyMembers(members: List<ConvoyMapPin>) {
        cachedConvoyPins = members
        if (members.isEmpty()) {
            setGeoJson("say-convoy-src", emptyFc())
            return
        }
        val feats = JSONArray()
        for (m in members) {
            val (color, labelText) = if (m.isCamp) {
                "#0EA5E9" to "⛺ ${m.name}"
            } else {
                val decoded = ConvoyProtocolCodec.decode(m.status, m.statusNote)
                val leaderPrefix = if (m.isLeader) "👑 " else ""
                val spdTag = if (m.spd >= 3L && !decoded.isUrgentSos) " • ${m.spd}كم/س" else ""
                val statusSuffix = if (decoded.type.shortMapTag.isNotEmpty()) " (${decoded.type.shortMapTag})" else ""
                decoded.type.colorHex to "$leaderPrefix${m.name}$statusSuffix$spdTag"
            }
            val props = JSONObject()
                .put("color", color)
                .put("label", sanitizeMapLabel(labelText))
            feats.put(pointFeature(m.lat, m.lng, props))
        }
        setGeoJson("say-convoy-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun fitConvoyPoints(points: List<Pair<Double, Double>>) {
        val m = map ?: return
        val valid = points.filter { (la, lo) -> la.isFinite() && lo.isFinite() && (la != 0.0 || lo != 0.0) }
        if (valid.isEmpty()) return
        if (valid.size == 1) {
            goTo(valid[0].first, valid[0].second, 15.0)
            return
        }
        runCatching {
            val builder = LatLngBounds.Builder()
            valid.forEach { (la, lo) -> builder.include(LatLng(la, lo)) }
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 90, 170, 90, 220))
        }
    }

    private fun shortestAngleDelta(fromDeg: Double, toDeg: Double): Double {
        var delta = (toDeg - fromDeg) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        return delta
    }

    private var lastCarLabel: String = ""

    private fun renderCarAt(lat: Double, lng: Double, hdgDeg: Double, cfg: CarIconConfig) {
        val m = map ?: return
        val cam = m.cameraPosition
        val camBearing = cam.bearing
        val camTilt = cam.tilt.coerceIn(0.0, 66.0)
        lastRenderedTilt = camTilt
        lastRenderedBearing = camBearing
        val pt = runCatching { m.projection.toScreenLocation(LatLng(lat, lng)) }.getOrNull() ?: return
        val relYaw = if (cfg.rotate) {
            (((hdgDeg - camBearing) % 360.0) + 360.0) % 360.0
        } else {
            0.0
        }
        val hex = if (cfg.colorHex == "auto") lastCarColor else cfg.colorHex
        val bodyColor = runCatching { android.graphics.Color.parseColor(hex) }.getOrDefault(0xFF2563EB.toInt())
        _car3DFrame.value = Car3DFrame(
            visible = true,
            screenX = pt.x,
            screenY = pt.y,
            relYawDeg = relYaw.toFloat(),
            pitchDeg = camTilt.toFloat(),
            zoom = cam.zoom,
            modelId = cfg.modelId,
            colorInt = bodyColor,
            sizeScale = cfg.size,
            showCone = cfg.cone,
            label = lastCarLabel
        )
    }

    private fun refreshCarProjection(cfg: CarIconConfig = AppPrefs.carIcon.value) {
        val la = animCarLat ?: carLat ?: return
        val lo = animCarLng ?: carLng ?: return
        renderCarAt(la, lo, animCarHdg, cfg)
    }

    fun updateCar(
        lat: Double,
        lng: Double,
        autoColor: String,
        hdg: Int = -1,
        moving: Boolean = true,
        cfg: CarIconConfig = AppPrefs.carIcon.value,
        label: String = ""
    ) {
        carLat = lat
        carLng = lng
        lastCarColor = autoColor
        lastCarLabel = label
        if (hdg >= 0 && moving) {
            heading = hdg.toDouble()
            prevLat = lat; prevLng = lng
        } else if (prevLat == null) {
            prevLat = lat; prevLng = lng
        } else if (GeoMath.meters(prevLat!!, prevLng!!, lat, lng) > 4.0) {
            heading = GeoMath.bearing(prevLat!!, prevLng!!, lat, lng)
            prevLat = lat; prevLng = lng
        }
        // Keep legacy flat 2D symbol layer empty — Car3DOverlay renders the real-time 3D vehicle
        setGeoJson("say-car-src", emptyFc())

        val startLat = animCarLat
        val startLng = animCarLng
        val startHdg = animCarHdg
        val targetHdg = heading
        val distM = if (startLat != null && startLng != null) GeoMath.meters(startLat, startLng, lat, lng) else 9999.0

        if (startLat == null || startLng == null || distM > 500.0 || distM < 0.4) {
            carAnimator?.cancel()
            animCarLat = lat
            animCarLng = lng
            animCarHdg = targetHdg
            renderCarAt(lat, lng, targetHdg, cfg)
            return
        }

        val nowMs = android.os.SystemClock.elapsedRealtime()
        val adaptiveDur = if (lastCarFixAtMs > 0L) (nowMs - lastCarFixAtMs).coerceIn(360L, 1150L) else 750L
        lastCarFixAtMs = nowMs

        val hdgDelta = shortestAngleDelta(startHdg, targetHdg)
        carAnimator?.cancel()
        carAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = adaptiveDur
            interpolator = linearInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val curLat = startLat + (lat - startLat) * f
                val curLng = startLng + (lng - startLng) * f
                val curHdg = (startHdg + hdgDelta * f + 360.0) % 360.0
                animCarLat = curLat
                animCarLng = curLng
                animCarHdg = curHdg
                renderCarAt(curLat, curLng, curHdg, cfg)
            }
            start()
        }
    }

    fun redrawCar(cfg: CarIconConfig = AppPrefs.carIcon.value) {
        val la = animCarLat ?: carLat ?: return
        val lo = animCarLng ?: carLng ?: return
        renderCarAt(la, lo, animCarHdg, cfg)
    }

    /** Strip UTF-16 surrogates (emojis) & variation selectors so MapLibre never requests invalid PBF glyph ranges (55296-56575). */
    private fun sanitizeMapLabel(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (!ch.isSurrogate() && ch != '\uFE0F' && ch != '\uFE0E') {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    fun updatePins(pins: List<Pin>) {
        val s = style ?: return
        if (pins.isEmpty()) {
            setGeoJson("say-pins-src", emptyFc())
            return
        }
        val feats = JSONArray()
        for (p in pins) {
            val imgKey = "pin-${MapBitmaps.pinShapeById(p.icon).id}"
            if (addedPinImages.add(imgKey)) {
                runCatching { s.addImage(imgKey, MapBitmaps.renderPin(p.icon)) }
            }
            feats.put(pointFeature(p.lat, p.lng, JSONObject().put("img", imgKey).put("name", sanitizeMapLabel(p.name))))
        }
        setGeoJson("say-pins-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun updateSearchResults(places: List<Place>, selectedIndex: Int = -1) {
        cachedSearchResults = places
        cachedSearchSelectedIdx = selectedIndex
        val s = style ?: return
        if (places.isEmpty()) {
            setGeoJson("say-search-src", emptyFc())
            return
        }
        val cfg = mapVisualCfg
        val pinColorKey = cfg.searchPinColor.replace("#", "")
        val feats = JSONArray()
        // Render unselected pins first so the selected pin draws cleanly on top
        val order = places.indices.sortedBy { if (it == selectedIndex) 1 else 0 }
        for (idx in order) {
            val p = places[idx]
            val isSel = idx == selectedIndex
            val rank = idx + 1
            val catKey = p.categoryId.ifBlank { "default" }
            val imgKey = "srch-$catKey-$pinColorKey-$rank-${if (isSel) 1 else 0}"
            if (addedSearchImages.add(imgKey)) {
                runCatching {
                    s.addImage(imgKey, MapBitmaps.renderSearchPin(catKey, isSel, rank, cfg.searchPinColor))
                }
            }
            val cleanName = sanitizeMapLabel(p.name)
            val shortLabel = if (cleanName.length > 22) cleanName.take(21) + "…" else cleanName
            val scaleFactor = (if (isSel) 0.78 else 0.62) * cfg.searchPinScale.toDouble()
            val txtSize = (if (isSel) 14.5 else 12.8) + (cfg.searchPinScale - 1.0) * 2.4
            feats.put(
                pointFeature(
                    p.lat,
                    p.lng,
                    JSONObject()
                        .put("idx", idx)
                        .put("img", imgKey)
                        .put("name", shortLabel)
                        .put("scale", scaleFactor.coerceIn(0.45, 1.55))
                        .put("txtSize", txtSize.coerceIn(12.0, 18.5))
                        .put("txtColor", if (isSel) "#0F172A" else "#1E293B")
                )
            )
        }
        setGeoJson("say-search-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun fitSearchResults(origin: Pair<Double, Double>?, places: List<Place>) {
        val m = map ?: return
        if (places.isEmpty()) return
        if (places.size == 1) {
            m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(places[0].lat, places[0].lng), 15.5))
            return
        }
        runCatching {
            val builder = LatLngBounds.Builder()
            origin?.let { builder.include(LatLng(it.first, it.second)) }
            // Frame the closest 8 results with generous open map space
            places.take(8).forEach { builder.include(LatLng(it.lat, it.lng)) }
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80, 140, 80, 210))
        }
    }

    fun updateHazards(hazards: List<RoadHazard>, activeConvoyCode: String = "") {
        cachedHazards = hazards
        cachedHazardConvoyCode = activeConvoyCode
        val s = style ?: return
        if (hazards.isEmpty()) {
            setGeoJson("say-hazards-src", emptyFc())
            return
        }
        val feats = JSONArray()
        for (h in hazards) {
            val isConvoy = activeConvoyCode.isNotEmpty() && h.convoyCode.equals(activeConvoyCode, ignoreCase = true)
            val imgKey = "haz-${h.type.id}-${if (isConvoy) 1 else 0}"
            if (addedHazardImages.add(imgKey)) {
                runCatching { s.addImage(imgKey, MapBitmaps.renderHazard(h.type.id, isConvoy)) }
            }
            val labelText = if (isConvoy) "قافلة • ${h.type.shortLabel}" else h.type.shortLabel
            feats.put(
                pointFeature(
                    h.lat,
                    h.lng,
                    JSONObject()
                        .put("id", h.id)
                        .put("img", imgKey)
                        .put("color", h.type.colorHex)
                        .put("label", sanitizeMapLabel(labelText))
                )
            )
        }
        setGeoJson("say-hazards-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun updateTowers(towers: List<Tower>) {
        val s = style ?: return
        if (towers.isEmpty()) {
            setGeoJson("say-towers-src", emptyFc())
            return
        }
        val withLabel = (map?.cameraPosition?.zoom ?: 0.0) >= 12.2
        val feats = JSONArray()
        for (t in towers) {
            val imgKey = "tw3-${t.net}-${t.gen}-${if (withLabel) 1 else 0}"
            if (addedTowerImages.add(imgKey)) {
                runCatching { s.addImage(imgKey, MapBitmaps.renderTower(t.colorHex, t.displayLabel, withLabel, isNearest = false)) }
            }
            feats.put(
                pointFeature(
                    t.lat,
                    t.lng,
                    JSONObject()
                        .put("img", imgKey)
                        .put("color", t.colorHex)
                        .put("lat", t.lat)
                        .put("lng", t.lng)
                        .put("net", t.net)
                        .put("radio", t.radio)
                        .put("range", t.range)
                        .put("source", t.source)
                )
            )
        }
        setGeoJson("say-towers-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    /**
     * Highlights the tapped/nearest tower on top of all symbols, draws a geodesic coverage ring ONLY
     * when a tower is explicitly selected, and draws a subtle dashed guide line from user origin in
     * Desert mode or when weak signal / nearest-tower navigation is active.
     */
    fun updateTowerFocus(
        selectedTower: Tower?,
        nearestTower: Tower?,
        userOrigin: Pair<Double, Double>?,
        showGuideLine: Boolean
    ) {
        val s = style ?: return
        val focusTower = selectedTower ?: nearestTower
        if (focusTower == null) {
            setGeoJson("say-tower-focus-src", emptyFc())
            setGeoJson("say-tower-coverage-src", emptyFc())
            setGeoJson("say-tower-guide-src", emptyFc())
            return
        }

        // 1. Highlighted 3D Lattice Focus Tower (always upright & visible above clusters)
        val focusKey = "tw3-focus-${focusTower.net}-${focusTower.gen}"
        if (addedTowerImages.add(focusKey)) {
            runCatching {
                s.addImage(
                    focusKey,
                    MapBitmaps.renderTower(
                        colorHex = focusTower.colorHex,
                        label = focusTower.displayLabel,
                        withLabel = true,
                        isNearest = true
                    )
                )
            }
        }
        val focusFeat = pointFeature(
            focusTower.lat,
            focusTower.lng,
            JSONObject()
                .put("img", focusKey)
                .put("color", focusTower.colorHex)
                .put("lat", focusTower.lat)
                .put("lng", focusTower.lng)
                .put("net", focusTower.net)
                .put("radio", focusTower.radio)
                .put("range", focusTower.range)
                .put("source", focusTower.source)
        )
        setGeoJson(
            "say-tower-focus-src",
            JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(focusFeat)).toString()
        )

        // 2. Geodesic coverage radius polygon ONLY for the actively selected tower
        if (selectedTower != null) {
            val radiusM = selectedTower.range.takeIf { it > 0 }?.coerceIn(700, 12_000) ?: 3_000
            setGeoJson("say-tower-coverage-src", buildCoverageCircleGeoJson(selectedTower.lat, selectedTower.lng, radiusM, selectedTower.colorHex))
        } else {
            setGeoJson("say-tower-coverage-src", emptyFc())
        }

        // 3. Subtle dashed compass guide line from user -> nearest/selected tower
        if (showGuideLine && userOrigin != null) {
            val distM = GeoMath.meters(userOrigin.first, userOrigin.second, focusTower.lat, focusTower.lng)
            if (distM in 30.0..180_000.0) {
                val coords = JSONArray()
                    .put(JSONArray().put(userOrigin.second).put(userOrigin.first))
                    .put(JSONArray().put(focusTower.lng).put(focusTower.lat))
                val lineFeat = JSONObject()
                    .put("type", "Feature")
                    .put("properties", JSONObject().put("color", focusTower.colorHex))
                    .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
                setGeoJson(
                    "say-tower-guide-src",
                    JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(lineFeat)).toString()
                )
            } else {
                setGeoJson("say-tower-guide-src", emptyFc())
            }
        } else {
            setGeoJson("say-tower-guide-src", emptyFc())
        }
    }

    private fun buildCoverageCircleGeoJson(lat: Double, lng: Double, radiusMeters: Int, colorHex: String): String {
        val steps = 56
        val earthR = 6_371_000.0
        val latRad = Math.toRadians(lat)
        val dLat = radiusMeters / earthR
        val cosLat = Math.cos(latRad).coerceAtLeast(0.05)
        val ring = JSONArray()
        for (i in 0..steps) {
            val theta = 2.0 * Math.PI * (i.toDouble() / steps)
            val pLat = lat + Math.toDegrees(dLat * Math.cos(theta))
            val pLng = lng + Math.toDegrees((dLat * Math.sin(theta)) / cosLat)
            ring.put(JSONArray().put(pLng).put(pLat))
        }
        val poly = JSONObject()
            .put("type", "Feature")
            .put("properties", JSONObject().put("color", colorHex))
            .put("geometry", JSONObject().put("type", "Polygon").put("coordinates", JSONArray().put(ring)))
        return JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(poly)).toString()
    }

    /** Detects whether the user tapped a clustered cell tower badge and returns its center to zoom in. */
    fun queryTowerClusterAt(lat: Double, lng: Double): LatLng? {
        val m = map ?: return null
        return runCatching {
            val pt = m.projection.toScreenLocation(LatLng(lat, lng))
            val box = RectF(pt.x - 30f, pt.y - 30f, pt.x + 30f, pt.y + 30f)
            val feats = m.queryRenderedFeatures(box, "say-towers-cluster-bg", "say-towers-cluster-count")
            val first = feats.firstOrNull() ?: return@runCatching null
            val geom = first.geometry()
            if (geom is org.maplibre.geojson.Point) {
                LatLng(geom.latitude(), geom.longitude())
            } else {
                LatLng(lat, lng)
            }
        }.getOrNull()
    }

    /** Detects whether the user tapped an individual 3D cell tower icon (or the focused nearest tower). */
    fun queryTowerAt(lat: Double, lng: Double): Tower? {
        val m = map ?: return null
        return runCatching {
            val pt = m.projection.toScreenLocation(LatLng(lat, lng))
            // Tall vertical box upward from tap point to catch upright 3D lattice mast nicely
            val box = RectF(pt.x - 32f, pt.y - 44f, pt.x + 32f, pt.y + 24f)
            val feats = m.queryRenderedFeatures(box, "say-tower-focus-layer", "say-towers-layer")
            val f = feats.firstOrNull { !it.hasProperty("point_count") && it.hasProperty("net") } ?: return@runCatching null
            val tLat = runCatching { f.getNumberProperty("lat")?.toDouble() }.getOrNull() ?: return@runCatching null
            val tLng = runCatching { f.getNumberProperty("lng")?.toDouble() }.getOrNull() ?: return@runCatching null
            val net = runCatching { f.getNumberProperty("net")?.toInt() }.getOrNull() ?: 0
            val radio = runCatching { if (f.hasProperty("radio")) f.getStringProperty("radio") else "" }.getOrNull().orEmpty()
            val range = runCatching { f.getNumberProperty("range")?.toInt() }.getOrNull() ?: 2500
            val source = runCatching { if (f.hasProperty("source")) f.getStringProperty("source") else "" }.getOrNull().orEmpty()
            Tower(lat = tLat, lng = tLng, net = net, radio = radio, range = range, source = source)
        }.getOrNull()
    }

    private fun registerPoiAndDesertBadges(s: Style) = runCatching {
        // 1. Register procedural Canvas cartographic patterns & desert symbols (reserve_hatch, sand_stipple, peak_tri, town_dot_red, well_drop_blue)
        CartographicBitmaps.attachToStyle(s)

        fun drawBadge(bgHex: String, glyph: String): android.graphics.Bitmap {
            val size = 48
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val cx = size / 2f
            val cy = size / 2f
            val r = size * 0.43f
            val shadow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(80, 0, 0, 0)
            }
            canvas.drawCircle(cx, cy + 1.5f, r, shadow)
            val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor(bgHex)
            }
            canvas.drawCircle(cx, cy, r, bg)
            val border = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 3.2f
            }
            canvas.drawCircle(cx, cy, r - 1.5f, border)
            val fg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 3.2f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
            }
            val fillFg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = android.graphics.Paint.Style.FILL
            }
            when (glyph) {
                "cross" -> {
                    canvas.drawLine(cx, cy - 8f, cx, cy + 8f, fg)
                    canvas.drawLine(cx - 8f, cy, cx + 8f, cy, fg)
                }
                "cart" -> {
                    canvas.drawRect(cx - 7f, cy - 3f, cx + 7f, cy + 6f, fillFg)
                    canvas.drawArc(cx - 5f, cy - 9f, cx + 5f, cy + 1f, 180f, 180f, false, fg)
                }
                "fuel" -> {
                    val p = android.graphics.Path().apply {
                        moveTo(cx, cy - 9f)
                        quadTo(cx + 8f, cy + 1f, cx, cy + 9f)
                        quadTo(cx - 8f, cy + 1f, cx, cy - 9f)
                        close()
                    }
                    canvas.drawPath(p, fillFg)
                }
                "mosque" -> {
                    val p = android.graphics.Path().apply {
                        moveTo(cx - 8f, cy + 6f)
                        lineTo(cx - 8f, cy + 1f)
                        quadTo(cx, cy - 11f, cx + 8f, cy + 1f)
                        lineTo(cx + 8f, cy + 6f)
                        close()
                    }
                    canvas.drawPath(p, fillFg)
                }
                "food" -> {
                    canvas.drawLine(cx - 4f, cy - 8f, cx - 4f, cy + 8f, fg)
                    canvas.drawLine(cx + 4f, cy - 8f, cx + 4f, cy + 8f, fg)
                    canvas.drawCircle(cx + 4f, cy - 5f, 3.2f, fillFg)
                }
                else -> {
                    val p = android.graphics.Path().apply {
                        moveTo(cx, cy - 8f)
                        lineTo(cx + 8f, cy)
                        lineTo(cx, cy + 8f)
                        lineTo(cx - 8f, cy)
                        close()
                    }
                    canvas.drawPath(p, fillFg)
                }
            }
            return bmp
        }

        val badges = listOf(
            Triple("live-poi-grocery", "#16A34A", "cart"),
            Triple("live-poi-pharmacy", "#DC2626", "cross"),
            Triple("live-poi-fuel", "#EA580C", "fuel"),
            Triple("live-poi-mosque", "#0D9488", "mosque"),
            Triple("live-poi-restaurant", "#D97706", "food")
        )
        for ((key, color, glyph) in badges) {
            if (s.getImage(key) == null) {
                s.addImage(key, drawBadge(color, glyph))
            }
        }
    }

    fun updateNames(list: List<NamedPlace>, darkBase: Boolean = false, themeId: String = "sahara") {
        cachedDesertNames = list
        cachedDesertDarkBase = darkBase
        cachedDesertThemeId = themeId
        // Crisp bright white halo (#FFFFFF, width 2.2) keeps saturated Rahhal/Sayyari category labels legible on every map
        val halo = "#FFFFFF"
        val feats = JSONArray()
        list.forEach { p ->
            val txtColor = p.colorForTheme(themeId, darkBase)
            feats.put(
                pointFeature(
                    p.lat,
                    p.lng,
                    JSONObject()
                        .put("name", sanitizeMapLabel(p.displayName))
                        .put("kind", p.kind)
                        .put("icon", p.iconBadgeKey)
                        .put("color", txtColor)
                        .put("dotColor", p.dotColorHex)
                        .put("halo", halo)
                        .put("rank", p.rank)
                )
            )
        }
        setGeoJson("say-names-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun updateMajorPois(list: List<MajorPoi>) {
        val feats = JSONArray()
        list.forEach { p ->
            feats.put(pointFeature(p.lat, p.lng, JSONObject().put("name", sanitizeMapLabel(p.name)).put("kind", p.kind).put("color", p.colorHex)))
        }
        setGeoJson("say-major-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun updateLivePois(list: List<LiveViewportPoi>, darkBase: Boolean = false) {
        val halo = if (darkBase) "#0B1220" else "#FFFFFF"
        val feats = JSONArray()
        list.forEach { p ->
            feats.put(
                pointFeature(
                    p.lat,
                    p.lng,
                    JSONObject()
                        .put("name", sanitizeMapLabel(p.name))
                        .put("kind", p.kind)
                        .put("category", p.kind)
                        .put("icon", p.iconKey)
                        .put("color", if (darkBase) p.satelliteColorHex else p.colorHex)
                        .put("halo", halo)
                        .put("rank", p.sortRank)
                )
            )
        }
        setGeoJson("say-live-pois-src", JSONObject().put("type", "FeatureCollection").put("features", feats).toString())
    }

    fun updateTracks(on: Boolean) {
        val s = style ?: return
        runCatching { s.removeLayer("say-tracks") }
        if (!on) return
        runCatching {
            if (s.getSource("openmaptiles") != null) {
                val layer = LineLayer("say-tracks", "openmaptiles").apply {
                    sourceLayer = "transportation"
                    minZoom = 7f
                    setFilter(Expression.eq(Expression.get("class"), Expression.literal("track")))
                    setProperties(
                        PropertyFactory.lineColor("#4A3B2C"),
                        PropertyFactory.lineWidth(2.4f),
                        PropertyFactory.lineOpacity(0.84f),
                        PropertyFactory.lineDasharray(arrayOf(3f, 2f))
                    )
                }
                val firstLabelId = s.layers.firstOrNull { l ->
                    l is SymbolLayer && !l.id.startsWith("say-car") && !l.id.startsWith("say-pin") &&
                        !l.id.startsWith("say-dest") && !l.id.startsWith("say-turn") && !l.id.startsWith("say-convoy")
                }?.id
                if (firstLabelId != null && s.getLayer(firstLabelId) != null) {
                    s.addLayerBelow(layer, firstLabelId)
                } else {
                    s.addLayer(layer)
                }
            }
        }
    }

    private fun pointFeature(lat: Double, lng: Double, props: JSONObject): JSONObject =
        JSONObject().put("type", "Feature")
            .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(lng).put(lat)))
            .put("properties", props)

    private fun pointFc(lat: Double, lng: Double, props: JSONObject): String =
        JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(pointFeature(lat, lng, props))).toString()

    // ---- Camera Controls ----
    fun goTo(lat: Double, lng: Double, zoom: Double = 15.0) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), zoom))
    }

    fun fitRoute(pts: List<Pair<Double, Double>>) {
        val m = map ?: return
        if (pts.size < 2) return
        runCatching {
            val builder = LatLngBounds.Builder()
            pts.forEach { builder.include(LatLng(it.first, it.second)) }
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80, 180, 80, 200))
        }
    }

    fun zoomIn() {
        val m = map ?: return
        val cur = m.cameraPosition
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val base = if (nowMs < manualZoomHoldUntilMs) (manualZoomTarget ?: cur.zoom) else cur.zoom
        val nextZoom = (base + 1.0).coerceIn(4.0, 19.5)
        manualZoomTarget = nextZoom
        manualZoomHoldUntilMs = nowMs + 20_000L
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder(cur)
                    .zoom(nextZoom)
                    .tilt(activeTiltTarget(cur.tilt))
                    .build()
            ),
            260
        )
    }

    fun zoomOut() {
        val m = map ?: return
        val cur = m.cameraPosition
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val base = if (nowMs < manualZoomHoldUntilMs) (manualZoomTarget ?: cur.zoom) else cur.zoom
        val nextZoom = (base - 1.0).coerceIn(4.0, 19.5)
        manualZoomTarget = nextZoom
        manualZoomHoldUntilMs = nowMs + 20_000L
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder(cur)
                    .zoom(nextZoom)
                    .tilt(activeTiltTarget(cur.tilt))
                    .build()
            ),
            260
        )
    }

    fun clearManualZoomOverride() {
        manualZoomTarget = null
        manualZoomHoldUntilMs = 0L
    }

    fun resetNorth() {
        val m = map ?: return
        val cur = m.cameraPosition
        m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(cur).bearing(0.0).build()))
    }

    private fun activeTiltTarget(fallbackTilt: Double = 0.0): Double =
        if (_is3dMode.value) NAV_3D_TILT else fallbackTilt

    fun set3dMode(enabled: Boolean) {
        _is3dMode.value = enabled
        if (!enabled) buildingsNearTurnFaded = false
        style?.let { sync3dBuildingsOverlay(it) }
        val m = map ?: return
        val cur = m.cameraPosition
        val nextTilt = if (enabled) NAV_3D_TILT else 0.0
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder(cur).tilt(nextTilt).build()
            ),
            420
        )
    }

    fun toggle3d(): Boolean {
        val next = !_is3dMode.value
        set3dMode(next)
        return next
    }

    /**
     * Smoothly fades 3D building opacity near turns (<180m) so skyscrapers never block turn chevrons.
     */
    fun setBuildingsNearTurnFade(nearTurn: Boolean) {
        if (buildingsNearTurnFaded == nearTurn) return
        buildingsNearTurnFaded = nearTurn
        val s = style ?: return
        if (!s.isFullyLoaded) return
        val targetOpacity = if (nearTurn) 0.46f else 0.84f
        runCatching {
            s.layers.forEach { layer ->
                if (layer is FillExtrusionLayer) {
                    layer.setProperties(PropertyFactory.fillExtrusionOpacity(targetOpacity))
                }
            }
        }
    }

    /**
     * Ensures real 3D extruded buildings (`fill-extrusion`) render with natural real-world proportions
     * (small houses/villas low at ~6m, apartments mid-rise, skyscrapers tall with glass-steel shading)
     * across EVERY base map — including Google Hybrid / Satellite / Road raster styles.
     */
    private fun sync3dBuildingsOverlay(s: Style) {
        if (!s.isFullyLoaded) return
        val want3d = _is3dMode.value
        val targetOpacity = if (buildingsNearTurnFaded) 0.46f else 0.84f
        runCatching {
            val existingExtrusions = s.layers.filterIsInstance<FillExtrusionLayer>()
            if (existingExtrusions.isNotEmpty()) {
                existingExtrusions.forEach { lyr ->
                    lyr.setProperties(
                        PropertyFactory.visibility(if (want3d) Property.VISIBLE else Property.NONE),
                        PropertyFactory.fillExtrusionOpacity(targetOpacity)
                    )
                }
                return
            }
            if (!want3d) return
            if (s.getSource("say-buildings-vec-src") == null) {
                s.addSource(VectorSource("say-buildings-vec-src", "https://tiles.openfreemap.org/planet"))
            }
            val rawHeightExpr = Expression.toNumber(
                Expression.coalesce(
                    Expression.get("render_height"),
                    Expression.get("height"),
                    Expression.literal(6.0)
                )
            )
            val heightExpr = Expression.interpolate(
                Expression.linear(),
                Expression.zoom(),
                Expression.stop(13.2f, 0.0f),
                Expression.stop(14.5f, rawHeightExpr)
            )
            val baseExpr = Expression.toNumber(
                Expression.coalesce(
                    Expression.get("render_min_height"),
                    Expression.get("min_height"),
                    Expression.literal(0.0)
                )
            )
            val colorExpr = Expression.interpolate(
                Expression.linear(),
                rawHeightExpr,
                Expression.stop(0.0, Expression.color(android.graphics.Color.parseColor("#CBD5E1"))),
                Expression.stop(10.0, Expression.color(android.graphics.Color.parseColor("#94A3B8"))),
                Expression.stop(30.0, Expression.color(android.graphics.Color.parseColor("#64748B"))),
                Expression.stop(70.0, Expression.color(android.graphics.Color.parseColor("#3B82F6"))),
                Expression.stop(150.0, Expression.color(android.graphics.Color.parseColor("#38BDF8")))
            )
            val layer = FillExtrusionLayer("say-buildings-3d", "say-buildings-vec-src").apply {
                sourceLayer = "building"
                minZoom = 13.2f
                setProperties(
                    PropertyFactory.fillExtrusionColor(colorExpr),
                    PropertyFactory.fillExtrusionOpacity(targetOpacity),
                    PropertyFactory.fillExtrusionVerticalGradient(true),
                    PropertyFactory.fillExtrusionHeight(heightExpr),
                    PropertyFactory.fillExtrusionBase(baseExpr),
                    PropertyFactory.visibility(Property.VISIBLE)
                )
            }
            if (s.getLayer("say-trail-layer") != null) {
                s.addLayerBelow(layer, "say-trail-layer")
            } else {
                s.addLayer(layer)
            }
        }
    }

    fun visibleBounds(): LatLngBounds? = runCatching { map?.projection?.visibleRegion?.latLngBounds }.getOrNull()

    fun followUpdate(mode: FollowMode, lat: Double, lng: Double, heading: Double?, speed: Int, toNext: Double?, navActive: Boolean) {
        if (mode == FollowMode.FREE) return
        val m = map ?: return
        val cam = m.cameraPosition
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val dynamicTarget = Nav3dCameraMath.computeDynamicCamera(
            speedKmh = speed,
            distToTurnM = toNext,
            navActive = navActive,
            is3dMode = _is3dMode.value
        )
        if (_is3dMode.value) {
            setBuildingsNearTurnFade(navActive && toNext != null && toNext <= 180.0)
        }
        var zoom = cam.zoom
        val holdManual = manualZoomTarget != null && nowMs < manualZoomHoldUntilMs
        if (holdManual) {
            zoom = manualZoomTarget!!
        } else {
            manualZoomTarget = null
            if (mode == FollowMode.AUTO || mode == FollowMode.HEADING) {
                if (kotlin.math.abs(dynamicTarget.zoom - zoom) > 0.25) zoom = dynamicTarget.zoom
            }
        }
        val desiredTilt = dynamicTarget.tilt
        val prevLat = lastFollowLat
        val prevLng = lastFollowLng
        val movedM = if (prevLat != null && prevLng != null) GeoMath.meters(prevLat, prevLng, lat, lng) else 999.0
        val lockRasterNorthUp = AppPrefs.lockNorthUpOnRaster.value && MapStyleEngine.isRasterBakedTextStyle()
        if (m.uiSettings.isRotateGesturesEnabled == lockRasterNorthUp) {
            m.uiSettings.isRotateGesturesEnabled = !lockRasterNorthUp
        }
        val desiredBearing = when {
            lockRasterNorthUp -> 0.0
            mode == FollowMode.HEADING && heading != null && speed >= 3 -> heading
            else -> cam.bearing
        }
        val bearingDiff = if (lastFollowBearing.isFinite()) kotlin.math.abs(shortestAngleDelta(lastFollowBearing, desiredBearing)) else 99.0
        val tiltDiff = kotlin.math.abs(desiredTilt - cam.tilt)

        // Skip redundant camera restarts when stationary (prevents micro-jiggle and animation fighting)
        if (speed < 3 && movedM < 1.2 && bearingDiff < 2.0 && tiltDiff < 2.0 && kotlin.math.abs(zoom - cam.zoom) < 0.25 && (nowMs - lastFollowAtMs) < 1800L) {
            return
        }

        val elapsed = if (lastFollowAtMs > 0L) (nowMs - lastFollowAtMs).coerceIn(380L, 1100L).toInt() else 650
        lastFollowAtMs = nowMs
        lastFollowLat = lat
        lastFollowLng = lng
        lastFollowBearing = desiredBearing

        val target = LatLng(lat, lng)
        // Use linear easeCamera (easingInterpolator = false) so consecutive GPS fixes glide at constant velocity with ZERO stop-start stutter!
        when (mode) {
            FollowMode.HEADING -> {
                m.easeCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder().target(target).zoom(zoom).bearing(desiredBearing).tilt(desiredTilt).build()
                    ),
                    elapsed,
                    false
                )
                if (!lockRasterNorthUp) {
                    syncLabelsForCourseUp(desiredBearing)
                }
            }
            FollowMode.AUTO -> {
                val autoBearing = if (lockRasterNorthUp) 0.0 else cam.bearing
                m.easeCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder().target(target).zoom(zoom).bearing(autoBearing).tilt(desiredTilt).build()
                    ),
                    elapsed,
                    false
                )
            }
            FollowMode.FIXED -> {
                val fixedBearing = if (lockRasterNorthUp) 0.0 else cam.bearing
                m.easeCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder().target(target).zoom(zoom).bearing(fixedBearing).tilt(desiredTilt).build()
                    ),
                    elapsed,
                    false
                )
            }
            FollowMode.FREE -> Unit
        }
    }

    companion object {
        const val NAV_3D_TILT = 56.0

        fun trafficColorHexFor(severity: TrafficSeverity): String = when (severity) {
            TrafficSeverity.FREE -> "#2563EB"
            TrafficSeverity.MODERATE -> "#FACC15"
            TrafficSeverity.HEAVY -> "#EF4444"
            TrafficSeverity.SEVERE -> "#991B1B"
        }
    }

    fun downloadOfflineRegion(
        context: Context,
        name: String,
        kind: String = "خريطة البر",
        bounds: LatLngBounds,
        styleUrl: String,
        minZoom: Double,
        maxZoom: Double,
        onProgress: (Float, String) -> Unit
    ) {
        MapLibre.getInstance(context.applicationContext)
        val om = OfflineManager.getInstance(context.applicationContext)
        runCatching { om.setOfflineMapboxTileCountLimit(15_000L) }
        val def = OfflineTilePyramidRegionDefinition(
            styleUrl,
            bounds,
            minZoom,
            maxZoom,
            context.resources.displayMetrics.density
        )
        val meta = JSONObject()
            .put("name", name)
            .put("kind", kind)
            .put("lat", bounds.center.latitude)
            .put("lng", bounds.center.longitude)
            .toString()
            .toByteArray(Charsets.UTF_8)
        om.createOfflineRegion(def, meta, object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        val pct = if (status.requiredResourceCount > 0) {
                            (status.completedResourceCount.toFloat() / status.requiredResourceCount.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val mb = status.completedResourceSize / (1024.0 * 1024.0)
                        if (status.isComplete) {
                            onProgress(1f, "تم الحفظ ✅ (${"%.1f".format(java.util.Locale.US, mb)} ميجابايت) — تعمل بدون نت")
                        } else {
                            onProgress(pct, "جاري التنزيل… ${(pct * 100).toInt()}% (${"%.1f".format(java.util.Locale.US, mb)} م.ب)")
                        }
                    }

                    override fun onError(error: OfflineRegionError) {
                        onProgress(0f, "صار خطأ — تأكد من النت وجرب منطقة أصغر")
                    }

                    override fun mapboxTileCountLimitExceeded(limit: Long) {
                        onProgress(0f, "تجاوز الحد المسموح للقطع ($limit) — اختر منطقة أصغر")
                    }
                })
                offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }

            override fun onError(error: String) {
                onProgress(0f, "تعذّر بدء التنزيل: $error")
            }
        })
    }

    fun listOfflineRegions(context: Context, onResult: (List<SavedOfflineRegion>) -> Unit) {
        MapLibre.getInstance(context.applicationContext)
        val om = OfflineManager.getInstance(context.applicationContext)
        om.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                val regions = offlineRegions?.toList().orEmpty()
                if (regions.isEmpty()) {
                    onResult(emptyList())
                    return
                }
                val collected = java.util.Collections.synchronizedList(mutableListOf<SavedOfflineRegion>())
                val remaining = java.util.concurrent.atomic.AtomicInteger(regions.size)
                regions.forEach { reg ->
                    val metaJson = runCatching { JSONObject(String(reg.metadata, Charsets.UTF_8)) }.getOrNull()
                    val name = metaJson?.optString("name", "منطقة محفوظة")?.ifBlank { "منطقة محفوظة" } ?: "منطقة محفوظة"
                    val kind = metaJson?.optString("kind", "خريطة البر") ?: "خريطة البر"
                    val defBounds = (reg.definition as? OfflineTilePyramidRegionDefinition)?.bounds
                    val cLat = metaJson?.optDouble("lat", defBounds?.center?.latitude ?: 24.7136) ?: 24.7136
                    val cLng = metaJson?.optDouble("lng", defBounds?.center?.longitude ?: 46.6753) ?: 46.6753
                    reg.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                        override fun onStatus(status: OfflineRegionStatus?) {
                            collected.add(
                                SavedOfflineRegion(
                                    id = reg.id,
                                    name = name,
                                    kind = kind,
                                    sizeBytes = status?.completedResourceSize ?: 0L,
                                    isComplete = status?.isComplete ?: false,
                                    centerLat = cLat,
                                    centerLng = cLng,
                                    region = reg
                                )
                            )
                            if (remaining.decrementAndGet() == 0) {
                                onResult(collected.sortedByDescending { it.id })
                            }
                        }

                        override fun onError(error: String?) {
                            collected.add(SavedOfflineRegion(reg.id, name, kind, 0L, false, cLat, cLng, reg))
                            if (remaining.decrementAndGet() == 0) {
                                onResult(collected.sortedByDescending { it.id })
                            }
                        }
                    })
                }
            }

            override fun onError(error: String) {
                onResult(emptyList())
            }
        })
    }

    fun deleteOfflineRegion(region: OfflineRegion, onDone: (Boolean) -> Unit) {
        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() { onDone(true) }
            override fun onError(error: String) { onDone(false) }
        })
    }

    /**
     * Instant, 100% offline identification from MapLibre's currently rendered vector tiles
     * around the tapped point (roads, POIs, neighborhoods, parks, water, buildings).
     */
    fun queryRenderedAt(lat: Double, lng: Double): List<IdentifyHit> {
        val m = map ?: return emptyList()
        return runCatching {
            val pt = m.projection.toScreenLocation(LatLng(lat, lng))
            // Density-aware touch hitbox (~48dp) so tapping any shop icon or Arabic label hits reliably on both phones & car screens
            val density = android.content.res.Resources.getSystem().displayMetrics.density.coerceIn(1f, 4f)
            val pad = (46f * density).coerceIn(56f, 150f)
            val box = RectF(pt.x - pad, pt.y - pad, pt.x + pad, pt.y + pad)
            val feats = m.queryRenderedFeatures(box)
            if (feats.isEmpty()) return@runCatching emptyList()

            val out = mutableListOf<IdentifyHit>()
            val seen = mutableSetOf<String>()

            for (f in feats) {
                fun prop(k: String): String? = runCatching {
                    if (f.hasProperty(k)) f.getStringProperty(k)?.trim()?.takeIf { it.isNotEmpty() } else null
                }.getOrNull()

                val name = prop("name:ar")
                    ?: prop("name_ar")
                    ?: prop("name")
                    ?: prop("name:latin")
                    ?: prop("name_en")
                    ?: prop("brand")
                    ?: prop("ref")
                val cls = (prop("subclass") ?: prop("class") ?: prop("category") ?: prop("type") ?: prop("kind") ?: "").lowercase()
                val ref = prop("ref")

                // Skip unnamed generic background polygons
                if (name == null && cls !in setOf(
                        "mosque", "fuel", "hospital", "school", "park", "water", "river",
                        "aerodrome", "airport", "parking", "motorway", "trunk", "primary"
                    )
                ) continue

                val (label, icon, colorHex, rank) = when {
                    cls in setOf("mosque", "place_of_worship") -> Quad("مسجد", Icons.Filled.Mosque, 0xFF0D9488L, 0)
                    cls == "fuel" -> Quad("محطة وقود", Icons.Filled.LocalGasStation, 0xFFEA580CL, 0)
                    cls in setOf("hospital", "clinic", "pharmacy", "doctors", "dentist", "healthcare") -> Quad("مركز صحي / صيدلية", Icons.Filled.LocalHospital, 0xFFDC2626L, 0)
                    cls in setOf("restaurant", "fast_food", "food_court") -> Quad("مطعم", Icons.Filled.Restaurant, 0xFFD97706L, 0)
                    cls in setOf("cafe", "coffee", "ice_cream", "bakery", "pastry", "confectionery") -> Quad("مقهى / مخبز", Icons.Filled.LocalCafe, 0xFF92400EL, 0)
                    cls in setOf("school", "university", "college", "kindergarten") -> Quad("مؤسسة تعليمية", Icons.Filled.School, 0xFF2563EBL, 0)
                    cls in setOf("bank", "atm") -> Quad("بنك / صراف آلي", Icons.Filled.Place, 0xFF1D4ED8L, 0)
                    cls in setOf(
                        "supermarket", "mall", "shop", "convenience", "department_store", "clothes",
                        "electronics", "mobile_phone", "car_repair", "car_parts", "car", "tyres",
                        "hairdresser", "barber", "optician", "jewelry", "perfumery", "furniture",
                        "hardware", "books", "stationery", "laundry", "dry_cleaning", "florist",
                        "greengrocer", "butcher", "kiosk", "wholesale", "grocery"
                    ) -> Quad("محل / متجر", Icons.Filled.Storefront, 0xFFDB2777L, 0)
                    cls in setOf("hotel", "motel", "guest_house", "lodging") -> Quad("فندق / سكن", Icons.Filled.Apartment, 0xFF7C3AEDL, 0)
                    cls in setOf("airport", "aerodrome") -> Quad("مطار", Icons.Filled.Flight, 0xFF4F46E5L, 0)
                    cls == "parking" -> Quad("موقف سيارات", Icons.Filled.LocalParking, 0xFF2563EBL, 2)
                    cls in setOf("motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service", "street", "track", "path", "road") ->
                        Quad(
                            when (cls) {
                                "motorway" -> "طريق سريع"
                                "trunk", "primary" -> "طريق رئيسي"
                                "secondary", "tertiary" -> "طريق فرعي"
                                "track", "path" -> "درب ترابي"
                                else -> "شارع"
                            },
                            Icons.Filled.AddRoad,
                            0xFF475569L,
                            3
                        )
                    cls in setOf("park", "garden", "recreation_ground", "national_park", "protected_area") ->
                        Quad("حديقة / محمية", Icons.Filled.Park, 0xFF16A34AL, 3)
                    cls in setOf("water", "river", "stream", "lake", "pond", "ocean", "sea") ->
                        Quad("مسطح مائي / وادي", Icons.Filled.Water, 0xFF0284C7L, 4)
                    cls in setOf("peak", "volcano", "mountain", "saddle", "cliff", "sand", "desert", "dune", "wadi", "jabal", "fayad", "rawda") ->
                        Quad("معلم طبيعي", Icons.Filled.Terrain, 0xFF15803DL, 2)
                    cls in setOf("suburb", "neighbourhood", "quarter", "district", "city", "town", "village", "hamlet", "locality") ->
                        Quad(
                            when (cls) {
                                "city" -> "مدينة"
                                "town" -> "محافظة / بلدة"
                                "village", "hamlet" -> "قرية / هجرة"
                                else -> "حي / منطقة"
                            },
                            Icons.Filled.LocationCity,
                            0xFF3B82F6L,
                            4
                        )
                    cls == "building" -> Quad("مبنى", Icons.Filled.Apartment, 0xFF64748BL, 5)
                    name != null -> Quad("محل / معلم", Icons.Filled.Storefront, 0xFF2563EBL, 1)
                    else -> Quad("مبنى", Icons.Filled.Home, 0xFF64748BL, 6)
                }

                val title = name ?: label
                val sub = buildList {
                    if (name != null) add(label)
                    if (!ref.isNullOrBlank() && ref != name) add(ref)
                    add("مباشرة من الخريطة")
                }.joinToString(" • ")

                val key = "${title.lowercase()}|$label"
                if (seen.add(key)) {
                    val namedBonus = if (name != null && rank <= 1) -2.5 else 0.0
                    out.add(
                        IdentifyHit(
                            title = title,
                            sub = sub,
                            icon = icon,
                            color = Color(colorHex),
                            score = 4.0 + rank * 4.5 + namedBonus,
                            lat = lat,
                            lng = lng
                        )
                    )
                }
                if (out.size >= 8) break
            }
            out.sortedBy { it.score }
        }.getOrDefault(emptyList())
    }

    private data class Quad(
        val label: String,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
        val colorHex: Long,
        val rank: Int
    )
}

@Composable
fun SayMapView(
    controller: SayMapController,
    styleContent: String?,
    onStyleReady: () -> Unit,
    onUserMove: () -> Unit,
    onIdle: () -> Unit,
    onTap: (lat: Double, lng: Double) -> Unit,
    onLongPress: (lat: Double, lng: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestStyleContent by rememberUpdatedState(styleContent)
    val mapViewHolder = remember { arrayOfNulls<MapView>(1) }
    val loadedStyleRef = remember { arrayOfNulls<String>(1) }
    val lifecycleFlags = remember { BooleanArray(2) } // [0]=started, [1]=resumed

    fun applyStyle(m: MapLibreMap, s: String) {
        if (loadedStyleRef[0] == s) return
        loadedStyleRef[0] = s
        val builder = if (s.trimStart().startsWith("{")) Style.Builder().fromJson(s) else Style.Builder().fromUri(s)
        // Pre-register procedural fill-pattern & icon Bitmaps on Style.Builder so fill-pattern renders on frame 1!
        CartographicBitmaps.attachToBuilder(builder)
        m.setStyle(builder) { loaded ->
            controller.onStyleLoaded(loaded)
            onStyleReady()
        }
    }

    LaunchedEffect(styleContent) {
        val m = controller.map
        if (m != null && !styleContent.isNullOrBlank()) {
            applyStyle(m, styleContent)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            val mv = mapViewHolder[0] ?: return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_START -> if (!lifecycleFlags[0]) {
                        lifecycleFlags[0] = true
                        mv.onStart()
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (!lifecycleFlags[0]) {
                            lifecycleFlags[0] = true
                            mv.onStart()
                        }
                        if (!lifecycleFlags[1]) {
                            lifecycleFlags[1] = true
                            mv.onResume()
                        }
                    }
                    Lifecycle.Event.ON_PAUSE -> if (lifecycleFlags[1]) {
                        lifecycleFlags[1] = false
                        mv.onPause()
                    }
                    Lifecycle.Event.ON_STOP -> if (lifecycleFlags[0]) {
                        lifecycleFlags[0] = false
                        mv.onStop()
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        controller.detach()
                        if (lifecycleFlags[1]) {
                            lifecycleFlags[1] = false
                            mv.onPause()
                        }
                        if (lifecycleFlags[0]) {
                            lifecycleFlags[0] = false
                            mv.onStop()
                        }
                        mv.onDestroy()
                        mapViewHolder[0] = null
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            controller.detach()
            mapViewHolder[0]?.let { mv ->
                runCatching {
                    if (lifecycleFlags[1]) {
                        lifecycleFlags[1] = false
                        mv.onPause()
                    }
                    if (lifecycleFlags[0]) {
                        lifecycleFlags[0] = false
                        mv.onStop()
                    }
                    mv.onDestroy()
                }
                mapViewHolder[0] = null
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            runCatching {
                MapLibre.getInstance(ctx.applicationContext)
                // Use default GLSurfaceView mode (textureMode = false) to avoid
                // MapLibre 11.x TextureViewRenderThread EGL SIGSEGV crashes.
                val options = MapLibreMapOptions.createFromAttributes(ctx).textureMode(false)
                MapView(ctx, options).apply {
                    runCatching {
                        onCreate(null)
                        val state = lifecycleOwner.lifecycle.currentState
                        if (state.isAtLeast(Lifecycle.State.STARTED) && !lifecycleFlags[0]) {
                            lifecycleFlags[0] = true
                            onStart()
                        }
                        if (state.isAtLeast(Lifecycle.State.RESUMED) && !lifecycleFlags[1]) {
                            lifecycleFlags[1] = true
                            onResume()
                        }
                    }
                    mapViewHolder[0] = this
                    getMapAsync { m ->
                        if (mapViewHolder[0] !== this) return@getMapAsync
                        runCatching {
                            controller.attach(m)
                            m.cameraPosition = CameraPosition.Builder()
                                .target(LatLng(24.7136, 46.6753))
                                .zoom(11.0)
                                .build()
                            m.addOnCameraMoveStartedListener { reason ->
                                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                    onUserMove()
                                }
                            }
                            m.addOnCameraIdleListener { onIdle() }
                            m.addOnMapClickListener { ll ->
                                onTap(ll.latitude, ll.longitude)
                                true
                            }
                            m.addOnMapLongClickListener { ll ->
                                onLongPress(ll.latitude, ll.longitude)
                                true
                            }
                            val pendingStyle = latestStyleContent
                            if (!pendingStyle.isNullOrBlank()) {
                                applyStyle(m, pendingStyle)
                            }
                        }
                    }
                }
            }.getOrElse {
                android.widget.FrameLayout(ctx).apply {
                    setBackgroundColor(0xFF0F1720.toInt())
                }
            }
        }
    )
}

/**
 * Pass-through real-time 3D vehicle & navigation pointer overlay synced frame-by-frame
 * with MapLibre's live camera projection (pan, zoom-in/out, rotation, and 2D <-> 3D tilt).
 */
@Composable
fun Car3DOverlay(
    controller: SayMapController,
    modifier: Modifier = Modifier
) {
    val carFrame by controller.car3DFrame.collectAsState()
    val userFrame by controller.user3DFrame.collectAsState()
    val renderer = remember { Car3DRenderer() }
    val density = LocalDensity.current.density

    val badgeTextPaint = remember(density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11.5f * density
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val badgeBgPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE60B1526.toInt()
            style = android.graphics.Paint.Style.FILL
        }
    }
    val badgeBorderPaint = remember(density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
    }

    Canvas(modifier = modifier) {
        val margin = 380f
        fun drawFrame(f: Car3DFrame, scaleOverride: Float = 1f) {
            if (!f.visible) return
            if (!f.screenX.isFinite() || !f.screenY.isFinite()) return
            if (f.screenX < -margin || f.screenX > size.width + margin ||
                f.screenY < -margin || f.screenY > size.height + margin
            ) return

            val zoomScale = Car3DRenderer.zoomScaleFactor(f.zoom)
            val pitchBoost = 1f + (f.pitchDeg / 60f).coerceIn(0f, 1.1f) * 0.16f
            val unitPx = 27.5f * density * zoomScale * pitchBoost * f.sizeScale.coerceIn(0.5f, 2.2f) * scaleOverride

            drawIntoCanvas { canvas ->
                runCatching {
                    renderer.draw(
                        canvas = canvas.nativeCanvas,
                        screenX = f.screenX,
                        screenY = f.screenY,
                        modelId = f.modelId,
                        bodyColor = f.colorInt,
                        relYawDeg = f.relYawDeg,
                        pitchDeg = f.pitchDeg,
                        unitScalePx = unitPx,
                        showCone = f.showCone
                    )
                    if (f.label.isNotBlank()) {
                        val txt = f.label
                        val tw = badgeTextPaint.measureText(txt)
                        val padH = 10f * density
                        val pillH = 22f * density
                        val cy = f.screenY + unitPx * 1.15f + pillH * 0.55f
                        val rect = RectF(
                            f.screenX - tw / 2f - padH,
                            cy - pillH / 2f,
                            f.screenX + tw / 2f + padH,
                            cy + pillH / 2f
                        )
                        val radius = pillH / 2f
                        canvas.nativeCanvas.drawRoundRect(rect, radius, radius, badgeBgPaint)
                        canvas.nativeCanvas.drawRoundRect(rect, radius, radius, badgeBorderPaint)
                        val baseline = cy - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
                        canvas.nativeCanvas.drawText(txt, f.screenX, baseline, badgeTextPaint)
                    }
                }
            }
        }

        // When user is riding inside their own car (phone & car markers overlap), draw the Car ON TOP
        // with a compact user aura underneath so the car is NEVER hidden under the phone arrow!
        val overlapping = carFrame.visible && userFrame.visible &&
            kotlin.math.hypot(
                (carFrame.screenX - userFrame.screenX).toDouble(),
                (carFrame.screenY - userFrame.screenY).toDouble()
            ) < 56.0 * density

        if (overlapping) {
            drawFrame(userFrame, scaleOverride = 0.72f)
            drawFrame(carFrame, scaleOverride = 1.06f)
        } else {
            drawFrame(userFrame)
            drawFrame(carFrame)
        }
    }
}

/**
 * Procedural Canvas Bitmaps for Saudi desert & topographic cartography:
 * - `reserve_hatch`: 32x32px transparent tile with 45° repeating #2E7D32 (38% alpha, 1.5px) lines for Royal/natural reserves
 * - `sand_stipple`: 48x48px transparent tile with #B88D48 (25% alpha) sand dune ripples & grains for Nafud/Dahna/Empty Quarter
 * - `peak_tri`: 18x18px dark grey mountain peak triangle ▲ with thin white border
 * - `town_dot_red`: 12px diameter crimson (#C62828) circle with crisp white ring for hijras, villages & centers
 * - `well_drop_blue`: 16x16px blue (#1565C0) water drop with thin white border for wells & springs
 */
internal object CartographicBitmaps {
    const val PATTERN_RESERVE_HATCH = "reserve_hatch"
    const val PATTERN_SAND_STIPPLE = "sand_stipple"
    const val ICON_PEAK_TRI = "peak_tri"
    const val ICON_TOWN_DOT_RED = "town_dot_red"
    const val ICON_WELL_DROP_BLUE = "well_drop_blue"

    fun createReserveHatchBitmap(): android.graphics.Bitmap {
        val size = 32
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            // #2E7D32 at 38% alpha (0.38 * 255 ≈ 97)
            color = android.graphics.Color.argb(97, 0x2E, 0x7D, 0x32)
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 1.5f
            strokeCap = android.graphics.Paint.Cap.SQUARE
        }
        // Step 8 divides 32 evenly -> 100% seamless 45° repeating diagonal hatch
        val step = 8
        var offset = -size
        while (offset <= size) {
            canvas.drawLine(offset.toFloat(), size.toFloat(), (offset + size).toFloat(), 0f, paint)
            offset += step
        }
        return bmp
    }

    fun createSandStippleBitmap(): android.graphics.Bitmap {
        val size = 48
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        // #B88D48 at 25% alpha (0.25 * 255 ≈ 64)
        val ripplePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(64, 0xB8, 0x8D, 0x48)
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 1.2f
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(64, 0xB8, 0x8D, 0x48)
            style = android.graphics.Paint.Style.FILL
        }
        // Gentle seamless horizontal dune waves (y matches at x=0 and x=48)
        val waveRows = listOf(10f to 0f, 26f to 24f, 42f to 12f)
        for ((yBase, phaseShift) in waveRows) {
            val path = android.graphics.Path()
            for (x in 0..size step 4) {
                val angle = ((x + phaseShift) / size.toFloat()) * (2.0 * Math.PI)
                val y = yBase + (kotlin.math.sin(angle) * 2.2).toFloat()
                if (x == 0) path.moveTo(x.toFloat(), y) else path.lineTo(x.toFloat(), y)
            }
            canvas.drawPath(path, ripplePaint)
        }
        // Fine golden sand grains distributed across the 48x48 tile
        val grains = listOf(
            6f to 6f, 20f to 4f, 36f to 8f,
            12f to 18f, 29f to 17f, 43f to 20f,
            5f to 34f, 19f to 33f, 35f to 35f,
            14f to 45f, 31f to 46f, 45f to 44f
        )
        for ((gx, gy) in grains) {
            canvas.drawCircle(gx, gy, 1.0f, dotPaint)
        }
        return bmp
    }

    fun createPeakTriBitmap(): android.graphics.Bitmap {
        val size = 18
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val tri = android.graphics.Path().apply {
            moveTo(9f, 2.2f)
            lineTo(15.8f, 15.2f)
            lineTo(2.2f, 15.2f)
            close()
        }
        val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#374151")
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawPath(tri, strokePaint)
        canvas.drawPath(tri, fillPaint)
        return bmp
    }

    fun createTownDotRedBitmap(): android.graphics.Bitmap {
        val size = 16
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.FILL
        }
        val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#C62828")
            style = android.graphics.Paint.Style.FILL
        }
        // White halo ring + 12px diameter crimson center dot (r = 6px -> 12px diameter)
        canvas.drawCircle(cx, cy, 7.2f, ringPaint)
        canvas.drawCircle(cx, cy, 6.0f, dotPaint)
        return bmp
    }

    fun createWellDropBlueBitmap(): android.graphics.Bitmap {
        val size = 16
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val drop = android.graphics.Path().apply {
            moveTo(8f, 1.8f)
            cubicTo(12.2f, 6.8f, 13.4f, 9.6f, 12.6f, 12.2f)
            cubicTo(11.6f, 14.5f, 4.4f, 14.5f, 3.4f, 12.2f)
            cubicTo(2.6f, 9.6f, 3.8f, 6.8f, 8f, 1.8f)
            close()
        }
        val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2.2f
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1565C0")
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawPath(drop, strokePaint)
        canvas.drawPath(drop, fillPaint)
        return bmp
    }

    fun allBitmaps(): Map<String, android.graphics.Bitmap> = mapOf(
        PATTERN_RESERVE_HATCH to createReserveHatchBitmap(),
        PATTERN_SAND_STIPPLE to createSandStippleBitmap(),
        ICON_PEAK_TRI to createPeakTriBitmap(),
        ICON_TOWN_DOT_RED to createTownDotRedBitmap(),
        ICON_WELL_DROP_BLUE to createWellDropBlueBitmap()
    )

    fun attachToBuilder(builder: Style.Builder) {
        runCatching {
            allBitmaps().forEach { (id, bmp) ->
                builder.withImage(id, bmp)
            }
        }
    }

    fun attachToStyle(style: Style) {
        runCatching {
            allBitmaps().forEach { (id, bmp) ->
                if (style.getImage(id) == null) {
                    style.addImage(id, bmp)
                }
            }
        }
    }
}

