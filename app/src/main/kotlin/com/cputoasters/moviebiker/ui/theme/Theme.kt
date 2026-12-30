package com.cputoasters.moviebiker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CinematicBackground = Color(0xFF0E1318)
val CinematicSurface = Color(0xFF171F28)
val CinematicSurfaceHigh = Color(0xFF1F2A36)
val CinematicBorder = Color(0xFF2B3948)

val AccentBlue = Color(0xFF38BDF8)
val InZoneEmerald = Color(0xFF22C55E)
val LowPulseAmber = Color(0xFFF59E0B)
val HighPulseCoral = Color(0xFFEF4444)
val MutedText = Color(0xFF94A3B8)
val PrimaryText = Color(0xFFF1F5F9)

private val MovieBikerDarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = Color(0xFF041C2C),
    primaryContainer = Color(0xFF0E3A54),
    onPrimaryContainer = Color(0xFFD6F1FF),
    secondary = InZoneEmerald,
    onSecondary = Color(0xFF032310),
    secondaryContainer = Color(0xFF0F3B22),
    onSecondaryContainer = Color(0xFFBDF7D0),
    tertiary = LowPulseAmber,
    onTertiary = Color(0xFF2B1800),
    error = HighPulseCoral,
    onError = Color(0xFF2D0505),
    errorContainer = Color(0xFF4C1414),
    onErrorContainer = Color(0xFFFFD6D6),
    background = CinematicBackground,
    onBackground = PrimaryText,
    surface = CinematicSurface,
    onSurface = PrimaryText,
    surfaceVariant = CinematicSurfaceHigh,
    onSurfaceVariant = MutedText,
    outline = CinematicBorder,
)

@Composable
fun MovieBikerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MovieBikerDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
