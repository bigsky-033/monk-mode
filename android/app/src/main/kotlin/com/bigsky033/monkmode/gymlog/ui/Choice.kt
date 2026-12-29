package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** One of several [options], all visible at once, below their [label]. */
@Composable
fun <T> Choice(
    label: String,
    options: List<T>,
    selected: T,
    text: @Composable (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(Modifier.selectableGroup()) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        ChoiceOptions(options, selected, text, onSelect)
    }
}

/**
 * Only the [options] of a [Choice], for a screen that shows the label somewhere else. Put both into one
 * [selectableGroup]: two choices can have the same option, and then the label tells them apart.
 */
@Composable
fun <T> ChoiceOptions(
    options: List<T>,
    selected: T?,
    text: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            OptionChip(
                text = text(option),
                isSelected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.semantics { role = Role.RadioButton }
            )
        }
    }
}

/** A pill while the text has one line. With more lines, the corners still leave room for the text. */
val ChipShape = RoundedCornerShape(24.dp)

/** Something that is on or off. A screen reader calls it a checkbox, unless the [modifier] gives it another role. */
@Composable
fun OptionChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) = FilterChip(
    selected = isSelected,
    onClick = onClick,
    label = { Text(text) },
    modifier = modifier,
    shape = ChipShape,
    colors = FilterChipDefaults.filterChipColors(
        labelColor = MaterialTheme.colorScheme.onSurface,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
    )
)
