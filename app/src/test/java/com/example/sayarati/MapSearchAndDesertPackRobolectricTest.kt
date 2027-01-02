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
    fun `satellite maps include guaranteed Arabic roads and labels without CARTO or blank vector overlays`() {
        val hybridJson = JSONObject(MapStyleEngine.buildBaseStyle("google_hybrid", labels = true))
        val hybridTiles = hybridJson.getJSONObject("sources").getJSONObject("google_hybrid").getJSONArray("tiles")
        assertEquals(MapStyleEngine.GOOGLE_HYBRID_PRIMARY_TILE, hybridTiles.getString(0))
        assertTrue("google_hybrid must keep Arabic glyphs", hybridJson.optString("glyphs").startsWith("https://"))

        val hybridNoLabels = JSONObject(MapStyleEngine.buildBaseStyle("google_hybrid", labels = false))
        assertTrue(
            "google_hybrid with nolabels must switch to pure satellite lyrs=s",
            hybridNoLabels.getJSONObject("sources").getJSONObject("google_hybrid").getJSONArray("tiles").getString(0).contains("lyrs=s")
        )

        for (satId in listOf("clarity", "esri_latest", "bing_aerial")) {
            val styleStr = MapStyleEngine.buildBaseStyle(satId, labels = true)
            assertFalse("$satId must NEVER contain CARTO URLs", styleStr.contains("cartocdn", ignoreCase = true))
            val style = JSONObject(styleStr)
            val sources = style.getJSONObject("sources")
            assertTrue("$satId must overlay transparent Google Arabic roads & labels", sources.has("google_labels_ar"))
            assertEquals(
                MapStyleEngine.GOOGLE_LABELS_OVERLAY_PRIMARY_TILE,
                sources.getJSONObject("google_labels_ar").getJSONArray("tiles").getString(0)
            )
            assertTrue("$satId must retain glyphs URL for desert landmarks", style.optString("glyphs").startsWith("https://"))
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

        // Verify exact theme-aware desert label colors & procedural bitmap icon keys
        val hijra = NamedPlace("هجرة الرمحية", "hijra", 25.0, 46.0, rank = 2)
        assertEquals("#C62828", hijra.colorHex)
        assertEquals("town_dot_red", hijra.iconBadgeKey)

        val reserve = NamedPlace("محمية الملك سلمان", "reserve", 28.0, 41.0, rank = 1)
        assertEquals("#2E7D32", reserve.colorHex)
        assertEquals("", reserve.iconBadgeKey)

        val majorJabal = NamedPlace("جبل طويق", "jabal", 25.0, 46.0, rank = 1)
        assertEquals("#3E2723", majorJabal.colorForTheme("desert_reserves", darkBase = false))
        assertEquals("#1B7A26", majorJabal.colorForTheme("topo_contour_3d", darkBase = false))
        assertEquals("peak_tri", majorJabal.iconBadgeKey)
        assertEquals("جبل طويق", majorJabal.displayName)

        assertEquals("#1A1A1A", NamedPlace("فيضة", "fayad", 25.0, 46.0).colorHex)
        assertEquals("#1A1A1A", NamedPlace("روضة", "rawda", 25.0, 46.0).colorHex)
        assertEquals("#1A1A1A", NamedPlace("وادي", "wadi", 25.0, 46.0).colorHex)
        assertEquals("#1A1A1A", NamedPlace("نفود", "nafud", 25.0, 46.0).colorHex)
        assertEquals("#1A1A1A", NamedPlace("طعس", "ta3s", 25.0, 46.0).colorHex)
        val well = NamedPlace("بئر هداج", "water", 25.0, 46.0)
        assertEquals("#1565C0", well.colorHex)
        assertEquals("well_drop_blue", well.iconBadgeKey)
        assertEquals("#1A1A1A", NamedPlace("سبخة", "sabkha", 25.0, 46.0).colorHex)
        assertEquals("sabkha", OsmNamesRepo.kindOf("سبخة مطي"))
    }

    @Test
    fun `5 deduplicated themes have exact palettes legacy migrations and guaranteed street and terrain tiles`() {
        assertEquals(5, MapStyleEngine.themes.size)
        assertEquals(
            listOf("desert_reserves", "topo_contour_3d", "rahal", "clear", "night"),
            MapStyleEngine.themes.map { it.id }
        )
        assertEquals(17, MapStyleEngine.builtinBaseMaps.size)
        assertEquals("openfreemap_vector", MapStyleEngine.builtinBaseMaps.first().id)
        assertFalse(MapStyleEngine.isRasterBakedTextStyle(com.example.sayarati.data.MapConfigState(baseId = "openfreemap_vector")))
        assertTrue(MapStyleEngine.isRasterBakedTextStyle(com.example.sayarati.data.MapConfigState(baseId = "google_hybrid")))
        assertTrue(MapStyleEngine.isRasterBakedTextStyle(com.example.sayarati.data.MapConfigState(baseId = "google_road")))

        // Legacy theme IDs normalize cleanly without breaking saved preferences
        for (oldDesert in listOf("sahara", "kashta", "desert", "sand", "bar")) {
            assertEquals("desert_reserves", MapStyleEngine.normalizeThemeId(oldDesert))
        }
        for (oldTopo in listOf("topo", "relief", "oasis")) {
            assertEquals("topo_contour_3d", MapStyleEngine.normalizeThemeId(oldTopo))
        }

        val desertReserves = MapStyleEngine.themes.first { it.id == "desert_reserves" }
        assertEquals("الصحراء والمحميات", desertReserves.name)
        assertEquals("#EFE8D8", desertReserves.p.land)
        assertFalse(desertReserves.relief)
        assertEquals("#1565C0", desertReserves.wadi)
        assertTrue(desertReserves.peaks)

        val topo3d = MapStyleEngine.themes.first { it.id == "topo_contour_3d" }
        assertEquals("التضاريس والكنتور 3D", topo3d.name)
        assertEquals("#EAE5DA", topo3d.p.land)
        assertTrue(topo3d.relief)
        assertEquals("#1E88E5", topo3d.wadi)
        assertTrue(topo3d.peaks)

        val rahal = MapStyleEngine.themes.first { it.id == "rahal" }
        assertEquals("رحال الذهبي", rahal.name)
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

        for (themeId in listOf("desert_reserves", "topo_contour_3d", "rahal")) {
            val styleStr = MapStyleEngine.buildThemeStyle(themeId, emptySet())
            assertFalse("$themeId must NEVER contain CARTO URLs", styleStr.contains("cartocdn", ignoreCase = true))
            val styleJson = JSONObject(styleStr)
            val sources = styleJson.getJSONObject("sources")
            assertTrue("$themeId must include guaranteed Google Arabic Streets", sources.has("google_road"))
            assertEquals(
                MapStyleEngine.GOOGLE_ROAD_PRIMARY_TILE,
                sources.getJSONObject("google_road").getJSONArray("tiles").getString(0)
            )
            when (themeId) {
                "desert_reserves" -> assertTrue("desert_reserves must include openmaptiles vector cartography", sources.has("openmaptiles"))
                "topo_contour_3d" -> {
                    assertTrue("topo_contour_3d must include AWS Terrarium DEM", sources.has("say-dem"))
                    assertTrue("topo_contour_3d must include OpenTopoMap contours", sources.has("say-opentopo-contours"))
                    assertTrue("topo_contour_3d must include openmaptiles vector cartography", sources.has("openmaptiles"))
                }
                "rahal" -> assertTrue("rahal must include Google Arabic Terrain blend", sources.has("google_terrain_ar"))
            }
            assertTrue("$themeId must retain glyphs for 13,000+ desert landmarks", styleJson.optString("glyphs").startsWith("https://"))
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
    fun `visibleBaseMaps hides locked MapTiler and Sentinel maps and migrates legacy CARTO IDs cleanly`() {
        Keys.set("maptiler", "")
        Keys.set("sentinel", "")
        val freeOnly = MapStyleEngine.visibleBaseMaps().map { it.id }
        assertTrue("Google Hybrid must be visible", "google_hybrid" in freeOnly)
        assertTrue("Google Road must be visible", "google_road" in freeOnly)
        assertTrue("Esri Clarity must be visible", "clarity" in freeOnly)
        assertTrue("OpenTopo must be visible", "opentopo" in freeOnly)
        assertTrue("Esri Streets must replace dead Carto Voyager", "esri_streets" in freeOnly)
        assertTrue("Night Streets must replace dead Carto Dark", "night_streets" in freeOnly)
        assertFalse("Dead carto_voyager must NOT appear", "carto_voyager" in freeOnly)
        assertFalse("Dead carto_dark must NOT appear", "carto_dark" in freeOnly)
        assertFalse("MapTiler must be hidden without key", "maptiler" in freeOnly)
        assertFalse("MapTiler Hybrid must be hidden without key", "hybrid" in freeOnly)
        assertFalse("Sentinel must be hidden without key", "sentinel" in freeOnly)

        // Legacy saved preferences migrate seamlessly
        assertEquals("esri_streets", MapStyleEngine.normalizeBaseId("carto_voyager"))
        assertEquals("night_streets", MapStyleEngine.normalizeBaseId("carto_dark"))

        // When user explicitly enters MapTiler key in developer settings, MapTiler maps appear
        Keys.set("maptiler", "sample_maptiler_key_999")
        val withMapTiler = MapStyleEngine.visibleBaseMaps().map { it.id }
        assertTrue("MapTiler should appear once key is configured", "maptiler" in withMapTiler)
        assertFalse("Sentinel must remain hidden without its key", "sentinel" in withMapTiler)
        Keys.set("maptiler", "")
    }

    @Test
    fun `ZERO cartocdn URLs exist in ANY theme or ANY base map across day and night modes`() {
        val allThemes = listOf("desert_reserves", "topo_contour_3d", "rahal", "clear", "night")
        for (themeId in allThemes) {
            for (nightDim in listOf(false, true)) {
                val styleStr = MapStyleEngine.buildThemeStyle(themeId, setOf("relief", "contours"), nightDim = nightDim)
                assertFalse(
                    "Theme $themeId (nightDim=$nightDim) must NEVER reference dead CARTO tiles",
                    styleStr.contains("cartocdn", ignoreCase = true) || styleStr.contains("carto.com", ignoreCase = true)
                )
                val style = JSONObject(styleStr)
                assertTrue("Theme $themeId must preserve glyphs URL", style.optString("glyphs").startsWith("https://"))
                val sources = style.getJSONObject("sources")
                if (themeId == "night" || nightDim) {
                    assertTrue("Dark theme $themeId must use Esri Dark Gray Base", sources.has("esri_dark_base"))
                    assertTrue("Dark theme $themeId must use Esri Dark Gray Reference", sources.has("esri_dark_ref"))
                    assertTrue("Dark theme $themeId must include Google Arabic road overlay", sources.has("google_labels_ar"))
                } else {
                    assertTrue("Day theme $themeId must include Google Arabic Streets", sources.has("google_road"))
                    assertEquals(
                        MapStyleEngine.GOOGLE_ROAD_PRIMARY_TILE,
                        sources.getJSONObject("google_road").getJSONArray("tiles").getString(0)
                    )
                    if (themeId == "rahal") {
                        assertTrue("Desert theme rahal must include Google Arabic Terrain", sources.has("google_terrain_ar"))
                    }
                }
            }
        }

        val allBaseIds = MapStyleEngine.builtinBaseMaps.map { it.id } + listOf("carto_voyager", "carto_dark")
        for (baseId in allBaseIds) {
            for (nightDim in listOf(false, true)) {
                val styleStr = MapStyleEngine.buildBaseStyle(baseId, labels = true, nightDim = nightDim)
                assertFalse(
                    "Base $baseId (nightDim=$nightDim) must NEVER reference dead CARTO tiles",
                    styleStr.contains("cartocdn", ignoreCase = true) || styleStr.contains("carto.com", ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun `google_road and legacy carto IDs resolve to keyless Google Arabic Esri Streets and Esri Dark Gray`() {
        MapStyleEngine.setGoogleRoadDirect(true)
        val directJson = JSONObject(MapStyleEngine.buildBaseStyle("google_road", labels = true, nightDim = false))
        assertEquals(
            MapStyleEngine.GOOGLE_ROAD_PRIMARY_TILE,
            directJson.getJSONObject("sources").getJSONObject("google_road").getJSONArray("tiles").getString(0)
        )

        // Secondary mode switches cleanly to keyless Esri World Street Map (never broken OpenFreeMap/CARTO)
        MapStyleEngine.setGoogleRoadDirect(false)
        val esriJson = JSONObject(MapStyleEngine.buildBaseStyle("google_road", labels = true, nightDim = false))
        assertEquals(
            MapStyleEngine.ESRI_STREET_TILE,
            esriJson.getJSONObject("sources").getJSONObject("esri_streets").getJSONArray("tiles").getString(0)
        )

        // Legacy carto_dark & night_streets use keyless Esri Dark Gray Base + Google Arabic road overlay
        val darkJson = JSONObject(MapStyleEngine.buildBaseStyle("carto_dark", labels = true, nightDim = false))
        assertEquals(
            MapStyleEngine.ESRI_DARK_BASE_TILE,
            darkJson.getJSONObject("sources").getJSONObject("esri_dark_base").getJSONArray("tiles").getString(0)
        )
        assertEquals(
            MapStyleEngine.GOOGLE_LABELS_OVERLAY_PRIMARY_TILE,
            darkJson.getJSONObject("sources").getJSONObject("google_labels_ar").getJSONArray("tiles").getString(0)
        )

        // Restore default direct tiles mode
        MapStyleEngine.setGoogleRoadDirect(true)
    }

    @Test
    fun `procedural CartographicBitmaps generate exact dimensions and non-empty transparent artwork`() {
        val hatch = com.example.sayarati.ui.map.CartographicBitmaps.createReserveHatchBitmap()
        assertEquals(32, hatch.width)
        assertEquals(32, hatch.height)

        val sand = com.example.sayarati.ui.map.CartographicBitmaps.createSandStippleBitmap()
        assertEquals(48, sand.width)
        assertEquals(48, sand.height)

        val peak = com.example.sayarati.ui.map.CartographicBitmaps.createPeakTriBitmap()
        assertEquals(18, peak.width)
        assertEquals(18, peak.height)

        val town = com.example.sayarati.ui.map.CartographicBitmaps.createTownDotRedBitmap()
        assertEquals(16, town.width)
        assertEquals(16, town.height)

        val well = com.example.sayarati.ui.map.CartographicBitmaps.createWellDropBlueBitmap()
        assertEquals(16, well.width)
        assertEquals(16, well.height)

        val all = com.example.sayarati.ui.map.CartographicBitmaps.allBitmaps()
        assertEquals(
            setOf("reserve_hatch", "sand_stipple", "peak_tri", "town_dot_red", "well_drop_blue"),
            all.keys
        )
    }

    @Test
    fun `desert_reserves style builds sand stipple royal reserves hatch dashed tracks and crisp city base`() {
        val styleStr = MapStyleEngine.buildThemeStyle("desert_reserves", emptySet(), nightDim = false)
        assertFalse(styleStr.contains("cartocdn", ignoreCase = true))
        val st = JSONObject(styleStr)
        val layers = st.getJSONArray("layers")
        val byId = (0 until layers.length()).associate { i ->
            val l = layers.getJSONObject(i)
            l.getString("id") to l
        }

        assertEquals("#EFE8D8", byId.getValue("background").getJSONObject("paint").getString("background-color"))
        assertTrue("City street base must exist", byId.containsKey("google_road"))

        // Sand dunes & Nafud
        val sandBase = byId.getValue("say-sand-base")
        assertEquals("landcover", sandBase.getString("source-layer"))
        assertEquals("#DFC186", sandBase.getJSONObject("paint").getString("fill-color"))
        val sandStipple = byId.getValue("say-sand-stipple")
        assertEquals("sand_stipple", sandStipple.getJSONObject("paint").getString("fill-pattern"))

        // Royal & Natural Reserves (hatch + 2.2px #2E7D32 border from zoom 6)
        val reservesHatch = byId.getValue("say-reserves-hatch")
        assertEquals("park", reservesHatch.getString("source-layer"))
        assertEquals("reserve_hatch", reservesHatch.getJSONObject("paint").getString("fill-pattern"))
        val reservesBorder = byId.getValue("say-reserves-border")
        assertEquals("#2E7D32", reservesBorder.getJSONObject("paint").getString("line-color"))
        assertEquals(2.2, reservesBorder.getJSONObject("paint").getDouble("line-width"), 0.01)
        assertEquals(6.0, reservesBorder.getDouble("minzoom"), 0.01)
        assertTrue(byId.containsKey("say-reserves-boundary-hatch"))
        assertTrue(byId.containsKey("say-reserves-boundary-border"))

        // Dashed desert dirt tracks from zoom 9.5
        val tracks = byId.getValue("say-desert-tracks")
        assertEquals("transportation", tracks.getString("source-layer"))
        assertEquals(9.5, tracks.getDouble("minzoom"), 0.01)
        assertEquals("#6B4F35", tracks.getJSONObject("paint").getString("line-color"))
        val dash = tracks.getJSONObject("paint").getJSONArray("line-dasharray")
        assertEquals(2.2, dash.getDouble(0), 0.01)
        assertEquals(1.8, dash.getDouble(1), 0.01)

        // Asphalt road hierarchy
        assertEquals("#E68A2E", byId.getValue("say-road-major").getJSONObject("paint").getString("line-color"))
        assertEquals("#9C6A32", byId.getValue("say-road-major-casing").getJSONObject("paint").getString("line-color"))
        assertEquals("#FFFFFF", byId.getValue("say-road-minor").getJSONObject("paint").getString("line-color"))
        assertEquals("#9C8462", byId.getValue("say-road-minor-casing").getJSONObject("paint").getString("line-color"))
    }

    @Test
    fun `topo_contour_3d style builds 3D hillshade and OpenTopo contours strictly below buildings roads and tracks`() {
        val styleStr = MapStyleEngine.buildThemeStyle("topo_contour_3d", setOf("relief", "contours"), nightDim = false)
        assertFalse(styleStr.contains("cartocdn", ignoreCase = true))
        val st = JSONObject(styleStr)
        val sources = st.getJSONObject("sources")

        val dem = sources.getJSONObject("say-dem")
        assertEquals("raster-dem", dem.getString("type"))
        assertEquals("terrarium", dem.getString("encoding"))
        assertTrue(dem.getJSONArray("tiles").getString(0).contains("elevation-tiles-prod/terrarium"))

        val contoursSrc = sources.getJSONObject("say-opentopo-contours")
        assertEquals("raster", contoursSrc.getString("type"))
        assertTrue(contoursSrc.getJSONArray("tiles").getString(0).contains("tile.opentopomap.org"))

        val layers = st.getJSONArray("layers")
        val idToIndex = mutableMapOf<String, Int>()
        val byId = mutableMapOf<String, JSONObject>()
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            val id = l.getString("id")
            idToIndex[id] = i
            byId[id] = l
        }

        assertEquals("#EAE5DA", byId.getValue("background").getJSONObject("paint").getString("background-color"))
        val hillshade = byId.getValue("say-hillshade")
        assertEquals(14.5, hillshade.getDouble("maxzoom"), 0.01)
        val hsPaint = hillshade.getJSONObject("paint")
        assertEquals(0.42, hsPaint.getDouble("hillshade-exaggeration"), 0.01)
        assertEquals("#7F7A6E", hsPaint.getString("hillshade-shadow-color"))
        assertEquals("#FFFFFF", hsPaint.getString("hillshade-highlight-color"))
        assertEquals("#8B8472", hsPaint.getString("hillshade-accent-color"))

        val contoursLayer = byId.getValue("say-opentopo-contours")
        assertEquals(-0.45, contoursLayer.getJSONObject("paint").getDouble("raster-saturation"), 0.01)

        // Vegetation, wadis, amber highways, and dashed mountain dirt tracks
        assertEquals("#58A85C", byId.getValue("say-topo-wood").getJSONObject("paint").getString("fill-color"))
        assertEquals("#9BD18B", byId.getValue("say-topo-grass").getJSONObject("paint").getString("fill-color"))
        assertEquals("#1E88E5", byId.getValue("say-topo-waterway").getJSONObject("paint").getString("line-color"))
        assertEquals("#F2A93B", byId.getValue("say-road-major").getJSONObject("paint").getString("line-color"))
        val tracks = byId.getValue("say-desert-tracks")
        assertEquals("#5C4A3A", tracks.getJSONObject("paint").getString("line-color"))
        assertEquals(9.5, tracks.getDouble("minzoom"), 0.01)

        // STRICT ordering invariant: hillshade & contours MUST be below buildings, wadis, tracks, and roads
        val hsIdx = idToIndex.getValue("say-hillshade")
        val ctIdx = idToIndex.getValue("say-opentopo-contours")
        assertTrue("Hillshade must be below buildings", hsIdx < idToIndex.getValue("say-topo-building"))
        assertTrue("Contours must be below buildings", ctIdx < idToIndex.getValue("say-topo-building"))
        assertTrue("Contours must be below waterways", ctIdx < idToIndex.getValue("say-topo-waterway"))
        assertTrue("Contours must be below desert tracks", ctIdx < idToIndex.getValue("say-desert-tracks"))
        assertTrue("Contours must be below major roads", ctIdx < idToIndex.getValue("say-road-major"))
    }

    @Test
    fun `core 6-icon rail detach persistence and secondary shortcuts catalog are intact`() {
        val defaultPhone = AppPrefs.defaultHudLayout(phone = true)
        assertFalse("Core rail starts unified by default", defaultPhone.coreRailDetached)
        assertTrue("Unified core_controls anchor exists", defaultPhone.widgets.containsKey("core_controls"))
        val expectedCoreKeys = listOf(
            "core_zoom_in",
            "core_zoom_out",
            "core_3d",
            "core_locate",
            "core_car",
            "core_hazard"
        )
        assertEquals(expectedCoreKeys, AppPrefs.coreDetachedKeys)
        for (key in expectedCoreKeys) {
            assertTrue("Default layout must include detached anchor '$key'", defaultPhone.widgets.containsKey(key))
        }

        // Toggle detach -> verify all 6 buttons seeded cleanly and persisted, then toggle back & reset
        AppPrefs.resetHudLayout(phone = true)
        val detachedNow = AppPrefs.toggleCoreRailDetached(phone = true)
        assertTrue(detachedNow)
        val detachedState = AppPrefs.hudLayoutFlow(phone = true).value
        assertTrue(detachedState.coreRailDetached)
        for (key in expectedCoreKeys) {
            assertNotNull("Detached state must seed anchor for $key", detachedState.widgets[key])
        }

        val mergedNow = AppPrefs.toggleCoreRailDetached(phone = true)
        assertFalse(mergedNow)
        assertFalse(AppPrefs.hudLayoutFlow(phone = true).value.coreRailDetached)

        // Reset restores unified mode even if previously detached
        AppPrefs.toggleCoreRailDetached(phone = true)
        AppPrefs.resetHudLayout(phone = true)
        assertFalse(AppPrefs.hudLayoutFlow(phone = true).value.coreRailDetached)

        // Secondary shortcuts requested beside the core rail must all exist in HudShortcutCatalog
        val catalogIds = com.example.sayarati.ui.components.HudShortcutCatalog.all.map { it.id }.toSet()
        for (requiredId in listOf("search", "layers", "desert_guide", "settings", "record_trail")) {
            assertTrue("HudShortcutCatalog missing required secondary shortcut '$requiredId'", requiredId in catalogIds)
        }
    }

    @Test
    fun `HudLayoutManager persists draggable coordinates snaps to edges toggles visibility and resets to defaults`() {
        com.example.sayarati.data.HudLayoutManager.init(context)
        com.example.sayarati.data.HudLayoutManager.resetToDefault(isPhone = true)

        // Magnetic edge snapping & safe-area clamping
        val (snappedLeftX, snappedTopY) = com.example.sayarati.data.HudLayoutManager.snapToEdge(0.02f, 0.05f)
        assertEquals(0.08f, snappedLeftX, 0.001f)
        assertEquals(0.145f, snappedTopY, 0.001f)

        val (snappedRightX, snappedBottomY) = com.example.sayarati.data.HudLayoutManager.snapToEdge(0.99f, 0.96f)
        assertEquals(0.92f, snappedRightX, 0.001f)
        assertEquals(0.78f, snappedBottomY, 0.001f)

        val (midX, midY) = com.example.sayarati.data.HudLayoutManager.snapToEdge(0.45f, 0.50f)
        assertEquals(0.45f, midX, 0.001f)
        assertEquals(0.50f, midY, 0.001f)

        // Persist move & visibility toggle across re-init
        com.example.sayarati.data.HudLayoutManager.moveButton(
            isPhone = true,
            id = com.example.sayarati.data.HudLayoutManager.BTN_SEARCH,
            normalizedX = 0.42f,
            normalizedY = 0.48f,
            snap = true
        )
        com.example.sayarati.data.HudLayoutManager.setVisible(
            isPhone = true,
            id = com.example.sayarati.data.HudLayoutManager.BTN_DASHCAM,
            visible = true
        )
        com.example.sayarati.data.HudLayoutManager.init(context)

        val restored = com.example.sayarati.data.HudLayoutManager.slotsFlow(isPhone = true).value
        val searchSlot = restored.first { it.id == com.example.sayarati.data.HudLayoutManager.BTN_SEARCH }
        assertEquals(0.42f, searchSlot.normalizedX, 0.001f)
        assertEquals(0.48f, searchSlot.normalizedY, 0.001f)
        assertTrue(restored.first { it.id == com.example.sayarati.data.HudLayoutManager.BTN_DASHCAM }.visible)

        // Reset restores defaults cleanly
        com.example.sayarati.data.HudLayoutManager.resetToDefault(isPhone = true)
        val afterReset = com.example.sayarati.data.HudLayoutManager.slotsFlow(isPhone = true).value
        assertFalse(afterReset.first { it.id == com.example.sayarati.data.HudLayoutManager.BTN_DASHCAM }.visible)
        assertEquals(0.92f, afterReset.first { it.id == com.example.sayarati.data.HudLayoutManager.BTN_SEARCH }.normalizedX, 0.001f)
    }

    @Test
    fun `MapStyleEngine tuneSymbol forces upright Arabic street labels with auto alignment and 320px spacing`() {
        val roadLayer = JSONObject().apply {
            put("id", "road_label_primary")
            put("type", "symbol")
            put("source-layer", "transportation_name")
        }
        val roadLayout = JSONObject().apply {
            put("text-field", "{name}")
        }
        MapStyleEngine.tuneSymbol(roadLayer, roadLayout, "road_label_primary")
        assertTrue(roadLayout.getBoolean("text-keep-upright"))
        assertEquals("auto", roadLayout.getString("text-rotation-alignment"))
        assertEquals("viewport", roadLayout.getString("text-pitch-alignment"))
        assertEquals(320, roadLayout.getInt("symbol-spacing"))
        assertEquals(0.0, roadLayout.getDouble("text-letter-spacing"), 0.001)

        val placeLayer = JSONObject().apply {
            put("id", "place_city")
            put("type", "symbol")
            put("source-layer", "place")
        }
        val placeLayout = JSONObject().apply {
            put("text-field", "{name}")
        }
        MapStyleEngine.tuneSymbol(placeLayer, placeLayout, "place_city")
        assertTrue(placeLayout.getBoolean("text-keep-upright"))
        assertEquals("viewport", placeLayout.getString("text-rotation-alignment"))
        assertEquals("viewport", placeLayout.getString("text-pitch-alignment"))
    }

    @Test
    fun `CarTrackingService accuracy gate enforces 35m with 15s bounded fallback and car freshness badge flags over 2min as stale`() {
        fun makeFix(lat: Double, lng: Double, acc: Float): android.location.Location =
            android.location.Location("gps").apply {
                latitude = lat
                longitude = lng
                accuracy = acc
            }

        assertTrue(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(24.7136, 46.6753, 8f)))
        assertTrue(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(24.7136, 46.6753, 35f)))
        assertFalse(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(24.7136, 46.6753, 36f)))
        assertFalse(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(24.7136, 46.6753, 80f), elapsedSinceLastGoodFixMs = 5_000L))
        // After 15 seconds without a <= 35m fix, bounded fallback up to 120m is accepted
        assertTrue(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(24.7136, 46.6753, 80f), elapsedSinceLastGoodFixMs = 15_000L))
        assertFalse(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(24.7136, 46.6753, 180f), elapsedSinceLastGoodFixMs = 15_000L))
        assertFalse(com.example.sayarati.service.CarTrackingService.isAcceptableCarFix(makeFix(0.0, 0.0, 5f)))

        val now = 1_750_000_000_000L
        assertEquals("الآن" to false, com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic(now - 5_000L, now))
        assertEquals("الآن" to false, com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic(now - 30_000L, now))
        assertEquals("منذ 1 د" to false, com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic(now - 90_000L, now))
        assertEquals("منذ 5 د" to true, com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic(now - 300_000L, now))
        assertEquals("منذ 1 س" to true, com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic(now - 3_700_000L, now))
        assertEquals("غير متزامن" to true, com.example.sayarati.ui.viewmodel.formatCarFreshnessArabic(0L, now))

        val metricSpec = com.example.sayarati.ui.components.computeScaleBarSpec(
            zoom = 15.0,
            latitude = 24.7136,
            densityPxPerDp = 2.75f,
            useMetric = true
        )
        assertTrue("Metric scale label should end with m or km", metricSpec.label.endsWith(" m") || metricSpec.label.endsWith(" km"))
        assertTrue("Scale width should stay inside compact bounds", metricSpec.widthDp in 44f..128f)

        val imperialSpec = com.example.sayarati.ui.components.computeScaleBarSpec(
            zoom = 12.0,
            latitude = 24.7136,
            densityPxPerDp = 2.75f,
            useMetric = false
        )
        assertTrue("Imperial scale label should end with ft or mi", imperialSpec.label.endsWith(" ft") || imperialSpec.label.endsWith(" mi"))
        assertTrue(imperialSpec.widthDp in 44f..128f)
    }
}




