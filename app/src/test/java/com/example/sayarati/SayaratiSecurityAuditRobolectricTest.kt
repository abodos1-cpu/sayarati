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

        // GPX parser rejects invalid coordinates & safely preserves valid desert points
        val maliciousGpx = """
            <gpx version="1.1"><trk><name>A &amp; B</name><trkseg>
              <trkpt lat="999.0" lon="46.5"></trkpt>
              <trkpt lat="24.7136" lon="46.6753"></trkpt>
              <trkpt lat="24.7200" lon="46.6800"></trkpt>
            </trkseg></trk></gpx>
        """.trimIndent()
        val parsed = com.example.sayarati.data.GpxTrailCodec.parseGpx(maliciousGpx)
        assertEquals("A & B", parsed.name)
        assertEquals("Out-of-bounds GPX coordinates must be discarded", 2, parsed.points.size)

        // Night Road Dimmer preference persists cleanly
        AppPrefs.setNightRoadDimmer(true)
        assertTrue(AppPrefs.nightRoadDimmer.value)
        AppPrefs.setNightRoadDimmer(false)
        assertFalse(AppPrefs.nightRoadDimmer.value)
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

    @Test
    fun `convoy emergency protocol stays Firestore-rule compliant and kashta weather fire advisor computes accurately`() {
        val allowedFirestoreStatuses = setOf("ok", "stop", "stuck", "gather")
        for (type in com.example.sayarati.model.ConvoyEmergencyType.entries) {
            val (fsStatus, encodedNote) = com.example.sayarati.model.ConvoyProtocolCodec.encode(
                type,
                "ملاحظة طويلة للتجربة عند النفود شمال الرياض مع القافلة"
            )
            assertTrue("Status $fsStatus must be allowed by firestore.rules", fsStatus in allowedFirestoreStatuses)
            assertTrue("Note length ${encodedNote.length} must be <= 80", encodedNote.length <= 80)
            val decoded = com.example.sayarati.model.ConvoyProtocolCodec.decode(fsStatus, encodedNote)
            assertEquals("Round-trip emergency type must match for ${type.id}", type, decoded.type)
        }

        // Verify user-requested Saudi quick presets exist
        val presetTexts = com.example.sayarati.model.ConvoyProtocolCodec.defaultQuickMessages.map { it.text }
        assertTrue(presetTexts.any { it.contains("رباضة") })
        assertTrue(presetTexts.any { it.contains("منحدر خطر") })
        assertTrue(presetTexts.any { it.contains("فنجان قهوة") })
        assertTrue(presetTexts.any { it.contains("ننسّم الكفرات") })

        // Verify custom quick message persistence & removal
        AppPrefs.addCustomConvoyMessage("جهّزوا الدلة والقهوة")
        assertTrue(AppPrefs.customConvoyMessages.value.contains("جهّزوا الدلة والقهوة"))
        AppPrefs.removeCustomConvoyMessage("جهّزوا الدلة والقهوة")
        assertFalse(AppPrefs.customConvoyMessages.value.contains("جهّزوا الدلة والقهوة"))

        // Verify camp spot offline persistence
        val camp = com.example.sayarati.model.ConvoyCampSpot("مخيم الثمامة", 25.255, 46.631, "أبو فهد")
        AppPrefs.setSavedCampSpot(camp)
        assertEquals("مخيم الثمامة", AppPrefs.savedCampSpot.value?.name)

        // Verify Open-Meteo 6-hour wind/gust/direction + 7-day daily parser & Fire/Camp Advisor
        val sampleJson = """
            {
              "elevation": 620.0,
              "current": {
                "time": "2026-12-28T15:00",
                "temperature_2m": 22.0,
                "apparent_temperature": 21.0,
                "relative_humidity_2m": 32,
                "is_day": 1,
                "precipitation": 0.0,
                "weather_code": 0,
                "wind_speed_10m": 16.0,
                "wind_gusts_10m": 24.0,
                "wind_direction_10m": 0
              },
              "hourly": {
                "time": ["2026-12-28T15:00","2026-12-28T16:00","2026-12-28T17:00","2026-12-28T18:00","2026-12-28T19:00","2026-12-28T20:00","2026-12-28T21:00"],
                "temperature_2m": [22,20,18,16,14,12,10],
                "apparent_temperature": [21,19,17,15,13,11,9],
                "precipitation_probability": [0,0,10,15,35,20,10],
                "weather_code": [0,0,1,2,61,1,0],
                "wind_speed_10m": [16,18,19,20,17,14,12],
                "wind_gusts_10m": [24,25,26,27,23,19,16],
                "wind_direction_10m": [0,10,20,90,95,100,105]
              },
              "daily": {
                "time": ["2026-12-28","2026-12-29","2026-12-30","2026-12-31","2027-01-01","2027-01-02","2027-01-03"],
                "weather_code": [0,1,2,0,0,61,0],
                "temperature_2m_max": [23,24,22,21,25,19,22],
                "temperature_2m_min": [9,10,8,7,11,8,9],
                "precipitation_probability_max": [10,5,15,0,0,50,5],
                "wind_speed_10m_max": [20,14,18,12,11,30,15],
                "wind_direction_10m_dominant": [0,45,90,180,270,315,0]
              }
            }
        """.trimIndent()
        val parsed = com.example.sayarati.data.DesertGuideEngine.parseWeatherJson(sampleJson)
        assertNotNull(parsed)
        assertEquals(6, parsed!!.upcoming.size)
        assertEquals(7, parsed.weekly.size)
        val fireAdvice = com.example.sayarati.data.DesertGuideEngine.computeFireAndCampAdvice(parsed)
        assertEquals(180, fireAdvice.firePitDeg)
        assertNotNull("Wind shift from 0° to 90° should produce shift warning", fireAdvice.windShiftWarning)
        assertNotNull("35% rain prob should trigger wadi flood warning", fireAdvice.valleyFloodWarning)
        assertNotNull("9°C feelsLike should trigger night cold warning", fireAdvice.nightColdWarning)

        // Verify offline Umm al-Qura prayer times + moon phase
        val solar = com.example.sayarati.data.DesertGuideEngine.computeSolarAndPrayer(24.7136, 46.6753)
        assertTrue(solar.nextPrayerName.isNotBlank())
        assertTrue(solar.lastThirdOfNight.isNotBlank())
        assertTrue(solar.moon.illuminationPct in 0..100)
    }

    @Test
    fun `ble s2 xor coordinate encryption preserves compatibility parses ibeacon and persists ble tag`() {
        val ownerKey = "car-secret-key-987"
        val lat = 24.713612
        val lng = 46.675321
        val payload = com.example.sayarati.service.BeaconCodec.encode(ownerKey, lat, lng, 84)

        // Exact S2 wire format preserved (22 bytes, "S2" header)
        assertEquals(22, payload.size)
        assertEquals(0x53.toByte(), payload[0])
        assertEquals(0x32.toByte(), payload[1])

        // Raw coordinate bytes [12..19] must NOT equal plaintext lat/lng
        val rawBuf = java.nio.ByteBuffer.wrap(payload).order(java.nio.ByteOrder.BIG_ENDIAN)
        assertTrue(
            "Coordinate bytes must be XOR-obfuscated on air",
            kotlin.math.abs(rawBuf.getInt(12) / 1e6 - lat) > 0.01 ||
                kotlin.math.abs(rawBuf.getInt(16) / 1e6 - lng) > 0.01
        )

        // Passing stranger (no matching ownKey) receives anonymous tagId + speed, with lat/lng masked to 0.0 (Helper GPS mode)
        val strangerHit = com.example.sayarati.service.BeaconCodec.decodeAnyMesh(payload, rssi = -71)
        assertNotNull(strangerHit)
        assertEquals(com.example.sayarati.service.BeaconCodec.meshTagOf(ownerKey), strangerHit!!.tagId)
        assertEquals(84, strangerHit.speedKmh)
        assertEquals(0.0, strangerHit.lat, 1e-9)
        assertEquals(0.0, strangerHit.lng, 1e-9)

        val wrongKeyHit = com.example.sayarati.service.BeaconCodec.decodeAnyMesh(
            payload,
            rssi = -71,
            ownKeys = listOf("other-user-key")
        )
        assertNotNull(wrongKeyHit)
        assertEquals(0.0, wrongKeyHit!!.lat, 1e-9)
        assertEquals(0.0, wrongKeyHit.lng, 1e-9)

        // Car owner holding matching key decrypts exact inner coordinates
        val ownerHit = com.example.sayarati.service.BeaconCodec.decodeAnyMesh(
            payload,
            rssi = -60,
            ownKeys = listOf("unrelated-key", ownerKey)
        )
        assertNotNull(ownerHit)
        assertEquals(lat, ownerHit!!.lat, 1e-5)
        assertEquals(lng, ownerHit.lng, 1e-5)
        assertEquals(84, ownerHit.speedKmh)

        // Apple iBeacon payload parser (0x02, 0x15 + 16-byte UUID + major 100 + minor 25)
        val ibeaconBytes = ByteArray(23).apply {
            this[0] = 0x02
            this[1] = 0x15
            for (i in 0 until 16) this[2 + i] = (i + 1).toByte()
            this[18] = 0x00
            this[19] = 0x64 // major = 100
            this[20] = 0x00
            this[21] = 0x19 // minor = 25
            this[22] = (-59).toByte()
        }
        val parsedIbKey = com.example.sayarati.service.BeaconCodec.parseIBeaconKey(ibeaconBytes)
        assertEquals("ibeacon:01020304-0506-0708-090a-0b0c0d0e0f10:100:25", parsedIbKey)

        // RSSI distance estimator & proximity cue monotonicity
        val nearM = com.example.sayarati.service.BleBeaconHelper.estimateDistanceMeters(-54)
        val farM = com.example.sayarati.service.BleBeaconHelper.estimateDistanceMeters(-86)
        assertTrue("Stronger RSSI should estimate shorter distance ($nearM vs $farM)", nearM < farM)
        assertTrue(com.example.sayarati.service.BleBeaconHelper.proximityCueArabic(-52).contains("ملاصق"))

        // AppPrefs paired BLE Tag persistence round-trip
        val tagCfg = AppPrefs.BleTagConfig(
            address = "AA:BB:CC:DD:EE:FF",
            name = "تاق السيارة المخفي",
            tagType = "ibeacon",
            beaconKey = parsedIbKey!!,
            pairedAt = 1_700_000_000_000L
        )
        AppPrefs.setPairedBleTag(tagCfg)
        assertEquals(tagCfg, AppPrefs.pairedBleTag.value)
        AppPrefs.clearPairedBleTag()
        assertNull(AppPrefs.pairedBleTag.value)
    }

    @Test
    fun `traccar obd client validates urls parses devices and knots speed and app prefs hashes owner pin`() {
        // 1. Traccar Server URL validation (blocks loopback/metadata/non-http schemes, allows public Traccar hosts)
        assertEquals(
            "https://traccar.example.com",
            com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("https://traccar.example.com/")
        )
        assertEquals(
            "http://gps.example.org:8082",
            com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("  http://gps.example.org:8082/  ")
        )
        assertNull(com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("file:///etc/passwd"))
        assertNull(com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("https://127.0.0.1:8082"))
        assertNull(com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("http://localhost:8082"))
        assertNull(com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("http://169.254.169.254/latest/meta-data"))
        assertNull(com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("https://[::1]:8082"))
        assertNull(com.example.sayarati.data.TraccarTrackerClient.validateServerUrl("https://metadata.google.internal"))

        // 2. Traccar device matching (by numeric id OR IMEI uniqueId)
        val devicesJson = org.json.JSONArray(
            """
            [
              {"id": 42, "name": "Haval OBD-II", "uniqueId": "864512030998877", "status": "online", "positionId": 901}
            ]
            """.trimIndent()
        )
        val byNumericId = com.example.sayarati.data.TraccarTrackerClient.findMatchingDevice(devicesJson, "42")
        assertNotNull(byNumericId)
        assertEquals(42L, byNumericId!!.optLong("id"))
        assertEquals("Haval OBD-II", byNumericId.optString("name"))
        assertEquals("online", byNumericId.optString("status"))

        val byImei = com.example.sayarati.data.TraccarTrackerClient.findMatchingDevice(devicesJson, "864512030998877")
        assertNotNull(byImei)
        assertEquals(42L, byImei!!.optLong("id"))

        assertNull(com.example.sayarati.data.TraccarTrackerClient.findMatchingDevice(devicesJson, "999999"))

        // 3. Traccar position parsing: knots -> km/h (* 1.852), ignition, batteryLevel, power volts, ISO-8601 fixTime
        val positionsJson = org.json.JSONArray(
            """
            [
              {
                "id": 901,
                "deviceId": 42,
                "latitude": 24.713612,
                "longitude": 46.675321,
                "speed": 54.0,
                "course": 185.0,
                "accuracy": 8.0,
                "fixTime": "2026-12-28T18:30:00.000+00:00",
                "attributes": {
                  "ignition": true,
                  "motion": true,
                  "batteryLevel": 92,
                  "battery": 4.15,
                  "power": 13.8
                }
              }
            ]
            """.trimIndent()
        )
        val parsedFix = com.example.sayarati.data.TraccarTrackerClient.parsePositionFromArray(
            positions = positionsJson,
            deviceId = 42L,
            deviceName = "Haval OBD-II",
            uniqueId = "864512030998877",
            onlineStatus = "online"
        )
        assertNotNull(parsedFix)
        assertEquals(24.713612, parsedFix!!.lat, 1e-6)
        assertEquals(46.675321, parsedFix.lng, 1e-6)
        assertEquals(100, parsedFix.speedKmh) // 54 knots * 1.852 = 100.008 -> 100 km/h
        assertEquals("on", parsedFix.ignition)
        assertEquals(true, parsedFix.motion)
        assertEquals(92, parsedFix.batteryLevelPct)
        assertEquals(13.8, parsedFix.powerVolts!!, 0.01)
        assertTrue("ISO-8601 timestamp must parse to positive epoch millis", parsedFix.fixTimeMs > 1_700_000_000_000L)

        // 4. AppPrefs TraccarConfig round-trip
        val traccarCfg = AppPrefs.TraccarConfig(
            enabled = true,
            serverUrl = "https://traccar.example.com",
            token = "secret-bearer-token-123",
            email = "",
            password = "",
            deviceId = "864512030998877"
        )
        assertTrue(traccarCfg.isConfigured)
        AppPrefs.updateTraccarConfig(traccarCfg)
        assertEquals(traccarCfg, AppPrefs.traccarConfig.value)
        AppPrefs.clearTraccarConfig()
        assertFalse(AppPrefs.traccarConfig.value.isConfigured)

        // 5. Owner PIN salted SHA-256 hashing & constant-time verification (never stores plaintext)
        AppPrefs.clearSecurityPin()
        assertFalse(AppPrefs.hasSecurityPin.value)
        assertFalse("Short 3-digit PIN must be rejected", AppPrefs.setSecurityPin("123"))
        assertFalse("Non-numeric PIN must be rejected", AppPrefs.setSecurityPin("12ab"))
        assertTrue("Valid 6-digit PIN must succeed", AppPrefs.setSecurityPin("482910"))
        assertTrue(AppPrefs.hasSecurityPin.value)
        assertTrue(AppPrefs.verifySecurityPin("482910"))
        assertFalse(AppPrefs.verifySecurityPin("000000"))
        val rawStoredPrefs = context.getSharedPreferences("sayarati_v2", Context.MODE_PRIVATE).all.values.joinToString()
        assertFalse("Plaintext PIN must never be stored in SharedPreferences", rawStoredPrefs.contains("482910"))
        AppPrefs.clearSecurityPin()
        assertFalse(AppPrefs.hasSecurityPin.value)

        // 6. Persisted carStolenModeActive & PhoneUiState source badges
        AppPrefs.setCarStolenModeActive(true)
        assertTrue(AppPrefs.carStolenModeActive.value)
        AppPrefs.setCarStolenModeActive(false)
        assertFalse(AppPrefs.carStolenModeActive.value)

        assertEquals(
            "قطعة OBD-II",
            com.example.sayarati.ui.viewmodel.PhoneUiState(source = "obd").sourceBadgeArabic
        )
        assertEquals(
            "شبكة سيارتي",
            com.example.sayarati.ui.viewmodel.PhoneUiState(source = "mesh").sourceBadgeArabic
        )
        assertEquals(
            "شاشة السيارة",
            com.example.sayarati.ui.viewmodel.PhoneUiState(source = "net").sourceBadgeArabic
        )
    }

    @Test
    fun `all restored base maps are present preserve selection and never use baked-text navigation tiles`() {
        val ids = MapStyleEngine.builtinBaseMaps.map { it.id }.toSet()
        val expectedIds = setOf(
            "google_hybrid", "google_sat", "clarity", "esri_latest", "bing_aerial",
            "google_road", "google_terrain", "opentopo", "carto_voyager", "carto_dark",
            "eox", "nasa_veg", "nasa", "maptiler", "hybrid", "sentinel"
        )
        for (id in expectedIds) {
            assertTrue("Missing restored base map: $id", id in ids)
        }

        // Verify normalizeBaseId preserves user-selected maps and migrates only true legacy aliases
        for (id in expectedIds) {
            assertEquals("normalizeBaseId must not overwrite $id", id, MapStyleEngine.normalizeBaseId(id))
        }
        assertEquals("esri_latest", MapStyleEngine.normalizeBaseId("esri"))
        assertEquals("esri_latest", MapStyleEngine.normalizeBaseId("esrimax"))
        assertEquals("nasa", MapStyleEngine.normalizeBaseId("nasamodis"))
        assertEquals("google_terrain", MapStyleEngine.normalizeBaseId("esri_topo"))

        // Verify dark-base classification includes newly restored satellite maps
        assertTrue(com.example.sayarati.data.MapConfigState(baseId = "esri_latest").isDarkBase)
        assertTrue(com.example.sayarati.data.MapConfigState(baseId = "bing_aerial").isDarkBase)

        // Verify built-in fallback vector style is valid JSON with Arabic glyphs & upright symbol layers
        val fallback = MapStyleEngine.buildFallbackVectorStyle()
        assertEquals(8, fallback.optInt("version"))
        assertNotNull(fallback.optJSONObject("sources")?.optJSONObject("openmaptiles"))
        assertTrue((fallback.optJSONArray("layers")?.length() ?: 0) >= 8)

        // Seed disk cache with fallback style so buildBaseStyle stays 100% offline in unit tests
        FileStore.file("style_liberty_raw.json").writeText(fallback.toString())

        // Verify NO navigation map emits baked-text raster URLs (tile.opentopomap.org, lyrs=y, lyrs=m)
        val offlineSafeBases = listOf(
            "google_hybrid", "google_sat", "clarity", "esri_latest", "bing_aerial",
            "google_road", "google_terrain", "opentopo", "carto_voyager", "carto_dark",
            "eox", "nasa_veg", "nasa"
        )
        for (baseId in offlineSafeBases) {
            val styleJson = MapStyleEngine.buildBaseStyle(baseId, labels = true, nightDim = false)
            assertTrue("Style for $baseId must be valid JSON", styleJson.trimStart().startsWith("{"))
            assertFalse("Baked-text OpenTopoMap raster forbidden in $baseId", styleJson.contains("tile.opentopomap.org"))
            assertFalse("Baked-text Google lyrs=y forbidden in $baseId", styleJson.contains("lyrs=y"))
            assertFalse("Baked-text Google lyrs=m forbidden in $baseId", styleJson.contains("lyrs=m"))
        }

        // Verify Bing Aerial uses quadkey and Esri Latest uses ArcGIS World Imagery
        assertTrue(MapStyleEngine.buildBaseStyle("bing_aerial", labels = false).contains("{quadkey}"))
        assertTrue(MapStyleEngine.buildBaseStyle("esri_latest", labels = false).contains("services.arcgisonline.com"))
    }

    @Test
    fun `tuneSymbol enforces upright viewport alignment for POIs and upright connected Arabic for roads`() {
        // 1. Shop / POI point layer
        val poiLayer = org.json.JSONObject().put("id", "poi_r1").put("type", "symbol")
        val poiLayout = org.json.JSONObject()
            .put("text-field", "{name}")
            .put("icon-image", "cafe_11")
            .put("text-rotation-alignment", "map")
            .put("text-pitch-alignment", "map")
            .put("text-keep-upright", false)
            .put("text-letter-spacing", 0.15)
        MapStyleEngine.tuneSymbol(poiLayer, poiLayout, "poi_r1")
        assertEquals("viewport", poiLayout.optString("text-rotation-alignment"))
        assertEquals("viewport", poiLayout.optString("text-pitch-alignment"))
        assertEquals("viewport", poiLayout.optString("icon-rotation-alignment"))
        assertEquals("viewport", poiLayout.optString("icon-pitch-alignment"))
        assertTrue(poiLayout.optBoolean("text-keep-upright"))
        assertEquals(0.0, poiLayout.optDouble("text-letter-spacing"), 1e-6)

        // 2. Linear road label layer
        val roadLayer = org.json.JSONObject().put("id", "highway-name-major").put("type", "symbol")
        val roadLayout = org.json.JSONObject()
            .put("symbol-placement", "line")
            .put("text-field", "{name}")
            .put("text-keep-upright", false)
            .put("text-letter-spacing", 0.2)
        MapStyleEngine.tuneSymbol(roadLayer, roadLayout, "highway-name-major")
        assertEquals("line", roadLayout.optString("symbol-placement"))
        assertEquals("viewport", roadLayout.optString("text-pitch-alignment"))
        assertTrue(roadLayout.optBoolean("text-keep-upright"))
        assertEquals(0.0, roadLayout.optDouble("text-letter-spacing"), 1e-6)
    }

    @Test
    fun `zxing qr decoder decodes upright and rotated pairing payloads without ML Kit`() {
        val payload = """{"id":"car_7788","n":"سيارتي","uid":"OwnerUid_123"}"""
        val size = 240
        val encodeHints = mapOf(
            com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
            com.google.zxing.EncodeHintType.MARGIN to 2
        )
        val bitMatrix = com.google.zxing.MultiFormatWriter().encode(
            payload,
            com.google.zxing.BarcodeFormat.QR_CODE,
            size,
            size,
            encodeHints
        )
        val yData = ByteArray(size * size) { idx ->
            val x = idx % size
            val y = idx / size
            if (bitMatrix.get(x, y)) 0x10.toByte() else 0xF0.toByte()
        }
        val decoder = com.example.sayarati.ui.screens.ZxingQrDecoder()
        assertEquals(payload, decoder.decodeLuminance(yData, size, size))

        // Verify rotated 90-degree camera sensor frame also decodes cleanly
        val rotated = ByteArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                rotated[x * size + (size - 1 - y)] = yData[y * size + x]
            }
        }
        assertEquals(payload, decoder.decodeLuminance(rotated, size, size))
    }

    @Test
    fun `gradle build enforces debug-only App Check debug provider and removes ML Kit barcode`() {
        val candidates = listOf(File("app/build.gradle.kts"), File("build.gradle.kts"))
        val gradleFile = candidates.firstOrNull { it.exists() && it.readText().contains("firebase.appcheck") }
        assertNotNull("app/build.gradle.kts must exist", gradleFile)
        val text = gradleFile!!.readText()
        assertTrue(
            "firebase.appcheck.debug must be scoped to debugImplementation",
            text.contains("debugImplementation(libs.firebase.appcheck.debug)")
        )
        assertFalse(
            "firebase.appcheck.debug must NOT be in release implementation",
            Regex("""(?m)^\s*implementation\(libs\.firebase\.appcheck\.debug\)""").containsMatchIn(text)
        )
        assertFalse(
            "ML Kit barcode scanning should remain removed in favor of ZXing Core",
            Regex("""(?m)^\s*implementation\(libs\.mlkit\.barcode\.scanning\)""").containsMatchIn(text)
        )
    }
}





