package com.felipenews.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0F17)
val SurfaceDark = Color(0xFF141B24)
val CardDark = Color(0xFF161E2B)
val WeatherCardDark = Color(0xFF1D2733)
val BorderDark = Color(0xFF243041)
val AccentRed = Color(0xFFF43F5E)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF9CA3AF)
val TextMuted = Color(0xFF6B7280)
val GreenPositive = Color(0xFF22C55E)
val RedNegative = Color(0xFFEF4444)

private val FelipeDarkColorScheme = darkColorScheme(
    primary = AccentRed,
    onPrimary = Color.White,
    secondary = AccentRed,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = CardDark,
    onSurfaceVariant = TextSecondary,
    outline = BorderDark
)

@Composable
fun FelipeNewsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FelipeDarkColorScheme,
        content = content
    )
}
