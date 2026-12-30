package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.gymlog.domain.ValueColumn

internal val TickSize = 48.dp

/**
 * Places the [number] of a Set, a field for each of its [columns], and its [tick]. The names above the fields use it
 * too, so that each one is above its own field.
 */
@Composable
fun SetLayout(
    columns: List<ValueColumn>,
    modifier: Modifier = Modifier,
    number: @Composable () -> Unit,
    tick: @Composable () -> Unit = {},
    field: @Composable (ValueColumn, Modifier) -> Unit
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(40.dp), Alignment.Center) { number() }
        columns.forEach { key(it) { field(it, Modifier.weight(1f)) } }
        if (columns.isEmpty()) Spacer(Modifier.weight(1f))
        Box(Modifier.width(TickSize)) { tick() }
    }
}
