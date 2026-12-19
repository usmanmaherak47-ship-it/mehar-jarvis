package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.dashboard.DashboardRoute
import com.mehar.jarvis.dashboard.theme.MeharColors

private data class BottomNavEntry(
    val route: DashboardRoute,
    val shortLabel: String,
    val icon: ImageVector
)

private val PrimaryBottomRoutes = listOf(
    BottomNavEntry(DashboardRoute.DASHBOARD, "Home", Icons.Default.Dashboard),
    BottomNavEntry(DashboardRoute.VOICE_ASSISTANT, "Voice", Icons.Default.Mic),
    BottomNavEntry(DashboardRoute.BROWSER, "Browser", Icons.Default.Language),
    BottomNavEntry(DashboardRoute.TOOLS_AND_AGENTS, "Agents", Icons.Default.Build),
    BottomNavEntry(DashboardRoute.MEMORY, "Memory", Icons.Default.Memory)
)

@Composable
fun DashboardBottomNavigation(
    currentRoute: DashboardRoute,
    onSelectRoute: (DashboardRoute) -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onPrimaryRoute = PrimaryBottomRoutes.any { it.route == currentRoute }
    NavigationBar(
        modifier = modifier.navigationBarsPadding(),
        containerColor = Color(0xFF070C20),
        contentColor = MeharColors.TextPrimary
    ) {
        PrimaryBottomRoutes.forEach { entry ->
            val selected = currentRoute == entry.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectRoute(entry.route) },
                icon = {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = entry.route.label
                    )
                },
                label = {
                    Text(
                        text = entry.shortLabel,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MeharColors.NeonCyan,
                    selectedTextColor = MeharColors.NeonCyan,
                    indicatorColor = MeharColors.NeonPurple.copy(alpha = 0.35f),
                    unselectedIconColor = MeharColors.TextMuted,
                    unselectedTextColor = MeharColors.TextMuted
                )
            )
        }
        NavigationBarItem(
            selected = !onPrimaryRoute,
            onClick = onOpenMore,
            icon = {
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = "Open all destinations"
                )
            },
            label = {
                Text(
                    text = "More",
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MeharColors.NeonCyan,
                selectedTextColor = MeharColors.NeonCyan,
                indicatorColor = MeharColors.NeonPurple.copy(alpha = 0.35f),
                unselectedIconColor = MeharColors.TextMuted,
                unselectedTextColor = MeharColors.TextMuted
            )
        )
    }
}
