package com.bigsky033.monkmode.app

import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher.Companion.expectValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.ImportStep
import com.bigsky033.monkmode.gymlog.data.ImportTestPhone
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ImportDialogTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var phone: ImportTestPhone
    private lateinit var imports: BackupImports

    @BeforeTest
    fun start() {
        phone = ImportTestPhone(folder.root)
        imports = phone.start()
        val viewModel = ImportViewModel(imports)
        app.runOnUiThread { app.activity.setContent { ImportDialog(viewModel) } }
    }

    @Test
    fun `shows both sides, and what becomes of the current data`() {
        import(phone.log("Back squat"))
        waitFor("In the file")
        waitFor("1 exercise, 0 routines, 1 workout")
        waitFor("May 14, 2030")
        waitFor("As of May 14, 2030, 7:00 PM")
        waitFor("In the app now")
        waitFor("0 exercises, 0 routines, 0 workouts")
        // There is nothing to keep
        app.onNodeWithText("The app keeps", substring = true).assertDoesNotExist()
        answer("Replace")

        runBlocking { phone.edit("Wall sit") }
        phone.clock.time = phone.clock.time.plusDays(1)
        import(phone.log("Elliptical"))
        waitFor("2 exercises, 0 routines, 1 workout")
        waitFor(KEEPS_NOW)
        app.onNodeWithText("Kept from before", substring = true).assertDoesNotExist()
        answer("Replace")

        imports.readPreviousData()
        waitFor("To restore")
        waitFor("As of May 15, 2030, 7:00 PM")
        waitFor(KEEPS_NOW)
        app.onNodeWithText("Kept from before", substring = true).assertDoesNotExist()
        answer("Cancel")
    }

    /** It can be the only place that has the gym log of the user. */
    @Test
    fun `shows what becomes of the older data, and how much that is`() {
        runBlocking { phone.edit("Back squat") }
        import(phone.log("Wall sit"))
        answer("Replace")
        phone.clock.time = phone.clock.time.plusDays(1)

        import(phone.log("Air squat"))
        waitFor("Kept from before (stays)")
        waitFor("1 exercise, 0 routines, 0 workouts")
        waitFor("As of May 14, 2030, 7:00 PM")
        waitFor("You have not changed the current data since it was imported", substring = true)
        answer("Cancel")

        runBlocking { phone.edit("Elliptical") }
        import(phone.log("Air squat"))
        waitFor("Kept from before (will be deleted)")
        waitFor("1 exercise, 0 routines, 0 workouts")
        waitFor("As of May 14, 2030, 7:00 PM")
        waitFor(KEEPS_NOW)
    }

    @Test
    fun `a screen reader says every step`() {
        import(phone.log("Back squat"))

        // Polite, so it says a new text as soon as it is there
        app.waitUntilExactlyOneExists(
            hasText("Replace all data?") and
                expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
            WAIT_LIMIT
        )
    }

    @Test
    fun `shows the first and the last date`() {
        val one = phone.log("Back squat")
        phone.clock.time = phone.clock.time.plusMonths(1)
        val other = phone.log("Wall sit")
        val routines = listOf(newRoutine("Squat day"), newRoutine("Bench day"))

        import(one.copy(one.exercises + other.exercises, routines, one.workouts + other.workouts))

        waitFor("2 exercises, 2 routines, 2 workouts")
        waitFor("May 14, 2030 – Jun 14, 2030")
    }

    @Test
    fun `a double tap from before does not answer the question`() {
        app.mainClock.autoAdvance = false
        imports.read(phone.file(phone.log("Back squat")))
        app.waitUntil(WAIT_LIMIT) { imports.step.value is ImportStep.Asking }
        app.mainClock.advanceTimeBy(100)

        app.onNodeWithText("Replace").performClick()
        app.mainClock.advanceTimeBy(100)
        assertIs<ImportStep.Asking>(imports.step.value)

        app.mainClock.advanceTimeBy(1_000)
        app.mainClock.autoAdvance = true
        answer("Replace")
        app.waitUntil(WAIT_LIMIT) { imports.replacements.value == 1 }
    }

    @Test
    fun `Back means no`() {
        import(phone.log("Back squat"))
        waitFor("Replace")

        val dialog = ShadowDialog.getLatestDialog() as ComponentDialog
        app.runOnUiThread { dialog.onBackPressedDispatcher.onBackPressed() }

        app.waitUntilDoesNotExist(hasText("Replace"), WAIT_LIMIT)
        assertNull(imports.step.value)
        assertNull(imports.failure.value)
    }

    private fun import(backup: Backup) = imports.read(phone.file(backup))

    private fun waitFor(text: String, substring: Boolean = false) =
        app.waitUntilExactlyOneExists(hasText(text, substring), WAIT_LIMIT)

    private fun answer(button: String) {
        waitFor(button)
        // Until then, it does not react to a double tap
        app.mainClock.advanceTimeBy(1_000)
        app.onNodeWithText(button).performClick()
        app.waitUntilDoesNotExist(hasText(button), WAIT_LIMIT)
        app.waitUntil(WAIT_LIMIT) { imports.step.value == null }
    }

    private companion object {
        const val KEEPS_NOW =
            "The app keeps the current data, so you can go back to it in Settings."
    }
}
