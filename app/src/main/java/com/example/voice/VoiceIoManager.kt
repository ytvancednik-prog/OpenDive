package com.example.voice

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.VoicePreset
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceIoManager"

class VoiceIoManager(
    private val context: Context,
    private val onRmsChanged: (Float) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val onRequestSystemVoiceDialog: () -> Unit = {},
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activityRef: WeakReference<Activity>? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var currentPreset: VoicePreset = VoicePreset.AOEDE
    private var isListening = false

    init {
        initTts()
    }

    fun attachActivity(activity: Activity?) {
        activityRef = activity?.let { WeakReference(it) }
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                try {
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.language = Locale.getDefault()
                        applyPreset(currentPreset)
                        isTtsReady = true
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) {}
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {}
                        })
                    } else {
                        Log.w(TAG, "TTS initialization returned status $status")
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "TTS setup error", t)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to initialize TTS", t)
        }
    }

    fun applyPreset(preset: VoicePreset) {
        currentPreset = preset
        try {
            tts?.setPitch(preset.pitch)
            tts?.setSpeechRate(preset.rate)
        } catch (_: Throwable) {
        }
    }

    fun speak(text: String, enabled: Boolean) {
        if (!enabled || !isTtsReady || text.isBlank()) return
        mainHandler.post {
            try {
                tts?.setPitch(currentPreset.pitch)
                tts?.setSpeechRate(currentPreset.rate)
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
            } catch (t: Throwable) {
                Log.e(TAG, "TTS speak failed", t)
            }
        }
    }

    /** Instant barge-in cancellation when user speaks or types. */
    fun stopSpeaking() {
        mainHandler.post {
            try {
                if (tts?.isSpeaking == true) {
                    tts?.stop()
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun startListening() {
        mainHandler.post {
            try {
                stopSpeaking()
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPermission) {
                    onListeningStateChanged(false)
                    onError("Microphone permission required.")
                    return@post
                }

                // Prefer active Activity context on OEM ROMs where background/applicationContext binding crashes.
                val activeActivity = activityRef?.get()?.takeUnless { it.isFinishing || it.isDestroyed }
                val recognizerContext: Context = activeActivity ?: context.applicationContext

                val isAvailable = try {
                    SpeechRecognizer.isRecognitionAvailable(recognizerContext)
                } catch (t: Throwable) {
                    Log.w(TAG, "isRecognitionAvailable threw", t)
                    false
                }

                if (!isAvailable) {
                    Log.w(TAG, "Inline SpeechRecognizer unavailable; requesting system voice dialog fallback.")
                    onListeningStateChanged(false)
                    onRequestSystemVoiceDialog()
                    return@post
                }

                destroyRecognizerLocked()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(recognizerContext)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListening = true
                        onListeningStateChanged(true)
                    }

                    override fun onBeginningOfSpeech() {
                        stopSpeaking()
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        onRmsChanged(normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        onRmsChanged(0f)
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        onListeningStateChanged(false)
                        onRmsChanged(0f)
                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Unit

                            SpeechRecognizer.ERROR_CLIENT,
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            SpeechRecognizer.ERROR_SERVER -> {
                                Log.w(TAG, "Inline SpeechRecognizer error=$error; offering system fallback.")
                                onRequestSystemVoiceDialog()
                            }

                            SpeechRecognizer.ERROR_AUDIO -> onError("Audio recording error. Check if another app uses mic.")
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> onError("Microphone permission required.")
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> onError("Network needed for voice recognition.")

                            else -> onError("Voice paused (code $error). Try typing or tap Mic again.")
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        onListeningStateChanged(false)
                        onRmsChanged(0f)
                        val text = try {
                            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                .orEmpty()
                                .trim()
                        } catch (_: Throwable) {
                            ""
                        }
                        if (text.isNotEmpty()) {
                            onFinalTranscript(text)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = try {
                            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                .orEmpty()
                        } catch (_: Throwable) {
                            ""
                        }
                        if (text.isNotEmpty()) {
                            onPartialTranscript(text)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }
                isListening = true
                onListeningStateChanged(true)
                recognizer.startListening(intent)
            } catch (t: Throwable) {
                Log.e(TAG, "Safe-caught SpeechRecognizer crash; trying system fallback", t)
                destroyRecognizerLocked()
                isListening = false
                onListeningStateChanged(false)
                onRmsChanged(0f)
                onRequestSystemVoiceDialog()
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Throwable) {
            }
            destroyRecognizerLocked()
            isListening = false
            onListeningStateChanged(false)
            onRmsChanged(0f)
        }
    }

    private fun destroyRecognizerLocked() {
        try {
            speechRecognizer?.cancel()
        } catch (_: Throwable) {
        }
        try {
            speechRecognizer?.destroy()
        } catch (_: Throwable) {
        }
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            destroyRecognizerLocked()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Throwable) {
            }
            tts = null
            isTtsReady = false
            activityRef = null
        }
    }
}
