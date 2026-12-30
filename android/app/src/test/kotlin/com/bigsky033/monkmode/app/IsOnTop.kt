package com.bigsky033.monkmode.app

import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onNodeWithText
import org.robolectric.shadows.ShadowDialog

/** Each dialog and sheet has its own window, and Android puts a new one above the others. */
fun SemanticsNodeInteractionsProvider.isOnTop(text: String): Boolean {
    val root = onNodeWithText(text).fetchSemanticsNode().root as ViewRootForTest
    return root.view.rootView == ShadowDialog.getLatestDialog().window?.decorView
}
