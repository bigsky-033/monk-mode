package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    /** Creates the Exercise, too, if there is none with this name. Its entry is on the page then. */
    fun addExercise(name: String, isNew: Boolean = true) {
        fun count() = app.onAllNodes(titleOf(name)).fetchSemanticsNodes().size
        val before = count()
        val button = hasText(text(R.string.logging_add_exercise_button))
        waitFor(button)
        app.onNode(button).performScrollTo().performClick()
        type(R.string.exercises_search, name)
        if (isNew) {
            tap(hasText(text(R.string.exercises_create, name)))
            tap(hasText(text(R.string.create_exercise_create)))
        } else {
            // Not the one that is already on the page behind the list
            tap(hasText(name) and hasClickAction() and hasSetTextAction().not())
        }
        waitUntilGone(hasText(text(R.string.logging_add_exercise)))
        // The catalog can bring a new Exercise a moment later than the Routine
        waitUntil { count() == before + 1 }
    }

    fun openMenuOf(name: String) {
        // Longer than a double tap. Right after a change, the list ignores taps.
        app.mainClock.advanceTimeBy(1_000)
        val button = hasContentDescription(text(R.string.menu_of, name))
        waitFor(button)
        app.onNode(button).performScrollTo().performClick()
        waitFor(hasContentDescription(text(R.string.close)))
    }

    fun goBack() = tap(hasContentDescription(text(R.string.back)))

    fun closeSheet() {
        tap(hasContentDescription(text(R.string.close)))
        waitUntilGone(hasContentDescription(text(R.string.close)))
    }

    /** The field in the entry at this [place], counted from 0. */
    fun field(@StringRes label: Int, place: Int): SemanticsNodeInteraction =
        app.onAllNodes(hasSetTextAction() and hasText(text(label)))[place]

    fun type(@StringRes label: Int, text: String) {
        val field = hasSetTextAction() and hasText(text(label))
        waitFor(field)
        app.onNode(field).performTextReplacement(text)
    }

    /** From top to bottom, those of the [names] that are on the page or in the list. */
    fun orderOf(vararg names: String): List<String> = names
        .mapNotNull { name ->
            app.onAllNodesWithText(name).fetchSemanticsNodes().firstOrNull()?.let {
                name to it.positionInRoot.y
            }
        }
        .sortedBy { (_, y) -> y }
        .map { (name) -> name }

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
