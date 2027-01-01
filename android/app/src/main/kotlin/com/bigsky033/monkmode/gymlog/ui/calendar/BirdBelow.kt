package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.bigsky033.monkmode.gymlog.ui.Bird
import com.bigsky033.monkmode.gymlog.ui.BirdPose

/**
 * The bird in the middle of what the [content] leaves empty below it. The content is always where it would be without the
 * bird, which is left out when there is not enough room.
 *
 * The [emptyEnd] is what the content itself keeps empty at its end. Content that fills the screen leaves nothing empty,
 * because it can go on further down. Without [isAllInSight], there is no bird either, because it could be cut off.
 */
@Composable
fun BirdBelow(
    pose: BirdPose,
    emptyEnd: Dp,
    isAllInSight: () -> Boolean,
    content: @Composable () -> Unit
) {
    Layout(
        contents = listOf(content, { Bird(pose) }),
        modifier = Modifier.fillMaxSize()
    ) { (above, below), constraints ->
        val contents = above.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val bird = below.single().measure(Constraints())
        val height = contents.maxOf { it.height }
        val end = height - emptyEnd.roundToPx()
        val room = if (height < constraints.maxHeight) constraints.maxHeight - end else 0
        layout(constraints.maxWidth, constraints.maxHeight) {
            contents.forEach { it.place(0, 0) }
            val fits = bird.height <= room && bird.width <= constraints.maxWidth
            if (fits && isAllInSight()) {
                bird.place((constraints.maxWidth - bird.width) / 2, end + (room - bird.height) / 2)
            }
        }
    }
}
