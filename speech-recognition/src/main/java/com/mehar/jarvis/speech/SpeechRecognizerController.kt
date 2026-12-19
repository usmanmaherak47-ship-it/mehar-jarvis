package com.mehar.jarvis.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

sealed interface SpeechOutcome {
    data class Success(val text: String, val alternatives: List<String>) : SpeechOutcome
    data class Failure(val message: String, val code: Int? = null) : SpeechOutcome
}

/**
 * Push-to-talk speech-to-text using Android's SpeechRecognizer. This is not continuous
 * wake-word listening; the microphone is only active between [startListening] and a final
 * result/error/[cancel].
 */
class SpeechRecognizerController(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var activeCallback: ((SpeechOutcome) -> Unit)? = null
    private var partialCallback: ((String) -> Unit)? = null
    private var listeningStateCallback: ((Boolean) -> Unit)? = null

    val isAvailable: Boolean
        get() = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

    fun startListening(
        languageTag: String = Locale.getDefault().toLanguageTag(),
        onPartial: (String) -> Unit = {},
        onListeningChanged: (Boolean) -> Unit = {},
        onOutcome: (SpeechOutcome) -> Unit
    ) {
        if (!isAvailable) {
            onOutcome(SpeechOutcome.Failure("Speech recognition is not available on this device."))
            return
        }
        mainHandler.post {
            activeCallback = onOutcome
            partialCallback = onPartial
            listeningStateCallback = onListeningChanged
            val existing = recognizer ?: runCatching {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }.getOrNull()
            if (existing == null) {
                onOutcome(SpeechOutcome.Failure("Unable to create the speech recognizer."))
                return@post
            }
            recognizer = existing
            existing.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    listeningStateCallback?.invoke(true)
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    listeningStateCallback?.invoke(false)
                }

                override fun onError(error: Int) {
                    listeningStateCallback?.invoke(false)
                    activeCallback?.invoke(
                        SpeechOutcome.Failure(SpeechErrorMessages.describe(error), error)
                    )
                    activeCallback = null
                }

                override fun onResults(results: Bundle?) {
                    listeningStateCallback?.invoke(false)
                    val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    if (texts.isEmpty()) {
                        activeCallback?.invoke(SpeechOutcome.Failure("No speech was recognized."))
                    } else {
                        activeCallback?.invoke(SpeechOutcome.Success(texts.first(), texts))
                    }
                    activeCallback = null
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) partialCallback?.invoke(partial)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            runCatching { existing.startListening(intent) }
                .onFailure { error ->
                    listeningStateCallback?.invoke(false)
                    onOutcome(SpeechOutcome.Failure("Could not start listening: ${error.message ?: "unknown error"}"))
                    activeCallback = null
                }
        }
    }

    fun stopListening() {
        mainHandler.post { runCatching { recognizer?.stopListening() } }
    }

    fun cancel() {
        mainHandler.post {
            runCatching { recognizer?.cancel() }
            activeCallback = null
            partialCallback = null
            listeningStateCallback?.invoke(false)
        }
    }

    fun destroy() {
        mainHandler.post {
            activeCallback = null
            partialCallback = null
            listeningStateCallback = null
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
    }
}

/** Pure mapping from Android SpeechRecognizer error codes to user-facing messages. */
object SpeechErrorMessages {
    fun describe(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout during speech recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "No matching speech was recognized."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy; try again."
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech was detected."
        else -> "Speech recognition failed (code $error)."
    }
}
