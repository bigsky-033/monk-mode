package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class CalendarDateTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val clock = TestClock(LocalDate.of(2027, 1, 4).atTime(23, 59))

    @Test
    @Config(qualifiers = "en")
    fun `shows the date in English`() = assertShows("Monday, January 4")

    @Test
    @Config(qualifiers = "ko")
    fun `shows the date in Korean`() = assertShows("1월 4일 월요일")

    @Test
    @Config(qualifiers = "fr")
    fun `the date is in English on a phone in any other language, like the rest of the app`() =
        assertShows("Monday, January 4")

    @Test
    @Config(qualifiers = "en")
    fun `shows the new day when the app comes to the front again`() {
        assertShows("Monday, January 4")
        app.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock.time = clock.time.plusHours(8)

        app.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        waitFor("Tuesday, January 5")
    }

    private fun assertShows(date: String) {
        val database = inMemoryDatabase()
        val writes = WriteQueue()
        val viewModel = CalendarViewModel(
            SavedStateHandle(),
            WorkoutStore(database, writes, clock),
            CatalogStore(database, writes),
            clock
        )
        app.runOnUiThread { app.activity.setContent { CalendarScreen(viewModel) } }
        waitFor(date)
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)
}
