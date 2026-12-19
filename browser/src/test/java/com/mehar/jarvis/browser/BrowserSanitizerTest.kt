package com.mehar.jarvis.browser

import com.mehar.jarvis.core.security.InMemorySecureKeyStore
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSanitizerTest {

    @Test
    fun rejectsUnsafeSchemesAndCleartextHttp() {
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("file:///etc/hosts").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("javascript:alert(1)").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("content://com.example/secret").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("data:text/html,<h1>x</h1>").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("intent://scan/#Intent;scheme=zxing;end").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("http://example.com").isFailure)
    }

    @Test
    fun acceptsHttpsAndUpgradesBareHosts() {
        assertEquals(
            "https://example.com/path?q=1",
            BrowserUrlPolicy.normalizeAndValidateUrl("https://example.com/path?q=1").getOrThrow()
        )
        assertEquals(
            "https://example.com/page",
            BrowserUrlPolicy.normalizeAndValidateUrl("example.com/page").getOrThrow()
        )
        assertEquals(BrowserUrlPolicy.HOME_URL, BrowserUrlPolicy.normalizeAndValidateUrl("   ").getOrThrow())
    }

    @Test
    fun turnsPlainTextIntoHttpsSearch() {
        val result = BrowserUrlPolicy.normalizeAndValidateUrl("mehar jarvis ai").getOrThrow()
        assertTrue(result.startsWith("https://www.google.com/search?q="))
        assertTrue(result.contains("mehar%20jarvis%20ai"))
    }

    @Test
    fun blocksCredentialsLocalhostAndPrivateNetworkHosts() {
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("https://user:pass@example.com").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("https://localhost:8443/").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("https://192.168.1.10/").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("https://127.0.0.1/").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("https://10.0.0.5/").isFailure)
        assertTrue(BrowserUrlPolicy.normalizeAndValidateUrl("https://[::1]/").isFailure)
        assertFalse(BrowserUrlPolicy.isAllowedHttpsUrl("http://example.com"))
        assertTrue(BrowserUrlPolicy.isAllowedHttpsUrl("https://example.com"))
    }

    @Test
    fun youtubeLayoutModeMatchesWatchAndShortsRules() {
        assertEquals(
            YouTubeLayoutMode.VIDEO_16_9,
            YouTubeUrlPolicy.layoutModeFor("https://www.youtube.com/watch?v=abc123")
        )
        assertEquals(
            YouTubeLayoutMode.VIDEO_16_9,
            YouTubeUrlPolicy.layoutModeFor("https://youtu.be/abc123")
        )
        assertEquals(
            YouTubeLayoutMode.VIDEO_16_9,
            YouTubeUrlPolicy.layoutModeFor("https://www.youtube.com/embed/abc123")
        )
        assertEquals(
            YouTubeLayoutMode.SHORTS_9_16,
            YouTubeUrlPolicy.layoutModeFor("https://m.youtube.com/shorts/xyz789")
        )
        assertEquals(
            YouTubeLayoutMode.NONE,
            YouTubeUrlPolicy.layoutModeFor("https://www.youtube.com/")
        )
        assertEquals(
            YouTubeLayoutMode.NONE,
            YouTubeUrlPolicy.layoutModeFor("https://example.com/shorts/xyz789")
        )
        assertEquals(
            YouTubeLayoutMode.NONE,
            YouTubeUrlPolicy.layoutModeFor("http://www.youtube.com/watch?v=abc123")
        )
    }
}

class BrowserPreferencesTest {

    @Test
    fun defaultQuickTabsLoadedWhenStoreIsEmpty() {
        val prefs = BrowserPreferences(InMemorySecureKeyStore())
        val tabs = prefs.loadQuickTabs()
        assertEquals(BrowserPreferences.DEFAULT_QUICK_TABS, tabs)
        assertTrue(prefs.loadBookmarks().isEmpty())
    }

    @Test
    fun customTabsAndBookmarksRoundTripAndRejectUnsafeUrls() {
        val backing = InMemorySecureKeyStore()
        val prefs = BrowserPreferences(backing)

        val tabs = listOf(
            BrowserQuickTab("Home", "https://www.google.com"),
            BrowserQuickTab("Docs", "https://example.com/docs"),
            BrowserQuickTab("Bad", "javascript:alert(1)"),
            BrowserQuickTab("Dup", "https://example.com/docs")
        )
        assertTrue(prefs.saveQuickTabs(tabs))
        assertEquals(listOf("Home", "Docs"), prefs.loadQuickTabs().map { it.title })

        val bookmarks = listOf(
            BrowserBookmark("Example", "https://example.com/"),
            BrowserBookmark("Bad", "http://example.com/")
        )
        assertTrue(prefs.saveBookmarks(bookmarks))
        assertEquals(listOf("Example"), BrowserPreferences(backing).loadBookmarks().map { it.title })
    }

    @Test
    fun corruptPersistedEntriesAreSkipped() {
        val backing = InMemorySecureKeyStore()
        backing.putString(
            BrowserPreferences.KEY_BOOKMARKS,
            "bad-line\nnot-base64|also-bad\n" +
                "${Base64.getUrlEncoder().withoutPadding().encodeToString("Example".toByteArray())}|" +
                "${Base64.getUrlEncoder().withoutPadding().encodeToString("https://example.com/".toByteArray())}"
        )
        val prefs = BrowserPreferences(backing)
        val bookmarks = prefs.loadBookmarks()
        assertEquals(1, bookmarks.size)
        assertEquals("Example", bookmarks.single().title)
        assertEquals("https://example.com/", bookmarks.single().url)
        assertEquals(listOf("Home", "YouTube", "ChatGPT"), prefs.loadQuickTabs().map { it.title })
    }
}
