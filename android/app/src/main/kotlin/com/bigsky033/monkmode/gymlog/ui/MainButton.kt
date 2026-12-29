package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver

/** The wide button for what a screen or sheet is there for. */
@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        // Material makes both colors so transparent that the text is hard to read. This is its gray on a card, but
        // the same on every background.
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = colors.onSurface.copy(alpha = 0.1f)
                .compositeOver(colors.surfaceContainer),
            disabledContentColor = colors.onSurfaceVariant
        )
    ) {
        Text(text)
    }
}
