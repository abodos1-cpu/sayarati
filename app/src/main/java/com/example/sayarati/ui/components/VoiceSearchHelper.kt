package com.example.sayarati.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val VOICE_TAG = "VoiceSearchHelper"
private const val MAX_DIRECT_AUDIO_SEC = 14
private const val SILENCE_POLL_MS = 100L
private const val CALIBRATION_MS = 350L
private const val AUTO_SEND_SILENCE_MS = 1_250L
private const val NO_SPEECH_TIMEOUT_MS = 5_500L
private const val ZERO_AMPLITUDE_AUTOSEND_MS = 5_200L
private const val MIN_AUDIO_BEFORE_AUTOSEND_MS = 900L

/**
 * Pure adaptive silence / voice-activity detector for hands-free driving auto-send.
 * Learns cabin background noise during the first 350ms, triggers speech onset when voice
 * rises clearly above noise, and auto-sends once the driver pauses for ~1.25s.
 * Also handles Android car head-units whose audio HAL records valid audio while reporting
 * `maxAmplitude == 0` so valid recordings are auto-sent instead of discarded.
 */
class VoiceSilenceDetector {
    private var elapsedMs: Long = 0L
    private var calibrationSamples: Int = 0
    private var calibrationSum: Long = 0L
    private var baselineAmp: Int = 320
    private var speechDetected: Boolean = false
    private var consecutiveSilenceMs: Long = 0L
    private var maxPeakAmp: Int = 0
    private var sawNonZeroAmp: Boolean = false

    enum class Decision { CONTINUE, AUTO_SEND, NO_SPEECH_TIMEOUT }

    val hasHeardSpeech: Boolean get() = speechDetected

    fun onAmplitude(rawAmplitude: Int, deltaMs: Long = SILENCE_POLL_MS): Decision {
        val amp = rawAmplitude.coerceAtLeast(0)
        if (amp > 0) sawNonZeroAmp = true
        if (amp > maxPeakAmp) maxPeakAmp = amp
        elapsedMs += deltaMs

        // Calibrate cabin ambient noise floor over the initial window (capped so AC/road noise cannot lock out voice)
        if (elapsedMs <= CALIBRATION_MS) {
            calibrationSamples++
            calibrationSum += amp
            baselineAmp = (calibrationSum / calibrationSamples.coerceAtLeast(1)).toInt().coerceIn(120, 1_400)
            // If user starts speaking immediately during calibration, recognize it!
            if (amp >= 1_250) {
                speechDetected = true
                consecutiveSilenceMs = 0L
            }
            return Decision.CONTINUE
        }

        // Some aftermarket car head-units record valid AAC audio while always returning maxAmplitude == 0.
        // Auto-send cleanly after 5.2s instead of discarding the user's voice.
        if (!sawNonZeroAmp) {
            return if (elapsedMs >= ZERO_AMPLITUDE_AUTOSEND_MS) Decision.AUTO_SEND else Decision.CONTINUE
        }

        val onsetThreshold = minOf(2_800, maxOf(480, (baselineAmp * 1.65f).toInt() + 240))
        val silenceThreshold = minOf(1_700, maxOf(340, (baselineAmp * 1.30f).toInt() + 160))

        if (!speechDetected) {
            if (amp >= onsetThreshold) {
                speechDetected = true
                consecutiveSilenceMs = 0L
            } else if (elapsedMs >= NO_SPEECH_TIMEOUT_MS) {
                // If there was meaningful audio energy (e.g. quiet voice in steady cabin noise), send it instead of deleting!
                return if (maxPeakAmp >= 180) Decision.AUTO_SEND else Decision.NO_SPEECH_TIMEOUT
            }
            return Decision.CONTINUE
        }

        if (amp <= silenceThreshold) {
            consecutiveSilenceMs += deltaMs
            if (elapsedMs >= MIN_AUDIO_BEFORE_AUTOSEND_MS && consecutiveSilenceMs >= AUTO_SEND_SILENCE_MS) {
                return Decision.AUTO_SEND
            }
        } else {
            consecutiveSilenceMs = 0L
        }

        return if (elapsedMs >= MAX_DIRECT_AUDIO_SEC * 1_000L) Decision.AUTO_SEND else Decision.CONTINUE
    }
}

