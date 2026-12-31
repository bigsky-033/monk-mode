package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** A Routine to tap on. The [detail] is below its [name], and a [menu] next to them. */
@Composable
fun RoutineCard(
    name: String,
    detail: String,
    onClick: () -> Unit,
    menu: @Composable (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        // Surface does not say it by itself
        modifier = Modifier.semantics { role = Role.Button },
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceBright,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = if (menu == null) 16.dp else 0.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = detail,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            menu?.invoke()
        }
    }
}
