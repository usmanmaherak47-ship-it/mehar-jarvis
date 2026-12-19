package com.mehar.jarvis.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android TextToSpeech wrapper with explicit readiness tracking, honest failure results,
 * and no silent success claims. All methods may be called from the main thread.
 */
class VoiceEngine(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ready = AtomicBoolean(false)
    private var tts: TextToSpeech? = null
    private var onReadyCallback: ((Boolean) -> Unit)? = null
    private var onSpeakingChanged: ((Boolean) -> Unit)? = null

    val isReady: Boolean get() = ready.get()

    fun initialize(onReady: (Boolean) -> Unit) {
        if (ready.get() && tts != null) {
            onReady(true)
            return
        }
        onReadyCallback = onReady
        tts?.shutdown()
        ready.set(false)
        tts = TextToSpeech(appContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            val engine = tts
            if (ok && engine != null) {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                val languageResult = engine.setLanguage(Locale.US)
                if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                    languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    engine.setLanguage(Locale.getDefault())
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { onSpeakingChanged?.invoke(true) }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onSpeakingChanged?.invoke(false) }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onSpeakingChanged?.invoke(false) }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post { onSpeakingChanged?.invoke(false) }
                    }
                })
            }
            ready.set(ok)
            mainHandler.post { onReadyCallback?.invoke(ok) }
        }
    }

    fun setOnSpeakingChangedListener(listener: ((Boolean) -> Unit)?) {
        onSpeakingChanged = listener
    }

    fun speak(rawText: String, flushQueue: Boolean = true): Result<String> {
        val engine = tts
        if (!ready.get() || engine == null) {
            return Result.failure(IllegalStateException("Text-to-speech engine is not ready yet."))
        }
        val text = VoiceTextNormalizer.forSpeech(rawText)
        if (text.isEmpty()) {
            return Result.failure(IllegalArgumentException("Nothing to speak."))
        }
        val utteranceId = UUID.randomUUID().toString()
        val mode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val result = engine.speak(text, mode, null, utteranceId)
        return if (result == TextToSpeech.SUCCESS) {
            Result.success(utteranceId)
        } else {
            Result.failure(IllegalStateException("Text-to-speech engine rejected the request."))
        }
    }

    fun stop() {
        runCatching { tts?.stop() }
        onSpeakingChanged?.invoke(false)
    }

    fun shutdown() {
        ready.set(false)
        onReadyCallback = null
        onSpeakingChanged = null
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
    }
}

/** Pure helper to prepare text for speech synthesis. */
object VoiceTextNormalizer {
    const val MAX_SPEAK_CHARS = 4_000

    fun forSpeech(raw: String): String =
        raw.replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_SPEAK_CHARS)
}

/** Reports connected audio output routes for honest headset support messaging. */
object AudioRouteInspector {
    fun connectedOutputLabels(context: Context): List<String> {
        val manager = context.applicationContext
            .getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return emptyList()
        return runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .mapNotNull { device -> labelFor(device) }
                .distinct()
        }.getOrDefault(emptyList())
    }

    fun hasHeadsetConnected(context: Context): Boolean =
        connectedOutputLabels(context).any { it.contains("Headset", ignoreCase = true) || it.contains("Bluetooth", ignoreCase = true) }

    private fun labelFor(device: AudioDeviceInfo): String? = when (device.type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth Audio"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Headset"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Phone Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Phone Earpiece"
        else -> null
    }
}
