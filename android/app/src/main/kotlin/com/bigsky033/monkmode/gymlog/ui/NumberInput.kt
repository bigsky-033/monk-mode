package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

private val Shape = RoundedCornerShape(10.dp)

/** Says something about a number. A screen reader says the [spokenText] instead of the [text]. */
data class SmallText(val text: String, val spokenText: String)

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
    /** Whether it may be only a suggestion so far, like the values of last time. It is paler then. */
    isSuggestion: Boolean = !isDone,
    hasDecimals: Boolean = false,
    /** Stands below the number. */
    smallText: SmallText? = null,
    /** What the Done key does. Without it, the keyboard has a Next key. */
    onDone: (() -> Unit)? = null
) {
    if (text.isFocused) {
        LaunchedEffect(Unit) {
            // Again, because the tap that gave the focus has placed the cursor since then
            text.selectToReplace()
        }
        LoseFocusWithKeyboard()
    }
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.copy(
        color = if (isSuggestion && !text.isFocused) colors.onSurfaceVariant else colors.onSurface,
        fontSize = 20.sp,
        fontWeight = if (isDone) FontWeight.Bold else null,
        // A part of the font size, so that it shrinks with it
        letterSpacing = 0.025.em,
        // All digits have the same width
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center
    )
    var space by remember { mutableIntStateOf(0) }
    WithKeyboardConnection(text) {
        BasicTextField(
            state = text.text,
            modifier = modifier
                .onFocusChanged {
                    // At once, because the next key press can come before an effect runs
                    if (it.isFocused && !text.isFocused) text.startToReplace()
                    text.isFocused = it.isFocused
                },
            inputTransformation = text.inputTransformation,
            textStyle = style.copy(fontSize = fittingSize(text.text.text, style, space)),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (hasDecimals) KeyboardType.Decimal else KeyboardType.Number,
                imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done
            ),
            onKeyboardAction = { performDefaultAction ->
                onDone?.invoke() ?: performDefaultAction()
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(colors.primary),
            decorator = { field ->
                val hasBox = !isDone || text.isFocused
                Box(
                    modifier = Modifier
                        // Inside of the field, like a visible label. On the field itself, Android would drop it.
                        .semantics { this.text = AnnotatedString(label) }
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
                        .padding(horizontal = 4.dp)
                        .onSizeChanged { space = it.width },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        field()
                        if (smallText != null) TextBelowNumber(smallText, space)
                    }
                }
            }
        )
    }
}

@Composable
private fun TextBelowNumber(smallText: SmallText, space: Int) {
    val style = MaterialTheme.typography.bodySmall
        .copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.03.em)
    Text(
        text = smallText.text,
        modifier = Modifier.semantics { contentDescription = smallText.spokenText },
        color = MaterialTheme.colorScheme.onSurface,
        softWrap = false,
        style = style.copy(fontSize = fittingSize(smallText.text, style, space))
    )
}

/**
 * The size of [style], or a smaller one when the [text] needs more than the [space] of the field. With a large text
 * size, a number would lose its first digit, and `102.25` would look like `02.25`.
 */
@Composable
private fun fittingSize(text: CharSequence, style: TextStyle, space: Int): TextUnit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var size = style.fontSize
    if (space == 0) return size
    // More than once, because Android rounds the width of each digit. So a smaller text can still be a bit too wide.
    repeat(5) {
        val needed = measurer.measure("$text", style.copy(fontSize = size)).size.width
        if (needed <= space) return size
        // In pixels, because Android enlarges a small text more than a big one
        size = with(density) { (size.toPx() * space / needed).toSp() }
    }
    return size
}

/**
 * Takes the focus away when the keyboard closes, and when the user leaves the app. Otherwise the next tap would place
 * the cursor in the number, and a new number would be typed into the old one.
 */
@Composable
private fun LoseFocusWithKeyboard() {
    val focus = LocalFocusManager.current
    val isOpen = isKeyboardOpen()
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(isOpen) {
        if (wasOpen && !isOpen) focus.clearFocus()
        wasOpen = isOpen
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { focus.clearFocus() }
}
