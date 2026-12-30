package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class NoteOfDayTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val calendar by lazy { CalendarOnScreen(app) }
    private val note
        get() = app.onNode(hasSetTextAction() and hasText(text(R.string.logging_note_of_day)))

    @Test
    fun `is saved while it is typed, and a Workout with nothing else keeps it at Finish`() {
        calendar.show()

        note.performScrollTo().performTextInput("출장지 헬스장")
        note.performTextInput("\n천천히 내려가기")
        assertEquals("출장지 헬스장\n천천히 내려가기", calendar.saved().note)

        app.onNode(hasText(text(R.string.finish))).performClick()
        val message = hasText(text(R.string.finish_nothing_ticked))
        app.waitUntilExactlyOneExists(message, WAIT_LIMIT)
        note.assertTextContains("출장지 헬스장\n천천히 내려가기")
        assertEquals("출장지 헬스장\n천천히 내려가기", calendar.saved().note)
        assertEquals(false, calendar.saved().finished)
    }

    @Test
    fun `stays with its date when a day button is tapped while the field has the focus`() {
        val yesterday = calendar.today.minusDays(1)
        calendar.show(others = listOf(Workout(yesterday, note = "천천히 내려가기")))
        note.performScrollTo().performTextInput("출장지 헬스장")
        note.assertIsFocused()

        goBy(R.string.calendar_previous_day)
        app.waitUntilExactlyOneExists(hasText("천천히 내려가기"), WAIT_LIMIT)
        note.performScrollTo().performTextInput("\n벨트 없이")
        note.assertIsFocused()
        assertEquals("천천히 내려가기\n벨트 없이", calendar.saved(yesterday).note)

        goBy(R.string.calendar_next_day)
        app.waitUntilExactlyOneExists(hasText("출장지 헬스장"), WAIT_LIMIT)
        assertEquals("출장지 헬스장", calendar.saved().note)
        assertEquals("천천히 내려가기\n벨트 없이", calendar.saved(yesterday).note)
    }

    private fun goBy(@StringRes button: Int) =
        app.onNode(hasContentDescription(text(button))).performClick()

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
