package com.mehar.jarvis.dashboard.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.core.DeveloperAttribution
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.dashboard.DashboardRoute
import com.mehar.jarvis.dashboard.DashboardUiState
import com.mehar.jarvis.dashboard.R
import com.mehar.jarvis.dashboard.components.OwnerProfileCard
import com.mehar.jarvis.dashboard.components.SystemStatusCard
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard
import com.mehar.jarvis.integrations.IntegrationsScreen
import com.mehar.jarvis.settings.SettingsScreen

@Composable
fun SecondaryRouteFoundationScreen(
    route: DashboardRoute,
    uiState: DashboardUiState,
    ownerSessionManager: OwnerSessionManager,
    modifier: Modifier = Modifier
) {
    when (route) {
        DashboardRoute.SETTINGS -> {
            SettingsScreen(
                ownerSessionManager = ownerSessionManager,
                appVersion = uiState.appVersion,
                modifier = modifier
            )
            return
        }
        DashboardRoute.INTEGRATIONS -> {
            IntegrationsScreen(modifier = modifier)
            return
        }
        else -> Unit
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = route.label,
            color = MeharColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp
        )

        when (route) {
            DashboardRoute.MEMORY -> {
                OwnerProfileCard(ownerSessionManager = ownerSessionManager)
                if (uiState.isOwnerAuthenticated) {
                    OwnerMemoryScreen(ownerSessionManager = ownerSessionManager)
                }
            }

            else -> {
                val (moduleName, phaseLabel, detail) = when (route) {
                    DashboardRoute.VOICE_ASSISTANT -> Triple(
                        ":voice-engine & :speech-recognition",
                        "Backend Wired",
                        "Android TextToSpeech and push-to-talk SpeechRecognizer are wired to the Dashboard mic. Offline Vosk models remain packaged but are not connected yet, and this dedicated voice screen has no separate controls."
                    )
                    DashboardRoute.LIVE_WORKSPACE -> Triple(
                        ":screen-vision & :agent-engine",
                        "Backend Partial",
                        "Screen-safety limits, UiGroundingEngine and the serialized AgentTaskEngine are implemented. A MediaProjection capture session and live workspace UI are not connected yet."
                    )
                    DashboardRoute.TOOLS_AND_AGENTS -> Triple(
                        ":agent-engine & :phone-automation",
                        "Backend Partial",
                        "AgentTaskEngine (confirmation-gated, verification-required) and SensitivePackageGuard/Intent helpers are implemented. Device action executors, accessibility service wiring and this tools UI are not connected yet."
                    )
                    DashboardRoute.SCHEDULE -> Triple(
                        ":owner-memory (Routines)",
                        "Not Connected",
                        "Owner schedules and daily routines are not implemented yet. Encrypted Owner Memory storage is available on the Memory screen."
                    )
                    DashboardRoute.PROJECTS -> Triple(
                        ":owner-memory (Active Projects)",
                        "Not Connected",
                        "The dedicated Active Projects workspace is not implemented yet. Active-project memories can be stored in Owner Memory on the Memory screen."
                    )
                    DashboardRoute.FILES -> Triple(
                        ":owner-memory & SAF Storage",
                        "Backend Implemented",
                        "Encrypted .mjbk backup/restore codec and SAF backup manager are implemented in :owner-memory. Files-screen export/restore controls are not wired yet."
                    )
                    else -> Triple(":dashboard", stringResource(R.string.phase_pending_badge), "Pending integration.")
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neonGlassCard(16.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$moduleName • $phaseLabel",
                        color = MeharColors.AmberWarn,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = detail,
                        color = MeharColors.TextPrimary,
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (route == DashboardRoute.MEMORY) {
            SystemStatusCard(uiState = uiState)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neonGlassCard(16.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Credits & Open-Source Attribution",
                    color = MeharColors.NeonCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = DeveloperAttribution.COPYRIGHT_NOTICE,
                    color = MeharColors.TextPrimary,
                    fontSize = 12.sp
                )
                Text(
                    text = "License: ${DeveloperAttribution.LICENSE_NAME} • ${DeveloperAttribution.ORIGINAL_REPO_URL}",
                    color = MeharColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}
