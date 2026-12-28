package com.example.sayarati

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.CloudClient
import com.example.sayarati.data.DesertGuideEngine
import com.example.sayarati.data.Keys
import com.example.sayarati.data.LocationLinkParser
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.data.OperationType
import com.example.sayarati.data.SayaratiFirestoreRepository
import com.example.sayarati.data.TrafficRoutingEngine
import com.example.sayarati.data.handleFirestoreError
import com.example.sayarati.model.DisplayMode
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.NavRoute
import com.example.sayarati.model.NavStep
import com.example.sayarati.model.Place
import com.example.sayarati.model.RoadHazard
import com.example.sayarati.model.RoadHazardType
import com.example.sayarati.model.TrafficSeverity
import com.example.sayarati.service.BeaconCodec
import com.example.sayarati.service.CarTrackingService
import com.example.sayarati.service.HumanArabicVoiceService
import com.example.sayarati.service.VoiceEngine
import com.example.sayarati.ui.viewmodel.SayaratiViewModel
import com.example.sayarati.ui.viewmodel.SearchQuickFilter
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SayaratiAuditRobolectricTest {

    @Test
    fun `application and main activity launch without startup crash`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("سيارتي", context.getString(R.string.app_name))

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "00000000-0000-0000-0000-000000000000")
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java, launchIntent)
            .create()
            .start()
            .resume()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }

    @OptIn(PublicPreviewAPI::class)
    @Test
    fun `firebase app auth firestore appcheck ai logic and viewmodel initialize cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        configureAppCheck(app, Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", "test-token"))

        val apps = FirebaseApp.getApps(app)
        assertTrue("FirebaseApp should initialize", apps.isNotEmpty())

        val auth = FirebaseAuth.getInstance()
        assertNotNull("FirebaseAuth instance should load cleanly", auth)

        val appCheck = FirebaseAppCheck.getInstance()
        assertNotNull(appCheck)
        assertNotNull(DebugAppCheckProviderFactory.getInstance())
        assertNotNull(RecaptchaAppCheckProviderFactory.getInstance("test-site-key"))

        val dbId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(dbId)
        assertNotNull("Firestore instance should load cleanly", db)

        val textModel = Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
        assertNotNull(textModel)

        val ttsModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Charon"))
            }
        )
        assertNotNull(ttsModel)

        val repo = SayaratiFirestoreRepository(app)
        val vm = SayaratiViewModel(app, repo, "test-uid-audit")
        assertNotNull(vm)
        val style = runBlocking { MapStyleEngine.resolveStyle(MapStyleEngine.config.value) }
        assertTrue("Map style should resolve", style.isNotBlank())
    }

    @Test
    fun `security guards reject unapproved redirect targets pairing URLs and email logging`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        configureAppCheck(app, null)

        // 1. Redirect validator must enforce HTTPS + strict Google Maps host allowlist
        assertNull(LocationLinkParser.validateRedirectTarget("http://maps.app.goo.gl/abc"))
        assertNull(LocationLinkParser.validateRedirectTarget("http://169.254.169.254/latest/meta-data"))
        assertNull(LocationLinkParser.validateRedirectTarget("https://169.254.169.254/latest/meta-data"))
        assertNull(LocationLinkParser.validateRedirectTarget("https://evil.example.com/maps"))
        assertNull(LocationLinkParser.validateRedirectTarget("https://google.com.evil.example/maps"))
        assertNotNull(LocationLinkParser.validateRedirectTarget("https://maps.app.goo.gl/xyz123"))
        assertNotNull(LocationLinkParser.validateRedirectTarget("https://maps.google.com/?q=24.7136,46.6753"))
        assertNotNull(LocationLinkParser.validateRedirectTarget("https://www.google.com/maps/place/Riyadh"))

        // 2. CloudClient Firebase RTDB host allowlist
        assertNull(CloudClient.validateFirebaseRtdbBase("http://169.254.169.254/latest/meta-data"))
        assertNull(CloudClient.validateFirebaseRtdbBase("https://evil.com/db"))
        assertNotNull(CloudClient.validateFirebaseRtdbBase("https://my-app-default-rtdb.firebaseio.com/"))

        // 3. Firestore error logger must not emit plaintext email key
        val errJson = handleFirestoreError(RuntimeException("permission denied"), OperationType.GET, "cars/test")
        val parsedErr = JSONObject(errJson)
        val authInfo = parsedErr.getJSONObject("authInfo")
        assertFalse("Email must be redacted from Firestore error logs", authInfo.has("email"))
        assertTrue("hasEmail boolean flag should exist", authInfo.has("hasEmail"))

        // 4. QR pairing parser rejects invalid car IDs and untrusted DB endpoints
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "test-uid-sec")
        assertFalse(vm.applyPairJson("""{"id":"../bad/id","name":"Car","db":"https://evil.com"}""", silent = true))
        assertFalse(vm.applyPairJson("""{"id":"car_12345","name":"Car","db":"http://127.0.0.1:8080"}""", silent = true))
        assertTrue(vm.applyPairJson("""{"id":"car_12345","name":"سيارتي","uid":"owner_uid_1"}""", silent = true))
        vm.unpairCar()
    }

    @Test
    fun `all core tabs commands viewmodel actions and engines run cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Keys.init(app)
        AppPrefs.init(app)
        VoiceEngine.init(app)
        HumanArabicVoiceService.init(app)

        val dist = GeoMath.meters(24.7136, 46.6753, 24.7236, 46.6853)
        assertTrue(dist > 1000.0 && dist < 2000.0)

        val solar = DesertGuideEngine.computeSolarAndPrayer(24.7136, 46.6753)
        assertTrue(solar.maghrib.isNotBlank())

        val tag = BeaconCodec.meshTagOf("sample-uid-123")
        assertEquals(20, tag.length)

        val parsed = LocationLinkParser.parseSync("https://maps.google.com/?q=24.7136,46.6753")
        assertNotNull(parsed)
        assertEquals(24.7136, parsed!!.lat, 0.0001)

        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "test-uid-tabs")

        // Display mode & follow controls
        vm.setDisplayMode(DisplayMode.DAY)
        assertEquals(DisplayMode.DAY, AppPrefs.displayMode.value)
        vm.cycleDisplayMode()
        assertEquals(DisplayMode.NIGHT, AppPrefs.displayMode.value)
        vm.setDisplayMode(DisplayMode.AUTO)

        vm.pauseFollow()
        vm.engageFollow()
        vm.cycleFollow()

        // Search overlay commands
        val samplePlaces = listOf(
            Place("كوفي عنوان القهوة", "كوفي • الرياض", 24.7136, 46.6753, categoryLabel = "كوفي"),
            Place("محطة الدريس", "محطة وقود • الرياض", 24.7210, 46.6800, categoryLabel = "وقود")
        )
        vm.showPlacesOnMap("كوفي", samplePlaces)
        assertEquals(2, vm.searchMap.value.results.size)
        vm.selectSearchResult(1, zoomToPin = false)
        assertEquals(1, vm.searchMap.value.selectedIndex)
        vm.setSearchFilter(SearchQuickFilter.OPEN_NOW)
        vm.toggleSearchSort()
        vm.clearMapSearch()
        assertTrue(vm.searchMap.value.results.isEmpty())

        // Trip, Back-to-start, Pin, Speed fallback & Desert SOS commands
        vm.startNewTrip()
        vm.togglePhoneRecording()
        vm.toggleBackMode()
        vm.updateSpeedFallback(90)
        vm.dismissLongDriveReminder()
        vm.dismissAdvisorCarCard()
        val sos = vm.buildQuickDesertSosSnapshot()
        assertTrue(sos.ddCoords.isNotBlank())
        assertTrue(sos.dmsCoords.isNotBlank())
        assertTrue(vm.buildEmergencySmsBody(isPhone = true).isNotBlank())

        vm.addPin("مخيم الثمامة", 25.2200, 46.6100, "camp")
        val addedPin = AppPrefs.pins.value.firstOrNull { it.name == "مخيم الثمامة" }
        assertNotNull(addedPin)
        vm.updatePinIcon(addedPin!!.id, "home")
        vm.removePin(addedPin.id)

        // Foreground service safely no-ops without location permission
        CarTrackingService.start(app)
    }

    @Test
    fun `traffic routing engine polyline decoder calibration and favorite shortcuts work accurately`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Keys.init(app)
        AppPrefs.init(app)

        // 1. Optional Traffic API keys persist cleanly
        Keys.set("tomtom", "test_tomtom_key_123")
        Keys.set("google_routes", "test_google_routes_key_456")
        assertEquals("test_tomtom_key_123", Keys.tomTom)
        assertEquals("test_google_routes_key_456", Keys.googleRoutes)
        Keys.set("tomtom", "")
        Keys.set("google_routes", "")

        // 2. Google Encoded Polyline decoder (standard reference example)
        val decoded = TrafficRoutingEngine.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].first, 0.01)
        assertEquals(-120.2, decoded[0].second, 0.01)

        // 3. Smart traffic model adds rush-hour & community hazard traffic delay + segments
        val pts = (0..12).map { i -> (24.7000 + i * 0.01) to (46.6700 + i * 0.004) }
        val cum = pts.indices.map { it * 1150.0 }
        val baseRoute = NavRoute(
            pts = pts,
            cum = cum,
            steps = listOf(
                NavStep("اتجه شمالاً", "straight", pts[0].first, pts[0].second, vi = 0),
                NavStep("انعطف يميناً", "right", pts[4].first, pts[4].second, vi = 4),
                NavStep("انعطف يساراً", "left", pts[8].first, pts[8].second, vi = 8),
                NavStep("وصلت", "arrive", pts.last().first, pts.last().second, vi = pts.lastIndex)
            ),
            distance = 13_800.0,
            duration = 1200.0 // 20 min free-flow
        )
        val trafficHazard = RoadHazard(
            id = "hz_traffic_1",
            userId = "driver_1",
            reporterName = "خالد",
            type = RoadHazardType.TRAFFIC,
            note = "زحام شديد",
            lat = pts[6].first,
            lng = pts[6].second,
            confirmCount = 3,
            recordedAt = System.currentTimeMillis()
        )
        val peakCal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.TUESDAY)
            set(java.util.Calendar.HOUR_OF_DAY, 17)
            set(java.util.Calendar.MINUTE, 0)
        }
        val rushHourEnriched = TrafficRoutingEngine.applySmartTrafficModel(
            route = baseRoute,
            activeHazards = listOf(trafficHazard),
            nowCalendar = peakCal
        )
        assertTrue("Rush-hour + traffic hazard must increase duration significantly", rushHourEnriched.duration > baseRoute.duration + 600.0)
        assertTrue("Traffic delay should be recorded", rushHourEnriched.trafficDelaySeconds > 600.0)
        assertTrue("Traffic segments should be generated for map coloring", rushHourEnriched.trafficSegments.isNotEmpty())
        assertTrue(
            "Overall traffic severity should be HEAVY or SEVERE during peak with traffic hotspot",
            rushHourEnriched.overallTrafficSeverity == TrafficSeverity.HEAVY ||
                rushHourEnriched.overallTrafficSeverity == TrafficSeverity.SEVERE
        )

        // 4. Live speed ETA calibration increases remaining time when creeping slowly in congestion
        val slowCalibrated = TrafficRoutingEngine.calibrateRemainingDuration(rushHourEnriched, 6000.0, liveSpeedKmh = 12)
        val fastCalibrated = TrafficRoutingEngine.calibrateRemainingDuration(rushHourEnriched, 6000.0, liveSpeedKmh = 95)
        assertTrue("Slow live speed should estimate longer ETA than fast live speed", slowCalibrated > fastCalibrated)

        // 5. Home & Work shortcuts and prioritized saved-pin search
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "test-uid-traffic")
        vm.saveHomeOrWorkPin("home", 24.7500, 46.7100)
        vm.saveHomeOrWorkPin("work", 24.6900, 46.6800)
        assertNotNull("Home pin should be discoverable", vm.findHomePin())
        assertNotNull("Work pin should be discoverable", vm.findWorkPin())
        val homeMatches = vm.searchSavedPins("البيت", 24.7000 to 46.6700)
        assertTrue("Searching 'البيت' must return saved home pin immediately", homeMatches.any { it.icon == "🏠" })
        val workMatches = vm.searchSavedPins("الدوام", 24.7000 to 46.6700)
        assertTrue("Searching 'الدوام' must return saved work pin immediately", workMatches.any { it.icon == "💼" })
        vm.dismissSmartCommute()
        assertNull(vm.smartCommute.value)
        vm.dismissFasterRoute()
        assertNull(vm.nav.value.fasterRoute)
    }

    @Test
    fun navigationControlsTrafficColorsAndManualTrailRecordingTest() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        com.example.sayarati.service.CarTrackingService.setTrailRecording(false)
        val vm = SayaratiViewModel(app, SayaratiFirestoreRepository(app), "test-uid-controls")

        // 1. Trail recording MUST start OFF on launch and toggle cleanly ON/OFF
        assertFalse("Trail recording must be OFF on app startup", vm.trailRecording.value)
        assertFalse("phoneRecording alias must also be OFF on startup", vm.phoneRecording.value)
        vm.toggleTrailRecording()
        assertTrue("Trail recording should turn ON when user toggles it", vm.trailRecording.value)
        vm.toggleTrailRecording()
        assertFalse("Trail recording should turn OFF when user stops it", vm.trailRecording.value)

        // 2. 3D navigation mode toggles cleanly between 2D and 3D
        assertFalse("3D mode starts off (2D)", vm.mapController.is3dMode.value)
        vm.toggleNavigation3d()
        assertTrue("3D mode should activate on toggleNavigation3d()", vm.mapController.is3dMode.value)
        vm.toggleNavigation3d()
        assertFalse("3D mode should return to 2D on second toggle", vm.mapController.is3dMode.value)

        // 3. Route traffic color palette: Free=Blue, Moderate=Yellow, Heavy/Severe=Red
        assertEquals(
            "#2563EB",
            com.example.sayarati.ui.map.SayMapController.trafficColorHexFor(TrafficSeverity.FREE)
        )
        assertEquals(
            "#FACC15",
            com.example.sayarati.ui.map.SayMapController.trafficColorHexFor(TrafficSeverity.MODERATE)
        )
        assertEquals(
            "#EF4444",
            com.example.sayarati.ui.map.SayMapController.trafficColorHexFor(TrafficSeverity.HEAVY)
        )
        assertEquals(
            "#991B1B",
            com.example.sayarati.ui.map.SayMapController.trafficColorHexFor(TrafficSeverity.SEVERE)
        )
    }

    @Test
    fun namaaSaudiVoiceAndColloquialPhrasingTest() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        com.example.sayarati.service.HumanArabicVoiceService.init(app)

        // 1. NAMAA Saudi Voice is the default active persona with colloquial Saudi ON
        assertEquals(
            com.example.sayarati.service.HumanArabicVoiceService.NAMAA_PERSONA_ID,
            com.example.sayarati.service.HumanArabicVoiceService.selectedPersonaId.value
        )
        assertTrue(
            "Colloquial Saudi dialect should be ON by default",
            com.example.sayarati.service.HumanArabicVoiceService.colloquialSaudi.value
        )

        // 2. Colloquial Saudi phraser turns Fus'ha navigation phrases into natural Saudi dialect
        val turn = com.example.sayarati.service.SaudiColloquialPhraser.toSaudiColloquial("بعد مئتي متر، انعطف يميناً")
        assertTrue("Expected Saudi 'ميتين متر' in: $turn", turn.contains("ميتين متر"))
        assertTrue("Expected Saudi 'خذ يمين' in: $turn", turn.contains("خذ يمين"))

        val saher = com.example.sayarati.service.SaudiColloquialPhraser.toSaudiColloquial("انتبه، أمامك كاميرا ساهر")
        assertTrue("Expected Saudi 'قدامك كاميرا ساهر' in: $saher", saher.contains("قدامك كاميرا ساهر"))

        val straight = com.example.sayarati.service.SaudiColloquialPhraser.toSaudiColloquial("استمر للأمام")
        assertTrue("Expected Saudi 'كمّل سيده' in: $straight", straight.contains("كمّل سيده"))

        // 3. Gradio 5 /gradio_api/info self-discovery & SSE audio URL extraction
        assertEquals(
            com.example.sayarati.service.VoiceCueSlot.TURN_RIGHT,
            com.example.sayarati.service.VoiceCueSlot.matchFilename("pack/turn_right.mp3")
        )
        assertEquals(
            com.example.sayarati.service.VoiceCueSlot.BUMP,
            com.example.sayarati.service.VoiceCueSlot.matchFilename("مطب.mp3")
        )
        assertEquals(
            com.example.sayarati.service.VoiceCueSlot.SAHER,
            com.example.sayarati.service.VoiceCueSlot.matchFilename("speed_camera.ogg")
        )
        assertEquals(
            "https://drive.google.com/uc?export=download&id=ABC123xyz",
            com.example.sayarati.service.CustomSaudiVoicePack.normalizeDirectZipUrl(
                "https://drive.google.com/file/d/ABC123xyz/view?usp=sharing"
            )
        )
    }

    @Test
    fun saudiHumorEngineCooldownAndToggleTest() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        com.example.sayarati.service.HumanArabicVoiceService.init(app)
        com.example.sayarati.service.SaudiHumorEngine.resetCooldownForTest()

        // 1. Humor toggle defaults to ON and switches cleanly ON/OFF
        assertTrue(
            "Saudi humor should be ON by default",
            com.example.sayarati.service.HumanArabicVoiceService.humorEnabled.value
        )
        com.example.sayarati.service.HumanArabicVoiceService.setHumorEnabled(false)
        assertFalse(com.example.sayarati.service.HumanArabicVoiceService.humorEnabled.value)
        com.example.sayarati.service.HumanArabicVoiceService.setHumorEnabled(true)
        assertTrue(com.example.sayarati.service.HumanArabicVoiceService.humorEnabled.value)

        // 2. Leading distance prefix is preserved while applying colloquial Saudi humor
        val t0 = 1_700_000_000_000L
        val humorousTurn = com.example.sayarati.service.SaudiHumorEngine.maybeApplyHumor(
            saudiText = "بعد ميتين متر، خذ يمين",
            enabled = true,
            nowMs = t0,
            forceTrigger = true
        )
        assertEquals("بعد ميتين متر، خذ يمين، درب الغانمين", humorousTurn)

        // 3. Cooldown prevents back-to-back spamming (60s later MUST return unmodified text)
        val duringCooldown = com.example.sayarati.service.SaudiHumorEngine.maybeApplyHumor(
            saudiText = "انتبه، قدامك مطب",
            enabled = true,
            nowMs = t0 + 60_000L,
            forceTrigger = false
        )
        assertEquals("انتبه، قدامك مطب", duringCooldown)

        // 4. Disabled flag never modifies the navigation phrase
        val disabledResult = com.example.sayarati.service.SaudiHumorEngine.maybeApplyHumor(
            saudiText = "انتبه، قدامك كاميرا ساهر، هدّ السرعة",
            enabled = false,
            nowMs = t0 + com.example.sayarati.service.SaudiHumorEngine.COOLDOWN_MS + 10_000L,
            forceTrigger = true
        )
        assertEquals("انتبه، قدامك كاميرا ساهر، هدّ السرعة", disabledResult)

        // 5. Hazard humor categories trigger authentic Saudi colloquial lines
        val bumpHumor = com.example.sayarati.service.SaudiHumorEngine.maybeApplyHumor(
            saudiText = "انتبه، قدامك مطب",
            enabled = true,
            nowMs = t0 + com.example.sayarati.service.SaudiHumorEngine.COOLDOWN_MS + 20_000L,
            forceTrigger = true
        )
        assertTrue("Expected Saudi bump humor phrase, got: $bumpHumor", bumpHumor.contains("فتّح عيونك"))
        assertTrue(
            "Offline common phrases should include signature Saudi humor phrases",
            com.example.sayarati.service.HumanArabicVoiceService.commonNavPhrases.contains("خذ يمين، درب الغانمين")
        )
        assertEquals(
            "All extra voices must be removed; only the single Saudi voice should remain",
            1,
            com.example.sayarati.service.HumanArabicVoiceService.personas.size
        )

        // 6. Audio header validation, ZIP voice pack import & human-only source selection
        val validMp3 = ByteArray(1024).apply {
            this[0] = 'I'.code.toByte()
            this[1] = 'D'.code.toByte()
            this[2] = '3'.code.toByte()
        }
        val validMpegFrame = ByteArray(1024).apply {
            this[0] = 0xFF.toByte()
            this[1] = 0xFB.toByte()
        }
        val htmlErrorPage = "<html><body>403 Forbidden</body></html>".repeat(20).toByteArray()
        assertTrue(com.example.sayarati.service.PremiumSaudiVoiceClients.isValidAudioBytes(validMp3))
        assertTrue(com.example.sayarati.service.PremiumSaudiVoiceClients.isValidAudioBytes(validMpegFrame))
        assertFalse(com.example.sayarati.service.PremiumSaudiVoiceClients.isValidAudioBytes(htmlErrorPage))

        // Build in-memory ZIP with 2 valid audio clips + 1 fake HTML disguised as .mp3 -> only 2 must import!
        val zipBytes = java.io.ByteArrayOutputStream().apply {
            java.util.zip.ZipOutputStream(this).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("saudi/turn_right.mp3"))
                zos.write(validMp3)
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("saudi/مطب.mp3"))
                zos.write(validMpegFrame)
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("saudi/saher.mp3"))
                zos.write(htmlErrorPage)
                zos.closeEntry()
            }
        }.toByteArray()
        com.example.sayarati.service.CustomSaudiVoicePack.deleteAllClips()
        val (importedCount, _) = com.example.sayarati.service.CustomSaudiVoicePack.importZipStream(
            java.io.ByteArrayInputStream(zipBytes)
        )
        assertEquals(2, importedCount)
        assertTrue(com.example.sayarati.service.CustomSaudiVoicePack.recordedIds.value.contains("turn_right"))
        assertTrue(com.example.sayarati.service.CustomSaudiVoicePack.recordedIds.value.contains("bump"))
        assertFalse(com.example.sayarati.service.CustomSaudiVoicePack.recordedIds.value.contains("saher"))
        com.example.sayarati.service.CustomSaudiVoicePack.deleteAllClips()

        com.example.sayarati.service.HumanArabicVoiceService.setVoiceSource(
            com.example.sayarati.service.SaudiVoiceSource.CUSTOM_PACK_ONLY,
            preview = false
        )
        assertEquals(
            com.example.sayarati.service.SaudiVoiceSource.CUSTOM_PACK_ONLY,
            com.example.sayarati.service.HumanArabicVoiceService.selectedSource.value
        )
        com.example.sayarati.service.HumanArabicVoiceService.setVoiceSource(
            com.example.sayarati.service.SaudiVoiceSource.AUTO,
            preview = false
        )
        assertEquals("ميتين متر", VoiceEngine.formatArabicDistance(200.0))
        assertEquals("كيلو ونص", VoiceEngine.formatArabicDistance(1500.0))
    }

    @Test
    fun customSaudiVoicePackAndPremiumKeysTest() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Keys.init(app)
        com.example.sayarati.service.CustomSaudiVoicePack.init(app)

        // 1. ElevenLabs & Lahajati keys persist cleanly and default to empty/safe values
        Keys.set("elevenlabs", "sk_test_eleven_key")
        Keys.set("elevenlabs_voice", "custom_saudi_voice_123")
        Keys.set("lahajati", "lh_test_key")
        Keys.set("lahajati_voice", "saudi_najdi_v2")
        assertEquals("sk_test_eleven_key", Keys.elevenLabs)
        assertEquals("custom_saudi_voice_123", Keys.elevenLabsVoiceId)
        assertEquals("lh_test_key", Keys.lahajati)
        assertEquals("saudi_najdi_v2", Keys.lahajatiVoiceId)
        Keys.set("elevenlabs", "")
        Keys.set("lahajati", "")
        assertEquals("", Keys.elevenLabs)
        assertEquals("", Keys.lahajati)

        // 2. Waze-style Custom Saudi Voice Pack slot matching & 0ms offline lookup
        val slot = com.example.sayarati.service.VoiceCueSlot.TURN_RIGHT
        assertEquals(
            slot,
            com.example.sayarati.service.VoiceCueSlot.fromCategory(com.example.sayarati.service.SaudiHumorCategory.TURN_RIGHT)
        )
        com.example.sayarati.service.CustomSaudiVoicePack.deleteClip(slot)
        assertNull(com.example.sayarati.service.CustomSaudiVoicePack.findMatchingClip("بعد ميتين متر، خذ يمين"))

        val clipFile = com.example.sayarati.service.CustomSaudiVoicePack.clipFileFor(slot)
        assertNotNull(clipFile)
        clipFile!!.writeBytes(ByteArray(1024) { 0x55 })
        com.example.sayarati.service.CustomSaudiVoicePack.refreshRecordedSlots()
        assertTrue(com.example.sayarati.service.CustomSaudiVoicePack.recordedIds.value.contains(slot.id))

        val matched = com.example.sayarati.service.CustomSaudiVoicePack.findMatchingClip("بعد ميتين متر، خذ يمين")
        assertNotNull("Expected custom recorded clip to match turn-right cue", matched)
        assertEquals(clipFile.absolutePath, matched!!.absolutePath)

        com.example.sayarati.service.CustomSaudiVoicePack.deleteClip(slot)
        assertFalse(com.example.sayarati.service.CustomSaudiVoicePack.recordedIds.value.contains(slot.id))
    }

    @Test
    fun nav3dDynamicCameraTurnChevronsAndLaneGuidanceTest() {
        // 1. Dynamic Auto-Zoom & Tilt: highway pulls back, turn approaches zoom in & tilt steeper in 3D
        val highway = com.example.sayarati.ui.map.Nav3dCameraMath.computeDynamicCamera(
            speedKmh = 120, distToTurnM = 2000.0, navActive = true, is3dMode = true
        )
        val approachingTurn = com.example.sayarati.ui.map.Nav3dCameraMath.computeDynamicCamera(
            speedKmh = 60, distToTurnM = 110.0, navActive = true, is3dMode = true
        )
        val flat2d = com.example.sayarati.ui.map.Nav3dCameraMath.computeDynamicCamera(
            speedKmh = 60, distToTurnM = 110.0, navActive = true, is3dMode = false
        )
        assertTrue("Approaching turn must zoom in closer than highway", approachingTurn.zoom > highway.zoom + 1.5)
        assertTrue("Approaching turn in 3D must tilt steeper than highway", approachingTurn.tilt > highway.tilt + 10.0)
        assertEquals(0.0, flat2d.tilt, 0.001)

        // 2. Tesla-style 3D Turn Chevrons detection
        assertEquals(
            com.example.sayarati.ui.components.TurnChevronKind.RIGHT,
            com.example.sayarati.ui.components.Nav3dGuidanceMath.detectTurnChevron("انعطف يميناً", "➡", 150.0)
        )
        assertEquals(
            com.example.sayarati.ui.components.TurnChevronKind.LEFT,
            com.example.sayarati.ui.components.Nav3dGuidanceMath.detectTurnChevron("انعطف يساراً", "⬅", 120.0)
        )
        assertEquals(
            com.example.sayarati.ui.components.TurnChevronKind.ROUNDABOUT,
            com.example.sayarati.ui.components.Nav3dGuidanceMath.detectTurnChevron("ادخل الدوار", "↻", 200.0)
        )
        assertEquals(
            com.example.sayarati.ui.components.TurnChevronKind.UTURN,
            com.example.sayarati.ui.components.Nav3dGuidanceMath.detectTurnChevron("دوران للخلف", "↶", 180.0)
        )
        assertEquals(
            com.example.sayarati.ui.components.TurnChevronKind.NONE,
            com.example.sayarati.ui.components.Nav3dGuidanceMath.detectTurnChevron("انعطف يميناً", "➡", 700.0)
        )

        // 3. Multi-lane guidance within 550m
        val laneSpec = com.example.sayarati.ui.components.Nav3dGuidanceMath.computeLaneGuidance("خذ المخرج يميناً", "↗", 320.0)
        assertNotNull("Lane guidance must activate within 550m of exit", laneSpec)
        assertTrue("Right-most lane must be recommended", laneSpec!!.lanes.last().recommended)
        assertNull(com.example.sayarati.ui.components.Nav3dGuidanceMath.computeLaneGuidance("خذ المخرج يميناً", "↗", 900.0))

        // 4. SayMapController 3D toggle
        val ctrl = com.example.sayarati.ui.map.SayMapController()
        assertFalse(ctrl.is3dMode.value)
        assertTrue(ctrl.toggle3d())
        assertTrue(ctrl.is3dMode.value)
        assertFalse(ctrl.toggle3d())
        assertFalse(ctrl.is3dMode.value)
    }

    @Test
    fun bundledArabicVoicePackTest() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundledFiles = app.assets.list(com.example.sayarati.service.BundledArabicVoicePack.ASSET_DIR)?.toList().orEmpty()
        assertEquals(
            "All 144 human Arabic .ogg voice clips must be bundled in assets/voice_pack",
            com.example.sayarati.service.BundledArabicVoicePack.CLIP_COUNT,
            bundledFiles.size
        )

        // Default source is BUNDLED_OFFLINE
        assertEquals(
            com.example.sayarati.service.SaudiVoiceSource.BUNDLED_OFFLINE,
            com.example.sayarati.service.SaudiVoiceSource.fromId(null)
        )

        // Distance + Turn composition
        assertEquals(
            listOf("after.ogg", "300.ogg", "meter.ogg", "right.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("يا هلا والله في سيارتي، بعد ثلاثمية متر خذ يمين، درب السلامة")
        )
        assertEquals(
            listOf("after.ogg", "500.ogg", "meter.ogg", "left.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("بعد خمسمية متر، خذ يسار")
        )
        assertEquals(
            listOf("after.ogg", "around_1_kilometer.ogg", "prepare_roundabout.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("بعد كيلو واحد، ادخل الدوار")
        )

        // Roundabout exit ordinal
        assertEquals(
            listOf("roundabout.ogg", "take.ogg", "exit.ogg", "2nd.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("ادخل الدوار وخذ المخرج الثاني")
        )

        // Road safety alerts
        assertEquals(
            listOf("attention.ogg", "speed_camera.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("انتبه، قدامك كاميرا ساهر، هدّ السرعة")
        )
        assertEquals(
            listOf("attention.ogg", "exceed_limit.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("تجاوزت السرعة يا الغالي، هدّ شوي")
        )
        assertEquals(
            listOf("attention.ogg", "traffic_calming.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("انتبه، قدامك مطب")
        )
        assertEquals(
            listOf("route_calculate.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("لحظة، نعيد لك المسار")
        )
        assertEquals(
            listOf("reached_destination.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("الحمد لله على السلامة، وصلنا لوجهتك")
        )
        assertEquals(
            listOf("make_uturn.ogg"),
            com.example.sayarati.service.BundledArabicVoicePack.resolveClipSequence("خذ فوق تحت")
        )
    }

    @Test
    fun voiceAutoSendAndGpxTrailRoundTripTest() {
        // 1. Offline GPX 1.1 desert trail export & import round-trip (with camp waypoint)
        val pts = listOf(
            com.example.sayarati.model.Pt(25.2500, 46.6200, 1_700_000_000_000L),
            com.example.sayarati.model.Pt(25.2550, 46.6280, 1_700_000_060_000L),
            com.example.sayarati.model.Pt(25.2610, 46.6340, 1_700_000_120_000L)
        )
        val camp = com.example.sayarati.model.ConvoyCampSpot("مخيم التنهات", 25.2610, 46.6340, "أبو فهد")
        val gpx = com.example.sayarati.data.GpxTrailCodec.exportToGpx("درب الروضة الآمن", pts, camp)
        val imported = com.example.sayarati.data.GpxTrailCodec.parseGpx(gpx)
        assertEquals("درب الروضة الآمن", imported.name)
        assertEquals(3, imported.points.size)
        assertNotNull("Camp waypoint must survive GPX round-trip", imported.campSpot)
        assertEquals("مخيم التنهات", imported.campSpot!!.name)
        assertEquals(25.2610, imported.campSpot!!.lat, 0.0005)

        // 2. VoiceSilenceDetector learns ambient noise, detects speech, then triggers AUTO_SEND on silence
        val detector = com.example.sayarati.ui.components.VoiceSilenceDetector()
        // 400ms calm cabin noise
        repeat(4) {
            assertEquals(
                com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.CONTINUE,
                detector.onAmplitude(220, 100L)
            )
        }
        assertFalse(detector.hasHeardSpeech)
        // 800ms clear user speech
        repeat(8) {
            assertEquals(
                com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.CONTINUE,
                detector.onAmplitude(4200, 100L)
            )
        }
        assertTrue(detector.hasHeardSpeech)
        // Silence after speech -> triggers AUTO_SEND around 1.25s
        var autoSent = false
        repeat(15) {
            if (detector.onAmplitude(180, 100L) == com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.AUTO_SEND) {
                autoSent = true
            }
        }
        assertTrue("Expected silence detector to trigger AUTO_SEND after user stops speaking", autoSent)

        // 3. Smart Advisor resilient JSON & plain-text fallback parsing
        val replyFromJson = com.example.sayarati.data.SayaratiAiAdvisor.parseDrivingReplyOrFallback(
            """{"title":"أقرب محطة","spokenSummary":"أقرب محطة بنزين على طريق الملك فهد","detailText":"تبعد 2 كم","actionType":"SEARCH_PLACE","actionQuery":"محطة بنزين","actionLabel":"ابحث الآن"}"""
        )
        assertEquals("أقرب محطة", replyFromJson.title)
        assertEquals(com.example.sayarati.data.AdvisorActionType.SEARCH_PLACE, replyFromJson.actionType)

        val replyFallback = com.example.sayarati.data.SayaratiAiAdvisor.parseDrivingReplyOrFallback(
            "أقرب محطة بنزين قريبة منك على بعد كيلومترين."
        )
        assertTrue(replyFallback.detailText.contains("محطة بنزين"))
        assertTrue(com.example.sayarati.data.SayaratiAiAdvisor.formatAdvisorError(IllegalStateException("HTTP 403 App Check")).contains("App Check"))
    }
}





