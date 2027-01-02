package com.example.sayarati.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.sayarati.data.AdvisorActionType
import com.example.sayarati.data.AdvisorChatMessage
import com.example.sayarati.data.AdvisorDrivingReply
import com.example.sayarati.data.AiCarIssueAdvice
import com.example.sayarati.data.AiConvoyAdvice
import com.example.sayarati.data.AiKashtaBriefing
import com.example.sayarati.data.AiPlaceComparison
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CloudClient
import com.example.sayarati.data.ConvoyMemberDoc
import com.example.sayarati.data.DesertGuideEngine
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.GeoAndRouting
import com.example.sayarati.data.GpxTrailCodec
import com.example.sayarati.data.Keys
import com.example.sayarati.data.LiveServicesRepo
import com.example.sayarati.data.LocationLinkParser
import com.example.sayarati.data.MajorPoisRepo
import com.example.sayarati.data.MapConfigState
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.data.OsmNamesRepo
import com.example.sayarati.data.PlaceReviewDoc
import com.example.sayarati.data.SayaratiAiAdvisor
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.data.SmartIdentify
import com.example.sayarati.data.SpeedLookup
import com.example.sayarati.data.TowersRepo
import com.example.sayarati.data.TraccarTrackerClient
import com.example.sayarati.data.TrafficRoutingEngine
import com.example.sayarati.model.ActiveHazardWarning
import com.example.sayarati.model.AppMode
import com.example.sayarati.model.CommuteEstimate
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.model.FasterRouteSuggestion
import com.example.sayarati.model.ConvoyCampSpot
import com.example.sayarati.model.ConvoyEmergencyType
import com.example.sayarati.model.ConvoyProtocolCodec
import com.example.sayarati.model.FollowMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.IdentifyHit
import com.example.sayarati.model.NavRoute
import com.example.sayarati.model.NavStep
import com.example.sayarati.model.NearbyCat
import com.example.sayarati.model.Pin
import com.example.sayarati.model.Place
import com.example.sayarati.model.Pt
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.RoadHazardType
import com.example.sayarati.model.RoutePreference
import com.example.sayarati.model.Tower
import com.example.sayarati.model.TripBuilder
import com.example.sayarati.model.TripRecord
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import com.example.sayarati.service.BeaconCodec
import com.example.sayarati.service.BleBeaconHelper
import com.example.sayarati.service.CarSecurityNotifier
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.service.DiscoveredBleTag
import com.example.sayarati.service.GnssMonitor
import com.example.sayarati.service.GnssState
import com.example.sayarati.service.GpsStabilizer
import com.example.sayarati.service.MeshBeaconHit
import com.example.sayarati.service.PhoneGuardService
import com.example.sayarati.service.VoiceEngine
import com.google.firebase.auth.FirebaseAuth
import com.example.sayarati.ui.map.ConvoyMapPin
import com.example.sayarati.ui.map.MapFocusMode
import com.example.sayarati.ui.map.SayMapController
import java.security.SecureRandom
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NavUiState(
    val route: NavRoute? = null,
    val dest: Place? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val arrived: Boolean = false,
    val weak: Boolean = false,
    val offRoute: Boolean = false,
    val next: NavStep? = null,
    val nextAfter: NavStep? = null,
    val toNext: Double = 0.0,
    val remaining: Double = 0.0,
    val etaClock: String = "",
    val previewMode: Boolean = false,
    val alternatives: List<NavRoute> = emptyList(),
    val selectedIndex: Int = 0,
    val preference: RoutePreference = RoutePreference.FASTEST,
    val stops: List<Place> = emptyList(),
    val fasterRoute: FasterRouteSuggestion? = null
) {
    val active: Boolean get() = route != null && !previewMode
}

data class IdentifyUiState(
    val visible: Boolean = false,
    val lat: Double? = null,
    val lng: Double? = null,
    val hits: List<IdentifyHit> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val offlineOnly: Boolean = false,
    val distanceText: String? = null
)

data class SpeedUiState(
    val speed: Int = 0,
    val altitudeMeters: Int? = null,
    val limit: Int? = null,
    val fallback: Int = 140,
    val over: Boolean = false,
    val camDist: Double? = null,
    val avgZoneSpeed: Int? = null,
    val inAvgSpeedZone: Boolean = false
)

/**
 * Formats car location age in crisp Arabic ("الآن", "منذ 2 د", "منذ 1 س")
 * and returns `isStaleOver2Min = true` whenever the fix is older than 2 minutes.
 */
