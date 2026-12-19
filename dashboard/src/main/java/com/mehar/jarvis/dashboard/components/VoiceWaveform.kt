package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mehar.jarvis.dashboard.OrbState
import com.mehar.jarvis.dashboard.R
import com.mehar.jarvis.dashboard.theme.MeharColors
import kotlin.math.sin

@Composable
fun VoiceWaveform(
    orbState: OrbState,
    audioLevel: Float,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = orbState == OrbState.LISTENING || orbState == OrbState.SPEAKING
    val amplitude = if (active) audioLevel.coerceIn(0.15f, 1f) else 0.12f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        WaveformBars(
            barCount = 16,
            amplitude = amplitude,
            color = MeharColors.NeonMagenta,
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
        )

        Box(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    if (active) MeharColors.NeonPurple else Color(0xFF1E1B4B)
                )
                .border(2.dp, MeharColors.NeonGradientBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onMicClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (active) Icons.Default.Mic else Icons.Default.MicOff,
                    contentDescription = stringResource(R.string.cd_mic_toggle),
                    tint = Color.White
                )
            }
        }

        WaveformBars(
            barCount = 16,
            amplitude = amplitude,
            color = MeharColors.NeonCyan,
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
        )
    }
}

@Composable
private fun WaveformBars(
    barCount: Int,
    amplitude: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barWidth = (size.width / (barCount * 2f)).coerceAtLeast(3f)
        val gap = (size.width - barWidth * barCount) / (barCount - 1).coerceAtLeast(1)
        val maxH = size.height * 0.85f
        for (i in 0 until barCount) {
            val wave = (0.35f + 0.65f * kotlin.math.abs(sin((i + 1) * 0.65f)))
            val h = (maxH * amplitude * wave).coerceAtLeast(6f)
            val x = i * (barWidth + gap)
            val y = (size.height - h) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
