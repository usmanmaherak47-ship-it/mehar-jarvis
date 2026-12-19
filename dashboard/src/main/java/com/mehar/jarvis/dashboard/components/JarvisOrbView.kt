package com.mehar.jarvis.dashboard.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.mehar.jarvis.dashboard.OrbState
import com.mehar.jarvis.dashboard.R
import com.mehar.jarvis.dashboard.theme.MeharColors

/**
 * Hosts the Three.js orb (`orb.html` + shared `core/three.min.js`) via secure WebViewAssetLoader.
 * Automatically falls back to a native Compose Canvas Orb if WebView/WebGL fails to load.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun JarvisOrbView(
    orbState: OrbState,
    audioLevel: Float,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    var isLoading by remember { mutableStateOf(true) }
    var useFallback by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(orbState, isLoading, useFallback) {
        if (!isLoading && !useFallback) {
            webViewRef?.evaluateJavascript(
                "window.JarvisOrb && window.JarvisOrb.setState('${orbState.jsState}');",
                null
            )
        }
    }

    LaunchedEffect(audioLevel, isLoading, useFallback) {
        if (!isLoading && !useFallback) {
            val clamped = audioLevel.coerceIn(0f, 1f)
            webViewRef?.evaluateJavascript(
                "window.JarvisOrb && window.JarvisOrb.setExternalAudio($clamped, $clamped, ${clamped * 0.8f});",
                null
            )
        }
    }

    val micDesc = stringResource(R.string.cd_mic_toggle)

    Box(
        modifier = modifier
            .semantics { contentDescription = micDesc }
            .clickable(onClick = onOrbClick),
        contentAlignment = Alignment.Center
    ) {
        if (!useFallback) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                        }
                        webViewClient = object : WebViewClientCompat() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest
                            ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

                            override fun onPageFinished(view: WebView, url: String) {
                                isLoading = false
                                view.evaluateJavascript(
                                    "window.JarvisOrb && window.JarvisOrb.setTheme('dark');",
                                    null
                                )
                                view.evaluateJavascript(
                                    "window.JarvisOrb && window.JarvisOrb.setState('${orbState.jsState}');",
                                    null
                                )
                            }

                            override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError
                            ) {
                                if (request.isForMainFrame) {
                                    isLoading = false
                                    useFallback = true
                                }
                            }
                        }
                        loadUrl("https://appassets.androidplatform.net/assets/orb.html?embedded=1")
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            ComposeFallbackOrb(orbState = orbState, audioLevel = audioLevel)
        }

        if (isLoading && !useFallback) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(
                    color = MeharColors.NeonCyan,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = stringResource(R.string.orb_loading),
                    color = MeharColors.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        if (useFallback) {
            Text(
                text = stringResource(R.string.orb_fallback_badge),
                color = MeharColors.TextMuted,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x990B112B))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun ComposeFallbackOrb(
    orbState: OrbState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_scale"
    )

    val ringColor = when (orbState) {
        OrbState.LISTENING -> MeharColors.NeonCyan
        OrbState.SPEAKING -> MeharColors.NeonMagenta
        OrbState.PROCESSING -> MeharColors.NeonPurple
        OrbState.ERROR -> MeharColors.CrimsonError
        else -> MeharColors.NeonCyan.copy(alpha = 0.6f)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(210.dp)) {
            val radius = (size.minDimension / 2.6f) * (pulse + audioLevel * 0.15f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = 0.45f),
                        MeharColors.NeonPurple.copy(alpha = 0.2f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius * 1.4f
                )
            )
            drawCircle(
                brush = MeharColors.NeonGradientBrush,
                radius = radius,
                style = Stroke(width = 4.dp.toPx())
            )
            drawOval(
                color = MeharColors.NeonCyan.copy(alpha = 0.6f),
                topLeft = Offset(center.x - radius * 1.25f, center.y - radius * 0.42f),
                size = androidx.compose.ui.geometry.Size(radius * 2.5f, radius * 0.84f),
                style = Stroke(width = 2.dp.toPx())
            )
            drawOval(
                color = MeharColors.NeonMagenta.copy(alpha = 0.6f),
                topLeft = Offset(center.x - radius * 0.42f, center.y - radius * 1.25f),
                size = androidx.compose.ui.geometry.Size(radius * 0.84f, radius * 2.5f),
                style = Stroke(width = 2.dp.toPx())
            )
        }
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MeharColors.NeonPurple.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
