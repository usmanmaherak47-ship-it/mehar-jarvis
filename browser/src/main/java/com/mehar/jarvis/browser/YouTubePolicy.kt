package com.mehar.jarvis.browser

import java.net.URI

enum class YouTubeLayoutMode {
    NONE,
    VIDEO_16_9,
    SHORTS_9_16
}

/**
 * Pure URL classification for official YouTube pages:
 * - regular watch/embed/youtu.be links use a 16:9 container;
 * - Shorts links use a 9:16 portrait container.
 */
object YouTubeUrlPolicy {

    fun layoutModeFor(url: String?): YouTubeLayoutMode {
        if (url.isNullOrBlank()) return YouTubeLayoutMode.NONE
        val uri = runCatching { URI(url) }.getOrNull() ?: return YouTubeLayoutMode.NONE
        if (!uri.scheme.equals("https", ignoreCase = true)) return YouTubeLayoutMode.NONE
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return YouTubeLayoutMode.NONE
        val path = (uri.path ?: "").lowercase()
        val query = uri.query.orEmpty()

        return when {
            (host == "youtube.com" || host == "m.youtube.com") && path.startsWith("/shorts/") &&
                path.length > "/shorts/".length -> YouTubeLayoutMode.SHORTS_9_16

            (host == "youtube.com" || host == "m.youtube.com") && path == "/watch" &&
                query.split('&').any { it.startsWith("v=") && it.length > 2 } -> YouTubeLayoutMode.VIDEO_16_9

            (host == "youtube.com" || host == "m.youtube.com") && path.startsWith("/embed/") &&
                path.length > "/embed/".length -> YouTubeLayoutMode.VIDEO_16_9

            host == "youtu.be" && path.length > 1 -> YouTubeLayoutMode.VIDEO_16_9

            else -> YouTubeLayoutMode.NONE
        }
    }
}
