package com.example.sayarati.data

import com.example.sayarati.model.Tower
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/**
 * Pure-Kotlin PMTiles v3 HTTP Range Reader + Mapbox Vector Tile (MVT) Decoder.
 * Streams real global OpenCelliD cell towers (STC, Mobily, Zain, Virgin, Lebara — 5G/4G/3G/2G)
 * on-demand in tiny ~10-35 KB HTTP Range chunks from the public UN Smart Maps / FOIL4G archive
 * with ZERO API keys required, then caches decoded Saudi towers locally for offline desert use.
 */
object PmTilesCellReader {
    private val ARCHIVE_URLS = listOf(
        "https://data.source.coop/smartmaps/opencellid/cellid.pmtiles",
        "https://us-west-2.opendata.source.coop/smartmaps/opencellid/cellid.pmtiles"
    )

    private data class PmHeader(
        val url: String,
        val rootDirOffset: Long,
        val rootDirLength: Long,
        val leafDirsOffset: Long,
        val tileDataOffset: Long,
        val internalCompression: Int,
        val tileCompression: Int,
        val tileType: Int,
        val minZoom: Int,
        val maxZoom: Int,
        val rootEntries: List<DirEntry>
    )

    private data class DirEntry(
        val tileId: Long,
        val offset: Long,
        val length: Int,
        val runLength: Int
    )

    private val lock = Any()
    @Volatile private var cachedHeader: PmHeader? = null
    @Volatile private var lastHeaderAttemptMs: Long = 0L
    private val leafCache = LinkedHashMap<Long, List<DirEntry>>(32, 0.75f, true)

