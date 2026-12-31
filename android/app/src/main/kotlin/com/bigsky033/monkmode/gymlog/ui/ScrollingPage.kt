package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.ScrollState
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
import kotlin.math.abs

/**
 * A page with fields, with space on both [sides]. When a field or something new comes into view, the page scrolls a bit
 * further than needed. So what the user needs next is not hidden behind the keyboard or a message.
 */
@Composable
fun ScrollingPage(
    sides: Dp,
    modifier: Modifier = Modifier,
    /** With one line of text. */
    fieldHeight: Dp = 48.dp,
    /** Room for what the user needs after a field, such as the next row and "Add set". */
    spaceBelowField: Dp = 110.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val field = with(density) { fieldHeight.toPx() }
    val space = with(density) { maxOf(spaceBelowField, spaceForMessage()).toPx() }
    val scroll = rememberScrollState()
    val ruleOfContent = LocalBringIntoViewSpec.current
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides
            remember(field, space, scroll) { SpaceBelow(field, space, scroll) }
    ) {
        Column(
            modifier = modifier
                .verticalScroll(scroll)
                .padding(start = sides, end = sides, bottom = spaceForMessage())
        ) {
            // A text field scrolls inside, too. It never has that much space below its cursor, so with this rule it would
            // try to scroll with every letter, and Compose would move the page instead.
            CompositionLocalProvider(LocalBringIntoViewSpec provides ruleOfContent) { content() }
        }
    }
}

private class SpaceBelow(
    private val field: Float,
    private val space: Float,
    private val scroll: ScrollState
) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // When the keyboard opens, Compose first asks about the size that the page had before. It keeps only a field in
        // view that was in view then. Without space below it was, too, such as the last one of the page.
        val wasLarger = containerSize > scroll.viewportSize
        // While the user types, only the line in the middle of the field asks for it
        val around = ((field - size) / 2).coerceAtLeast(0f)
        val top = offset - around
        val hiddenBelow = offset + size + around + (if (wasLarger) 0f else space) - containerSize
        // The top matters most when not everything fits
        val distance = if (top < 0) top else hiddenBelow.coerceIn(0f, top)
        // With a frame and a label, it is not exactly the middle. For that, the page must not move while the user types.
        val isTooLittle = around > 0 && abs(distance) < field / 10
        return if (isTooLittle) 0f else distance
    }
}
