package com.mehar.jarvis.automation

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Real Android intent launcher for explicit user-initiated actions. Uses only safe, visible
 * system intents: no direct calls, no background SMS sending, no hidden automation. Every
 * method fails closed with a Result error instead of claiming success.
 */
class PhoneAutomationLauncher(context: Context) {

    private val appContext = context.applicationContext

    fun launchApp(
        packageName: String,
        extraBlockedPackages: Set<String> = emptySet()
    ): Result<Unit> = runCatching {
        val clean = packageName.trim()
        require(clean.isNotEmpty()) { "Package name is required." }
        check(SensitivePackageGuard.isAllowedTarget(clean, extraBlockedPackages)) {
            "This app is protected and cannot be launched by automation."
        }
        val intent = appContext.packageManager.getLaunchIntentForPackage(clean)
            ?: error("App is not installed or has no launchable activity.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    fun openDialer(phone: String): Result<Unit> =
        launchUri(Intent.ACTION_DIAL, AutomationIntents.dialUri(phone))

    fun openSmsCompose(phone: String, body: String): Result<Unit> =
        launchUri(Intent.ACTION_SENDTO, AutomationIntents.smsComposeUri(phone, body))

    fun openYouTubeSearch(query: String): Result<Unit> =
        launchUri(Intent.ACTION_VIEW, AutomationIntents.youtubeSearchUrl(query))

    fun openYouTubeWatch(videoId: String): Result<Unit> =
        launchUri(Intent.ACTION_VIEW, AutomationIntents.youtubeWatchUrl(videoId))

    fun openHttpsUrl(url: String): Result<Unit> =
        launchUri(Intent.ACTION_VIEW, AutomationIntents.httpsUrl(url))

    /**
     * Converts validation failures into Result.failure too (never throws at the call site),
     * and only launches after the safe URI has been built successfully.
     */
    private fun launchUri(action: String, uriResult: Result<String>): Result<Unit> =
        uriResult.mapCatching { uri ->
            val intent = Intent(action, Uri.parse(uri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }
}
