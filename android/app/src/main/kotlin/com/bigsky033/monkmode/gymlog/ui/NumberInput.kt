package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Shape = RoundedCornerShape(10.dp)

/**
 * A field for one number. When it gets the focus, the number is selected, so typing replaces it.
 *
 * It has no visible name. A screen reader says its [label].
 */
@Composable
fun NumberInput(
    text: TextInputState,
    label: String,
    modifier: Modifier = Modifier,
    /** Whether the number counts already. It then looks like a text, but can still be changed. */
    isDone: Boolean = false,
    hasDecimals: Boolean = false,
    /** What the Done key does. Without it, the keyboard has a Next key. */
    onDone: (() -> Unit)? = null
) {
    LaunchedEffect(text.isFocused) {
        // Again, because the tap that gave the focus has placed the cursor since then
        if (text.isFocused) text.selectToReplace()
    }
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = text.text,
        modifier = modifier
            .onFocusChanged {
                // At once, because the next key press can come before an effect runs
                if (it.isFocused && !text.isFocused) text.selectToReplace()
                text.isFocused = it.isFocused
            }
            .semantics { this.text = AnnotatedString(label) },
        inputTransformation = text.inputTransformation,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = if (isDone || text.isFocused) colors.onSurface else colors.onSurfaceVariant,
            fontSize = 20.sp,
            fontWeight = if (isDone) FontWeight.Bold else null,
            // All digits have the same width
            fontFeatureSettings = "tnum",
            textAlign = TextAlign.Center
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (hasDecimals) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done
        ),
        onKeyboardAction = { performDefaultAction -> onDone?.invoke() ?: performDefaultAction() },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.primary),
        decorator = { field ->
            val hasBox = !isDone || text.isFocused
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .background(
                        if (hasBox) colors.surfaceContainerLowest else Color.Transparent,
                        Shape
                    )
                    .border(
                        width = if (text.isFocused) 2.dp else 1.dp,
                        color = when {
                            text.isFocused -> colors.primary
                            hasBox -> colors.outline
                            else -> Color.Transparent
                        },
                        shape = Shape
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                field()
            }
        }
    )
}
