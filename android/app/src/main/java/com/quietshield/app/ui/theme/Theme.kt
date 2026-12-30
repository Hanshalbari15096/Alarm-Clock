package com.quietshield.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Brand palette, lifted from the design mockups.
val Navy = Color(0xFF1B1638)
val NavyDeep = Color(0xFF120E2A)
val Indigo = Color(0xFF4F46E5)
val IndigoDeep = Color(0xFF3730A3)
val Lavender = Color(0xFFEEF0FF)
val Green = Color(0xFF10B981)
val GreenSoft = Color(0xFFD9F7EC)
val GreenDeep = Color(0xFF047857)
val Red = Color(0xFFEF4444)
val RedSoft = Color(0xFFFDE7E7)
val RedDeep = Color(0xFFB91C1C)
val Amber = Color(0xFFF97316)
val AmberSoft = Color(0xFFFFEDD5)
val AmberDeep = Color(0xFFC2410C)

val ScreenBackground = Color(0xFFF6F6FB)
val CardWhite = Color(0xFFFFFFFF)
val Ink = Color(0xFF111827)
val InkSoft = Color(0xFF6B7280)
val InkFaint = Color(0xFF9CA3AF)
val Hairline = Color(0xFFE5E7EB)
val TrackGrey = Color(0xFFECECF2)

private val QuietShieldColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Lavender,
    onPrimaryContainer = IndigoDeep,
    secondary = Green,
    onSecondary = Color.White,
    secondaryContainer = GreenSoft,
    onSecondaryContainer = GreenDeep,
    background = ScreenBackground,
    onBackground = Ink,
    surface = CardWhite,
    onSurface = Ink,
    surfaceVariant = Lavender,
    onSurfaceVariant = InkSoft,
    outline = Hairline,
    error = Red,
    onError = Color.White
)

@Composable
fun QuietShieldTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = QuietShieldColors,
        typography = Typography(),
        content = content
    )
}
