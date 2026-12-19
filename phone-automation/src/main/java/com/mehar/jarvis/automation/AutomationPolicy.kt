package com.mehar.jarvis.automation

enum class AutomationActionType {
    LAUNCH_APP,
    OPEN_DIALER,
    COMPOSE_SMS,
    SHARE_WHATSAPP_MESSAGE,
    OPEN_YOUTUBE_SEARCH,
    OPEN_YOUTUBE_WATCH,
    OPEN_HTTPS_URL
}

data class AutomationPolicyDecision(
    val allowed: Boolean,
    val requiresConfirmation: Boolean,
    val reason: String
)

/**
 * Central policy for user-initiated phone automation. Outbound communication is always
 * confirmation-gated, sensitive packages are never automated, and nothing is sent in the
 * background without an explicit Owner action.
 */
object AutomationPolicy {

    fun evaluate(
        action: AutomationActionType,
        targetPackage: String = "",
        extraBlockedPackages: Set<String> = emptySet()
    ): AutomationPolicyDecision {
        if (action == AutomationActionType.LAUNCH_APP &&
            SensitivePackageGuard.isSensitivePackage(targetPackage, extraBlockedPackages)
        ) {
            return AutomationPolicyDecision(
                allowed = false,
                requiresConfirmation = false,
                reason = "This package is protected by SensitivePackageGuard and cannot be automated."
            )
        }
        val requiresConfirmation = when (action) {
            AutomationActionType.OPEN_DIALER,
            AutomationActionType.COMPOSE_SMS,
            AutomationActionType.SHARE_WHATSAPP_MESSAGE -> true
            else -> false
        }
        val reason = if (requiresConfirmation) {
            "Owner confirmation is required before any call, SMS or WhatsApp action."
        } else {
            "User-initiated action allowed."
        }
        return AutomationPolicyDecision(
            allowed = true,
            requiresConfirmation = requiresConfirmation,
            reason = reason
        )
    }
}
