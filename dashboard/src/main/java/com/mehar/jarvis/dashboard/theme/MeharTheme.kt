package com.mehar.jarvis.dashboard.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object MeharColors {
    val CosmicBg = Color(0xFF050816)
    val CosmicBgDeep = Color(0xFF030510)
    val CosmicSurface = Color(0xCC0F1738)
    val CosmicCard = Color(0xFF0B112B)
    val NeonCyan = Color(0xFF00E5FF)
    val NeonPurple = Color(0xFF7C3AED)
    val NeonMagenta = Color(0xFFEC4899)
    val EmeraldOnline = Color(0xFF22C55E)
    val AmberWarn = Color(0xFFF59E0B)
    val CrimsonError = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextMuted = Color(0xFF94A3B8)
    val BorderSubtle = Color(0xFF1E293B)

    val NeonGradientBrush = Brush.linearGradient(
        colors = listOf(NeonCyan, NeonPurple, NeonMagenta)
    )

    val ActivePillBrush = Brush.horizontalGradient(
        colors = listOf(NeonPurple, Color(0xFF4F46E5))
    )
}

private val MeharDarkColorScheme = darkColorScheme(
    primary = MeharColors.NeonCyan,
    secondary = MeharColors.NeonPurple,
    tertiary = MeharColors.NeonMagenta,
    background = MeharColors.CosmicBg,
    surface = MeharColors.CosmicCard,
    onPrimary = Color.Black,
    onSecondary = Color.White,
    onBackground = MeharColors.TextPrimary,
    onSurface = MeharColors.TextPrimary,
    error = MeharColors.CrimsonError
)

@Composable
fun MeharJarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MeharDarkColorScheme,
        content = content
    )
}

fun Modifier.neonGlassCard(cornerRadius: Dp = 18.dp): Modifier =
    this
        .clip(RoundedCornerShape(cornerRadius))
        .background(MeharColors.CosmicSurface)
        .border(1.2.dp, MeharColors.NeonGradientBrush, RoundedCornerShape(cornerRadius))
