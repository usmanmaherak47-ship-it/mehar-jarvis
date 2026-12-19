package com.mehar.jarvis.browser

import com.mehar.jarvis.core.security.SecureKeyStore
import java.net.URI
import java.util.Base64

data class BrowserQuickTab(
    val title: String,
    val url: String
)

data class BrowserBookmark(
    val title: String,
    val url: String
)

/**
 * Pure encoding helper for persisted tabs/bookmarks (Base64 URL-safe fields separated by '|',
 * one entry per line). Corrupt lines are ignored rather than crashing the browser.
 */
object BrowserEntryCodec {
    fun encode(entries: List<Pair<String, String>>): String =
        entries.joinToString("\n") { (title, url) ->
            "${encodeField(title)}|${encodeField(url)}"
        }

    fun decode(raw: String?): List<Pair<String, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val separator = line.indexOf('|')
            if (separator <= 0 || separator >= line.lastIndex) return@mapNotNull null
            val title = decodeField(line.substring(0, separator)) ?: return@mapNotNull null
            val url = decodeField(line.substring(separator + 1)) ?: return@mapNotNull null
            if (title.isBlank() || url.isBlank()) return@mapNotNull null
            title to url
        }.toList()
    }

    private fun encodeField(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeField(value: String): String? = runCatching {
        String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
    }.getOrNull()
}

/**
 * Persistent browser quick tabs and bookmarks backed by [SecureKeyStore].
 */
class BrowserPreferences(private val store: SecureKeyStore) {

    fun loadQuickTabs(): List<BrowserQuickTab> {
        val decoded = BrowserEntryCodec.decode(read(KEY_QUICK_TABS))
        val tabs = decoded.map { (title, url) -> BrowserQuickTab(title, url) }
            .filter { SafeWebViewConfig.normalizeAndValidateUrl(it.url).isSuccess }
            .distinctBy { it.url }
            .take(MAX_QUICK_TABS)
        return tabs.ifEmpty { DEFAULT_QUICK_TABS }
    }

    fun saveQuickTabs(tabs: List<BrowserQuickTab>): Boolean {
        val clean = tabs.filter { SafeWebViewConfig.normalizeAndValidateUrl(it.url).isSuccess }
            .map { BrowserQuickTab(it.title.trim().take(60).ifEmpty { "Site" }, it.url.trim()) }
            .distinctBy { it.url }
            .take(MAX_QUICK_TABS)
        return write(KEY_QUICK_TABS, BrowserEntryCodec.encode(clean.map { it.title to it.url }))
    }

    fun loadBookmarks(): List<BrowserBookmark> {
        return BrowserEntryCodec.decode(read(KEY_BOOKMARKS))
            .map { (title, url) -> BrowserBookmark(title, url) }
            .filter { SafeWebViewConfig.normalizeAndValidateUrl(it.url).isSuccess }
            .distinctBy { it.url }
            .take(MAX_BOOKMARKS)
    }

    fun saveBookmarks(bookmarks: List<BrowserBookmark>): Boolean {
        val clean = bookmarks.filter { SafeWebViewConfig.normalizeAndValidateUrl(it.url).isSuccess }
            .map { BrowserBookmark(it.title.trim().take(80).ifEmpty { "Bookmark" }, it.url.trim()) }
            .distinctBy { it.url }
            .take(MAX_BOOKMARKS)
        return write(KEY_BOOKMARKS, BrowserEntryCodec.encode(clean.map { it.title to it.url }))
    }

    private fun read(key: String): String? = runCatching { store.getString(key) }.getOrNull()

    private fun write(key: String, value: String): Boolean {
        val written = runCatching { store.putString(key, value) }.getOrDefault(false)
        return written && read(key) == value
    }

    companion object {
        const val KEY_QUICK_TABS = "browser_quick_tabs_v1"
        const val KEY_BOOKMARKS = "browser_bookmarks_v1"
        const val MAX_QUICK_TABS = 12
        const val MAX_BOOKMARKS = 50

        val DEFAULT_QUICK_TABS = listOf(
            BrowserQuickTab("Home", BrowserUrlPolicy.HOME_URL),
            BrowserQuickTab("YouTube", "https://m.youtube.com"),
            BrowserQuickTab("ChatGPT", "https://chatgpt.com")
        )

        fun titleForUrl(url: String): String {
            val host = runCatching { URI(url).host }.getOrNull().orEmpty()
            val clean = host.removePrefix("www.")
            return clean.ifBlank { "Site" }.take(60)
        }
    }
}
