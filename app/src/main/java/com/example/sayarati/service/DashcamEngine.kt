package com.example.sayarati.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import javax.net.SocketFactory

enum class DashcamSourceMode(val id: String, val label: String, val subtitle: String) {
    VIRTUAL_ONLY("virtual", "افتراضي 3D", "طريق تسلا الافتراضي بدون كاميرا"),
    WIFI_DASHCAM("wifi", "داش كام واي فاي", "70mai A810 وموديلات الواي فاي"),
    DEVICE_CAMERA("device", "كاميرا الجهاز / USB", "كاميرا الجوال أو كاميرا USB بيانات");

    companion object {
        fun fromId(id: String?): DashcamSourceMode =
            entries.firstOrNull { it.id == id } ?: VIRTUAL_ONLY
    }
}

enum class DashcamViewStyle(val id: String, val label: String) {
    AR_OVERLAY("ar", "واقع معزز AR"),
    TESLA_3D_VISION("tesla_3d", "تيسلا 3D + رصد");

    companion object {
        fun fromId(id: String?): DashcamViewStyle =
            entries.firstOrNull { it.id == id } ?: AR_OVERLAY
    }
}

data class DashcamModelPreset(
    val id: String,
    val brand: String,
    val name: String,
    val ssidHint: String,
    val defaultGateway: String,
    val candidateUrls: List<String>,
    val preferTcp: Boolean = true,
    val companionPackage: String? = null,
    val companionAppName: String? = null,
    val notesAr: String = ""
)

data class DashcamConfig(
    val source: DashcamSourceMode = DashcamSourceMode.VIRTUAL_ONLY,
    val viewStyle: DashcamViewStyle = DashcamViewStyle.AR_OVERLAY,
    val modelId: String = "70mai_a810",
    val customUrl: String = "",
    val wifiSsid: String = "70mai_A810_B5AB",
    val wifiPassword: String = "12345678",
    val aiVisionEnabled: Boolean = true,
    val preferTcp: Boolean = true,
    val showMiniPipIn3d: Boolean = true,
    val preferExternalUsbCamera: Boolean = false,
    val fullScreenTesla: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("source", source.id)
        put("viewStyle", viewStyle.id)
        put("modelId", modelId)
        put("customUrl", customUrl)
        put("wifiSsid", wifiSsid)
        put("wifiPassword", wifiPassword)
        put("aiVisionEnabled", aiVisionEnabled)
        put("preferTcp", preferTcp)
        put("showMiniPipIn3d", showMiniPipIn3d)
        put("preferExternalUsbCamera", preferExternalUsbCamera)
        put("fullScreenTesla", fullScreenTesla)
    }

    companion object {
        fun fromJson(raw: String?): DashcamConfig {
            if (raw.isNullOrBlank()) return DashcamConfig()
            return runCatching {
                val o = JSONObject(raw)
                DashcamConfig(
                    source = DashcamSourceMode.fromId(o.optString("source")),
                    viewStyle = DashcamViewStyle.fromId(o.optString("viewStyle")),
                    modelId = o.optString("modelId", "70mai_a810").ifBlank { "70mai_a810" },
                    customUrl = o.optString("customUrl", ""),
                    wifiSsid = o.optString("wifiSsid", "70mai_A810_B5AB"),
                    wifiPassword = o.optString("wifiPassword", "12345678"),
                    aiVisionEnabled = o.optBoolean("aiVisionEnabled", true),
                    preferTcp = o.optBoolean("preferTcp", true),
                    showMiniPipIn3d = o.optBoolean("showMiniPipIn3d", true),
                    preferExternalUsbCamera = o.optBoolean("preferExternalUsbCamera", false),
                    fullScreenTesla = o.optBoolean("fullScreenTesla", true)
                )
            }.getOrDefault(DashcamConfig())
        }
    }
}

/**
 * Registry of multi-brand Wi-Fi dashcam presets (featured: 70mai A810) + safe URL validation
 * and Wi-Fi network socket binding so cellular 4G/5G stays active for maps & AI advisor.
 */
