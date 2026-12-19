package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.dashboard.DashboardUiState
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard

@Composable
fun SystemStatusCard(
    uiState: DashboardUiState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .neonGlassCard(14.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "System Telemetry",
            color = MeharColors.NeonCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        TelemetryRow("Memory Usage", "${uiState.ramUsagePercent}%")
        TelemetryRow("Network", uiState.networkLabel)
        TelemetryRow("Voice Engine", if (uiState.isVoiceEngineAttached) "Active" else "Initializing / Unavailable")
        TelemetryRow("Owner Vault", if (uiState.isOwnerAuthenticated) "Unlocked" else "Locked")
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = MeharColors.TextMuted, fontSize = 12.sp)
        Text(text = value, color = MeharColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
