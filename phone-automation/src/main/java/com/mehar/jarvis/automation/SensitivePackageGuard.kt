package com.mehar.jarvis.automation

/**
 * Blocks accessibility automation on financial, credential, lockscreen and system-security
 * packages. Fails closed for blank/unknown package names.
 */
object SensitivePackageGuard {

    private val BLOCKED_EXACT = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.keyguard",
        "com.google.android.apps.authenticator2",
        "com.google.android.apps.authenticator",
        "com.microsoft.authenticator",
        "com.authy.authy",
        "com.bitwarden.mobile",
        "com.x8bit.bitwarden",
        "com.onepassword.android",
        "com.lastpass.lpandroid",
        "com.keepassdroid",
        "com.android.vending"
    )

    private val BLOCKED_KEYWORDS = listOf(
        "bank",
        "wallet",
        "password",
        "passmanager",
        "keepass",
        "bitwarden",
        "lastpass",
        "1password",
        "authenticator",
        "keyguard",
        "lockscreen",
        "paypal",
        "paytm",
        "phonepe",
        "gpay",
        "paisa",
        "upi",
        "binance",
        "coinbase",
        "metamask",
        "cred",
        "security",
        "twofactor",
        "2fa"
    )

    fun isSensitivePackage(packageName: String?, extraBlocked: Set<String> = emptySet()): Boolean {
        val clean = packageName?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty()) return true
        if (clean in BLOCKED_EXACT) return true
        if (extraBlocked.any { it.trim().equals(clean, ignoreCase = true) }) return true
        return BLOCKED_KEYWORDS.any { keyword -> clean.contains(keyword) }
    }

    fun isAllowedTarget(packageName: String?, extraBlocked: Set<String> = emptySet()): Boolean =
        !isSensitivePackage(packageName, extraBlocked)
}