object DashcamCatalog {
    val presets: List<DashcamModelPreset> = listOf(
        DashcamModelPreset(
            id = "70mai_a810",
            brand = "70mai",
            name = "70mai A810 (4K HDR)",
            ssidHint = "70mai_A810_B5AB",
            defaultGateway = "192.168.0.1",
            candidateUrls = listOf(
                "rtsp://192.168.0.1/live",
                "rtsp://192.168.0.1:554/live",
                "rtsp://192.168.0.1/livestream/12",
                "rtsp://192.168.0.1/livestream/11",
                "rtsp://192.168.0.1:554/stream0",
                "rtsp://192.168.0.1:554/ch0_0.h264",
                "http://192.168.0.1:8192/",
                "http://192.168.0.1:8080/live"
            ),
            preferTcp = true,
            companionPackage = "com.banyac.midrive.app.intl",
            companionAppName = "تطبيق 70mai",
            notesAr = "فعّل نقطة اتصال الواي فاي من شاشة 70mai A810 ثم اضغط «اتصال مباشر بالداش كام» داخل سيارتي (70mai_A810_B5AB)."
        ),
        DashcamModelPreset(
            id = "70mai_a800s_a500s",
            brand = "70mai",
            name = "70mai A800S / A500S / A510",
            ssidHint = "70mai_A800S / A500S / A510",
            defaultGateway = "192.168.0.1",
            candidateUrls = listOf(
                "rtsp://192.168.0.1/live",
                "rtsp://192.168.0.1/livestream/12",
                "rtsp://192.168.0.1:554/stream0",
                "rtsp://192.168.0.1:554/live"
            ),
            preferTcp = true,
            companionPackage = "com.banyac.midrive.app.intl",
            companionAppName = "تطبيق 70mai",
            notesAr = "متوافق مع عائلة Pro Plus+ و A800S و A510 عبر واي فاي الكاميرا."
        ),
        DashcamModelPreset(
            id = "70mai_m300_omni",
            brand = "70mai",
            name = "70mai M300 / M500 / Omni / Lite 2",
            ssidHint = "70mai_M300 / Omni / Lite2",
            defaultGateway = "192.168.0.1",
            candidateUrls = listOf(
                "rtsp://192.168.0.1/live",
                "rtsp://192.168.0.1:554/ch0_0.h264",
                "rtsp://192.168.0.1/livestream/11",
                "rtsp://192.168.0.1:554/live"
            ),
            preferTcp = true,
            companionPackage = "com.banyac.midrive.app.intl",
            companionAppName = "تطبيق 70mai",
            notesAr = "فعّل الواي فاي من زر الكاميرا واتصل بالشبكة المحلية."
        ),
        DashcamModelPreset(
            id = "ddpai",
            brand = "DDPAI",
            name = "DDPAI (Mini / Z40 / Z50 / N5)",
            ssidHint = "DDPAI_XXXX",
            defaultGateway = "192.168.0.1",
            candidateUrls = listOf(
                "rtsp://192.168.0.1/live/0",
                "rtsp://192.168.0.1/live",
                "rtsp://192.168.0.1:554/live/0",
                "http://192.168.0.1/video.mjpg"
            ),
            preferTcp = true,
            companionPackage = "com.ddpai.youpai",
            companionAppName = "تطبيق DDPAI",
            notesAr = "اتصل بشبكة DDPAI المحلية (كلمة المرور الافتراضية غالباً 1234567890)."
        ),
        DashcamModelPreset(
            id = "viofo",
            brand = "Viofo",
            name = "Viofo (A119 / A129 / A229 Pro)",
            ssidHint = "VIOFO_XXXX",
            defaultGateway = "192.168.1.254",
            candidateUrls = listOf(
                "rtsp://192.168.1.254/xxx.mov",
                "rtsp://192.168.1.254:554/xxx.mov",
                "rtsp://192.168.1.254/live",
                "http://192.168.1.254:8192/"
            ),
            preferTcp = true,
            companionPackage = "com.viofo.viofo",
            companionAppName = "تطبيق Viofo",
            notesAr = "شغّل Wi-Fi بالضغط المطوّل على زر الواي فاي في كاميرا Viofo."
        ),
        DashcamModelPreset(
            id = "azdome_novatek",
            brand = "AZDOME",
            name = "AZDOME / Novatek Wi-Fi",
            ssidHint = "AZDOME_XXXX / CarDV",
            defaultGateway = "192.168.1.254",
            candidateUrls = listOf(
                "rtsp://192.168.1.254/xxx.mov",
                "rtsp://192.168.1.254:554/live",
                "rtsp://192.168.1.254/livestream/12",
                "http://192.168.1.254:8192/"
            ),
            preferTcp = true,
            companionPackage = "com.kawa.azdome",
            companionAppName = "تطبيق AZDOME",
            notesAr = "يدعم معظم كاميرات معالج Novatek و AZDOME عبر 192.168.1.254."
        ),
        DashcamModelPreset(
            id = "blackvue_thinkware",
            brand = "BlackVue",
            name = "BlackVue / Thinkware",
            ssidHint = "DR900 / BlackVue / Thinkware",
            defaultGateway = "192.168.8.1",
            candidateUrls = listOf(
                "rtsp://192.168.8.1/blackvue_live.cgi",
                "http://192.168.8.1/blackvue_live.cgi",
                "rtsp://192.168.8.1:554/live"
            ),
            preferTcp = true,
            notesAr = "يدعم بث BlackVue و Thinkware المباشر عبر الشبكة المحلية."
        ),
        DashcamModelPreset(
            id = "yi_xiaomi",
            brand = "Yi / Xiaomi",
            name = "Yi / Xiaomi Dashcam",
            ssidHint = "YICarCam_XXXX",
            defaultGateway = "192.168.1.254",
            candidateUrls = listOf(
                "rtsp://192.168.1.254/live",
                "rtsp://192.168.1.254/xxx.mov",
                "http://192.168.1.254:8192/"
            ),
            preferTcp = true,
            notesAr = "اتصل بشبكة كاميرا Yi أو Xiaomi المحلية."
        ),
        DashcamModelPreset(
            id = "custom_rtsp",
            brand = "مخصص",
            name = "رابط بث مخصص (RTSP / HTTP)",
            ssidHint = "أي داش كام واي فاي",
            defaultGateway = "192.168.0.1",
            candidateUrls = listOf("rtsp://192.168.0.1/live"),
            preferTcp = true,
            notesAr = "أدخل رابط البث المباشر RTSP أو HTTP الخاص بكاميرتك المحلية."
        )
    )

