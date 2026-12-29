package com.bigsky033.monkmode.app

import androidx.annotation.StringRes
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ExperimentalTestApi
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
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Runs the whole app, with a database that refuses to save. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class NotSavedDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun `says that something was not saved, and lets the user try again, in English`() {
        failAndTryAgain("Not saved")
    }

    @Test
    @Config(qualifiers = "ko")
    fun `says that something was not saved, and lets the user try again, in Korean`() {
        failAndTryAgain("저장하지 못했습니다")
    }

    @Test
    fun `stays above an open sheet when Android recreates the screen`() {
        failToCreate()
        waitFor(text(R.string.not_saved))
        assertTrue(isOnTop(text(R.string.not_saved)))

        app.activityRule.scenario.recreate()

        waitFor(text(R.string.not_saved))
        waitFor(text(R.string.create_exercise_create))
        assertTrue(isOnTop(text(R.string.not_saved)))
    }

    private fun failAndTryAgain(message: String) {
        failToCreate()
        waitFor(message)
        app.onNodeWithText(text(R.string.ok)).performClick()
        app.waitUntilDoesNotExist(hasText(message), WAIT_LIMIT)

        // What was typed is still there
        changeDatabase("DROP TRIGGER refuse")
        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()
        app.waitUntilDoesNotExist(hasText(text(R.string.create_exercise_create)), WAIT_LIMIT)
        waitFor("Leg Press")
    }

    private fun failToCreate() {
        app.onNode(hasText(text(R.string.tab_exercises)) and isSelectable()).performClick()
        waitFor(text(R.string.exercises_empty))
        app.onNode(hasSetTextAction()).performTextReplacement("Leg Press")
        waitFor(text(R.string.exercises_create, "Leg Press"))
        app.onNodeWithText(text(R.string.exercises_create, "Leg Press")).performClick()
        changeDatabase(
            "CREATE TRIGGER refuse BEFORE INSERT ON exercise " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()
    }

    /** Each dialog and sheet has its own window, and Android puts a new one above the others. */
    private fun isOnTop(text: String): Boolean {
        val root = app.onNodeWithText(text).fetchSemanticsNode().root as ViewRootForTest
        return root.view.rootView == ShadowDialog.getLatestDialog().window?.decorView
    }

    private fun changeDatabase(sql: String) {
        val file = app.activity.getDatabasePath("gym-log.db")
        BundledSQLiteDriver().open(file.path).use { it.execSQL(sql) }
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
