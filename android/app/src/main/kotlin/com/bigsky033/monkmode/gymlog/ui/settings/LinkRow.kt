package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Opens something else, such as another screen. The [problem] stands out, because the user has to do something. The [button]
 * is below the text if it does not fit next to it.
 */
@Composable
fun LinkRow(
    label: String,
    onClick: () -> Unit,
    description: String? = null,
    problem: String? = null,
    button: (@Composable () -> Unit)? = null
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        LinkText(label, description, problem)
        button?.invoke()
    }
    HorizontalDivider()
}

@Composable
private fun LinkText(label: String, description: String?, problem: String?) {
    Column {
        Text(label, fontWeight = FontWeight.SemiBold)
        if (description != null) {
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (problem != null) {
            Text(
                text = problem,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
