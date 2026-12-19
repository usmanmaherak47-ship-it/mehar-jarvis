package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.dashboard.OrbState
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard

@Composable
fun AssistantStatusCard(
    orbState: OrbState,
    isApiConfigured: Boolean,
    isVoiceAttached: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .neonGlassCard(14.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Assistant State",
                color = MeharColors.TextMuted,
                fontSize = 12.sp
            )
            Text(
                text = orbState.displayLabel,
                color = MeharColors.NeonCyan,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
        Text(
            text = when {
                !isApiConfigured -> "Gemini REST ready • add an API key in Integrations"
                !isVoiceAttached -> "Gemini REST ready • TTS initializing or unavailable"
                else -> "Gemini REST + TTS/STT attached • Live streaming not wired yet"
            },
            color = MeharColors.TextPrimary,
            fontSize = 12.sp
        )
    }
}
