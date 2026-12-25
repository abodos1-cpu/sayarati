package com.example.sayarati.service

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val CUSTOM_PACK_TAG = "CustomSaudiVoicePack"
private const val MAX_ZIP_ENTRY_BYTES = 12 * 1024 * 1024 // 12 MB safety cap per clip
private const val MAX_ZIP_TOTAL_BYTES = 40 * 1024 * 1024 // 40 MB total decompressed cap
private const val MAX_ZIP_ENTRIES = 256
private const val MAX_URL_REDIRECT_HOPS = 4

/**
 * Curated Waze-style Saudi colloquial voice cue slots.
 * Users can record their own voice, import individual MP3/M4A/WAV/OGG clips,
 * import a whole ZIP voice pack in 1 tap, download a ZIP pack from a direct HTTPS link,
 * or export/share their pack to another car head-unit — played 100% offline in 0ms with ZERO robotic TTS.
 */
enum class VoiceCueSlot(
    val id: String,
    val title: String,
    val saudiScript: String,
    val category: SaudiHumorCategory
) {
    NAV_START("nav_start", "بداية الملاحة", "توكلنا على الله، بدأت الملاحة، درب السلامة", SaudiHumorCategory.NAV_START),
    TURN_RIGHT("turn_right", "انعطاف يمين", "خذ يمين، درب الغانمين", SaudiHumorCategory.TURN_RIGHT),
    TURN_LEFT("turn_left", "انعطاف يسار", "خذ يسار يا بطل، خلك مصحصح", SaudiHumorCategory.TURN_LEFT),
    STRAIGHT("straight", "استمر للأمام", "كمّل سيده، الطريق مفتوح لك يا كابتن", SaudiHumorCategory.STRAIGHT),
    UTURN("uturn", "فوق تحت (يوتيرن)", "خذ فوق تحت، الظاهر نسينا شي ورا", SaudiHumorCategory.UTURN),
    ROUNDABOUT("roundabout", "دخول الدوار", "ادخل الدوار بهداوة، لا تاخذها لفتين", SaudiHumorCategory.ROUNDABOUT),
    REROUTE("reroute", "إعادة المسار", "لحظة، نعيد لك المسار", SaudiHumorCategory.REROUTE),
    SAHER("saher", "كاميرا ساهر", "قدامك ساهر، خفف ولا تبتسم للكاميرا", SaudiHumorCategory.SAHER),
    BUMP("bump", "مطب صناعي", "قدامك مطب، فتّح عيونك لا يطير الشاهي", SaudiHumorCategory.BUMP),
    POTHOLE("pothole", "حفرة في الطريق", "قدامك حفرة في الخط، تفاداها لا تروح الجنوط", SaudiHumorCategory.POTHOLE),
    SPEEDING("speeding", "تجاوز السرعة", "هدّ يا الغالي، لا تسرع فالموت أسرع وأنت تحب الحياة", SaudiHumorCategory.SPEEDING),
    TRAFFIC("traffic", "زحمة / إشارة", "على مهلك، لا تتهور وتقطع الإشارة وتجيب العيد", SaudiHumorCategory.TRAFFIC_SIGNAL),
    ARRIVAL("arrival", "الوصول للوجهة", "الحمد لله على السلامة، وصلنا يا بطل", SaudiHumorCategory.ARRIVAL),
    OFF_TRAIL("off_trail", "الانحراف في البر", "ابتعدت عن أثرك شوي، ارجع لمسارك لا نضيع المعاميل", SaudiHumorCategory.OFF_TRAIL);

    companion object {
        fun fromCategory(cat: SaudiHumorCategory?): VoiceCueSlot? =
            cat?.let { c -> entries.firstOrNull { it.category == c } }

        /**
         * Matches any audio filename inside a ZIP pack (Sayarati names, Waze names, OsmAnd names, or Arabic names)
         * to its corresponding [VoiceCueSlot].
         */
        fun matchFilename(rawName: String): VoiceCueSlot? {
            val base = rawName.substringAfterLast('/').substringAfterLast('\\')
                .substringBeforeLast('.')
                .trim()
                .lowercase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_')
            if (base.isBlank()) return null

            // 1. Exact slot ID match
            entries.firstOrNull { it.id == base }?.let { return it }

            // 2. Smart Waze / OsmAnd / Arabic keyword matching
            return when {
                base.contains("nav_start") || base.contains("start") || base.contains("let_us_go") ||
                    base.contains("بداية") || base.contains("توكلنا") -> NAV_START
                base.contains("uturn") || base.contains("u_turn") || base.contains("make_uturn") ||
                    base.contains("فوق_تحت") || base.contains("يوتيرن") -> UTURN
                base.contains("roundabout") || base.contains("rotary") || base.contains("دوار") -> ROUNDABOUT
                base.contains("right") || base.contains("يمين") -> TURN_RIGHT
                base.contains("left") || base.contains("يسار") -> TURN_LEFT
                base.contains("straight") || base.contains("go_ahead") || base.contains("continue") ||
                    base.contains("سيده") || base.contains("سيدة") || base.contains("الأمام") -> STRAIGHT
                base.contains("reroute") || base.contains("recalc") || base.contains("اعادة") || base.contains("إعادة") -> REROUTE
                base.contains("saher") || base.contains("radar") || base.contains("speed_cam") || base.contains("camera") ||
                    base.contains("ساهر") || base.contains("رادار") -> SAHER
                base.contains("bump") || base.contains("مطب") -> BUMP
                base.contains("pothole") || base.contains("حفر") -> POTHOLE
                base.contains("speeding") || base.contains("over_speed") || base.contains("speed_limit") ||
                    base.contains("سرع") -> SPEEDING
                base.contains("traffic") || base.contains("signal") || base.contains("jam") ||
                    base.contains("زحم") || base.contains("اشارة") || base.contains("إشارة") -> TRAFFIC
                base.contains("arriv") || base.contains("destination") || base.contains("وصل") -> ARRIVAL
                base.contains("off_trail") || base.contains("offroute") || base.contains("البر") || base.contains("انحراف") -> OFF_TRAIL
                else -> null
            }
        }
    }
}

