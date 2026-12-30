package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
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

/** The search for an Exercise to add, after Android has ended the app. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class SearchRestoreTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val calendar by lazy { CalendarOnScreen(app) }

    @Test
    fun `a text in the search is only there again on the same date`() {
        val tomorrow = calendar.today.plusDays(1)
        calendar.show(others = listOf(Workout(tomorrow)))
        calendar.goTo(tomorrow)
        openSearch()
        app.onNode(search).performTextInput("스쿼트")

        // The date that the user has chosen stays for 5 minutes
        calendar.endAndRestart(minutes = 4)
        assertEquals("스쿼트", searchText())

        calendar.endAndRestart(minutes = 6)
        app.onNode(search).assertDoesNotExist()
        openSearch()
        assertEquals("", searchText())
    }

    private val search
        get() = hasSetTextAction() and hasText(text(R.string.exercises_search))

    private fun openSearch() {
        app.onNode(hasText(text(R.string.logging_add_exercise_button))).performClick()
        app.waitUntilExactlyOneExists(search, WAIT_LIMIT)
    }

    private fun searchText() =
        app.onNode(search).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun text(@StringRes id: Int) = app.activity.getString(id)
}
