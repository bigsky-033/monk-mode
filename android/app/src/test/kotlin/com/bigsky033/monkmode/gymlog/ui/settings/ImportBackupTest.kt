package com.bigsky033.monkmode.gymlog.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.PhoneClock
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.calendar.isDay
import com.bigsky033.monkmode.gymlog.ui.openDatabaseOfApp
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs the whole app. The test takes the place of Android's file dialog. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ImportBackupTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(folder.root)
    }

    @Test
    @Config(qualifiers = "en")
    fun `imports a Backup and restores the data from before in English`() = importAndRestore(
        import = "Import backup",
        content = "1 exercise, 0 routines, 1 workout",
        replace = "Replace",
        imported = "Backup imported",
        restore = "Restore data from before the import",
        restored = "Data restored",
        undoRestore = "Undo the restore"
    )

    @Test
    @Config(qualifiers = "ko")
    fun `imports a Backup and restores the data from before in Korean`() = importAndRestore(
        import = "백업 가져오기",
        content = "운동 1개, 루틴 0개, 기록 1개",
        replace = "바꾸기",
        imported = "백업을 가져왔습니다",
        restore = "가져오기 전 데이터로 되돌리기",
        restored = "데이터를 되돌렸습니다",
        undoRestore = "되돌리기 취소"
    )

    private fun importAndRestore(
        import: String,
        content: String,
        replace: String,
        imported: String,
        restore: String,
        restored: String,
        undoRestore: String
    ) {
        createExercise("Back squat")
        openTab(R.string.tab_settings)
        app.onNode(hasText(restore)).assertDoesNotExist()
        tap(import)
        val dialog = nextStarted()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, dialog.action)
        // Some apps do not know that a Backup is JSON
        assertEquals("*/*", dialog.type)
        assertContains(dialog.categories, Intent.CATEGORY_OPENABLE)
        answer(dialog, documents.create("a.json"))
        waitFor(hasText(text(R.string.import_empty)))
        answerDialog(text(R.string.ok))

        tap(import)
        answer(nextStarted(), backup("Wall sit"))
        waitFor(hasText(content))
        answerDialog(replace)
        waitForMessage(imported)
        assertHasOnly("Wall sit", "Back squat")

        openTab(R.string.tab_settings)
        tap(restore)
        answerDialog(replace)
        waitForMessage(restored)
        assertHasOnly("Back squat", "Wall sit")

        openTab(R.string.tab_settings)
        waitFor(hasText(undoRestore))
        app.onNode(hasText(restore)).assertDoesNotExist()
    }

    /** The Calendar tab stays below Settings, with the Workout from before. */
    @Test
    @Config(qualifiers = "en")
    fun `no screen shows or saves anything from before the import`() {
        tap("Start empty")
        val search = hasSetTextAction() and hasText("Search by name or alias")
        waitFor(search)
        app.onNode(search).performTextReplacement("Back squat")
        tap("+ Create exercise “Back squat”")
        tap("Create")
        app.waitUntilDoesNotExist(hasText("Add exercise"), WAIT_LIMIT)
        waitFor(hasText("Back squat"))

        openTab(R.string.tab_settings)
        tap("Import backup")
        answer(nextStarted(), backup("Wall sit"))
        answerDialog("Replace")
        waitForEndOfImport("Backup imported")
        openTab(R.string.tab_calendar)

        waitFor(hasText("Wall sit"))
        app.onNode(hasText("Back squat")).assertDoesNotExist()
        // Leaving a screen saves what it has
        assertHasOnly("Wall sit", "Back squat")
        openTab(R.string.tab_calendar)
        tap("+ Add set")
        app.waitUntil(WAIT_LIMIT) { countSets() == 2 }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the dots of the calendar are those of the new data`() {
        val today = LocalDate.now(PhoneClock)
        val other = today.withDayOfMonth(1)
        val hasDot = hasContentDescription("workout", substring = true)
        openTab(R.string.tab_settings)
        tap("Import backup")
        answer(nextStarted(), backup("Back squat", other, isFinished = true))
        answerDialog("Replace")
        waitForMessage("Backup imported")
        openTab(R.string.tab_calendar)
        waitFor(app.activity.isDay(other) and hasDot)

        openTab(R.string.tab_settings)
        tap("Import backup")
        answer(nextStarted(), backup("Wall sit", today, isFinished = true))
        answerDialog("Replace")
        waitForMessage("Backup imported")
        openTab(R.string.tab_calendar)

        waitFor(app.activity.isDay(today) and hasDot)
        app.onNode(app.activity.isDay(other)).assert(hasDot.not())
    }

    private fun countSets() = app.activity.openDatabaseOfApp().use { database ->
        database.prepare("SELECT COUNT(*) FROM workout_set").use {
            it.step()
            it.getInt(0)
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `two quick taps open one dialog, and leaving it shows nothing`() {
        openTab(R.string.tab_settings)
        tap("Import backup")
        tap("Import backup")
        val dialog = nextStarted()
        app.waitForIdle()
        assertNull(shadowOf(app.activity).nextStartedActivity)

        answer(dialog, null)

        app.waitForIdle()
        app.onNode(hasText("Import failed")).assertDoesNotExist()
        app.onNode(hasText("Cancel")).assertDoesNotExist()
        tap("Import backup")
        nextStarted()
    }

    @Test
    @Config(qualifiers = "en")
    fun `says that a phone has no file dialog, and can try again`() {
        shadowOf(app.activity.application).checkActivities(true)
        openTab(R.string.tab_settings)

        repeat(2) {
            tap("Import backup")
            waitFor(hasText("This phone has no app for choosing a file."))
            answerDialog("OK")
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun `the question stays when the phone is turned`() {
        openTab(R.string.tab_settings)
        tap("Import backup")
        answer(nextStarted(), backup("Wall sit"))
        waitFor(hasText("Replace"))

        app.activityRule.scenario.recreate()

        answerDialog("Replace")
        waitFor(hasText("Backup imported"))
    }

    /** With an Exercise of this name, and a Workout that has one Set of it. */
    private fun backup(
        name: String,
        date: LocalDate = LocalDate.now(PhoneClock),
        isFinished: Boolean = false
    ): Uri {
        val exercise = newExercise(name, ExerciseType.Time, WeightUnit.Kg)
        val values = PartValues(seconds = 60.takeIf { isFinished })
        val set = WorkoutSet("s", listOf(values), performed = isFinished)
        val entry = WorkoutEntry("e", exercise.id, listOf(set))
        val workout = SavedWorkout(Workout(date, listOf(entry), isFinished), PhoneClock.instant())
        val text =
            encodeBackup(
                Backup(listOf(exercise), emptyList(), listOf(workout)),
                OffsetDateTime.now(PhoneClock)
            )
        return documents.create("b.json").also { documents.file("b.json").writeText(text) }
    }

    private fun createExercise(name: String) {
        openTab(R.string.tab_exercises)
        app.onNode(hasSetTextAction()).performTextReplacement(name)
        tap(text(R.string.exercises_create, name))
        tap(text(R.string.create_exercise_create))
        app.waitUntilDoesNotExist(hasText(text(R.string.create_exercise)), WAIT_LIMIT)
        waitFor(hasText(name) and !hasSetTextAction())
    }

    private fun assertHasOnly(exercise: String, notThere: String) {
        openTab(R.string.tab_exercises)
        waitFor(hasText(exercise) and !hasSetTextAction())
        app.onNode(hasText(notThere)).assertDoesNotExist()
    }

    private fun openTab(@StringRes tab: Int) {
        app.onNode(hasText(text(tab)) and isSelectable()).performClick()
    }

    private fun tap(label: String) {
        waitFor(hasText(label))
        app.onNode(hasText(label)).also { runCatching { it.performScrollTo() } }.performClick()
    }

    /** At first, a dialog does not react, because a double tap could still be going on. */
    private fun answerDialog(button: String) {
        waitFor(hasText(button))
        app.mainClock.advanceTimeBy(1_000)
        app.onNode(hasText(button)).performClick()
        app.waitUntilDoesNotExist(hasText(button), WAIT_LIMIT)
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    /** Until its dialog is gone, nothing behind it reacts, and no other import can start. The [message] can come earlier. */
    private fun waitForEndOfImport(message: String) {
        waitFor(hasText(message))
        app.waitUntilDoesNotExist(isDialog(), WAIT_LIMIT)
    }

    /** Also until it is gone. On the small screen of a test, it covers the rows of Settings. */
    private fun waitForMessage(message: String) {
        waitForEndOfImport(message)
        app.waitUntilDoesNotExist(hasText(message), WAIT_LIMIT)
    }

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

    private fun answer(dialog: Intent, file: Uri?) = app.runOnUiThread {
        val result = if (file == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        shadowOf(app.activity).receiveResult(dialog, result, Intent().setData(file))
    }

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
