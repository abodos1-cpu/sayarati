package com.example.sayarati

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.model.ParkingSpotRecord
import com.example.sayarati.model.RoadHazardType
import com.example.sayarati.service.CustomSaudiVoicePack
import com.example.sayarati.service.VoiceCueSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Security & dual-device (phone + Android car head-unit) compatibility verification suite.
 * Covers URL/network validation, ZIP archive hardening, local file path confinement,
 * Firestore rules parity, and cold-start resilience.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SayaratiSecurityAuditRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        FileStore.init(context)
        AppPrefs.init(context)
        CustomSaudiVoicePack.init(context)
        CustomSaudiVoicePack.deleteAllClips()
    }

    @Test
    fun `voice pack URL validator blocks cleartext private networks metadata and credentials`() {
        val disallowed = listOf(
            "http://example.com/voice.zip",
            "https://localhost/voice.zip",
            "https://sub.localhost/voice.zip",
            "https://printer.local/voice.zip",
            "https://api.internal/voice.zip",
            "https://127.0.0.1/voice.zip",
            "https://169.254.169.254/latest/meta-data/",
            "https://192.168.1.10/voice.zip",
            "https://10.0.0.1/voice.zip",
            "https://172.16.0.5/voice.zip",
            "https://100.64.0.1/voice.zip",
            "https://[::1]/voice.zip",
            "https://[fc00::1]/voice.zip",
            "https://user:secret@example.com/voice.zip",
            "javascript:alert(1)"
        )
        for (url in disallowed) {
            assertNull("Expected disallowed URL to be rejected: $url", CustomSaudiVoicePack.validatePublicHttpsUrl(url, resolveDns = false))
        }

        val allowed = listOf(
            "https://drive.google.com/uc?export=download&id=AbC123_xyz",
            "https://cdn.example.org/packs/saudi_voice.zip"
        )
        for (url in allowed) {
            assertNotNull("Expected valid public HTTPS URL to be accepted: $url", CustomSaudiVoicePack.validatePublicHttpsUrl(url, resolveDns = false))
        }
    }

    @Test
    fun `voice pack ZIP import blocks path traversal and spoofed HTML while importing valid MP3`() {
        val validMp3Payload = ByteArray(1024) { idx ->
            when (idx) {
                0 -> 'I'.code.toByte()
                1 -> 'D'.code.toByte()
                2 -> '3'.code.toByte()
                else -> (idx and 0x7F).toByte()
            }
        }
        val fakeHtmlPayload = "<html><body>Not an audio file</body></html>".repeat(30).toByteArray()

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                // Traversal attempt with valid audio bytes
                zos.putNextEntry(ZipEntry("../../turn_left.mp3"))
                zos.write(validMp3Payload)
                zos.closeEntry()

                // Absolute path attempt
                zos.putNextEntry(ZipEntry("/etc/saher.mp3"))
                zos.write(validMp3Payload)
                zos.closeEntry()

                // Spoofed HTML file disguised as MP3
                zos.putNextEntry(ZipEntry("bump.mp3"))
                zos.write(fakeHtmlPayload)
                zos.closeEntry()

                // Legitimate Saudi voice clip
                zos.putNextEntry(ZipEntry("turn_right.mp3"))
                zos.write(validMp3Payload)
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val (importedCount, _) = CustomSaudiVoicePack.importZipStream(ByteArrayInputStream(zipBytes))
        assertEquals("Only the legitimate MP3 clip should be imported", 1, importedCount)
        assertTrue(CustomSaudiVoicePack.recordedIds.value.contains(VoiceCueSlot.TURN_RIGHT.id))
        assertFalse(CustomSaudiVoicePack.recordedIds.value.contains(VoiceCueSlot.TURN_LEFT.id))
        assertFalse(CustomSaudiVoicePack.recordedIds.value.contains(VoiceCueSlot.SAHER.id))
        assertFalse(CustomSaudiVoicePack.recordedIds.value.contains(VoiceCueSlot.BUMP.id))

        val saved = CustomSaudiVoicePack.clipFileFor(VoiceCueSlot.TURN_RIGHT)
        assertNotNull(saved)
        assertTrue(saved!!.exists())
        assertTrue(FileStore.isConfinedInsideFilesDir(saved.absolutePath))
    }

    @Test
    fun `custom map URL validator rejects cleartext and local hosts and accepts public HTTPS tiles`() {
        assertNull(MapStyleEngine.validateCustomMapUrl("http://tile.example.com/{z}/{x}/{y}.png"))
        assertNull(MapStyleEngine.validateCustomMapUrl("https://127.0.0.1/{z}/{x}/{y}.png"))
        assertNull(MapStyleEngine.validateCustomMapUrl("https://192.168.1.5/{z}/{x}/{y}.png"))
        assertNull(MapStyleEngine.validateCustomMapUrl("https://localhost:8080/{z}/{x}/{y}.png"))
        assertNull(MapStyleEngine.validateCustomMapUrl("https://user:pass@tiles.example.com/{z}/{x}/{y}.png"))

        val validUrl = "https://tiles.example.com/{z}/{x}/{y}.png"
        assertEquals(validUrl, MapStyleEngine.validateCustomMapUrl(validUrl))

        assertNull(MapStyleEngine.addCustomMap("Unsafe", "http://192.168.0.1/{z}/{x}/{y}.png"))
        val added = MapStyleEngine.addCustomMap("Desert Custom", validUrl)
        assertNotNull(added)
        assertEquals(validUrl, added?.url)
        added?.let { MapStyleEngine.removeCustomMap(it.id) }
    }

    @Test
    fun `parking photo confinement blocks deletion and reads outside app filesDir`() {
        val outsideDir = context.cacheDir
        val outsideFile = File(outsideDir, "should_not_be_deleted.jpg").apply {
            writeText("external-test-data")
        }
        val insideFile = File(context.filesDir, "parking_spot_photo.jpg").apply {
            writeText("internal-parking-photo")
        }

        assertFalse(FileStore.isConfinedInsideFilesDir(outsideFile.absolutePath))
        assertFalse(FileStore.isConfinedInsideFilesDir("/etc/passwd"))
        assertFalse(FileStore.isConfinedInsideFilesDir("${context.filesDir.absolutePath}/../cache/should_not_be_deleted.jpg"))
        assertTrue(FileStore.isConfinedInsideFilesDir(insideFile.absolutePath))

        // Clearing a parking spot whose photoPath points outside filesDir must NOT delete the external file
        AppPrefs.saveParkingSpot(
            ParkingSpotRecord(
                lat = 24.7136,
                lng = 46.6753,
                savedAtMs = System.currentTimeMillis(),
                photoPath = outsideFile.absolutePath
            )
        )
        AppPrefs.clearParkingSpot()
        assertTrue("External file must never be deleted by clearParkingSpot", outsideFile.exists())
        outsideFile.delete()

        // Clearing a parking spot whose photoPath is confined inside filesDir SHOULD remove the old photo
        AppPrefs.saveParkingSpot(
            ParkingSpotRecord(
                lat = 24.7136,
                lng = 46.6753,
                savedAtMs = System.currentTimeMillis(),
                photoPath = insideFile.absolutePath
            )
        )
        AppPrefs.clearParkingSpot()
        assertFalse("Internal parking photo should be cleaned up on clearParkingSpot", insideFile.exists())
    }

    @Test
    fun `firestore rules enforce convoy membership and allow all road hazard types`() {
        val candidates = listOf(
            File("firestore.rules"),
            File("../firestore.rules"),
            File("../../firestore.rules")
        )
        val rulesFile = candidates.firstOrNull { it.exists() }
        assertNotNull("firestore.rules must exist in workspace root", rulesFile)
        val rulesText = rulesFile!!.readText()

        // Verify every RoadHazardType enum ID is permitted by Firestore rules
        for (hazardType in RoadHazardType.entries) {
            assertTrue(
                "firestore.rules isValidRoadHazard must include '${hazardType.id}'",
                rulesText.contains("'${hazardType.id}'")
            )
        }

        // Verify convoy member location rules require convoy membership (memberUids check)
        assertTrue(
            "firestore.rules must restrict convoy member documents to convoy memberUids",
            rulesText.contains("request.auth.uid in get(/databases/\$(database)/documents/convoys/\$(code)).data.memberUids")
        )
    }

    @Test
    fun `voice silence detector auto-sends on car head-unit zero-amplitude HAL and noisy cabin speech`() {
        // 1. Aftermarket car head-unit returning maxAmplitude == 0 should auto-send rather than discard audio
        val zeroAmpDetector = com.example.sayarati.ui.components.VoiceSilenceDetector()
        var zeroDecision = com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.CONTINUE
        for (i in 1..60) {
            zeroDecision = zeroAmpDetector.onAmplitude(0, 100L)
            if (zeroDecision != com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.CONTINUE) break
        }
        assertEquals(
            "Zero-amplitude head-unit HAL should auto-send instead of timing out",
            com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.AUTO_SEND,
            zeroDecision
        )

        // 2. Normal speech above cabin noise followed by ~1.3s silence should auto-send promptly
        val cabinDetector = com.example.sayarati.ui.components.VoiceSilenceDetector()
        repeat(4) { cabinDetector.onAmplitude(900, 100L) } // Cabin AC calibration
        repeat(10) { cabinDetector.onAmplitude(2900, 100L) } // User speaks
        assertTrue("Detector should recognize speech above cabin noise", cabinDetector.hasHeardSpeech)
        var speechDecision = com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.CONTINUE
        for (i in 1..20) {
            speechDecision = cabinDetector.onAmplitude(300, 100L)
            if (speechDecision != com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.CONTINUE) break
        }
        assertEquals(
            "Detector should auto-send after user finishes speaking",
            com.example.sayarati.ui.components.VoiceSilenceDetector.Decision.AUTO_SEND,
            speechDecision
        )
    }

    @Test
    fun `configureAppCheck purges stale unverified debug secret and persists harness intent token`() {
        val firebaseApp = com.google.firebase.FirebaseApp.getApps(context).firstOrNull()
            ?: com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("test-api-key-only")
                    .setProjectId("test-project-id")
                    .build()
            )
        assertNotNull("FirebaseApp must be initialized for App Check test", firebaseApp)

        val persistenceKey = firebaseApp!!.persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences("sayarati_appcheck_meta", Context.MODE_PRIVATE)

        // Case 1: Stale SDK-generated random UUID persisted from an older install, without verified intent flag
        metaPrefs.edit().clear().commit()
        debugPrefs.edit()
            .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", "stale-random-uuid-0000")
            .commit()

        configureAppCheck(context, android.content.Intent())

        assertFalse(
            "Stale unverified DEBUG_SECRET must be purged on real devices with recaptcha_site_key",
            debugPrefs.contains("com.google.firebase.appcheck.debug.DEBUG_SECRET")
        )
        assertFalse(metaPrefs.getBoolean("intent_token_verified", false))

        // Case 2: Harness passes FIREBASE_APPCHECK_DEBUG_TOKEN via launch Intent
        val harnessToken = "11111111-2222-3333-4444-555555555555"
        val launchIntent = android.content.Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", harnessToken)

        configureAppCheck(context, launchIntent)

        assertEquals(
            harnessToken,
            debugPrefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
        )
        assertTrue(metaPrefs.getBoolean("intent_token_verified", false))
    }

    @Test
    fun `personal Gemini API key sanitization model picker and invalid key error formatting`() {
        com.example.sayarati.data.Keys.init(context)
        com.example.sayarati.data.Keys.set("gemini", "")
        assertFalse(com.example.sayarati.data.Keys.hasGeminiKey())

        com.example.sayarati.data.Keys.set("gemini", "  AIzaSyTest1234567890\n  ")
        assertTrue(com.example.sayarati.data.Keys.hasGeminiKey())
        assertEquals("AIzaSyTest1234567890", com.example.sayarati.data.Keys.gemini)

        com.example.sayarati.data.Keys.set("gemini", "")
        assertFalse(com.example.sayarati.data.Keys.hasGeminiKey())

        assertEquals(
            "gemini-4-hydrogen",
            com.example.sayarati.data.DirectGeminiRestClient.pickBestModel(
                listOf("gemini-2.5-flash", "gemini-4-hydrogen", "gemini-3.5-flash-lite")
            )
        )
        assertEquals(
            "gemini-3.5-flash-lite",
            com.example.sayarati.data.DirectGeminiRestClient.pickBestModel(
                listOf("gemini-2.5-flash", "gemini-3.5-flash-lite")
            )
        )
        assertEquals(
            "gemini-2.9-flash",
            com.example.sayarati.data.DirectGeminiRestClient.pickBestModel(
                listOf("gemini-1.5-flash", "gemini-2.9-flash", "gemini-pro")
            )
        )
        assertNull(com.example.sayarati.data.DirectGeminiRestClient.pickBestModel(emptyList()))

        val errText = com.example.sayarati.data.SayaratiAiAdvisor.formatAdvisorError(
            IllegalStateException("API_KEY_INVALID: bad key")
        )
        assertTrue("Expected Arabic invalid-key message, got: $errText", errText.contains("مفتاح Gemini API"))
    }

    @Test
    fun `gps stabilizer does not freeze under tinted glass accuracy and accepts car pull-away without speed`() {
        val stabilizer = com.example.sayarati.service.GpsStabilizer(coldStartMaxAccM = 180f, lockedMaxAccM = 75f)
        val wallBase = System.currentTimeMillis()

        fun makeLoc(lat: Double, lng: Double, acc: Float, spdMps: Float?, offsetMs: Long): android.location.Location {
            return android.location.Location(android.location.LocationManager.GPS_PROVIDER).apply {
                latitude = lat
                longitude = lng
                accuracy = acc
                time = wallBase + offsetMs
                elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
                if (spdMps != null) speed = spdMps
            }
        }

        val first = stabilizer.process(makeLoc(24.713600, 46.675300, 18f, 0f, 0L))
        assertNotNull("Initial lock must be accepted", first)

        // Car head-unit pulls away (~18m in 1s -> ~65 km/h) WITHOUT reporting loc.speed and with 58m tinted-glass accuracy
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1))
        val pullAway = stabilizer.process(makeLoc(24.713760, 46.675300, 58f, null, 1_000L))
        assertNotNull("Moving 58m fix without loc.speed must NOT freeze/drop", pullAway)
        assertTrue("Stabilizer should advance latitude on pull-away", pullAway!!.lat > first!!.lat)

        // Next moving fix 1s later at 62m accuracy continues smoothly
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1))
        val cruise = stabilizer.process(makeLoc(24.713930, 46.675300, 62f, 18f, 2_000L))
        assertNotNull("Subsequent 62m cruise fix must continue smoothly", cruise)
        assertTrue("Cruise fix should advance further north", cruise!!.lat > pullAway.lat)

        // Verify BLE beacon round-trip & RSSI signal quality text
        val payload = com.example.sayarati.service.BeaconCodec.encode("car-key-123", 24.713930, 46.675300, 68)
        val decoded = com.example.sayarati.service.BeaconCodec.decodeAnyMesh(payload, rssi = -58)
        assertNotNull("Encoded v2 mesh beacon must decode cleanly", decoded)
        assertEquals(68, decoded!!.speedKmh)
        assertEquals(com.example.sayarati.service.BeaconCodec.meshTagOf("car-key-123"), decoded.tagId)
        assertEquals("قوية جداً", com.example.sayarati.service.BleBeaconHelper.rssiQualityArabic(-55))
        assertEquals("قوية", com.example.sayarati.service.BleBeaconHelper.rssiQualityArabic(-70))
    }

    @Test
    fun `dashcam catalog supports 70mai A810 plus multi-brand presets validates stream URLs and maps road vehicles`() {
        val presets = com.example.sayarati.service.DashcamCatalog.presets
        assertTrue("Expected at least 8 multi-brand dashcam presets", presets.size >= 8)
        val a810 = com.example.sayarati.service.DashcamCatalog.presetById("70mai_a810")
        assertEquals("70mai_a810", a810.id)
        assertTrue(a810.candidateUrls.contains("rtsp://192.168.0.1/live"))
        assertEquals("192.168.1.254", com.example.sayarati.service.DashcamCatalog.presetById("viofo").defaultGateway)
        assertEquals("192.168.0.1", com.example.sayarati.service.DashcamCatalog.presetById("ddpai").defaultGateway)

        // Secure URL validation: allow local LAN RTSP/HTTP, block SSRF/loopback/public cleartext
        assertNotNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("rtsp://192.168.0.1/live"))
        assertNotNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("http://192.168.0.1:8080/live"))
        assertNotNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("http://192.168.1.254:8192/"))
        assertNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("http://example.com/live"))
        assertNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("rtsp://127.0.0.1/live"))
        assertNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("http://169.254.169.254/latest/meta-data/"))
        assertNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("file:///etc/passwd"))
        assertNull(com.example.sayarati.service.DashcamCatalog.validateStreamUrl("javascript:alert(1)"))

        // DashcamConfig persistence round-trip
        val cfg = com.example.sayarati.service.DashcamConfig(
            source = com.example.sayarati.service.DashcamSourceMode.WIFI_DASHCAM,
            viewStyle = com.example.sayarati.service.DashcamViewStyle.AR_OVERLAY,
            modelId = "70mai_a810",
            customUrl = "rtsp://192.168.0.1:554/live",
            aiVisionEnabled = true,
            preferTcp = true
        )
        AppPrefs.updateDashcamConfig(cfg)
        assertEquals(cfg, AppPrefs.dashcamConfig.value)
        assertEquals(cfg, com.example.sayarati.service.DashcamConfig.fromJson(cfg.toJson().toString()))

        // RoadVisionMapper geometry & sky/hood filtering
        val vehicles = com.example.sayarati.service.RoadVisionMapper.mapBoxesToVehicles(
            listOf(
                // Overhead sky sign -> must be filtered out
                com.example.sayarati.service.NormalizedVisionBox(0.30f, 0.02f, 0.50f, 0.18f, trackingId = 1),
                // Very close car directly in own lane -> closeWarning == true
                com.example.sayarati.service.NormalizedVisionBox(0.28f, 0.42f, 0.72f, 0.86f, trackingId = 2),
                // Distant car in right lane -> positive lateralNorm, no close warning
                com.example.sayarati.service.NormalizedVisionBox(0.68f, 0.46f, 0.80f, 0.60f, trackingId = 3)
            )
        )
        assertEquals("Sky artifact must be filtered out leaving 2 vehicles", 2, vehicles.size)
        assertTrue("Closest own-lane vehicle should trigger closeWarning", vehicles.first().closeWarning)
        assertTrue("Right-lane vehicle should have positive lateralNorm", vehicles[1].lateralNorm > 0.3f)
        assertFalse("Distant right-lane vehicle should not trigger closeWarning", vehicles[1].closeWarning)
    }

    @Test
    fun uiLayoutStyleResolvesAutoSmartAndPersistsInAppPrefs() {
        val autoLandscape = com.example.sayarati.model.UiLayoutStyle.resolveEffective(
            com.example.sayarati.model.UiLayoutStyle.AUTO_SMART,
            isLandscapeCar = true
        )
        val autoPortrait = com.example.sayarati.model.UiLayoutStyle.resolveEffective(
            com.example.sayarati.model.UiLayoutStyle.AUTO_SMART,
            isLandscapeCar = false
        )
        assertEquals(com.example.sayarati.model.UiLayoutStyle.MBUX_SPLIT, autoLandscape)
        assertEquals(com.example.sayarati.model.UiLayoutStyle.MINIMAL_CLEAN, autoPortrait)
        assertEquals(
            com.example.sayarati.model.UiLayoutStyle.CARPLAY_PRO,
            com.example.sayarati.model.UiLayoutStyle.fromId("carplay_pro")
        )

        AppPrefs.setUiLayoutStyle(com.example.sayarati.model.UiLayoutStyle.MBUX_SPLIT)
        assertEquals(com.example.sayarati.model.UiLayoutStyle.MBUX_SPLIT, AppPrefs.uiLayoutStyle.value)
        AppPrefs.setUiLayoutStyle(com.example.sayarati.model.UiLayoutStyle.CLASSIC)
        assertEquals(com.example.sayarati.model.UiLayoutStyle.CLASSIC, AppPrefs.uiLayoutStyle.value)
    }

    @Test
    fun dashcamHubParsesMediaListsAndPersistsWifiConfig() {
        val novatekXml = """
            <LIST>
              <ALLFile><File><NAME>2026_1227_180401_F.MP4</NAME><FPATH>A:\CARDV\MOVIE\2026_1227_180401_F.MP4</FPATH><SIZE>12582912</SIZE><TIME>2026/12/27 18:04</TIME></File></ALLFile>
              <ALLFile><File><NAME>IMG_0012.JPG</NAME><FPATH>A:\CARDV\PHOTO\IMG_0012.JPG</FPATH><SIZE>524288</SIZE><TIME>2026/12/27 18:05</TIME></File></ALLFile>
            </LIST>
        """.trimIndent()
        val parsedXml = com.example.sayarati.service.DashcamHubClient.parseNovatekFileListXml(novatekXml, "192.168.1.254")
        assertEquals(2, parsedXml.size)
        assertEquals(com.example.sayarati.service.DashcamMediaKind.VIDEO, parsedXml[0].kind)
        assertEquals(com.example.sayarati.service.DashcamMediaKind.PHOTO, parsedXml[1].kind)

        val htmlIndex = """<a href="NO20261227-180400-0001.MP4">video</a> <a href="EV20261227-180500.MP4">ev</a> <a href="SNAP_01.JPG">pic</a>"""
        val parsedHtml = com.example.sayarati.service.DashcamHubClient.parseHtmlDirectoryListing(
            htmlIndex, "192.168.0.1", "/Normal/", com.example.sayarati.service.DashcamMediaKind.VIDEO
        )
        assertEquals(3, parsedHtml.size)
        assertEquals(com.example.sayarati.service.DashcamMediaKind.EVENT, parsedHtml[1].kind)
        assertEquals(com.example.sayarati.service.DashcamMediaKind.PHOTO, parsedHtml[2].kind)

        val cfg = com.example.sayarati.service.DashcamConfig(
            source = com.example.sayarati.service.DashcamSourceMode.WIFI_DASHCAM,
            modelId = "70mai_a810",
            wifiSsid = "70mai_A810_B5AB",
            wifiPassword = "12345678",
            fullScreenTesla = true
        )
        val roundTrip = com.example.sayarati.service.DashcamConfig.fromJson(cfg.toJson().toString())
        assertEquals("70mai_A810_B5AB", roundTrip.wifiSsid)
        assertEquals("12345678", roundTrip.wifiPassword)
        assertTrue(roundTrip.fullScreenTesla)

        val rewritten = com.example.sayarati.service.DashcamHubClient.buildCandidateUrlsForGateway(cfg, "192.168.169.1")
        assertTrue("Rewritten candidates should target discovered gateway", rewritten.any { it.contains("192.168.169.1") })
    }
}





