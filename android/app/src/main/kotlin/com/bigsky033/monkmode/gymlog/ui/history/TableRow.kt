package com.bigsky033.monkmode.gymlog.ui.history

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * One row of a table that scrolls [sideways] as a whole. The [first] cell stays in place, and covers the [others] when
 * they move below it. Each cell gets the width of its column.
 */
@Composable
fun TableRow(
    widths: List<Int>,
    sideways: ScrollState,
    modifier: Modifier = Modifier,
    alignment: Alignment.Vertical = Alignment.Top,
    first: @Composable () -> Unit,
    others: @Composable () -> Unit
) {
    val background = MaterialTheme.colorScheme.background
    val line = MaterialTheme.colorScheme.outline
    val inPlace = @Composable {
        Box(
            modifier = Modifier
                .background(background)
                .drawBehind {
                    // Otherwise 2.5 could be the rest of 62.5
                    if (sideways.value > 0) {
                        val x = size.width
                        drawLine(line, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                    }
                },
            contentAlignment = Alignment.Start + alignment
        ) {
            first()
        }
    }
    Layout(contents = listOf(inPlace, others), modifier) { (inPlace, others), _ ->
        val cells = others.zip(widths.drop(1)) { cell, width ->
            cell.measure(Constraints.fixedWidth(width))
        }
        val firstWidth = widths.first()
        val date = inPlace.single().measure(
            Constraints(firstWidth, firstWidth, minHeight = cells.maxOfOrNull { it.height } ?: 0)
        )
        layout(widths.sum(), date.height) {
            // Read only while placing and drawing, so that nothing is measured again while it scrolls
            date.place(sideways.value, 0, zIndex = 1f)
            cells.fold(firstWidth) { x, cell ->
                cell.place(x, alignment.align(cell.height, date.height))
                x + cell.width
            }
        }
    }
}
