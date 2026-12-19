package com.mehar.jarvis.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mehar.jarvis.core.security.SecureKeyStoreProvider

private data class PendingDownload(
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String
)

/**
 * Applies the official YouTube presentation rules without replacing the WebView:
 * - Regular watch/embed links: 16:9 responsive width.
 * - Shorts: 9:16 portrait container constrained by available height and centered.
 * - All other pages: fill the available viewport.
 */
@Composable
fun YouTubeAspectContainer(
    mode: YouTubeLayoutMode,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val innerModifier = when (mode) {
            YouTubeLayoutMode.SHORTS_9_16 -> Modifier
                .fillMaxHeight()
                .aspectRatio(9f / 16f)
            YouTubeLayoutMode.VIDEO_16_9 -> Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
            YouTubeLayoutMode.NONE -> Modifier.fillMaxSize()
        }
        Box(modifier = innerModifier) {
            content()
        }
    }
}

@Composable
fun BrowserWorkspaceScreen(
    modifier: Modifier = Modifier,
    showHeaderControls: Boolean = true,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onClosePanel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val neonBorder = Brush.linearGradient(
        listOf(Color(0xFF00E5FF), Color(0xFF7C3AED), Color(0xFFEC4899))
    )
    val defaultHomeUrl = BrowserUrlPolicy.HOME_URL
    val preferences = remember(context) {
        BrowserPreferences(SecureKeyStoreProvider.get(context.applicationContext))
    }
    val quickTabs = remember {
        mutableStateListOf<BrowserQuickTab>().also { it.addAll(preferences.loadQuickTabs()) }
    }
    val bookmarks = remember {
        mutableStateListOf<BrowserBookmark>().also { it.addAll(preferences.loadBookmarks()) }
    }

    var activeTabIndex by remember { mutableIntStateOf(0) }
    var urlInput by remember { mutableStateOf(defaultHomeUrl) }
    var currentUrl by remember { mutableStateOf(defaultHomeUrl) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showAddTabDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<PendingDownload?>(null) }

    val blockedMessage = stringResource(R.string.browser_blocked_scheme)
    val isBookmarked = bookmarks.any { it.url == currentUrl }
    val youtubeMode = YouTubeUrlPolicy.layoutModeFor(currentUrl)

    fun navigateTo(raw: String) {
        SafeWebViewConfig.normalizeAndValidateUrl(raw)
            .onSuccess { validUrl ->
                errorMessage = null
                infoMessage = null
                currentUrl = validUrl
                urlInput = validUrl
                webViewRef?.loadUrl(validUrl)
            }
            .onFailure {
                errorMessage = blockedMessage
            }
    }

    fun toggleBookmark() {
        val alreadyBookmarked = bookmarks.any { it.url == currentUrl }
        val updated = if (alreadyBookmarked) {
            bookmarks.filterNot { it.url == currentUrl }
        } else {
            if (bookmarks.size >= BrowserPreferences.MAX_BOOKMARKS) {
                errorMessage = "Bookmark limit reached (${BrowserPreferences.MAX_BOOKMARKS})."
                return
            }
            val title = webViewRef?.title?.takeIf { it.isNotBlank() }
                ?: BrowserPreferences.titleForUrl(currentUrl)
            bookmarks + BrowserBookmark(title.trim().take(80), currentUrl)
        }
        if (preferences.saveBookmarks(updated)) {
            bookmarks.clear()
            bookmarks.addAll(updated)
            infoMessage = if (alreadyBookmarked) "Bookmark removed." else "Bookmark saved."
            errorMessage = null
        } else {
            errorMessage = "Could not save bookmark to secure storage."
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF090E26))
            .border(1.2.dp, neonBorder, RoundedCornerShape(18.dp))
            .padding(10.dp)
    ) {
        if (showHeaderControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.browser_title),
                        color = Color(0xFFF8FAFC),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = stringResource(R.string.browser_fullscreen),
                            tint = Color(0xFFCBD5E1)
                        )
                    }
                    if (onClosePanel != null) {
                        IconButton(
                            onClick = onClosePanel,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }
        }

        // URL Input + Go
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.browser_url_hint),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigateTo(urlInput) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF00E5FF),
                    unfocusedBorderColor = Color(0xFF334155),
                    focusedTextColor = Color(0xFFF8FAFC),
                    unfocusedTextColor = Color(0xFFE2E8F0)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { navigateTo(urlInput) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Text(text = stringResource(R.string.browser_go), fontWeight = FontWeight.Bold)
            }
        }

        // Navigation + Bookmark + Download Toolbar (48dp touch targets, scrollable on narrow screens)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { webViewRef?.goBack() },
                enabled = canGoBack,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.browser_back),
                    tint = if (canGoBack) Color(0xFF00E5FF) else Color(0xFF475569)
                )
            }
            IconButton(
                onClick = { webViewRef?.goForward() },
                enabled = canGoForward,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.browser_forward),
                    tint = if (canGoForward) Color(0xFF00E5FF) else Color(0xFF475569)
                )
            }
            IconButton(
                onClick = { webViewRef?.reload() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.browser_refresh),
                    tint = Color(0xFFE2E8F0)
                )
            }
            IconButton(
                onClick = {
                    activeTabIndex = 0
                    navigateTo(defaultHomeUrl)
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = stringResource(R.string.browser_home),
                    tint = Color(0xFFE2E8F0)
                )
            }
            IconButton(
                onClick = { toggleBookmark() },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (isBookmarked) "Remove bookmark" else "Bookmark this page",
                    tint = if (isBookmarked) Color(0xFFFBBF24) else Color(0xFFE2E8F0)
                )
            }
            IconButton(
                onClick = { showBookmarksDialog = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bookmarks,
                    contentDescription = "Open bookmarks",
                    tint = Color(0xFFE2E8F0)
                )
            }
            IconButton(
                onClick = {
                    if (!openDownloads(context)) {
                        errorMessage = "Could not open the system Downloads screen."
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Open downloads",
                    tint = Color(0xFFE2E8F0)
                )
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                progress = { (loadProgress.coerceIn(0, 100)) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = Color(0xFF00E5FF),
                trackColor = Color(0xFF1E293B)
            )
        }

        infoMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF06283D))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = msg,
                    color = Color(0xFF7DD3FC),
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { infoMessage = null }) {
                    Text("Dismiss", color = Color(0xFF00E5FF))
                }
            }
        }

        errorMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF450A0A))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = msg,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    errorMessage = null
                    webViewRef?.reload()
                }) {
                    Text("Retry", color = Color(0xFF00E5FF))
                }
            }
        }

        // Hardened WebView viewport with YouTube 16:9 / Shorts 9:16 framing.
        YouTubeAspectContainer(
            mode = youtubeMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0F172A))
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        SafeWebViewConfig.applySafeSettings(this)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val requested = request?.url?.toString()
                                if (!SafeWebViewConfig.isAllowedNavigationUrl(requested)) {
                                    errorMessage = "Blocked non-HTTPS or unsafe navigation."
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                errorMessage = null
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    urlInput = url
                                }
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                loadProgress = 100
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    errorMessage = error?.description?.toString() ?: "Page failed to load."
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                            if (url.isNullOrBlank() || !SafeWebViewConfig.isAllowedNavigationUrl(url)) {
                                errorMessage = "Blocked download from an unsafe or non-HTTPS link."
                            } else {
                                pendingDownload = PendingDownload(
                                    url = url,
                                    userAgent = userAgent.orEmpty(),
                                    contentDisposition = contentDisposition.orEmpty(),
                                    mimeType = mimetype.orEmpty()
                                )
                            }
                        }
                        loadUrl(currentUrl)
                        webViewRef = this
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Bottom Quick Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickTabs.forEachIndexed { idx, tab ->
                val selected = idx == activeTabIndex
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Color(0xFF7C3AED) else Color(0xFF1E293B))
                        .border(
                            1.dp,
                            if (selected) Color(0xFF00E5FF) else Color(0xFF334155),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            activeTabIndex = idx
                            navigateTo(tab.url)
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            IconButton(
                onClick = { showAddTabDialog = true },
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E293B))
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add quick tab", tint = Color(0xFF00E5FF))
            }
        }
    }

    if (showAddTabDialog) {
        var tabName by remember { mutableStateOf("") }
        var tabUrl by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddTabDialog = false },
            title = { Text("Add Quick Tab") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tabName,
                        onValueChange = { tabName = it.take(60) },
                        label = { Text("Label") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tabUrl,
                        onValueChange = { tabUrl = it.take(500) },
                        label = { Text("HTTPS URL") },
                        singleLine = true
                    )
                    Text(
                        text = "Custom tabs are saved locally and restored on the next launch.",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    SafeWebViewConfig.normalizeAndValidateUrl(tabUrl)
                        .onSuccess { valid ->
                            val existingIndex = quickTabs.indexOfFirst { it.url == valid }
                            if (existingIndex >= 0) {
                                activeTabIndex = existingIndex
                                navigateTo(valid)
                                showAddTabDialog = false
                            } else if (quickTabs.size >= BrowserPreferences.MAX_QUICK_TABS) {
                                errorMessage = "Quick tab limit reached (${BrowserPreferences.MAX_QUICK_TABS})."
                                showAddTabDialog = false
                            } else {
                                val title = tabName.trim().ifEmpty { BrowserPreferences.titleForUrl(valid) }
                                quickTabs.add(BrowserQuickTab(title.take(60), valid))
                                if (preferences.saveQuickTabs(quickTabs.toList())) {
                                    activeTabIndex = quickTabs.lastIndex
                                    errorMessage = null
                                    navigateTo(valid)
                                    showAddTabDialog = false
                                } else {
                                    quickTabs.removeAt(quickTabs.lastIndex)
                                    errorMessage = "Could not save quick tab to secure storage."
                                    showAddTabDialog = false
                                }
                            }
                        }
                        .onFailure {
                            errorMessage = blockedMessage
                            showAddTabDialog = false
                        }
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTabDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text("Bookmarks") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (bookmarks.isEmpty()) {
                        Text(
                            text = "No bookmarks saved yet. Tap the star on any page to save it.",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    } else {
                        bookmarks.forEach { bookmark ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            showBookmarksDialog = false
                                            navigateTo(bookmark.url)
                                        }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text(
                                        text = bookmark.title,
                                        color = Color(0xFFF8FAFC),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bookmark.url,
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val updated = bookmarks.filterNot { it.url == bookmark.url }
                                        if (preferences.saveBookmarks(updated)) {
                                            bookmarks.clear()
                                            bookmarks.addAll(updated)
                                            infoMessage = "Bookmark removed."
                                        } else {
                                            errorMessage = "Could not save bookmarks."
                                        }
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove bookmark",
                                        tint = Color(0xFFEC4899)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) { Text("Close") }
            }
        )
    }

    pendingDownload?.let { download ->
        AlertDialog(
            onDismissRequest = { pendingDownload = null },
            title = { Text("Confirm Download") },
            text = {
                Text(
                    text = "Download this file over HTTPS?\n\n${download.url.take(140)}",
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDownload = null
                    if (enqueueDownload(context, download)) {
                        errorMessage = null
                        infoMessage = "Download started. Saved to the app downloads folder."
                    } else {
                        errorMessage = "Download could not be started. Check network and storage."
                    }
                }) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownload = null }) { Text("Cancel") }
            }
        )
    }
}

private fun enqueueDownload(context: Context, download: PendingDownload): Boolean {
    if (!SafeWebViewConfig.isAllowedNavigationUrl(download.url)) return false
    return runCatching {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return false
        val cookies = runCatching { CookieManager.getInstance().getCookie(download.url) }.getOrNull()
        val guessed = runCatching {
            URLUtil.guessFileName(download.url, download.contentDisposition, download.mimeType)
        }.getOrDefault("mehar-download")
        val fileName = guessed
            .replace('/', '_')
            .replace('\\', '_')
            .take(120)
            .ifBlank { "mehar-download" }

        val request = DownloadManager.Request(Uri.parse(download.url))
            .addRequestHeader("User-Agent", download.userAgent.ifBlank { "Mozilla/5.0" })
            .setTitle(fileName)
            .setDescription("Mehar Jarvis AI browser download")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        if (download.mimeType.isNotBlank()) {
            request.setMimeType(download.mimeType)
        }
        if (!cookies.isNullOrBlank()) {
            request.addRequestHeader("Cookie", cookies)
        }
        manager.enqueue(request)
        true
    }.getOrDefault(false)
}

private fun openDownloads(context: Context): Boolean = runCatching {
    context.startActivity(
        Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}.isSuccess
