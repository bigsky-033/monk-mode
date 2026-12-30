package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import com.bigsky033.monkmode.R

/**
 * The name of a Part in a Superset. It is always complete, however many lines it needs, because two names can differ
 * only at their end. A screen reader says the [spokenName] instead.
 */
@Composable
fun PartName(
    name: String,
    modifier: Modifier = Modifier,
    spokenName: String = name,
    textAlign: TextAlign = TextAlign.Center
) {
    Text(
        text = name,
        modifier = modifier.semantics { contentDescription = spokenName },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        style = MaterialTheme.typography.bodySmall.copy(hyphens = Hyphens.Auto)
    )
}

/** What a screen reader says about something that belongs to a Part. Without a [partName], only the [description]. */
@Composable
fun ofPart(partName: String?, description: String): String =
    partName?.let { stringResource(R.string.logging_of_part, it, description) } ?: description
