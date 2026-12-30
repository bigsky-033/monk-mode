package com.bigsky033.monkmode.gymlog.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.isOnTop
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs the whole app. The test takes the place of Android's file dialog and share menu. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ExportBackupTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(folder.root)
        forgetSharedFolder()
    }

    @Test
    @Config(qualifiers = "en")
    fun `saves and shares a Backup in English`() =
        saveAndShare("Backup (JSON), Save", "Backup saved", "Backup (JSON), Share")

    @Test
    @Config(qualifiers = "ko")
    fun `saves and shares a Backup in Korean`() =
        saveAndShare("백업 (JSON), 저장", "백업을 저장했습니다", "백업 (JSON), 공유")

    private fun saveAndShare(save: String, saved: String, share: String) {
        typeFixedNote("Back squat", "안장 4칸")
        openTab(R.string.tab_settings)

        app.onNodeWithContentDescription(save).performClick()
        val dialog = nextStarted()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, dialog.action)
        assertEquals("application/json", dialog.type)
        val name = assertNotNull(dialog.getStringExtra(Intent.EXTRA_TITLE))
        assertTrue(Regex("gym-log-\\d{8}-\\d{6}\\.json").matches(name), name)
        answer(dialog, documents.create(name))
        app.waitUntilExactlyOneExists(hasText(saved), WAIT_LIMIT)
        // Also the text that was still in the field a moment ago
        assertContains(documents.file(name).readText(), "\"fixedNote\": \"안장 4칸\"")

        app.onNodeWithContentDescription(share).performClick()
        val menu = nextStarted()
        assertEquals(Intent.ACTION_CHOOSER, menu.action)
        val sent = assertNotNull(menu.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        val file = assertNotNull(sent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals("application/json", sent.type)
        assertEquals(file, sent.clipData?.getItemAt(0)?.uri)
        val permissions = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, sent.flags and permissions)
        val shared = app.activity.contentResolver.openInputStream(file)!!.use { it.readBytes() }
        assertContains(shared.decodeToString(), "\"fixedNote\": \"안장 4칸\"")
    }

    @Test
    fun `two quick taps open one dialog, and leaving it shows nothing`() {
        openTab(R.string.tab_settings)
        val save = app.onNodeWithContentDescription(spoken(R.string.export_save))
        save.performClick()
        save.performClick()
        app.onNodeWithContentDescription(spoken(R.string.export_share)).performClick()
        val dialog = nextStarted()
        app.waitForIdle()
        assertNull(shadowOf(app.activity).nextStartedActivity)

        answer(dialog, null)

        app.waitForIdle()
        app.onNode(hasText(text(R.string.backup_saved))).assertDoesNotExist()
        app.onNode(hasText(text(R.string.export_failed))).assertDoesNotExist()
        save.performClick()
        nextStarted()
    }

    @Test
    fun `the share menu does not open again when Android recreates the screen`() {
        openTab(R.string.tab_settings)
        app.onNodeWithContentDescription(spoken(R.string.export_share)).performClick()
        nextStarted()

        app.activityRule.scenario.recreate()

        app.waitForIdle()
        assertNull(shadowOf(app.activity).nextStartedActivity)
    }

    @Test
    fun `says that a phone has no file dialog`() {
        shadowOf(app.activity.application).checkActivities(true)
        openTab(R.string.tab_settings)

        app.onNodeWithContentDescription(spoken(R.string.export_save)).performClick()

        app.waitUntilExactlyOneExists(hasText(text(R.string.export_no_file_dialog)), WAIT_LIMIT)
    }

    @Test
    fun `a save goes on without Settings, and Settings says so later`() {
        documents.gate.acquire()
        openTab(R.string.tab_settings)
        val save = app.onNodeWithContentDescription(spoken(R.string.export_save))
        save.performClick()
        answer(nextStarted(), documents.create("a.json"))

        openTab(R.string.tab_exercises)
        openTab(R.string.tab_settings)
        save.performClick()
        app.waitForIdle()
        assertNull(shadowOf(app.activity).nextStartedActivity)

        openTab(R.string.tab_exercises)
        documents.gate.release()
        app.waitUntil(WAIT_LIMIT) { documents.file("a.json").length() > 0 }
        openTab(R.string.tab_settings)
        app.waitUntilExactlyOneExists(hasText(text(R.string.backup_saved)), WAIT_LIMIT)
    }

    @Test
    fun `says on another tab that the Backup is not complete`() {
        documents.isFull = true
        openTab(R.string.tab_settings)
        app.onNodeWithContentDescription(spoken(R.string.export_save)).performClick()
        val dialog = nextStarted()
        answer(dialog, documents.create("a.json"))
        openTab(R.string.tab_exercises)

        val failed = text(R.string.export_not_saved)
        app.waitUntilExactlyOneExists(hasText(failed), WAIT_LIMIT)
        assertFalse(documents.file("a.json").exists())

        // It also stays above an open sheet
        openCreateExercise("Leg Press")
        app.activityRule.scenario.recreate()
        app.waitUntilExactlyOneExists(hasText(text(R.string.create_exercise_create)), WAIT_LIMIT)
        app.waitUntilExactlyOneExists(hasText(failed), WAIT_LIMIT)
        assertTrue(app.isOnTop(failed))
    }

    private fun typeFixedNote(exercise: String, note: String) {
        openTab(R.string.tab_exercises)
        openCreateExercise(exercise)
        app.onNode(hasText(text(R.string.create_exercise_create))).performClick()
        app.waitUntilDoesNotExist(hasText(text(R.string.create_exercise)), WAIT_LIMIT)
        val created = hasText(exercise) and !hasSetTextAction()
        app.waitUntilExactlyOneExists(created, WAIT_LIMIT)
        app.onNode(created).performClick()
        val field = hasSetTextAction() and hasText(text(R.string.exercise_fixed_note))
        app.waitUntilExactlyOneExists(field, WAIT_LIMIT)
        app.onNode(field).performScrollTo().performTextInput(note)
    }

    private fun openCreateExercise(name: String) {
        app.onNode(hasSetTextAction()).performTextReplacement(name)
        val create = hasText(text(R.string.exercises_create, name))
        app.waitUntilExactlyOneExists(create, WAIT_LIMIT)
        app.onNode(create).performClick()
    }

    private fun openTab(@StringRes tab: Int) {
        app.onNode(hasText(text(tab)) and isSelectable()).performClick()
    }

    /** What the app has asked Android to open. Making the file for the share menu takes a moment. */
    private fun nextStarted(): Intent {
        var next: Intent? = null
        app.waitUntil(WAIT_LIMIT) {
            // The screen opens it when it draws the next time, and only this lets it
            app.waitForIdle()
            next = shadowOf(app.activity).nextStartedActivity
            next != null
        }
        return next!!
    }

    private fun answer(dialog: Intent, place: Uri?) = app.runOnUiThread {
        val result = if (place == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        shadowOf(app.activity).receiveResult(dialog, result, Intent().setData(place))
    }

    private fun spoken(@StringRes button: Int) =
        text(R.string.export_button_spoken, text(R.string.backup), text(button))

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