    fun latLngToTile(lat: Double, lng: Double, z: Int): Pair<Int, Int> {
        val n = (1 shl z).toDouble()
        val x = floor((lng + 180.0) / 360.0 * n).toInt().coerceIn(0, (1 shl z) - 1)
        val latRad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n)
            .toInt()
            .coerceIn(0, (1 shl z) - 1)
        return x to y
    }

    /** Chooses optimal PMTiles zoom level for querying cell towers cleanly */
    fun preferredZoom(): Int {
        val h = ensureHeader() ?: return 10
        return 11.coerceIn(h.minZoom, h.maxZoom)
    }

    /** Fetches and decodes all cell towers inside tile (z, x, y) from the remote PMTiles v3 archive */
    fun fetchTile(z: Int, x: Int, y: Int): List<Tower>? {
        val header = ensureHeader() ?: return null
        val clampedZ = z.coerceIn(header.minZoom, header.maxZoom)
        val (tx, ty) = if (clampedZ == z) {
            x to y
        } else {
            val shift = z - clampedZ
            if (shift > 0) (x shr shift) to (y shr shift) else (x shl -shift) to (y shl -shift)
        }
        val tileId = zxyToTileId(clampedZ, tx, ty)
        val entry = lookupTile(header, tileId) ?: return emptyList()
        val rawBytes = fetchRange(
            header.url,
            header.tileDataOffset + entry.offset,
            entry.length.toLong()
        ) ?: return null
        val mvtBytes = maybeDecompress(rawBytes, header.tileCompression) ?: return null
        return decodeMvtTowers(mvtBytes, clampedZ, tx, ty)
    }

    private fun ensureHeader(): PmHeader? {
        cachedHeader?.let { return it }
        synchronized(lock) {
            cachedHeader?.let { return it }
            val now = System.currentTimeMillis()
            if (now - lastHeaderAttemptMs < 30_000L) return null
            lastHeaderAttemptMs = now
            for (url in ARCHIVE_URLS) {
                val headBytes = fetchRange(url, 0L, 16384L) ?: continue
                val parsed = parseHeaderAndRoot(url, headBytes)
                if (parsed != null) {
                    cachedHeader = parsed
                    return parsed
                }
            }
            return null
        }
    }

    private fun parseHeaderAndRoot(url: String, bytes: ByteArray): PmHeader? {
        if (bytes.size < 127) return null
        val magic = String(bytes, 0, 7, Charsets.US_ASCII)
        if (magic != "PMTiles" || bytes[7].toInt() != 3) return null
        val bb = ByteBuffer.wrap(bytes, 0, 127).order(ByteOrder.LITTLE_ENDIAN)
        val rootDirOffset = bb.getLong(8)
        val rootDirLength = bb.getLong(16)
        val leafDirsOffset = bb.getLong(40)
        val tileDataOffset = bb.getLong(56)
        val internalCompression = bytes[97].toInt() and 0xFF
        val tileCompression = bytes[98].toInt() and 0xFF
        val tileType = bytes[99].toInt() and 0xFF
        val minZoom = bytes[100].toInt() and 0xFF
        val maxZoom = bytes[101].toInt() and 0xFF
        if (rootDirLength <= 0L || rootDirLength > 2_000_000L) return null

        val rootRaw = if (rootDirOffset + rootDirLength <= bytes.size.toLong()) {
            bytes.copyOfRange(rootDirOffset.toInt(), (rootDirOffset + rootDirLength).toInt())
        } else {
            fetchRange(url, rootDirOffset, rootDirLength) ?: return null
        }
        val rootUnpacked = maybeDecompress(rootRaw, internalCompression) ?: return null
        val rootEntries = decodeDirectory(rootUnpacked)
        if (rootEntries.isEmpty()) return null

        return PmHeader(
            url = url,
            rootDirOffset = rootDirOffset,
            rootDirLength = rootDirLength,
            leafDirsOffset = leafDirsOffset,
            tileDataOffset = tileDataOffset,
            internalCompression = internalCompression,
            tileCompression = tileCompression,
            tileType = tileType,
            minZoom = minZoom,
            maxZoom = maxZoom,
            rootEntries = rootEntries
        )
    }

    private fun lookupTile(header: PmHeader, tileId: Long): DirEntry? {
        var entries = header.rootEntries
        repeat(4) {
            val found = findEntry(entries, tileId) ?: return null
            if (found.runLength > 0) {
                return if (tileId < found.tileId + found.runLength) found else null
            }
            // Leaf directory pointer
            val leafOff = header.leafDirsOffset + found.offset
            val cached = synchronized(lock) { leafCache[leafOff] }
            entries = if (cached != null) {
                cached
            } else {
                val leafRaw = fetchRange(header.url, leafOff, found.length.toLong()) ?: return null
                val leafUnpacked = maybeDecompress(leafRaw, header.internalCompression) ?: return null
                val decoded = decodeDirectory(leafUnpacked)
                synchronized(lock) {
                    if (leafCache.size >= 40) {
                        val oldest = leafCache.keys.firstOrNull()
                        if (oldest != null) leafCache.remove(oldest)
                    }
                    leafCache[leafOff] = decoded
                }
                decoded
            }
        }
        return null
    }

    private fun findEntry(entries: List<DirEntry>, tileId: Long): DirEntry? {
        var lo = 0
        var hi = entries.size - 1
        var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val midId = entries[mid].tileId
            if (midId <= tileId) {
                best = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return if (best >= 0) entries[best] else null
    }

    private fun decodeDirectory(buf: ByteArray): List<DirEntry> {
        val r = ByteReader(buf)
        val numEntries = r.readVarint().toInt()
        if (numEntries <= 0 || numEntries > 200_000) return emptyList()
        val tileIds = LongArray(numEntries)
        var lastId = 0L
        for (i in 0 until numEntries) {
            lastId += r.readVarint()
            tileIds[i] = lastId
        }
        val runLengths = IntArray(numEntries) { r.readVarint().toInt() }
        val lengths = IntArray(numEntries) { r.readVarint().toInt() }
        val offsets = LongArray(numEntries)
        for (i in 0 until numEntries) {
            val tmp = r.readVarint()
            offsets[i] = if (i > 0 && tmp == 0L) {
                offsets[i - 1] + lengths[i - 1].toLong()
            } else {
                tmp - 1L
            }
        }
        return List(numEntries) { i ->
            DirEntry(tileIds[i], offsets[i], lengths[i], runLengths[i])
        }
    }

    private fun zxyToTileId(z: Int, x: Int, y: Int): Long {
        if (z == 0) return 0L
        var acc = 0L
        for (k in 0 until z) {
            val side = 1L shl k
            acc += side * side
        }
        val n = 1L shl z
        var tx = x.toLong()
        var ty = y.toLong()
        var d = 0L
        var s = n shr 1
        while (s > 0L) {
            val rx = if ((tx and s) > 0L) 1L else 0L
            val ry = if ((ty and s) > 0L) 1L else 0L
            d += s * s * ((3L * rx) xor ry)
            if (ry == 0L) {
                if (rx == 1L) {
                    tx = n - 1L - tx
                    ty = n - 1L - ty
                }
                val tmp = tx
                tx = ty
                ty = tmp
            }
            s = s shr 1
        }
        return acc + d
    }

    private fun fetchRange(url: String, offset: Long, length: Long): ByteArray? {
        if (offset < 0L || length <= 0L) return null
        val end = offset + length - 1L
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=$offset-$end")
                .header("User-Agent", HttpShared.USER_AGENT)
                .build()
            HttpShared.client.newCall(req).execute().use { resp ->
                if (resp.code == 206 || resp.code == 200) resp.body?.bytes() else null
            }
        }.getOrNull()
    }

    private fun maybeDecompress(bytes: ByteArray, compression: Int): ByteArray? {
        if (compression == 1) return bytes
        if (compression == 2 || (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte())) {
            return runCatching {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
            }.getOrNull()
        }
        return bytes
    }

    // ---- Mapbox Vector Tile (MVT v2) Protobuf Decoder ----

    private fun decodeMvtTowers(mvt: ByteArray, z: Int, tileX: Int, tileY: Int): List<Tower> {
        val out = mutableListOf<Tower>()
        val r = ByteReader(mvt)
        while (!r.eof()) {
            val tag = r.readVarint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            if (field == 3 && wire == 2) {
                val layerBytes = r.readBytes()
                decodeMvtLayer(layerBytes, z, tileX, tileY, out)
            } else {
                r.skip(wire)
            }
        }
        return out
    }

    private class RawMvtFeature(
        var type: Int = 0,
        var tags: IntArray = IntArray(0),
        var geom: IntArray = IntArray(0)
    )

    private fun decodeMvtLayer(
        buf: ByteArray,
        z: Int,
        tileX: Int,
        tileY: Int,
        out: MutableList<Tower>
    ) {
        val keys = mutableListOf<String>()
        val values = mutableListOf<String>()
        val features = mutableListOf<RawMvtFeature>()
        var extent = 4096

        val r = ByteReader(buf)
        while (!r.eof()) {
            val tag = r.readVarint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 2 && wire == 2 -> features.add(decodeFeature(r.readBytes()))
                field == 3 && wire == 2 -> keys.add(String(r.readBytes(), Charsets.UTF_8).lowercase(Locale.US))
                field == 4 && wire == 2 -> values.add(decodeMvtValue(r.readBytes()))
                field == 5 && wire == 0 -> extent = r.readVarint().toInt().coerceAtLeast(256)
                else -> r.skip(wire)
            }
        }

        val n = 2.0.pow(z)
        for (f in features) {
            if (f.type != 1 || f.geom.isEmpty()) continue // Only POINT features
            var net = 0
            var radio = "LTE"
            var range = 1000
            var opHint = ""
            var i = 0
            while (i + 1 < f.tags.size) {
                val ki = f.tags[i]
                val vi = f.tags[i + 1]
                if (ki in keys.indices && vi in values.indices) {
                    val k = keys[ki]
                    val v = values[vi]
                    when (k) {
                        "net", "mnc" -> v.toDoubleOrNull()?.toInt()?.let { net = it }
                        "radio", "rat", "tech", "technology", "type" -> if (v.isNotBlank()) radio = v.uppercase(Locale.US)
                        "range", "radius", "accuracy" -> v.toDoubleOrNull()?.toInt()?.let { range = it }
                        "operator", "brand", "carrier", "network", "name" -> opHint += " $v"
                    }
                }
                i += 2
            }
            if (net == 0 && opHint.isNotBlank()) {
                val l = opHint.lowercase(Locale.US)
                net = when {
                    "stc" in l || "saudi telecom" in l || "الاتصالات" in l -> 1
                    "mobily" in l || "موبايلي" in l -> 3
                    "zain" in l || "زين" in l -> 4
                    "virgin" in l || "فيرجن" in l -> 5
                    "lebara" in l || "ليبارا" in l -> 6
                    else -> 0
                }
            }

            // Parse MVT Point geometry
            var cx = 0
            var cy = 0
            var gi = 0
            while (gi < f.geom.size) {
                val cmdInt = f.geom[gi++]
                val cmdId = cmdInt and 0x7
                val count = cmdInt ushr 3
                if (cmdId == 1) { // MoveTo
                    for (p in 0 until count) {
                        if (gi + 1 >= f.geom.size) break
                        cx += zigzagDecode(f.geom[gi++])
                        cy += zigzagDecode(f.geom[gi++])
                        val lng = ((tileX + cx.toDouble() / extent) / n) * 360.0 - 180.0
                        val latRad = atan(sinh(PI * (1.0 - 2.0 * (tileY + cy.toDouble() / extent) / n)))
                        val lat = Math.toDegrees(latRad)
                        if (lat in -85.0..85.0 && lng in -180.0..180.0) {
                            out.add(Tower(lat, lng, net, radio, range, "PM_OCID"))
                        }
                    }
                } else {
                    gi += count * 2
                }
            }
        }
    }

    private fun decodeFeature(buf: ByteArray): RawMvtFeature {
        val f = RawMvtFeature()
        val r = ByteReader(buf)
        while (!r.eof()) {
            val tag = r.readVarint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 2 && wire == 2 -> f.tags = readPackedUInt32(r.readBytes())
                field == 3 && wire == 0 -> f.type = r.readVarint().toInt()
                field == 4 && wire == 2 -> f.geom = readPackedUInt32(r.readBytes())
                else -> r.skip(wire)
            }
        }
        return f
    }

    private fun decodeMvtValue(buf: ByteArray): String {
        val r = ByteReader(buf)
        while (!r.eof()) {
            val tag = r.readVarint()
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                field == 1 && wire == 2 -> return String(r.readBytes(), Charsets.UTF_8)
                field == 2 && wire == 5 -> return java.lang.Float.intBitsToFloat(r.readFixed32()).toString()
                field == 3 && wire == 1 -> return java.lang.Double.longBitsToDouble(r.readFixed64()).toString()
                field == 4 && wire == 0 -> return r.readVarint().toString()
                field == 5 && wire == 0 -> return r.readVarint().toString()
                field == 6 && wire == 0 -> return zigzagDecodeLong(r.readVarint()).toString()
                field == 7 && wire == 0 -> return (r.readVarint() != 0L).toString()
                else -> r.skip(wire)
            }
        }
        return ""
    }

    private fun readPackedUInt32(buf: ByteArray): IntArray {
        val r = ByteReader(buf)
        val tmp = ArrayList<Int>(16)
        while (!r.eof()) tmp.add(r.readVarint().toInt())
        return tmp.toIntArray()
    }

    private fun zigzagDecode(v: Int): Int = (v ushr 1) xor -(v and 1)

    private fun zigzagDecodeLong(v: Long): Long = (v ushr 1) xor -(v and 1L)

    private class ByteReader(private val buf: ByteArray) {
        var pos = 0

        fun eof(): Boolean = pos >= buf.size

        fun readVarint(): Long {
            var res = 0L
            var shift = 0
            while (pos < buf.size && shift < 64) {
                val b = buf[pos++].toInt() and 0xFF
                res = res or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) break
                shift += 7
            }
            return res
        }

        fun readFixed32(): Int {
            if (pos + 4 > buf.size) { pos = buf.size; return 0 }
            val v = (buf[pos].toInt() and 0xFF) or
                ((buf[pos + 1].toInt() and 0xFF) shl 8) or
                ((buf[pos + 2].toInt() and 0xFF) shl 16) or
                ((buf[pos + 3].toInt() and 0xFF) shl 24)
            pos += 4
            return v
        }

        fun readFixed64(): Long {
            val lo = readFixed32().toLong() and 0xFFFFFFFFL
            val hi = readFixed32().toLong() and 0xFFFFFFFFL
            return lo or (hi shl 32)
        }

        fun readBytes(): ByteArray {
            val len = readVarint().toInt().coerceAtLeast(0)
            val end = (pos + len).coerceAtMost(buf.size)
            val slice = buf.copyOfRange(pos, end)
            pos = end
            return slice
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> readVarint()
                1 -> pos = (pos + 8).coerceAtMost(buf.size)
                2 -> {
                    val len = readVarint().toInt().coerceAtLeast(0)
                    pos = (pos + len).coerceAtMost(buf.size)
                }
                5 -> pos = (pos + 4).coerceAtMost(buf.size)
                else -> pos = buf.size
            }
        }
    }
}
