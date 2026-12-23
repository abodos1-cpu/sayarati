package com.example.sayarati.service

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

private const val CUSTOM_PACK_TAG = "CustomSaudiVoicePack"

/**
 * Curated Waze-style Saudi colloquial voice cue slots.
 * Users can record their own voice (or a friend's Saudi voice) OR import ready MP3/M4A/WAV clips
 * for any cue — played instantaneously 100% offline with ZERO servers and ZERO robotic TTS.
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
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            if (tmp.length() < 512L) {
                tmp.delete()
                return false
            }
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

    fun deleteClip(slot: VoiceCueSlot) {
        clipFileFor(slot)?.let { runCatching { it.delete() } }
        refreshRecordedSlots()
    }

    fun deleteAllClips() {
        packDir()?.listFiles()?.forEach { runCatching { it.delete() } }
        refreshRecordedSlots()
    }
}
