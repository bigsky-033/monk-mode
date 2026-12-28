package com.bigsky033.monkmode.app.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Always light until the theme can be chosen in Settings (#16). */
@Composable
fun MonkModeTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}

/** The CSS variables of `docs/mockup/gym-log.html`. */
private class Palette(
    val background: Color,
    val card: Color,
    val openCard: Color,
    val field: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val softAccent: Color,
    val onSoftAccent: Color
)

private val LightColors = lightColorScheme().with(
    Palette(
        background = Color(0xFFF1F6FC),
        card = Color(0xFFFFFFFF),
        openCard = Color(0xFFFFFFFF),
        field = Color(0xFFF5F9FE),
        ink = Color(0xFF14253A),
        muted = Color(0xFF56677C),
        line = Color(0xFFD9E4F0),
        accent = Color(0xFF1B66D6),
        onAccent = Color(0xFFFFFFFF),
        softAccent = Color(0xFFCFE2FA),
        onSoftAccent = Color(0xFF14253A)
    )
)

private val DarkColors = darkColorScheme().with(
    Palette(
        background = Color(0xFF111B29),
        card = Color(0xFF1A2738),
        openCard = Color(0xFF1E2D41),
        field = Color(0xFF152131),
        ink = Color(0xFFEAF1F9),
        muted = Color(0xFFA3B4C8),
        line = Color(0xFF2F4158),
        accent = Color(0xFF8CBBFF),
        onAccent = Color(0xFF0B1D36),
        softAccent = Color(0xFF254870),
        onSoftAccent = Color(0xFFEAF1F9)
    )
)

/** Sets every color that Material components use, except the ones for errors. */
private fun ColorScheme.with(palette: Palette) = copy(
    background = palette.background,
    onBackground = palette.ink,
    surface = palette.background,
    onSurface = palette.ink,
    onSurfaceVariant = palette.muted,
    surfaceDim = palette.background,
    surfaceBright = palette.openCard,
    surfaceVariant = palette.field,
    surfaceContainerLowest = palette.field,
    surfaceContainerLow = palette.card,
    surfaceContainer = palette.card,
    surfaceContainerHigh = palette.card,
    surfaceContainerHighest = palette.card,
    surfaceTint = palette.accent,
    outline = palette.line,
    outlineVariant = palette.line,
    primary = palette.accent,
    onPrimary = palette.onAccent,
    primaryContainer = palette.softAccent,
    onPrimaryContainer = palette.onSoftAccent,
    secondary = palette.accent,
    onSecondary = palette.onAccent,
    secondaryContainer = palette.softAccent,
    onSecondaryContainer = palette.onSoftAccent,
    tertiary = palette.accent,
    onTertiary = palette.onAccent,
    tertiaryContainer = palette.softAccent,
    onTertiaryContainer = palette.onSoftAccent,
    inverseSurface = palette.ink,
    inverseOnSurface = palette.background,
    inversePrimary = palette.background
)
