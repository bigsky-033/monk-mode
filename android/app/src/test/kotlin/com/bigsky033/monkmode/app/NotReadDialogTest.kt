package com.bigsky033.monkmode.app

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with a database whose Exercises and Routines cannot be read. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class NotReadDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun `says once that the gym log could not be read, in English`() =
        failAndGoOn("The app could not read your workouts. Close it, then open it again.")

    @Test
    @Config(qualifiers = "ko")
    fun `says once that the gym log could not be read, in Korean`() =
        failAndGoOn("운동 기록을 불러오지 못했습니다. 앱을 종료한 뒤 다시 열어 주세요.")

    private fun failAndGoOn(message: String) {
        open(R.string.tab_exercises)
        waitFor(text(R.string.exercises_empty))
        app.onNode(hasSetTextAction()).performTextReplacement("Leg Press")
        waitFor(text(R.string.exercises_create, "Leg Press"))
        changeDatabase("ALTER TABLE exercise RENAME TO gone", "ALTER TABLE routine RENAME TO lost")

        // The screen still has what it has read, until something changes
        open(R.string.tab_routines)
        waitFor(message)
        app.onNodeWithText(text(R.string.ok)).performClick()
        app.waitUntilDoesNotExist(hasText(message), WAIT_LIMIT)

        // The next one fails, too
        app.activityRule.scenario.recreate()
        open(R.string.tab_exercises)
        app.onNodeWithText(message).assertDoesNotExist()

        changeDatabase("ALTER TABLE gone RENAME TO exercise", "ALTER TABLE lost RENAME TO routine")
        waitFor(text(R.string.exercises_empty))
    }

    private fun open(@StringRes tab: Int) {
        app.onNode(hasText(text(tab)) and isSelectable()).performClick().assertIsSelected()
    }

    private fun changeDatabase(vararg changes: String) {
        val file = app.activity.getDatabasePath("gym-log.db")
        BundledSQLiteDriver().open(file.path).use { changes.forEach(it::execSQL) }
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
