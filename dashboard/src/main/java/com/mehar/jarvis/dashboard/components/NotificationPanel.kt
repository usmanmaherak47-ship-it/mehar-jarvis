package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.dashboard.DashboardNotification
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard

@Composable
fun NotificationPanel(
    notifications: List<DashboardNotification>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .neonGlassCard(16.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Notifications & Activity",
                color = MeharColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            TextButton(onClick = onClose) {
                Text("Close", color = MeharColors.NeonCyan)
            }
        }

        if (notifications.isEmpty()) {
            Text(
                text = "No notifications recorded yet.",
                color = MeharColors.TextMuted,
                fontSize = 13.sp
            )
        } else {
            notifications.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neonGlassCard(12.dp)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.title,
                            color = MeharColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = item.timestampLabel,
                            color = MeharColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = item.detail,
                        color = MeharColors.TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
