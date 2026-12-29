package com.bigsky033.monkmode.app.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Text needs a contrast of at least 4.5 to 1. This looks at every pair of theme colors that a screen may use, so a
 * screen that puts text on a background in another way adds its pair here. [ScreenContrastTest] measures what the
 * screens really show, because a component can also change these colors.
 */
class ContrastTest {
    @Test
    fun `all text is easy to read in the light theme`() = assertEasyToRead(LightColors)

    @Test
    fun `all text is easy to read in the dark theme`() = assertEasyToRead(DarkColors)

    private fun assertEasyToRead(colors: ColorScheme) {
        val tooWeak = colors.pairs()
            .mapValues { (_, pair) -> contrast(pair.first, pair.second) }
            .filterValues { it < 4.5f }

        assertEquals(emptyMap(), tooWeak)
    }

    private fun ColorScheme.pairs(): Map<String, Pair<Color, Color>> {
        val texts = mapOf(
            "onBackground" to onBackground,
            "onSurface" to onSurface,
            "onSurfaceVariant" to onSurfaceVariant,
            "primary" to primary,
            "secondary" to secondary,
            "tertiary" to tertiary,
            "error" to error
        )
        val backgrounds = mapOf(
            "background" to background,
            "surface" to surface,
            "surfaceDim" to surfaceDim,
            "surfaceBright" to surfaceBright,
            "surfaceVariant" to surfaceVariant,
            "surfaceContainerLowest" to surfaceContainerLowest,
            "surfaceContainerLow" to surfaceContainerLow,
            "surfaceContainer" to surfaceContainer,
            "surfaceContainerHigh" to surfaceContainerHigh,
            "surfaceContainerHighest" to surfaceContainerHighest
        )
        val anyTextOnAnyBackground = texts.flatMap { (textName, text) ->
            backgrounds.map { (name, background) -> "$textName on $name" to (text to background) }
        }
        return anyTextOnAnyBackground.toMap() + mapOf(
            "onPrimary on primary" to (onPrimary to primary),
            "onSecondary on secondary" to (onSecondary to secondary),
            "onTertiary on tertiary" to (onTertiary to tertiary),
            "onError on error" to (onError to error),
            // On these strong or soft colors, only their own text color is easy to read
            "onPrimaryContainer on primaryContainer" to (onPrimaryContainer to primaryContainer),
            "onSecondaryContainer on secondaryContainer" to
                (onSecondaryContainer to secondaryContainer),
            "onTertiaryContainer on tertiaryContainer" to
                (onTertiaryContainer to tertiaryContainer),
            "onErrorContainer on errorContainer" to (onErrorContainer to errorContainer),
            "inverseOnSurface on inverseSurface" to (inverseOnSurface to inverseSurface),
            "inversePrimary on inverseSurface" to (inversePrimary to inverseSurface)
        )
    }
}

/** From 1, the same color, to 21, black on white. */
internal fun contrast(one: Color, other: Color): Float {
    val (darker, lighter) = listOf(one.luminance(), other.luminance()).sorted()
    return (lighter + 0.05f) / (darker + 0.05f)
}
