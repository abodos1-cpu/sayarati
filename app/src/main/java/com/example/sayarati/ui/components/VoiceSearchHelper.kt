package com.example.sayarati.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

@Stable
class VoiceSearchController(
    private val launchFn: () -> Unit,
    private val stopFn: () -> Unit,
    val isListening: () -> Boolean,
    val partialText: () -> String
) {
    fun start() = launchFn()
    fun stop() = stopFn()
}

/**
 * Reusable Arabic Voice Search controller with runtime RECORD_AUDIO permission handling,
 * inline on-device SpeechRecognizer (ar-SA) with live partial text, and graceful fallback
 * to system RecognizerIntent activity on devices without background recognition service.
 */
@Composable
fun rememberVoiceSearchController(
    onResult: (String) -> Unit,
    onError: (String) -> Unit
): VoiceSearchController {
    val context = LocalContext.current
    val latestOnResult by rememberUpdatedState(onResult)
    val latestOnError by rememberUpdatedState(onError)

    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun buildSpeechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث باسم المكان أو المطعم أو الكوفي…")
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

    fun launchFallbackIntent() {
        runCatching {
            fallbackActivityLauncher.launch(buildSpeechIntent())
        }.onFailure {
            listening = false
            latestOnError("محرك البحث الصوتي غير متوفر على هذا الجهاز")
        }
    }

    fun stopInternal() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
        listening = false
        partial = ""
    }

    fun startRecognitionNow() {
        if (listening) {
            stopInternal()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            launchFallbackIntent()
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
                    partial = ""
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> latestOnError("ما سمعنا صوت واضح — حاول مرة ثانية")
                        SpeechRecognizer.ERROR_AUDIO,
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> latestOnError("تأكد من السماح بالمايكروفون للبحث الصوتي")
                        else -> launchFallbackIntent()
                    }
                }

                override fun onResults(results: Bundle?) {
                    listening = false
                    val best = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    partial = ""
                    if (!best.isNullOrBlank()) {
                        latestOnResult(best)
                    } else {
                        latestOnError("ما تم التعرف على المكان — جرب مرة ثانية")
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
            launchFallbackIntent()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecognitionNow()
        } else {
            latestOnError("للبحث بالصوت يرجى السماح بصلاحية المايكروفون")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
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
            isListening = { listening },
            partialText = { partial }
        )
    }
}
