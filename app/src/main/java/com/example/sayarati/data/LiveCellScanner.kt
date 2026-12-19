package com.example.sayarati.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.sayarati.model.Tower
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class LiveCellObservation(
    val mcc: Int,
    val mnc: Int,
    val lac: Int,
    val cid: Long,
    val radio: String, // NR, LTE, UMTS, GSM
    val dbm: Int,
    val level: Int,    // 0..4
    val registered: Boolean
)

data class LiveCellStatus(
    val active: Boolean = false,
    val operator: String = "",
    val net: Int = 0,
    val radio: String = "",
    val dbm: Int = -120,
    val level: Int = 0,
    val detectedCells: Int = 0,
    val resolvedTowers: Int = 0
) {
    val qualityArabic: String
        get() = when {
            level >= 4 || dbm >= -85 -> "ممتازة"
            level == 3 || dbm >= -98 -> "جيدة جداً"
            level == 2 || dbm >= -108 -> "متوسطة"
            else -> "ضعيفة"
        }

    val genDisplay: String
        get() = when (radio) {
            "NR" -> "5G"
            "LTE" -> "4G"
            "UMTS" -> "3G"
            "GSM" -> "2G"
            else -> radio
        }
}

/**
 * Real-time cellular modem scanner using Android TelephonyManager.getAllCellInfo()
 * (requires only ACCESS_FINE_LOCATION, already granted to Sayarati — no READ_PHONE_STATE).
 * Resolves live serving & neighboring cell IDs to exact tower GPS coordinates using
 * free, no-key public geolocation databases (BeaconDB + Mylnikov Open Cell API).
 */
object LiveCellScanner {
    private val _status = MutableStateFlow(LiveCellStatus())
    val status: StateFlow<LiveCellStatus> = _status.asStateFlow()

    private val resolvedCache = ConcurrentHashMap<String, Tower>()
    private val failedAttemptAt = ConcurrentHashMap<String, Long>()
    private const val FAIL_COOLDOWN_MS = 10L * 60L * 1000L

    private fun operatorName(mnc: Int): String = when (mnc) {
        1 -> "STC"
        3 -> "موبايلي"
        4 -> "زين"
        5 -> "فيرجن"
        6 -> "ليبارا"
        else -> "شبكة خلوية"
    }

