package com.bigsky033.monkmode.gymlog.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.BeforeTest
import kotlin.test.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivity.IntentForResult

/** Android can end the app while the file dialog is open. Its answer then goes to a new Activity. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ImportRestoreTest {
    @get:Rule
    val app = createEmptyComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @BeforeTest
    fun openFileDialog() {
        documents = TestDocuments.start(folder.root)
        activity.setup()
        app.onNode(hasText("Settings") and isSelectable()).performClick()
    }

    @Test
    fun `asks about the file that the user has chosen meanwhile`() {
        tapImport()
        val dialog = nextStarted()

        activity = activity.endAndRestart()
        answer(dialog, emptyBackup())

        waitFor("Replace all data?")
        app.mainClock.advanceTimeBy(1_000)
        app.onNodeWithText("Replace").performClick()
        waitFor("Backup imported")
    }

    @Test
    fun `shows nothing when the user has left the dialog, and can import again`() {
        tapImport()
        val dialog = nextStarted()

        activity = activity.endAndRestart()
        answer(dialog, null)

        app.waitForIdle()
        app.onNode(hasText("Import failed")).assertDoesNotExist()
        app.onNode(hasText("Cancel")).assertDoesNotExist()
        tapImport()
        nextStarted()
    }

    private fun emptyBackup(): Uri {
        val address = documents.create("a.json")
        val text = """
            {"format": "monk-mode/gym-log", "version": 1, "exportedAt": "2030-05-14T19:32:00+09:00",
             "exercises": [], "routines": [], "workouts": []}
        """
        documents.file("a.json").writeText(text)
        return address
    }

    private fun tapImport() {
        waitFor("Import backup")
        app.onNodeWithText("Import backup").performScrollTo().performClick()
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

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

    private fun answer(question: IntentForResult, file: Uri?) = activity.get().runOnUiThread {
        val result = if (file == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        val data = file?.let { Intent().setData(it) }
        activity.get().activityResultRegistry.dispatchResult(question.requestCode, result, data)
    }
}
