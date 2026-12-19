package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.mehar.jarvis.dashboard.DashboardRoute
import com.mehar.jarvis.dashboard.theme.MeharColors

/**
 * Compact left navigation rail for short landscape phone viewports.
 */
@Composable
fun DashboardNavRail(
    currentRoute: DashboardRoute,
    onSelectRoute: (DashboardRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(64.dp)
            .fillMaxHeight()
            .background(Color(0xFF070C20))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DashboardRoute.entries.forEach { route ->
            val selected = currentRoute == route
            IconButton(
                onClick = { onSelectRoute(route) },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) MeharColors.ActivePillBrush else androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
            ) {
                Icon(
                    imageVector = routeIcon(route),
                    contentDescription = route.label,
                    tint = if (selected) Color.White else MeharColors.NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private fun routeIcon(route: DashboardRoute): ImageVector = when (route) {
    DashboardRoute.DASHBOARD -> Icons.Default.Dashboard
    DashboardRoute.VOICE_ASSISTANT -> Icons.Default.Mic
    DashboardRoute.LIVE_WORKSPACE -> Icons.Default.Visibility
    DashboardRoute.TOOLS_AND_AGENTS -> Icons.Default.Build
    DashboardRoute.BROWSER -> Icons.Default.Language
    DashboardRoute.SCHEDULE -> Icons.Default.Schedule
    DashboardRoute.PROJECTS -> Icons.Default.RocketLaunch
    DashboardRoute.FILES -> Icons.Default.Folder
    DashboardRoute.MEMORY -> Icons.Default.Memory
    DashboardRoute.INTEGRATIONS -> Icons.Default.Extension
    DashboardRoute.SETTINGS -> Icons.Default.Settings
}
