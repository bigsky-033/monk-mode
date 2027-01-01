package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import com.bigsky033.monkmode.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * A sheet on top of a screen, with a [title] and a button to close it. A ViewModel that [content] asks for belongs to
 * the sheet, so the next sheet starts anew.
 *
 * With [hasTypedText], it always has the full height. So the keyboard only covers the empty part at its end, and does not
 * push up what the user looks at, however late it comes. Only the button and Back close it then. A tap next to the sheet
 * is often meant for the keyboard, and would throw away what was typed. Without [canClose], not even those two do.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    hasTypedText: Boolean = false,
    canClose: Boolean = true,
    content: @Composable SheetScope.() -> Unit
) {
    val state = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        // Never half open
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val coroutines = rememberCoroutineScope()
    val scope = remember(state, coroutines) { SheetScope(state, coroutines) }

    // Without the provider, Android would save only the ViewModels of the screen below, and silently not the ones here
    rememberSaveableStateHolder().SaveableStateProvider("sheet") {
        CompositionLocalProvider(
            LocalViewModelStoreOwner provides rememberViewModelStoreOwner()
        ) {
            ModalBottomSheet(
                onDismissRequest = onClose,
                modifier = if (hasTypedText) Modifier.fillMaxHeight() else Modifier,
                sheetState = state,
                sheetGesturesEnabled = !hasTypedText,
                dragHandle = null,
                properties = ModalBottomSheetProperties(
                    shouldDismissOnBackPress = canClose,
                    shouldDismissOnClickOutside = !hasTypedText
                )
            ) {
                Header(title, canClose, onClose = { scope.slideOut(onClose) })
                scope.content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
class SheetScope internal constructor(
    private val state: SheetState,
    private val coroutines: CoroutineScope
) {
    /** Moves the sheet out of the screen, and then calls [then]. */
    fun slideOut(then: () -> Unit) {
        // Undispatched, because otherwise nothing would happen when the screen has just ended
        coroutines.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                state.hide()
            } finally {
                // Also when the user touches the sheet meanwhile, which cancels hide()
                then()
            }
        }
    }
}

@Composable
private fun Header(title: String, canClose: Boolean, onClose: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        IconButton(onClick = onClose, enabled = canClose) {
            Icon(painterResource(R.drawable.close), stringResource(R.string.close))
        }
    }
}
