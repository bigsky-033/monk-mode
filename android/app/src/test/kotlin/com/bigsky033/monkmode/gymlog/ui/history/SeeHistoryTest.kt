package com.bigsky033.monkmode.gymlog.ui.history

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.openDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Runs the whole app, with a database that already has Workouts. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en-w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class SeeHistoryTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private val activity = Robolectric.buildActivity(MainActivity::class.java)
    private val today = LocalDate.now()
    private val squat = newExercise("Back squat", WeightAndReps, Kg)

    @BeforeTest
    fun train() = runBlocking {
        val file = RuntimeEnvironment.getApplication().getDatabasePath("gym-log.db")
        checkNotNull(file.parentFile).mkdirs()
        val database = openDatabase(file)
        val writes = WriteQueue()
        val catalog = CatalogStore(database, writes)
        val workouts = WorkoutStore(database, writes, TestClock())
        catalog.save(squat).getOrThrow()
        val before = listOf(
            WorkoutSet("1", listOf(PartValues(10_000, Lb, reps = 5)), performed = true),
            WorkoutSet("2", listOf(PartValues(4_500, Kg, reps = 5)), performed = true),
            WorkoutSet("3", listOf(PartValues(4_600, Kg, reps = 5)), performed = true)
        )
        val lastWeek = today.minusDays(7)
        val finished = Workout(lastWeek, listOf(WorkoutEntry("before", squat.id, before))).finish()
        workouts.edit(lastWeek) { finished }.getOrThrow()
        database.close()
    }

    @Test
    fun `opens from the page of an Exercise, sorts, and leads back to the page`() {
        activity.setup()
        tap(hasText("Exercises") and isSelectable())
        tap(hasText("Back squat"))
        tap(hasText(text(R.string.history_see)))
        assertWeights("100 lb", "45 kg", "46 kg")

        tap(hasContentDescription("Weight"))
        assertWeights("46 kg", "100 lb", "45 kg")
        tap(hasContentDescription("Weight"))
        assertWeights("45 kg", "100 lb", "46 kg")

        pressBack()
        waitFor(hasText(text(R.string.history_see)))
        app.onNode(hasText(text(R.string.exercise_hide))).assertExists()
    }

    private fun assertWeights(vararg expected: String) {
        val row = hasAnyAncestor(hasScrollToIndexAction())
        fun weights() = app.onAllNodes(row).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
            // The date is drawn above the other cells, so it comes last
            .map { it.config[SemanticsProperties.Text].first().text }
        app.waitUntil(WAIT_LIMIT) { weights() == expected.toList() }
    }

    private fun pressBack() {
        // Otherwise it would be the second tap of a double tap
        settle()
        app.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
        app.waitForIdle()
    }

    private fun settle() {
        app.waitForIdle()
        app.mainClock.advanceTimeBy(1_000)
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        settle()
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
