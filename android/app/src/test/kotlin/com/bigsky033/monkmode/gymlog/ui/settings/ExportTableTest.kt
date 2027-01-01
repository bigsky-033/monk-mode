package com.bigsky033.monkmode.gymlog.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties.ContentDescription
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.PhoneClock
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.forgetSharedFolder
import com.bigsky033.monkmode.gymlog.data.openDatabase
import com.bigsky033.monkmode.gymlog.data.trainOn
import com.bigsky033.monkmode.gymlog.data.use
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import java.time.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowActivity.IntentForResult

/** Runs the whole app. The test takes the place of Android's file dialog and share menu. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ExportTableTest {
    @get:Rule
    val app = createEmptyComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private var activity = Robolectric.buildActivity(MainActivity::class.java)
    private val today = LocalDate.now(PhoneClock)
    private val lastWeek = today.minusDays(7)

    /** From a time when the clock of the phone was wrong. Only everything has it, and no dates until today. */
    private val tomorrow = today.plusDays(1)

    @BeforeTest
    fun start() {
        documents = TestDocuments.start(folder.root)
        forgetSharedFolder()
    }

    private fun openSheet(vararg trained: LocalDate, settings: String, row: String) {
        val file = RuntimeEnvironment.getApplication().getDatabasePath("gym-log.db")
        checkNotNull(file.parentFile).mkdirs()
        openDatabase(file).use {
            GymLogData(it, WriteQueue(), TestClock()).trainOn(trained.toList())
        }
        activity.setup()
        tap(hasText(settings) and isSelectable())
        tap(hasText(row))
    }

    @Test
    @Config(qualifiers = "en")
    fun `saves and shares everything in English`() =
        saveAndShare("Settings", "Export table (CSV)", "Period", "Save", "Table saved", "Share")

    @Test
    @Config(qualifiers = "ko")
    fun `saves and shares everything in Korean`() =
        saveAndShare("설정", "표로 내보내기 (CSV)", "기간", "저장", "표를 저장했습니다", "공유")

    private fun saveAndShare(
        settings: String,
        row: String,
        period: String,
        save: String,
        saved: String,
        share: String
    ) {
        openSheet(lastWeek, tomorrow, settings = settings, row = row)

        tap(hasText(share) and !hasDescription)
        val menu = nextStarted()
        assertEquals(Intent.ACTION_CHOOSER, menu.intent.action)
        val sent = menu.intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("text/csv", sent.type)
        val file = sent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
        val shared = activity.get().contentResolver.openInputStream(file)!!.use { it.readBytes() }
        assertEquals(listOf(lastWeek, tomorrow), datesIn(shared.decodeToString()))

        // The sheet is still there
        answer(menu, null)
        tap(hasText(save) and !hasDescription)
        val dialog = nextStarted()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, dialog.intent.action)
        assertEquals("text/csv", dialog.intent.type)
        val name = assertNotNull(dialog.intent.getStringExtra(Intent.EXTRA_TITLE))
        assertTrue(Regex("gym-log-sets-all-\\d{8}-\\d{6}\\.csv").matches(name), name)
        answer(dialog, Intent().setData(documents.create(name)))
        waitFor(hasText(saved))
        app.waitUntilDoesNotExist(hasText(period), WAIT_LIMIT)
        assertEquals(listOf(lastWeek, tomorrow), datesIn(documents.file(name).readText()))
    }

    @Test
    @Config(qualifiers = "en")
    fun `says that an empty gym log has nothing to export`() {
        openSheet(settings = "Settings", row = "Export table (CSV)")

        waitFor(hasText("No ticked sets yet"))

        app.onNode(hasText("Save") and !hasDescription).assertIsNotEnabled()
        app.onNode(hasText("Share") and !hasDescription).assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "en")
    fun `saves the chosen dates, also when Android has ended the app meanwhile`() {
        openSheet(lastWeek, tomorrow, settings = "Settings", row = "Export table (CSV)")
        tap(hasText("Choose dates"))
        waitFor(hasText("First date"))
        tap(hasText("Save") and !hasDescription)
        val dialog = nextStarted()

        activity = activity.endAndRestart()
        waitFor(hasText("First date"))
        answer(dialog, Intent().setData(documents.create("a.csv")))

        waitFor(hasText("Table saved"))
        assertEquals(listOf(lastWeek), datesIn(documents.file("a.csv").readText()))
    }

    /** The sheet gets higher with them. With large text, a button with a date is then where the finger is. */
    @Test
    @Config(qualifiers = "ko-w360dp-h800dp", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // Without it, text is only a few pixels wide
    fun `a double tap on the choice of dates only chooses them`() {
        openSheet(lastWeek, settings = "설정", row = "표로 내보내기 (CSV)")
        val dates = hasText("날짜 선택")
        waitFor(dates)
        app.mainClock.advanceTimeBy(500)
        val place = app.onNode(dates).fetchSemanticsNode().boundsInRoot.center

        repeat(2) {
            app.onNode(isRoot() and hasAnyDescendant(dates)).performTouchInput { click(place) }
            app.waitForIdle()
        }

        waitFor(hasText("시작일"))
        app.onNode(dates and isSelected()).assertExists()
        app.onNode(hasText("취소")).assertDoesNotExist()
        assertNull(shadowOf(activity.get()).nextStartedActivityForResult)
    }

    /** The Backup in Settings, below the sheet, has the same two buttons, but a description tells what they are for. */
    private val hasDescription = SemanticsMatcher.keyIsDefined(ContentDescription)

    private fun datesIn(table: String) = table.lines().drop(1).filter { it.isNotEmpty() }
        .map { LocalDate.parse(it.substringBefore(',')) }

    /** Right after a change, a tap can be the second one of a double tap, and does nothing. */
    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        app.mainClock.advanceTimeBy(500)
        app.onNode(matcher).also { runCatching { it.performScrollTo() } }.performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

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
