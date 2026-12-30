package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.ChipShape

/** Something to export, with a button for each way. They are below the text if they do not fit next to it. */
@Composable
fun ExportRow(label: String, description: String, onSave: () -> Unit, onShare: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.padding(top = 4.dp, end = 16.dp, bottom = 4.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportButton(stringResource(R.string.export_save), label, onSave)
            ExportButton(stringResource(R.string.export_share), label, onShare)
        }
    }
    HorizontalDivider()
}

/** Every row has the same buttons, so a screen reader also says [what] they are for. */
@Composable
private fun ExportButton(text: String, what: String, onClick: () -> Unit) {
    val spoken = stringResource(R.string.export_button_spoken, what, text)
    AssistChip(
        onClick = onClick,
        label = { Text(text) },
        modifier = Modifier.semantics { contentDescription = spoken },
        shape = ChipShape
    )
}