    fun presetById(id: String?): DashcamModelPreset =
        presets.firstOrNull { it.id == id } ?: presets.first()

    /**
     * Resolves the ordered list of valid stream URLs to attempt for a given [DashcamConfig].
     * Always tries a validated custom URL first if provided, then the selected model preset's URLs.
     */
    fun candidateUrlsFor(config: DashcamConfig): List<String> {
        val preset = presetById(config.modelId)
        val out = LinkedHashSet<String>()
        val custom = validateStreamUrl(config.customUrl)
        if (custom != null) out.add(custom)
        preset.candidateUrls.forEach { url ->
            validateStreamUrl(url)?.let { out.add(it) }
        }
        return out.toList()
    }

    /**
     * Validates a dashcam stream URL safely:
     * - Permits `rtsp://`, `rtsps://`, `https://`, and LAN-only `http://`.
     * - Blocks loopback (`127.x`, `localhost`), link-local metadata (`169.254.x`), and dangerous schemes.
     * - Cleartext `http://` is restricted strictly to RFC1918 local LAN dashcam IPs (`192.168.x.x`, `10.x.x.x`, `172.16-31.x.x`).
     */
    fun validateStreamUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 10 || trimmed.length > 512) return null
        if (trimmed.any { it.isWhitespace() || it.code < 32 }) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme !in setOf("rtsp", "rtsps", "http", "https")) return null
        val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
        if (host.isBlank()) return null

        // Block loopback & cloud metadata SSRF targets
        if (host == "localhost" || host.endsWith(".localhost") || host == "::1" ||
            host.startsWith("127.") || host.startsWith("169.254.") || host == "0.0.0.0"
        ) {
            return null
        }

        // Restrict cleartext HTTP strictly to local LAN dashcam addresses
        if (scheme == "http" && !isPrivateLanIpv4(host)) {
            return null
        }
        return trimmed
    }

    fun isPrivateLanIpv4(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        val a = nums[0]
        val b = nums[1]
        return when {
            a == 192 && b == 168 -> true
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            else -> false
        }
    }

    fun isAppInstalled(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return runCatching {
            context.packageManager.getLaunchIntentForPackage(packageName) != null
        }.getOrDefault(false)
    }

    fun launchCompanionApp(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openWifiSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

/**
 * Locates the active Wi-Fi Network so ExoPlayer RTSP traffic routes over the dashcam's local
 * Wi-Fi hotspot EVEN while cellular 4G/5G remains the device's default internet route!
 */
object DashcamNetworkBinder {
    @Suppress("DEPRECATION")
    fun findWifiNetwork(context: Context): Network? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        return runCatching {
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            }
        }.getOrNull()
    }

    fun wifiSocketFactoryOrDefault(context: Context): SocketFactory {
        val wifiNet = findWifiNetwork(context)
        return runCatching { wifiNet?.socketFactory }.getOrNull() ?: SocketFactory.getDefault()
    }

    /**
     * Quickly probes candidate RTSP/HTTP URLs over the Wi-Fi socket factory to find the first
     * responsive host:port before ExoPlayer starts streaming.
     */
    suspend fun probeReachableUrl(
        context: Context,
        candidates: List<String>,
        timeoutMs: Int = 1_500
    ): String? = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext null
        val sf = wifiSocketFactoryOrDefault(context)
        val testedHostPorts = HashMap<Pair<String, Int>, Boolean>()
        for (url in candidates) {
            val uri = runCatching { Uri.parse(url) }.getOrNull() ?: continue
            val host = uri.host ?: continue
            val port = when {
                uri.port > 0 -> uri.port
                uri.scheme.equals("rtsp", true) -> 554
                uri.scheme.equals("rtsps", true) -> 322
                uri.scheme.equals("https", true) -> 443
                else -> 80
            }
            val key = host to port
            val reachable = testedHostPorts.getOrPut(key) {
                runCatching {
                    sf.createSocket().use { sock: Socket ->
                        sock.connect(InetSocketAddress(host, port), timeoutMs)
                    }
                    true
                }.getOrDefault(false)
            }
            if (reachable) return@withContext url
        }
        null
    }
}
