package com.mehar.jarvis.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAutomationPolicyTest {

    @Test
    fun blocksBankingPasswordLockscreenAndBlankPackages() {
        assertTrue(SensitivePackageGuard.isSensitivePackage("com.bank.app"))
        assertTrue(SensitivePackageGuard.isSensitivePackage("com.x8bit.bitwarden"))
        assertTrue(SensitivePackageGuard.isSensitivePackage("com.android.systemui"))
        assertTrue(SensitivePackageGuard.isSensitivePackage("com.android.keyguard"))
        assertTrue(SensitivePackageGuard.isSensitivePackage(""))
        assertTrue(SensitivePackageGuard.isSensitivePackage(null))
        assertTrue(SensitivePackageGuard.isSensitivePackage("com.example.app", setOf("com.example.app")))
    }

    @Test
    fun allowsOrdinaryMessagingAndBrowserPackages() {
        assertTrue(SensitivePackageGuard.isAllowedTarget("com.whatsapp"))
        assertTrue(SensitivePackageGuard.isAllowedTarget("com.android.chrome"))
        assertTrue(SensitivePackageGuard.isAllowedTarget("com.google.android.youtube"))
    }

    @Test
    fun communicationActionsAlwaysRequireConfirmation() {
        assertTrue(AutomationPolicy.evaluate(AutomationActionType.OPEN_DIALER).requiresConfirmation)
        assertTrue(AutomationPolicy.evaluate(AutomationActionType.COMPOSE_SMS).requiresConfirmation)
        assertTrue(AutomationPolicy.evaluate(AutomationActionType.SHARE_WHATSAPP_MESSAGE).requiresConfirmation)
        assertTrue(!AutomationPolicy.evaluate(AutomationActionType.OPEN_YOUTUBE_SEARCH).requiresConfirmation)
    }

    @Test
    fun protectedPackageLaunchIsDenied() {
        val decision = AutomationPolicy.evaluate(
            AutomationActionType.LAUNCH_APP,
            targetPackage = "com.bank.app"
        )
        assertTrue(!decision.allowed)
        assertTrue(decision.reason.contains("protected"))
    }

    @Test
    fun buildsSafeDialSmsAndWhatsAppUris() {
        assertEquals("tel:+923001234567", AutomationIntents.dialUri("+92 300-1234567").getOrThrow())
        assertEquals(
            "smsto:+923001234567?body=Hello%20world",
            AutomationIntents.smsComposeUri("+92 300 1234567", "Hello world").getOrThrow()
        )
        assertEquals(
            "https://wa.me/923001234567?text=Hi%20there",
            AutomationIntents.whatsAppMessageUrl("+92 300 1234567", "Hi there").getOrThrow()
        )
    }

    @Test
    fun rejectsMalformedPhoneAndCleartextUrls() {
        assertTrue(AutomationIntents.dialUri("").isFailure)
        assertTrue(AutomationIntents.dialUri("call me maybe").isFailure)
        assertTrue(AutomationIntents.dialUri("1".repeat(40)).isFailure)
        assertTrue(AutomationIntents.httpsUrl("http://example.com").isFailure)
        assertTrue(AutomationIntents.httpsUrl("https://user:pass@example.com").isFailure)
        assertTrue(AutomationIntents.httpsUrl("javascript:alert(1)").isFailure)
    }

    @Test
    fun buildsYouTubeUrlsWithValidatedVideoId() {
        assertEquals(
            "https://www.youtube.com/results?search_query=Quran%20recitation",
            AutomationIntents.youtubeSearchUrl("Quran  recitation").getOrThrow()
        )
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            AutomationIntents.youtubeWatchUrl("dQw4w9WgXcQ").getOrThrow()
        )
        assertTrue(AutomationIntents.youtubeWatchUrl("too-short").isFailure)
        assertTrue(AutomationIntents.youtubeWatchUrl("dQw4w9WgXcQ&autoplay=1").isFailure)
        assertTrue(AutomationIntents.youtubeSearchUrl("   ").isFailure)
    }

    @Test
    fun normalizesHttpsUrlWithoutCredentials() {
        assertEquals(
            "https://example.com/path?q=1",
            AutomationIntents.httpsUrl(" https://example.com/path?q=1 ").getOrThrow()
        )
    }
}
