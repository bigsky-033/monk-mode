package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ExercisesRestoreTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    fun `keeps the search`() {
        openExercises()
        search("Leg Press")
        waitFor("+ Create exercise “Leg Press”")

        endAndRestart()

        app.onNode(hasSetTextAction() and hasText("Leg Press")).assertExists()
        waitFor("+ Create exercise “Leg Press”")
    }

    @Test
    fun `keeps what was entered for a new Exercise`() {
        openExercises()
        search("Leg")
        waitFor("+ Create exercise “Leg”")
        app.onNodeWithText("+ Create exercise “Leg”").performClick()
        app.onNode(hasSetTextAction() and hasText("Name")).performTextReplacement("Leg Press")
        app.onNodeWithText("lb").performClick()

        endAndRestart()

        app.onNodeWithText("lb").assertIsSelected()
        app.onNode(hasSetTextAction() and hasText("Name")).assert(hasText("Leg Press"))
        app.onNodeWithText("Time").performClick()

        endAndRestart()

        app.onNodeWithText("Time").assertIsSelected()
        app.onNodeWithText("Create").performClick()
        waitFor("Leg Press")
    }

    @Test
    fun `keeps the filter, and on the page of an Exercise the half typed text`() {
        openExercises()
        create("Leg Press")
        create("Plank")
        tap("Leg Press")
        waitFor("+ New tag")
        app.onNodeWithText("+ New tag").performScrollTo().performClick()
        type("Tag", "Mach")

        endAndRestart()

        type("Tag", "Machine", typed = "Mach")
        tap("Add")
        app.waitUntilDoesNotExist(hasText("Add"), WAIT_LIMIT)
        type("Fixed note", "seat 4")
        // The app can end before the note is in the database
        endAndRestart()

        waitFor("seat 4")
        app.onNodeWithContentDescription("Back").performClick()
        tap("Machine")
        app.waitUntilDoesNotExist(hasText("Plank"), WAIT_LIMIT)

        endAndRestart()

        waitFor("Leg Press")
        app.onNodeWithText("Machine").assertIsSelected()
        app.onNodeWithText("Plank").assertDoesNotExist()
    }

    @Test
    fun `keeps the search for the Exercise to merge with, and the question about it`() {
        openExercises()
        create("Leg Press")
        create("Leg extension")
        tap("Leg extension")
        waitFor("Merge with another exercise")
        app.onNodeWithText("Merge with another exercise").performScrollTo().performClick()
        waitFor("Choose the exercise that stays")
        type("Search by name or alias", "Press")

        endAndRestart()

        waitFor("Press")
        tap("Leg Press")
        waitFor("Merge “Leg extension” into “Leg Press”?")

        endAndRestart()

        waitFor("Merge “Leg extension” into “Leg Press”?")
    }

    private fun create(name: String) {
        search(name)
        tap("+ Create exercise “$name”")
        tap("Create")
        waitFor(name)
    }

    private fun type(label: String, text: String, typed: String = "") {
        val field = hasSetTextAction() and hasText(label) and hasText(typed, substring = true)
        app.waitUntilExactlyOneExists(field, WAIT_LIMIT)
        app.onNode(field).performTextReplacement(text)
    }

    private fun tap(text: String) {
        waitFor(text)
        app.onNodeWithText(text).performClick()
    }

    private fun openExercises() {
        activity.setup()
        app.onNode(hasText("Exercises") and isSelectable()).performClick()
    }

    private fun endAndRestart() {
        app.waitForIdle()
        activity = activity.endAndRestart()
        app.waitForIdle()
    }

    private fun search(name: String) = app.onNode(hasSetTextAction()).performTextReplacement(name)

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)
}
