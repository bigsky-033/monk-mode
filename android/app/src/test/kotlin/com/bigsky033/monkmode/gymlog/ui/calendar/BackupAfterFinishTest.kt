package com.bigsky033.monkmode.gymlog.ui.calendar

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivity.IntentForResult

private const val OFFER = "Back up automatically?"
private const val LOST = "Choose a folder again."

/** Runs the whole app. The test takes the place of Android's folder picker. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "+en")
@RunWith(RobolectricTestRunner::class)
class BackupAfterFinishTest {
    @get:Rule
    val app = createEmptyComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @BeforeTest
    fun finishFirstWorkout() {
        documents = TestDocuments.start(folder.root)
        activity.setup()
        tap(hasText("Start empty"))
        node(
            hasSetTextAction() and hasText("Search by name or alias")
        ).performTextReplacement("Back squat")
        tap(hasText("+ Create exercise “Back squat”"))
        tap(hasText("Create"))
        node(hasSetTextAction() and hasText("Reps of set 1")).performTextInput("8")
        tap(hasContentDescription("Done: set 1"))
        tap(hasText("Finish"))
        waitFor(hasText(OFFER))
        app.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun `the message about the Workout is still there after the question`() {
        tap(hasText("Not now"))

        app.waitUntilDoesNotExist(hasText(OFFER), WAIT_LIMIT)
        waitFor(hasText("Workout finished"))
        tap(hasText("Undo"))
        waitFor(hasText("Finish"))
    }

    @Test
    fun `the question is still there after turning the phone, and one answer is enough`() {
        activity.recreate()

        waitFor(hasText(OFFER))
        app.mainClock.advanceTimeBy(1_000)
        tap(hasText("Not now"))
        finishAgain()

        assertNoFolder()
    }

    @Test
    fun `the question does not come again when the user has left the folder picker`() {
        tap(hasText("Choose folder"))
        val picker = nextStarted()

        answer(picker, null)
        finishAgain()

        assertNoFolder()
    }

    @Test
    fun `saves a Backup at once and after each Finish, also when Android has ended the app`() {
        tap(hasText("Choose folder"))
        val picker = nextStarted()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, picker.intent.action)

        activity = activity.endAndRestart()
        answer(picker, documents.createFolder("Backups"))
        app.waitUntil(WAIT_LIMIT) { backups().any { "Back squat" in it.readText() } }

        finishAgain()
        waitForBackups(2)
        openSettings()
        waitFor(hasText("Backups\nLast backup: ", substring = true))
    }

    @Test
    fun `a folder that is gone does not stop a Finish, and Settings leads to a new one`() {
        tap(hasText("Choose folder"))
        answer(nextStarted(), documents.createFolder("Backups"))
        waitForFirstBackup()
        assertTrue(documents.file("Backups").deleteRecursively())

        tap(hasText("Calendar") and isSelectable())
        finishAgain()
        waitFor(hasText("Backup not saved"))
        waitFor(hasText("Workout finished"))
        app.mainClock.advanceTimeBy(1_000)
        tap(hasText("OK"))

        openSettings()
        waitFor(hasText(LOST, substring = true))
        tap(hasText(LOST, substring = true))
        answer(nextStarted(), documents.createFolder("Backups"))
        app.waitUntilDoesNotExist(hasText(LOST, substring = true), WAIT_LIMIT)
        waitForBackups(1)
    }

    @Test
    fun `a double tap on Turn off opens nothing else, and no Finish saves anything any more`() {
        tap(hasText("Choose folder"))
        answer(nextStarted(), documents.createFolder("Backups"))
        waitForFirstBackup()
        // The button can be there only just now. Until the user can have seen it, a tap does not count.
        app.mainClock.advanceTimeBy(1_000)
        val place = node(hasText("Turn off")).fetchSemanticsNode().boundsInRoot.center

        repeat(2) {
            app.onRoot().performTouchInput { click(place) }
            waitFor(hasText("Choose a folder, and the app saves", substring = true))
        }

        assertNull(shadowOf(activity.get()).nextStartedActivityForResult)
        tap(hasText("Calendar") and isSelectable())
        finishAgain()
        assertNoFolder()
        assertEquals(1, backups().size)
    }

    /** Leads to another Backup, as if it were a new Workout. */
    private fun finishAgain() {
        tap(hasText("Edit"))
        app.mainClock.advanceTimeBy(1_000)
        tap(hasText("Finish"))
        waitFor(hasText("Edit"))
    }

    private fun assertNoFolder() {
        openSettings()
        waitFor(hasText("Choose a folder, and the app saves", substring = true))
        app.onNode(hasText(OFFER)).assertDoesNotExist()
    }

    /**
     * Ends in Settings, where the user sees that it is done. Its file is there before that. But a test that deletes the folder
     * then can fail, because the app still writes into the file, and that creates it again.
     */
    private fun waitForFirstBackup() {
        openSettings()
        waitFor(hasText("Backups\nLast backup: ", substring = true))
        assertEquals(1, backups().size)
    }

    private fun openSettings() = tap(hasText("Settings") and isSelectable())

    private fun backups() = documents.file("Backups").listFiles().orEmpty()

    private fun waitForBackups(count: Int) = app.waitUntil(WAIT_LIMIT) { backups().size == count }

    private fun nextStarted(): IntentForResult {
        var next: IntentForResult? = null
        app.waitUntil(WAIT_LIMIT) {
            // The screen opens it when it draws the next time, and only this lets it
            app.waitForIdle()
            next = shadowOf(activity.get()).nextStartedActivityForResult
            next != null
        }
        return next!!
    }

    private fun answer(picker: IntentForResult, folder: Uri?) = activity.get().runOnUiThread {
        val result = if (folder == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        activity.get().activityResultRegistry
            .dispatchResult(picker.requestCode, result, Intent().setData(folder))
    }

    private fun tap(matcher: SemanticsMatcher) {
        node(matcher).performClick()
    }

    private fun node(matcher: SemanticsMatcher) = waitFor(matcher).let { app.onNode(matcher) }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
