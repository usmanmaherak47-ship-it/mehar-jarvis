package com.mehar.jarvis.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mehar.jarvis.ai.gemini.GeminiApiClient
import com.mehar.jarvis.ai.gemini.MeharPromptBuilder
import com.mehar.jarvis.core.DeviceTelemetryProvider
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.core.security.OwnerSessionManagerProvider
import com.mehar.jarvis.core.security.PinUnlockResult
import com.mehar.jarvis.core.security.SecureKeyStoreProvider
import com.mehar.jarvis.core.security.changeOwnerPinOffMain
import com.mehar.jarvis.core.security.configureOwnerPinOffMain
import com.mehar.jarvis.core.security.tryUnlockWithPinOffMain
import com.mehar.jarvis.integrations.ActivityLogStore
import com.mehar.jarvis.integrations.IntegrationKeyStore
import com.mehar.jarvis.memory.OwnerMemoryProvider
import com.mehar.jarvis.settings.AssistantPersona
import com.mehar.jarvis.settings.SettingsState
import com.mehar.jarvis.settings.SettingsStore
import com.mehar.jarvis.speech.SpeechOutcome
import com.mehar.jarvis.speech.SpeechRecognizerController
import com.mehar.jarvis.voice.VoiceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    // One central Owner identity/session shared with Settings and (later) Owner Memory.
    val ownerSessionManager: OwnerSessionManager = OwnerSessionManagerProvider.get(application)

    private val secureKeyStore = SecureKeyStoreProvider.get(application)
    private val integrationKeyStore = IntegrationKeyStore(secureKeyStore)
    private val activityLogStore = ActivityLogStore(secureKeyStore)
    private val settingsStore = SettingsStore(secureKeyStore)
    private val geminiClient = GeminiApiClient()
    private val voiceEngine = VoiceEngine(application)
    private val speechController = SpeechRecognizerController(application)
    private var speechListening = false

    private val _uiState = MutableStateFlow(
        DashboardUiState(
            isApiConfigured = integrationKeyStore.hasGeminiApiKey(),
            isOwnerLockConfigured = ownerSessionManager.isOwnerLockConfigured.value,
            ownerLockoutRemainingMillis = ownerSessionManager.lockoutRemainingMillis.value,
            notifications = buildNotifications()
        )
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        startTelemetryPolling()
        observeOwnerSession()
        initializeVoiceEngine()
    }

    private fun initializeVoiceEngine() {
        voiceEngine.setOnSpeakingChangedListener { speaking ->
            _uiState.update { state ->
                val nextOrb = when {
                    speaking -> OrbState.SPEAKING
                    state.orbState == OrbState.SPEAKING -> OrbState.IDLE
                    else -> state.orbState
                }
                state.copy(orbState = nextOrb)
            }
        }
        voiceEngine.initialize { ready ->
            _uiState.update { it.copy(isVoiceEngineAttached = ready) }
        }
    }

    private fun startTelemetryPolling() {
        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val telemetry = DeviceTelemetryProvider.read(getApplication())
                _uiState.update {
                    it.copy(
                        ramUsagePercent = telemetry.ramUsagePercent,
                        isNetworkOnline = telemetry.isNetworkOnline,
                        networkLabel = telemetry.networkLabel
                    )
                }
                delay(3000L)
            }
        }
    }

    private fun observeOwnerSession() {
        viewModelScope.launch {
            combine(
                ownerSessionManager.isAuthenticated,
                ownerSessionManager.isOwnerLockConfigured,
                ownerSessionManager.lockoutRemainingMillis
            ) { authenticated, configured, lockoutMillis ->
                Triple(authenticated, configured, lockoutMillis)
            }.collect { (authenticated, configured, lockoutMillis) ->
                _uiState.update {
                    it.copy(
                        isOwnerAuthenticated = authenticated,
                        isOwnerLockConfigured = configured,
                        ownerLockoutRemainingMillis = lockoutMillis
                    )
                }
            }
        }
    }

    /**
     * Re-reads persisted integration configuration and activity history when navigating.
     * No network call is implied: a saved API key is not presented as a verified connection.
     */
    private fun refreshPersistedState() {
        _uiState.update {
            it.copy(
                isApiConfigured = integrationKeyStore.hasGeminiApiKey(),
                notifications = buildNotifications()
            )
        }
    }

    private fun buildNotifications(): List<DashboardNotification> {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        val stored = activityLogStore.entries().takeLast(12).mapIndexed { index, entry ->
            DashboardNotification(
                id = "activity-$index-${entry.timestampMillis}",
                title = "Activity History",
                detail = entry.message,
                timestampLabel = formatter.format(Date(entry.timestampMillis))
            )
        }
        if (stored.isNotEmpty()) return stored.reversed()

        return listOf(
            DashboardNotification(
                id = "phase6-ai-ready",
                title = "Local AI Core Ready",
                detail = "Owner Session, encrypted Owner Memory and Gemini REST are wired. Add a Gemini API key in Integrations to chat.",
                timestampLabel = "Now"
            )
        )
    }

    fun navigateTo(route: DashboardRoute) {
        refreshPersistedState()
        _uiState.update { it.copy(currentRoute = route, statusNotice = null) }
    }

    fun updatePromptText(text: String) {
        _uiState.update { it.copy(promptText = text) }
    }

    fun submitPrompt() {
        val clean = _uiState.value.promptText.trim()
        if (clean.isEmpty()) return
        if (_uiState.value.isGeneratingReply) return
        val apiKey = integrationKeyStore.getGeminiApiKey()?.trim().orEmpty()
        if (apiKey.isEmpty()) {
            _uiState.update {
                it.copy(
                    orbState = OrbState.DISCONNECTED,
                    statusNotice = "Gemini API key is not configured. Add it in Integrations first."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                promptText = "",
                orbState = OrbState.PROCESSING,
                isGeneratingReply = true,
                statusNotice = null
            )
        }
        viewModelScope.launch {
            val (settings, memoryContext) = withContext(Dispatchers.IO) {
                val loaded = runCatching { settingsStore.load() }.getOrDefault(SettingsState())
                val context = if (ownerSessionManager.isAuthenticated.value) {
                    runCatching {
                        OwnerMemoryProvider.getStoreOrNull(getApplication<Application>(), ownerSessionManager)
                            ?.buildPromptContext(clean)
                    }.getOrNull().orEmpty()
                } else {
                    ""
                }
                loaded to context
            }
            val instruction = MeharPromptBuilder.build(
                personaInstruction = personaInstruction(settings),
                ownerName = settings.ownerName,
                memoryContext = memoryContext
            )
            val result = geminiClient.generateTextReply(
                apiKey = apiKey,
                prompt = clean,
                systemInstruction = instruction
            )
            result.fold(
                onSuccess = { reply ->
                    activityLogStore.append("Gemini reply received (${reply.length} chars).")
                    val spoken = voiceEngine.speak(reply)
                    _uiState.update {
                        it.copy(
                            isGeneratingReply = false,
                            assistantReply = reply,
                            orbState = OrbState.IDLE,
                            statusNotice = if (spoken.isFailure) {
                                "Reply received. Text-to-speech unavailable: " +
                                    (spoken.exceptionOrNull()?.message ?: "not ready")
                            } else {
                                null
                            },
                            notifications = buildNotifications()
                        )
                    }
                },
                onFailure = { error ->
                    val message = error.message ?: "Gemini request failed."
                    activityLogStore.append("Gemini request failed: ${message.take(180)}")
                    _uiState.update {
                        it.copy(
                            isGeneratingReply = false,
                            orbState = OrbState.ERROR,
                            statusNotice = message,
                            notifications = buildNotifications()
                        )
                    }
                }
            )
        }
    }

    private fun personaInstruction(settings: SettingsState): String {
        val base = when (settings.assistantPersona) {
            AssistantPersona.WARM -> "Use a warm, supportive and encouraging tone."
            AssistantPersona.CONCISE -> "Be concise and direct; prefer short, actionable answers."
            AssistantPersona.PROFESSIONAL -> "Use a professional, precise and structured tone."
        }
        val custom = settings.customPersonaNote.trim()
        return if (custom.isEmpty()) base else "$base Owner's custom persona note: $custom"
    }

    /** Called when the Android microphone runtime permission was denied. */
    fun notifyMicrophonePermissionDenied() {
        _uiState.update {
            it.copy(
                orbState = OrbState.IDLE,
                statusNotice = "Microphone permission is required for voice input. Grant it in Integrations or Android settings."
            )
        }
    }

    fun toggleVoiceInput() {
        if (speechListening) {
            speechController.stopListening()
            return
        }
        if (_uiState.value.isGeneratingReply) {
            _uiState.update { it.copy(statusNotice = "Please wait for the current reply to finish.") }
            return
        }
        if (!speechController.isAvailable) {
            _uiState.update {
                it.copy(
                    orbState = OrbState.DISCONNECTED,
                    statusNotice = "Speech recognition is not available on this device."
                )
            }
            return
        }
        speechListening = true
        _uiState.update { it.copy(orbState = OrbState.LISTENING, statusNotice = null) }
        speechController.startListening(
            onPartial = { partial ->
                _uiState.update { it.copy(promptText = partial) }
            },
            onListeningChanged = { listening ->
                speechListening = listening
                if (!listening && _uiState.value.orbState == OrbState.LISTENING) {
                    _uiState.update { it.copy(orbState = OrbState.IDLE) }
                }
            },
            onOutcome = { outcome ->
                speechListening = false
                when (outcome) {
                    is SpeechOutcome.Success -> {
                        _uiState.update {
                            it.copy(promptText = outcome.text, orbState = OrbState.IDLE)
                        }
                        submitPrompt()
                    }
                    is SpeechOutcome.Failure -> {
                        _uiState.update {
                            it.copy(orbState = OrbState.IDLE, statusNotice = outcome.message)
                        }
                    }
                }
            }
        )
    }

    override fun onCleared() {
        super.onCleared()
        speechController.cancel()
        speechController.destroy()
        voiceEngine.shutdown()
    }

    fun dismissStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    suspend fun unlockOwnerSession(pin: String): PinUnlockResult =
        ownerSessionManager.tryUnlockWithPinOffMain(pin)

    suspend fun configureOwnerPin(pin: String, confirmPin: String): Result<Unit> =
        ownerSessionManager.configureOwnerPinOffMain(pin, confirmPin)

    suspend fun changeOwnerPin(
        currentPin: String,
        newPin: String,
        confirmNewPin: String
    ): Result<Unit> = ownerSessionManager.changeOwnerPinOffMain(currentPin, newPin, confirmNewPin)

    fun lockOwnerSession() {
        ownerSessionManager.lock()
    }
}
