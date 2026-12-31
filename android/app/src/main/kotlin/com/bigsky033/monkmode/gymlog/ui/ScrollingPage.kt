package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val FieldHeight = 48.dp

/**
 * A page with fields, with space on both [sides]. When a field or something new comes into view, the page scrolls a bit
 * further than needed. So what the user needs next is not hidden behind the keyboard or a message.
 */
@Composable
fun ScrollingPage(
    sides: Dp,
    modifier: Modifier = Modifier,
    /** Room for what the user needs after a field, such as the next row and "Add set". */
    spaceBelowField: Dp = 110.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val field = with(density) { FieldHeight.toPx() }
    val space = with(density) { maxOf(spaceBelowField, spaceForMessage()).toPx() }
    val ruleOfContent = LocalBringIntoViewSpec.current
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides remember(field, space) { SpaceBelow(field, space) }
    ) {
        Column(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(start = sides, end = sides, bottom = spaceForMessage())
        ) {
            // A text field scrolls inside, too. It never has that much space below its cursor, so with this rule it would
            // try to scroll with every letter, and Compose would move the page instead.
            CompositionLocalProvider(LocalBringIntoViewSpec provides ruleOfContent) { content() }
        }
    }
}

private class SpaceBelow(private val field: Float, private val space: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // While the user types, only the line in the middle of the field asks for it
        val around = ((field - size) / 2).coerceAtLeast(0f)
        val top = offset - around
        val hiddenBelow = offset + size + around + space - containerSize
        // The top matters most when not everything fits
        return if (top < 0) top else hiddenBelow.coerceIn(0f, top)
    }
}
