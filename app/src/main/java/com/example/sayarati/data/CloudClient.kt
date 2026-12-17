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
 */
class CloudClient(private val db: String, private val carId: String) {
    private val base = db.trimEnd('/')

    private fun url(path: String, query: String = ""): String =
        "$base/cars/$carId/$path.json$query"

    suspend fun putLast(body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url("last"))
                .put(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun patchTrail(pts: List<JSONObject>): Boolean = withContext(Dispatchers.IO) {
        if (pts.isEmpty()) return@withContext true
        runCatching {
            val body = JSONObject()
            pts.forEach { p -> body.put(p.optLong("t").toString(), p) }
            val req = Request.Builder()
                .url(url("trail"))
                .patch(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun getMap(path: String): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url(path)).get().build()
            HttpShared.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val txt = resp.body?.string()?.trim() ?: return@withContext null
                if (txt == "null" || txt.isEmpty()) JSONObject() else JSONObject(txt)
            }
        }.getOrNull()
    }

    suspend fun patchMap(path: String, body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url(path))
                .patch(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun putMap(path: String, body: JSONObject): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url(path))
                .put(body.toString().toRequestBody(HttpShared.jsonMedia))
                .build()
            HttpShared.client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun getLast(): JSONObject? = getMap("last")?.takeIf { it.has("lat") }

    suspend fun getTrail(sinceMs: Long): List<Pt> = withContext(Dispatchers.IO) {
        runCatching {
            val from = (System.currentTimeMillis() - sinceMs).toString()
            val q = "?orderBy=${URLEncoder.encode("\"\$key\"", "UTF-8")}&startAt=${URLEncoder.encode("\"$from\"", "UTF-8")}"
            val req = Request.Builder().url(url("trail", q)).get().build()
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
