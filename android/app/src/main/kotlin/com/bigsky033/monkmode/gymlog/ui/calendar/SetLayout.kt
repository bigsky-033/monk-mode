package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ValueColumn
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.fitsOneRow

internal val TickSize = 48.dp
private val Gap = Arrangement.spacedBy(6.dp)

/** From the edge of the card, so that the number is large enough to tap without taking room from the fields. */
internal val NumberWidth = 48.dp

/** Between the edge of the card and everything else in it. */
internal val CardPadding = 8.dp

/**
 * Places the [number] of a Set, a field for each column of the [exercise], the button of its [menu], and its [tick]. The
 * names above the fields use it too, so that each one is above its own field.
 *
 * Everything that is no field has only the width that a tap needs. On a small phone, three fields are just wide enough
 * then for the names above them, also with the largest text.
 */
@Composable
fun SetLayout(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    number: @Composable () -> Unit,
    menu: @Composable () -> Unit = {},
    tick: @Composable () -> Unit = {},
    field: @Composable (ValueColumn, Modifier) -> Unit
) {
    Row(
        modifier = modifier.padding(end = CardPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(NumberWidth), Alignment.Center) { number() }
        if (exercise.fitsOneRow) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Gap,
                verticalAlignment = Alignment.CenterVertically
            ) {
                exercise.columns.forEach { key(it) { field(it, Modifier.weight(1f)) } }
            }
            Box(Modifier.width(TickSize)) { menu() }
            Box(Modifier.width(TickSize)) { tick() }
        } else {
            Lines(exercise, Modifier.weight(1f).padding(end = 6.dp), field)
            // One above the other. The Set has the height for it, and the names of the Parts need the width.
            Column(Modifier.width(TickSize)) {
                menu()
                tick()
            }
        }
    }
}

/** The lines of a Superset. A Shared Weight has the first one, and then each Part. */
@Composable
private fun Lines(
    exercise: Exercise,
    modifier: Modifier,
    field: @Composable (ValueColumn, Modifier) -> Unit
) {
    val (shared, own) = exercise.columns.partition { it.parts.size > 1 }
    Column(modifier, verticalArrangement = Gap) {
        if (shared.isNotEmpty()) {
            Line(stringResource(R.string.logging_shared_weight), shared, field)
        }
        exercise.parts.forEachIndexed { index, part ->
            Line(part.name, own.filter { index in it.parts }, field)
        }
    }
}

/** Each line has room for three fields. If there are less, the [name] is in front of them. */
@Composable
private fun Line(
    name: String,
    columns: List<ValueColumn>,
    field: @Composable (ValueColumn, Modifier) -> Unit
) {
    val free = 3 - columns.size
    val fields: @Composable RowScope.() -> Unit = {
        columns.forEach { key(it) { field(it, Modifier.weight(1f)) } }
    }
    // Next to the fields, a large text would break in the middle of its words
    if (free == 0 || LocalDensity.current.fontScale > 1.3f) {
        Column {
            PartName(name, textAlign = TextAlign.Start)
            Row(horizontalArrangement = Gap, verticalAlignment = Alignment.CenterVertically) {
                fields()
                repeat(free) { Spacer(Modifier.weight(1f)) }
            }
        }
    } else {
        Row(horizontalArrangement = Gap, verticalAlignment = Alignment.CenterVertically) {
            PartName(name, Modifier.weight(free.toFloat()), textAlign = TextAlign.Start)
            // Only for its gap, so that the fields of all lines have the same width
            repeat(free - 1) { Spacer(Modifier) }
            fields()
        }
    }
}
