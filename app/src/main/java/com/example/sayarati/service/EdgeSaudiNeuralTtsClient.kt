package com.example.sayarati.service

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val EDGE_TTS_TAG = "EdgeSaudiNeuralTts"

/**
 * Free, zero-API-key, studio-quality Microsoft Neural Saudi Arabic (`ar-SA-HamedNeural`)
 * voice synthesizer over OkHttp WebSocket.
 *
 * Produces crystal-clear 24kHz MP3 human Saudi Arabic audio in ~350ms on any Android phone
 * or car head unit with internet, requiring no API keys and no Firebase App Check.
 */
object EdgeSaudiNeuralTtsClient {
    const val SAUDI_MALE_VOICE = "ar-SA-HamedNeural"
    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val CHROMIUM_MAJOR = "143"
    private const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
    private const val SEC_MS_GEC_VERSION = "1-$CHROMIUM_FULL_VERSION"
    private const val WIN_EPOCH_SEC = 11_644_473_600L
    private const val WSS_BASE =
        "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"

    @Volatile
    private var clockSkewSec: Long = 0L

    @Volatile
    var lastError: String? = null
        private set

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Generates Microsoft's `Sec-MS-GEC` SHA-256 token using 5-minute rounded Windows FileTime ticks.
     */
    internal fun generateSecMsGec(unixSeconds: Long = (System.currentTimeMillis() / 1000L) + clockSkewSec): String {
        val winSec = unixSeconds + WIN_EPOCH_SEC
        val roundedSec = winSec - (winSec % 300L)
        val ticks100ns = roundedSec * 10_000_000L
        val payload = "${ticks100ns}$TRUSTED_CLIENT_TOKEN"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(it) }
    }

    internal fun buildSsml(text: String, voice: String = SAUDI_MALE_VOICE): String {
        val escaped = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='ar-SA'>" +
            "<voice name='$voice'><prosody pitch='+0Hz' rate='+0%' volume='+0%'>$escaped</prosody></voice>" +
            "</speak>"
    }

    /**
     * Extracts raw MP3 payload bytes from a Microsoft Edge TTS binary WebSocket frame.
     * Frame layout: 2-byte big-endian unsigned headerLength + UTF-8 headers (`Path:audio...`) + MP3 bytes.
     */
    internal fun extractAudioFromBinaryFrame(frame: ByteArray): ByteArray? {
        if (frame.size <= 2) return null
        val headerLen = ((frame[0].toInt() and 0xFF) shl 8) or (frame[1].toInt() and 0xFF)
        val payloadStart = 2 + headerLen
        if (headerLen <= 0 || payloadStart >= frame.size) return null
        val header = String(frame, 2, headerLen, Charsets.UTF_8)
        if (!header.contains("Path:audio", ignoreCase = true)) return null
        return frame.copyOfRange(payloadStart, frame.size)
    }

    suspend fun synthesizeToFile(
        saudiText: String,
        targetFile: File,
        voice: String = SAUDI_MALE_VOICE,
        timeoutMs: Long = 12_000L
    ): File? = withContext(Dispatchers.IO) {
        val clean = saudiText.trim()
        if (clean.isEmpty()) return@withContext null

        for (attempt in 0..1) {
            try {
                val mp3Bytes = synthesizeOnce(clean, voice, timeoutMs)
                if (mp3Bytes != null && mp3Bytes.size > 512) {
                    targetFile.parentFile?.mkdirs()
                    val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                    FileOutputStream(tmp).use { it.write(mp3Bytes) }
                    if (targetFile.exists()) targetFile.delete()
                    tmp.renameTo(targetFile)
                    lastError = null
                    return@withContext targetFile
                }
            } catch (e: ClockSkewRetryException) {
                Log.w(EDGE_TTS_TAG, "Adjusted Edge TTS clock skew by ${e.skewSec}s; retrying")
                clockSkewSec = e.skewSec
                if (attempt == 1) {
                    lastError = "Edge 403"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
                Log.w(EDGE_TTS_TAG, "Edge Saudi Neural TTS failed (attempt $attempt): ${e.message}")
                break
            }
        }
        null
    }

    private class ClockSkewRetryException(val skewSec: Long) : Exception("Clock skew adjusted")

    private suspend fun synthesizeOnce(
        text: String,
        voice: String,
        timeoutMs: Long
    ): ByteArray? = withTimeout(timeoutMs) {
        val connId = UUID.randomUUID().toString().replace("-", "").lowercase(Locale.US)
        val reqId = UUID.randomUUID().toString().replace("-", "").lowercase(Locale.US)
        val muid = UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)
        val secMsGec = generateSecMsGec()

        val wsUrl = "$WSS_BASE?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION" +
            "&ConnectionId=$connId"

        val request = Request.Builder()
            .url(wsUrl)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaikepbakjogajmcjcnopj")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/$CHROMIUM_MAJOR.0.0.0 Safari/537.36 Edg/$CHROMIUM_MAJOR.0.0.0"
            )
            .header("Accept-Encoding", "gzip, deflate, br")
            .header("Accept-Language", "ar-SA,ar;q=0.9,en;q=0.8")
            .header("Cookie", "muid=$muid;")
            .build()

        val audioOut = ByteArrayOutputStream(24 * 1024)
        val result = CompletableDeferred<ByteArray?>()
        var socketRef: WebSocket? = null

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val ts = jsUtcTimestamp()
                val configMsg = "X-Timestamp:$ts\r\n" +
                    "Content-Type:application/json; charset=utf-8\r\n" +
                    "Path:speech.config\r\n\r\n" +
                    """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}""" +
                    "\r\n"
                webSocket.send(configMsg)

                val ssml = buildSsml(text, voice)
                val ssmlMsg = "X-RequestId:$reqId\r\n" +
                    "Content-Type:application/ssml+xml\r\n" +
                    "X-Timestamp:${ts}Z\r\n" +
                    "Path:ssml\r\n\r\n" +
                    ssml
                webSocket.send(ssmlMsg)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end", ignoreCase = true)) {
                    val bytes = synchronized(audioOut) { audioOut.toByteArray() }
                    result.complete(bytes)
                    runCatching { webSocket.close(1000, "done") }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val chunk = extractAudioFromBinaryFrame(bytes.toByteArray()) ?: return
                synchronized(audioOut) {
                    audioOut.write(chunk)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (response?.code == 403) {
                    val serverDate = response.header("Date")
                    val serverEpoch = parseHttpDateToEpochSec(serverDate)
                    if (serverEpoch != null) {
                        val localEpoch = System.currentTimeMillis() / 1000L
                        val skew = serverEpoch - localEpoch
                        if (kotlin.math.abs(skew - clockSkewSec) >= 30L) {
                            result.completeExceptionally(ClockSkewRetryException(skew))
                            return
                        }
                    }
                    lastError = "Edge HTTP 403"
                } else {
                    lastError = response?.code?.let { "Edge HTTP $it" } ?: (t.message ?: "Edge WS error")
                }
                if (!result.isCompleted) {
                    result.complete(null)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!result.isCompleted) {
                    val bytes = synchronized(audioOut) { audioOut.toByteArray() }
                    result.complete(bytes.takeIf { it.size > 512 })
                }
            }
        }

        try {
            socketRef = client.newWebSocket(request, listener)
            result.await()
        } finally {
            runCatching { socketRef?.cancel() }
        }
    }

    private fun jsUtcTimestamp(): String {
        val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(System.currentTimeMillis() + clockSkewSec * 1000L))
    }

    private fun parseHttpDateToEpochSec(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        return runCatching {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("GMT")
            fmt.parse(header)?.time?.div(1000L)
        }.getOrNull()
    }
}
