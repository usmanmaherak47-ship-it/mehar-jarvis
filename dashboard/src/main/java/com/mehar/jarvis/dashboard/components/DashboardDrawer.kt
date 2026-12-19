package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.dashboard.DashboardRoute
import com.mehar.jarvis.dashboard.DashboardUiState
import com.mehar.jarvis.dashboard.R
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard

@Composable
fun DashboardDrawer(
    uiState: DashboardUiState,
    onSelectRoute: (DashboardRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(280.dp)
            .background(MeharColors.CosmicBgDeep)
            .statusBarsPadding()
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DashboardRoute.entries.forEach { route ->
                val selected = uiState.currentRoute == route
                val (labelRes, icon) = routeMeta(route)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .then(
                            if (selected) Modifier.background(MeharColors.ActivePillBrush)
                            else Modifier.background(Color.Transparent)
                        )
                        .clickable { onSelectRoute(route) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else MeharColors.NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(labelRes),
                        color = if (selected) Color.White else MeharColors.TextPrimary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 14.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Honest Server / Engine Status Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .neonGlassCard(16.dp)
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (uiState.isApiConfigured) MeharColors.EmeraldOnline else MeharColors.AmberWarn)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.server_card_title),
                    color = MeharColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
            Text(
                text = if (uiState.isApiConfigured) {
                    stringResource(R.string.server_status_key_saved)
                } else {
                    stringResource(R.string.server_status_disconnected)
                },
                color = MeharColors.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

private fun routeMeta(route: DashboardRoute): Pair<Int, ImageVector> = when (route) {
    DashboardRoute.DASHBOARD -> R.string.nav_dashboard to Icons.Default.Dashboard
    DashboardRoute.VOICE_ASSISTANT -> R.string.nav_voice to Icons.Default.Mic
    DashboardRoute.LIVE_WORKSPACE -> R.string.nav_workspace to Icons.Default.Visibility
    DashboardRoute.TOOLS_AND_AGENTS -> R.string.nav_agents to Icons.Default.Build
    DashboardRoute.BROWSER -> R.string.nav_browser to Icons.Default.Language
    DashboardRoute.SCHEDULE -> R.string.nav_schedule to Icons.Default.Schedule
    DashboardRoute.PROJECTS -> R.string.nav_projects to Icons.Default.RocketLaunch
    DashboardRoute.FILES -> R.string.nav_files to Icons.Default.Folder
    DashboardRoute.MEMORY -> R.string.nav_memory to Icons.Default.Memory
    DashboardRoute.INTEGRATIONS -> R.string.nav_integrations to Icons.Default.Extension
    DashboardRoute.SETTINGS -> R.string.nav_settings to Icons.Default.Settings
}