@Stable
class VoiceSearchController(
    private val launchFn: () -> Unit,
    private val stopFn: () -> Unit,
    private val cancelFn: () -> Unit = {},
    val isListening: () -> Boolean,
    val partialText: () -> String,
    val isDirectAudio: () -> Boolean = { false },
    val recordingSeconds: () -> Int = { 0 },
    val hasHeardSpeech: () -> Boolean = { false }
) {
    fun start() = launchFn()
    fun stop() = stopFn()
    fun cancel() = cancelFn()
}

/**
 * Reusable Arabic Voice controller with runtime RECORD_AUDIO permission handling.
 *
 * Supports two seamless capture modes:
 * 1. Direct AAC audio recording (`preferDirectAudio = true` or fallback when SpeechRecognizer
 *    is unavailable on Android car head-units) -> sends audio bytes straight to Gemini multimodal
 *    for superior Saudi/Gulf Arabic understanding without depending on Google Speech Services.
 * 2. On-device `SpeechRecognizer` (ar-SA) with preserved partial results when stopped early.
 */
@Composable
fun rememberVoiceSearchController(
    onResult: (String) -> Unit,
    onError: (String) -> Unit,
    onAudioResult: ((ByteArray, String) -> Unit)? = null,
    preferDirectAudio: Boolean = false
): VoiceSearchController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnResult by rememberUpdatedState(onResult)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnAudio by rememberUpdatedState(onAudioResult)

    var listening by remember { mutableStateOf(false) }
    var directAudioActive by remember { mutableStateOf(false) }
    var recordedSec by remember { mutableIntStateOf(0) }
    var heardSpeech by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var audioTimerJob by remember { mutableStateOf<Job?>(null) }
    var speechServiceBroken by remember { mutableStateOf(false) }

    fun buildSpeechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن…")
    }

    val fallbackActivityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        listening = false
        partial = ""
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                latestOnResult(spoken)
            }
        }
    }

    fun releaseRecorderSilently() {
        audioTimerJob?.cancel()
        audioTimerJob = null
        val rec = mediaRecorder
        mediaRecorder = null
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        audioFile?.let { f -> runCatching { f.delete() } }
        audioFile = null
        directAudioActive = false
        recordedSec = 0
        heardSpeech = false
        listening = false
    }

    fun stopAndDeliverDirectAudio() {
        audioTimerJob?.cancel()
        audioTimerJob = null
        val rec = mediaRecorder
        val file = audioFile
        mediaRecorder = null
        audioFile = null
        directAudioActive = false
        val sec = recordedSec
        recordedSec = 0
        heardSpeech = false
        listening = false

        if (rec == null || file == null) return

        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    val stoppedOk = runCatching { rec.stop(); true }.getOrDefault(false)
                    runCatching { rec.release() }
                    val data = if (stoppedOk && file.exists() && file.length() > 512L) {
                        file.readBytes()
                    } else {
                        ByteArray(0)
                    }
                    runCatching { file.delete() }
                    data
                }.getOrElse { e ->
                    Log.e(VOICE_TAG, "Failed stopping direct audio recorder", e)
                    runCatching { rec.release() }
                    runCatching { file.delete() }
                    ByteArray(0)
                }
            }
            if (bytes.size >= 512) {
                latestOnAudio?.invoke(bytes, "audio/mp4")
            } else {
                latestOnError(
                    if (sec < 1) "التسجيل قصير جداً — اضغط وتكلّم بوضوح"
                    else "ما التقط المايكروفون صوت واضح — حاول مرة ثانية"
                )
            }
        }
    }

    fun startDirectAudioRecording(): Boolean {
        val audioCb = latestOnAudio ?: return false
        @Suppress("UNUSED_VARIABLE")
        val unused = audioCb
        return runCatching {
            releaseRecorderSilently()
            val outFile = File(context.cacheDir, "advisor_voice_${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(16_000)
            rec.setAudioEncodingBitRate(32_000)
            rec.setAudioChannels(1)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()

            mediaRecorder = rec
            audioFile = outFile
            directAudioActive = true
            recordedSec = 0
            heardSpeech = false
            listening = true
            partial = ""

            // Poll mic amplitude every 100ms to auto-send as soon as the driver finishes speaking
            audioTimerJob = scope.launch {
                val detector = VoiceSilenceDetector()
                var elapsedMs = 0L
                val maxMs = MAX_DIRECT_AUDIO_SEC * 1_000L
                // Prime baseline maxAmplitude read (first call always returns 0 on Android)
                runCatching { rec.maxAmplitude }
                while (directAudioActive && elapsedMs < maxMs) {
                    delay(SILENCE_POLL_MS)
                    if (!directAudioActive) return@launch
                    elapsedMs += SILENCE_POLL_MS
                    recordedSec = (elapsedMs / 1_000L).toInt()
                    val amp = runCatching { rec.maxAmplitude }.getOrDefault(0)
                    val decision = detector.onAmplitude(amp, SILENCE_POLL_MS)
                    heardSpeech = detector.hasHeardSpeech
                    when (decision) {
                        VoiceSilenceDetector.Decision.AUTO_SEND -> {
                            stopAndDeliverDirectAudio()
                            return@launch
                        }
                        VoiceSilenceDetector.Decision.NO_SPEECH_TIMEOUT -> {
                            releaseRecorderSilently()
                            latestOnError("ما سمعنا صوت واضح — اضغط وتكلّم مباشرة")
                            return@launch
                        }
                        VoiceSilenceDetector.Decision.CONTINUE -> Unit
                    }
                }
                if (directAudioActive) {
                    stopAndDeliverDirectAudio()
                }
            }
            true
        }.getOrElse { e ->
            Log.e(VOICE_TAG, "Direct MediaRecorder start failed", e)
            releaseRecorderSilently()
            false
        }
    }

    fun launchFallbackIntent() {
        runCatching {
            fallbackActivityLauncher.launch(buildSpeechIntent())
        }.onFailure {
            listening = false
            latestOnError("محرك البحث الصوتي غير متوفر على هذا الجهاز")
        }
    }

    fun cancelInternal() {
        releaseRecorderSilently()
        partial = ""
        listening = false
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun stopInternal() {
        if (directAudioActive) {
            stopAndDeliverDirectAudio()
            return
        }
        val captured = partial.trim()
        listening = false
        if (captured.isNotBlank()) {
            // Deliver already-captured speech immediately instead of discarding it!
            partial = ""
            runCatching { recognizer?.stopListening() }
            runCatching { recognizer?.destroy() }
            recognizer = null
            latestOnResult(captured)
        } else {
            // Call stopListening() WITHOUT cancel() so Android finalizes and fires onResults()
            runCatching { recognizer?.stopListening() }
        }
    }

    fun startSpeechRecognizerNow() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            if (!startDirectAudioRecording()) {
                launchFallbackIntent()
            }
            return
        }
        runCatching {
            recognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    listening = true
                    partial = ""
                }

                override fun onBeginningOfSpeech() {
                    listening = true
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    listening = false
                }

                override fun onError(error: Int) {
                    listening = false
                    val captured = partial.trim()
                    partial = ""
                    if (captured.isNotBlank()) {
                        latestOnResult(captured)
                        return
                    }
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            latestOnError("ما سمعنا صوت واضح — حاول مرة ثانية")
                        }
                        SpeechRecognizer.ERROR_AUDIO,
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            latestOnError("تأكد من السماح بالمايكروفون للتسجيل الصوتي")
                        }
                        else -> {
                            speechServiceBroken = true
                            if (!startDirectAudioRecording()) {
                                launchFallbackIntent()
                            }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    listening = false
                    val best = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        ?.ifBlank { partial.trim() }
                    partial = ""
                    if (!best.isNullOrBlank()) {
                        latestOnResult(best)
                    } else {
                        latestOnError("ما تم التعرف على الصوت — جرّب مرة ثانية")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val p = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!p.isNullOrBlank()) partial = p
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            recognizer = sr
            listening = true
            sr.startListening(buildSpeechIntent())
        }.onFailure {
            speechServiceBroken = true
            if (!startDirectAudioRecording()) {
                launchFallbackIntent()
            }
        }
    }

    fun startRecognitionNow() {
        if (listening) {
            stopInternal()
            return
        }
        val useDirect = latestOnAudio != null &&
            (preferDirectAudio || speechServiceBroken || !SpeechRecognizer.isRecognitionAvailable(context))
        if (useDirect) {
            if (!startDirectAudioRecording()) {
                startSpeechRecognizerNow()
            }
            return
        }
        startSpeechRecognizerNow()
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecognitionNow()
        } else {
            latestOnError("لاستخدام الصوت يرجى السماح بصلاحية المايكروفون")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseRecorderSilently()
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
    }

    return remember {
        VoiceSearchController(
            launchFn = {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPerm) {
                    startRecognitionNow()
                } else {
                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            stopFn = { stopInternal() },
            cancelFn = { cancelInternal() },
            isListening = { listening },
            partialText = { partial },
            isDirectAudio = { directAudioActive },
            recordingSeconds = { recordedSec },
            hasHeardSpeech = { heardSpeech }
        )
    }
}
