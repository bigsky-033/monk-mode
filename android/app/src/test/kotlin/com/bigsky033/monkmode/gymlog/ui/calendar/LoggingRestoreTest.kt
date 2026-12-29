package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
@Config(qualifiers = "en-w360dp-h640dp")
class LoggingRestoreTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    fun `keeps the open entry`() {
        activity.setup()
        tap("Start empty")
        create("Leg Press")
        tap("+ Add exercise")
        create("Leg Curl")

        endAndRestart()

        // Without the saved state, this entry would be open, because it is the first with a Set that is not ticked
        waitFor(hasText("Leg Press") and hasText("0/1"))
    }

    @Test
    fun `keeps the open search`() {
        activity.setup()
        tap("Start empty")
        waitFor("Search by name or alias")
        search("Leg Press")

        endAndRestart()

        waitFor("+ Create exercise “Leg Press”")
        app.onNode(hasSetTextAction() and hasText("Leg Press")).assertExists()
    }

    private fun create(exercise: String) {
        waitFor("Search by name or alias")
        search(exercise)
        tap("+ Create exercise “$exercise”")
        tap("Create")
        app.waitUntilDoesNotExist(hasText("Add exercise"), WAIT_LIMIT)
        waitFor(exercise)
    }

    private fun search(name: String) = app.onNode(
        hasSetTextAction() and hasText("Search by name or alias")
    ).performTextReplacement(name)

    private fun endAndRestart() {
        app.waitForIdle()
        activity = activity.endAndRestart()
        app.waitForIdle()
    }

    private fun tap(text: String) {
        waitFor(text)
        app.onNodeWithText(text).performClick()
    }

    private fun waitFor(text: String) = waitFor(hasText(text))

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