    @SuppressLint("MissingPermission")
    fun readLiveCells(context: Context): List<LiveCellObservation> {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return emptyList()
        val rawCells: List<CellInfo> = runCatching { tm.allCellInfo ?: emptyList() }.getOrDefault(emptyList())
        val out = mutableListOf<LiveCellObservation>()

        for (ci in rawCells) {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ci is CellInfoNr -> {
                    val id = ci.cellIdentity as? CellIdentityNr ?: continue
                    val mcc = id.mccString?.toIntOrNull() ?: continue
                    val mnc = id.mncString?.toIntOrNull() ?: continue
                    val tac = id.tac.takeIf { it != CellInfo.UNAVAILABLE && it > 0 } ?: continue
                    val nci = id.nci.takeIf { it != CellInfo.UNAVAILABLE_LONG && it > 0L } ?: continue
                    val ss = ci.cellSignalStrength
                    out.add(LiveCellObservation(mcc, mnc, tac, nci, "NR", ss.dbm, ss.level, ci.isRegistered))
                }
                ci is CellInfoLte -> {
                    val id: CellIdentityLte = ci.cellIdentity
                    val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString?.toIntOrNull() else @Suppress("DEPRECATION") id.mcc
                    val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString?.toIntOrNull() else @Suppress("DEPRECATION") id.mnc
                    if (mcc == null || mnc == null || mcc <= 0 || mnc < 0) continue
                    val tac = id.tac.takeIf { it != CellInfo.UNAVAILABLE && it > 0 && it < 65536 } ?: continue
                    val cid = id.ci.takeIf { it != CellInfo.UNAVAILABLE && it > 0 }?.toLong() ?: continue
                    val ss = ci.cellSignalStrength
                    out.add(LiveCellObservation(mcc, mnc, tac, cid, "LTE", ss.dbm, ss.level, ci.isRegistered))
                }
                ci is CellInfoWcdma -> {
                    val id: CellIdentityWcdma = ci.cellIdentity
                    val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString?.toIntOrNull() else @Suppress("DEPRECATION") id.mcc
                    val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString?.toIntOrNull() else @Suppress("DEPRECATION") id.mnc
                    if (mcc == null || mnc == null || mcc <= 0 || mnc < 0) continue
                    val lac = id.lac.takeIf { it != CellInfo.UNAVAILABLE && it > 0 && it < 65536 } ?: continue
                    val cid = id.cid.takeIf { it != CellInfo.UNAVAILABLE && it > 0 }?.toLong() ?: continue
                    val ss = ci.cellSignalStrength
                    out.add(LiveCellObservation(mcc, mnc, lac, cid, "UMTS", ss.dbm, ss.level, ci.isRegistered))
                }
                ci is CellInfoGsm -> {
                    val id: CellIdentityGsm = ci.cellIdentity
                    val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mccString?.toIntOrNull() else @Suppress("DEPRECATION") id.mcc
                    val mnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) id.mncString?.toIntOrNull() else @Suppress("DEPRECATION") id.mnc
                    if (mcc == null || mnc == null || mcc <= 0 || mnc < 0) continue
                    val lac = id.lac.takeIf { it != CellInfo.UNAVAILABLE && it > 0 && it < 65536 } ?: continue
                    val cid = id.cid.takeIf { it != CellInfo.UNAVAILABLE && it > 0 }?.toLong() ?: continue
                    val ss = ci.cellSignalStrength
                    out.add(LiveCellObservation(mcc, mnc, lac, cid, "GSM", ss.dbm, ss.level, ci.isRegistered))
                }
            }
        }
        return out
    }

    /**
     * Scans live cellular radio towers and resolves their exact coordinates via BeaconDB + Mylnikov.
     * Updates [status] telemetry and returns all resolved [Tower] objects to merge into the map cache.
     */
    suspend fun scanAndResolve(context: Context): List<Tower> = withContext(Dispatchers.IO) {
        val cells = readLiveCells(context)
        if (cells.isEmpty()) return@withContext emptyList()

        val serving = cells.firstOrNull { it.registered } ?: cells.first()
        val resolved = mutableListOf<Tower>()
        val now = System.currentTimeMillis()

        for (cell in cells.take(6)) {
            val key = "${cell.mcc}-${cell.mnc}-${cell.lac}-${cell.cid}"
            resolvedCache[key]?.let {
                resolved.add(it)
                continue
            }
            val lastFail = failedAttemptAt[key] ?: 0L
            if (now - lastFail < FAIL_COOLDOWN_MS) continue

            val tower = resolveViaBeaconDb(cell) ?: resolveViaMylnikov(cell)
            if (tower != null) {
                resolvedCache[key] = tower
                resolved.add(tower)
            } else {
                failedAttemptAt[key] = now
            }
        }

        _status.value = LiveCellStatus(
            active = true,
            operator = operatorName(serving.mnc),
            net = serving.mnc,
            radio = serving.radio,
            dbm = serving.dbm,
            level = serving.level,
            detectedCells = cells.size,
            resolvedTowers = resolved.size
        )
        resolved
    }

    /** Free, no-key BeaconDB Geolocation API (modern successor to Mozilla Location Service) */
    private fun resolveViaBeaconDb(c: LiveCellObservation): Tower? {
        val radioType = when (c.radio) {
            "NR" -> "nr"
            "LTE" -> "lte"
            "UMTS" -> "wcdma"
            else -> "gsm"
        }
        return runCatching {
            val cellObj = JSONObject().apply {
                put("radioType", radioType)
                put("mobileCountryCode", c.mcc)
                put("mobileNetworkCode", c.mnc)
                put("locationAreaCode", c.lac)
                put("cellId", c.cid)
                if (c.dbm in -140..-30) put("signalStrength", c.dbm)
            }
            val payload = JSONObject().put("cellTowers", JSONArray().put(cellObj)).toString()
            val req = Request.Builder()
                .url("https://api.beacondb.net/v1/geolocate")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", HttpShared.USER_AGENT)
                .build()
            HttpShared.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val json = JSONObject(body)
                val loc = json.optJSONObject("location") ?: return@use null
                val lat = loc.optDouble("lat", Double.NaN)
                val lng = loc.optDouble("lng", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) return@use null
                val acc = json.optDouble("accuracy", 1000.0).toInt().coerceIn(100, 35_000)
                Tower(lat, lng, c.mnc, c.radio, acc, "BEACONDB")
            }
        }.getOrNull()
    }

    /** Free, no-key Alexander Mylnikov Open Cell Geo API (aggregates OpenCelliD + OpenBmap + MLS) */
    private fun resolveViaMylnikov(c: LiveCellObservation): Tower? {
        return runCatching {
            val url = "https://api.mylnikov.org/geolocation/cell?v=1.1&data=open" +
                "&mcc=${c.mcc}&mnc=${c.mnc}&lac=${c.lac}&cellid=${c.cid}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", HttpShared.USER_AGENT)
                .build()
            HttpShared.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val json = JSONObject(body)
                if (json.optInt("result", 0) != 200) return@use null
                val data = json.optJSONObject("data") ?: return@use null
                val lat = data.optDouble("lat", Double.NaN)
                val lng = data.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) return@use null
                val range = data.optDouble("range", 1000.0).toInt().coerceIn(100, 35_000)
                Tower(lat, lng, c.mnc, c.radio, range, "MYLNIKOV")
            }
        }.getOrNull()
    }
}
