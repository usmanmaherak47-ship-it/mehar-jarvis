package com.mehar.jarvis

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import com.mehar.jarvis.dashboard.JarvisDashboardScreen
import com.mehar.jarvis.dashboard.theme.MeharJarvisTheme

/**
 * Phase 5 application entry point. Extends FragmentActivity so the central Owner Session can
 * present a real AndroidX BiometricPrompt, and hosts the full 11-route Compose dashboard.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MeharJarvisTheme {
                JarvisDashboardScreen()
            }
        }
    }
}