object CustomSaudiVoicePack {
    @Volatile private var appContext: Context? = null
    @Volatile private var recorder: MediaRecorder? = null
    @Volatile private var recordingTarget: File? = null

    private val _recordedIds = MutableStateFlow<Set<String>>(emptySet())
    val recordedIds: StateFlow<Set<String>> = _recordedIds.asStateFlow()

    private val _activeRecordingSlotId = MutableStateFlow<String?>(null)
    val activeRecordingSlotId: StateFlow<String?> = _activeRecordingSlotId.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        refreshRecordedSlots()
    }

    private fun packDir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, "sayarati_custom_voice_pack").apply { mkdirs() }
    }

    fun clipFileFor(slot: VoiceCueSlot): File? {
        val dir = packDir() ?: return null
        return File(dir, "${slot.id}.m4a")
    }

    fun refreshRecordedSlots() {
        val dir = packDir() ?: return
        val ids = VoiceCueSlot.entries.filter { slot ->
            val f = File(dir, "${slot.id}.m4a")
            f.exists() && f.length() > 512L
        }.map { it.id }.toSet()
        _recordedIds.value = ids
    }

    /**
     * Checks if the user has recorded or imported a custom human clip matching [saudiText].
     * Returns the ready-to-play local file for 0ms offline playback, or null if none is set.
     */
    fun findMatchingClip(saudiText: String): File? {
        val cat = SaudiHumorEngine.detectCategory(saudiText) ?: return null
        val slot = VoiceCueSlot.fromCategory(cat) ?: return null
        val file = clipFileFor(slot) ?: return null
        return if (file.exists() && file.length() > 512L) file else null
    }

    fun startRecording(slot: VoiceCueSlot): Boolean {
        val ctx = appContext ?: return false
        stopRecording(save = false)
        val dest = clipFileFor(slot) ?: return false
        val tmp = File(dest.parentFile, "${slot.id}.rec.tmp")
        return try {
            val mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(tmp.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            recordingTarget = dest
            _activeRecordingSlotId.value = slot.id
            true
        } catch (e: Exception) {
            Log.e(CUSTOM_PACK_TAG, "Failed to start recording for ${slot.id}", e)
            runCatching { tmp.delete() }
            stopRecording(save = false)
            false
        }
    }

    fun stopRecording(save: Boolean = true): File? {
        val mr = recorder
        val dest = recordingTarget
        val activeId = _activeRecordingSlotId.value
        recorder = null
        recordingTarget = null
        _activeRecordingSlotId.value = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        if (dest == null || activeId == null) return null
        val tmp = File(dest.parentFile, "$activeId.rec.tmp")
        return if (save && tmp.exists() && tmp.length() > 512L) {
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
            refreshRecordedSlots()
            dest
        } else {
            runCatching { tmp.delete() }
            null
        }
    }

    /** Imports any local audio file (MP3, M4A, WAV, OGG) chosen via Android Document Picker. */
    fun importAudioFromUri(context: Context, slot: VoiceCueSlot, uri: Uri): Boolean {
        appContext = context.applicationContext
        val dest = clipFileFor(slot) ?: return false
        val tmp = File(dest.parentFile, "${slot.id}.import.tmp")
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return false
            if (bytes.size < 512 || !PremiumSaudiVoiceClients.isValidAudioBytes(bytes)) {
                return false
            }
            FileOutputStream(tmp).use { it.write(bytes) }
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
            refreshRecordedSlots()
            true
        } catch (e: Exception) {
            Log.e(CUSTOM_PACK_TAG, "Failed to import audio for ${slot.id}", e)
            runCatching { tmp.delete() }
            false
        }
    }

    /**
     * Imports a full `.zip` voice pack in 1 tap (matching Sayarati, Waze, OsmAnd, or Arabic filenames).
     * Validates real audio headers on every entry so invalid/HTML files are rejected.
     */
    fun importVoicePackZip(context: Context, uri: Uri): Pair<Int, String> {
        appContext = context.applicationContext
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                importZipStream(stream)
            } ?: (0 to "تعذّر فتح ملف ZIP المختار")
        } catch (e: Exception) {
            Log.e(CUSTOM_PACK_TAG, "Failed to import ZIP pack", e)
            0 to "تعذّر قراءة ملف ZIP: ${e.message?.take(40) ?: "ملف غير صالح"}"
        }
    }

    internal fun importZipStream(input: InputStream): Pair<Int, String> {
        var imported = 0
        var entriesProcessed = 0
        var totalDecompressedBytes = 0L
        val dir = packDir()
        val canonicalRoot = dir?.let { runCatching { it.canonicalPath + File.separator }.getOrNull() }
        val matchedNames = mutableListOf<String>()
        ZipInputStream(input).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null && entriesProcessed < MAX_ZIP_ENTRIES) {
                entriesProcessed++
                val name = entry.name
                if (!entry.isDirectory && !name.contains("..") && !name.startsWith("/") && !name.startsWith("\\")) {
                    val lower = name.lowercase(Locale.ROOT)
                    val isAudioExt = lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
                        lower.endsWith(".ogg") || lower.endsWith(".wav") || lower.endsWith(".aac") ||
                        lower.endsWith(".flac")
                    val slot = if (isAudioExt) VoiceCueSlot.matchFilename(name) else null
                    if (slot != null) {
                        val remainingBudget = (MAX_ZIP_TOTAL_BYTES - totalDecompressedBytes).coerceAtMost(MAX_ZIP_ENTRY_BYTES.toLong()).toInt()
                        if (remainingBudget > 512) {
                            val bytes = readBoundedBytes(zis, remainingBudget)
                            if (bytes != null && bytes.size >= 512 && PremiumSaudiVoiceClients.isValidAudioBytes(bytes)) {
                                totalDecompressedBytes += bytes.size
                                val dest = clipFileFor(slot)
                                val destCanonical = dest?.let { runCatching { it.canonicalPath }.getOrNull() }
                                if (dest != null && canonicalRoot != null && destCanonical != null && destCanonical.startsWith(canonicalRoot)) {
                                    val tmp = File(dest.parentFile, "${slot.id}.zip.tmp")
                                    val tmpCanonical = runCatching { tmp.canonicalPath }.getOrNull()
                                    if (tmpCanonical != null && tmpCanonical.startsWith(canonicalRoot)) {
                                        FileOutputStream(tmp).use { it.write(bytes) }
                                        if (dest.exists()) dest.delete()
                                        tmp.renameTo(dest)
                                        imported++
                                        matchedNames.add(slot.title)
                                    }
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        refreshRecordedSlots()
        return if (imported > 0) {
            imported to "✅ تم استيراد $imported عبارة صوتية بنجاح وتعمل الآن بدون نت!"
        } else {
            0 to "⚠️ لم يتم العثور على ملفات صوت مطابقة داخل الـ ZIP (سمّ الملفات مثل turn_right.mp3 أو يمين.mp3)"
        }
    }

    /**
     * Exports all currently recorded/imported Saudi clips into a portable `.zip` archive
     * (plus a helper script guide) for transferring to a car head-unit or sharing with convoy friends.
     */
    fun exportVoicePackZip(context: Context, destUri: Uri): Int {
        appContext = context.applicationContext
        var count = 0
        return try {
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                ZipOutputStream(out).use { zos ->
                    // Include a readable guide file inside the ZIP
                    zos.putNextEntry(ZipEntry("README_SAUDI_SCRIPTS.txt"))
                    zos.write(buildCopyableScriptsText().toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    for (slot in VoiceCueSlot.entries) {
                        val f = clipFileFor(slot) ?: continue
                        if (!f.exists() || f.length() <= 512L) continue
                        zos.putNextEntry(ZipEntry("${slot.id}.m4a"))
                        FileInputStream(f).use { it.copyTo(zos) }
                        zos.closeEntry()
                        count++
                    }
                }
            }
            count
        } catch (e: Exception) {
            Log.e(CUSTOM_PACK_TAG, "Failed to export ZIP pack", e)
            0
        }
    }

    /**
     * Normalizes direct cloud share links (e.g., Google Drive `file/d/{id}/view` -> direct download URL).
     */
    internal fun normalizeDirectZipUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val gdriveMatch = Regex("drive\\.google\\.com/file/d/([A-Za-z0-9_-]+)").find(trimmed)
        if (gdriveMatch != null) {
            val fileId = gdriveMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&id=$fileId"
        }
        return trimmed
    }

    internal fun isPrivateOrDisallowedHost(host: String, resolveDns: Boolean = false): Boolean {
        val h = host.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (h.isBlank() || h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) {
            return true
        }
        val cleanIp = h.removePrefix("[").removeSuffix("]")
        val looksLikeIp = cleanIp.all { it in '0'..'9' || it == '.' } || cleanIp.contains(':')
        if (looksLikeIp) {
            val addr = runCatching { InetAddress.getByName(cleanIp) }.getOrNull() ?: return true
            return isNonPublicAddress(addr)
        }
        if (resolveDns) {
            val addrs = runCatching { InetAddress.getAllByName(h) }.getOrNull() ?: return true
            if (addrs.isEmpty() || addrs.any { isNonPublicAddress(it) }) return true
        }
        return false
    }

    private fun isNonPublicAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        val raw = addr.address
        // Block carrier-grade NAT 100.64.0.0/10 and IPv6 unique-local fc00::/7
        if (raw.size == 4) {
            val b0 = raw[0].toInt() and 0xFF
            val b1 = raw[1].toInt() and 0xFF
            if (b0 == 0 || (b0 == 100 && b1 in 64..127)) return true
        } else if (raw.size == 16) {
            val b0 = raw[0].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return true
        }
        return false
    }

    internal fun validatePublicHttpsUrl(rawUrl: String, resolveDns: Boolean = false): HttpUrl? {
        val trimmed = rawUrl.trim()
        if (trimmed.length > 1000) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        if (isPrivateOrDisallowedHost(parsed.host, resolveDns = resolveDns)) return null
        return parsed
    }

    /**
     * Downloads a `.zip` voice pack over HTTPS from a user-provided direct link and installs all valid clips offline.
     * Enforces public-HTTPS-only validation on the initial URL and on every redirect hop to prevent SSRF/downgrades.
     */
    suspend fun downloadVoicePackFromUrl(context: Context, rawUrl: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        appContext = context.applicationContext
        val normalized = normalizeDirectZipUrl(rawUrl)
        var currentUrl = validatePublicHttpsUrl(normalized, resolveDns = true)
            ?: return@withContext 0 to "⚠️ يرجى إدخال رابط HTTPS عام وآمن لملف ZIP"
        try {
            var hops = 0
            while (hops <= MAX_URL_REDIRECT_HOPS) {
                val req = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "Sayarati-Android/1.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code in listOf(301, 302, 303, 307, 308)) {
                        val loc = resp.header("Location")
                            ?: return@withContext 0 to "⚠️ تعذّر متابعة رابط التحميل"
                        val resolved = currentUrl.resolve(loc)
                            ?: return@withContext 0 to "⚠️ رابط التحويل غير صالح"
                        currentUrl = validatePublicHttpsUrl(resolved.toString(), resolveDns = true)
                            ?: return@withContext 0 to "⚠️ تم حظر تحويل الرابط لمصدر غير آمن"
                        hops++
                        return@use
                    }
                    if (!resp.isSuccessful) {
                        return@withContext 0 to "⚠️ تعذّر التحميل من الرابط (HTTP ${resp.code})"
                    }
                    val stream = resp.body?.byteStream() ?: return@withContext 0 to "⚠️ الرابط فارغ"
                    return@withContext importZipStream(stream)
                }
            }
            0 to "⚠️ تجاوز الرابط الحد الأقصى للتحويلات"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CUSTOM_PACK_TAG, "URL ZIP download failed: ${e.message}")
            0 to "⚠️ تعذّر تحميل الحزمة من الرابط: ${e.message?.take(36) ?: "خطأ شبكة"}"
        }
    }

    /** Formats all 14 Saudi colloquial scripts with their exact filenames for 1-tap clipboard copy. */
    fun buildCopyableScriptsText(): String = buildString {
        appendLine("قائمة عبارات سيارتي باللهجة السعودية العامية (سمّ ملفات MP3 بنفس الأسماء وضعها في ملف ZIP):")
        appendLine()
        VoiceCueSlot.entries.forEachIndexed { idx, slot ->
            appendLine("${idx + 1}) ${slot.id}.mp3 — (${slot.title}):")
            appendLine("   ${slot.saudiScript}")
        }
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    fun deleteClip(slot: VoiceCueSlot) {
        clipFileFor(slot)?.let { runCatching { it.delete() } }
        refreshRecordedSlots()
    }

    fun deleteAllClips() {
        packDir()?.listFiles()?.forEach { runCatching { it.delete() } }
        refreshRecordedSlots()
    }
}
