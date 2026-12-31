package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT

/** Does with Routines what a user does, in the running [app]. */
@OptIn(ExperimentalTestApi::class)
class RoutineRobot(private val app: AndroidComposeTestRule<*, out ComponentActivity>) {
    fun openTab(@StringRes label: Int = R.string.tab_routines) =
        tap(hasText(text(label)) and isSelectable())

    /** Its page is open then. */
    fun createRoutine(name: String) {
        tap(hasText(text(R.string.routines_new_button)))
        type(R.string.routine_name, name)
        tap(hasText(text(R.string.routines_create)))
        waitFor(titleOf(name))
        waitUntilGone(hasText(text(R.string.routines_create)))
    }

    fun goBack() = tap(hasContentDescription(text(R.string.back)))

    fun closeSheet() {
        tap(hasContentDescription(text(R.string.close)))
        waitUntilGone(hasContentDescription(text(R.string.close)))
    }

    fun type(@StringRes label: Int, text: String) {
        val field = hasSetTextAction() and hasText(text(label))
        waitFor(field)
        app.onNode(field).performTextReplacement(text)
    }

    fun titleOf(name: String) = isHeading() and hasText(name)

    fun tap(@StringRes id: Int) = tap(hasText(text(id)))

    fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    fun waitFor(matcher: SemanticsMatcher) = app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    fun waitUntilGone(matcher: SemanticsMatcher) = app.waitUntilDoesNotExist(matcher, WAIT_LIMIT)

    fun waitUntil(condition: () -> Boolean) = app.waitUntil(WAIT_LIMIT, condition)

    fun text(@StringRes id: Int, vararg arguments: Any): String =
        app.activity.getString(id, *arguments)
}
