package com.bigsky033.monkmode.gymlog.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivity.IntentForResult

/**
 * Android can end the app while the file dialog or the share menu is open. Their answer then goes to a new Activity,
 * which knows the question only by its number.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ExportRestoreTest {
    @get:Rule
    val app = createEmptyComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @BeforeTest
    fun openSettings() {
        documents = TestDocuments.start(folder.root)
        forgetSharedFolder()
        activity.setup()
        app.onNode(hasText("Settings") and isSelectable()).performClick()
    }

    @Test
    fun `saves to the place that the user has chosen meanwhile`() {
        tap("Backup (JSON), Save")
        val dialog = nextStarted()

        activity = activity.endAndRestart()
        answer(dialog, Intent().setData(documents.create("a.json")))

        app.waitUntilExactlyOneExists(hasText("Backup saved"), WAIT_LIMIT)
        assertContains(documents.file("a.json").readText(), "\"format\": \"monk-mode/gym-log\"")
    }

    @Test
    fun `shows nothing when the user has left the dialog, and can export again`() {
        tap("Backup (JSON), Save")
        val dialog = nextStarted()

        activity = activity.endAndRestart()
        answer(dialog, null)

        app.waitForIdle()
        app.onNode(hasText("Backup saved")).assertDoesNotExist()
        app.onNode(hasText("Export failed")).assertDoesNotExist()
        tap("Backup (JSON), Save")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, nextStarted().intent.action)
    }

    @Test
    fun `does not open the share menu again, and can export again`() {
        tap("Backup (JSON), Share")
        val menu = nextStarted()

        activity = activity.endAndRestart()
        answer(menu, null)

        app.waitForIdle()
        assertNull(shadowOf(activity.get()).nextStartedActivityForResult)
        tap("Backup (JSON), Share")
        assertEquals(Intent.ACTION_CHOOSER, nextStarted().intent.action)
    }

    private fun tap(button: String) = app.onNodeWithContentDescription(button).performClick()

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

    private fun answer(question: IntentForResult, data: Intent?) = activity.get().runOnUiThread {
        val result = if (data == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        activity.get().activityResultRegistry.dispatchResult(question.requestCode, result, data)
    }
}
