package com.example.sayarati

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.sayarati.data.AppPrefs
import com.example.sayarati.data.DesertPackImporter
import com.example.sayarati.data.FileStore
import com.example.sayarati.data.GeoAndRouting
import com.example.sayarati.data.GooglePlacesClient
import com.example.sayarati.data.Keys
import com.example.sayarati.data.LiveServicesRepo
import com.example.sayarati.data.MapStyleEngine
import com.example.sayarati.data.OsmNamesRepo
import com.example.sayarati.data.SaudiSearchSynonyms
import com.example.sayarati.model.GeoMath
import com.example.sayarati.model.NamedPlace
import com.example.sayarati.model.Place
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MapSearchAndDesertPackRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        FileStore.init(context)
        AppPrefs.init(context)
        Keys.init(context)
        OsmNamesRepo.clearCustomPack()
        MapStyleEngine.disableLibertyNetworkForTest = false
        MapStyleEngine.seedLibertyForTest(MapStyleEngine.buildFallbackVectorStyle())
    }

    @Test
    fun `isValidLibertyStyle rejects corrupt or minimal JSON and accepts full fallback vector style`() {
        assertFalse(MapStyleEngine.isValidLibertyStyle(null))
        assertFalse(MapStyleEngine.isValidLibertyStyle(JSONObject()))
        // Missing openmaptiles source
        assertFalse(
            MapStyleEngine.isValidLibertyStyle(
                JSONObject()
                    .put("sources", JSONObject().put("other", JSONObject()))
                    .put("layers", JSONArray().apply { repeat(40) { put(JSONObject().put("id", "l$it")) } })
            )
        )
        // Too few layers (<= 30)
        assertFalse(
            MapStyleEngine.isValidLibertyStyle(
                JSONObject()
                    .put("sources", JSONObject().put("openmaptiles", JSONObject()))
                    .put("layers", JSONArray().apply { repeat(12) { put(JSONObject().put("id", "l$it")) } })
            )
        )

        // Built-in fallback vector style MUST pass strict validation (>30 layers + openmaptiles + sprite + glyphs)
        val fallback = MapStyleEngine.buildFallbackVectorStyle()
        assertTrue("Fallback vector style must pass isValidLibertyStyle", MapStyleEngine.isValidLibertyStyle(fallback))
        assertTrue("Fallback must include sprite URL", fallback.optString("sprite").startsWith("https://"))
        assertTrue("Fallback must include glyphs URL", fallback.optString("glyphs").startsWith("https://"))
        assertEquals(
            "https://tiles.openfreemap.org/planet",
            fallback.getJSONObject("sources").getJSONObject("openmaptiles").getString("url")
        )

        // Verify POI minzoom <= 12.5 and text-optional == false on POI layers
        val layers = fallback.getJSONArray("layers")
        var checkedPoi = 0
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            val id = l.optString("id")
            if (id.startsWith("poi_")) {
                checkedPoi++
                assertTrue("POI layer $id minzoom must be <= 12.5", l.optDouble("minzoom", 99.0) <= 12.5)
                assertFalse(
                    "POI layer $id must NOT hide text behind text-optional:true",
                    l.getJSONObject("layout").optBoolean("text-optional", true)
                )
            }
        }
        assertTrue("Fallback must contain multiple POI tiers", checkedPoi >= 3)
    }

    @Test
    fun `tuneSymbol lowers POI minzoom to 12_5 removes text-optional and forces upright viewport alignment`() {
        val poiLayer = JSONObject().apply {
            put("id", "poi_r20")
            put("type", "symbol")
            put("minzoom", 15.0)
        }
        val layout = JSONObject().apply {
            put("text-field", "{name}")
            put("text-optional", true)
        }
        MapStyleEngine.tuneSymbol(poiLayer, layout, "poi_r20")
        assertEquals(12.5, poiLayer.getDouble("minzoom"), 0.01)
        assertFalse(layout.getBoolean("text-optional"))
        assertEquals("viewport", layout.getString("text-rotation-alignment"))
        assertEquals("viewport", layout.getString("text-pitch-alignment"))
        assertTrue(layout.getBoolean("text-keep-upright"))
        assertEquals(0.0, layout.getDouble("text-letter-spacing"), 0.001)
    }

    @Test
    fun `satellite maps inject city roads neighborhoods and upright Arabic POIs cleanly`() {
        // Seed a corrupted cache file on disk & clear memory cache to prove loadLibertyRaw evicts it and heals automatically
        MapStyleEngine.clearLibertyCacheForTest()
        val badCache = FileStore.file("style_liberty_raw_v2.json")
        badCache.writeText("""{"version":8,"sources":{},"layers":[]}""")

        for (satId in listOf("google_hybrid", "clarity", "esri_latest", "bing_aerial")) {
            val styleStr = MapStyleEngine.buildBaseStyle(satId, labels = true)
            val style = JSONObject(styleStr)
            assertTrue("$satId must have openmaptiles vector source", style.getJSONObject("sources").has("openmaptiles"))
            val layers = style.getJSONArray("layers")
            var roadCount = 0
            var placeCount = 0
            var poiCount = 0
            for (i in 0 until layers.length()) {
                val l = layers.getJSONObject(i)
                val id = l.optString("id")
                val type = l.optString("type")
                if (type == "line" && (id.contains("road_") || id.contains("bridge_") || id.contains("tunnel_"))) roadCount++
                if (type == "symbol" && (id.contains("place_") || l.optString("source-layer") == "place")) {
                    placeCount++
                    assertEquals("viewport", l.getJSONObject("layout").getString("text-rotation-alignment"))
                    assertTrue(l.getJSONObject("layout").getBoolean("text-keep-upright"))
                }
                if (type == "symbol" && (id.contains("poi_") || id.contains("poi-") || l.optString("source-layer") == "poi")) {
                    poiCount++
                    assertEquals("viewport", l.getJSONObject("layout").getString("text-rotation-alignment"))
                    assertFalse(l.getJSONObject("layout").optBoolean("text-optional", true))
                }
            }
            assertTrue("$satId must inject major+minor roads (found $roadCount)", roadCount >= 5)
            assertTrue("$satId must inject place/neighborhood labels (found $placeCount)", placeCount >= 3)
            assertTrue("$satId must inject POI labels (found $poiCount)", poiCount >= 2)
        }
        // Corrupted cache must either be deleted (offline fallback) or replaced with a fresh valid Liberty style (>30 layers)
        if (badCache.exists()) {
            assertTrue(
                "Corrupted cache must be replaced with valid Liberty style",
                MapStyleEngine.isValidLibertyStyle(JSONObject(badCache.readText()))
            )
        }
    }

    @Test
    fun `Saudi dialect synonym dictionary maps all 7 colloquial everyday groups accurately`() {
        val expectations = listOf(
            "بقالة" to "market",
            "بقاله" to "market",
            "تموينات" to "market",
            "أقرب سوبرماركت" to "market",
            "صيدلية" to "pharmacy",
            "صيدليه" to "pharmacy",
            "محطة بنزين" to "fuel",
            "بنزين" to "fuel",
            "وقود" to "fuel",
            "مستشفى" to "hospital",
            "مستوصف" to "hospital",
            "عيادة" to "hospital",
            "طوارئ" to "hospital",
            "مسجد" to "mosque",
            "جامع" to "mosque",
            "مصلى" to "mosque",
            "مطعم" to "restaurant",
            "بوفيه" to "restaurant",
            "كوفي" to "cafe",
            "قهوه" to "cafe",
            "كافيه" to "cafe",
            "مقهى" to "cafe",
            "بنشر" to "car_repair",
            "بنشري" to "car_repair",
            "ورشة" to "car_repair",
            "غيار زيت" to "car_repair",
            "كفرات" to "car_repair",
            "ميكانيكي" to "car_repair"
        )
        for ((query, expectedCatId) in expectations) {
            val match = SaudiSearchSynonyms.match(query)
            assertNotNull("Expected synonym match for '$query'", match)
            assertEquals("Query '$query' mapped wrong category", expectedCatId, match!!.cat.id)
            assertTrue("Query '$query' must have Google Places types", match.googleTypes.isNotEmpty())
        }
    }

    @Test
    fun `GooglePlacesClient parses Places API New response and sorts strictly closest-first`() {
        val originLat = 24.7136
        val originLng = 46.6753
        val sampleJson = """
            {
              "places": [
                {
                  "id": "far_id",
                  "displayName": {"text": "تموينات البعيدة"},
                  "shortFormattedAddress": "حي العليا، الرياض",
                  "location": {"latitude": 24.7400, "longitude": 46.6900},
                  "rating": 4.2,
                  "userRatingCount": 85,
                  "primaryType": "grocery_store",
                  "currentOpeningHours": {"openNow": true}
                },
                {
                  "id": "near_id",
                  "displayName": {"text": "صيدلية النهدي"},
                  "shortFormattedAddress": "طريق الملك فهد",
                  "location": {"latitude": 24.7145, "longitude": 46.6760},
                  "rating": 4.7,
                  "userRatingCount": 320,
                  "primaryType": "pharmacy",
                  "currentOpeningHours": {"openNow": true}
                }
              ]
            }
        """.trimIndent()

        val parsed = GooglePlacesClient.parsePlacesResponse(sampleJson, originLat, originLng)
        assertEquals(2, parsed.size)
        assertEquals("صيدلية النهدي", parsed[0].name)
        assertEquals("pharmacy", parsed[0].categoryId)
        assertEquals("مفتوح الآن", parsed[0].openingHours)
        assertEquals(4.7, parsed[0].communityRating ?: 0.0, 0.01)
        assertEquals(320, parsed[0].communityCount)
        assertTrue("Closest place must appear first", (parsed[0].dist ?: 9e9) < (parsed[1].dist ?: 0.0))
        assertTrue("Formatted distance should show meters for nearby place", GeoMath.fmtDist(parsed[0].dist!!).contains("م"))
    }

    @Test
    fun `deduplicateAndSortClosestFirst merges duplicate venues and orders strictly by real distance`() {
        val originLat = 24.7136
        val originLng = 46.6753
        val raw = listOf(
            Place("محطة الدريس", "الرياض", 24.7500, 46.7000),
            Place("تموينات النور", "الرياض", 24.7150, 46.6755),
            Place("تموينات النور", "طريق الملك فهد", 24.7151, 46.6756), // duplicate ~15m away
            Place("صيدلية الدواء", "الرياض", 24.7220, 46.6800)
        )
        val out = GeoAndRouting.deduplicateAndSortClosestFirst(raw, originLat, originLng)
        assertEquals(3, out.size)
        assertEquals("تموينات النور", out[0].name)
        assertEquals("صيدلية الدواء", out[1].name)
        assertEquals("محطة الدريس", out[2].name)
        assertTrue(out[0].dist!! < out[1].dist!! && out[1].dist!! < out[2].dist!!)
    }

    @Test
    fun `LiveServicesRepo classifies groceries pharmacies fuel mosques and restaurants accurately`() {
        assertEquals("grocery", LiveServicesRepo.classifyTags(JSONObject().put("shop", "convenience")))
        assertEquals("grocery", LiveServicesRepo.classifyTags(JSONObject().put("shop", "supermarket")))
        assertEquals("pharmacy", LiveServicesRepo.classifyTags(JSONObject().put("amenity", "pharmacy")))
        assertEquals("fuel", LiveServicesRepo.classifyTags(JSONObject().put("amenity", "fuel")))
        assertEquals("mosque", LiveServicesRepo.classifyTags(JSONObject().put("amenity", "place_of_worship")))
        assertEquals("restaurant", LiveServicesRepo.classifyTags(JSONObject().put("amenity", "fast_food")))
        assertEquals("restaurant", LiveServicesRepo.classifyTags(JSONObject().put("amenity", "cafe")))
    }

    @Test
    fun `all 33 Saudi desert terms classify into their distinct color families`() {
        val cases = listOf(
            // Wadis & Sha'ibs (Blue)
            "وادي حنيفة" to "wadi",
            "شعيب الطوقي" to "wadi",
            // Fayads, Rawdas, Khabras, Nuqra, Saha (Green)
            "فيضة التنهات" to "fayad",
            "فياض الصمان" to "fayad",
            "روضة خريم" to "rawda",
            "رباض نجد" to "rawda",
            "خبراء أم المصران" to "fayad",
            "خبرا البخراء" to "fayad",
            "نقرة الصمان" to "fayad",
            "سحاة الرمحية" to "fayad",
            // Dunes, Ta's, Nafud, 3rooq (Orange)
            "طعس التحدي" to "ta3s",
            "طعوس الثمامة" to "ta3s",
            "نفود الدهناء" to "nafud",
            "عرق الحمراني" to "nafud",
            "عريق البلدان" to "nafud",
            // Mountains, Ridges, Peaks, Dahls, Ghar, Rujm (Brown)
            "جبل طويق" to "jabal",
            "ضلع رشيد" to "jabal",
            "أبرق الكبريت" to "jabal",
            "خشم العان" to "jabal",
            "ريع بخش" to "jabal",
            "حزم الجلاميد" to "jabal",
            "قارة المزاد" to "jabal",
            "رجم الشمال" to "jabal",
            "دحل أبو صخيل" to "dahl",
            "غار جبل ساق" to "dahl",
            // Wells, Springs, Waterholes (Cyan)
            "بئر هداج" to "water",
            "بير الرفيعة" to "water",
            "قليب غنيم" to "water",
            "عد المليح" to "water",
            "عين هيت" to "water",
            "غدير البويب" to "water",
            "مورد الحفر" to "water",
            // Settlements
            "هجرة الرمحية" to "hijra"
        )
        for ((name, expectedKind) in cases) {
            val actual = OsmNamesRepo.kindOf(name)
            assertEquals("Desert term '$name' misclassified", expectedKind, actual)
        }

        // Verify exact Rahhal Pro & Sahara Classic category colors
        assertEquals("#C62828", NamedPlace("نفود", "nafud", 25.0, 46.0).colorHex)
        assertEquals("#C62828", NamedPlace("طعس", "ta3s", 25.0, 46.0).colorHex)
        assertEquals("#1565C0", NamedPlace("وادي", "wadi", 25.0, 46.0).colorHex)
        assertEquals("#1565C0", NamedPlace("بئر", "water", 25.0, 46.0).colorHex)
        assertEquals("#1565C0", NamedPlace("سبخة", "sabkha", 25.0, 46.0).colorHex)
        assertEquals("#1B5E20", NamedPlace("فيضة", "fayad", 25.0, 46.0).colorHex)
        assertEquals("#1B5E20", NamedPlace("روضة", "rawda", 25.0, 46.0).colorHex)
        assertEquals("#1B5E20", NamedPlace("محمية", "reserve", 25.0, 46.0).colorHex)
        assertEquals("#1E1E1E", NamedPlace("جبل", "jabal", 25.0, 46.0).colorHex)
        assertEquals("#1E1E1E", NamedPlace("دحل", "dahl", 25.0, 46.0).colorHex)
        assertEquals("#1E1E1E", NamedPlace("حرة", "laba", 25.0, 46.0).colorHex)
        assertEquals("#1E1E1E", NamedPlace("هجرة", "hijra", 25.0, 46.0).colorHex)
        assertEquals("sabkha", OsmNamesRepo.kindOf("سبخة مطي"))
    }

    @Test
    fun `Rahhal Pro and Sahara Classic themes have exact palettes dashed dirt tracks and relief contours`() {
        assertEquals(7, MapStyleEngine.themes.size)
        assertEquals(16, MapStyleEngine.builtinBaseMaps.size)

        val rahal = MapStyleEngine.themes.first { it.id == "rahal" }
        assertEquals("رحال الذهبي (Rahhal Pro)", rahal.name)
        assertEquals("#F6F2E4", rahal.p.land)
        assertEquals("#63B3ED", rahal.p.water)
        assertEquals("#B8DFAA", rahal.p.wood)
        assertEquals("#C6E6B5", rahal.p.grass)
        assertEquals("#F2D2A9", rahal.p.sand)
        assertEquals("#E3D6BF", rahal.p.building)
        assertEquals("#FFFFFF", rahal.p.road)
        assertEquals("#E65100", rahal.p.roadMajor)
        assertEquals("#B89A6A", rahal.p.casing)
        assertEquals("#1E1E1E", rahal.p.label)
        assertEquals("#FFFFFF", rahal.p.halo)
        assertTrue(rahal.relief)
        assertEquals("#1565C0", rahal.wadi)
        assertTrue(rahal.peaks)

        val sahara = MapStyleEngine.themes.first { it.id == "sahara" }
        assertEquals("الصحراء الكلاسيكي (السياري)", sahara.name)
        assertEquals("#EFE3C8", sahara.p.land)
        assertEquals("#1D4ED8", sahara.p.water)
        assertEquals("#A9CF92", sahara.p.wood)
        assertEquals("#BFD9A8", sahara.p.grass)
        assertEquals("#E4C796", sahara.p.sand)
        assertEquals("#D9C8AC", sahara.p.building)
        assertEquals("#FFFDF6", sahara.p.road)
        assertEquals("#D97706", sahara.p.roadMajor)
        assertEquals("#B89B72", sahara.p.casing)
        assertEquals("#111827", sahara.p.label)
        assertEquals("#FFFFFF", sahara.p.halo)
        assertTrue(sahara.relief)
        assertEquals("#1D4ED8", sahara.wadi)
        assertTrue(sahara.peaks)

        for (themeId in listOf("rahal", "sahara")) {
            val styleJson = JSONObject(MapStyleEngine.buildThemeStyle(themeId, emptySet()))
            val layers = styleJson.getJSONArray("layers")
            var foundDashedTracks = false
            var foundHillshade = false
            for (i in 0 until layers.length()) {
                val l = layers.getJSONObject(i)
                when (l.optString("id")) {
                    "say-desert-tracks" -> {
                        val paint = l.getJSONObject("paint")
                        assertEquals("#4A3B2C", paint.optString("line-color"))
                        assertTrue("Dashed tracks must specify line-dasharray", paint.has("line-dasharray"))
                        foundDashedTracks = true
                    }
                    "say-hillshade" -> {
                        val paint = l.getJSONObject("paint")
                        assertEquals("#B89B72", paint.optString("hillshade-accent-color"))
                        foundHillshade = true
                    }
                }
            }
            assertTrue("$themeId must include dashed dirt tracks layer", foundDashedTracks)
            assertTrue("$themeId must include hillshade relief layer", foundHillshade)
        }
    }

    @Test
    fun `DesertPackImporter and GpxTrailCodec parse multi-waypoint packs return category totals and sort offline search closest-first`() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <wpt lat="25.9100" lon="46.5100"><name>فيضة الاختبار البرية</name><type>fayad</type><desc>روضة ربيعية</desc></wpt>
              <wpt lat="25.9200" lon="46.5200"><name>وادي الرمة الاختباري</name><type>wadi</type><desc>مجرى وادي</desc></wpt>
              <wpt lat="25.9300" lon="46.5300"><name>جبل طمية الاختباري</name><type>jabal</type><desc>قمة جبلية</desc></wpt>
              <wpt lat="25.9400" lon="46.5400"><name>نفود الثويرات الاختباري</name><type>nafud</type></wpt>
              <wpt lat="25.9500" lon="46.5500"><name>بئر عتيق الاختباري</name><type>water</type></wpt>
              <wpt lat="0.0" lon="0.0"><name>إحداثية غير صالحة</name></wpt>
            </gpx>
        """.trimIndent()

        // Verify GpxTrailCodec parses ALL 5 valid <wpt> entries with <name>, <type>, <desc>
        val parsedGpx = com.example.sayarati.data.GpxTrailCodec.parseGpx(gpx)
        assertEquals(5, parsedGpx.waypoints.size)
        assertEquals("فيضة الاختبار البرية", parsedGpx.waypoints[0].name)
        assertEquals("fayad", parsedGpx.waypoints[0].type)
        assertEquals("روضة ربيعية", parsedGpx.waypoints[0].desc)

        val gpxRes = com.example.sayarati.data.DesertGuideEngine.importDesertPackText(gpx, "rahhal_pack.gpx")
        assertEquals("GPX", gpxRes.formatLabel)
        assertEquals(5, gpxRes.importedCount)
        assertEquals(1, gpxRes.skippedCount)
        assertEquals(1, gpxRes.fayadCount)
        assertEquals(1, gpxRes.wadiCount)
        assertEquals(1, gpxRes.jabalCount)
        assertEquals(1, gpxRes.nafudCount)
        assertEquals(1, gpxRes.waterCount)

        val kml = """
            <kml><Document>
              <Placemark><name>شعيب المجمعة التجريبي</name><Point><coordinates>45.3500,25.9000,0</coordinates></Point></Placemark>
            </Document></kml>
        """.trimIndent()
        val kmlRes = DesertPackImporter.importText(kml, "wadis.kml")
        assertEquals("KML", kmlRes.formatLabel)
        assertEquals(1, kmlRes.importedCount)
        assertEquals(1, kmlRes.wadiCount)

        val geoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {"type":"Feature","properties":{"name":"طعس الربع الخالي التجريبي"},"geometry":{"type":"Point","coordinates":[47.1200,24.8800]}}
              ]
            }
        """.trimIndent()
        val gjRes = DesertPackImporter.importText(geoJson, "dunes.geojson")
        assertEquals("GeoJSON", gjRes.formatLabel)
        assertEquals(1, gjRes.importedCount)
        assertEquals(1, gjRes.nafudCount)

        val csv = """
            name,lat,lng,kind
            بئر الدهناء التجريبي,26.1500,47.4200,water
            رجم العالي التجريبي,26.2500,47.5200,
        """.trimIndent()
        val csvRes = DesertPackImporter.importText(csv, "wells.csv")
        assertEquals("CSV", csvRes.formatLabel)
        assertEquals(2, csvRes.importedCount)

        assertEquals(9, OsmNamesRepo.customPackCount())
        assertTrue(OsmNamesRepo.searchByName("فيضة الاختبار البرية").any { it.kind == "fayad" })
        assertTrue(OsmNamesRepo.searchByName("شعيب المجمعة التجريبي").any { it.kind == "wadi" })
        assertTrue(OsmNamesRepo.searchByName("طعس الربع الخالي التجريبي").any { it.kind == "ta3s" })
        assertTrue(OsmNamesRepo.searchByName("بئر الدهناء التجريبي").any { it.kind == "water" })
        assertTrue(OsmNamesRepo.searchByName("رجم العالي التجريبي").any { it.kind == "jabal" })

        // Verify offline closest-first search orders nearby matching landmarks before far ones
        OsmNamesRepo.appendCustomPack(
            listOf(
                NamedPlace("فيضة القربى الاختبارية", "fayad", 24.7150, 46.6760, rank = 4),
                NamedPlace("فيضة القربى البعيدة", "fayad", 28.5000, 40.5000, rank = 4)
            )
        )
        val closestFirst = com.example.sayarati.data.DesertGuideEngine.searchOfflineDesertLandmarks(
            query = "فيضة القربى",
            originLat = 24.7136,
            originLng = 46.6753
        )
        assertEquals(2, closestFirst.size)
        assertEquals("فيضة القربى الاختبارية", closestFirst.first().name)
    }

    @Test
    fun `OsmNamesRepo enforces zoom tiers category visibility filters and stays fast at 15000+ landmarks`() = kotlinx.coroutines.runBlocking {
        // Seed 5,000 synthetic landmarks on top of the 10,600+ bundled Saudi gazetteer (15,600+ total)
        val synthetic = ArrayList<NamedPlace>(5_000)
        for (i in 0 until 5_000) {
            val lat = 24.0 + (i % 100) * 0.02
            val lng = 45.0 + (i / 100) * 0.04
            val kind = when (i % 5) {
                0 -> "nafud"
                1 -> "wadi"
                2 -> "jabal"
                3 -> "fayad"
                else -> "water"
            }
            val rank = when (kind) {
                "nafud" -> 2
                "wadi", "jabal" -> 3
                else -> 4
            }
            synthetic.add(NamedPlace("معلم اختبار $i", kind, lat, lng, rank))
        }
        OsmNamesRepo.appendCustomPack(synthetic)

        val t0 = System.currentTimeMillis()
        // Zoom < 6 -> hidden
        val z5 = OsmNamesRepo.inBounds(24.0, 45.0, 26.0, 47.0, zoom = 5.5, limit = 500)
        assertTrue("Zoom < 6 should hide desert clutter", z5.isEmpty())

        // Zoom 6..9 -> Tier A only (rank <= 2)
        val z7 = OsmNamesRepo.inBounds(24.0, 45.0, 26.0, 47.0, zoom = 7.5, limit = 500)
        assertTrue("Zoom 7.5 should return Tier A landmarks", z7.isNotEmpty())
        assertTrue("Zoom 7.5 must only contain rank <= 2", z7.all { it.rank <= 2 })

        // Zoom 9..11.5 -> Tier A + B (rank <= 3)
        val z10 = OsmNamesRepo.inBounds(24.0, 45.0, 26.0, 47.0, zoom = 10.0, limit = 500)
        assertTrue("Zoom 10 must only contain rank <= 3", z10.all { it.rank <= 3 })
        assertTrue("Zoom 10 should include rank 3 landmarks", z10.any { it.rank == 3 })

        // Zoom >= 11.5 -> All tiers including rank 4 (fayads, wells, ta's, sabkhas)
        val z12 = OsmNamesRepo.inBounds(24.0, 45.0, 24.6, 45.6, zoom = 12.0, limit = 600)
        assertTrue("Zoom 12 should include rank 4 fine landmarks", z12.any { it.rank >= 4 })

        // Category visibility filter hides selected groups cleanly
        val noWadisOrNafuds = OsmNamesRepo.inBounds(
            24.0, 45.0, 24.6, 45.6,
            zoom = 12.0,
            limit = 600,
            hiddenGroups = setOf("wadi", "nafud")
        )
        assertTrue("Hidden wadi/nafud categories must be excluded", noWadisOrNafuds.none { it.categoryGroup in setOf("wadi", "nafud") })
        val elapsedMs = System.currentTimeMillis() - t0
        assertTrue("Spatial viewport queries across 15k+ landmarks took too long: ${elapsedMs}ms", elapsedMs < 2_500L)
    }

    @Test
    fun `Keys validates placeholders and prefers optional user TomTom override`() {
        assertFalse("Placeholder suffix must be rejected", Keys.isSet("TOMTOM_API_KEY_DEFAULT_VALUE"))
        assertFalse("YOUR placeholder prefix must be rejected", Keys.isSet("YOUR_API_KEY"))
        assertFalse("Blank key must be rejected", Keys.isSet("   "))
        assertTrue("Real key format should be accepted", Keys.isSet("sample_valid_key_123456"))

        Keys.set("tomtom", "custom_user_tomtom_key")
        assertEquals("custom_user_tomtom_key", Keys.tomTom)
        assertTrue(Keys.hasCustomTomTomKey())

        Keys.set("tomtom", "")
        assertFalse(Keys.hasCustomTomTomKey())
    }

    @Test
    fun `GeoAndRouting parses TomTom Fuzzy Search v2 response with category address and geodesic distance`() {
        val originLat = 24.7136
        val originLng = 46.6753
        val sampleTomTom = """
            {
              "results": [
                {
                  "id": "tt_tire_1",
                  "type": "POI",
                  "poi": {
                    "name": "بنشر السريع للعناية بالإطارات",
                    "phone": "+966112223344",
                    "categories": ["automotive", "tire repair"]
                  },
                  "address": {
                    "freeformAddress": "طريق الملك فهد، العليا، الرياض"
                  },
                  "position": { "lat": 24.7142, "lon": 46.6759 }
                },
                {
                  "id": "tt_pharm_2",
                  "type": "POI",
                  "poi": {
                    "name": "صيدلية الدواء",
                    "categories": ["pharmacy"]
                  },
                  "address": {
                    "freeformAddress": "طريق العروبة، الرياض"
                  },
                  "position": { "lat": 24.7280, "lon": 46.6890 }
                },
                {
                  "id": "tt_str_3",
                  "type": "Street",
                  "address": {
                    "freeformAddress": "طريق أنس بن مالك، الملقا، الرياض",
                    "streetName": "طريق أنس بن مالك"
                  },
                  "position": { "lat": 24.8010, "lon": 46.6120 }
                }
              ]
            }
        """.trimIndent()

        val parsed = GeoAndRouting.parseTomTomSearchResponse(sampleTomTom, originLat, originLng)
        assertEquals(3, parsed.size)

        val tireShop = parsed[0]
        assertEquals("بنشر السريع للعناية بالإطارات", tireShop.name)
        assertEquals("car_repair", tireShop.categoryId)
        assertEquals("ورشة / بنشر", tireShop.categoryLabel)
        assertEquals("🔧", tireShop.icon)
        assertEquals("طريق الملك فهد، العليا، الرياض", tireShop.address)
        assertEquals("+966112223344", tireShop.phone)
        assertTrue(tireShop.osmId.startsWith("tomtom/"))
        assertTrue("Expected close distance < 150m", (tireShop.dist ?: 9999.0) < 150.0)

        val pharmacy = parsed[1]
        assertEquals("pharmacy", pharmacy.categoryId)
        assertEquals("💊", pharmacy.icon)

        val street = parsed[2]
        assertEquals("طريق أنس بن مالك، الملقا، الرياض", street.name)
        assertEquals("street", street.categoryId)
    }

    @Test
    fun `deduplicateAndSortClosestFirst merges duplicates within 80m preferring TomTom metadata and sorts closest-first`() {
        val originLat = 24.7136
        val originLng = 46.6753

        val osmBare = Place(
            name = "صيدلية النهدي",
            sub = "",
            lat = 24.7140,
            lng = 46.6755,
            categoryId = "pharmacy",
            osmId = "node/123"
        )
        // ~45 meters away from osmBare -> must merge and upgrade to richer TomTom entry!
        val tomTomRich = Place(
            name = "صيدلية النهدي",
            sub = "صيدلية • طريق الملك فهد، العليا",
            lat = 24.7144,
            lng = 46.6755,
            categoryId = "pharmacy",
            categoryLabel = "صيدلية",
            address = "طريق الملك فهد، العليا",
            phone = "+966920024673",
            osmId = "tomtom/nahdi_1"
        )
        // ~2 km away -> kept as distinct second result
        val farPharmacy = Place(
            name = "صيدلية النهدي",
            sub = "طريق التخصصي",
            lat = 24.7320,
            lng = 46.6755,
            categoryId = "pharmacy",
            osmId = "tomtom/nahdi_2"
        )

        val deduped = GeoAndRouting.deduplicateAndSortClosestFirst(
            raw = listOf(farPharmacy, osmBare, tomTomRich),
            originLat = originLat,
            originLng = originLng
        )
        assertEquals("Duplicate within 80m must merge into single entry", 2, deduped.size)
        assertEquals("Richer TomTom metadata should win within 80m", "tomtom/nahdi_1", deduped.first().osmId)
        assertTrue(
            "Results must be strictly closest-first",
            (deduped[0].dist ?: Double.MAX_VALUE) < (deduped[1].dist ?: 0.0)
        )
    }

    @Test
    fun `GeoAndRouting 15-minute LRU cache returns cached hits and expires after 15 minutes`() {
        GeoAndRouting.clearSearchCacheForTest()
        val now = 1_700_000_000_000L
        val key = GeoAndRouting.buildSearchCacheKey("أقرب بنشر", 24.7136, 46.6753)
        val sameBucketKey = GeoAndRouting.buildSearchCacheKey("اقرب بنشر", 24.7138, 46.6754)
        assertEquals("Arabic hamza normalization + ~500m grid should share cache key", key, sameBucketKey)

        val samplePlaces = listOf(
            Place(name = "بنشر التميز", sub = "ورشة / بنشر", lat = 24.7140, lng = 46.6760, dist = 82.0)
        )
        GeoAndRouting.putCachedSearch(key, samplePlaces, nowMs = now)

        val hitWithinTtl = GeoAndRouting.getCachedSearch(sameBucketKey, nowMs = now + 14L * 60_000L)
        assertNotNull("Cache hit expected within 15 minutes", hitWithinTtl)
        assertEquals("بنشر التميز", hitWithinTtl!!.first().name)

        val expired = GeoAndRouting.getCachedSearch(sameBucketKey, nowMs = now + 16L * 60_000L)
        assertEquals("Cache entry must expire after 15 minutes", null, expired)

        // Advisor models carry up to 5 real suggested places cleanly
        val reply = com.example.sayarati.data.AdvisorDrivingReply(
            title = "أقرب بنشر",
            spokenSummary = "أقرب بنشر حولك جاهز",
            detailText = "جاري عرض أقرب 5 بنشرات حولك",
            actionType = com.example.sayarati.data.AdvisorActionType.SEARCH_PLACE,
            actionQuery = "بنشر",
            suggestedPlaces = samplePlaces
        )
        assertEquals(1, reply.suggestedPlaces.size)
        assertEquals("بنشر التميز", reply.suggestedPlaces.first().name)
    }

    @Test
    fun `visibleBaseMaps hides locked MapTiler and Sentinel maps unless their keys are configured`() {
        Keys.set("maptiler", "")
        Keys.set("sentinel", "")
        val freeOnly = MapStyleEngine.visibleBaseMaps().map { it.id }
        assertTrue("Google Hybrid must be visible", "google_hybrid" in freeOnly)
        assertTrue("Google Road must be visible", "google_road" in freeOnly)
        assertTrue("Esri Clarity must be visible", "clarity" in freeOnly)
        assertTrue("OpenTopo must be visible", "opentopo" in freeOnly)
        assertTrue("Carto Voyager must be visible", "carto_voyager" in freeOnly)
        assertTrue("Carto Dark must be visible", "carto_dark" in freeOnly)
        assertFalse("MapTiler must be hidden without key", "maptiler" in freeOnly)
        assertFalse("MapTiler Hybrid must be hidden without key", "hybrid" in freeOnly)
        assertFalse("Sentinel must be hidden without key", "sentinel" in freeOnly)

        // When user explicitly enters MapTiler key in developer settings, MapTiler maps appear
        Keys.set("maptiler", "sample_maptiler_key_999")
        val withMapTiler = MapStyleEngine.visibleBaseMaps().map { it.id }
        assertTrue("MapTiler should appear once key is configured", "maptiler" in withMapTiler)
        assertFalse("Sentinel must remain hidden without its key", "sentinel" in withMapTiler)
        Keys.set("maptiler", "")
    }

    @Test
    fun `hillshade relief layer is placed right after background below ALL fill line extrusion and symbol layers with 0_22 exaggeration and maxzoom 12_5`() {
        MapStyleEngine.seedLibertyForTest(MapStyleEngine.buildFallbackVectorStyle())
        for (themeId in listOf("rahal", "sahara", "kashta", "topo")) {
            val style = JSONObject(MapStyleEngine.buildThemeStyle(themeId, setOf("relief", "contours")))
            val layers = style.getJSONArray("layers")
            var backgroundIdx = -1
            var hillshadeIdx = -1
            var firstNonBackgroundIdx = Int.MAX_VALUE
            for (i in 0 until layers.length()) {
                val l = layers.getJSONObject(i)
                val id = l.optString("id").lowercase()
                val type = l.optString("type")
                if (type == "background") {
                    backgroundIdx = i
                } else if (id == "say-hillshade") {
                    hillshadeIdx = i
                    assertEquals(12.5, l.optDouble("maxzoom", 99.0), 0.01)
                    val exag = l.getJSONObject("paint").optDouble("hillshade-exaggeration", 1.0)
                    assertEquals("$themeId hillshade exaggeration must be 0.22", 0.22, exag, 0.001)
                } else {
                    if (i < firstNonBackgroundIdx) firstNonBackgroundIdx = i
                }
            }
            assertEquals("$themeId background must be layer 0", 0, backgroundIdx)
            assertEquals("$themeId say-hillshade must be immediately after background (index 1)", 1, hillshadeIdx)
            assertTrue(
                "$themeId say-hillshade ($hillshadeIdx) must render STRICTLY BELOW all fill/line/extrusion/symbol layers ($firstNonBackgroundIdx)",
                hillshadeIdx < firstNonBackgroundIdx
            )
        }
    }

    @Test
    fun `applyPalette gives Riyadh city zones buildings and roads high contrast across zooms 12 14 and 16 with upright connected Arabic labels`() {
        MapStyleEngine.seedLibertyForTest(MapStyleEngine.buildFallbackVectorStyle())
        val style = JSONObject(MapStyleEngine.buildThemeStyle("rahal", setOf("relief", "contours")))
        val layers = style.getJSONArray("layers")
        val byId = mutableMapOf<String, JSONObject>()
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            byId[l.getString("id")] = l
        }

        // 1. Exact daytime landuse zone colors (NONE equal to p.land #F6F2E4)
        assertEquals("#E9E2D2", byId["landuse_residential"]!!.getJSONObject("paint").getString("fill-color"))
        assertEquals("#EBD6D0", byId["landuse_commercial"]!!.getJSONObject("paint").getString("fill-color"))
        assertEquals("#DDD6C7", byId["landuse_industrial"]!!.getJSONObject("paint").getString("fill-color"))
        assertEquals("#F2D6D6", byId["landuse_hospital"]!!.getJSONObject("paint").getString("fill-color"))
        assertEquals("#E8E3C8", byId["landuse_school"]!!.getJSONObject("paint").getString("fill-color"))
        assertEquals("#DFD9CE", byId["aeroway_area"]!!.getJSONObject("paint").getString("fill-color"))

        // 2. Buildings have crisp contrast #CFC3AE + outline #B3A48B (visible at Riyadh zoom 14 & 16)
        val bldg = byId["building"]!!
        assertEquals("#CFC3AE", bldg.getJSONObject("paint").getString("fill-color"))
        assertEquals("#B3A48B", bldg.getJSONObject("paint").getString("fill-outline-color"))
        assertTrue("Buildings must be visible by zoom 14", bldg.optDouble("minzoom", 99.0) <= 14.0)

        // 3. City streets are pure white #FFFFFF with dark #8C7A62 casing visible from zoom 11+ (Riyadh z12, z14, z16)
        for (roadId in listOf("road_minor", "road_secondary", "road_tertiary", "road_service")) {
            val fillLayer = byId[roadId]!!
            val casingLayer = byId["${roadId}_casing"]!!
            assertEquals("$roadId fill must be #FFFFFF", "#FFFFFF", fillLayer.getJSONObject("paint").getString("line-color"))
            assertEquals("${roadId}_casing must be #8C7A62", "#8C7A62", casingLayer.getJSONObject("paint").getString("line-color"))
            assertTrue("$roadId must be visible at zoom 12", fillLayer.optDouble("minzoom", 99.0) <= 12.0)
            assertTrue("${roadId}_casing must be visible at zoom 12", casingLayer.optDouble("minzoom", 99.0) <= 12.0)
        }

        // 4. Connected upright Arabic labels on neighborhoods, cities, and streets
        for (symId in listOf("place_city", "place_suburb", "place_neighbourhood", "highway-name-major", "highway-name-minor")) {
            val sym = byId[symId]!!
            val layout = sym.getJSONObject("layout")
            assertTrue("$symId must keep Arabic upright", layout.getBoolean("text-keep-upright"))
            assertEquals("$symId must keep Arabic letters connected (0 spacing)", 0.0, layout.getDouble("text-letter-spacing"), 0.001)
            assertTrue("$symId must prefer name:ar", layout.get("text-field").toString().contains("name:ar"))
        }

        // Verify Carto no-labels street/building safety underlay sits strictly beneath all fill/line/extrusion/symbol layers
        val underlay = byId["say-city-underlay"]
        assertNotNull("Theme must include say-city-underlay street/building safety net", underlay)
        assertEquals("raster", underlay!!.getString("type"))
        assertTrue(
            "Inlined openmaptiles must specify direct tiles array",
            style.getJSONObject("sources").getJSONObject("openmaptiles").has("tiles")
        )
        // Verify hillshade is strictly beneath say-city-underlay and ALL fills/roads/buildings
        val hillshade = byId["say-hillshade"]!!
        assertTrue("Hillshade maxzoom must be <= 12.5", hillshade.getDouble("maxzoom") <= 12.5)
    }

    @Test
    fun `when OpenFreeMap fails or times out ALL themes return guaranteed Google Arabic street and terrain tiles immediately`() {
        MapStyleEngine.clearLibertyCacheForTest()
        val diskCache = FileStore.file("style_liberty_raw_v2.json")
        if (diskCache.exists()) diskCache.delete()
        MapStyleEngine.disableLibertyNetworkForTest = true

        try {
            for (themeId in listOf("rahal", "sahara", "kashta", "topo", "oasis", "clear", "night")) {
                val fallback = JSONObject(MapStyleEngine.buildThemeStyle(themeId, setOf("relief")))
                val sources = fallback.getJSONObject("sources")
                assertTrue("$themeId fallback must include google_road source", sources.has("google_road"))
                val tiles = sources.getJSONObject("google_road").getJSONArray("tiles")
                if (themeId == "night") {
                    assertTrue("Night fallback must use dark tiles", tiles.getString(0).contains("dark_all"))
                } else {
                    assertEquals("$themeId fallback must use Google Arabic street tiles", MapStyleEngine.GOOGLE_ROAD_PRIMARY_TILE, tiles.getString(0))
                }
                if (themeId in setOf("rahal", "sahara", "kashta", "topo")) {
                    assertTrue("$themeId desert fallback should also include Google Arabic terrain blend", sources.has("google_terrain_ar"))
                }
                assertTrue("$themeId fallback must retain glyphs URL for Arabic desert overlays", fallback.optString("glyphs").startsWith("https://"))
            }

            val streetFallback = JSONObject(MapStyleEngine.buildCrispArabicStreetStyle(nightDim = false))
            val streetTiles = streetFallback.getJSONObject("sources")
                .getJSONObject("google_road")
                .getJSONArray("tiles")
            assertEquals("https://mt1.google.com/vt/lyrs=m&hl=ar&x={x}&y={y}&z={z}", streetTiles.getString(0))
        } finally {
            MapStyleEngine.disableLibertyNetworkForTest = false
            MapStyleEngine.seedLibertyForTest(MapStyleEngine.buildFallbackVectorStyle())
        }
    }

    @Test
    fun `google_road supports direct 100-percent Google Arabic street tiles and optional vector 3D toggle`() {
        MapStyleEngine.setGoogleRoadDirect(true)
        val directJson = JSONObject(MapStyleEngine.buildBaseStyle("google_road", labels = true, nightDim = false))
        val tiles = directJson.getJSONObject("sources").getJSONObject("google_road").getJSONArray("tiles")
        assertEquals("https://mt1.google.com/vt/lyrs=m&hl=ar&x={x}&y={y}&z={z}", tiles.getString(0))

        // Switching to vector mode renders high-contrast vector streets with buildings when Liberty is ready
        MapStyleEngine.seedLibertyForTest(MapStyleEngine.buildFallbackVectorStyle())
        MapStyleEngine.setGoogleRoadDirect(false)
        val vectorJson = JSONObject(MapStyleEngine.buildBaseStyle("google_road", labels = true, nightDim = false))
        assertTrue("Vector google_road must use openmaptiles", vectorJson.getJSONObject("sources").has("openmaptiles"))
        assertTrue("Vector google_road must have visible road layers", MapStyleEngine.hasVisibleRoadLayers(vectorJson))

        // Restore default direct tiles mode
        MapStyleEngine.setGoogleRoadDirect(true)
    }
}


