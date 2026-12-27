package com.example.sayarati.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Locale
import javax.net.SocketFactory
import kotlin.coroutines.resume

enum class DashcamMediaKind(val id: String, val labelAr: String) {
    VIDEO("video", "فيديو"),
    EVENT("event", "طوارئ"),
    PHOTO("photo", "صور")
}

data class DashcamMediaItem(
    val id: String,
    val name: String,
    val url: String,
    val kind: DashcamMediaKind,
    val sizeText: String = "",
    val timeText: String = ""
)

data class DashcamSessionState(
    val wifiBound: Boolean = false,
    val connectedSsid: String = "",
    val detectedGateway: String = "",
    val handshakeOk: Boolean = false,
    val activeStreamUrl: String = "",
    val statusMessage: String = "جاهز للربط بالداش كام",
    val connecting: Boolean = false,
    val mediaLoading: Boolean = false,
    val mediaItems: List<DashcamMediaItem> = emptyList(),
    val diagnosticLog: List<String> = emptyList()
)

/**
 * Built-in Dashcam Companion Engine ("تطبيق الداش كام المدمج داخل سيارتي"):
 * - Connects directly to the dashcam's local Wi-Fi hotspot on Android 10+ via WifiNetworkSpecifier
 *   WITHOUT dropping 4G/5G cellular internet for maps & voice advisor!
 * - Auto-discovers the dashcam gateway IP from Android LinkProperties (192.168.0.1 / 192.168.1.254 /
 *   192.168.169.1 / 192.168.8.1 / 192.168.42.1).
 * - Sends manufacturer CGI wake-up & live-stream handshakes (70mai / Hisilicon / Novatek / Viofo /
 *   DDPAI / AZDOME / BlackVue) over the bound Wi-Fi Network.
 * - Fetches the camera's real Photos, Normal Videos, and Emergency Event recordings directly into
 *   Sayarati's built-in Gallery!
 */
object DashcamHubClient {
    private val _session = MutableStateFlow(DashcamSessionState())
    val session: StateFlow<DashcamSessionState> = _session.asStateFlow()

    @Volatile
    private var boundNetwork: Network? = null
    @Volatile
    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    fun activeWifiNetwork(context: Context): Network? {
        return boundNetwork ?: DashcamNetworkBinder.findWifiNetwork(context)
    }

    fun activeSocketFactory(context: Context): SocketFactory {
        val net = activeWifiNetwork(context)
        return runCatching { net?.socketFactory }.getOrNull() ?: SocketFactory.getDefault()
    }

    fun disconnectBoundWifi(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        activeCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        activeCallback = null
        boundNetwork = null
        _session.value = _session.value.copy(
            wifiBound = false,
            connecting = false,
            statusMessage = "تم فصل ربط واي فاي الداش كام"
        )
    }