fun formatCarFreshnessArabic(updatedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Pair<String, Boolean> {
    if (updatedAtMs <= 0L) return "غير متزامن" to true
    val diffSec = ((nowMs - updatedAtMs) / 1000L).coerceAtLeast(0L)
    val stale = diffSec > 120L
    val text = when {
        diffSec < 60L -> "الآن"
        diffSec < 3600L -> "منذ ${diffSec / 60L} د"
        else -> "منذ ${diffSec / 3600L} س"
    }
    return text to stale
}

data class PhoneUiState(
    val paired: Boolean = false,
    val carId: String = "",
    val pairedUid: String = "",
    val carName: String = "سيارتي",
    val car: Pt? = null,
    val up: Long = 0L,
    val source: String = "net", // "net", "bt", "both", "mesh", "obd"
    val lastNetAt: Long = 0L,
    val lastBtAt: Long = 0L,
    val lastMeshAt: Long = 0L,
    val btRssi: Int? = null,
    val ignition: String = "unknown", // "on", "off", "unknown"
    val engineStartedAt: Long = 0L,
    val parkedAt: Long = 0L,
    val guard: Pt? = null,
    val alarm: Boolean = false,
    val alarmReason: String = "", // "ignition" | "movement"
    val btScanning: Boolean = false,
    val btAutoListening: Boolean = false,
    val stolenMode: Boolean = false,
    val stolenActivatedAt: Long = 0L,
    val obdBatteryPct: Int? = null,
    val obdBatteryVolts: Double? = null,
    val obdPowerVolts: Double? = null,
    val obdLastAt: Long = 0L,
    val obdDeviceName: String = "",
    val obdOnlineStatus: String = ""
) {
    val sourceBadgeArabic: String
        get() = when (source) {
            "obd" -> "قطعة OBD-II"
            "mesh" -> "شبكة سيارتي"
            "both" -> "شاشة السيارة + بلوتوث"
            "bt" -> "بلوتوث مباشر"
            else -> "شاشة السيارة"
        }

    val channelBadge: String
        get() = when (source) {
            "obd" -> {
                val batt = obdBatteryPct?.let { " • $it%" }
                    ?: obdPowerVolts?.takeIf { it > 0.5 }?.let { String.format(Locale.US, " • %.1fV", it) }
                    ?: ""
                "🔌 قطعة OBD-II$batt"
            }
            "both" -> "🚗 شاشة السيارة + 📶 بلوتوث"
            "bt" -> if (btRssi != null) "📶 بلوتوث (${btRssi}dB)" else "📶 بلوتوث مباشر"
            "mesh" -> "🌐 شبكة سيارتي"
            else -> "🚗 شاشة السيارة"
        }
}

data class BleTagRadarState(
    val active: Boolean = false,
    val rssi: Int? = null,
    val smoothedRssi: Double? = null,
    val distanceMeters: Double? = null,
    val proximityLabel: String = "",
    val lastSeenAt: Long = 0L,
    val sourceLabel: String = "",
    val isExternalTag: Boolean = false
)

data class ConvoyUiState(
    val active: Boolean = false,
    val code: String = "",
    val roomName: String = "",
    val creatorUid: String = "",
    val myStatus: String = "ok",
    val myNote: String = "",
    val members: List<ConvoyMemberDoc> = emptyList(),
    val campSpot: ConvoyCampSpot? = AppPrefs.savedCampSpot.value,
    val separatedMembers: List<String> = emptyList(),
    val latestSosMember: ConvoyMemberDoc? = null,
    val isOfflineCached: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null
)

enum class SearchSortMode { NEAREST, POPULAR }

enum class SearchQuickFilter(val label: String) {
    ALL("الكل"),
    OPEN_NOW("مفتوح الآن"),
    DRIVE_THRU("درايف ثرو"),
    OUTDOOR("جلسات خارجية"),
    HIGH_DEMAND("إقبال عالي"),
    FAMILY("عوائل")
}

data class SearchMapUiState(
    val active: Boolean = false,
    val loading: Boolean = false,
    val query: String = "",
    val category: NearbyCat? = null,
    val rawResults: List<Place> = emptyList(),
    val results: List<Place> = emptyList(),
    val selectedIndex: Int = 0,
    val sortMode: SearchSortMode = SearchSortMode.NEAREST,
    val filter: SearchQuickFilter = SearchQuickFilter.ALL,
    val alongRoute: Boolean = false,
    val error: String? = null,
    val enrichingSelected: Boolean = false
)

data class AdvisorUiState(
    val loading: Boolean = false,
    val kashtaLoading: Boolean = false,
    val compareLoading: Boolean = false,
    val issueLoading: Boolean = false,
    val convoyLoading: Boolean = false,
    val tripSummaryLoading: Boolean = false,
    val error: String? = null,
    val floatingCard: AdvisorDrivingReply? = null,
    val chatMessages: List<AdvisorChatMessage> = emptyList(),
    val kashtaBriefing: AiKashtaBriefing? = null,
    val placeComparison: AiPlaceComparison? = null,
    val carIssueAdvice: AiCarIssueAdvice? = null,
    val convoyAdvice: AiConvoyAdvice? = null,
    val tripSummaryTripId: String? = null,
    val tripSummaryText: String = ""
)

data class DesertSosSnapshot(
    val lat: Double,
    val lng: Double,
    val ddCoords: String,
    val dmsCoords: String,
    val accuracyLabel: String,
    val nearestTowerLine: String?,
    val tripStartLine: String?,
    val nearestPinLine: String?
)

class SayaratiViewModel(
    application: Application,
    private val fsRepo: SayaratiFirestoreRepository,
    private val currentUid: String
) : AndroidViewModel(application) {
    val mapController = SayMapController()
    val gnssMonitor = GnssMonitor(application)
    private val ble = BleBeaconHelper(application)

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private val _styleJson = MutableStateFlow<String?>(null)
    val styleJson: StateFlow<String?> = _styleJson.asStateFlow()

    private val _followMode = MutableStateFlow(FollowMode.values()[AppPrefs.followModeIndex])
    val followMode: StateFlow<FollowMode> = _followMode.asStateFlow()
    private var lastActiveFollow: FollowMode = FollowMode.values()[AppPrefs.followModeIndex]

    private val _nav = MutableStateFlow(NavUiState())
    val nav: StateFlow<NavUiState> = _nav.asStateFlow()

    private val _identify = MutableStateFlow(IdentifyUiState())
    val identify: StateFlow<IdentifyUiState> = _identify.asStateFlow()

    private val _speed = MutableStateFlow(SpeedUiState(fallback = AppPrefs.speedFallback))
    val speed: StateFlow<SpeedUiState> = _speed.asStateFlow()

    private val _backMode = MutableStateFlow(false)
    val backMode: StateFlow<Boolean> = _backMode.asStateFlow()

    private val _trail = MutableStateFlow<List<Pt>>(emptyList())
    val trail: StateFlow<List<Pt>> = _trail.asStateFlow()

    private val _tripStart = MutableStateFlow<Pt?>(null)
    val tripStart: StateFlow<Pt?> = _tripStart.asStateFlow()

    private val _phone = MutableStateFlow(PhoneUiState())
    val phone: StateFlow<PhoneUiState> = _phone.asStateFlow()

    private val _discoveredBleTags = MutableStateFlow<List<DiscoveredBleTag>>(emptyList())
    val discoveredBleTags: StateFlow<List<DiscoveredBleTag>> = _discoveredBleTags.asStateFlow()

    private val _isDiscoveringBleTags = MutableStateFlow(false)
    val isDiscoveringBleTags: StateFlow<Boolean> = _isDiscoveringBleTags.asStateFlow()

    private val _tagRadar = MutableStateFlow(BleTagRadarState())
    val tagRadar: StateFlow<BleTagRadarState> = _tagRadar.asStateFlow()

    private var bleTagDiscoveryJob: Job? = null
    private val discoveredTagMap = ConcurrentHashMap<String, DiscoveredBleTag>()

    fun isLongRangeBleSupported(): Boolean = ble.isLongRangeSupported()

    private val _trips = MutableStateFlow<List<TripRecord>>(emptyList())
    val trips: StateFlow<List<TripRecord>> = _trips.asStateFlow()

    private val _previewTrip = MutableStateFlow<TripRecord?>(null)
    val previewTrip: StateFlow<TripRecord?> = _previewTrip.asStateFlow()

    private val _selectedPin = MutableStateFlow<Pin?>(null)
    val selectedPin: StateFlow<Pin?> = _selectedPin.asStateFlow()

    fun selectPin(pin: Pin) {
        _selectedPin.value = pin
    }

    fun clearSelectedPin() {
        _selectedPin.value = null
    }

    // Unified manual trail recording across BOTH Car & Phone modes — always OFF on startup
    val trailRecording: StateFlow<Boolean> = CarTrackingService.trailRecording
    val phoneRecording: StateFlow<Boolean> get() = trailRecording

    private val _userPos = MutableStateFlow<Pt?>(null)

    private val _advisor = MutableStateFlow(AdvisorUiState())
    val advisor: StateFlow<AdvisorUiState> = _advisor.asStateFlow()

    private val _longDriveMinutes = MutableStateFlow<Int?>(null)
    val longDriveMinutes: StateFlow<Int?> = _longDriveMinutes.asStateFlow()

    private var continuousDriveStartMs: Long = 0L
    private var lastDriveMovingMs: Long = 0L
    private var longDriveAlertCooldownUntilMs: Long = 0L
    private var advisorJob: Job? = null
    val userPos: StateFlow<Pt?> = _userPos.asStateFlow()

    private val _convoy = MutableStateFlow(ConvoyUiState())
    val convoy: StateFlow<ConvoyUiState> = _convoy.asStateFlow()

    private val _searchMap = MutableStateFlow(SearchMapUiState())
    val searchMap: StateFlow<SearchMapUiState> = _searchMap.asStateFlow()

    private val _recommendedPlaces = MutableStateFlow<Set<String>>(emptySet())
    val recommendedPlaces: StateFlow<Set<String>> = _recommendedPlaces.asStateFlow()

    private val _selectedPlaceReviews = MutableStateFlow<List<PlaceReviewDoc>>(emptyList())
    val selectedPlaceReviews: StateFlow<List<PlaceReviewDoc>> = _selectedPlaceReviews.asStateFlow()

    private val _reviewsLoading = MutableStateFlow(false)
    val reviewsLoading: StateFlow<Boolean> = _reviewsLoading.asStateFlow()

    private var mapSearchJob: Job? = null
    private var enrichPlaceJob: Job? = null
    private var placeReviewsJob: Job? = null
    private var offRoadSpeedTicks: Int = 0

    private val _incomingPlace = MutableStateFlow<Place?>(null)
    val incomingPlace: StateFlow<Place?> = _incomingPlace.asStateFlow()

    private val _isNightUi = MutableStateFlow(false)
    val isNightUi: StateFlow<Boolean> = _isNightUi.asStateFlow()

    private val _solarHint = MutableStateFlow("")
    val solarHint: StateFlow<String> = _solarHint.asStateFlow()

    private val _quickStops = MutableStateFlow<List<Place>>(emptyList())
    val quickStops: StateFlow<List<Place>> = _quickStops.asStateFlow()

    private val _quickStopsLoading = MutableStateFlow(false)
    val quickStopsLoading: StateFlow<Boolean> = _quickStopsLoading.asStateFlow()

    private val _towersSyncing = MutableStateFlow(false)
    val towersSyncing: StateFlow<Boolean> = _towersSyncing.asStateFlow()

    private val _towersMetaRev = MutableStateFlow(0)
    val towersMetaRev: StateFlow<Int> = _towersMetaRev.asStateFlow()

    private val _towerOperatorFilter = MutableStateFlow(AppPrefs.towerOperatorFilter.value) // 0=All, 1=STC, 3=Mobily, 4=Zain
    val towerOperatorFilter: StateFlow<Int> = _towerOperatorFilter.asStateFlow()

    private val _selectedTower = MutableStateFlow<Tower?>(null)
    val selectedTower: StateFlow<Tower?> = _selectedTower.asStateFlow()

    private val _nearestTower = MutableStateFlow<Tower?>(null)
    val nearestTower: StateFlow<Tower?> = _nearestTower.asStateFlow()

    @Volatile private var lastRenderedTowers: List<Tower> = emptyList()

    val liveCellStatus: StateFlow<com.example.sayarati.data.LiveCellStatus> =
        com.example.sayarati.data.LiveCellScanner.status

    // ---- Shared Community & Convoy Road Hazards ----
    private val _roadHazards = MutableStateFlow<List<RoadHazard>>(emptyList())
    val roadHazards: StateFlow<List<RoadHazard>> = _roadHazards.asStateFlow()

    private val _activeHazardWarning = MutableStateFlow<ActiveHazardWarning?>(null)
    val activeHazardWarning: StateFlow<ActiveHazardWarning?> = _activeHazardWarning.asStateFlow()

    private val _selectedHazard = MutableStateFlow<RoadHazard?>(null)
    val selectedHazard: StateFlow<RoadHazard?> = _selectedHazard.asStateFlow()

    private val _lastHazardType = MutableStateFlow(RoadHazardType.fromId(AppPrefs.lastHazardType))
    val lastHazardType: StateFlow<RoadHazardType> = _lastHazardType.asStateFlow()

    private val warnedHazardAt = ConcurrentHashMap<String, Long>()
    private val knownHazardIds = ConcurrentHashMap.newKeySet<String>()
    private val votedHazardIds = ConcurrentHashMap.newKeySet<String>()
    private var initialHazardsSynced = false
    private var convoyBannerDismissJob: Job? = null
    private var dismissedWarningHazardId: String? = null

    // ---- Smart Commute (Home / Work) & Live Traffic Faster-Route Monitor ----
    private val _commuteEstimates = MutableStateFlow<Map<String, CommuteEstimate>>(emptyMap())
    val commuteEstimates: StateFlow<Map<String, CommuteEstimate>> = _commuteEstimates.asStateFlow()

    private val _smartCommute = MutableStateFlow<CommuteEstimate?>(null)
    val smartCommute: StateFlow<CommuteEstimate?> = _smartCommute.asStateFlow()

    private var smartCommuteDismissedAt: Long = 0L
    private var lastCommuteRefreshAt: Long = 0L
    private var commuteRefreshJob: Job? = null
    private var lastFasterRouteCheckAt: Long = 0L
    private var fasterRouteJob: Job? = null

    fun currentUserId(): String = activeUid

    val gnssState: StateFlow<GnssState> = gnssMonitor.state
    val mapConfig: StateFlow<MapConfigState> = MapStyleEngine.config

    private var navIdx = 0
    private var offCount = 0
    private var lastRerouteAt = 0L
    private val spokenKeys = mutableSetOf<String>()
    private var resumeFollowJob: Job? = null
    private var identifyJob: Job? = null
    private var identifyHideJob: Job? = null
    private var idleJob: Job? = null
    private var phonePollJob: Job? = null
    private var phoneHybridJob: Job? = null
    private var carLoopJob: Job? = null
    private var deadReckonJob: Job? = null
    private var btScanTimeoutJob: Job? = null
    private var convoyRoomJob: Job? = null
    private var convoyMembersJob: Job? = null
    private var lastConvoyPushAt = 0L
    private var lastConvoyLat = 0.0
    private var lastConvoyLng = 0.0
    private val lastConvoyAlertMap = ConcurrentHashMap<String, String>()
    private var lastOffTrailAlertAt = 0L
    private var announcedBackArrival = false
    private var phoneCloud: CloudClient? = null
    private var phoneFirstCentered = false
    private var lastStyleKey = ""
    private var lastSpeedFetchAt = 0L
    private var lastSpeedLat = 0.0
    private var lastSpeedLng = 0.0
    private var lastSpeedHdg = -1.0
    private var speedCams: List<Pair<Double, Double>> = emptyList()
    private val warnedCams = mutableSetOf<String>()
    private var lastSpeedAlertAt = 0L
    private var lastMsg: String? = null
    private var lastFreshUserLoc: Location? = null
    private var initialCenteredOnUser = false
    private var freshLocJob: Job? = null
    private var cloudTrailPts: List<Pt> = emptyList()
    private var localAllTrailPts: List<Pt> = emptyList()
    private var lastBtRecordedPt: Pt? = null
    private var lastPhoneSelfPt: Pt? = null
    private val phoneSelfListeners = mutableListOf<LocationListener>()
    private val phoneGpsStabilizer = GpsStabilizer(coldStartMaxAccM = 180f, lockedMaxAccM = 75f)
    private var phoneGpsWatchdogJob: Job? = null
    @Volatile private var lastPhoneRawGpsAt: Long = 0L
    @Volatile private var lastFirestoreCarRecordedAt: Long = 0L
    private val _followCarActive = MutableStateFlow(false)
    val followCarActive: StateFlow<Boolean> = _followCarActive.asStateFlow()
    private var phoneCompassListener: SensorEventListener? = null
    private var phoneCompassHeadingDeg: Double = -1.0
    private var lastCompassPushMs: Long = 0L
    private var lastPhoneSpeedKmh: Int = 0
    private var syncedLocalPinsOnce = false
    private val pendingLocalPinIds = ConcurrentHashMap.newKeySet<String>()
    private val deletedLocalPinIds = ConcurrentHashMap.newKeySet<String>()
    private val firestoreObserverJobs = mutableListOf<Job>()
    private var observedUid: String = ""
    private val meshRelayedAt = ConcurrentHashMap<String, Long>()
    private val meshObserverJobs = mutableListOf<Job>()
    private var lastMeshNotifiedAt = 0L

    private val activeUid: String
        get() = FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() } ?: currentUid

    private val authStateListener = FirebaseAuth.AuthStateListener { fa ->
        val uid = fa.currentUser?.uid.orEmpty()
        if (uid.isNotBlank() && uid != observedUid) {
            observedUid = uid
            syncedLocalPinsOnce = false
            startFirestoreObservers()
            AppPrefs.activeConvoyCode?.takeIf { it.length == 6 }?.let { savedCode ->
                attachConvoyListeners(savedCode, "")
            }
            if (AppPrefs.mode.value == AppMode.PHONE && AppPrefs.guardEnabled.value) {
                PhoneGuardService.start(getApplication())
            }
        } else if (uid.isBlank() && observedUid.isNotBlank()) {
            observedUid = ""
            firestoreObserverJobs.forEach { it.cancel() }
            firestoreObserverJobs.clear()
        }
    }

    init {
        // Restore persisted Car Guard state immediately
        AppPrefs.guardAnchor?.let { anchor ->
            _phone.value = _phone.value.copy(guard = anchor)
        }
        // Pre-warm base vector style on disk & memory so theme/map taps switch in 0ms
        MapStyleEngine.prewarmAsync()
        // Observe style changes + North-Up raster lock with collectLatest so rapid theme/map/mode taps apply immediately
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                MapStyleEngine.config,
                AppPrefs.lockNorthUpOnRaster
            ) { cfg, lockNorth -> cfg to lockNorth }.collectLatest { (cfg, lockNorth) ->
                val effectiveKey = "${cfg.styleKey}/${if (lockNorth) "nl" else "fr"}"
                if (effectiveKey != lastStyleKey) {
                    lastStyleKey = effectiveKey
                    val resolved = MapStyleEngine.resolveStyle(cfg)
                    _styleJson.value = resolved
                } else {
                    redrawOverlays()
                }
                mapController.syncRotationPolicyForActiveStyle()
                if (lockNorth && MapStyleEngine.isRasterBakedTextStyle(cfg)) {
                    mapController.resetNorth()
                }
            }
        }
        viewModelScope.launch {
            _followMode.collect { mode ->
                MapStyleEngine.setCourseUpActive(mode == FollowMode.HEADING)
            }
        }
        // Periodic automatic background refresh for multi-source cell towers (PMTiles + Live Modem + OSM + OpenCelliD)
        viewModelScope.launch {
            delay(5_000L)
            while (true) {
                runCatching {
                    val cam = mapController.camera.value
                    val origin = currentUserOrigin()
                    val lat = origin?.first ?: cam.lat
                    val lng = origin?.second ?: cam.lng
                    val updated = TowersRepo.periodicAutoRefresh(lat, lng, getApplication())
                    if (updated > 0) {
                        _towersMetaRev.value++
                        if (MapStyleEngine.config.value.has("towers")) {
                            refreshTowers()
                        }
                    }
                }
                delay(20L * 60L * 1000L)
            }
        }
        // Fast live cellular modem scan loop (reads real serving/neighboring tower signal & resolves via BeaconDB/Mylnikov)
        viewModelScope.launch {
            delay(3_000L)
            while (true) {
                runCatching {
                    val added = TowersRepo.scanLiveModemTowers(getApplication())
                    if (added > 0) {
                        _towersMetaRev.value++
                        if (MapStyleEngine.config.value.has("towers")) {
                            refreshTowers()
                        }
                    }
                }
                delay(45_000L)
            }
        }
        // Observe CarIcon config changes
        viewModelScope.launch {
            AppPrefs.carIcon.collect { cfg ->
                mapController.redrawCar(cfg)
            }
        }
        // Observe Map Visual customization (Route colors/width + Search & Saved pin sizes/colors)
        viewModelScope.launch {
            AppPrefs.mapVisual.collect { vis ->
                mapController.applyMapVisualConfig(vis)
            }
        }
        // Smart Map Focus Mode: auto-hide distracting layers (cell towers, micro-POIs) during Search & Navigation
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(_searchMap, _nav) { sm, nv ->
                when {
                    sm.active -> MapFocusMode.SEARCH
                    nv.active || nv.previewMode -> MapFocusMode.NAVIGATION
                    else -> MapFocusMode.NORMAL
                }
            }.collect { mode ->
                mapController.setFocusMode(mode)
            }
        }
        // Keep UI in sync if user disarms Guard directly from Android Notification action
        viewModelScope.launch {
            AppPrefs.guardEnabled.collect { enabled ->
                if (!enabled && (_phone.value.guard != null || _phone.value.alarm)) {
                    _phone.value = _phone.value.copy(guard = null, alarm = false, alarmReason = "")
                } else if (enabled && _phone.value.guard == null) {
                    AppPrefs.guardAnchor?.let { anchor ->
                        _phone.value = _phone.value.copy(guard = anchor)
                    }
                }
            }
        }
        // Observe tracking status in Car mode
        viewModelScope.launch {
            CarTrackingService.status.collect { st ->
                if (AppPrefs.mode.value == AppMode.CAR && st.pos != null) {
                    applyCarFix(st.pos.lat, st.pos.lng, st.pos)
                    updateSpeed(st.pos.lat, st.pos.lng, st.pos.spd, st.pos.hdg, st.altitudeMeters)
                }
            }
        }
        // Restore Phone pairing if saved
        AppPrefs.pairJson?.let { applyPairJson(it, silent = true) }
        // Listen for auth state changes so signing in AFTER ViewModel creation ALWAYS starts live Firestore sync!
        FirebaseAuth.getInstance().addAuthStateListener(authStateListener)
        val initialUid = activeUid
        if (initialUid.isNotBlank()) {
            observedUid = initialUid
            startFirestoreObservers()
            AppPrefs.activeConvoyCode?.takeIf { it.length == 6 }?.let { savedCode ->
                attachConvoyListeners(savedCode, "")
            }
        }
        // Seed offline cached road hazards immediately so 300-400m alerts work even without signal
        viewModelScope.launch(Dispatchers.IO) {
            val cached = AppPrefs.loadCachedHazards().filter { it.isActive() }
            if (cached.isNotEmpty() && _roadHazards.value.isEmpty()) {
                withContext(Dispatchers.Main) {
                    _roadHazards.value = cached
                    if (MapStyleEngine.config.value.has("hazards")) {
                        mapController.updateHazards(cached, _convoy.value.code)
                    }
                }
            }
        }
        // Auto Day/Night Mode by local astronomical sunrise & sunset
        viewModelScope.launch {
            AppPrefs.displayMode.collect {
                refreshDayNight()
            }
        }
        viewModelScope.launch {
            while (isActive) {
                refreshDayNight()
                delay(60_000L)
            }
        }
    }

    fun setDisplayMode(mode: DisplayMode) {
        AppPrefs.setDisplayMode(mode)
        refreshDayNight()
        val msg = when (mode) {
            DisplayMode.AUTO -> "الوضع التلقائي (شروق/غروب): ${_solarHint.value}"
            DisplayMode.DAY -> "تم تثبيت الوضع النهاري ☀️"
            DisplayMode.NIGHT -> "تم تثبيت الوضع الليلي 🌙"
        }
        emitToast(msg)
    }

    fun cycleDisplayMode() {
        val next = when (AppPrefs.displayMode.value) {
            DisplayMode.AUTO -> DisplayMode.DAY
            DisplayMode.DAY -> DisplayMode.NIGHT
            DisplayMode.NIGHT -> DisplayMode.AUTO
        }
        setDisplayMode(next)
    }

    fun refreshDayNight(lat: Double? = null, lng: Double? = null) {
        val origin = if (lat != null && lng != null) lat to lng else currentUserOrigin()
        val la = origin?.first ?: 24.7136
        val lo = origin?.second ?: 46.6753
        _solarHint.value = DesertGuideEngine.solarPhaseLabel(la, lo)
        val isNight = when (AppPrefs.displayMode.value) {
            DisplayMode.DAY -> false
            DisplayMode.NIGHT -> true
            DisplayMode.AUTO -> DesertGuideEngine.isCurrentlyNight(la, lo)
        }
        _isNightUi.value = isNight
        MapStyleEngine.applyNightMode(isNight)
    }

    private fun rebuildTrips() {
        val deletedIds = AppPrefs.getDeletedTripIds()
        val customNames = AppPrefs.getTripCustomNames()
        _trips.value = TripBuilder.buildTrips(localAllTrailPts, cloudTrailPts)
            .filter { it.id !in deletedIds }
            .map { tr ->
                val custom = customNames[tr.id].orEmpty()
                if (custom.isNotEmpty()) tr.copy(customName = custom) else tr
            }
    }

    private fun startFirestoreObservers() {
        firestoreObserverJobs.forEach { it.cancel() }
        firestoreObserverJobs.clear()

        // 1. Live bulletproof bidirectional Pins sync ("كشتاتي") across Car & Phone
        firestoreObserverJobs += viewModelScope.launch {
            fsRepo.observePins()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { docs ->
                    val cloudPins = docs
                        .filter { it.id !in deletedLocalPinIds }
                        .map { d ->
                            Pin(
                                id = d.id,
                                name = d.name,
                                icon = d.icon.ifBlank { "pin" },
                                lat = d.lat,
                                lng = d.lng,
                                t = d.recordedAt,
                                u = d.updatedAt?.toDate()?.time ?: d.recordedAt
                            )
                        }
                    val cloudIds = cloudPins.mapTo(HashSet()) { it.id }
                    pendingLocalPinIds.removeAll(cloudIds)
                    deletedLocalPinIds.retainAll(cloudIds)

                    // Preserve any offline/in-flight local pins and push them up to Firestore automatically
                    val localOnly = AppPrefs.pins.value.filter { p ->
                        p.id !in cloudIds && p.id !in deletedLocalPinIds && (!syncedLocalPinsOnce || p.id in pendingLocalPinIds)
                    }
                    syncedLocalPinsOnce = true
                    if (localOnly.isNotEmpty()) {
                        viewModelScope.launch(Dispatchers.IO) {
                            localOnly.forEach { p ->
                                val res = fsRepo.createPin(p.id, p.name, p.icon, p.lat, p.lng, p.t)
                                if (res.isSuccess) pendingLocalPinIds.remove(p.id)
                            }
                        }
                    }
                    val merged = (cloudPins + localOnly)
                        .distinctBy { it.id }
                        .sortedBy { it.t }
                    AppPrefs.replacePinsFromCloud(merged)
                    if (MapStyleEngine.config.value.has("pins")) {
                        mapController.updatePins(merged)
                    }
                }
        }
        // 2. Live Look Settings sync
        firestoreObserverJobs += viewModelScope.launch {
            fsRepo.observeLookSettings()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { doc ->
                    if (doc != null) {
                        AppPrefs.updateCarIcon(
                            modelId = doc.modelId,
                            colorHex = doc.colorHex,
                            size = doc.size.toFloat(),
                            rotate = doc.rotateCar,
                            cone = doc.showCone
                        )
                        AppPrefs.updateUi(
                            opacity = doc.opacity.toFloat(),
                            tone = doc.tone.toFloat()
                        )
                    }
                }
        }
        // 3. Live 1-second Car position & Ignition/Security state for Phone Mode
        firestoreObserverJobs += viewModelScope.launch {
            fsRepo.observeCarState()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { doc ->
                    if (doc != null && AppPrefs.mode.value == AppMode.PHONE) {
                        val p = Pt(doc.lat, doc.lng, doc.recordedAt, spd = doc.spd.toInt(), acc = doc.acc.toInt(), hdg = doc.hdg.toInt())
                        val up = doc.updatedAt?.toDate()?.time ?: doc.recordedAt
                        val now = System.currentTimeMillis()
                        val cur = _phone.value
                        val prevIgnition = cur.ignition

                        // Auto-arm Guard when car turns off / parks if user enabled autoGuardOnPark
                        if (AppPrefs.autoGuardOnPark.value && doc.ignition == "off" && prevIgnition != "off" && !AppPrefs.guardEnabled.value && doc.parkedAt > 0L) {
                            AppPrefs.armGuard(p.lat, p.lng, doc.parkedAt)
                            PhoneGuardService.start(getApplication())
                            emitToast("🛡️ تم إطفاء السيارة وحفظ موقفها وتفعيل الحارس تلقائياً")
                        }

                        // Avoid cross-device clock skew while accurately detecting >60s head-unit staleness for OBD-II fallback
                        val isNewFirestoreFix = doc.recordedAt != lastFirestoreCarRecordedAt && doc.recordedAt > 0L
                        val docFreshEnough = up > 0L && (now - up) <= 60_000L
                        val nextLastNetAt = when {
                            isNewFirestoreFix -> now
                            docFreshEnough -> maxOf(cur.lastNetAt, up)
                            else -> if (cur.lastNetAt > 0L) cur.lastNetAt else up
                        }
                        lastFirestoreCarRecordedAt = doc.recordedAt

                        _phone.value = cur.copy(
                            paired = true,
                            carId = cur.carId.ifBlank { doc.id.ifEmpty { "primary" } },
                            carName = doc.carName.ifBlank { cur.carName },
                            ignition = doc.ignition,
                            engineStartedAt = doc.engineStartedAt,
                            parkedAt = doc.parkedAt,
                            guard = AppPrefs.guardAnchor ?: cur.guard,
                            lastNetAt = nextLastNetAt,
                            stolenMode = doc.stolenMode,
                            stolenActivatedAt = doc.stolenActivatedAt
                        )
                        val btRecent = (now - cur.lastBtAt) < 12_000L
                        val nextSrc = if (btRecent) "both" else "net"
                        val hasValidCoords = doc.lat != 0.0 || doc.lng != 0.0
                        if (hasValidCoords && (cur.car == null || isNewFirestoreFix || (!btRecent && docFreshEnough))) {
                            updatePhoneCar(p, now, nextSrc, doc.ignition, doc.engineStartedAt, doc.motionAlertAt)
                        } else if (docFreshEnough) {
                            _phone.value = _phone.value.copy(source = nextSrc)
                        }
                    }
                }
        }
        // 4. Live Car & Trips trail sync across BOTH Car and Phone devices
        firestoreObserverJobs += viewModelScope.launch {
            fsRepo.observeTrail(limit = 1500L)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { docs ->
                    val pts = docs.map { Pt(it.lat, it.lng, it.recordedAt, spd = it.spd.toInt()) }
                    cloudTrailPts = pts
                    rebuildTrips()
                    if (_previewTrip.value == null && AppPrefs.mode.value == AppMode.PHONE && MapStyleEngine.config.value.has("trail")) {
                        if (trailRecording.value) {
                            mapController.updateTrail(_trail.value, color = "#F97316")
                        }
                    }
                }
        }
        // 5. Subscribe to anonymous Sayarati Community Mesh sightings for own car(s)
        startMeshSightingObservers()
        // 6. Live Shared Community & Convoy Road Hazards (/road_hazards/{hazardId})
        firestoreObserverJobs += viewModelScope.launch {
            fsRepo.observeRoadHazards()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { docs ->
                    val now = System.currentTimeMillis()
                    val activeList = docs.map { d ->
                        RoadHazard(
                            id = d.id,
                            userId = d.userId,
                            reporterName = d.reporterName.ifBlank { "سائق" },
                            type = RoadHazardType.fromId(d.type),
                            note = d.note,
                            lat = d.lat,
                            lng = d.lng,
                            hdg = d.hdg.toInt(),
                            convoyCode = d.convoyCode,
                            confirmCount = d.confirmCount.toInt().coerceAtLeast(1),
                            goneCount = d.goneCount.toInt().coerceAtLeast(0),
                            recordedAt = d.recordedAt
                        )
                    }.filter { it.isActive(now) }

                    // Detect freshly dropped convoy teammate hazards for instant live voice relay!
                    val curConvoy = _convoy.value
                    if (initialHazardsSynced && curConvoy.active && curConvoy.code.isNotEmpty()) {
                        val origin = currentUserOrigin()
                        for (h in activeList) {
                            if (h.convoyCode.equals(curConvoy.code, ignoreCase = true) &&
                                h.userId != activeUid &&
                                (now - h.recordedAt) in 0L..180_000L &&
                                knownHazardIds.add(h.id)
                            ) {
                                val distM = origin?.let { GeoMath.meters(it.first, it.second, h.lat, h.lng) }
                                val distSpoken = distM?.let { " على بعد ${VoiceEngine.formatArabicDistance(it)}" } ?: ""
                                val distShort = distM?.let { " • ${GeoMath.fmtDist(it)}" } ?: ""
                                emitToast("⚠️ تنبيه القافلة: ${h.reporterName} سجّل ${h.type.label}$distShort")
                                if (VoiceEngine.convoyAlert.value || VoiceEngine.hazardAlert.value) {
                                    VoiceEngine.say(
                                        "تنبيه من القافلة، ${h.reporterName} سجّل ${h.type.voicePhrase}$distSpoken",
                                        urgent = true
                                    )
                                }
                                _activeHazardWarning.value = ActiveHazardWarning(
                                    hazard = h,
                                    distanceM = distM?.roundToInt() ?: 0,
                                    fromConvoy = true
                                )
                                convoyBannerDismissJob?.cancel()
                                convoyBannerDismissJob = viewModelScope.launch {
                                    delay(10_000L)
                                    if (_activeHazardWarning.value?.hazard?.id == h.id && _activeHazardWarning.value?.fromConvoy == true) {
                                        _activeHazardWarning.value = null
                                    }
                                }
                            }
                        }
                    } else {
                        activeList.forEach { knownHazardIds.add(it.id) }
                        initialHazardsSynced = true
                    }

                    _roadHazards.value = activeList
                    // Keep selected hazard card in sync with live confirmation counts
                    _selectedHazard.value?.let { sel ->
                        _selectedHazard.value = activeList.firstOrNull { it.id == sel.id }
                    }
                    if (MapStyleEngine.config.value.has("hazards")) {
                        mapController.updateHazards(activeList, _convoy.value.code)
                    }
                    viewModelScope.launch(Dispatchers.IO) {
                        AppPrefs.saveCachedHazards(activeList)
                    }
                }
        }
    }

    fun myPrimaryMeshTag(): String {
        val primaryKey = activeUid.takeIf { it.isNotBlank() }
            ?: _phone.value.pairedUid.takeIf { it.isNotBlank() }
            ?: _phone.value.carId.takeIf { it.isNotBlank() }
            ?: AppPrefs.ensureCarId()
        return BeaconCodec.meshTagOf(primaryKey)
    }

    private fun myMeshTags(): Set<String> =
        acceptedBleKeys().map { BeaconCodec.meshTagOf(it) }.filter { it.length == 20 }.toSet()

    private fun startMeshSightingObservers() {
        meshObserverJobs.forEach { it.cancel() }
        meshObserverJobs.clear()
        if (activeUid.isBlank()) return
        val tags = myMeshTags().take(3)
        for (tag in tags) {
            val job = viewModelScope.launch {
                fsRepo.observeMeshSighting(tag)
                    .catch { error ->
                        val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                        if (fsErr == null && error is CancellationException) throw error
                    }
                    .collect { doc ->
                        if (doc == null || AppPrefs.mode.value != AppMode.PHONE) return@collect
                        if (doc.lat == 0.0 && doc.lng == 0.0) return@collect
                        val now = System.currentTimeMillis()
                        val cur = _phone.value
                        val directRecent = (now - cur.lastNetAt) < 45_000L || (now - cur.lastBtAt) < 25_000L
                        val isNewerThanCar = cur.car == null || doc.reportedAt > cur.car.t
                        if (!directRecent || isNewerThanCar) {
                            val p = Pt(doc.lat, doc.lng, doc.reportedAt, spd = doc.spd.toInt())
                            val up = doc.updatedAt?.toDate()?.time ?: doc.reportedAt
                            _phone.value = cur.copy(
                                paired = true,
                                lastMeshAt = now,
                                btRssi = doc.rssi.toInt()
                            )
                            updatePhoneCar(p, up, "mesh")
                            if (doc.reportedAt > lastMeshNotifiedAt) {
                                lastMeshNotifiedAt = doc.reportedAt
                                emitToast("🌐 تم رصد سيارتك عبر شبكة مستخدمي سيارتي!")
                            }
                        }
                    }
            }
            meshObserverJobs.add(job)
        }
    }

    fun emitToast(msg: String) {
        _toast.tryEmit(msg)
    }

    fun activeCloud(): CloudClient? {
        return when (AppPrefs.mode.value) {
            AppMode.CAR -> {
                val id = AppPrefs.carId
                val db = Keys.firebaseUrl
                if (id.isNotEmpty() && Keys.isSet(db)) CloudClient(db, id) else null
            }
            AppMode.PHONE -> phoneCloud
            AppMode.PICKER -> null
        }
    }

    fun onMapScreenEntered(isPhone: Boolean) {
        loadLocalTrail()
        if (!isPhone) {
            stopPhoneHybridTracking()
            startCarMode()
        } else {
            startPhoneHybridTracking()
        }
        if (!initialCenteredOnUser) {
            requestFreshUserLocation(animate = true, showToast = false)
        }
        refreshCommuteEstimates(force = false)
    }

    fun startCarMode() {
        CarTrackingService.start(getApplication())
        carLoopJob?.cancel()
        carLoopJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                loadLocalTrail()
                if (tick % 3 == 0) syncNow()
                tick++
                delay(10_000L)
            }
        }
        // Dead reckoning watchdog (1s)
        deadReckonJob?.cancel()
        deadReckonJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (AppPrefs.mode.value == AppMode.CAR) deadReckon()
            }
        }
    }

    private fun deadReckon() {
        val p = CarTrackingService.status.value.pos ?: return
        val age = (System.currentTimeMillis() - p.t) / 1000.0
        if (age < 3.5) {
            if (_nav.value.weak) _nav.value = _nav.value.copy(weak = false)
            return
        }
        if (age > 25.0 || p.spd < 12) {
            if (_nav.value.weak && age > 25.0) _nav.value = _nav.value.copy(weak = false)
            return
        }
        val h = if (p.hdg >= 0) p.hdg.toDouble() else mapController.heading
        val (la, lo) = GeoMath.movePoint(p.lat, p.lng, h, (p.spd / 3.6) * age)
        if (!_nav.value.weak) _nav.value = _nav.value.copy(weak = true)
        applyCarFix(la, lo, p)
    }

    private fun applyCarFix(lat: Double, lng: Double, src: Pt) {
        val moving = src.spd >= 3
        val navState = _nav.value
        var displayLat = lat
        var displayLng = lng
        var displayHdg = src.hdg
        if (navState.active && navState.route != null && navState.route.pts.size >= 2) {
            val snapped = GpsStabilizer.snapToActiveRouteDetailed(
                lat = lat,
                lng = lng,
                headingDeg = src.hdg,
                routePts = navState.route.pts,
                accuracyM = src.acc,
                hintIdx = navIdx
            )
            displayLat = snapped.lat
            displayLng = snapped.lng
            if (snapped.snapped && snapped.segBearingDeg >= 0) displayHdg = snapped.segBearingDeg
        } else if (src.spd >= 18) {
            // Free-driving gentle highway centerline lock (prevents parallel service road drift)
            val roadSnap = SpeedLookup.matchCached(lat, lng, headingDeg = src.hdg.takeIf { it >= 0 }?.toDouble(), speedKmh = src.spd)
            if (roadSnap != null && roadSnap.snappedLat != null && roadSnap.snappedLng != null && roadSnap.snappedDistM <= 18.0) {
                val blend = if (roadSnap.snappedDistM <= 11.0) 0.72 else 0.50
                displayLat = lat + (roadSnap.snappedLat - lat) * blend
                displayLng = lng + (roadSnap.snappedLng - lng) * blend
            }
        }
        mapController.updateCar(displayLat, displayLng, "#2563EB", hdg = displayHdg, moving = moving)
        if (!initialCenteredOnUser) {
            initialCenteredOnUser = true
            mapController.goTo(displayLat, displayLng, 15.0)
            refreshCommuteEstimates(force = false)
        }
        if (navState.active) updateNavProgress(displayLat, displayLng, src.acc)
        checkOffTrailReturnAlert(displayLat, displayLng)
        checkRoadHazardProximity(displayLat, displayLng, src.spd, if (displayHdg >= 0) displayHdg else mapController.heading.roundToInt())
        trackContinuousDriving(src.spd)
        maybePublishConvoyFix(displayLat, displayLng, src.spd, displayHdg)
        mapController.followUpdate(
            mode = _followMode.value,
            lat = displayLat,
            lng = displayLng,
            heading = if (displayHdg >= 0) displayHdg.toDouble() else mapController.heading,
            speed = src.spd,
            toNext = if (navState.active) navState.toNext else null,
            navActive = navState.active
        )
    }

    fun loadLocalTrail() {
        viewModelScope.launch(Dispatchers.IO) {
            val startT = AppPrefs.tripStartMs
            val rawAll = FileStore.readAll(CarTrackingService.TRAIL_FILE).map { Pt.fromJson(it) }
            val currentTrip = rawAll.filter { it.t >= startT }
            withContext(Dispatchers.Main) {
                localAllTrailPts = rawAll
                rebuildTrips()
                _trail.value = currentTrip
                _tripStart.value = currentTrip.firstOrNull()
                if (_previewTrip.value == null) {
                    val showLiveTrail = (trailRecording.value || _backMode.value) &&
                        MapStyleEngine.config.value.has("trail")
                    if (showLiveTrail) {
                        mapController.updateTrail(currentTrip)
                    } else {
                        mapController.updateTrail(emptyList())
                    }
                    if (_backMode.value) mapController.updateStart(_tripStart.value)
                }
            }
        }
    }

    fun startNewTrip() {
        clearTripPreview()
        AppPrefs.tripStartMs = System.currentTimeMillis()
        lastPhoneSelfPt = null
        lastBtRecordedPt = null
        CarTrackingService.setTrailRecording(true)
        if (!MapStyleEngine.config.value.has("trail")) {
            MapStyleEngine.setOverlay("trail", true)
        }
        loadLocalTrail()
        emitToast("🔴 بدأت طلعة جديدة — جاري تسجيل المسار ✅")
    }

    fun toggleTrailRecording() {
        val next = !trailRecording.value
        CarTrackingService.setTrailRecording(next)
        if (next) {
            clearTripPreview()
            AppPrefs.tripStartMs = System.currentTimeMillis()
            lastPhoneSelfPt = null
            lastBtRecordedPt = null
            if (!MapStyleEngine.config.value.has("trail")) {
                MapStyleEngine.setOverlay("trail", true)
            }
            loadLocalTrail()
            emitToast("🔴 بدأ تسجيل المسار")
        } else {
            loadLocalTrail()
            redrawOverlays()
            emitToast("⏹️ تم إيقاف تسجيل المسار وحفظه في سجل الرحلات ✅")
        }
    }

    fun togglePhoneRecording() = toggleTrailRecording()

    fun previewTrip(trip: TripRecord) {
        _previewTrip.value = trip
        pauseFollow()
        mapController.updateTrail(trip.pts, color = "#10B981")
        mapController.updateStart(trip.pts.firstOrNull())
        trip.pts.lastOrNull()?.let { mapController.updatePicked(it.lat, it.lng) }
        mapController.fitRoute(trip.pts.map { it.lat to it.lng })
    }

    fun clearTripPreview() {
        if (_previewTrip.value != null) {
            _previewTrip.value = null
            mapController.updateStart(if (_backMode.value) _tripStart.value else null)
            mapController.updatePicked(null, null)
            redrawOverlays()
        }
    }

    fun renameTrip(tripId: String, newName: String) {
        val clean = newName.trim().take(60)
        AppPrefs.setTripCustomName(tripId, clean)
        rebuildTrips()
        _previewTrip.value?.let { cur ->
            if (cur.id == tripId) _previewTrip.value = cur.copy(customName = clean)
        }
        emitToast(if (clean.isNotEmpty()) "تمت إعادة تسمية المسار إلى «$clean» ✅" else "تمت استعادة الاسم الافتراضي للمسار ✅")
    }

    fun deleteTrip(trip: TripRecord) {
        AppPrefs.markTripDeleted(trip.id)
        if (_previewTrip.value?.id == trip.id) {
            clearTripPreview()
        }
        viewModelScope.launch(Dispatchers.IO) {
            val remainingLocal = localAllTrailPts.filterNot { it.t in trip.startMs..trip.endMs }
            FileStore.writeAll(CarTrackingService.TRAIL_FILE, remainingLocal.map { it.toJson() })
            withContext(Dispatchers.Main) {
                localAllTrailPts = remainingLocal
                cloudTrailPts = cloudTrailPts.filterNot { it.t in trip.startMs..trip.endMs }
                rebuildTrips()
                emitToast("تم حذف المسار نهائياً ✅")
            }
        }
    }

    fun exportTripGpx(context: Context, trip: TripRecord) {
        val title = trip.customName.ifBlank { "مسار سيارتي ${trip.id}" }
        val res = GpxTrailCodec.writeAndShareGpx(
            context = context,
            trailName = title,
            points = trip.pts,
            campSpot = AppPrefs.savedCampSpot.value
        )
        res.onSuccess {
            emitToast("تم تصدير المسار بصيغة GPX ✅")
        }.onFailure { err ->
            emitToast(err.message ?: "تعذّر تصدير المسار GPX")
        }
    }

    fun toggleBackMode() {
        val next = !_backMode.value
        _backMode.value = next
        announcedBackArrival = false
        lastOffTrailAlertAt = 0L
        mapController.updateStart(if (next) _tripStart.value else null)
        if (next && _tripStart.value == null) {
            emitToast("ما فيه مسار مسجل للحين — ابدأ طلعة جديدة أو امشِ شوي وبيتسجل تلقائياً")
        } else if (next) {
            VoiceEngine.say("تم تفعيل وضع العودة للبداية، سأنبهك إذا ابتعدت عن أثرك")
        }
    }

    private fun checkOffTrailReturnAlert(lat: Double, lng: Double) {
        if (!_backMode.value) return
        val pts = _trail.value
        val start = _tripStart.value ?: return
        val toStart = GeoMath.meters(lat, lng, start.lat, start.lng)
        if (toStart <= 40.0 && !announcedBackArrival) {
            announcedBackArrival = true
            emitToast("🏁 وصلت إلى نقطة البداية بحمد الله ✅")
            if (VoiceEngine.offTrailAlert.value) {
                VoiceEngine.say("وصلت إلى نقطة البداية بحمد الله", urgent = true)
            }
            return
        }
        if (pts.size < 2 || !VoiceEngine.offTrailAlert.value) return
        val now = System.currentTimeMillis()
        if (now - lastOffTrailAlertAt < 25_000L) return

        var minDist = Double.POSITIVE_INFINITY
        var nearestPt = start
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val d = GeoMath.segDist(lat, lng, a.lat to a.lng, b.lat to b.lng)
            if (d < minDist) {
                minDist = d
                nearestPt = a
            }
        }
        if (minDist > 120.0) {
            lastOffTrailAlertAt = now
            val bearingToTrail = GeoMath.bearing(lat, lng, nearestPt.lat, nearestPt.lng)
            val dir = GeoMath.dirName(bearingToTrail)
            val distArabic = VoiceEngine.formatArabicDistance(minDist)
            emitToast("⚠️ ابتعدت عن مسار العودة (${GeoMath.fmtDist(minDist)}) — اتجه $dir")
            VoiceEngine.say("انتبه، ابتعدت عن مسار العودة مسافة $distArabic، اتجه نحو $dir", urgent = true)
        }
    }

    // ---- Convoy / Kashta Groups (ميزة القافلة ومجموعات الكشتة) ----
    private fun generateConvoyCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        return buildString(6) { repeat(6) { append(chars[rnd.nextInt(chars.length)]) } }
    }

    fun createConvoy(roomName: String, displayName: String) {
        if (activeUid.isBlank()) {
            emitToast("سجّل الدخول بحساب Google لاستخدام ميزة القافلة")
            return
        }
        val cleanDisplay = displayName.trim().ifEmpty { AppPrefs.carName }.take(40)
        AppPrefs.convoyDisplayName = cleanDisplay
        val cleanRoom = roomName.trim().ifEmpty { "قافلة كشتة" }.take(60)
        viewModelScope.launch {
            _convoy.value = _convoy.value.copy(busy = true, error = null)
            val code = generateConvoyCode()
            val res = fsRepo.createConvoy(code, cleanRoom)
            res.onSuccess { room ->
                AppPrefs.activeConvoyCode = room.code
                attachConvoyListeners(room.code, room.name)
                pushConvoyMemberNow(forceStatus = "ok", forceNote = "")
                emitToast("تم إنشاء القافلة ✅ الرمز: ${room.code}")
            }.onFailure { err ->
                _convoy.value = _convoy.value.copy(busy = false, error = err.message ?: "تعذّر إنشاء القافلة")
            }
        }
    }

    fun joinConvoy(rawCode: String, displayName: String) {
        if (activeUid.isBlank()) {
            emitToast("سجّل الدخول بحساب Google للانضمام إلى القافلة")
            return
        }
        val cleanDisplay = displayName.trim().ifEmpty { AppPrefs.carName }.take(40)
        AppPrefs.convoyDisplayName = cleanDisplay
        val norm = fsRepo.normalizeConvoyCode(rawCode)
        if (norm.length != 6) {
            _convoy.value = _convoy.value.copy(error = "أدخل رمز القافلة المكون من 6 أحرف وأرقام")
            return
        }
        viewModelScope.launch {
            _convoy.value = _convoy.value.copy(busy = true, error = null)
            val res = fsRepo.joinConvoy(norm)
            res.onSuccess { room ->
                AppPrefs.activeConvoyCode = room.code
                attachConvoyListeners(room.code, room.name)
                pushConvoyMemberNow(forceStatus = "ok", forceNote = "")
                emitToast("تم الانضمام لقافلة «${room.name}» ✅")
            }.onFailure { err ->
                _convoy.value = _convoy.value.copy(busy = false, error = err.message ?: "تعذّر الانضمام للقافلة")
            }
        }
    }

    fun leaveConvoy() {
        val code = _convoy.value.code
        convoyRoomJob?.cancel(); convoyRoomJob = null
        convoyMembersJob?.cancel(); convoyMembersJob = null
        lastConvoyAlertMap.clear()
        AppPrefs.activeConvoyCode = null
        _convoy.value = ConvoyUiState()
        mapController.updateConvoyMembers(emptyList())
        if (code.length == 6 && activeUid.isNotBlank()) {
            viewModelScope.launch { fsRepo.leaveConvoy(code) }
        }
        emitToast("تمت مغادرة القافلة")
    }

    fun sendConvoyStatus(status: String, note: String) {
        if (!_convoy.value.active) return
        val cleanNote = note.trim().take(80)
        _convoy.value = _convoy.value.copy(myStatus = status, myNote = cleanNote)
        pushConvoyMemberNow(forceStatus = status, forceNote = cleanNote)
        val decoded = ConvoyProtocolCodec.decode(status, cleanNote)
        val msg = when (decoded.type) {
            ConvoyEmergencyType.STUCK -> "🏜️ تم إرسال نداء غراز / طلب فزعة للقافلة!"
            ConvoyEmergencyType.BROKEN -> "🔧 تم إرسال نداء عطل ميكانيكي للقافلة!"
            ConvoyEmergencyType.LOST -> "🧭 تم إرسال نداء (ضيعت الطريق) للقافلة!"
            ConvoyEmergencyType.CRASH -> "🚨 تم إرسال تنبيه حادث طارئ للقافلة!"
            ConvoyEmergencyType.TOW -> "🪝 تم إرسال طلب سحب / ونش للقافلة!"
            ConvoyEmergencyType.FUEL -> "⛽ تم إرسال تنبيه نقص بنزين للقافلة"
            ConvoyEmergencyType.COFFEE -> "☕ تم إرسال دعوة فنجان قهوة واستراحة للقافلة"
            ConvoyEmergencyType.STOP -> "🛑 تم إرسال إشعار التوقف للقافلة"
            ConvoyEmergencyType.CAMP -> "⛺ تم تثبيت وإرسال موقع التخييم للقافلة"
            ConvoyEmergencyType.OK -> if (decoded.cleanNote.isNotBlank()) "📣 تم إرسال رسالتك للقافلة: ${decoded.cleanNote}" else "✅ تم تحديث حالتك في القافلة"
        }
        emitToast(msg)
    }

    fun sendConvoyEmergency(type: ConvoyEmergencyType, note: String = "") {
        val (fsStatus, encodedNote) = ConvoyProtocolCodec.encode(type, note)
        if (!_convoy.value.active) {
            emitToast("أنشئ قافلة أو انضم لقافلة أولاً لإرسال «${type.label}» لأعضاء القافلة")
            return
        }
        sendConvoyStatus(fsStatus, encodedNote)
        if (type == ConvoyEmergencyType.CAMP) {
            setConvoyCampSpotHere(note.ifBlank { "موقع التخييم" }, broadcastToConvoy = false)
        }
    }

    fun sendConvoyQuickMessage(message: String, type: ConvoyEmergencyType = ConvoyEmergencyType.OK) {
        val clean = message.trim().take(64)
        if (clean.isEmpty()) return
        if (!_convoy.value.active) {
            emitToast("انضم لقافلة أولاً لبث الرسالة السريعة «$clean»")
            return
        }
        val (fsStatus, encodedNote) = ConvoyProtocolCodec.encode(type, clean)
        sendConvoyStatus(fsStatus, encodedNote)
    }

    fun setConvoyCampSpotHere(campName: String = "موقع التخييم", broadcastToConvoy: Boolean = true) {
        val origin = currentUserOrigin() ?: run {
            val c = mapController.camera.value
            if (c.lat != 0.0 || c.lng != 0.0) c.lat to c.lng else null
        } ?: run {
            emitToast("لم يتم تحديد موقعك بعد لتثبيت موقع التخييم")
            return
        }
        val cleanName = campName.trim().ifBlank { "موقع التخييم" }.take(50)
        val spot = ConvoyCampSpot(
            name = cleanName,
            lat = origin.first,
            lng = origin.second,
            setBy = AppPrefs.convoyDisplayName.ifBlank { AppPrefs.carName },
            updatedAt = System.currentTimeMillis()
        )
        AppPrefs.setSavedCampSpot(spot)
        _convoy.value = _convoy.value.copy(campSpot = spot)
        refreshConvoyMapPins()
        if (broadcastToConvoy && _convoy.value.active) {
            val (fsStatus, encodedNote) = ConvoyProtocolCodec.encode(ConvoyEmergencyType.CAMP, cleanName)
            _convoy.value = _convoy.value.copy(myStatus = fsStatus, myNote = encodedNote)
            pushConvoyMemberNow(forceStatus = fsStatus, forceNote = encodedNote)
            emitToast("⛺ تم تثبيت «$cleanName» ومشاركته مع كل أعضاء القافلة ✅")
        } else {
            emitToast("⛺ تم حفظ «$cleanName» للملاحة والبوصلة حتى بدون إنترنت ✅")
        }
    }

    fun navigateToCampSpot() {
        val spot = _convoy.value.campSpot ?: AppPrefs.savedCampSpot.value
        if (spot == null) {
            emitToast("لم يتم تحديد موقع تخييم بعد — اضغط «تثبيت موقع التخييم هنا» أولاً")
            return
        }
        startNavigation(spot.lat, spot.lng, "⛺ ${spot.name}")
        emitToast("⛺ جاري التوجيه إلى «${spot.name}» (ملاحة + بوصلة برية)")
    }

    fun fitAllConvoyOnMap() {
        val pts = mutableListOf<Pair<Double, Double>>()
        currentUserOrigin()?.let { pts.add(it) }
        _convoy.value.members.forEach { m ->
            if (m.lat != 0.0 || m.lng != 0.0) pts.add(m.lat to m.lng)
        }
        (_convoy.value.campSpot ?: AppPrefs.savedCampSpot.value)?.let { c ->
            pts.add(c.lat to c.lng)
        }
        if (pts.isEmpty()) {
            emitToast("لا توجد مواقع قافلة أو مخيم حالياً على الخريطة")
            return
        }
        pauseFollow()
        mapController.fitConvoyPoints(pts)
        emitToast("🚙 تم عرض كامل القافلة والمخيم على الخريطة")
    }

    private fun refreshConvoyMapPins() {
        val st = _convoy.value
        val pins = mutableListOf<ConvoyMapPin>()
        st.members
            .filter { it.lat != 0.0 || it.lng != 0.0 }
            .forEach { m ->
                pins.add(
                    ConvoyMapPin(
                        uid = m.uid,
                        name = m.displayName,
                        lat = m.lat,
                        lng = m.lng,
                        status = m.status,
                        statusNote = m.statusNote,
                        spd = m.spd,
                        isLeader = st.creatorUid.isNotBlank() && m.uid == st.creatorUid,
                        isCamp = false
                    )
                )
            }
        val camp = st.campSpot ?: AppPrefs.savedCampSpot.value
        if (camp != null) {
            pins.add(
                ConvoyMapPin(
                    uid = "camp_spot",
                    name = camp.name,
                    lat = camp.lat,
                    lng = camp.lng,
                    status = "gather",
                    statusNote = "[CAMP] ${camp.name}",
                    isCamp = true
                )
            )
        }
        mapController.updateConvoyMembers(pins)
    }

    private var lastSeparationAlertAt: Long = 0L

    private fun attachConvoyListeners(code: String, initialName: String) {
        convoyRoomJob?.cancel()
        convoyMembersJob?.cancel()
        lastConvoyAlertMap.clear()
        _convoy.value = _convoy.value.copy(
            active = true,
            code = code,
            roomName = initialName.ifBlank { "قافلة $code" },
            campSpot = AppPrefs.savedCampSpot.value,
            busy = false,
            error = null
        )
        convoyRoomJob = viewModelScope.launch {
            fsRepo.observeConvoyRoom(code)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { room ->
                    if (room != null) {
                        _convoy.value = _convoy.value.copy(
                            roomName = room.name.ifBlank { "قافلة $code" },
                            creatorUid = room.creatorUid
                        )
                        refreshConvoyMapPins()
                    }
                }
        }
        convoyMembersJob = viewModelScope.launch {
            fsRepo.observeConvoyMembers(code)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _convoy.value = _convoy.value.copy(isOfflineCached = true)
                }
                .collect { members ->
                    val myOrigin = currentUserOrigin()
                    val sepThreshold = AppPrefs.convoySeparationAlertMeters.toDouble()
                    val separated = mutableListOf<String>()
                    var latestSos: ConvoyMemberDoc? = null
                    var latestCamp: ConvoyCampSpot? = _convoy.value.campSpot ?: AppPrefs.savedCampSpot.value

                    for (m in members) {
                        val decoded = ConvoyProtocolCodec.decode(m.status, m.statusNote)
                        if (decoded.isCampSpot && (m.lat != 0.0 || m.lng != 0.0)) {
                            if (latestCamp == null || m.recordedAt >= latestCamp.updatedAt) {
                                latestCamp = ConvoyCampSpot(
                                    name = decoded.cleanNote.ifBlank { "موقع التخييم" },
                                    lat = m.lat,
                                    lng = m.lng,
                                    setBy = m.displayName,
                                    updatedAt = m.recordedAt
                                )
                                AppPrefs.setSavedCampSpot(latestCamp)
                            }
                        }
                        if (m.uid != activeUid && decoded.isUrgentSos) {
                            if (latestSos == null || m.recordedAt > latestSos.recordedAt) {
                                latestSos = m
                            }
                        }
                        if (m.uid != activeUid && myOrigin != null && (m.lat != 0.0 || m.lng != 0.0)) {
                            val d = GeoMath.meters(myOrigin.first, myOrigin.second, m.lat, m.lng)
                            if (d >= sepThreshold) {
                                separated.add("${m.displayName} (${GeoMath.fmtDist(d)})")
                            }
                        }
                    }

                    _convoy.value = _convoy.value.copy(
                        members = members,
                        campSpot = latestCamp,
                        separatedMembers = separated,
                        latestSosMember = latestSos,
                        isOfflineCached = false
                    )
                    refreshConvoyMapPins()

                    // Alert on convoy separation (> threshold) at most once every 2 minutes
                    val nowMs = System.currentTimeMillis()
                    if (separated.isNotEmpty() && nowMs - lastSeparationAlertAt > 120_000L) {
                        lastSeparationAlertAt = nowMs
                        val firstSep = separated.first()
                        emitToast("⚠️ تنبيه انفصال قافلة: $firstSep ابتعد عنك")
                        if (VoiceEngine.convoyAlert.value) {
                            VoiceEngine.say("تنبيه من القافلة، $firstSep ابتعد عن القافلة", urgent = false)
                        }
                    }

                    // Trigger rich Saudi Arabic voice alert on emergencies, camp pins, or quick convoy messages
                    for (m in members) {
                        if (m.uid == activeUid) continue
                        val decoded = ConvoyProtocolCodec.decode(m.status, m.statusNote)
                        val sig = "${m.status}_${m.statusNote}_${m.recordedAt / 30_000L}"
                        val prev = lastConvoyAlertMap.put(m.uid, sig)
                        if (prev != null && prev != sig) {
                            val dist = if (myOrigin != null && (m.lat != 0.0 || m.lng != 0.0)) {
                                GeoMath.meters(myOrigin.first, myOrigin.second, m.lat, m.lng)
                            } else null
                            val brg = if (myOrigin != null && (m.lat != 0.0 || m.lng != 0.0)) {
                                GeoMath.bearing(myOrigin.first, myOrigin.second, m.lat, m.lng)
                            } else null
                            val spoken = ConvoyProtocolCodec.buildSpokenAnnouncement(m.displayName, decoded, dist, brg)
                            if (spoken != null) {
                                emitToast("🚙 $spoken")
                                if (VoiceEngine.convoyAlert.value) {
                                    VoiceEngine.say(spoken, urgent = decoded.isUrgentSos)
                                }
                            }
                        }
                    }
                }
        }
    }

    private fun maybePublishConvoyFix(lat: Double, lng: Double, spd: Int, hdg: Int) {
        val st = _convoy.value
        if (!st.active || st.code.length != 6 || activeUid.isBlank()) return
        val now = System.currentTimeMillis()
        val moved = if (lastConvoyLat == 0.0) 999.0 else GeoMath.meters(lat, lng, lastConvoyLat, lastConvoyLng)
        if (now - lastConvoyPushAt < 10_000L && moved < 25.0) return
        lastConvoyPushAt = now
        lastConvoyLat = lat
        lastConvoyLng = lng
        val display = AppPrefs.convoyDisplayName.ifBlank { AppPrefs.carName }
        viewModelScope.launch(Dispatchers.IO) {
            fsRepo.upsertConvoyMember(
                code = st.code,
                displayName = display,
                lat = lat,
                lng = lng,
                spd = spd,
                hdg = hdg,
                status = st.myStatus,
                statusNote = st.myNote,
                recordedAt = now
            )
        }
    }

    private fun pushConvoyMemberNow(forceStatus: String, forceNote: String) {
        val st = _convoy.value
        if (!st.active || st.code.length != 6 || activeUid.isBlank()) return
        val origin = currentUserOrigin()
        val lat = origin?.first ?: mapController.camera.value.lat
        val lng = origin?.second ?: mapController.camera.value.lng
        val now = System.currentTimeMillis()
        lastConvoyPushAt = now
        lastConvoyLat = lat
        lastConvoyLng = lng
        val display = AppPrefs.convoyDisplayName.ifBlank { AppPrefs.carName }
        viewModelScope.launch(Dispatchers.IO) {
            fsRepo.upsertConvoyMember(
                code = st.code,
                displayName = display,
                lat = lat,
                lng = lng,
                spd = _speed.value.speed,
                hdg = -1,
                status = forceStatus,
                statusNote = forceNote,
                recordedAt = now
            )
        }
    }

    // ---- Incoming WhatsApp / Google Maps / Geo Deep Link Handler ----
    fun handleIncomingLocationIntent(intent: Intent) {
        viewModelScope.launch {
            val place = LocationLinkParser.parseIntent(intent)
            if (place == null) {
                emitToast("ما قدرنا نستخرج إحداثية صالحة من الرابط")
                return@launch
            }
            pauseFollow()
            mapController.updatePicked(place.lat, place.lng)
            mapController.goTo(place.lat, place.lng, 16.0)
            _incomingPlace.value = place
            emitToast("📍 تم فتح الموقع: ${place.name}")
        }
    }

    fun consumeIncomingPlace() {
        _incomingPlace.value = null
    }

    // ---- Phone Mode 4-Channel Hybrid Tracking (Net + Direct BLE + Community Mesh + SMS) ----
    private fun acceptedBleKeys(): List<String> = listOf(
        activeUid,
        _phone.value.carId,
        _phone.value.pairedUid,
        AppPrefs.carId
    ).filter { it.isNotBlank() }.distinct()

    private fun startConfiguredMeshScan(lowLatency: Boolean, showSignalToast: Boolean): String? {
        val pairedTag = AppPrefs.pairedBleTag.value
        return ble.startMeshScan(
            ownKeys = acceptedBleKeys(),
            lowLatency = lowLatency,
            pairedTagAddress = pairedTag?.address.orEmpty(),
            pairedTagKey = pairedTag?.beaconKey.orEmpty(),
            pairedTagName = pairedTag?.name.orEmpty()
        ) { hit ->
            onBleMeshHit(hit, showSignalToast = showSignalToast)
        }
    }

    fun startPhoneHybridTracking() {
        startPhoneSelfGps()
        if (_phone.value.paired && (AppPrefs.guardEnabled.value || AppPrefs.autoGuardOnPark.value)) {
            com.example.sayarati.service.PhoneGuardService.start(getApplication())
        }
        phoneHybridJob?.cancel()
        phoneHybridJob = viewModelScope.launch {
            var tick = 0
            while (isActive && AppPrefs.mode.value == AppMode.PHONE) {
                if (!_phone.value.btScanning) {
                    val keys = acceptedBleKeys()
                    val hasTag = AppPrefs.pairedBleTag.value != null
                    val shouldScan = (keys.isNotEmpty() || AppPrefs.meshEnabled.value || hasTag) && ble.isBluetoothReady()
                    if (shouldScan && !ble.isScanning) {
                        val err = startConfiguredMeshScan(lowLatency = false, showSignalToast = false)
                        _phone.value = _phone.value.copy(btAutoListening = err == null)
                    } else if (!ble.isBluetoothReady() && _phone.value.btAutoListening) {
                        ble.stopScan()
                        _phone.value = _phone.value.copy(btAutoListening = false)
                    }
                }
                if (tick % 3 == 0) flushMeshQueue()
                // Automatic hidden OBD-II / Traccar backup tracker fallback when car head-unit is off or >60s stale
                if (AppPrefs.traccarConfig.value.isConfigured) {
                    val curForObd = _phone.value
                    val shouldPollObd = curForObd.stolenMode || tick % 2 == 0
                    if (shouldPollObd) {
                        pollObdTrackerIfNeeded(force = false)
                    }
                }
                tick++
                // Update source badge and proximity radar if BLE faded out while internet is still recent
                val cur = _phone.value
                val now = System.currentTimeMillis()
                if (cur.source == "both" && now - cur.lastBtAt > 20_000L) {
                    _phone.value = cur.copy(source = "net")
                }
                val radar = _tagRadar.value
                if (radar.active && radar.lastSeenAt > 0L && now - radar.lastSeenAt > 18_000L) {
                    _tagRadar.value = radar.copy(active = false)
                }
                delay(if (cur.stolenMode) 4_000L else 8_000L)
            }
        }
    }

    /**
     * Fetches the external OBD-II / Traccar tracker position when the car head-unit screen is powered off
     * or has not sent a live update for more than 60 seconds, seamlessly updating the same map marker with an OBD-II badge.
     */
    suspend fun pollObdTrackerIfNeeded(force: Boolean = false): Boolean {
        val cfg = AppPrefs.traccarConfig.value
        if (!cfg.isConfigured) return false
        val now = System.currentTimeMillis()
        val cur = _phone.value
        val screenOfflineOrStale = cur.car == null ||
            cur.ignition == "off" ||
            cur.lastNetAt == 0L ||
            (now - cur.lastNetAt) > 60_000L
        if (!force && !screenOfflineOrStale) return false

        val res = TraccarTrackerClient.fetchLatest(cfg)
        val fix = res.getOrNull() ?: return false
        val wasObd = cur.source == "obd"
        val obdPt = Pt(
            lat = fix.lat,
            lng = fix.lng,
            t = fix.fixTimeMs,
            spd = fix.speedKmh,
            acc = fix.accuracyM,
            hdg = fix.courseDeg
        )
        withContext(Dispatchers.Main) {
            val latestCur = _phone.value
            val stillStale = latestCur.car == null ||
                latestCur.ignition == "off" ||
                latestCur.lastNetAt == 0L ||
                (System.currentTimeMillis() - latestCur.lastNetAt) > 60_000L
            _phone.value = latestCur.copy(
                paired = true,
                obdBatteryPct = fix.batteryLevelPct,
                obdBatteryVolts = fix.batteryVolts,
                obdPowerVolts = fix.powerVolts,
                obdLastAt = System.currentTimeMillis(),
                obdDeviceName = fix.deviceName,
                obdOnlineStatus = fix.onlineStatus,
                ignition = if (stillStale && fix.ignition != "unknown") fix.ignition else latestCur.ignition
            )
            if (stillStale || force) {
                updatePhoneCar(
                    p = obdPt,
                    up = fix.fixTimeMs,
                    src = "obd",
                    ignition = if (fix.ignition != "unknown") fix.ignition else latestCur.ignition
                )
                if (!wasObd) {
                    val battHint = fix.batterySummary.takeIf { it.isNotBlank() }?.let { " • البطارية $it" }.orEmpty()
                    emitToast("🔌 تم التبديل تلقائياً لقطعة OBD-II المخفية$battHint")
                }
            }
        }
        return true
    }

    /**
     * Activates or deactivates Emergency Stolen Mode (`stolenMode = true/false`) in Firestore.
     * On the car head-unit, CarTrackingService immediately switches to 1-second max-rate uploads,
     * high-rate Long-Range BLE advertising, and PIN-locked Settings/Shutdown protection.
     */
    fun setStolenMode(enabled: Boolean) {
        if (activeUid.isBlank()) {
            emitToast("⚠️ سجّل الدخول بحساب Google أولاً لتفعيل وضع السرقة السحابي")
            return
        }
        viewModelScope.launch {
            val cur = _phone.value
            val fallbackPos = cur.car ?: CarTrackingService.status.value.pos
            val res = fsRepo.setStolenMode(
                enabled = enabled,
                fallbackCarName = cur.carName.ifBlank { AppPrefs.carName },
                fallbackLat = fallbackPos?.lat ?: 0.0,
                fallbackLng = fallbackPos?.lng ?: 0.0
            )
            res.onSuccess {
                val now = System.currentTimeMillis()
                _phone.value = _phone.value.copy(
                    stolenMode = enabled,
                    stolenActivatedAt = if (enabled) now else 0L
                )
                if (enabled) {
                    AppPrefs.setCarStolenModeActive(true)
                    // Also arm background Guard if car position is known & boost BLE + OBD tracking
                    if (!AppPrefs.guardEnabled.value && cur.car != null) {
                        AppPrefs.armGuard(cur.car.lat, cur.car.lng, now)
                        PhoneGuardService.start(getApplication())
                    }
                    boostBleForCarSearch()
                    viewModelScope.launch { pollObdTrackerIfNeeded(force = true) }
                    emitToast("🚨 تم تفعيل وضع السرقة! الشاشة الآن تبث كل ثانية + BLE مدى طويل + قفل الإعدادات")
                } else {
                    AppPrefs.setCarStolenModeActive(false)
                    emitToast("✅ تم إلغاء وضع السرقة والعودة للوضع الطبيعي")
                }
            }.onFailure { err ->
                emitToast("⚠️ تعذّر تحديث وضع السرقة: ${err.message?.take(60) ?: "تحقق من الإنترنت"}")
            }
        }
    }

    fun stopPhoneHybridTracking() {
        phoneHybridJob?.cancel()
        phoneHybridJob = null
        stopBleTagDiscovery()
        ble.stopScan()
        stopPhoneSelfGps()
        _phone.value = _phone.value.copy(btAutoListening = false, btScanning = false)
    }

    private fun onBleMeshHit(hit: MeshBeaconHit, showSignalToast: Boolean) {
        when {
            hit.isExternalTag -> onPairedBleTagHit(hit, showSignalToast)
            hit.tagId in myMeshTags() -> onOwnBleCarFix(hit, showSignalToast)
            AppPrefs.meshEnabled.value && !hit.isLegacy -> onCommunityMeshSighting(hit)
        }
    }

    private fun updateTagRadarFromRssi(
        rssi: Int,
        sourceLabel: String,
        isExternalTag: Boolean,
        now: Long
    ) {
        val prev = _tagRadar.value
        val smoothed = if (prev.smoothedRssi != null && (now - prev.lastSeenAt) < 15_000L) {
            prev.smoothedRssi * 0.65 + rssi * 0.35
        } else {
            rssi.toDouble()
        }
        val rounded = smoothed.roundToInt()
        _tagRadar.value = BleTagRadarState(
            active = true,
            rssi = rssi,
            smoothedRssi = smoothed,
            distanceMeters = BleBeaconHelper.estimateDistanceMeters(rounded),
            proximityLabel = BleBeaconHelper.proximityCueArabic(rounded),
            lastSeenAt = now,
            sourceLabel = sourceLabel,
            isExternalTag = isExternalTag
        )
    }

    private fun onPairedBleTagHit(hit: MeshBeaconHit, showSignalToast: Boolean) {
        val now = System.currentTimeMillis()
        val label = hit.deviceName.ifBlank { AppPrefs.pairedBleTag.value?.name ?: "قطعة التتبع" }
        viewModelScope.launch(Dispatchers.Main) {
            updateTagRadarFromRssi(hit.rssi, label, isExternalTag = true, now = now)
            val cur = _phone.value
            val netRecent = (now - cur.lastNetAt) < 25_000L
            val nextSrc = if (netRecent) "both" else "bt"
            _phone.value = cur.copy(
                paired = true,
                lastBtAt = now,
                btRssi = hit.rssi,
                source = nextSrc
            )
            // Direct BLE proximity priority (< 50m): immediately display live phone GPS as the car location without waiting for cloud!
            val estDistM = BleBeaconHelper.estimateDistanceMeters(hit.rssi)
            val carScreenStale = (now - cur.lastNetAt) > 90_000L && (now - cur.lastMeshAt) > 90_000L
            if (estDistM < 50.0 || cur.car == null || (carScreenStale && hit.rssi >= -68)) {
                val origin = currentUserOrigin()
                if (origin != null) {
                    updatePhoneCar(Pt(origin.first, origin.second, now, spd = 0), now, "bt")
                }
            }
            if (showSignalToast) {
                val cue = BleBeaconHelper.proximityCueArabic(hit.rssi)
                emitToast("📡 التقطنا $label (${hit.rssi} dBm) — $cue")
            }
        }
    }

    private fun onOwnBleCarFix(hit: MeshBeaconHit, showSignalToast: Boolean) {
        val now = System.currentTimeMillis()
        val estDistM = BleBeaconHelper.estimateDistanceMeters(hit.rssi)
        val phoneOrigin = currentUserOrigin()
        val hasCarCoords = hit.lat != 0.0 || hit.lng != 0.0
        // Direct BLE proximity priority (< 50m): use live phone GPS immediately without waiting for cloud latency
        val useDirectPhoneGps = estDistM < 50.0 && phoneOrigin != null
        val lat = when {
            useDirectPhoneGps -> phoneOrigin!!.first
            hasCarCoords -> hit.lat
            phoneOrigin != null -> phoneOrigin.first
            else -> return
        }
        val lng = when {
            useDirectPhoneGps -> phoneOrigin!!.second
            hasCarCoords -> hit.lng
            phoneOrigin != null -> phoneOrigin.second
            else -> return
        }
        val p = Pt(lat, lng, now, spd = hit.speedKmh)
        viewModelScope.launch(Dispatchers.Main) {
            val cur = _phone.value
            updateTagRadarFromRssi(
                rssi = hit.rssi,
                sourceLabel = cur.carName.ifBlank { "شاشة سيارتي" },
                isExternalTag = false,
                now = now
            )
            val netRecent = (now - cur.lastNetAt) < 25_000L
            val nextSrc = if (useDirectPhoneGps) "bt" else if (netRecent) "both" else "bt"
            _phone.value = cur.copy(
                paired = true,
                lastBtAt = now,
                btRssi = hit.rssi
            )
            updatePhoneCar(p, now, nextSrc)
            // Persist BLE-received car points locally ONLY when user enabled trail recording
            if (trailRecording.value) {
                val lastBt = lastBtRecordedPt
                if (lastBt == null || lastBt.distanceTo(p) >= Keys.TRAIL_MIN_METERS) {
                    lastBtRecordedPt = p
                    viewModelScope.launch(Dispatchers.IO) {
                        FileStore.append(CarTrackingService.TRAIL_FILE, p.toJson())
                        FileStore.append(CarTrackingService.QUEUE_FILE, p.toJson())
                    }
                    loadLocalTrail()
                }
            }
            if (showSignalToast) {
                emitToast("📶 لقينا سيارتك عبر البلوتوث! قوة الإشارة ${hit.rssi} dBm")
            }
        }
    }

    // ---- External BLE Tag (iBeacon / Air-style Tag) Discovery, Pairing & Proximity Radar ----
    fun startBleTagDiscovery() {
        discoveredTagMap.clear()
        _discoveredBleTags.value = emptyList()
        val err = ble.startNearbyTagDiscovery { tag ->
            val key = tag.beaconKey.ifBlank { tag.address }
            val existing = discoveredTagMap[key]
            val mergedName = when {
                existing != null && existing.name.isNotBlank() &&
                    !existing.name.startsWith("جهاز بلوتوث") &&
                    tag.name.startsWith("جهاز بلوتوث") -> existing.name
                else -> tag.name
            }
            discoveredTagMap[key] = tag.copy(name = mergedName)
            val cutoff = System.currentTimeMillis() - 15_000L
            val sorted = discoveredTagMap.values
                .filter { it.lastSeenAt >= cutoff }
                .sortedWith(
                    compareByDescending<DiscoveredBleTag> { it.tagType != "ble" }
                        .thenByDescending { it.rssi }
                )
                .take(16)
            _discoveredBleTags.value = sorted
        }
        if (err != null) {
            _isDiscoveringBleTags.value = false
            emitToast(err)
            return
        }
        _isDiscoveringBleTags.value = true
        bleTagDiscoveryJob?.cancel()
        bleTagDiscoveryJob = viewModelScope.launch {
            delay(25_000L)
            stopBleTagDiscovery()
        }
    }

    fun stopBleTagDiscovery() {
        bleTagDiscoveryJob?.cancel()
        bleTagDiscoveryJob = null
        ble.stopNearbyTagDiscovery()
        _isDiscoveringBleTags.value = false
    }

    fun pairBleTag(tag: DiscoveredBleTag, customName: String = "") {
        stopBleTagDiscovery()
        val finalName = customName.trim().ifBlank { tag.name.ifBlank { "قطعة تتبع السيارة" } }
        val cfg = AppPrefs.BleTagConfig(
            address = tag.address,
            name = finalName,
            tagType = tag.tagType,
            beaconKey = tag.beaconKey,
            pairedAt = System.currentTimeMillis()
        )
        AppPrefs.setPairedBleTag(cfg)
        updateTagRadarFromRssi(tag.rssi, finalName, isExternalTag = true, now = System.currentTimeMillis())
        emitToast("✅ تم ربط $finalName — رادار القرب (RSSI) شغّال حتى لو طُفيت الشاشة")
        startTagRadarBoost()
    }

    fun unpairBleTag() {
        AppPrefs.clearPairedBleTag()
        if (_tagRadar.value.isExternalTag) {
            _tagRadar.value = BleTagRadarState()
        }
        if (AppPrefs.mode.value == AppMode.PHONE && ble.isBluetoothReady()) {
            ble.stopScan()
            startPhoneHybridTracking()
        }
        emitToast("تم فك ربط قطعة التتبع")
    }

    fun startTagRadarBoost() {
        val err = startConfiguredMeshScan(lowLatency = true, showSignalToast = false)
        if (err != null) {
            emitToast(err)
            return
        }
        _phone.value = _phone.value.copy(btScanning = true, btAutoListening = true)
        emitToast("📡 تم تفعيل رادار القرب (RSSI) بأعلى سرعة لمدة 45 ثانية")
        btScanTimeoutJob?.cancel()
        btScanTimeoutJob = viewModelScope.launch {
            delay(45_000L)
            _phone.value = _phone.value.copy(btScanning = false)
            if (AppPrefs.mode.value == AppMode.PHONE && ble.isBluetoothReady()) {
                startConfiguredMeshScan(lowLatency = false, showSignalToast = false)
            }
        }
    }

    private fun onCommunityMeshSighting(hit: MeshBeaconHit) {
        val now = System.currentTimeMillis()
        val last = meshRelayedAt[hit.tagId] ?: 0L
        if (now - last < 180_000L) return
        val hasCarCoords = hit.lat != 0.0 || hit.lng != 0.0
        val fallback = if (hasCarCoords) null else currentUserOrigin()
        val lat = if (hasCarCoords) hit.lat else fallback?.first ?: return
        val lng = if (hasCarCoords) hit.lng else fallback?.second ?: return
        meshRelayedAt[hit.tagId] = now
        viewModelScope.launch(Dispatchers.IO) {
            val sent = if (activeUid.isNotBlank()) {
                fsRepo.reportMeshSighting(hit.tagId, lat, lng, hit.speedKmh, hit.rssi, now).isSuccess
            } else {
                false
            }
            if (!sent) {
                val row = JSONObject().apply {
                    put("tagId", hit.tagId)
                    put("lat", lat)
                    put("lng", lng)
                    put("spd", hit.speedKmh)
                    put("rssi", hit.rssi)
                    put("reportedAt", now)
                }
                FileStore.append(CarTrackingService.MESH_QUEUE_FILE, row)
            }
            AppPrefs.incrementMeshHelped()
        }
    }

    private suspend fun flushMeshQueue() {
        if (activeUid.isBlank()) return
        val rows = withContext(Dispatchers.IO) { FileStore.readAll(CarTrackingService.MESH_QUEUE_FILE) }
        if (rows.isEmpty()) return
        var uploaded = 0
        for (row in rows.take(25)) {
            val tagId = row.optString("tagId", "")
            if (tagId.length != 20) {
                uploaded++
                continue
            }
            val r = fsRepo.reportMeshSighting(
                tagId = tagId,
                lat = row.optDouble("lat", 0.0),
                lng = row.optDouble("lng", 0.0),
                spd = row.optInt("spd", 0),
                rssi = row.optInt("rssi", -75),
                reportedAt = row.optLong("reportedAt", System.currentTimeMillis())
            )
            if (r.isSuccess) uploaded++ else break
        }
        if (uploaded > 0) {
            withContext(Dispatchers.IO) {
                FileStore.writeAll(CarTrackingService.MESH_QUEUE_FILE, rows.drop(uploaded))
            }
        }
    }

    /** Zero-permission Play-compliant Emergency SMS body (works without internet over cellular network). */
    fun buildEmergencySmsBody(isPhone: Boolean): String {
        val carPos = if (isPhone) _phone.value.car else CarTrackingService.status.value.pos
        val fallback = currentUserOrigin()
        val lat = carPos?.lat ?: fallback?.first ?: mapController.camera.value.lat
        val lng = carPos?.lng ?: fallback?.second ?: mapController.camera.value.lng
        val spd = carPos?.spd ?: _speed.value.speed
        val name = if (isPhone) _phone.value.carName else AppPrefs.carName
        val latStr = String.format(Locale.US, "%.6f", lat)
        val lngStr = String.format(Locale.US, "%.6f", lng)
        val channel = if (isPhone) _phone.value.channelBadge else CarTrackingService.status.value.channelLabel
        return "🚨 موقع $name (تطبيق سيارتي)\n" +
            "الإحداثيات: $latStr, $lngStr\n" +
            "السرعة: $spd كم/س • المصدر: $channel\n" +
            "خرائط قوقل: https://maps.google.com/?q=$latStr,$lngStr"
    }

    private fun pushPhoneMarkerToMap(lat: Double, lng: Double, gpsHdgDeg: Int) {
        val isPhoneMode = AppPrefs.mode.value == AppMode.PHONE
        val navActive = _nav.value.active
        val cfg = AppPrefs.carIcon.value
        val resolvedHdg: Double? = when {
            gpsHdgDeg >= 0 && lastPhoneSpeedKmh >= 4 -> gpsHdgDeg.toDouble()
            isPhoneMode && phoneCompassHeadingDeg >= 0.0 -> phoneCompassHeadingDeg
            gpsHdgDeg >= 0 -> gpsHdgDeg.toDouble()
            else -> null
        }
        val arrowColor = if (navActive) 0xFF2563EB.toInt() else 0xFF0EA5E9.toInt()
        val arrowScale = if (navActive) {
            maxOf(1.18f, cfg.size)
        } else {
            maxOf(1.04f, cfg.size * 0.96f)
        }
        mapController.updateUserLocation(
            lat = lat,
            lng = lng,
            hdgDeg = resolvedHdg,
            use3DArrow = isPhoneMode,
            modelId = "arrow",
            colorInt = arrowColor,
            sizeScale = arrowScale,
            showCone = true
        )
    }

    private fun startPhoneCompass() {
        if (phoneCompassListener != null) return
        val sm = getApplication<Application>().getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        val rotMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (AppPrefs.mode.value != AppMode.PHONE) return
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientation)
                val rawDeg = ((Math.toDegrees(orientation[0].toDouble()) % 360.0) + 360.0) % 360.0
                if (!rawDeg.isFinite()) return

                val prev = phoneCompassHeadingDeg
                phoneCompassHeadingDeg = if (prev < 0.0) {
                    rawDeg
                } else {
                    var delta = (rawDeg - prev) % 360.0
                    if (delta > 180.0) delta -= 360.0
                    if (delta < -180.0) delta += 360.0
                    ((prev + delta * 0.22) % 360.0 + 360.0) % 360.0
                }

                // When stationary/walking slowly, rotate the phone's 3D arrow + heading beam smoothly with the compass
                val now = SystemClock.elapsedRealtime()
                if (lastPhoneSpeedKmh < 5 && _userPos.value != null && now - lastCompassPushMs >= 60L) {
                    lastCompassPushMs = now
                    mapController.updateUserHeading(phoneCompassHeadingDeg)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        phoneCompassListener = listener
        runCatching { sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) }
    }

    private fun stopPhoneCompass() {
        val listener = phoneCompassListener ?: return
        phoneCompassListener = null
        val sm = getApplication<Application>().getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        runCatching { sm?.unregisterListener(listener) }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun startPhoneSelfGps() {
        if (!hasLocationPermission() || phoneSelfListeners.isNotEmpty()) return
        val app = getApplication<Application>()
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        startPhoneCompass()

        fun handlePhoneLocation(loc: Location, fromLiveStream: Boolean) {
            if (fromLiveStream) lastPhoneRawGpsAt = System.currentTimeMillis()
            val fix = phoneGpsStabilizer.process(loc, allowCoarseColdStart = (_userPos.value == null)) ?: return
            lastFreshUserLoc = loc
            lastPhoneSpeedKmh = fix.speedKmh

            val navState = _nav.value
            var displayLat = fix.lat
            var displayLng = fix.lng
            var displayHdg = fix.headingDeg
            if (navState.active && navState.route != null && navState.route.pts.size >= 2) {
                val snapped = GpsStabilizer.snapToActiveRouteDetailed(
                    lat = fix.lat,
                    lng = fix.lng,
                    headingDeg = fix.headingDeg,
                    routePts = navState.route.pts,
                    accuracyM = fix.accuracyM,
                    hintIdx = navIdx
                )
                displayLat = snapped.lat
                displayLng = snapped.lng
                if (snapped.snapped && snapped.segBearingDeg >= 0) displayHdg = snapped.segBearingDeg
            } else if (fix.speedKmh >= 18) {
                val roadSnap = SpeedLookup.matchCached(fix.lat, fix.lng, headingDeg = fix.headingDeg.takeIf { it >= 0 }?.toDouble(), speedKmh = fix.speedKmh)
                if (roadSnap != null && roadSnap.snappedLat != null && roadSnap.snappedLng != null && roadSnap.snappedDistM <= 18.0) {
                    val blend = if (roadSnap.snappedDistM <= 11.0) 0.72 else 0.50
                    displayLat = fix.lat + (roadSnap.snappedLat - fix.lat) * blend
                    displayLng = fix.lng + (roadSnap.snappedLng - fix.lng) * blend
                }
            }

            val pt = Pt(displayLat, displayLng, fix.timestampMs, spd = fix.speedKmh, acc = fix.accuracyM, hdg = displayHdg)
            _userPos.value = pt
            pushPhoneMarkerToMap(displayLat, displayLng, displayHdg)

            if (!initialCenteredOnUser && !_followCarActive.value) {
                initialCenteredOnUser = true
                mapController.goTo(displayLat, displayLng, 15.5)
            }
            if (fromLiveStream) {
                val altM = if (loc.hasAltitude() && loc.altitude.isFinite()) loc.altitude.roundToInt() else null
                updateSpeed(displayLat, displayLng, fix.speedKmh, displayHdg, altM)
                if (navState.active) {
                    updateNavProgress(displayLat, displayLng, fix.accuracyM)
                }
                checkOffTrailReturnAlert(displayLat, displayLng)
                checkRoadHazardProximity(displayLat, displayLng, fix.speedKmh, displayHdg)
                maybePublishConvoyFix(displayLat, displayLng, fix.speedKmh, displayHdg)
                if (AppPrefs.mode.value == AppMode.PHONE && !_followCarActive.value) {
                    val followHdg = when {
                        fix.headingDeg >= 0 && fix.speedKmh >= 4 -> fix.headingDeg.toDouble()
                        phoneCompassHeadingDeg >= 0.0 -> phoneCompassHeadingDeg
                        else -> mapController.userHeading
                    }
                    mapController.followUpdate(
                        mode = _followMode.value,
                        lat = displayLat,
                        lng = displayLng,
                        heading = followHdg,
                        speed = fix.speedKmh,
                        toNext = if (navState.active) navState.toNext else null,
                        navActive = navState.active
                    )
                }
                if (trailRecording.value && fix.accuracyM <= 65) {
                    val prevPt = lastPhoneSelfPt
                    if (prevPt == null || prevPt.distanceTo(pt) >= Keys.TRAIL_MIN_METERS) {
                        lastPhoneSelfPt = pt
                        viewModelScope.launch(Dispatchers.IO) {
                            FileStore.append(CarTrackingService.TRAIL_FILE, pt.toJson())
                            val uploaded = if (activeUid.isNotBlank()) {
                                fsRepo.appendTrailPoint("pt_${pt.t}", pt.lat, pt.lng, pt.spd, pt.t).isSuccess
                            } else {
                                false
                            }
                            if (!uploaded) {
                                FileStore.append(CarTrackingService.QUEUE_FILE, pt.toJson())
                            }
                        }
                        loadLocalTrail()
                    }
                }
            }
        }

        // Seed immediately from best recent high-precision lastKnownLocation
        val allProviders = runCatching { lm.allProviders }.getOrDefault(emptyList())
        val hasFused = Build.VERSION.SDK_INT >= 31 && VmLocationApi31.hasFusedProvider(allProviders)
        val hasGps = LocationManager.GPS_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val hasNet = LocationManager.NETWORK_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        val seedCandidates = buildList {
            if (hasGps) runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()?.let(::add)
            if (hasFused && Build.VERSION.SDK_INT >= 31) VmLocationApi31.getLastKnownFused(lm)?.let(::add)
            if (hasNet) runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()?.let(::add)
        }
        val bestLast = seedCandidates
            .filter { loc ->
                val ageSec = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000_000.0
                ageSec in 0.0..180.0 && loc.accuracy in 0.1f..160f
            }
            .minByOrNull { it.accuracy }
        if (bestLast != null) {
            handlePhoneLocation(bestLast, fromLiveStream = false)
        }

        fun makeListener() = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                handlePhoneLocation(loc, fromLiveStream = true)
            }
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        }

        val rawOnly = AppPrefs.gpsRaw.value
        lastPhoneRawGpsAt = System.currentTimeMillis()
        runCatching {
            if (hasGps) {
                runCatching {
                    lm.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_xtra_injection", null)
                    lm.sendExtraCommand(LocationManager.GPS_PROVIDER, "force_time_injection", null)
                }
                val l = makeListener()
                phoneSelfListeners.add(l)
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 350L, 0f, l, Looper.getMainLooper())
            }
            if (!rawOnly && hasFused && Build.VERSION.SDK_INT >= 31) {
                val l = makeListener()
                phoneSelfListeners.add(l)
                VmLocationApi31.requestFusedUpdates(app, lm, l)
            }
            if (!rawOnly && hasNet) {
                // Concurrent fallback arbitrated cleanly by phoneGpsStabilizer when inside tunnels/buildings
                val l = makeListener()
                phoneSelfListeners.add(l)
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 0f, l, Looper.getMainLooper())
            }
        }
        // Auto-recovery watchdog if phone GPS hardware stalls while riding inside a car
        phoneGpsWatchdogJob?.cancel()
        phoneGpsWatchdogJob = viewModelScope.launch {
            while (isActive && AppPrefs.mode.value == AppMode.PHONE) {
                delay(10_000L)
                if (System.currentTimeMillis() - lastPhoneRawGpsAt > 16_000L && hasLocationPermission()) {
                    lastPhoneRawGpsAt = System.currentTimeMillis()
                    withContext(Dispatchers.Main) {
                        val curListeners = phoneSelfListeners.toList()
                        curListeners.forEach { runCatching { lm.removeUpdates(it) } }
                        phoneSelfListeners.clear()
                        startPhoneSelfGps()
                    }
                    break
                }
            }
        }
    }

    private fun stopPhoneSelfGps() {
        phoneGpsWatchdogJob?.cancel()
        phoneGpsWatchdogJob = null
        stopPhoneCompass()
        phoneGpsStabilizer.reset()
        if (phoneSelfListeners.isEmpty()) return
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        phoneSelfListeners.forEach { l -> runCatching { lm?.removeUpdates(l) } }
        phoneSelfListeners.clear()
    }

    fun applyPairJson(raw: String, silent: Boolean = false): Boolean {
        return runCatching {
            val obj = JSONObject(raw)
            val id = obj.getString("id").trim()
            if (!Regex("^[a-zA-Z0-9_-]{1,64}$").matches(id)) {
                if (!silent) emitToast("رمز السيارة غير صالح")
                return false
            }
            val name = obj.optString("n", "سيارتي").trim().ifBlank { "سيارتي" }.take(40)
            val rawUid = obj.optString("uid", "").trim()
            val uid = if (rawUid.isNotEmpty()) {
                if (!Regex("^[a-zA-Z0-9_-]{1,128}$").matches(rawUid)) {
                    if (!silent) emitToast("معرّف الحساب في الرمز غير صالح")
                    return false
                }
                rawUid
            } else ""
            val rawDb = obj.optString("db", "").trim()
            val validatedDb = if (rawDb.isNotBlank()) {
                val checked = CloudClient.validateFirebaseRtdbBase(rawDb)
                if (checked == null) {
                    if (!silent) emitToast("رابط قاعدة البيانات في الرمز غير موثوق")
                    return false
                }
                checked
            } else {
                CloudClient.validateFirebaseRtdbBase(Keys.firebaseUrl)
            }
            val sanitizedPair = JSONObject().apply {
                put("id", id)
                put("n", name)
                if (uid.isNotBlank()) put("uid", uid)
                if (validatedDb != null) put("db", validatedDb)
            }.toString()
            AppPrefs.pairJson = sanitizedPair
            phoneCloud = if (validatedDb != null && Keys.isSet(validatedDb)) CloudClient(validatedDb, id) else null
            _phone.value = _phone.value.copy(paired = true, carId = id, pairedUid = uid, carName = name)
            phoneFirstCentered = false
            startMeshSightingObservers()
            startPhonePolling()
            if (AppPrefs.mode.value == AppMode.PHONE) startPhoneHybridTracking()
            if (!silent) emitToast("تم الربط بـ «$name» (نت + بلوتوث + شبكة سيارتي) ✅")
            true
        }.getOrElse {
            if (!silent) emitToast("الرمز غير صحيح")
            false
        }
    }

    private fun startPhonePolling() {
        phonePollJob?.cancel()
        phonePollJob = viewModelScope.launch {
            var tick = 0
            while (isActive) {
                pollRemoteCar()
                if (tick % 4 == 0) syncNow()
                tick++
                delay(5000L)
            }
        }
    }

    private suspend fun pollRemoteCar() {
        val d = phoneCloud?.getLast() ?: return
        val p = Pt.fromJson(d)
        val now = System.currentTimeMillis()
        val cur = _phone.value
        val btRecent = (now - cur.lastBtAt) < 15_000L
        if (cur.car != null && btRecent && cur.car.t > p.t) return
        val up = d.optLong("up", p.t)
        _phone.value = cur.copy(lastNetAt = now)
        updatePhoneCar(p, up, if (btRecent) "both" else "net")
    }

    private fun updatePhoneCar(
        p: Pt,
        up: Long,
        src: String,
        ignition: String = _phone.value.ignition,
        engineStartedAt: Long = _phone.value.engineStartedAt,
        motionAlertAt: Long = 0L
    ) {
        val cur = _phone.value
        val guardPt = cur.guard ?: AppPrefs.guardAnchor
        val armedAt = AppPrefs.guardArmedAt
        var nextAlarm = cur.alarm
        var nextReason = cur.alarmReason

        if (guardPt != null && AppPrefs.guardEnabled.value) {
            // 1. Detect ignition / car turned on while guard is armed
            if (ignition == "on" && engineStartedAt > armedAt && engineStartedAt > AppPrefs.lastHandledIgnitionAt) {
                AppPrefs.lastHandledIgnitionAt = engineStartedAt
                nextAlarm = true
                nextReason = "ignition"
                CarSecurityNotifier.notifyAlert(
                    context = getApplication(),
                    notifId = CarSecurityNotifier.NOTIF_ALARM_IGNITION,
                    title = "🔑 تنبيه! تم تشغيل ${cur.carName} الآن",
                    body = "تم تشغيل شاشة/كهرباء سيارتك أثناء تفعيل الحارس!",
                    spoken = "تنبيه عاجل، تم تشغيل سيارتك الآن"
                )
            }
            // 2. Detect unauthorized movement (> 35m or speed >= 6 km/h or parked motion alert)
            val distM = guardPt.distanceTo(p)
            val moved = distM >= PhoneGuardService.GUARD_MOVE_THRESHOLD_METERS ||
                (p.spd >= 6 && p.t > armedAt + 3_000L) ||
                (motionAlertAt > armedAt && motionAlertAt > AppPrefs.lastHandledMotionAt)
            if (moved) {
                nextAlarm = true
                nextReason = "movement"
                if (p.t > AppPrefs.lastHandledMotionAt + 15_000L) {
                    AppPrefs.lastHandledMotionAt = maxOf(p.t, motionAlertAt)
                    CarSecurityNotifier.notifyAlert(
                        context = getApplication(),
                        notifId = CarSecurityNotifier.NOTIF_ALARM_MOVEMENT,
                        title = "🚨 إنذار! ${cur.carName} تحركت الآن!",
                        body = "سيارتك تحركت ${distM.roundToInt()} متر عن موقفها (السرعة ${p.spd} كم/س)!",
                        spoken = "إنذار عاجل، سيارتك تحركت عن موقفها الآن"
                    )
                }
            }
        }

        _phone.value = cur.copy(
            car = p,
            up = up,
            source = src,
            guard = guardPt,
            alarm = nextAlarm,
            alarmReason = nextReason
        )
        drawPhoneCar()
        if (_followCarActive.value && AppPrefs.mode.value == AppMode.PHONE) {
            mapController.goTo(p.lat, p.lng, maxOf(16.2, mapController.camera.value.zoom.coerceAtMost(18.0)))
        }
    }

    private fun drawPhoneCar() {
        val st = _phone.value
        val car = st.car ?: return
        val fresh = System.currentTimeMillis() - st.up < 3 * 60 * 1000L
        val moving = fresh && car.spd > 3
        val color = when {
            st.stolenMode -> "#EF4444"
            st.source == "obd" -> "#06B6D4"
            st.source == "mesh" -> "#8B5CF6"
            st.source == "bt" || st.source == "both" -> "#3B82F6"
            moving -> "#22C55E"
            fresh -> "#F59E0B"
            else -> "#64748B"
        }
        val namePart = st.carName.ifBlank { "سيارتي" }
        val srcTag = when (st.source) {
            "obd" -> "OBD-II"
            "mesh" -> "شبكة سيارتي"
            else -> ""
        }
        val prefix = if (st.stolenMode) "🚨 " else ""
        val badgeText = buildString {
            append(prefix)
            append(namePart)
            if (srcTag.isNotBlank()) append(" • $srcTag")
            if (moving) append(" • ${car.spd} كم/س")
        }
        mapController.updateCar(car.lat, car.lng, color, hdg = car.hdg, moving = moving, label = badgeText)
    }

    fun unpairCar() {
        AppPrefs.pairJson = null
        AppPrefs.disarmGuard()
        PhoneGuardService.stop(getApplication())
        phonePollJob?.cancel()
        phoneCloud = null
        _phone.value = PhoneUiState(btAutoListening = _phone.value.btAutoListening)
        mapController.clearCar()
        emitToast("تم فك الربط — التطبيق يعمل الآن مستقل بالكامل على جوالك ✅")
    }

    fun togglePhoneGuard() {
        val cur = _phone.value
        if (cur.guard != null || AppPrefs.guardEnabled.value) {
            AppPrefs.disarmGuard()
            PhoneGuardService.stop(getApplication())
            _phone.value = cur.copy(guard = null, alarm = false, alarmReason = "")
            emitToast("تم إيقاف حارس السيارة")
        } else {
            val anchor = cur.car
            if (anchor == null) {
                emitToast("ننتظر استلام موقع السيارة أولاً لتفعيل الحارس")
                return
            }
            val now = System.currentTimeMillis()
            AppPrefs.armGuard(anchor.lat, anchor.lng, now)
            PhoneGuardService.start(getApplication())
            _phone.value = cur.copy(guard = anchor, alarm = false, alarmReason = "")
            emitToast("🛡️ تم تفعيل الحارس — سيصلك تنبيه فوري عند التشغيل أو الحركة حتى والشاشة مقفلة")
        }
    }

    fun dismissPhoneAlarm(disarmGuardToo: Boolean = false) {
        if (disarmGuardToo) {
            AppPrefs.disarmGuard()
            PhoneGuardService.stop(getApplication())
            _phone.value = _phone.value.copy(guard = null, alarm = false, alarmReason = "")
            emitToast("تم إيقاف الإنذار والحارس ✅")
        } else {
            _phone.value = _phone.value.copy(alarm = false, alarmReason = "")
        }
    }

    fun toggleBleScan() {
        val cur = _phone.value
        if (cur.btScanning) {
            ble.stopScan()
            btScanTimeoutJob?.cancel()
            _phone.value = cur.copy(btScanning = false)
            if (AppPrefs.mode.value == AppMode.PHONE) startPhoneHybridTracking()
            return
        }
        val err = startConfiguredMeshScan(lowLatency = true, showSignalToast = true)
        if (err != null) {
            emitToast(err)
            return
        }
        _phone.value = cur.copy(btScanning = true, btAutoListening = true)
        val hasTag = AppPrefs.pairedBleTag.value != null
        emitToast(
            if (hasTag) "📶 جاري البحث السريع عن بلوتوث السيارة وقطعة التتبع المخفية…"
            else "📶 جاري البحث السريع عن بلوتوث السيارة وشبكة سيارتي…"
        )
        btScanTimeoutJob?.cancel()
        btScanTimeoutJob = viewModelScope.launch {
            delay(30_000L)
            ble.stopScan()
            _phone.value = _phone.value.copy(btScanning = false)
            if (AppPrefs.mode.value == AppMode.PHONE) startPhoneHybridTracking()
        }
    }

    private fun boostBleForCarSearch() {
        if (!ble.isBluetoothReady()) return
        val err = startConfiguredMeshScan(lowLatency = true, showSignalToast = false)
        if (err == null) {
            _phone.value = _phone.value.copy(btScanning = true, btAutoListening = true)
            btScanTimeoutJob?.cancel()
            btScanTimeoutJob = viewModelScope.launch {
                delay(25_000L)
                _phone.value = _phone.value.copy(btScanning = false)
                if (AppPrefs.mode.value == AppMode.PHONE) {
                    // Drop gracefully back to continuous BALANCED foreground scan
                    startConfiguredMeshScan(lowLatency = false, showSignalToast = false)
                }
            }
        }
    }

    /**
     * Called on Activity ON_RESUME in Phone mode or when user taps «تحديث الآن»:
     * immediately fetches latest car state from Firestore server (bypassing stale cache)
     * and boosts local BLE scanning for fast (< 50m) proximity lock.
     */
    fun onAppResumed(isPhone: Boolean) {
        if (isPhone) {
            refreshCarLocationNow(silent = true)
        }
    }

    fun refreshCarLocationNow(silent: Boolean = false) {
        boostBleForCarSearch()
        viewModelScope.launch {
            var updated = false
            if (activeUid.isNotBlank()) {
                val res = withTimeoutOrNull(4_500L) { fsRepo.fetchCarStateOnce(serverFirst = true) }
                val doc = res?.getOrNull()
                if (doc != null && (doc.lat != 0.0 || doc.lng != 0.0)) {
                    val now = System.currentTimeMillis()
                    val up = doc.updatedAt?.toDate()?.time ?: doc.recordedAt
                    val parkedMap = doc.parkedLocation
                    val parkedLat = (parkedMap?.get("lat") as? Number)?.toDouble()
                    val parkedLng = (parkedMap?.get("lng") as? Number)?.toDouble()
                    val parkedAcc = (parkedMap?.get("acc") as? Number)?.toInt()
                    val useParked = doc.ignition == "off" && parkedLat != null && parkedLng != null
                    val finalLat = if (useParked) parkedLat!! else doc.lat
                    val finalLng = if (useParked) parkedLng!! else doc.lng
                    val finalAcc = if (useParked) (parkedAcc ?: doc.acc.toInt()) else doc.acc.toInt()
                    val p = Pt(finalLat, finalLng, doc.recordedAt, spd = doc.spd.toInt(), acc = finalAcc, hdg = doc.hdg.toInt())
                    lastFirestoreCarRecordedAt = doc.recordedAt
                    val cur = _phone.value
                    val btRecent = (now - cur.lastBtAt) < 12_000L
                    _phone.value = cur.copy(
                        paired = true,
                        carId = cur.carId.ifBlank { doc.id.ifEmpty { "primary" } },
                        carName = doc.carName.ifBlank { cur.carName },
                        ignition = doc.ignition,
                        engineStartedAt = doc.engineStartedAt,
                        parkedAt = doc.parkedAt,
                        lastNetAt = up.coerceAtLeast(cur.lastNetAt),
                        stolenMode = doc.stolenMode,
                        stolenActivatedAt = doc.stolenActivatedAt
                    )
                    updatePhoneCar(p, up.takeIf { it > 0L } ?: now, if (btRecent) "both" else "net", doc.ignition, doc.engineStartedAt, doc.motionAlertAt)
                    updated = true
                }
            }
            if (!updated && AppPrefs.traccarConfig.value.isConfigured) {
                updated = pollObdTrackerIfNeeded(force = true)
            }
            if (!updated) {
                pollRemoteCar()
            }
            if (!silent) {
                emitToast(if (updated) "✅ تم تحديث موقع السيارة الآن" else "📡 جاري البحث عبر البلوتوث والسحابة…")
            }
        }
    }

    fun findCar() {
        // Activate Car-Follow mode so phone self-GPS doesn't yank camera away from the car
        _followCarActive.value = true
        resumeFollowJob?.cancel()
        _followMode.value = FollowMode.FREE
        boostBleForCarSearch()

        val existing = _phone.value.car
        if (existing != null) {
            drawPhoneCar()
            mapController.goTo(existing.lat, existing.lng, 17.2)
            val userOrigin = currentUserOrigin()
            val distLabel = userOrigin?.let { (uLat, uLng) ->
                "على بعد ${GeoMath.fmtDist(GeoMath.meters(uLat, uLng, existing.lat, existing.lng))}"
            }.orEmpty()
            val st = _phone.value
            val btRssiVal = st.btRssi
            val btQual = if (btRssiVal != null && btRssiVal != 0 && (System.currentTimeMillis() - st.lastBtAt) < 20_000L) {
                " (${BleBeaconHelper.rssiQualityArabic(btRssiVal)})"
            } else ""
            val srcAr = when (st.source) {
                "obd" -> "قطعة OBD-II"
                "both" -> "شاشة السيارة + بلوتوث$btQual"
                "bt" -> if (_tagRadar.value.isExternalTag && _tagRadar.value.active) {
                    "قطعة التتبع$btQual"
                } else {
                    "بلوتوث مباشر$btQual"
                }
                "mesh" -> "شبكة سيارتي"
                else -> "شاشة السيارة"
            }
            emitToast("🚗 ${st.carName.ifBlank { "سيارتك" }} $distLabel • $srcAr".trim())
        }

        // Pull immediate live server update + OBD-II fallback + RTDB fallback in parallel
        viewModelScope.launch {
            var gotFreshScreen = false
            if (activeUid.isNotBlank()) {
                val res = withTimeoutOrNull(4_500L) { fsRepo.fetchCarStateOnce(serverFirst = true) }
                val doc = res?.getOrNull()
                if (doc != null && (doc.lat != 0.0 || doc.lng != 0.0)) {
                    val now = System.currentTimeMillis()
                    val up = doc.updatedAt?.toDate()?.time ?: doc.recordedAt
                    val isFresh = up > 0L && (now - up) <= 60_000L
                    val p = Pt(doc.lat, doc.lng, doc.recordedAt, spd = doc.spd.toInt(), acc = doc.acc.toInt(), hdg = doc.hdg.toInt())
                    lastFirestoreCarRecordedAt = doc.recordedAt
                    val cur = _phone.value
                    val btRecent = (now - cur.lastBtAt) < 12_000L
                    _phone.value = cur.copy(
                        paired = true,
                        carName = doc.carName.ifBlank { cur.carName },
                        ignition = doc.ignition,
                        lastNetAt = if (isFresh) now else up,
                        stolenMode = doc.stolenMode,
                        stolenActivatedAt = doc.stolenActivatedAt
                    )
                    if (isFresh || !AppPrefs.traccarConfig.value.isConfigured) {
                        gotFreshScreen = isFresh
                        updatePhoneCar(p, now, if (btRecent) "both" else "net", doc.ignition, doc.engineStartedAt, doc.motionAlertAt)
                        mapController.goTo(p.lat, p.lng, 17.2)
                        if (existing == null) {
                            emitToast("🚗 تم تحديد موقع ${doc.carName.ifBlank { "سيارتك" }} (شاشة السيارة) ✅")
                        }
                        if (isFresh) return@launch
                    }
                }
            }
            if (!gotFreshScreen && AppPrefs.traccarConfig.value.isConfigured) {
                val obdOk = pollObdTrackerIfNeeded(force = true)
                if (obdOk) {
                    _phone.value.car?.let { mapController.goTo(it.lat, it.lng, 17.2) }
                    return@launch
                }
            }
            pollRemoteCar()
            if (_phone.value.car == null) {
                val tag = AppPrefs.pairedBleTag.value
                emitToast(
                    if (tag != null) "📡 جاري البحث عبر قطعة التتبع (${tag.name}) والبلوتوث — اقترب من السيارة لتفعيل رادار القرب"
                    else "📶 جاري البحث بالبلوتوث والنت — تأكد أن شاشة السيارة تعمل وبنفس الحساب أو مربوطة بالرمز"
                )
            }
        }
    }

    // ---- Sync Places & Trips Across Both Devices ----
    fun syncNow(showSuccess: Boolean = false) {
        viewModelScope.launch {
            if (showSuccess && activeUid.isNotBlank()) {
                emitToast("☁️ جاري مزامنة الأماكن والرحلات…")
            }
            val c = activeCloud()
            if (c != null) {
                val changed = AppPrefs.syncPinsAndLook(c)
                if (changed) redrawOverlays()
            }
            if (activeUid.isNotBlank()) {
                var allOk = true
                // 0. Ensure live Firestore observers are attached for the signed-in account
                if (observedUid != activeUid) {
                    observedUid = activeUid
                    startFirestoreObservers()
                }
                // 1. Flush pending deletions first so deleted pins don't reappear from cloud
                deletedLocalPinIds.toList().forEach { delId ->
                    val r = fsRepo.deletePin(delId)
                    if (r.isSuccess) deletedLocalPinIds.remove(delId)
                }
                // 2. Push local pins in fast parallel batches (idempotent existence-checked upsert)
                AppPrefs.pins.value.chunked(10).forEach { batch ->
                    val results = coroutineScope {
                        batch.map { p ->
                            async { p.id to fsRepo.createPin(p.id, p.name, p.icon, p.lat, p.lng, p.t) }
                        }.awaitAll()
                    }
                    results.forEach { (id, r) ->
                        if (r.isSuccess) pendingLocalPinIds.remove(id) else allOk = false
                    }
                }
                // 3. Flush queued offline trail points in parallel batches (already-existing points succeed cleanly)
                val queued = withContext(Dispatchers.IO) { FileStore.readAll(CarTrackingService.QUEUE_FILE) }
                if (queued.isNotEmpty()) {
                    val remaining = mutableListOf<JSONObject>()
                    val toProcess = queued.take(150)
                    toProcess.chunked(15).forEach { batch ->
                        val results = coroutineScope {
                            batch.map { row ->
                                async {
                                    val pt = Pt.fromJson(row)
                                    row to fsRepo.appendTrailPoint("pt_${pt.t}", pt.lat, pt.lng, pt.spd, pt.t)
                                }
                            }.awaitAll()
                        }
                        results.forEach { (row, r) ->
                            if (r.isFailure) {
                                remaining.add(row)
                                allOk = false
                            }
                        }
                    }
                    remaining.addAll(queued.drop(toProcess.size))
                    if (remaining.size != queued.size) {
                        withContext(Dispatchers.IO) {
                            FileStore.writeAll(CarTrackingService.QUEUE_FILE, remaining)
                        }
                    }
                }
                // 4. Flush any offline community mesh sightings collected while driving
                flushMeshQueue()
                // 5. Sync look settings
                val res = fsRepo.upsertLookSettings(AppPrefs.carIcon.value, AppPrefs.ui.value)
                if (res.isFailure) allOk = false
                loadLocalTrail()
                if (showSuccess) {
                    val pinCount = AppPrefs.pins.value.size
                    val tripCount = _trips.value.size
                    emitToast(
                        if (allOk) "تمت مزامنة الأماكن ($pinCount) والرحلات ($tripCount) بين الجهازين ✅"
                        else "تعذّرت مزامنة بعض البيانات — تأكد من استقرار الإنترنت (تم حفظها محلياً)"
                    )
                }
            } else if (showSuccess) {
                emitToast("سجّل الدخول بحساب Google للمزامنة بين الجهازين")
            }
        }
    }

    fun pushLookToCloud() {
        viewModelScope.launch {
            if (activeUid.isNotBlank()) {
                fsRepo.upsertLookSettings(AppPrefs.carIcon.value, AppPrefs.ui.value)
            }
            AppPrefs.pushLook(activeCloud())
        }
    }

    fun addPin(
        name: String,
        lat: Double,
        lng: Double,
        icon: String,
        category: String = "",
        notes: String = ""
    ) {
        val pin = AppPrefs.addPin(name, lat, lng, icon, category = category, notes = notes)
        pendingLocalPinIds.add(pin.id)
        deletedLocalPinIds.remove(pin.id)
        MapStyleEngine.setOverlay("pins", true)
        mapController.updatePins(AppPrefs.pins.value)
        viewModelScope.launch {
            if (activeUid.isNotBlank()) {
                val res = fsRepo.createPin(pin.id, pin.name, pin.icon, pin.lat, pin.lng, pin.t)
                if (res.isSuccess) pendingLocalPinIds.remove(pin.id)
            }
            AppPrefs.syncPinsAndLook(activeCloud())
        }
        emitToast("انحفظ «${pin.name}» وتحدّث على الخريطة ✅")
        refreshCommuteEstimates(force = true)
    }

    fun updatePin(
        id: String,
        name: String,
        icon: String,
        category: String,
        notes: String
    ) {
        val updated = AppPrefs.updatePin(id, name, icon, category, notes) ?: return
        mapController.updatePins(AppPrefs.pins.value)
        if (_selectedPin.value?.id == id) {
            _selectedPin.value = updated
        }
        viewModelScope.launch {
            if (activeUid.isNotBlank()) {
                fsRepo.updatePin(updated.id, updated.name, updated.icon)
            }
            AppPrefs.syncPinsAndLook(activeCloud())
        }
        emitToast("تم حفظ تعديلات «${updated.name}» ✅")
        refreshCommuteEstimates(force = true)
    }

    fun updatePinIcon(id: String, icon: String) {
        AppPrefs.updatePinIcon(id, icon)
        mapController.updatePins(AppPrefs.pins.value)
        AppPrefs.pins.value.firstOrNull { it.id == id }?.let { updated ->
            if (_selectedPin.value?.id == id) _selectedPin.value = updated
        }
        viewModelScope.launch {
            if (activeUid.isNotBlank()) {
                fsRepo.updatePinIcon(id, icon)
            }
            AppPrefs.syncPinsAndLook(activeCloud())
        }
        refreshCommuteEstimates(force = true)
    }

    fun removePin(id: String) {
        deletedLocalPinIds.add(id)
        pendingLocalPinIds.remove(id)
        if (_selectedPin.value?.id == id) {
            _selectedPin.value = null
        }
        AppPrefs.removePin(id)
        mapController.updatePins(AppPrefs.pins.value)
        viewModelScope.launch {
            if (activeUid.isNotBlank()) {
                fsRepo.deletePin(id)
            }
            AppPrefs.syncPinsAndLook(activeCloud())
        }
        emitToast("تم حذف المكان المحفوظ ✅")
        refreshCommuteEstimates(force = true)
    }

    // ---- Favorite Home / Work Shortcuts & Smart Time-Aware Commute ETA ----
    fun findHomePin(pins: List<Pin> = AppPrefs.pins.value): Pin? {
        return pins.firstOrNull { it.icon.equals("home", ignoreCase = true) }
            ?: pins.firstOrNull { p ->
                val n = p.name.lowercase(Locale.ROOT)
                n.contains("البيت") || n.contains("بيتي") || n.contains("المنزل") ||
                    n.contains("منزلي") || n == "بيت" || n.contains("home")
            }
    }

    fun findWorkPin(pins: List<Pin> = AppPrefs.pins.value): Pin? {
        return pins.firstOrNull { it.icon.equals("work", ignoreCase = true) }
            ?: pins.firstOrNull { p ->
                val n = p.name.lowercase(Locale.ROOT)
                n.contains("العمل") || n.contains("عملي") || n.contains("الدوام") ||
                    n.contains("دوامي") || n.contains("المكتب") || n.contains("work") || n.contains("office")
            }
    }

    fun saveHomeOrWorkPin(kind: String, lat: Double, lng: Double) {
        val isHome = kind.equals("home", ignoreCase = true)
        val icon = if (isHome) "home" else "work"
        val label = if (isHome) "البيت" else "العمل"
        val existing = if (isHome) findHomePin() else findWorkPin()
        if (existing != null) {
            removePin(existing.id)
        }
        smartCommuteDismissedAt = 0L
        addPin(name = label, lat = lat, lng = lng, icon = icon)
    }

    fun searchSavedPins(rawQuery: String, origin: Pair<Double, Double>?): List<Place> {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return emptyList()
        val pins = AppPrefs.pins.value
        if (pins.isEmpty()) return emptyList()
        val homeId = findHomePin(pins)?.id
        val workId = findWorkPin(pins)?.id

        val wantsHome = q.contains("بيت") || q.contains("منزل") || q.contains("home")
        val wantsWork = q.contains("عمل") || q.contains("دوام") || q.contains("مكتب") || q.contains("work")

        return pins.filter { p ->
            val n = p.name.lowercase(Locale.ROOT)
            n.contains(q) ||
                (wantsHome && p.id == homeId) ||
                (wantsWork && p.id == workId)
        }.map { p ->
            val emoji = when {
                p.id == homeId || p.icon.equals("home", true) -> "🏠"
                p.id == workId || p.icon.equals("work", true) -> "💼"
                p.icon.equals("camp", true) -> "⛺"
                p.icon.equals("fuel", true) -> "⛽"
                p.icon.equals("water", true) -> "💧"
                else -> "⭐"
            }
            val dist = origin?.let { GeoMath.meters(it.first, it.second, p.lat, p.lng) }
            Place(
                name = p.name,
                sub = "⭐ مكانك المحفوظ",
                lat = p.lat,
                lng = p.lng,
                dist = dist,
                icon = emoji,
                categoryLabel = "محفوظ"
            )
        }.sortedBy { it.dist ?: Double.MAX_VALUE }
    }

    fun dismissSmartCommute() {
        smartCommuteDismissedAt = System.currentTimeMillis()
        _smartCommute.value = null
    }

    fun refreshCommuteEstimates(force: Boolean = false) {
        val homePin = findHomePin()
        val workPin = findWorkPin()
        if (homePin == null && workPin == null) {
            _commuteEstimates.value = emptyMap()
            _smartCommute.value = null
            return
        }
        val origin = currentUserOrigin() ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastCommuteRefreshAt < 180_000L && _commuteEstimates.value.isNotEmpty()) {
            updateSmartCommuteCard(_commuteEstimates.value)
            return
        }
        lastCommuteRefreshAt = now
        commuteRefreshJob?.cancel()
        commuteRefreshJob = viewModelScope.launch {
            val hazards = _roadHazards.value
            val out = LinkedHashMap<String, CommuteEstimate>()
            listOfNotNull(
                homePin?.let { Triple("home", "إلى البيت", it) },
                workPin?.let { Triple("work", "إلى العمل", it) }
            ).forEach { (kind, title, pin) ->
                val straightDist = GeoMath.meters(origin.first, origin.second, pin.lat, pin.lng)
                if (straightDist > 250.0) {
                    val route = runCatching {
                        GeoAndRouting.routeAlternatives(
                            waypoints = listOf(origin, pin.lat to pin.lng),
                            preference = RoutePreference.FASTEST,
                            activeHazards = hazards
                        ).firstOrNull()
                    }.getOrNull()
                    if (route != null) {
                        out[kind] = CommuteEstimate(
                            kind = kind,
                            title = title,
                            pin = pin,
                            durationSeconds = route.duration,
                            distanceMeters = route.distance,
                            trafficDelaySeconds = route.trafficDelaySeconds,
                            severity = route.overallTrafficSeverity,
                            trafficSource = route.trafficSource
                        )
                    }
                }
            }
            _commuteEstimates.value = out
            updateSmartCommuteCard(out)
        }
    }

    private fun updateSmartCommuteCard(estimates: Map<String, CommuteEstimate>) {
        val now = System.currentTimeMillis()
        if (now - smartCommuteDismissedAt < 3L * 3600_000L) {
            _smartCommute.value = null
            return
        }
        val cal = Calendar.getInstance()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val isWorkday = dow in Calendar.SUNDAY..Calendar.THURSDAY
        val isMorning = isWorkday && mins in (5 * 60 + 30)..(11 * 60 + 30)

        val preferred = if (isMorning) {
            estimates["work"] ?: estimates["home"]
        } else {
            estimates["home"] ?: estimates["work"]
        }
        _smartCommute.value = preferred?.takeIf { it.distanceMeters > 350.0 }
    }

    private var userImportedCustomDesertPack: Boolean = false
    private var lastDrawnStyleKey: String = ""

    // ---- Map Overlays & Idle Refresh ----
    fun redrawOverlays() {
        val cfg = MapStyleEngine.config.value
        val mode = AppPrefs.mode.value
        val styleSwitched = lastDrawnStyleKey.isNotEmpty() && lastDrawnStyleKey != cfg.styleKey
        lastDrawnStyleKey = cfg.styleKey
        viewModelScope.launch {
            val preview = _previewTrip.value
            if (preview != null) {
                mapController.updateTrail(preview.pts, color = "#10B981")
                mapController.updateStart(preview.pts.firstOrNull())
                preview.pts.lastOrNull()?.let { mapController.updatePicked(it.lat, it.lng) }
            } else if (mode == AppMode.CAR) {
                loadLocalTrail()
                CarTrackingService.status.value.pos?.let {
                    mapController.updateCar(it.lat, it.lng, "#2563EB", hdg = it.hdg, moving = it.spd >= 3)
                }
                if (_backMode.value) mapController.updateStart(_tripStart.value)
            } else if (mode == AppMode.PHONE) {
                if (cfg.has("trail") && (trailRecording.value || _backMode.value)) {
                    mapController.updateTrail(_trail.value, color = "#F97316")
                } else {
                    mapController.updateTrail(emptyList())
                }
                drawPhoneCar()
            }
            mapController.updatePins(if (cfg.has("pins")) AppPrefs.pins.value else emptyList())
            mapController.updateHazards(if (cfg.has("hazards")) _roadHazards.value else emptyList(), _convoy.value.code)
            mapController.updateTracks(cfg.has("tracks"))
            _userPos.value?.let { pushPhoneMarkerToMap(it.lat, it.lng, it.hdg) }
                ?: lastFreshUserLoc?.let { pushPhoneMarkerToMap(it.latitude, it.longitude, -1) }
            // Run heavy overlays concurrently so toggling one layer never waits on another
            if (cfg.has("names")) launch {
                refreshNames(fetch = false)
                val customCount = OsmNamesRepo.customPackCount()
                if (styleSwitched && userImportedCustomDesertPack && customCount > 0) {
                    emitToast("🏜️ تم تحميل $customCount معلم بري")
                }
            }
            else mapController.updateNames(emptyList(), cfg.isDarkBase, cfg.themeId)
            if (cfg.has("towers")) launch { refreshTowers() }
            else {
                lastRenderedTowers = emptyList()
                _selectedTower.value = null
                _nearestTower.value = null
                mapController.updateTowers(emptyList())
                mapController.updateTowerFocus(null, null, null, showGuideLine = false)
            }
            if (cfg.has("nolabels")) {
                mapController.updateMajorPois(emptyList())
                mapController.updateLivePois(emptyList(), cfg.isDarkBase)
            } else {
                launch { refreshMajor(fetch = false) }
                launch { refreshLivePois(fetch = false) }
            }
        }
    }

    fun onMapIdle() {
        idleJob?.cancel()
        idleJob = viewModelScope.launch {
            delay(250L)
            val cfg = MapStyleEngine.config.value
            if (cfg.has("names")) {
                launch {
                    val msg = refreshNames(fetch = true)
                    if (msg != null && msg != lastMsg) {
                        lastMsg = msg
                        emitToast(msg)
                    }
                }
            }
            if (cfg.has("towers")) launch { refreshTowers() }
            if (!cfg.has("nolabels")) {
                launch { refreshMajor(fetch = true) }
                launch { refreshLivePois(fetch = true) }
            }
        }
    }

    fun setTowerOperatorFilter(net: Int) {
        if (_towerOperatorFilter.value == net) return
        _towerOperatorFilter.value = net
        AppPrefs.setTowerOperatorFilter(net)
        // If currently selected tower doesn't match the new carrier filter, clear it cleanly
        val sel = _selectedTower.value
        if (sel != null && net != 0 && ((net > 0 && sel.net != net) || (net == -1 && sel.net in setOf(1, 3, 4)))) {
            _selectedTower.value = null
        }
        viewModelScope.launch {
            if (!MapStyleEngine.config.value.has("towers")) {
                MapStyleEngine.setOverlay("towers", true)
            }
            refreshTowers(fetchRemote = false)
            refreshTowers(fetchRemote = true)
        }
    }

    fun selectTower(tower: Tower?) {
        _selectedTower.value = tower
        syncTowerFocusOnMap()
    }

    private fun syncTowerFocusOnMap() {
        val cfg = MapStyleEngine.config.value
        if (!cfg.has("towers")) {
            mapController.updateTowerFocus(null, null, null, showGuideLine = false)
            return
        }
        val origin = currentUserOrigin()
        val isDesert = AppPrefs.drivingEnvMode.value == com.example.sayarati.model.DrivingEnvMode.DESERT
        val live = liveCellStatus.value
        val weakSignal = !live.active || live.dbm <= -108
        val showGuide = _selectedTower.value != null || isDesert || weakSignal
        mapController.updateTowerFocus(
            selectedTower = _selectedTower.value,
            nearestTower = _nearestTower.value,
            userOrigin = origin,
            showGuideLine = showGuide
        )
    }

    private suspend fun updateNearestTowerFromCache(opFilter: Int) {
        val origin = currentUserOrigin()
        _nearestTower.value = origin?.let { (uLat, uLng) ->
            TowersRepo.nearestCached(uLat, uLng, opFilter)
        }
    }

    private suspend fun refreshTowers(fetchRemote: Boolean = true) {
        val cam = mapController.camera.value
        val opFilter = _towerOperatorFilter.value
        val bounds = mapController.visibleBounds()
        if (bounds != null) {
            val s = bounds.latitudeSouth
            val w = bounds.longitudeWest
            val n = bounds.latitudeNorth
            val e = bounds.longitudeEast
            // 1. Instant 0ms draw from local cache across full visible viewport
            val cached = TowersRepo.inBounds(s, w, n, e, cam.lat, cam.lng, opFilter, limit = 550, fetchRemote = false)
            lastRenderedTowers = cached
            updateNearestTowerFromCache(opFilter)
            mapController.updateTowers(cached)
            syncTowerFocusOnMap()
            if (fetchRemote) {
                val fresh = TowersRepo.inBounds(s, w, n, e, cam.lat, cam.lng, opFilter, limit = 550, fetchRemote = true)
                lastRenderedTowers = fresh
                updateNearestTowerFromCache(opFilter)
                mapController.updateTowers(fresh)
                syncTowerFocusOnMap()
            }
        } else {
            val radiusKm = when {
                cam.zoom < 8.5 -> 90.0
                cam.zoom < 10.5 -> 50.0
                else -> 30.0
            }
            val cached = TowersRepo.around(cam.lat, cam.lng, radiusKm, opFilter, limit = 500, fetchRemote = false)
            lastRenderedTowers = cached
            updateNearestTowerFromCache(opFilter)
            mapController.updateTowers(cached)
            syncTowerFocusOnMap()
            if (fetchRemote) {
                val fresh = TowersRepo.around(cam.lat, cam.lng, radiusKm, opFilter, limit = 500, fetchRemote = true)
                lastRenderedTowers = fresh
                updateNearestTowerFromCache(opFilter)
                mapController.updateTowers(fresh)
                syncTowerFocusOnMap()
            }
        }
        _towersMetaRev.value++
    }

    fun refreshTowersNow() {
        if (_towersSyncing.value) return
        viewModelScope.launch {
            _towersSyncing.value = true
            MapStyleEngine.setOverlay("towers", true)
            // Instant local draw first at 0ms
            refreshTowers(fetchRemote = false)
            emitToast("📡 جاري جلب أحدث أبراج الاتصالات (STC / موبايلي / زين)…")
            try {
                val cam = mapController.camera.value
                val (_, msg) = TowersRepo.forceRefreshAround(cam.lat, cam.lng, getApplication())
                // Draw fresh towers straight from updated local store (no redundant second network pass!)
                refreshTowers(fetchRemote = false)
                _towersMetaRev.value++
                emitToast(msg)
            } finally {
                _towersSyncing.value = false
            }
        }
    }

    /** Pre-fetches & persists Arabic desert names for an offline downloaded region so they stay 100% offline. */
    fun prefetchDesertNamesForBounds(bounds: LatLngBounds) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                OsmNamesRepo.ensure(
                    bounds.latitudeSouth,
                    bounds.longitudeWest,
                    bounds.latitudeNorth,
                    bounds.longitudeEast
                )
            }
            withContext(Dispatchers.Main) {
                if (MapStyleEngine.config.value.has("names")) {
                    refreshNames(fetch = false)
                }
            }
        }
    }

    suspend fun refreshNames(fetch: Boolean): String? {
        val cam = mapController.camera.value
        val zoom = cam.zoom
        val cfg = MapStyleEngine.config.value
        val dark = cfg.isDarkBase
        val bounds = mapController.visibleBounds()
        val s: Double; val w: Double; val n: Double; val e: Double
        if (bounds != null && bounds.latitudeNorth > bounds.latitudeSouth && bounds.longitudeEast > bounds.longitudeWest) {
            s = bounds.latitudeSouth; w = bounds.longitudeWest
            n = bounds.latitudeNorth; e = bounds.longitudeEast
        } else {
            // Fallback viewport around current camera so desert names ALWAYS render immediately after style load
            val span = (360.0 / Math.pow(2.0, zoom.coerceIn(4.0, 16.0))).coerceIn(0.05, 8.0)
            s = cam.lat - span; n = cam.lat + span
            w = cam.lng - span; e = cam.lng + span
        }
        val cap = when {
            zoom < 7.0 -> 450
            zoom < 10.0 -> 700
            else -> 950
        }
        val hiddenCats = AppPrefs.hiddenDesertCategories.value
        // Always draw bundled 10,600+ offline Saudi desert names immediately across all zooms
        val preList = OsmNamesRepo.inBounds(s, w, n, e, zoom = zoom, limit = cap, hiddenGroups = hiddenCats)
        mapController.updateNames(preList, darkBase = dark, themeId = cfg.themeId)
        if (!fetch || zoom < 8.5) return null
        val msg = OsmNamesRepo.ensure(s, w, n, e)
        if (msg != null) {
            val updated = OsmNamesRepo.inBounds(s, w, n, e, zoom = zoom, limit = cap, hiddenGroups = AppPrefs.hiddenDesertCategories.value)
            mapController.updateNames(updated, darkBase = dark, themeId = cfg.themeId)
        }
        return msg
    }

    private suspend fun refreshMajor(fetch: Boolean) {
        val zoom = mapController.camera.value.zoom
        if (zoom < 8.0 || zoom > 12.6) return
        val bounds = mapController.visibleBounds() ?: return
        val s = bounds.latitudeSouth; val w = bounds.longitudeWest
        val n = bounds.latitudeNorth; val e = bounds.longitudeEast
        if (fetch) MajorPoisRepo.ensure(s, w, n, e)
        mapController.updateMajorPois(MajorPoisRepo.inBounds(s, w, n, e))
    }

    /** Renders nearby groceries, pharmacies, fuel stations, mosques & restaurants at zoom >= 14.5 with local cache. */
    private suspend fun refreshLivePois(fetch: Boolean) {
        val cam = mapController.camera.value
        val cfg = MapStyleEngine.config.value
        if (cam.zoom < 14.5 || cfg.has("nolabels")) {
            mapController.updateLivePois(emptyList(), darkBase = cfg.isDarkBase)
            return
        }
        val bounds = mapController.visibleBounds() ?: return
        val s = bounds.latitudeSouth; val w = bounds.longitudeWest
        val n = bounds.latitudeNorth; val e = bounds.longitudeEast
        // Instant 0ms draw from disk/memory cache
        val cached = LiveServicesRepo.inBounds(s, w, n, e, limit = 130)
        mapController.updateLivePois(cached, darkBase = cfg.isDarkBase)
        if (!fetch) return
        val added = LiveServicesRepo.ensure(s, w, n, e)
        if (added > 0) {
            val fresh = LiveServicesRepo.inBounds(s, w, n, e, limit = 130)
            mapController.updateLivePois(fresh, darkBase = cfg.isDarkBase)
        }
    }

    /** Immediately reloads desert names on the map after importing or clearing a custom GPX/KML/GeoJSON/CSV pack. */
    fun refreshDesertNamesAfterImport() {
        userImportedCustomDesertPack = OsmNamesRepo.customPackCount() > 0
        viewModelScope.launch {
            if (!MapStyleEngine.config.value.has("names")) {
                MapStyleEngine.setOverlay("names", true)
            }
            refreshNames(fetch = false)
        }
    }

    /** Shows or hides a desert landmark category (wadi, jabal, fayad, nafud, water, hijra) and updates the map live. */
    fun setDesertCategoryVisible(groupId: String, visible: Boolean) {
        AppPrefs.setDesertCategoryVisible(groupId, visible)
        viewModelScope.launch {
            if (MapStyleEngine.config.value.has("names")) {
                refreshNames(fetch = false)
            }
        }
    }

    fun downloadTowers() {
        viewModelScope.launch {
            emitToast("جاري تنزيل قاعدة أبراج OpenCelliD الكاملة… ممكن ياخذ دقيقة")
            val r = TowersRepo.download()
            emitToast(r)
            _towersMetaRev.value++
            if (TowersRepo.isDownloaded()) {
                MapStyleEngine.setOverlay("towers", true)
                refreshTowers(fetchRemote = false)
            }
        }
    }

    fun findNearestTower() {
        viewModelScope.launch {
            val pos = currentUserOrigin()
            if (pos == null) {
                emitToast("ننتظر إشارة الـ GPS")
                return@launch
            }
            MapStyleEngine.setOverlay("towers", true)
            // 1. Instant 0ms local lookup so tapping the tower icon reacts immediately
            val cachedBest = TowersRepo.nearestCached(pos.first, pos.second, _towerOperatorFilter.value)
            if (cachedBest != null) {
                val d = GeoMath.meters(pos.first, pos.second, cachedBest.lat, cachedBest.lng)
                val b = GeoMath.bearing(pos.first, pos.second, cachedBest.lat, cachedBest.lng)
                _nearestTower.value = cachedBest
                _selectedTower.value = cachedBest
                clearIdentify()
                _selectedHazard.value = null
                pauseFollow()
                mapController.goTo(cachedBest.lat, cachedBest.lng, 13.5)
                refreshTowers(fetchRemote = false)
                syncTowerFocusOnMap()
                emitToast("📡 أقرب برج: ${cachedBest.displayLabel} — ${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}")
            } else {
                emitToast("📡 جاري البحث السريع عن أقرب برج اتصال…")
            }
            // 2. Refresh live sources in background (capped at 4s) and update if a closer tower is discovered
            val freshBest = TowersRepo.nearest(pos.first, pos.second, _towerOperatorFilter.value, getApplication())
            refreshTowers(fetchRemote = false)
            if (freshBest == null && cachedBest == null) {
                emitToast("ما فيه أبراج معروفة قريبة في هذي المنطقة")
                return@launch
            }
            if (freshBest != null && (cachedBest == null ||
                    GeoMath.meters(pos.first, pos.second, freshBest.lat, freshBest.lng) + 50.0 <
                    GeoMath.meters(pos.first, pos.second, cachedBest.lat, cachedBest.lng))
            ) {
                val d = GeoMath.meters(pos.first, pos.second, freshBest.lat, freshBest.lng)
                val b = GeoMath.bearing(pos.first, pos.second, freshBest.lat, freshBest.lng)
                _nearestTower.value = freshBest
                _selectedTower.value = freshBest
                pauseFollow()
                mapController.goTo(freshBest.lat, freshBest.lng, 13.5)
                syncTowerFocusOnMap()
                emitToast("📡 أقرب برج محدّث: ${freshBest.displayLabel} — ${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}")
            }
        }
    }

    // ---- Follow Camera ----
    fun pauseFollow() {
        _followCarActive.value = false
        if (_followMode.value == FollowMode.FREE) return
        _followMode.value = FollowMode.FREE
        resumeFollowJob?.cancel()
        if (_nav.value.active) {
            resumeFollowJob = viewModelScope.launch {
                delay(12_000L)
                if (_nav.value.active) engageFollow()
            }
        }
    }

    fun engageFollow() {
        _followCarActive.value = false
        resumeFollowJob?.cancel()
        mapController.clearManualZoomOverride()
        if (_followMode.value == FollowMode.FREE) {
            _followMode.value = lastActiveFollow
        }
    }

    fun toggleNavigation3d() {
        val enabled = mapController.toggle3d()
        if (enabled && _nav.value.active && _followMode.value != FollowMode.HEADING) {
            lastActiveFollow = FollowMode.HEADING
            AppPrefs.followModeIndex = FollowMode.HEADING.ordinal
            _followMode.value = FollowMode.HEADING
        }
        emitToast(if (enabled) "🧭 تم تفعيل وضع 3D ثلاثي الأبعاد" else "🗺️ تم التحويل للوضع العادي 2D")
    }

    fun toggleNightRoadDimmer() {
        val next = !AppPrefs.nightRoadDimmer.value
        AppPrefs.setNightRoadDimmer(next)
        emitToast(if (next) "🌙 تم تفعيل وضع تعتيم السفر الليلي" else "☀️ تم إيقاف التعتيم الليلي")
    }

    /**
     * Exports the active or latest recorded desert trail (plus saved camp spot if any) to GPX 1.1
     * and opens the Android share sheet for offline convoy sharing.
     */
    fun shareCurrentTrailAsGpx(context: android.content.Context, trailName: String = "مسار كشتة آمن") {
        val pts = when {
            _previewTrip.value != null && _previewTrip.value!!.pts.size >= 2 -> _previewTrip.value!!.pts
            _trail.value.size >= 2 -> _trail.value
            localAllTrailPts.size >= 2 -> localAllTrailPts.takeLast(600)
            else -> emptyList()
        }
        if (pts.size < 2) {
            emitToast("سجّل مساراً أولاً أو افتح رحلة سابقة لتصديرها كملف GPX")
            return
        }
        val camp = _convoy.value.campSpot ?: AppPrefs.savedCampSpot.value
        val res = com.example.sayarati.data.GpxTrailCodec.writeAndShareGpx(
            context = context,
            trailName = trailName,
            points = pts,
            campSpot = camp
        )
        if (res.isSuccess) {
            emitToast("📤 تم تجهيز ملف GPX (${pts.size} نقطة) للمشاركة مع القافلة بدون إنترنت ✅")
        } else {
            emitToast("تعذّر تصدير ملف GPX: ${res.exceptionOrNull()?.message ?: "خطأ غير متوقع"}")
        }
    }

    /**
     * Imports a shared GPX desert trail AND/OR multi-waypoint desert landmark pack offline:
     * - Draws tracks in high-contrast emerald on the map and fits camera bounds.
     * - Imports camp pin if marked as CAMP.
     * - Persists all desert `<wpt>` landmarks into OsmNamesRepo so they render with Rahhal/Sayyari
     *   category colors and appear immediately in closest-first offline search.
     */
    fun importGpxTrailFromXml(xml: String): Int {
        val parsed = com.example.sayarati.data.GpxTrailCodec.parseGpx(xml)
        val nonCampWaypoints = parsed.waypoints.filterNot { it.type.equals("CAMP", ignoreCase = true) }
        var addedLandmarks = 0
        if (nonCampWaypoints.isNotEmpty()) {
            val res = com.example.sayarati.data.DesertGuideEngine.importDesertPackText(xml, "imported.gpx")
            addedLandmarks = res.importedCount
            refreshDesertNamesAfterImport()
            if (parsed.points.size < 2) {
                emitToast(res.message)
                return addedLandmarks
            }
        }
        if (parsed.points.size < 2) {
            emitToast("ملف GPX لا يحتوي على مسار أو معالم صالحة")
            return 0
        }
        val pts = parsed.points
        _trail.value = pts
        mapController.updateTrail(pts, color = "#10B981")
        parsed.campSpot?.let { camp ->
            AppPrefs.setSavedCampSpot(camp)
            _convoy.value = _convoy.value.copy(campSpot = camp)
            refreshConvoyMapPins()
        }
        val boundsPts = pts.map { it.lat to it.lng }
        mapController.fitConvoyPoints(boundsPts)
        val campSuffix = if (parsed.campSpot != null) " + موقع المخيم ⛺" else ""
        val wptSuffix = if (addedLandmarks > 0) " + $addedLandmarks معلم بري 🏜️" else ""
        emitToast("📥 تم تحميل المسار الآمن «${parsed.name}» (${pts.size} نقطة$campSuffix$wptSuffix) — جاهز للمتابعة بدون إنترنت ✅")
        return pts.size
    }

    fun cycleFollow() {
        _followCarActive.value = false
        resumeFollowJob?.cancel()
        mapController.clearManualZoomOverride()
        if (_followMode.value == FollowMode.FREE) {
            engageFollow()
            locateMe()
            emitToast("✅ ${_followMode.value.label}")
            return
        }
        val next = when (_followMode.value) {
            FollowMode.FIXED -> FollowMode.AUTO
            FollowMode.AUTO -> FollowMode.HEADING
            FollowMode.HEADING -> FollowMode.FREE
            FollowMode.FREE -> lastActiveFollow
        }
        if (next != FollowMode.FREE) {
            lastActiveFollow = next
            AppPrefs.followModeIndex = next.ordinal
        }
        _followMode.value = next
        emitToast(if (next != FollowMode.FREE) "✅ ${next.label}" else "⏸️ بدون متابعة — الخريطة حرّة")
    }

    private fun hasLocationPermission(): Boolean {
        val app = getApplication<Application>()
        return ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun currentUserOrigin(): Pair<Double, Double>? {
        val nowMs = System.currentTimeMillis()
        if (AppPrefs.mode.value == AppMode.CAR) {
            CarTrackingService.status.value.pos?.let {
                if (nowMs - it.t < 180_000L) return it.lat to it.lng
            }
        }
        lastFreshUserLoc?.let { loc ->
            val ageSec = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000_000.0
            if (ageSec in 0.0..180.0 && loc.accuracy <= 100f) {
                return loc.latitude to loc.longitude
            }
        }
        if (!hasLocationPermission()) return null
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val nowNano = SystemClock.elapsedRealtimeNanos()
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        val best = providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { loc ->
                val ageSec = (nowNano - loc.elapsedRealtimeNanos) / 1_000_000_000.0
                ageSec in 0.0..180.0 && loc.accuracy in 0.1f..100f
            }
            .minByOrNull { it.accuracy }
        return best?.let { it.latitude to it.longitude }
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun requestFreshUserLocation(animate: Boolean = true, showToast: Boolean = false) {
        if (!hasLocationPermission()) {
            if (showToast) emitToast("فعّل صلاحية الموقع (GPS) لتحديد موقعك بدقة")
            return
        }
        val app = getApplication<Application>()
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        val allProviders = runCatching { lm.allProviders }.getOrDefault(emptyList())
        val rawOnly = AppPrefs.gpsRaw.value
        val activeProviders = buildList {
            if (!rawOnly && Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in allProviders) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (LocationManager.GPS_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (!rawOnly && LocationManager.NETWORK_PROVIDER in allProviders && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }
        if (activeProviders.isEmpty()) {
            if (showToast) emitToast("شغّل خدمة الموقع (GPS) في إعدادات الجهاز")
            return
        }

        freshLocJob?.cancel()
        freshLocJob = viewModelScope.launch(Dispatchers.Main) {
            var bestFix: Location? = null
            var movedCamera = false
            val listeners = mutableListOf<LocationListener>()
            val signals = mutableListOf<CancellationSignal>()

            fun acceptFix(loc: Location) {
                // Never let a coarse network fix overwrite an active sharp GPS lock
                val curUser = _userPos.value
                val nowMs = System.currentTimeMillis()
                if (curUser != null && nowMs - curUser.t < 20_000L && curUser.acc in 1..25 &&
                    loc.provider == LocationManager.NETWORK_PROVIDER && loc.accuracy > 30f
                ) {
                    return
                }
                val prev = bestFix
                val isBetter = prev == null || loc.accuracy < prev.accuracy ||
                    (loc.provider == LocationManager.GPS_PROVIDER && prev.provider != LocationManager.GPS_PROVIDER && loc.accuracy <= prev.accuracy + 20f)
                if (!isBetter) return
                bestFix = loc
                val fix = phoneGpsStabilizer.process(loc, allowCoarseColdStart = (_userPos.value == null))
                val useLat = fix?.lat ?: loc.latitude
                val useLng = fix?.lng ?: loc.longitude
                val spdKmh = fix?.speedKmh ?: if (loc.hasSpeed()) (loc.speed * 3.6f).roundToInt().coerceIn(0, 400) else 0
                val hdg = fix?.headingDeg ?: if (loc.hasBearing() && spdKmh >= 4) loc.bearing.roundToInt() else -1
                val accM = fix?.accuracyM ?: loc.accuracy.roundToInt()
                lastFreshUserLoc = loc
                lastPhoneSpeedKmh = spdKmh
                _userPos.value = Pt(useLat, useLng, nowMs, spd = spdKmh, acc = accM, hdg = hdg)
                pushPhoneMarkerToMap(useLat, useLng, hdg)
                if (animate && (!movedCamera || accM < 35)) {
                    movedCamera = true
                    initialCenteredOnUser = true
                    mapController.goTo(useLat, useLng, 16.0)
                }
            }

            // Instant fallback seed from recent lastKnownLocation so indoor taps pan immediately
            val seed = activeProviders
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .filter { loc ->
                    val ageSec = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000_000.0
                    ageSec in 0.0..300.0 && loc.accuracy in 0.1f..350f
                }
                .minByOrNull { it.accuracy }
            if (seed != null) {
                acceptFix(seed)
            }

            if (Build.VERSION.SDK_INT >= 30) {
                activeProviders.forEach { provider ->
                    val sig = CancellationSignal()
                    signals.add(sig)
                    runCatching {
                        VmLocationApi30.requestCurrent(app, lm, provider, sig) { loc ->
                            if (loc != null && loc.accuracy <= 350f) acceptFix(loc)
                        }
                    }
                }
            } else {
                activeProviders.forEach { provider ->
                    val listener = object : LocationListener {
                        override fun onLocationChanged(loc: Location) {
                            if (loc.accuracy <= 350f) acceptFix(loc)
                        }
                        @Deprecated("Deprecated in Android")
                        override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                    }
                    listeners.add(listener)
                    runCatching {
                        lm.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
                    }
                }
            }

            try {
                // Wait up to 8 seconds or until we lock <= 20m precision
                repeat(16) {
                    delay(500L)
                    val cur = bestFix
                    if (cur != null && cur.accuracy <= 20f) return@repeat
                }
                val finalFix = bestFix
                if (showToast) {
                    if (finalFix != null) {
                        emitToast("📍 تم تحديد موقعك (دقة ${finalFix.accuracy.roundToInt()} م)")
                    } else {
                        emitToast("تعذّر التقاط موقعك — تأكد من تشغيل GPS في إعدادات الجوال")
                    }
                }
            } finally {
                signals.forEach { runCatching { it.cancel() } }
                listeners.forEach { runCatching { lm.removeUpdates(it) } }
            }
        }
    }

    fun locateMe() {
        engageFollow()
        val mode = AppPrefs.mode.value
        if (mode == AppMode.CAR) {
            val liveCar = CarTrackingService.status.value.pos
            if (liveCar != null && System.currentTimeMillis() - liveCar.t < 20_000L && liveCar.acc <= 40) {
                mapController.goTo(liveCar.lat, liveCar.lng, 16.0)
                emitToast("📍 موقعك الحالي (دقة ${liveCar.acc} م)")
                return
            }
        } else {
            // In Phone Mode, snap immediately to user's own live GPS if recent, then refine in background
            val u = _userPos.value
            if (u != null && System.currentTimeMillis() - u.t < 30_000L) {
                pushPhoneMarkerToMap(u.lat, u.lng, u.hdg)
                mapController.goTo(u.lat, u.lng, 16.0)
                emitToast("📍 موقعك الحالي (دقة ${u.acc} م)")
                requestFreshUserLocation(animate = false, showToast = false)
                return
            }
        }
        emitToast("🛰️ جاري تحديد موقعك…")
        requestFreshUserLocation(animate = true, showToast = true)
    }

    // ---- Smart Tap Identify ----
    fun onMapTap(lat: Double, lng: Double) {
        identifyJob?.cancel()
        identifyHideJob?.cancel()
        val zoom = mapController.camera.value.zoom
        val cfg = MapStyleEngine.config.value

        // Check if user tapped directly on any Saved Pin ("بيتي / عملي / كشتة / مخيم / مفضل")
        val savedPinsNow = AppPrefs.pins.value
        if (cfg.has("pins") && savedPinsNow.isNotEmpty()) {
            val pinTapRadiusM = when {
                zoom >= 16.0 -> 36.0
                zoom >= 14.0 -> 90.0
                zoom >= 12.0 -> 260.0
                zoom >= 9.0 -> 900.0
                else -> 2800.0
            }
            val hitPin = savedPinsNow
                .map { it to GeoMath.meters(lat, lng, it.lat, it.lng) }
                .filter { it.second <= pinTapRadiusM }
                .minByOrNull { it.second }
                ?.first
            if (hitPin != null) {
                clearIdentify()
                _selectedHazard.value = null
                _selectedPin.value = hitPin
                return
            }
        }
        _selectedPin.value = null

        // Check if user tapped directly on one of the active Map Search Result pins
        val srch = _searchMap.value
        if (srch.active && srch.results.isNotEmpty()) {
            val tapRadiusM = when {
                zoom >= 16.0 -> 38.0
                zoom >= 14.0 -> 95.0
                zoom >= 12.0 -> 260.0
                else -> 650.0
            }
            val hitIdx = srch.results
                .mapIndexed { idx, p -> idx to GeoMath.meters(lat, lng, p.lat, p.lng) }
                .filter { it.second <= tapRadiusM }
                .minByOrNull { it.second }
                ?.first
            if (hitIdx != null) {
                clearIdentify()
                selectSearchResult(hitIdx, zoomToPin = false)
                return
            }
        }

        // Check if user tapped directly on a Road Hazard marker
        if (cfg.has("hazards") && _roadHazards.value.isNotEmpty()) {
            val tapRadiusM = when {
                zoom >= 16.0 -> 30.0
                zoom >= 14.0 -> 75.0
                zoom >= 12.0 -> 200.0
                else -> 500.0
            }
            val hitHazard = _roadHazards.value
                .map { it to GeoMath.meters(lat, lng, it.lat, it.lng) }
                .filter { it.second <= tapRadiusM }
                .minByOrNull { it.second }
                ?.first
            if (hitHazard != null) {
                clearIdentify()
                _selectedHazard.value = hitHazard
                return
            }
        }
        _selectedHazard.value = null

        // Check if user tapped a Cell Tower cluster (zoom in to unpack) or an individual 3D Cell Tower
        if (cfg.has("towers") && !_nav.value.active && !srch.active) {
            val clusterCenter = mapController.queryTowerClusterAt(lat, lng)
            if (clusterCenter != null) {
                clearIdentify()
                pauseFollow()
                mapController.goTo(clusterCenter.latitude, clusterCenter.longitude, (zoom + 2.2).coerceAtMost(15.2))
                return
            }
            val directTower = mapController.queryTowerAt(lat, lng) ?: run {
                val tapRadiusM = when {
                    zoom >= 15.0 -> 55.0
                    zoom >= 13.0 -> 160.0
                    zoom >= 11.0 -> 420.0
                    else -> 900.0
                }
                val candidates = buildList {
                    _nearestTower.value?.let { add(it) }
                    addAll(lastRenderedTowers)
                }
                candidates
                    .map { it to GeoMath.meters(lat, lng, it.lat, it.lng) }
                    .filter { it.second <= tapRadiusM }
                    .minByOrNull { it.second }
                    ?.first
            }
            if (directTower != null) {
                clearIdentify()
                selectTower(directTower)
                return
            }
        }
        if (_selectedTower.value != null) {
            selectTower(null)
        }

        mapController.updatePicked(lat, lng)
        val carPt = if (AppPrefs.mode.value == AppMode.CAR) CarTrackingService.status.value.pos else _phone.value.car

        val origin = currentUserOrigin()
        val distText = origin?.let { (oLat, oLng) ->
            val d = GeoMath.meters(oLat, oLng, lat, lng)
            val dir = GeoMath.dirName(GeoMath.bearing(oLat, oLng, lat, lng))
            "${GeoMath.fmtDist(d)} • $dir"
        }

        // Layer 1A: Instant 0ms offline identification from rendered vector tiles
        val renderedHits = mapController.queryRenderedAt(lat, lng)
        val convoyPins = _convoy.value.members.map { m ->
            val statusAr = when (m.status) {
                "stuck" -> "مغرّز / يحتاج مساعدة"
                "stop" -> "متوقف"
                "gather" -> "نقطة تجمع"
                else -> "بالقافلة"
            }
            SmartIdentify.ConvoyPinInput(
                name = m.displayName.ifBlank { "عضو قافلة" },
                statusLabel = statusAr,
                lat = m.lat,
                lng = m.lng
            )
        }

        _identify.value = IdentifyUiState(
            visible = true,
            lat = lat,
            lng = lng,
            hits = renderedHits,
            loading = true,
            failed = false,
            offlineOnly = false,
            distanceText = distText
        )

        identifyJob = viewModelScope.launch {
            // Layer 1B: Instant offline pins, convoy, towers, cached major POIs, and 10,643 Saudi landmarks
            val local = SmartIdentify.identifyLocal(
                lat, lng, zoom,
                pins = if (cfg.has("pins")) AppPrefs.pins.value else emptyList(),
                towers = cfg.has("towers"),
                carLat = carPt?.lat,
                carLng = carPt?.lng,
                convoyMembers = convoyPins
            )
            val instantMerged = mergeIdentifyHits(local, renderedHits)
            _identify.value = _identify.value.copy(hits = instantMerged)

            // Layer 2: Fast parallel Nominatim + Photon + Lightweight Overpass + Android Geocoder fallback
            val remote = SmartIdentify.identifyRemote(getApplication(), lat, lng, zoom)
            val all = mergeIdentifyHits(local, renderedHits, remote.hits)

            _identify.value = _identify.value.copy(
                hits = all,
                loading = false,
                offlineOnly = !remote.anySourceSucceeded,
                failed = !remote.anySourceSucceeded && all.isEmpty()
            )
            val secs = if (_followMode.value != FollowMode.FREE) 10_000L else 16_000L
            identifyHideJob = viewModelScope.launch {
                delay(secs)
                clearIdentify()
            }
        }
    }

    fun retryIdentify() {
        val la = _identify.value.lat ?: return
        val lo = _identify.value.lng ?: return
        onMapTap(la, lo)
    }

    private fun mergeIdentifyHits(vararg lists: List<IdentifyHit>): List<IdentifyHit> {
        val combined = lists.flatMap { it }.sortedBy { it.score }
        val seen = mutableSetOf<String>()
        val out = mutableListOf<IdentifyHit>()
        for (h in combined) {
            val normTitle = h.title.trim().lowercase().replace(Regex("\\s+"), " ")
            if (seen.add(normTitle)) {
                out.add(h)
            }
        }
        return out.take(12)
    }

    fun clearIdentify() {
        identifyJob?.cancel()
        identifyHideJob?.cancel()
        if (_identify.value.visible) {
            _identify.value = IdentifyUiState()
            mapController.updatePicked(null, null)
        }
    }

    // ---- Turn-by-Turn Pro Navigation (Alternatives, Lane Guidance, Mid-Trip Stops) ----
    private fun formatEtaClock(durationSeconds: Double): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.SECOND, durationSeconds.roundToInt().coerceAtLeast(30))
        val h24 = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        val suffix = if (h24 < 12) "ص" else "م"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
    }

    // ---- Map-First Fast Search, On-Route Explorer & Cloud Community Place Insights ----

    private fun placeRecKey(p: Place): String =
        "${p.name}|${"%.4f".format(Locale.US, p.lat)}|${"%.4f".format(Locale.US, p.lng)}"

    fun togglePlaceRecommendation(place: Place) {
        val k = placeRecKey(place)
        val cur = _recommendedPlaces.value
        val nowRecommended = k !in cur
        _recommendedPlaces.value = if (nowRecommended) cur + k else cur - k
        emitToast(if (nowRecommended) "👍 تم إضافة ترشيحك لـ «${place.name}»" else "تم إلغاء الترشيح")

        if (activeUid.isNotBlank()) {
            val existingMine = _selectedPlaceReviews.value.firstOrNull { it.userId == activeUid }
            val rating = existingMine?.rating?.toInt()?.coerceIn(1, 5) ?: if (nowRecommended) 5 else 3
            val comment = existingMine?.comment ?: ""
            submitPlaceReview(place, rating, nowRecommended, comment, silent = true)
        }
    }

    private fun isLikelyOpenNow(openingHours: String): Boolean {
        val oh = openingHours.trim()
        if (oh.isBlank()) return false
        if (oh.equals("24/7", ignoreCase = true) || oh.contains("24/7", ignoreCase = true)) return true
        val match = Regex("(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})").find(oh) ?: return false
        val startMin = (match.groupValues[1].toIntOrNull() ?: return false) * 60 +
            (match.groupValues[2].toIntOrNull() ?: 0)
        val endMin = (match.groupValues[3].toIntOrNull() ?: return false) * 60 +
            (match.groupValues[4].toIntOrNull() ?: 0)
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (endMin >= startMin) {
            nowMin in startMin..endMin
        } else {
            nowMin >= startMin || nowMin <= endMin
        }
    }

    private fun matchesQuickFilter(p: Place, filter: SearchQuickFilter): Boolean = when (filter) {
        SearchQuickFilter.ALL -> true
        SearchQuickFilter.OPEN_NOW -> isLikelyOpenNow(p.openingHours)
        SearchQuickFilter.DRIVE_THRU -> p.features.any { it.contains("درايف") }
        SearchQuickFilter.OUTDOOR -> p.features.any { it.contains("خارجية") }
        SearchQuickFilter.HIGH_DEMAND -> p.popularityPct >= 75 || (p.communityRating ?: 0.0) >= 4.2
        SearchQuickFilter.FAMILY -> p.features.any { it.contains("عوائل") || it.contains("داخلية") }
    }

    private fun sortSearchPlaces(places: List<Place>, mode: SearchSortMode): List<Place> = when (mode) {
        SearchSortMode.NEAREST -> places.sortedBy { it.detourMeters ?: it.dist ?: Double.POSITIVE_INFINITY }
        SearchSortMode.POPULAR -> places.sortedWith(
            compareByDescending<Place> { it.popularityPct }
                .thenByDescending { it.communityRating ?: 0.0 }
                .thenBy { it.detourMeters ?: it.dist ?: Double.POSITIVE_INFINITY }
        )
    }

    private fun applyFilterAndSort(
        raw: List<Place>,
        filter: SearchQuickFilter,
        sortMode: SearchSortMode
    ): List<Place> {
        val filtered = if (filter == SearchQuickFilter.ALL) raw else raw.filter { matchesQuickFilter(it, filter) }
        return sortSearchPlaces(filtered, sortMode)
    }

    fun setSearchFilter(filter: SearchQuickFilter) {
        val cur = _searchMap.value
        if (!cur.active) return
        val filtered = applyFilterAndSort(cur.rawResults, filter, cur.sortMode)
        val emptyMsg = if (filtered.isEmpty() && cur.rawResults.isNotEmpty()) {
            "لا توجد نتائج تطابق «${filter.label}» — اضغط الكل لعرض جميع الخيارات"
        } else null
        _searchMap.value = cur.copy(
            filter = filter,
            results = filtered,
            selectedIndex = 0,
            error = emptyMsg
        )
        mapController.updateSearchResults(filtered, 0)
        filtered.firstOrNull()?.let { first ->
            loadPlaceReviews(first)
            enrichSelectedSearchPlace(0)
        }
    }

    fun searchNearbyOnMap(cat: NearbyCat) {
        mapSearchJob?.cancel()
        enrichPlaceJob?.cancel()
        placeReviewsJob?.cancel()
        clearIdentify()
        pauseFollow()
        val origin = currentUserOrigin() ?: (mapController.camera.value.lat to mapController.camera.value.lng)
        val sortMode = _searchMap.value.sortMode
        _searchMap.value = SearchMapUiState(
            active = true,
            loading = true,
            category = cat,
            sortMode = sortMode,
            filter = SearchQuickFilter.ALL,
            alongRoute = false
        )
        mapController.updateSearchResults(emptyList())
        mapSearchJob = viewModelScope.launch {
            runCatching {
                GeoAndRouting.findNearby(cat, origin.first, origin.second)
            }.onSuccess { found ->
                if (found.isEmpty()) {
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = emptyList(),
                        results = emptyList(),
                        error = "ما لقينا ${cat.label} قريب في هذي المنطقة"
                    )
                } else {
                    val sorted = sortSearchPlaces(found, sortMode)
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = sorted,
                        results = sorted,
                        selectedIndex = 0,
                        error = null
                    )
                    mapController.updateSearchResults(sorted, 0)
                    mapController.fitSearchResults(origin, sorted)
                    loadPlaceReviews(sorted[0])
                }
            }.onFailure {
                _searchMap.value = _searchMap.value.copy(
                    loading = false,
                    rawResults = emptyList(),
                    results = emptyList(),
                    error = "خوادم الخرائط مشغولة حالياً — أعد المحاولة بعد لحظة"
                )
            }
        }
    }

    fun searchAlongRoute(cat: NearbyCat) {
        val navState = _nav.value
        val routePts = navState.route?.pts
        if (!navState.active || routePts == null || routePts.size < 2) {
            searchNearbyOnMap(cat)
            return
        }
        mapSearchJob?.cancel()
        enrichPlaceJob?.cancel()
        placeReviewsJob?.cancel()
        clearIdentify()
        val origin = currentUserOrigin() ?: (routePts.first().first to routePts.first().second)
        val sortMode = _searchMap.value.sortMode
        _searchMap.value = SearchMapUiState(
            active = true,
            loading = true,
            category = cat,
            sortMode = sortMode,
            filter = SearchQuickFilter.ALL,
            alongRoute = true
        )
        mapController.updateSearchResults(emptyList())
        mapSearchJob = viewModelScope.launch {
            runCatching {
                GeoAndRouting.findAlongRoute(cat, routePts, origin.first, origin.second)
            }.onSuccess { found ->
                if (found.isEmpty()) {
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = emptyList(),
                        results = emptyList(),
                        error = "ما لقينا ${cat.label} مباشر على طريقك — جرب تصنيف ثاني"
                    )
                } else {
                    val sorted = sortSearchPlaces(found, sortMode)
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = sorted,
                        results = sorted,
                        selectedIndex = 0,
                        error = null
                    )
                    mapController.updateSearchResults(sorted, 0)
                    mapController.fitSearchResults(origin, sorted)
                    loadPlaceReviews(sorted[0])
                }
            }.onFailure {
                _searchMap.value = _searchMap.value.copy(
                    loading = false,
                    rawResults = emptyList(),
                    results = emptyList(),
                    error = "تعذر البحث على المسار حالياً — حاول مرة أخرى"
                )
            }
        }
    }

    fun searchTextOnMap(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.length < 2) return
        AppPrefs.addRecentSearch(q)
        mapSearchJob?.cancel()
        enrichPlaceJob?.cancel()
        placeReviewsJob?.cancel()
        clearIdentify()
        pauseFollow()
        val origin = currentUserOrigin() ?: (mapController.camera.value.lat to mapController.camera.value.lng)
        val sortMode = _searchMap.value.sortMode
        _searchMap.value = SearchMapUiState(
            active = true,
            loading = true,
            query = q,
            category = null,
            sortMode = sortMode,
            filter = SearchQuickFilter.ALL,
            alongRoute = false
        )
        mapController.updateSearchResults(emptyList())
        mapSearchJob = viewModelScope.launch {
            val linkPlace = LocationLinkParser.parseTextOrUrl(q)
            if (linkPlace != null) {
                val d = GeoMath.meters(origin.first, origin.second, linkPlace.lat, linkPlace.lng)
                val list = listOf(linkPlace.copy(icon = "🔗", dist = d))
                showPlacesOnMap(q, list, selectedIndex = 0)
                return@launch
            }
            val savedMatches = searchSavedPins(q, origin)
            runCatching {
                GeoAndRouting.search(q, origin.first, origin.second)
            }.onSuccess { found ->
                val dedupedRemote = found.filter { remote ->
                    savedMatches.none { s -> GeoMath.meters(s.lat, s.lng, remote.lat, remote.lng) < 60.0 }
                }
                val combined = savedMatches + sortSearchPlaces(dedupedRemote, sortMode)
                if (combined.isEmpty()) {
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = emptyList(),
                        results = emptyList(),
                        error = "ما لقينا نتائج لـ «$q»"
                    )
                } else {
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = combined,
                        results = combined,
                        selectedIndex = 0,
                        error = null
                    )
                    mapController.updateSearchResults(combined, 0)
                    if (combined.size == 1) {
                        mapController.goTo(combined[0].lat, combined[0].lng, 15.8)
                    } else {
                        mapController.fitSearchResults(origin, combined)
                    }
                    enrichSelectedSearchPlace(0)
                    loadPlaceReviews(combined[0])
                }
            }.onFailure {
                if (savedMatches.isNotEmpty()) {
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = savedMatches,
                        results = savedMatches,
                        selectedIndex = 0,
                        error = null
                    )
                    mapController.updateSearchResults(savedMatches, 0)
                    mapController.goTo(savedMatches[0].lat, savedMatches[0].lng, 15.8)
                } else {
                    _searchMap.value = _searchMap.value.copy(
                        loading = false,
                        rawResults = emptyList(),
                        results = emptyList(),
                        error = "خوادم البحث مشغولة حالياً — حاول مرة أخرى"
                    )
                }
            }
        }
    }

    fun showPlacesOnMap(
        query: String,
        places: List<Place>,
        selectedIndex: Int = 0,
        category: NearbyCat? = null
    ) {
        mapSearchJob?.cancel()
        enrichPlaceJob?.cancel()
        placeReviewsJob?.cancel()
        clearIdentify()
        pauseFollow()
        if (places.isEmpty()) return
        if (query.trim().length >= 2) AppPrefs.addRecentSearch(query.trim())
        val origin = currentUserOrigin()
        val safeIdx = selectedIndex.coerceIn(0, places.lastIndex)
        _searchMap.value = SearchMapUiState(
            active = true,
            loading = false,
            query = query,
            category = category,
            rawResults = places,
            results = places,
            selectedIndex = safeIdx,
            sortMode = SearchSortMode.NEAREST,
            filter = SearchQuickFilter.ALL,
            alongRoute = false,
            error = null
        )
        mapController.updateSearchResults(places, safeIdx)
        if (places.size == 1) {
            mapController.goTo(places[0].lat, places[0].lng, 15.8)
        } else {
            mapController.fitSearchResults(origin, places)
        }
        enrichSelectedSearchPlace(safeIdx)
        loadPlaceReviews(places[safeIdx])
    }

    fun selectSearchResult(index: Int, zoomToPin: Boolean = true) {
        val cur = _searchMap.value
        if (index !in cur.results.indices) return
        val target = cur.results[index]
        _searchMap.value = cur.copy(selectedIndex = index)
        mapController.updateSearchResults(cur.results, index)
        if (zoomToPin) {
            val z = maxOf(15.2, mapController.camera.value.zoom.coerceAtMost(16.8))
            mapController.goTo(target.lat, target.lng, z)
        }
        enrichSelectedSearchPlace(index)
        loadPlaceReviews(target)
    }

    fun toggleSearchSort() {
        val cur = _searchMap.value
        if (cur.results.size < 2) return
        val nextMode = if (cur.sortMode == SearchSortMode.NEAREST) SearchSortMode.POPULAR else SearchSortMode.NEAREST
        val sorted = applyFilterAndSort(cur.rawResults, cur.filter, nextMode)
        _searchMap.value = cur.copy(
            sortMode = nextMode,
            results = sorted,
            selectedIndex = 0
        )
        mapController.updateSearchResults(sorted, 0)
        sorted.firstOrNull()?.let { first ->
            mapController.goTo(first.lat, first.lng, maxOf(15.0, mapController.camera.value.zoom.coerceAtMost(16.5)))
            loadPlaceReviews(first)
        }
        enrichSelectedSearchPlace(0)
    }

    fun addStopFromMapSearch(place: Place) {
        clearMapSearch()
        addWaypointStop(place)
    }

    fun clearMapSearch() {
        mapSearchJob?.cancel()
        enrichPlaceJob?.cancel()
        placeReviewsJob?.cancel()
        _searchMap.value = SearchMapUiState()
        _advisor.value = _advisor.value.copy(placeComparison = null)
        _selectedPlaceReviews.value = emptyList()
        _reviewsLoading.value = false
        mapController.updateSearchResults(emptyList())
    }

    fun loadPlaceReviews(place: Place) {
        placeReviewsJob?.cancel()
        _selectedPlaceReviews.value = emptyList()
        if (activeUid.isBlank()) {
            _reviewsLoading.value = false
            return
        }
        val key = fsRepo.placeKeyOf(place.name, place.lat, place.lng)
        _reviewsLoading.value = true
        placeReviewsJob = viewModelScope.launch {
            fsRepo.observePlaceReviews(key)
                .catch { _reviewsLoading.value = false }
                .collect { reviews ->
                    _reviewsLoading.value = false
                    _selectedPlaceReviews.value = reviews
                    val count = reviews.size
                    val avg = if (count > 0) reviews.map { it.rating.toDouble() }.average() else null
                    val recs = reviews.count { it.recommended }
                    if (reviews.any { it.userId == activeUid && it.recommended }) {
                        _recommendedPlaces.value = _recommendedPlaces.value + placeRecKey(place)
                    }
                    val cur = _searchMap.value
                    if (cur.active && cur.results.isNotEmpty()) {
                        fun mergePlace(p: Place): Place {
                            if (p.lat != place.lat || p.lng != place.lng || p.name != place.name) return p
                            val boost = when {
                                avg == null -> 0
                                avg >= 4.5 -> 8
                                avg >= 4.0 -> 5
                                avg <= 2.5 -> -8
                                else -> 0
                            } + (recs * 2).coerceAtMost(8)
                            return p.copy(
                                communityRating = avg,
                                communityCount = count,
                                communityRecommends = recs,
                                popularityPct = (p.popularityPct + boost).coerceIn(35, 99)
                            )
                        }
                        _searchMap.value = cur.copy(
                            rawResults = cur.rawResults.map(::mergePlace),
                            results = cur.results.map(::mergePlace)
                        )
                    }
                }
        }
    }

    fun submitPlaceReview(
        place: Place,
        rating: Int,
        recommended: Boolean,
        comment: String,
        silent: Boolean = false
    ) {
        if (activeUid.isBlank()) {
            if (!silent) emitToast("سجّل دخولك بحساب قوقل لمشاركة تقييمك مع مجتمع سيارتي")
            return
        }
        val key = fsRepo.placeKeyOf(place.name, place.lat, place.lng)
        val author = FirebaseAuth.getInstance().currentUser?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: AppPrefs.carName.takeIf { it.isNotBlank() }
            ?: "عضو سيارتي"
        val catId = _searchMap.value.category?.id ?: ""
        viewModelScope.launch {
            val res = fsRepo.upsertPlaceReview(
                placeKey = key,
                placeName = place.name,
                categoryId = catId,
                authorName = author,
                rating = rating.coerceIn(1, 5),
                recommended = recommended,
                comment = comment.trim().take(140),
                lat = place.lat,
                lng = place.lng
            )
            if (!silent) {
                if (res.isSuccess) {
                    if (recommended) _recommendedPlaces.value = _recommendedPlaces.value + placeRecKey(place)
                    emitToast("⭐ شكراً لك! تم نشر تقييمك لـ «${place.name}» لمجتمع سيارتي")
                } else {
                    emitToast("تعذر حفظ التقييم حالياً — تأكد من الاتصال بالإنترنت")
                }
            }
        }
    }

    private fun enrichSelectedSearchPlace(index: Int) {
        enrichPlaceJob?.cancel()
        val cur = _searchMap.value
        val place = cur.results.getOrNull(index) ?: return
        if (place.openingHours.isNotBlank() && place.features.isNotEmpty()) return
        val origin = currentUserOrigin()
        _searchMap.value = cur.copy(enrichingSelected = true)
        enrichPlaceJob = viewModelScope.launch {
            val enriched = runCatching {
                GeoAndRouting.enrichPlace(place, origin?.first, origin?.second)
            }.getOrDefault(place)
            val latest = _searchMap.value
            if (latest.active && index in latest.results.indices &&
                latest.results[index].lat == place.lat && latest.results[index].lng == place.lng
            ) {
                val merged = enriched.copy(
                    detourMeters = latest.results[index].detourMeters,
                    detourMinutes = latest.results[index].detourMinutes,
                    communityRating = latest.results[index].communityRating,
                    communityCount = latest.results[index].communityCount,
                    communityRecommends = latest.results[index].communityRecommends
                )
                val updated = latest.results.toMutableList()
                updated[index] = merged
                val updatedRaw = latest.rawResults.map {
                    if (it.lat == place.lat && it.lng == place.lng && it.name == place.name) merged else it
                }
                _searchMap.value = latest.copy(
                    rawResults = updatedRaw,
                    results = updated,
                    enrichingSelected = false
                )
            } else {
                _searchMap.value = latest.copy(enrichingSelected = false)
            }
        }
    }

    fun startNavigation(lat: Double, lng: Double, name: String) {
        clearMapSearch()
        val origin = currentUserOrigin()
        if (origin == null) {
            emitToast("ننتظر إشارة الـ GPS عشان نبدأ الملاحة")
            return
        }
        val dest = Place(name, "", lat, lng)
        val curPref = _nav.value.preference
        viewModelScope.launch {
            _nav.value = NavUiState(loading = true, dest = dest, preference = curPref, previewMode = true)
            recomputeRoute(origin = origin, dest = dest, stops = emptyList(), pref = curPref, keepPreview = true)
        }
    }

    fun startMultiStopNavigation(stops: List<Place>) {
        if (stops.isEmpty()) return
        clearMapSearch()
        val origin = currentUserOrigin()
        if (origin == null) {
            emitToast("ننتظر إشارة الـ GPS لحساب مسار الرحلة")
            return
        }
        val intermediate = stops.dropLast(1)
        val finalDest = stops.last()
        val curPref = _nav.value.preference
        viewModelScope.launch {
            _nav.value = NavUiState(
                loading = true,
                dest = finalDest,
                stops = intermediate,
                preference = curPref,
                previewMode = true
            )
            recomputeRoute(origin = origin, dest = finalDest, stops = intermediate, pref = curPref, keepPreview = true)
            VoiceEngine.say("تم حساب مسار رحلتك من ${stops.size} محطات، رافقتك السلامة")
        }
    }

    private suspend fun recomputeRoute(
        origin: Pair<Double, Double>,
        dest: Place,
        stops: List<Place>,
        pref: RoutePreference,
        keepPreview: Boolean
    ) {
        val waypoints = buildList {
            add(origin)
            stops.forEach { add(it.lat to it.lng) }
            add(dest.lat to dest.lng)
        }
        val alts = GeoAndRouting.routeAlternatives(waypoints, pref, _roadHazards.value)
        if (alts.isEmpty()) {
            _nav.value = _nav.value.copy(
                loading = false,
                error = "تعذّر حساب المسار — تأكد من النت"
            )
            emitToast("تعذّر حساب المسار — تأكد من النت، أو إن المكان على طريق يوصل له بالسيارة")
            return
        }
        val extendedAlts = alts.map { extendOffroadEnd(it, dest) }
        val primary = extendedAlts.first()
        val eta = formatEtaClock(primary.duration)
        navIdx = 0
        offCount = 0
        spokenKeys.clear()
        lastRerouteAt = System.currentTimeMillis()
        lastFasterRouteCheckAt = lastRerouteAt
        _nav.value = _nav.value.copy(
            route = primary,
            dest = dest,
            loading = false,
            error = null,
            arrived = false,
            offRoute = false,
            remaining = primary.distance,
            etaClock = eta,
            previewMode = keepPreview,
            alternatives = extendedAlts,
            selectedIndex = 0,
            preference = pref,
            stops = stops,
            fasterRoute = null
        )
        mapController.updateRoute(primary.pts, primary.trafficSegments)
        mapController.updateAlternativeRoutes(if (keepPreview) extendedAlts.drop(1).map { it.pts } else emptyList())
        mapController.updateRouteStops(stops.map { it.lat to it.lng })
        if (keepPreview) {
            mapController.fitRoute(primary.pts)
        } else {
            updateNavProgress(origin.first, origin.second, 0)
        }
    }

    fun selectAlternativeRoute(index: Int) {
        val st = _nav.value
        if (index !in st.alternatives.indices) return
        val chosen = st.alternatives[index]
        val others = st.alternatives.filterIndexed { i, _ -> i != index }.map { it.pts }
        _nav.value = st.copy(
            route = chosen,
            selectedIndex = index,
            remaining = chosen.distance,
            etaClock = formatEtaClock(chosen.duration),
            fasterRoute = null
        )
        mapController.updateRoute(chosen.pts, chosen.trafficSegments)
        mapController.updateAlternativeRoutes(if (st.previewMode) others else emptyList())
        mapController.fitRoute(chosen.pts)
    }

    fun setRoutePreference(pref: RoutePreference) {
        val st = _nav.value
        val dest = st.dest ?: return
        if (st.preference == pref && st.route != null) return
        val origin = currentUserOrigin() ?: st.route?.pts?.firstOrNull() ?: return
        viewModelScope.launch {
            _nav.value = st.copy(loading = true, preference = pref)
            recomputeRoute(origin = origin, dest = dest, stops = st.stops, pref = pref, keepPreview = st.previewMode)
        }
    }

    fun confirmStartNavigation() {
        val st = _nav.value
        val r = st.route ?: return
        navIdx = 0
        offCount = 0
        spokenKeys.clear()
        lastRerouteAt = System.currentTimeMillis()
        _nav.value = st.copy(
            previewMode = false,
            remaining = r.distance,
            etaClock = formatEtaClock(r.duration)
        )
        mapController.updateAlternativeRoutes(emptyList())
        mapController.updateRouteStops(st.stops.map { it.lat to it.lng })
        VoiceEngine.say("بدأت الملاحة")
        engageFollow()
        if (AppPrefs.mode.value == AppMode.PHONE) {
            _userPos.value?.let { u ->
                val initHdg = if (u.hdg >= 0) {
                    u.hdg
                } else if (r.pts.size >= 2) {
                    GeoMath.bearing(r.pts[0].first, r.pts[0].second, r.pts[1].first, r.pts[1].second).roundToInt()
                } else {
                    -1
                }
                pushPhoneMarkerToMap(u.lat, u.lng, initHdg)
            }
        }
        currentUserOrigin()?.let { updateNavProgress(it.first, it.second, 0) }
    }

    fun addWaypointStop(stop: Place) {
        val st = _nav.value
        val dest = st.dest ?: return
        if (st.stops.size >= 4) {
            emitToast("الحد الأقصى 4 محطات توقف في الرحلة")
            return
        }
        val origin = currentUserOrigin() ?: st.route?.pts?.firstOrNull() ?: return
        val nextStops = st.stops + stop
        viewModelScope.launch {
            _nav.value = st.copy(loading = true, stops = nextStops)
            recomputeRoute(origin = origin, dest = dest, stops = nextStops, pref = st.preference, keepPreview = st.previewMode)
            VoiceEngine.say("تمت إضافة محطة التوقف إلى المسار")
            emitToast("تمت إضافة محطة: ${stop.name}")
        }
    }

    fun removeWaypointStop(index: Int) {
        val st = _nav.value
        val dest = st.dest ?: return
        if (index !in st.stops.indices) return
        val origin = currentUserOrigin() ?: st.route?.pts?.firstOrNull() ?: return
        val nextStops = st.stops.filterIndexed { i, _ -> i != index }
        viewModelScope.launch {
            _nav.value = st.copy(loading = true, stops = nextStops)
            recomputeRoute(origin = origin, dest = dest, stops = nextStops, pref = st.preference, keepPreview = st.previewMode)
            emitToast("تمت إزالة محطة التوقف")
        }
    }

    fun searchQuickStops(cat: NearbyCat) {
        val origin = currentUserOrigin() ?: _nav.value.route?.pts?.firstOrNull()
        if (origin == null) {
            emitToast("ننتظر موقعك الحالي للبحث عن محطات قريبة")
            return
        }
        viewModelScope.launch {
            _quickStopsLoading.value = true
            val found = runCatching {
                GeoAndRouting.findNearby(cat, origin.first, origin.second)
            }.getOrDefault(emptyList())
            _quickStops.value = found
            _quickStopsLoading.value = false
            if (found.isEmpty()) emitToast("لم نجد ${cat.label} قريبة حالياً")
        }
    }

    private fun extendOffroadEnd(r: NavRoute, to: Place): NavRoute {
        val last = r.pts.last()
        val d = GeoMath.meters(last.first, last.second, to.lat, to.lng)
        if (d < 60.0) return r
        return r.copy(
            pts = r.pts + (to.lat to to.lng),
            cum = r.cum + (r.cum.last() + d),
            distance = r.distance + d,
            duration = r.duration + d / 8.0
        )
    }

    private fun updateNavProgress(lat: Double, lng: Double, acc: Int) {
        var st = _nav.value
        val r = st.route ?: return

        // Auto-clear passed mid-trip stop within 80m
        if (st.stops.isNotEmpty()) {
            val firstStop = st.stops.first()
            if (GeoMath.meters(lat, lng, firstStop.lat, firstStop.lng) < 80.0) {
                val leftStops = st.stops.drop(1)
                st = st.copy(stops = leftStops)
                mapController.updateRouteStops(leftStops.map { it.lat to it.lng })
                VoiceEngine.say("وصلت إلى محطة التوقف، نتابع نحو وجهتك", urgent = true)
            }
        }

        val n = r.pts.size
        var best = Double.POSITIVE_INFINITY
        var bj = navIdx
        fun scan(from: Int, to: Int) {
            for (j in from..to) {
                val d = GeoMath.segDist(lat, lng, r.pts[j], r.pts[j + 1])
                if (d < best) { best = d; bj = j }
            }
        }
        scan(max(0, navIdx - 3), min(n - 2, navIdx + 150))
        val limit = max(130.0, acc * 2.5)
        if (best > limit) scan(0, n - 2)
        if (best > limit) {
            offCount++
            _nav.value = st.copy(offRoute = true)
            if (offCount >= 3) {
                offCount = 0
                reroute(lat, lng)
            }
            return
        }
        offCount = 0
        navIdx = bj
        val a = r.pts[bj]
        val v = r.pts[bj + 1]
        // Exact orthogonal projection onto active route segment so the passed segment shades smoothly behind the vehicle!
        val cosLat = kotlin.math.cos(Math.toRadians(lat)).coerceAtLeast(0.15)
        val dx = (v.second - a.second) * cosLat
        val dy = v.first - a.first
        val segLen2 = dx * dx + dy * dy
        val frac = if (segLen2 > 1e-12) {
            (((lng - a.second) * cosLat * dx + (lat - a.first) * dy) / segLen2).coerceIn(0.0, 1.0)
        } else 0.0
        val projPt = (a.first + (v.first - a.first) * frac) to (a.second + (v.second - a.second) * frac)
        val passedPts = buildList(bj + 2) {
            for (k in 0..bj) add(r.pts[k])
            add(projPt)
        }
        val remainingPts = buildList(n - bj) {
            add(projPt)
            for (k in (bj + 1) until n) add(r.pts[k])
        }
        mapController.updateRouteProgress(passedPts, remainingPts, passedStartIdx = bj)
        val toV = GeoMath.meters(lat, lng, v.first, v.second)
        val remaining = (r.cum[n - 1] - r.cum[bj + 1] + toV).coerceAtLeast(0.0)
        var nextStep: NavStep? = null
        var nextAfterStep: NavStep? = null
        var toNext = 0.0
        for (idx in r.steps.indices) {
            val s = r.steps[idx]
            if (s.vi > bj) {
                nextStep = s
                nextAfterStep = r.steps.getOrNull(idx + 1)
                toNext = (r.cum[s.vi] - r.cum[bj + 1] + toV).coerceAtLeast(0.0)
                break
            }
        }
        val arrived = remaining < 40.0
        if (arrived && !st.arrived) VoiceEngine.say("وصلت إلى وجهتك بحمد الله", urgent = true)
        if (nextStep != null && !arrived) {
            // Suppress annoying redundant voice prompts when continuing straight on the same highway
            // (e.g. "استمر للأمام إلى طريق الدائري" while already driving straight on it!).
            val isBenignStraight = nextStep.icon == "straight" &&
                !nextStep.text.contains("انعطف") &&
                !nextStep.text.contains("دوار") &&
                !nextStep.text.contains("مخرج") &&
                !nextStep.text.contains("الالتفاف") &&
                !nextStep.text.contains("ادخل")
            if (!isBenignStraight) {
                val thresholds = if (nextStep.icon == "arrive") listOf(500, 200, 60) else listOf(1000, 500, 200, 60)
                for (th in thresholds) {
                    if (toNext <= th && toNext > th * 0.45) {
                        val key = "${nextStep.vi}_$th"
                        if (spokenKeys.add(key)) {
                            val phrase = if (th == 60) {
                                nextStep.text
                            } else {
                                "بعد ${VoiceEngine.formatArabicDistance(th.toDouble())}، ${nextStep.text}"
                            }
                            VoiceEngine.say(phrase, urgent = th <= 200)
                        }
                        break
                    }
                }
            }
        }
        val remDur = TrafficRoutingEngine.calibrateRemainingDuration(r, remaining, _speed.value.speed)
        _nav.value = st.copy(
            offRoute = false,
            arrived = arrived,
            next = nextStep,
            nextAfter = nextAfterStep,
            toNext = toNext,
            remaining = remaining,
            etaClock = formatEtaClock(remDur)
        )
        if (!arrived) {
            checkForFasterRouteIfDue(lat, lng, remaining, remDur)
        }
    }

    private fun checkForFasterRouteIfDue(
        lat: Double,
        lng: Double,
        remainingMeters: Double,
        currentRemDurSec: Double
    ) {
        val st = _nav.value
        val dest = st.dest ?: return
        if (!st.active || st.offRoute || st.fasterRoute != null || remainingMeters < 3000.0) return
        val now = System.currentTimeMillis()
        if (now - lastFasterRouteCheckAt < 180_000L) return
        lastFasterRouteCheckAt = now
        fasterRouteJob?.cancel()
        fasterRouteJob = viewModelScope.launch {
            val waypoints = buildList {
                add(lat to lng)
                st.stops.forEach { add(it.lat to it.lng) }
                add(dest.lat to dest.lng)
            }
            val alts = runCatching {
                GeoAndRouting.routeAlternatives(waypoints, st.preference, _roadHazards.value)
            }.getOrDefault(emptyList())
            val best = alts.firstOrNull() ?: return@launch
            if (!_nav.value.active) return@launch
            val savedSec = currentRemDurSec - best.duration
            val savedMin = (savedSec / 60.0).roundToInt()
            if (savedMin >= 5) {
                val extended = extendOffroadEnd(best, dest)
                val reason = if (best.trafficDelayMinutes <= 2) "طريق بديل سالك بدون زحام" else "طريق بديل أخف زحاماً"
                _nav.value = _nav.value.copy(
                    fasterRoute = FasterRouteSuggestion(
                        route = extended,
                        savedMinutes = savedMin,
                        reason = reason
                    )
                )
                VoiceEngine.say("يوجد طريق أسرع يوفّر $savedMin دقائق، يمكنك التبديل الآن", urgent = true)
            }
        }
    }

    fun acceptFasterRoute() {
        val st = _nav.value
        val suggestion = st.fasterRoute ?: return
        val newRoute = suggestion.route
        navIdx = 0
        offCount = 0
        spokenKeys.clear()
        lastFasterRouteCheckAt = System.currentTimeMillis()
        _nav.value = st.copy(
            route = newRoute,
            remaining = newRoute.distance,
            etaClock = formatEtaClock(newRoute.duration),
            fasterRoute = null
        )
        mapController.updateRoute(newRoute.pts, newRoute.trafficSegments)
        mapController.updateRouteStops(st.stops.map { it.lat to it.lng })
        VoiceEngine.say("تم التبديل إلى المسار الأسرع", urgent = true)
        emitToast("⚡ تم التبديل للمسار الأسرع (توفير ${suggestion.savedMinutes} د)")
    }

    fun dismissFasterRoute() {
        lastFasterRouteCheckAt = System.currentTimeMillis()
        _nav.value = _nav.value.copy(fasterRoute = null)
    }

    private fun reroute(lat: Double, lng: Double) {
        val st = _nav.value
        val dest = st.dest ?: return
        val now = System.currentTimeMillis()
        if (now - lastRerouteAt < 15_000L) return
        lastRerouteAt = now
        VoiceEngine.say("جاري إعادة حساب المسار")
        viewModelScope.launch {
            val waypoints = buildList {
                add(lat to lng)
                st.stops.forEach { add(it.lat to it.lng) }
                add(dest.lat to dest.lng)
            }
            val r = GeoAndRouting.routeAlternatives(waypoints, st.preference, _roadHazards.value).firstOrNull() ?: return@launch
            if (!_nav.value.active) return@launch
            val extended = extendOffroadEnd(r, dest)
            navIdx = 0
            spokenKeys.clear()
            lastFasterRouteCheckAt = System.currentTimeMillis()
            _nav.value = _nav.value.copy(
                route = extended,
                offRoute = false,
                etaClock = formatEtaClock(extended.duration),
                fasterRoute = null
            )
            mapController.updateRoute(extended.pts, extended.trafficSegments)
            mapController.updateRouteStops(_nav.value.stops.map { it.lat to it.lng })
            updateNavProgress(lat, lng, 0)
        }
    }

    fun stopNavigation() {
        fasterRouteJob?.cancel()
        _nav.value = NavUiState()
        _quickStops.value = emptyList()
        mapController.updateRoute(null)
        mapController.updateAlternativeRoutes(emptyList())
        mapController.updateRouteStops(emptyList())
        if (AppPrefs.mode.value == AppMode.PHONE) {
            _userPos.value?.let { u -> pushPhoneMarkerToMap(u.lat, u.lng, u.hdg) }
        }
    }

    // ---- Speed & Saher Guard ----
    fun updateSpeedFallback(v: Int) {
        AppPrefs.speedFallback = v
        _speed.value = _speed.value.copy(fallback = AppPrefs.speedFallback)
    }

    private fun updateSpeed(lat: Double, lng: Double, kmh: Int, hdg: Int = -1, altitudeMeters: Int? = null) {
        val now = System.currentTimeMillis()
        val fallbackHdg = if (AppPrefs.mode.value == AppMode.PHONE) mapController.userHeading else mapController.heading
        val headingDeg = if (hdg >= 0) hdg.toDouble() else fallbackHdg.takeIf { it >= 0.0 }

        val activeRouteRoad = _nav.value.takeIf { it.active }?.next?.roadName?.takeIf { it.isNotBlank() }

        // 1. Instant 0ms local road-corridor match on every GPS tick (even at red lights / slow traffic!)
        val localMatch = SpeedLookup.matchCached(
            lat,
            lng,
            headingDeg = headingDeg,
            speedKmh = kmh,
            activeRouteRoadName = activeRouteRoad
        )
        if (localMatch != null) {
            speedCams = localMatch.cameras
            if (localMatch.limit != null) {
                offRoadSpeedTicks = 0
                if (localMatch.limit != _speed.value.limit) {
                    _speed.value = _speed.value.copy(limit = localMatch.limit)
                }
            } else {
                offRoadSpeedTicks++
                if (offRoadSpeedTicks >= 2 && _speed.value.limit != null) {
                    _speed.value = _speed.value.copy(limit = null)
                }
            }
        }

        // 2. Refresh 1.1km road corridor asynchronously when cache missing or approaching edge (works even when stopped!)
        val needsNetworkCorridor = !SpeedLookup.hasFreshCacheFor(lat, lng)
        val moved = if (lastSpeedLat == 0.0) 9999.0 else GeoMath.meters(lat, lng, lastSpeedLat, lastSpeedLng)
        val dueNetwork = needsNetworkCorridor && (
            (kmh >= 2 && (now - lastSpeedFetchAt > 4_000L || moved >= 140.0)) ||
                (kmh < 2 && (lastSpeedFetchAt == 0L || moved >= 25.0) && now - lastSpeedFetchAt > 8_000L)
            )
        if (dueNetwork) {
            lastSpeedFetchAt = now
            lastSpeedLat = lat
            lastSpeedLng = lng
            if (headingDeg != null) lastSpeedHdg = headingDeg
            viewModelScope.launch {
                val res = SpeedLookup.query(
                    lat,
                    lng,
                    headingDeg = headingDeg,
                    speedKmh = kmh,
                    activeRouteRoadName = activeRouteRoad
                ) ?: return@launch
                speedCams = res.cameras
                if (res.limit != null) {
                    offRoadSpeedTicks = 0
                    _speed.value = _speed.value.copy(limit = res.limit)
                } else {
                    offRoadSpeedTicks++
                    if (offRoadSpeedTicks >= 2 && _speed.value.limit != null) {
                        _speed.value = _speed.value.copy(limit = null)
                    }
                }
            }
        }
        var nearestCam: Double? = null
        var cid: String? = null
        for (c in speedCams) {
            val d = GeoMath.meters(lat, lng, c.first, c.second)
            if (d < 500.0 && (nearestCam == null || d < nearestCam)) {
                nearestCam = d
                cid = "${c.first},${c.second}"
            }
        }
        if (nearestCam != null && cid != null && kmh > 20 && warnedCams.add(cid) && VoiceEngine.speedAlert.value) {
            VoiceEngine.say("انتبه، كاميرا مراقبة السرعة أمامك بعد ${VoiceEngine.formatArabicDistance(nearestCam)}", urgent = true)
        }
        val cur = _speed.value
        val lim = cur.limit ?: cur.fallback
        val over = kmh > lim + (if (cur.limit != null) 3 else 0)
        if (over && now - lastSpeedAlertAt > 12_000L && VoiceEngine.speedAlert.value) {
            lastSpeedAlertAt = now
            VoiceEngine.say(
                if (cur.limit != null) "انتبه، تجاوزت السرعة المسموحة ${cur.limit}" else "انتبه، سرعتك تجاوزت الحد المحدد ${cur.fallback}",
                urgent = true
            )
        }
        // Check if inside a Saher average-speed zone (within 3.5 km of an AVG_SPEED_CAM marker)
        val inAvgZone = _roadHazards.value.any { h ->
            h.type == com.example.sayarati.model.RoadHazardType.AVG_SPEED_CAM &&
                h.isActive(now) &&
                GeoMath.meters(lat, lng, h.lat, h.lng) <= 3500.0
        }
        val avgSpd: Int? = if (inAvgZone && kmh >= 10) {
            if (avgSpeedZoneSum == 0L || now - avgSpeedZoneLastAt > 90_000L) {
                avgSpeedZoneSum = kmh.toLong()
                avgSpeedZoneSamples = 1
            } else {
                avgSpeedZoneSum += kmh.toLong()
                avgSpeedZoneSamples++
            }
            avgSpeedZoneLastAt = now
            (avgSpeedZoneSum / avgSpeedZoneSamples.coerceAtLeast(1)).toInt()
        } else {
            if (!inAvgZone) {
                avgSpeedZoneSum = 0L
                avgSpeedZoneSamples = 0
            }
            null
        }
        _speed.value = cur.copy(
            speed = kmh,
            altitudeMeters = altitudeMeters ?: cur.altitudeMeters,
            over = over,
            camDist = nearestCam,
            avgZoneSpeed = avgSpd,
            inAvgSpeedZone = inAvgZone
        )
    }

    private var avgSpeedZoneSum: Long = 0L
    private var avgSpeedZoneSamples: Int = 0
    private var avgSpeedZoneLastAt: Long = 0L

    fun setDrivingEnvMode(env: com.example.sayarati.model.DrivingEnvMode) {
        val prev = AppPrefs.drivingEnvMode.value
        AppPrefs.setDrivingEnvMode(env)
        if (env == com.example.sayarati.model.DrivingEnvMode.DESERT) {
            // Smart Visibility: auto-enable 3D cell towers & nearest tower guide in Desert/Kashta mode
            MapStyleEngine.setOverlay("towers", true)
            viewModelScope.launch { refreshTowers(fetchRemote = false) }
            refreshConvoyMapPins()
            emitToast("🏜️ مود البر والكشتة — تم تفعيل أبراج الاتصالات 3D والبوصلة (تذكير: نسّم الكفرات 15-20 PSI)")
        } else {
            // Smart Visibility: keep City mode spotless by hiding towers unless explicitly requested
            _selectedTower.value = null
            MapStyleEngine.setOverlay("towers", false)
            mapController.updateTowers(emptyList())
            mapController.updateTowerFocus(null, null, null, showGuideLine = false)
            val inflateHint = if (prev == com.example.sayarati.model.DrivingEnvMode.DESERT) {
                " • تذكير: لا تنسَ نفخ الكفرات للإسفلت (32-35 PSI)"
            } else ""
            emitToast("🏙️ مود المدينة — واجهة نظيفة ومركّزة للطرق بدون زحمة أبراج$inflateHint")
        }
    }

    fun saveCurrentParkingSpot(
        floorLabel: String = "",
        pillarCode: String = "",
        note: String = "",
        autoSaved: Boolean = false,
        btDeviceName: String = ""
    ): Boolean {
        val origin = currentUserOrigin() ?: run {
            val c = mapController.camera.value
            if (c.lat != 0.0 || c.lng != 0.0) c.lat to c.lng else null
        } ?: run {
            emitToast("لم يتم تحديد موقعك بعد — فعّل الموقع وحاول مجدداً")
            return false
        }
        val existingPhoto = AppPrefs.parkingSpot.value?.photoPath.orEmpty()
        val rec = com.example.sayarati.model.ParkingSpotRecord(
            lat = origin.first,
            lng = origin.second,
            savedAtMs = System.currentTimeMillis(),
            floorLabel = floorLabel.trim().take(24),
            pillarCode = pillarCode.trim().take(24),
            note = note.trim().take(120),
            photoPath = if (autoSaved) "" else existingPhoto,
            btDeviceName = btDeviceName,
            autoSaved = autoSaved
        )
        AppPrefs.saveParkingSpot(rec)
        emitToast(if (autoSaved) "🅿️ تم حفظ موقف سيارتك تلقائياً بعد فصل البلوتوث" else "🅿️ تم حفظ موقف سيارتك بنجاح ✅")
        return true
    }

    fun navigateToSavedParkingSpot() {
        val spot = AppPrefs.parkingSpot.value ?: run {
            emitToast("لا يوجد موقف محفوظ حالياً")
            return
        }
        val label = buildString {
            append("موقف سيارتي")
            if (spot.floorLabel.isNotBlank()) append(" (${spot.floorLabel})")
            if (spot.pillarCode.isNotBlank()) append(" • ${spot.pillarCode}")
        }
        startNavigation(spot.lat, spot.lng, label)
    }

    fun findSavedQuickDestination(keywords: List<String>): Pin? {
        val pins = AppPrefs.pins.value
        return pins.firstOrNull { pin ->
            val n = pin.name.lowercase()
            keywords.any { kw -> n.contains(kw) }
        }
    }

    // ---- Community & Convoy Road Hazard Engine (300–400m Voice & Visual Alerts) ----

    fun selectHazard(hazard: RoadHazard?) {
        _selectedHazard.value = hazard
    }

    fun dismissActiveHazardWarning() {
        dismissedWarningHazardId = _activeHazardWarning.value?.hazard?.id
        _activeHazardWarning.value = null
    }

    fun quickDropLastHazard() {
        reportRoadHazard(_lastHazardType.value)
    }

    fun reportRoadHazard(
        type: RoadHazardType,
        note: String = "",
        customLat: Double? = null,
        customLng: Double? = null
    ) {
        AppPrefs.lastHazardType = type.id
        _lastHazardType.value = type

        val origin = if (customLat != null && customLng != null) {
            customLat to customLng
        } else {
            currentUserOrigin() ?: mapController.camera.value.let { it.lat to it.lng }
        }
        val (lat, lng) = origin
        val now = System.currentTimeMillis()
        val liveHdg = when {
            AppPrefs.mode.value == AppMode.CAR -> CarTrackingService.status.value.pos?.hdg ?: mapController.heading.roundToInt()
            else -> _userPos.value?.hdg ?: mapController.heading.roundToInt()
        }.coerceIn(-1, 360)

        // Smart Auto-Deduplication: if the same hazard type is already marked within 45m, confirm it (+1) instead of duplicating!
        val duplicate = _roadHazards.value.firstOrNull { existing ->
            existing.type == type && GeoMath.meters(lat, lng, existing.lat, existing.lng) <= 45.0
        }
        if (duplicate != null) {
            warnedHazardAt[duplicate.id] = now
            confirmRoadHazard(duplicate.id, silent = true)
            emitToast("✅ تم تأكيد «${type.label}» في هذا الموقع (${duplicate.confirmCount + 1} تأكيدات)")
            VoiceEngine.say("تم تأكيد ${type.voicePhrase} في هذا الموقع", urgent = true)
            return
        }

        val convoyCode = if (_convoy.value.active) _convoy.value.code else ""
        val reporterName = AppPrefs.convoyDisplayName.trim()
            .ifEmpty { AppPrefs.carName.trim() }
            .ifEmpty { "سائق سيارتي" }
            .take(40)
        val hazardId = "haz_${now}_${(1000..9999).random()}"

        val newHazard = RoadHazard(
            id = hazardId,
            userId = activeUid.ifBlank { "local" },
            reporterName = reporterName,
            type = type,
            note = note.trim().take(80),
            lat = lat,
            lng = lng,
            hdg = liveHdg,
            convoyCode = convoyCode,
            confirmCount = 1,
            goneCount = 0,
            recordedAt = now
        )

        // Suppress self-warning right after dropping; will re-arm once user moves > 550m away
        warnedHazardAt[hazardId] = now
        knownHazardIds.add(hazardId)

        // Optimistic immediate map & offline cache update
        MapStyleEngine.setOverlay("hazards", true)
        val updated = (listOf(newHazard) + _roadHazards.value).distinctBy { it.id }
        _roadHazards.value = updated
        mapController.updateHazards(updated, _convoy.value.code)
        viewModelScope.launch(Dispatchers.IO) {
            AppPrefs.saveCachedHazards(updated)
        }

        val convoyMsg = if (convoyCode.isNotEmpty()) " وإرساله للقافلة" else " للجميع"
        emitToast("⚠️ تم حفظ «${type.label}» على الخريطة$convoyMsg ✅")
        VoiceEngine.say("تم حفظ ${type.voicePhrase} على الخريطة$convoyMsg", urgent = true)

        if (activeUid.isNotBlank()) {
            viewModelScope.launch {
                val res = fsRepo.createRoadHazard(
                    hazardId = hazardId,
                    reporterName = reporterName,
                    type = type.id,
                    note = newHazard.note,
                    lat = lat,
                    lng = lng,
                    hdg = liveHdg,
                    convoyCode = convoyCode,
                    recordedAt = now
                )
                if (res.isFailure) {
                    emitToast("تم الحفظ محلياً — سيتزامن للجميع فور توفر الإنترنت")
                }
            }
        } else {
            emitToast("تم الحفظ محلياً — سجّل بحساب Google لمشاركته مع الجميع")
        }
    }

    fun confirmRoadHazard(hazardId: String, silent: Boolean = false) {
        val voteKey = "c_$hazardId"
        if (!votedHazardIds.add(voteKey)) {
            if (!silent) emitToast("سبق وأكّدت هذا التنبيه 👍")
            return
        }
        // Optimistic UI update
        val updated = _roadHazards.value.map { h ->
            if (h.id == hazardId) h.copy(confirmCount = h.confirmCount + 1) else h
        }
        _roadHazards.value = updated
        _selectedHazard.value = _selectedHazard.value?.let { if (it.id == hazardId) it.copy(confirmCount = it.confirmCount + 1) else it }
        if (_activeHazardWarning.value?.hazard?.id == hazardId) {
            dismissActiveHazardWarning()
        }
        if (!silent) emitToast("👍 شكراً! تم تأكيد وجود التنبيه للسائقين")
        if (activeUid.isNotBlank()) {
            viewModelScope.launch { fsRepo.voteRoadHazard(hazardId, confirm = true) }
        }
    }

    fun markRoadHazardGone(hazardId: String) {
        val voteKey = "g_$hazardId"
        if (!votedHazardIds.add(voteKey)) {
            emitToast("سبق وبلّغت عن زوال هذا التنبيه")
            return
        }
        val now = System.currentTimeMillis()
        val updated = _roadHazards.value.map { h ->
            if (h.id == hazardId) h.copy(goneCount = h.goneCount + 1) else h
        }.filter { it.isActive(now) }
        _roadHazards.value = updated
        if (updated.none { it.id == hazardId }) {
            _selectedHazard.value = null
            if (MapStyleEngine.config.value.has("hazards")) {
                mapController.updateHazards(updated, _convoy.value.code)
            }
        }
        if (_activeHazardWarning.value?.hazard?.id == hazardId) {
            dismissActiveHazardWarning()
        }
        emitToast("✅ شكراً! تم تسجيل أن العائق لم يعد موجوداً")
        if (activeUid.isNotBlank()) {
            viewModelScope.launch { fsRepo.voteRoadHazard(hazardId, confirm = false) }
        }
    }

    fun deleteRoadHazard(hazardId: String) {
        val updated = _roadHazards.value.filterNot { it.id == hazardId }
        _roadHazards.value = updated
        if (_selectedHazard.value?.id == hazardId) _selectedHazard.value = null
        if (_activeHazardWarning.value?.hazard?.id == hazardId) _activeHazardWarning.value = null
        if (MapStyleEngine.config.value.has("hazards")) {
            mapController.updateHazards(updated, _convoy.value.code)
        }
        viewModelScope.launch(Dispatchers.IO) { AppPrefs.saveCachedHazards(updated) }
        emitToast("🗑️ تم حذف نقطة التحذير")
        if (activeUid.isNotBlank()) {
            viewModelScope.launch { fsRepo.deleteRoadHazard(hazardId) }
        }
    }

    private fun shortestAngleDiff(a: Double, b: Double): Double {
        var d = (b - a + 540.0) % 360.0 - 180.0
        if (d < -180.0) d += 360.0
        return kotlin.math.abs(d)
    }

    private fun checkRoadHazardProximity(lat: Double, lng: Double, kmh: Int, headingDeg: Int) {
        val list = _roadHazards.value
        if (list.isEmpty()) return

        val now = System.currentTimeMillis()
        // Speed-adaptive alert radius: 400m on highways (>= 70 km/h), 300m in city/desert (< 70 km/h)
        val alertRadiusM = if (kmh >= 70) 400.0 else 300.0
        val useHeadingCone = kmh >= 12 && headingDeg in 0..360
        val effectiveRadiusM = if (kmh < 12) 250.0 else alertRadiusM

        var nearest: RoadHazard? = null
        var nearestDist = Double.POSITIVE_INFINITY

        for (h in list) {
            val dist = GeoMath.meters(lat, lng, h.lat, h.lng)
            // Re-arm hazard cleanly once driver moves > 550m away so future passes always alert!
            if (dist > 550.0) {
                warnedHazardAt.remove(h.id)
                if (dismissedWarningHazardId == h.id) dismissedWarningHazardId = null
                continue
            }
            if (dist > effectiveRadiusM) continue

            if (useHeadingCone) {
                val brgToHazard = GeoMath.bearing(lat, lng, h.lat, h.lng)
                // Only warn for hazards genuinely ahead within ±75° cone of travel direction
                if (shortestAngleDiff(headingDeg.toDouble(), brgToHazard) > 75.0) continue
            }

            if (dist < nearestDist) {
                nearestDist = dist
                nearest = h
            }
        }

        val hit = nearest
        if (hit == null) {
            val cur = _activeHazardWarning.value
            if (cur != null && !cur.fromConvoy) {
                _activeHazardWarning.value = null
            }
            return
        }

        val isConvoy = _convoy.value.active && hit.convoyCode.equals(_convoy.value.code, ignoreCase = true)
        if (dismissedWarningHazardId != hit.id) {
            _activeHazardWarning.value = ActiveHazardWarning(
                hazard = hit,
                distanceM = nearestDist.roundToInt(),
                fromConvoy = isConvoy
            )
        }

        val lastSpoken = warnedHazardAt[hit.id] ?: 0L
        if (now - lastSpoken >= 90_000L && VoiceEngine.hazardAlert.value) {
            warnedHazardAt[hit.id] = now
            val distPhrase = VoiceEngine.formatArabicDistance(nearestDist)
            val prefix = if (isConvoy) "انتبه، تحذير القافلة، " else "انتبه، "
            VoiceEngine.say("$prefix${hit.type.voicePhrase} أمامك بعد $distPhrase", urgent = true)
        }
    }

    // ============================================================================================
    // SMART AI ADVISOR («مستشار سيارتي الذكي») + DESERT SOS + LONG-DRIVE REST REMINDER
    // ============================================================================================

    private fun trackContinuousDriving(kmh: Int) {
        val now = System.currentTimeMillis()
        if (kmh >= 20) {
            if (continuousDriveStartMs == 0L || (lastDriveMovingMs > 0L && now - lastDriveMovingMs > 12 * 60_000L)) {
                continuousDriveStartMs = now
            }
            lastDriveMovingMs = now
            val mins = ((now - continuousDriveStartMs) / 60_000L).toInt()
            if (mins >= 120 && now >= longDriveAlertCooldownUntilMs && _longDriveMinutes.value == null) {
                _longDriveMinutes.value = mins
                longDriveAlertCooldownUntilMs = now + 45 * 60_000L
                VoiceEngine.say("تسوق منذ ساعتين متواصلتين، أنصحك بالتوقف عشر دقائق للراحة والقهوة، سلامتك تهمنا")
            }
        } else if (lastDriveMovingMs > 0L && now - lastDriveMovingMs > 12 * 60_000L) {
            continuousDriveStartMs = 0L
            _longDriveMinutes.value = null
        }
    }

    fun dismissLongDriveReminder() {
        _longDriveMinutes.value = null
        longDriveAlertCooldownUntilMs = System.currentTimeMillis() + 60 * 60_000L
    }

    private suspend fun buildDrivingContextSnapshot(): String {
        val origin = currentUserOrigin()
        val cam = mapController.camera.value
        val lat = origin?.first ?: cam.lat
        val lng = origin?.second ?: cam.lng
        val spd = _speed.value.speed
        val navSt = _nav.value
        val convoySt = _convoy.value
        val solar = DesertGuideEngine.computeSolarAndPrayer(lat, lng)
        val tower = TowersRepo.nearestCached(lat, lng, _towerOperatorFilter.value)
        val towerStr = if (tower != null) {
            val d = GeoMath.meters(lat, lng, tower.lat, tower.lng)
            val b = GeoMath.bearing(lat, lng, tower.lat, tower.lng)
            "${tower.displayLabel} على بُعد ${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}"
        } else "غير محدد محلياً"
        return buildString {
            appendLine("- الموقع: ${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}")
            appendLine("- السرعة الحالية: $spd كم/س")
            appendLine("- الإضاءة والغروب: ${solar.daylightHint} (المغرب ${solar.maghrib})")
            appendLine("- أقرب برج اتصال: $towerStr")
            if (navSt.active && navSt.dest != null) {
                appendLine("- الملاحة النشطة نحو: ${navSt.dest.name} (متبقي ${GeoMath.fmtDist(navSt.remaining)})")
            }
            if (convoySt.active) {
                appendLine("- القافلة النشطة: ${convoySt.roomName} (${convoySt.members.size} سيارات)")
            }
        }
    }

    private var advisorPlacesJob: Job? = null

    private fun enrichAdvisorReplyWithLivePlaces(
        aiMsgId: Long,
        query: String,
        updateFloatingCard: Boolean
    ) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return
        advisorPlacesJob?.cancel()
        advisorPlacesJob = viewModelScope.launch {
            val origin = currentUserOrigin() ?: (mapController.camera.value.lat to mapController.camera.value.lng)
            val places = runCatching {
                GeoAndRouting.search(cleanQuery, origin.first, origin.second)
            }.getOrDefault(emptyList()).take(5)

            _advisor.value = _advisor.value.let { st ->
                val updatedMessages = st.chatMessages.map { m ->
                    if (m.id == aiMsgId) {
                        m.copy(suggestedPlaces = places, searchingPlaces = false)
                    } else m
                }
                val updatedCard = if (updateFloatingCard && st.floatingCard != null) {
                    st.floatingCard.copy(suggestedPlaces = places, searchingPlaces = false)
                } else st.floatingCard
                st.copy(floatingCard = updatedCard, chatMessages = updatedMessages)
            }
        }
    }

    fun askSmartAdvisor(query: String, speakReply: Boolean = true, showFloatingCard: Boolean = true) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        advisorJob?.cancel()
        advisorPlacesJob?.cancel()
        advisorJob = viewModelScope.launch {
            val userMsg = AdvisorChatMessage(isUser = true, text = clean)
            _advisor.value = _advisor.value.copy(
                loading = true,
                error = null,
                chatMessages = (_advisor.value.chatMessages + userMsg).takeLast(14)
            )
            runCatching {
                val snapshot = buildDrivingContextSnapshot()
                SayaratiAiAdvisor.askDrivingAssistant(clean, snapshot)
            }.onSuccess { rawReply ->
                val shouldSearchPlaces = rawReply.actionType == AdvisorActionType.SEARCH_PLACE ||
                    rawReply.actionType == AdvisorActionType.SEARCH_NEARBY_CATEGORY
                val searchQuery = rawReply.actionQuery.ifBlank { clean }
                val reply = if (shouldSearchPlaces) {
                    rawReply.copy(actionQuery = searchQuery, searchingPlaces = true)
                } else rawReply
                val aiMsgId = System.currentTimeMillis() + 1L
                val aiMsg = AdvisorChatMessage(
                    id = aiMsgId,
                    isUser = false,
                    text = reply.detailText.ifBlank { reply.spokenSummary },
                    actionType = reply.actionType,
                    actionQuery = reply.actionQuery,
                    actionLabel = reply.actionLabel,
                    searchingPlaces = shouldSearchPlaces
                )
                _advisor.value = _advisor.value.copy(
                    loading = false,
                    error = null,
                    floatingCard = if (showFloatingCard) reply else _advisor.value.floatingCard,
                    chatMessages = (_advisor.value.chatMessages + aiMsg).takeLast(14)
                )
                if (shouldSearchPlaces) {
                    enrichAdvisorReplyWithLivePlaces(
                        aiMsgId = aiMsgId,
                        query = searchQuery,
                        updateFloatingCard = showFloatingCard
                    )
                }
                if (speakReply && reply.spokenSummary.isNotBlank()) {
                    VoiceEngine.sayAdvisorReply(reply.spokenSummary)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                android.util.Log.e("SayaratiVM", "askSmartAdvisor failed", err)
                val msg = SayaratiAiAdvisor.formatAdvisorError(err)
                _advisor.value = _advisor.value.copy(loading = false, error = msg)
            }
        }
    }

    fun askSmartAdvisorAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        speakReply: Boolean = true,
        showFloatingCard: Boolean = true
    ) {
        if (audioBytes.size < 512) {
            reportAdvisorError("التسجيل الصوتي قصير جداً — حاول مرة ثانية")
            return
        }
        advisorJob?.cancel()
        advisorPlacesJob?.cancel()
        advisorJob = viewModelScope.launch {
            _advisor.value = _advisor.value.copy(loading = true, error = null)
            runCatching {
                val snapshot = buildDrivingContextSnapshot()
                SayaratiAiAdvisor.askDrivingAssistantAudio(audioBytes, mimeType, snapshot)
            }.onSuccess { rawReply ->
                val heard = rawReply.userTranscript.ifBlank { "رسالة صوتية" }
                val shouldSearchPlaces = rawReply.actionType == AdvisorActionType.SEARCH_PLACE ||
                    rawReply.actionType == AdvisorActionType.SEARCH_NEARBY_CATEGORY
                val searchQuery = rawReply.actionQuery.ifBlank { rawReply.userTranscript }
                val reply = if (shouldSearchPlaces && searchQuery.isNotBlank()) {
                    rawReply.copy(actionQuery = searchQuery, searchingPlaces = true)
                } else rawReply
                val nowId = System.currentTimeMillis()
                val userMsg = AdvisorChatMessage(id = nowId, isUser = true, text = "🎤 $heard")
                val aiMsgId = nowId + 1L
                val aiMsg = AdvisorChatMessage(
                    id = aiMsgId,
                    isUser = false,
                    text = reply.detailText.ifBlank { reply.spokenSummary },
                    actionType = reply.actionType,
                    actionQuery = reply.actionQuery,
                    actionLabel = reply.actionLabel,
                    searchingPlaces = shouldSearchPlaces && searchQuery.isNotBlank()
                )
                _advisor.value = _advisor.value.copy(
                    loading = false,
                    error = null,
                    floatingCard = if (showFloatingCard) reply else _advisor.value.floatingCard,
                    chatMessages = (_advisor.value.chatMessages + userMsg + aiMsg).takeLast(14)
                )
                if (shouldSearchPlaces && searchQuery.isNotBlank()) {
                    enrichAdvisorReplyWithLivePlaces(
                        aiMsgId = aiMsgId,
                        query = searchQuery,
                        updateFloatingCard = showFloatingCard
                    )
                }
                if (speakReply && reply.spokenSummary.isNotBlank()) {
                    VoiceEngine.sayAdvisorReply(reply.spokenSummary)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                android.util.Log.e("SayaratiVM", "askSmartAdvisorAudio failed", err)
                val msg = SayaratiAiAdvisor.formatAdvisorError(err)
                _advisor.value = _advisor.value.copy(loading = false, error = msg)
            }
        }
    }

    fun dismissAdvisorCarCard() {
        _advisor.value = _advisor.value.copy(floatingCard = null)
    }

    fun clearAdvisorError() {
        _advisor.value = _advisor.value.copy(error = null)
    }

    fun reportAdvisorError(message: String) {
        val clean = message.trim()
        if (clean.isNotEmpty()) {
            _advisor.value = _advisor.value.copy(loading = false, error = clean)
        }
    }

    fun runKashtaAdvisorBriefing() {
        viewModelScope.launch {
            val origin = currentUserOrigin()
            val cam = mapController.camera.value
            val lat = origin?.first ?: cam.lat
            val lng = origin?.second ?: cam.lng
            _advisor.value = _advisor.value.copy(kashtaLoading = true, error = null)
            runCatching {
                val weather = DesertGuideEngine.fetchWeather(lat, lng)
                val solar = DesertGuideEngine.computeSolarAndPrayer(lat, lng)
                val tower = TowersRepo.nearestCached(lat, lng, _towerOperatorFilter.value)
                    ?: TowersRepo.nearest(lat, lng, _towerOperatorFilter.value, getApplication())
                val towerDesc = if (tower != null) {
                    val d = GeoMath.meters(lat, lng, tower.lat, tower.lng)
                    val b = GeoMath.bearing(lat, lng, tower.lat, tower.lng)
                    "${tower.displayLabel} على مسافة ${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}"
                } else "لا يوجد برج معروف قريب — تغطية ضعيفة متوقعة"
                val weatherDesc = if (weather != null) {
                    "الحرارة ${weather.tempC}° (المحسوسة ${weather.feelsLikeC}°)، الرياح ${weather.windKmh} كم/س ${weather.windDirArabic}، الرطوبة ${weather.humidityPct}%، احتمال المطر ${weather.rainProbPct}%، الحالة: ${weather.description}"
                } else "الطقس غير متوفر حالياً"
                val ctx = """
                    الموقع: ${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}
                    الطقس الحي: $weatherDesc
                    الضوء والغروب: ${solar.daylightHint} (الغروب ${solar.maghrib}، الفجر ${solar.fajr})
                    أقرب برج اتصال: $towerDesc
                    القافلة: ${if (_convoy.value.active) "نشطة (${_convoy.value.members.size} سيارات)" else "سيارة منفردة"}
                """.trimIndent()
                SayaratiAiAdvisor.analyzeKashtaReadiness(ctx)
            }.onSuccess { briefing ->
                _advisor.value = _advisor.value.copy(kashtaLoading = false, kashtaBriefing = briefing)
                if (briefing.spokenSummary.isNotBlank()) {
                    VoiceEngine.sayAdvisorReply(briefing.spokenSummary)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _advisor.value = _advisor.value.copy(
                    kashtaLoading = false,
                    error = "تعذّر تحليل جاهزية الكشتة — تأكد من الاتصال بالإنترنت."
                )
            }
        }
    }

    fun compareCurrentSearchPlaces() {
        val st = _searchMap.value
        if (st.results.size < 2) return
        viewModelScope.launch {
            _advisor.value = _advisor.value.copy(compareLoading = true, error = null)
            runCatching {
                val queryLabel = st.category?.label ?: st.query.ifBlank { "أماكن قريبة" }
                val lines = st.results.take(8).mapIndexed { idx, p ->
                    val distStr = p.dist?.let { GeoMath.fmtDist(it) } ?: "غير معروف"
                    val ratingStr = p.communityRating?.let { "تقييم ${"%.1f".format(Locale.US, it)}" } ?: "إقبال ${p.popularityPct}%"
                    val feats = p.features.joinToString("، ")
                    "${idx + 1}. ${p.name} | المسافة: $distStr | $ratingStr | ${p.popularityLabel} ${if (feats.isNotBlank()) "| $feats" else ""}"
                }.joinToString("\n")
                SayaratiAiAdvisor.compareSearchPlaces(queryLabel, lines)
            }.onSuccess { comp ->
                _advisor.value = _advisor.value.copy(compareLoading = false, placeComparison = comp)
                if (comp.spokenSummary.isNotBlank()) {
                    VoiceEngine.sayAdvisorReply(comp.spokenSummary)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _advisor.value = _advisor.value.copy(
                    compareLoading = false,
                    error = "تعذّر مقارنة الخيارات حالياً."
                )
                emitToast("تعذّر مقارنة الأماكن بالذكاء الاصطناعي")
            }
        }
    }

    fun clearPlaceComparison() {
        _advisor.value = _advisor.value.copy(placeComparison = null)
    }

    fun analyzeCarIssue(description: String, photo: Bitmap?) {
        if (description.isBlank() && photo == null) return
        viewModelScope.launch {
            _advisor.value = _advisor.value.copy(issueLoading = true, error = null)
            runCatching {
                SayaratiAiAdvisor.analyzeCarIssueOrWarningLight(description.trim(), photo)
            }.onSuccess { advice ->
                _advisor.value = _advisor.value.copy(issueLoading = false, carIssueAdvice = advice)
                if (advice.spokenSummary.isNotBlank()) {
                    VoiceEngine.sayAdvisorReply(advice.spokenSummary)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _advisor.value = _advisor.value.copy(
                    issueLoading = false,
                    error = "تعذّر تحليل المشكلة — تأكد من الاتصال بالإنترنت وحاول مرة أخرى."
                )
            }
        }
    }

    fun analyzeLiveConvoy() {
        val c = _convoy.value
        if (!c.active) return
        viewModelScope.launch {
            _advisor.value = _advisor.value.copy(convoyLoading = true, error = null)
            runCatching {
                val origin = currentUserOrigin()
                val snapshot = buildString {
                    appendLine("اسم القافلة: ${c.roomName} (${c.members.size} سيارات)")
                    c.members.forEach { m ->
                        val dist = if (origin != null && (m.lat != 0.0 || m.lng != 0.0)) {
                            GeoMath.fmtDist(GeoMath.meters(origin.first, origin.second, m.lat, m.lng))
                        } else "غير محدد"
                        val statusLabel = when (m.status) {
                            "stuck" -> "غراز/طلب فزعة!"
                            "stop" -> "متوقف"
                            "gather" -> "دعوة تجمع"
                            else -> "طبيعي"
                        }
                        appendLine("- ${m.displayName}: المسافة عني $dist، السرعة ${m.spd} كم/س، الحالة: $statusLabel ${m.statusNote}")
                    }
                }
                SayaratiAiAdvisor.analyzeConvoyStatus(snapshot)
            }.onSuccess { advice ->
                _advisor.value = _advisor.value.copy(convoyLoading = false, convoyAdvice = advice)
                if (advice.spokenSummary.isNotBlank()) {
                    VoiceEngine.sayAdvisorReply(advice.spokenSummary)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _advisor.value = _advisor.value.copy(
                    convoyLoading = false,
                    error = "تعذّر تحليل حالة القافلة حالياً."
                )
            }
        }
    }

    fun analyzeTripWithAi(trip: TripRecord) {
        viewModelScope.launch {
            _advisor.value = _advisor.value.copy(
                tripSummaryLoading = true,
                tripSummaryTripId = trip.id,
                tripSummaryText = ""
            )
            val snap = buildString {
                appendLine("المسافة الإجمالية: ${GeoMath.fmtDist(trip.distanceMeters)}")
                appendLine("المدة: ${trip.durationMinutes} دقيقة")
                appendLine("أقصى سرعة مسجلة: ${trip.maxSpeedKmh} كم/س")
                appendLine("عدد نقاط المسار: ${trip.pts.size}")
            }
            runCatching {
                SayaratiAiAdvisor.analyzeTripStream(snap) { partial ->
                    _advisor.value = _advisor.value.copy(tripSummaryText = partial)
                }
            }.onSuccess { full ->
                _advisor.value = _advisor.value.copy(tripSummaryLoading = false, tripSummaryText = full)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _advisor.value = _advisor.value.copy(
                    tripSummaryLoading = false,
                    tripSummaryText = "ملخص رحلتك: مسافة ${GeoMath.fmtDist(trip.distanceMeters)} خلال ${trip.durationMinutes} دقيقة، وأقصى سرعة ${trip.maxSpeedKmh} كم/س."
                )
            }
        }
    }

    fun buildQuickDesertSosSnapshot(nearestTowerLine: String? = null): DesertSosSnapshot {
        val origin = currentUserOrigin()
        val cam = mapController.camera.value
        val lat = origin?.first ?: cam.lat
        val lng = origin?.second ?: cam.lng
        val accMeters = if (AppPrefs.mode.value == AppMode.CAR) {
            CarTrackingService.status.value.pos?.acc
        } else {
            _userPos.value?.acc
        }
        val dd = "${"%.5f".format(Locale.US, lat)}, ${"%.5f".format(Locale.US, lng)}"
        val dms = "${toDms(lat, 'N', 'S')}  ${toDms(lng, 'E', 'W')}"
        val start = _tripStart.value
        val startLine = start?.let {
            val d = GeoMath.meters(lat, lng, it.lat, it.lng)
            val b = GeoMath.bearing(lat, lng, it.lat, it.lng)
            "${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}"
        }
        val nearestPin = AppPrefs.pins.value.minByOrNull { GeoMath.meters(lat, lng, it.lat, it.lng) }
        val pinLine = nearestPin?.let {
            val d = GeoMath.meters(lat, lng, it.lat, it.lng)
            val b = GeoMath.bearing(lat, lng, it.lat, it.lng)
            "${it.icon} ${it.name} — ${GeoMath.fmtDist(d)} (${GeoMath.dirName(b)})"
        }
        return DesertSosSnapshot(
            lat = lat,
            lng = lng,
            ddCoords = dd,
            dmsCoords = dms,
            accuracyLabel = if (accMeters != null && accMeters > 0) "±$accMeters متر (GPS حي)" else "تقديري من الخريطة",
            nearestTowerLine = nearestTowerLine,
            tripStartLine = startLine,
            nearestPinLine = pinLine
        )
    }

    suspend fun buildDesertSosSnapshot(): DesertSosSnapshot {
        val base = buildQuickDesertSosSnapshot()
        val tower = TowersRepo.nearestCached(base.lat, base.lng, _towerOperatorFilter.value)
        val towerLine = tower?.let {
            val d = GeoMath.meters(base.lat, base.lng, it.lat, it.lng)
            val b = GeoMath.bearing(base.lat, base.lng, it.lat, it.lng)
            "${it.displayLabel} — ${GeoMath.fmtDist(d)} باتجاه ${GeoMath.dirName(b)}"
        }
        return base.copy(nearestTowerLine = towerLine)
    }

    private fun toDms(value: Double, posHem: Char, negHem: Char): String {
        val hem = if (value >= 0) posHem else negHem
        val absVal = kotlin.math.abs(value)
        val deg = absVal.toInt()
        val minFloat = (absVal - deg) * 60.0
        val min = minFloat.toInt()
        val sec = (minFloat - min) * 60.0
        return String.format(Locale.US, "%d°%02d'%04.1f\"%c", deg, min, sec, hem)
    }

    override fun onCleared() {
        runCatching { FirebaseAuth.getInstance().removeAuthStateListener(authStateListener) }
        stopPhoneHybridTracking()
        runCatching { ble.stopNearbyTagDiscovery() }
        runCatching { ble.stopScan() }
        runCatching { mapController.detach() }
        gnssMonitor.stop()
        super.onCleared()
    }
}

@RequiresApi(30)
private object VmLocationApi30 {
    @android.annotation.SuppressLint("MissingPermission")
    fun requestCurrent(
        context: Context,
        lm: LocationManager,
        provider: String,
        signal: CancellationSignal,
        onResult: (Location?) -> Unit
    ) {
        lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { loc ->
            onResult(loc)
        }
    }
}

@RequiresApi(31)
private object VmLocationApi31 {
    fun hasFusedProvider(allProviders: List<String>): Boolean =
        LocationManager.FUSED_PROVIDER in allProviders

    @android.annotation.SuppressLint("MissingPermission")
    fun getLastKnownFused(lm: LocationManager): Location? =
        runCatching { lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER) }.getOrNull()

    @android.annotation.SuppressLint("MissingPermission")
    fun requestFusedUpdates(context: Context, lm: LocationManager, listener: LocationListener) {
        val req = android.location.LocationRequest.Builder(750L)
            .setQuality(android.location.LocationRequest.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(450L)
            .setMinUpdateDistanceMeters(0f)
            .build()
        lm.requestLocationUpdates(
            LocationManager.FUSED_PROVIDER,
            req,
            ContextCompat.getMainExecutor(context),
            listener
        )
    }
}
