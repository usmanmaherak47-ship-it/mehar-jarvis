package com.mehar.jarvis.browser

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Hardened WebView configuration for the public Browser Workspace.
 * HTTPS-only navigation, no local file/content access, no JavaScript bridges, no geolocation,
 * no mixed content and Safe Browsing enabled when supported by the installed WebView.
 */
object SafeWebViewConfig {

    fun normalizeAndValidateUrl(rawInput: String): Result<String> =
        BrowserUrlPolicy.normalizeAndValidateUrl(rawInput)

    fun isAllowedNavigationUrl(url: String?): Boolean =
        BrowserUrlPolicy.isAllowedHttpsUrl(url)

    @SuppressLint("SetJavaScriptEnabled")
    fun applySafeSettings(webView: WebView) {
        webView.settings.apply {
            // JavaScript is required by the public sites loaded in this browser (for example
            // YouTube and ChatGPT). No @JavascriptInterface bridge is ever registered.
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            setGeolocationEnabled(false)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, true)
        }
        WebView.setWebContentsDebuggingEnabled(false)
    }
}
