package com.mehar.jarvis.dashboard

enum class OrbState(val jsState: String, val displayLabel: String) {
    IDLE("idle", "Idle"),
    LISTENING("listening", "Listening"),
    PROCESSING("thinking", "Processing"),
    SPEAKING("speaking", "Speaking"),
    ERROR("idle", "Error"),
    DISCONNECTED("idle", "Disconnected")
}

data class DashboardNotification(
    val id: String,
    val title: String,
    val detail: String,
    val timestampLabel: String,
    val isAlert: Boolean = false
)

data class DashboardUiState(
    val currentRoute: DashboardRoute = DashboardRoute.DASHBOARD,
    val appVersion: String = "9.0.0",
    val ramUsagePercent: Int = 0,
    val isNetworkOnline: Boolean = false,
    val networkLabel: String = "Checking…",
    val isApiConfigured: Boolean = false,
    val isVoiceEngineAttached: Boolean = false,
    val isOwnerAuthenticated: Boolean = false,
    val isOwnerLockConfigured: Boolean = false,
    val ownerLockoutRemainingMillis: Long = 0L,
    val orbState: OrbState = OrbState.DISCONNECTED,
    val audioLevel: Float = 0f,
    val promptText: String = "",
    val assistantReply: String = "",
    val isGeneratingReply: Boolean = false,
    val statusNotice: String? = null,
    val notifications: List<DashboardNotification> = emptyList()
)
