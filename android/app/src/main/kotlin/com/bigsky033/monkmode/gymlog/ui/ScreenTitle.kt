package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R

/**
 * The line at the top of a screen that says where you are. A screen above a tab also has a button for [onBack], and can
 * have another [button] at the end.
 *
 * It says [shortText] instead when the [text] does not fit on one line. A [detail] is small, below the text.
 *
 * With [isLive], a screen reader says the [text] again when it changes.
 */
@Composable
fun ScreenTitle(
    text: String,
    onBack: (() -> Unit)? = null,
    shortText: String = text,
    detail: String? = null,
    isLive: Boolean = false,
    button: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            // The arrow has its own space around it, so both kinds start at the same place
            .padding(start = if (onBack == null) 16.dp else 4.dp, end = 4.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.back), stringResource(R.string.back))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).padding(end = 12.dp)) {
            val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            val title = if (fitsOnOneLine(text, style)) text else shortText
            Column {
                Text(
                    text = title,
                    modifier = Modifier.semantics {
                        heading()
                        if (isLive) liveRegion = LiveRegionMode.Polite
                    },
                    style = style
                )
                if (detail != null) {
                    Text(
                        text = detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        button()
    }
}

/** On two lines, a long word or a Korean one can break in the middle. */
@Composable
fun BoxWithConstraintsScope.fitsOnOneLine(text: String, style: TextStyle): Boolean =
    rememberTextMeasurer().measure(text, style).size.width <= constraints.maxWidth
