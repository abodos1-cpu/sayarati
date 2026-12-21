package com.example.sayarati.data

import com.example.sayarati.model.Pt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object HttpShared {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    val jsonMedia = "application/json; charset=utf-8".toMediaType()
    const val USER_AGENT = "Sayarati/1.0 (Android)"
}

/**
 * REST client for Firebase Realtime Database (compatible with firebase-rules.json).
 * Enforces HTTPS + Firebase RTDB host allowlist and strict carId sanitization to prevent
 * untrusted QR pairing codes from redirecting telemetry or traversing paths.
 */
class CloudClient(private val db: String, private val carId: String) {
    private val safeBase: String? = validateFirebaseRtdbBase(db)
    private val safeCarId: String? = carId.trim().takeIf { SAFE_ID_REGEX.matches(it) }

    private fun url(path: String, query: String = ""): String? {
        val b = safeBase ?: return null
        val id = safeCarId ?: return null
        val cleanPath = path.trimStart('/')
        if (cleanPath.contains("..")) return null
        return "$b/cars/$id/$cleanPath.json$query"
    }

    suspend fun putLast(body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        val target = url("last") ?: return@withContext false
        runCatching {
            val req = Request.Builder()
                .url(target)
                .put(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    companion object {
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,64}$")

        fun validateFirebaseRtdbBase(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (!trimmed.startsWith("https://", ignoreCase = true)) return null
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
            val host = uri.host?.lowercase(java.util.Locale.US) ?: return null
            val allowed = host.endsWith(".firebaseio.com") || host.endsWith(".firebasedatabase.app")
            if (!allowed || uri.userInfo != null) return null
            return "https://$host"
        }
    }

    suspend fun patchTrail(pts: List<JSONObject>): Boolean = withContext(Dispatchers.IO) {
        if (pts.isEmpty()) return@withContext true
        val target = url("trail") ?: return@withContext false
        runCatching {
            val body = JSONObject()
            pts.forEach { p -> body.put(p.optLong("t").toString(), p) }
            val req = Request.Builder()
                .url(target)
                .patch(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun getMap(path: String): JSONObject? = withContext(Dispatchers.IO) {
        val target = url(path) ?: return@withContext null
        runCatching {
            val req = Request.Builder().url(target).get().build()
            HttpShared.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val txt = resp.body?.string()?.trim() ?: return@withContext null
                if (txt == "null" || txt.isEmpty()) JSONObject() else JSONObject(txt)
            }
        }.getOrNull()
    }

    suspend fun patchMap(path: String, body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        val target = url(path) ?: return@withContext false
        runCatching {
            val req = Request.Builder()
                .url(target)
                .patch(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun putMap(path: String, body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        val target = url(path) ?: return@withContext false
        runCatching {
            val req = Request.Builder()
                .url(target)
                .put(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun getLast(): JSONObject? = getMap("last")?.takeIf { it.has("lat") }

    suspend fun getTrail(sinceMs: Long): List<Pt> = withContext(Dispatchers.IO) {
        val from = (System.currentTimeMillis() - sinceMs).toString()
        val q = "?orderBy=${URLEncoder.encode("\"\$key\"", "UTF-8")}&startAt=${URLEncoder.encode("\"$from\"", "UTF-8")}"
        val target = url("trail", q) ?: return@withContext emptyList()
        runCatching {
            val req = Request.Builder().url(target).get().build()
            HttpShared.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val txt = resp.body?.string()?.trim() ?: return@withContext emptyList()
                if (txt == "null" || !txt.startsWith("{")) return@withContext emptyList()
                val obj = JSONObject(txt)
                val keys = obj.keys().asSequence().toList().sorted()
                keys.mapNotNull { k -> obj.optJSONObject(k)?.let { Pt.fromJson(it) } }
            }
        }.getOrDefault(emptyList())
    }
}
