package com.doorcam.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkBackground   = Color(0xFF0D1117)
val DarkSurface      = Color(0xFF161B22)
val DarkCard         = Color(0xFF21262D)
val AccentGreen      = Color(0xFF3FB950)
val AccentBlue       = Color(0xFF58A6FF)
val AccentOrange     = Color(0xFFF78166)
val AccentYellow     = Color(0xFFD29922)
val TextPrimary      = Color(0xFFE6EDF3)
val TextSecondary    = Color(0xFF8B949E)

private val DarkColorScheme = darkColorScheme(
    primary          = AccentBlue,
    secondary        = AccentGreen,
    tertiary         = AccentOrange,
    background       = DarkBackground,
    surface          = DarkSurface,
    surfaceVariant   = DarkCard,
    onPrimary        = Color.White,
    onSecondary      = Color.White,
    onBackground     = TextPrimary,
    onSurface        = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error            = AccentOrange
)

@Composable
fun DoorCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography  = Typography(),
        content     = content
    )
}