    /**
     * Connects directly to the dashcam's Wi-Fi hotspot inside the app (Android 10+ WifiNetworkSpecifier).
     * Keeps the bound [Network] open so ExoPlayer RTSP and HTTP Gallery talk directly to the camera!
     */
    suspend fun connectToDashcamWifi(
        context: Context,
        ssid: String,
        password: String,
        config: DashcamConfig
    ): DashcamSessionState {
        val cleanSsid = ssid.trim()
        if (cleanSsid.isBlank()) {
            val st = _session.value.copy(
                connecting = false,
                statusMessage = "اكتب اسم شبكة الواي فاي للداش كام (مثل 70mai_A810_B5AB)"
            )
            _session.value = st
            return st
        }
        _session.value = _session.value.copy(
            connecting = true,
            statusMessage = "جاري الاتصال بشبكة $cleanSsid…",
            diagnosticLog = listOf("1) طلب الاتصال بشبكة الواي فاي: $cleanSsid")
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                activeCallback?.let { old -> runCatching { cm.unregisterNetworkCallback(old) } }
                activeCallback = null
                boundNetwork = null

                val specBuilder = WifiNetworkSpecifier.Builder().setSsid(cleanSsid)
                if (password.trim().length >= 8) {
                    specBuilder.setWpa2Passphrase(password.trim())
                }
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(specBuilder.build())
                    .build()

                val acquired = withTimeoutOrNull(18_000L) {
                    suspendCancellableCoroutine<Network?> { cont ->
                        val cb = object : ConnectivityManager.NetworkCallback() {
                            override fun onAvailable(network: Network) {
                                boundNetwork = network
                                if (cont.isActive) cont.resume(network)
                            }

                            override fun onUnavailable() {
                                if (cont.isActive) cont.resume(null)
                            }

                            override fun onLost(network: Network) {
                                if (boundNetwork == network) {
                                    boundNetwork = null
                                    _session.value = _session.value.copy(
                                        wifiBound = false,
                                        statusMessage = "انقطع اتصال واي فاي الداش كام"
                                    )
                                }
                            }
                        }
                        activeCallback = cb
                        runCatching {
                            cm.requestNetwork(request, cb)
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (acquired != null) {
                    _session.value = _session.value.copy(
                        wifiBound = true,
                        connectedSsid = cleanSsid,
                        diagnosticLog = _session.value.diagnosticLog + "2) تم ربط شبكة الواي فاي مباشرة داخل سيارتي ✅"
                    )
                    return probeAndHandshake(context, config)
                }
            }
        }

        // If system dialog was dismissed or pre-Android 10, still probe currently connected Wi-Fi!
        val fallbackState = probeAndHandshake(context, config)
        if (fallbackState.activeStreamUrl.isBlank() && !fallbackState.handshakeOk) {
            _session.value = fallbackState.copy(
                connecting = false,
                statusMessage = "تأكد من تفعيل نقطة Wi-Fi من شاشة الكاميرا ثم اختر «$cleanSsid» من إعدادات الواي فاي"
            )
        }
        return _session.value
    }

    /**
     * Auto-discovers gateway IP, executes brand-specific CGI live-view wake-up commands,
     * and scans for the first responsive RTSP/HTTP live stream URL!
     */
    suspend fun probeAndHandshake(
        context: Context,
        config: DashcamConfig
    ): DashcamSessionState = withContext(Dispatchers.IO) {
        val preset = DashcamCatalog.presetById(config.modelId)
        val logs = ArrayList(_session.value.diagnosticLog.takeLast(3))
        _session.value = _session.value.copy(
            connecting = true,
            statusMessage = "جاري فحص بوابة الكاميرا وتفعيل البث المباشر…"
        )

        val wifiNet = activeWifiNetwork(context)
        val detectedGw = detectActiveGatewayIp(context, wifiNet)
        val gateway = detectedGw ?: preset.defaultGateway
        logs += if (detectedGw != null) {
            "بوابة الكاميرا المكتشفة: $detectedGw ✅"
        } else {
            "استخدام البوابة الافتراضية لـ ${preset.brand}: $gateway"
        }

        // 1. Send manufacturer CGI wake-up / live-view start commands so camera activates RTSP/HTTP stream
        val handshakeCommands = buildHandshakeCommands(preset.id, gateway)
        var handshakeOk = false
        for (cmdUrl in handshakeCommands) {
            val resp = httpGetOverNetwork(wifiNet, cmdUrl, timeoutMs = 1_400)
            if (resp != null) {
                handshakeOk = true
                logs += "استجابة الكاميرا (CGI): متصل ✅"
                break
            }
        }

        // 2. Build dynamic candidate stream URLs prioritizing custom URL + detected gateway + preset URLs
        val dynamicUrls = buildCandidateUrlsForGateway(config, gateway)
        val sf = activeSocketFactory(context)
        var workingUrl = ""
        for (url in dynamicUrls) {
            if (isStreamEndpointReachable(sf, url, timeoutMs = 1_400)) {
                workingUrl = url
                logs += "تم العثور على رابط البث الحي: $url ✅"
                break
            }
        }

        val statusMsg = when {
            workingUrl.isNotBlank() -> "متصل بنجاح بـ ${preset.name} • البث المباشر جاهز ✅"
            handshakeOk -> "تم الاتصال بالكاميرا ($gateway) — جرّب فتح المعرض أو إعادة فحص البث"
            wifiNet == null -> "غير متصل بشبكة واي فاي الداش كام — اضغط «اتصال مباشر» أو افتح إعدادات الواي فاي"
            else -> "لم ترد الكاميرا على $gateway — تأكد من تشغيل Wi-Fi على شاشة 70mai ثم أعد المحاولة"
        }

        val updated = _session.value.copy(
            wifiBound = wifiNet != null,
            detectedGateway = gateway,
            handshakeOk = handshakeOk || workingUrl.isNotBlank(),
            activeStreamUrl = workingUrl,
            connecting = false,
            statusMessage = statusMsg,
            diagnosticLog = logs.takeLast(6)
        )
        _session.value = updated
        updated
    }

    /**
     * Queries the connected dashcam's real HTTP/CGI media endpoints and returns Photos & Videos
     * (Normal / Event / Photo) for the built-in Sayarati Dashcam Gallery!
     */
    suspend fun fetchMediaGallery(
        context: Context,
        config: DashcamConfig
    ): List<DashcamMediaItem> = withContext(Dispatchers.IO) {
        val preset = DashcamCatalog.presetById(config.modelId)
        val wifiNet = activeWifiNetwork(context)
        val gateway = _session.value.detectedGateway.ifBlank {
            detectActiveGatewayIp(context, wifiNet) ?: preset.defaultGateway
        }
        _session.value = _session.value.copy(mediaLoading = true)

        val collected = LinkedHashMap<String, DashcamMediaItem>()

        // Strategy A: Novatek XML file list (Viofo / AZDOME / Yi / many 70mai Novatek models)
        httpGetOverNetwork(wifiNet, "http://$gateway/?custom=1&cmd=3015", timeoutMs = 2_500)?.let { xml ->
            parseNovatekFileListXml(xml, gateway).forEach { collected[it.url] = it }
        }

        // Strategy B: BlackVue VOD file list
        if (collected.isEmpty() && (preset.id.contains("blackvue") || gateway == "192.168.8.1")) {
            httpGetOverNetwork(wifiNet, "http://$gateway/blackvue_vod.cgi", timeoutMs = 2_500)?.let { body ->
                parseBlackVueVodList(body, gateway).forEach { collected[it.url] = it }
            }
        }

        // Strategy C: 70mai / Hisilicon / SigmaStar / Generic HTTP Directory Listings
        if (collected.isEmpty()) {
            val dirs = listOf(
                "/Normal/" to DashcamMediaKind.VIDEO,
                "/Event/" to DashcamMediaKind.EVENT,
                "/Photo/" to DashcamMediaKind.PHOTO,
                "/Parking/" to DashcamMediaKind.EVENT,
                "/DCIM/Normal/" to DashcamMediaKind.VIDEO,
                "/DCIM/Event/" to DashcamMediaKind.EVENT,
                "/DCIM/Photo/" to DashcamMediaKind.PHOTO,
                "/DCIM/" to DashcamMediaKind.VIDEO,
                "/sd/Normal/" to DashcamMediaKind.VIDEO,
                "/sd/Photo/" to DashcamMediaKind.PHOTO,
                "/CARDV/MOVIE/" to DashcamMediaKind.VIDEO,
                "/CARDV/PHOTO/" to DashcamMediaKind.PHOTO
            )
            for ((dirPath, defaultKind) in dirs) {
                val html = httpGetOverNetwork(wifiNet, "http://$gateway$dirPath", timeoutMs = 1_500) ?: continue
                parseHtmlDirectoryListing(html, gateway, dirPath, defaultKind).forEach {
                    collected[it.url] = it
                }
                if (collected.size >= 40) break
            }
        }

        val sorted = collected.values.sortedByDescending { it.name }
        _session.value = _session.value.copy(
            mediaLoading = false,
            mediaItems = sorted,
            statusMessage = if (sorted.isNotEmpty()) {
                "تم تحميل ${sorted.size} ملف (صور وفيديو) من الداش كام ✅"
            } else {
                _session.value.statusMessage
            }
        )
        sorted
    }

    /**
     * Triggers a remote photo snapshot on compatible Wi-Fi dashcams (70mai / Novatek / Hisilicon).
     */
    suspend fun triggerRemoteSnapshot(context: Context, config: DashcamConfig): Boolean = withContext(Dispatchers.IO) {
        val preset = DashcamCatalog.presetById(config.modelId)
        val wifiNet = activeWifiNetwork(context)
        val gateway = _session.value.detectedGateway.ifBlank {
            detectActiveGatewayIp(context, wifiNet) ?: preset.defaultGateway
        }
        val cmds = listOf(
            "http://$gateway/cgi-bin/hisnet/workmodecmd.cgi?-cmd=snap",
            "http://$gateway/?custom=1&cmd=1001"
        )
        cmds.any { httpGetOverNetwork(wifiNet, it, timeoutMs = 1_800) != null }
    }

    fun detectActiveGatewayIp(context: Context, wifiNet: Network?): String? {
        val net = wifiNet ?: return null
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        val lp = runCatching { cm.getLinkProperties(net) }.getOrNull() ?: return null
        // 1. Check route gateway first
        for (route in lp.routes) {
            val gw = route.gateway
            if (gw is Inet4Address) {
                val host = gw.hostAddress.orEmpty()
                if (DashcamCatalog.isPrivateLanIpv4(host) && !host.endsWith(".0")) {
                    return host
                }
            }
        }
        // 2. Fallback: infer .1 gateway from device's own private IPv4 address (e.g. 192.168.0.2 -> 192.168.0.1)
        for (la in lp.linkAddresses) {
            val addr = la.address
            if (addr is Inet4Address) {
                val host = addr.hostAddress.orEmpty()
                if (DashcamCatalog.isPrivateLanIpv4(host)) {
                    val parts = host.split(".")
                    if (parts.size == 4) {
                        val candidate = if (parts[0] == "192" && parts[1] == "168" && parts[2] == "1" && parts[3] != "254") {
                            "192.168.1.254"
                        } else {
                            "${parts[0]}.${parts[1]}.${parts[2]}.1"
                        }
                        return candidate
                    }
                }
            }
        }
        return null
    }

    internal fun buildHandshakeCommands(modelId: String, gateway: String): List<String> {
        val base = "http://$gateway"
        return when {
            modelId.startsWith("70mai") -> listOf(
                "$base/cgi-bin/hisnet/getdeviceattr.cgi",
                "$base/cgi-bin/hisnet/workmodecmd.cgi?-cmd=start",
                "$base/?custom=1&cmd=3001&par=1",
                "$base/?custom=1&cmd=2015&par=1"
            )
            modelId == "viofo" || modelId == "azdome_novatek" || modelId == "yi_xiaomi" -> listOf(
                "$base/?custom=1&cmd=3001&par=1",
                "$base/?custom=1&cmd=2015&par=1"
            )
            modelId == "blackvue_thinkware" -> listOf(
                "$base/blackvue_vod.cgi"
            )
            else -> listOf(
                "$base/?custom=1&cmd=2015&par=1",
                "$base/cgi-bin/hisnet/getdeviceattr.cgi"
            )
        }
    }

    internal fun buildCandidateUrlsForGateway(config: DashcamConfig, gateway: String): List<String> {
        val out = LinkedHashSet<String>()
        DashcamCatalog.validateStreamUrl(config.customUrl)?.let { out.add(it) }
        val preset = DashcamCatalog.presetById(config.modelId)
        // First rewrite preset URLs onto the discovered active gateway IP (crucial when camera uses non-default subnet!)
        if (DashcamCatalog.isPrivateLanIpv4(gateway)) {
            preset.candidateUrls.forEach { raw ->
                val rewritten = rewriteUrlHost(raw, gateway)
                DashcamCatalog.validateStreamUrl(rewritten)?.let { out.add(it) }
            }
            // Add common universal dashcam paths on the discovered gateway
            listOf(
                "rtsp://$gateway/live",
                "rtsp://$gateway:554/live",
                "rtsp://$gateway/livestream/12",
                "rtsp://$gateway/xxx.mov",
                "http://$gateway:8192/",
                "http://$gateway:8080/live"
            ).forEach { DashcamCatalog.validateStreamUrl(it)?.let { valid -> out.add(valid) } }
        }
        DashcamCatalog.candidateUrlsFor(config).forEach { out.add(it) }
        return out.toList()
    }

    internal fun rewriteUrlHost(rawUrl: String, newHost: String): String {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
        val oldHost = uri.host ?: return rawUrl
        if (oldHost == newHost) return rawUrl
        return rawUrl.replaceFirst("://$oldHost", "://$newHost")
    }

    internal fun parseNovatekFileListXml(xml: String, gateway: String): List<DashcamMediaItem> {
        if (xml.isBlank()) return emptyList()
        val out = ArrayList<DashcamMediaItem>()
        val fileBlocks = Regex("<File>(.*?)</File>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(xml)
        for (match in fileBlocks) {
            val block = match.groupValues[1]
            val name = Regex("<NAME>(.*?)</NAME>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val fpath = Regex("<FPATH>(.*?)</FPATH>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val sizeBytes = Regex("<SIZE>(.*?)</SIZE>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.trim()?.toLongOrNull() ?: 0L
            val time = Regex("<TIME>(.*?)</TIME>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.trim().orEmpty()
            if (name.isBlank()) continue
            val webPath = fpath
                .replace("A:\\", "/")
                .replace("B:\\", "/")
                .replace("\\", "/")
                .let { if (it.startsWith("/")) it else "/$it" }
            val url = "http://$gateway$webPath"
            if (DashcamCatalog.validateStreamUrl(url) == null) continue
            out.add(
                DashcamMediaItem(
                    id = url,
                    name = name,
                    url = url,
                    kind = classifyMediaKind(name, webPath),
                    sizeText = formatFileSize(sizeBytes),
                    timeText = time
                )
            )
        }
        return out
    }

    internal fun parseBlackVueVodList(body: String, gateway: String): List<DashcamMediaItem> {
        if (body.isBlank()) return emptyList()
        val out = ArrayList<DashcamMediaItem>()
        body.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (!line.startsWith("n:")) return@forEach
            val pathPart = line.substringAfter("n:").substringBefore(",").trim()
            if (pathPart.isBlank()) return@forEach
            val cleanPath = if (pathPart.startsWith("/")) pathPart else "/$pathPart"
            val url = "http://$gateway$cleanPath"
            val name = cleanPath.substringAfterLast("/")
            if (DashcamCatalog.validateStreamUrl(url) != null && name.isNotBlank()) {
                out.add(
                    DashcamMediaItem(
                        id = url,
                        name = name,
                        url = url,
                        kind = classifyMediaKind(name, cleanPath)
                    )
                )
            }
        }
        return out
    }

    internal fun parseHtmlDirectoryListing(
        html: String,
        gateway: String,
        dirPath: String,
        defaultKind: DashcamMediaKind
    ): List<DashcamMediaItem> {
        if (html.isBlank()) return emptyList()
        val out = ArrayList<DashcamMediaItem>()
        val hrefRegex = Regex("""href\s*=\s*["']([^"']+\.(?:mp4|mov|ts|jpg|jpeg|png))["']""", RegexOption.IGNORE_CASE)
        val normalizedDir = if (dirPath.endsWith("/")) dirPath else "$dirPath/"
        for (m in hrefRegex.findAll(html)) {
            val rawHref = m.groupValues[1].trim()
            val fullUrl = when {
                rawHref.startsWith("http://", true) || rawHref.startsWith("https://", true) -> rawHref
                rawHref.startsWith("/") -> "http://$gateway$rawHref"
                else -> "http://$gateway$normalizedDir$rawHref"
            }
            if (DashcamCatalog.validateStreamUrl(fullUrl) == null) continue
            val fileName = rawHref.substringAfterLast("/").trim()
            if (fileName.isBlank()) continue
            val kind = classifyMediaKind(fileName, fullUrl, defaultKind)
            out.add(
                DashcamMediaItem(
                    id = fullUrl,
                    name = fileName,
                    url = fullUrl,
                    kind = kind
                )
            )
        }
        return out
    }

    internal fun classifyMediaKind(
        fileName: String,
        path: String,
        fallback: DashcamMediaKind = DashcamMediaKind.VIDEO
    ): DashcamMediaKind {
        val lowerName = fileName.lowercase(Locale.US)
        val lowerPath = path.lowercase(Locale.US)
        return when {
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerPath.contains("photo") ->
                DashcamMediaKind.PHOTO
            lowerPath.contains("event") || lowerPath.contains("emr") || lowerPath.contains("ro") || lowerPath.contains("park") || lowerName.startsWith("ev") ->
                DashcamMediaKind.EVENT
            lowerName.endsWith(".mp4") || lowerName.endsWith(".mov") || lowerName.endsWith(".ts") ->
                DashcamMediaKind.VIDEO
            else -> fallback
        }
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb) else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }

    private fun isStreamEndpointReachable(sf: SocketFactory, url: String, timeoutMs: Int): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host ?: return false
        val port = when {
            uri.port > 0 -> uri.port
            uri.scheme.equals("rtsp", true) -> 554
            uri.scheme.equals("rtsps", true) -> 322
            uri.scheme.equals("https", true) -> 443
            else -> 80
        }
        return runCatching {
            sf.createSocket().use { sock: Socket ->
                sock.connect(InetSocketAddress(host, port), timeoutMs)
            }
            true
        }.getOrDefault(false)
    }

    private fun httpGetOverNetwork(network: Network?, urlStr: String, timeoutMs: Int): String? {
        if (DashcamCatalog.validateStreamUrl(urlStr) == null) return null
        return runCatching {
            val url = URL(urlStr)
            val conn = (if (network != null) network.openConnection(url) else url.openConnection()) as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            try {
                val code = conn.responseCode
                if (code !in 200..299) return@runCatching null
                BufferedReader(InputStreamReader(conn.inputStream)).use { reader ->
                    val sb = StringBuilder()
                    var line: String?
                    var chars = 0
                    while (reader.readLine().also { line = it } != null && chars < 180_000) {
                        sb.append(line).append('\n')
                        chars += (line?.length ?: 0)
                    }
                    sb.toString()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
