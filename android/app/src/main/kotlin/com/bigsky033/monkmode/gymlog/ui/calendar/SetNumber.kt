package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R

/**
 * The [number] of a Set, or a W for a Warm-up Set. A tap marks a Warm-up Set, or takes the mark away. A screen reader
 * says the word instead of the W, and what the tap does.
 */
@Composable
fun SetNumber(number: Int?, onMark: (warmUp: Boolean) -> Unit) {
    val isWarmUp = number == null
    val name = setName(number)
    val tap = stringResource(
        if (isWarmUp) R.string.logging_unmark_warm_up else R.string.logging_mark_warm_up
    )
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(NumberWidth)
            .clip(RoundedCornerShape(12.dp))
            .semantics { onClick(tap, action = null) }
            // Not a button, so that a screen reader says the change after a tap
            .toggleable(isWarmUp, role = Role.Checkbox, onValueChange = onMark),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = number?.toString() ?: "W",
            modifier = Modifier.semantics { contentDescription = name },
            color = if (isWarmUp) colors.primary else colors.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** What a Set is called. A Warm-up Set has no [number]. */
@Composable
fun setName(number: Int?): String = number?.let { stringResource(R.string.logging_set_number, it) }
    ?: stringResource(R.string.logging_warm_up_set)

/**
 * What a screen reader says about something in a Set. The text [withNumber] has a place for the [number], and
 * [inWarmUp] is the thing alone.
 */
@Composable
fun ofSet(number: Int?, @StringRes withNumber: Int, @StringRes inWarmUp: Int): String =
    number?.let { stringResource(withNumber, it) }
        ?: stringResource(R.string.logging_of_warm_up, stringResource(inWarmUp))
