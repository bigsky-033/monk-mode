package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.answerBackupOffer
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class WriteNotesTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    @Config(qualifiers = "+en")
    fun `every kind of note is in the reading view, in English`() = writeNotes()

    @Test
    @Config(qualifiers = "+ko")
    fun `every kind of note is in the reading view, in Korean`() = writeNotes()

    private fun writeNotes() {
        answerBackupOffer()
        activity.setup()
        startWith("Back squat")
        field(text(R.string.logging_weight_of_set, 1)).performTextInput("62.5")
        field(text(R.string.logging_reps_of_set, 1)).performTextInput("4")
        tap(hasContentDescription(text(R.string.logging_tick_of_set, 1)))

        // Android can end the app at any moment. Every text is still there then, and so is the menu it is typed into.
        tap(hasContentDescription(text(R.string.menu_of, text(R.string.logging_set_number, 1))))
        write(R.string.logging_label, "와이드")
        write(R.string.logging_note, "벨트 없이")
        restart()
        field(text(R.string.logging_label)).assertTextContains("와이드")
        field(text(R.string.logging_note)).assertTextContains("벨트 없이")
        close()

        tap(hasContentDescription(text(R.string.menu_of, "Back squat")))
        write(R.string.logging_note, "천천히 내려가기")
        restart()
        field(text(R.string.logging_note)).assertTextContains("천천히 내려가기")
        close()

        write(R.string.logging_note_of_day, "출장지 헬스장")
        restart()
        field(text(R.string.logging_note_of_day)).assertTextContains("출장지 헬스장")

        tap(hasText(text(R.string.finish)))
        waitFor(hasText(text(R.string.workout_edit)))
        listOf("와이드 62.5 × 4 벨트 없이", "천천히 내려가기", "출장지 헬스장").forEach {
            app.onNode(hasText(it)).assertExists()
        }
    }

    private fun write(@StringRes label: Int, text: String) {
        field(text(label)).performScrollTo().performTextInput(text)
    }

    private fun restart() {
        app.waitForIdle()
        activity = activity.endAndRestart()
        app.waitForIdle()
    }

    private fun close() {
        val close = hasContentDescription(text(R.string.close))
        tap(close)
        app.waitUntilDoesNotExist(close, WAIT_LIMIT)
    }

    private fun startWith(exercise: String) {
        tap(hasText(text(R.string.calendar_start_empty)))
        field(text(R.string.exercises_search)).performTextReplacement(exercise)
        tap(hasText(text(R.string.exercises_create, exercise)))
        tap(hasText(text(R.string.create_exercise_create)))
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
    }

    private fun field(label: String) = (hasSetTextAction() and hasText(label)).let {
        waitFor(it)
        app.onNode(it)
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
