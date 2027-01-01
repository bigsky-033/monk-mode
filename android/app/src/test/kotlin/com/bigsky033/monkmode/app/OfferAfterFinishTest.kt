package com.bigsky033.monkmode.app

import androidx.annotation.StringRes
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.openDatabase
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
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

/** Runs the whole app after a Workout that was forgotten 3 days ago. Another one is in progress today. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h800dp")
@RunWith(RobolectricTestRunner::class)
class OfferAfterFinishTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private val activity = Robolectric.buildActivity(MainActivity::class.java)

    @BeforeTest
    fun train() = runBlocking {
        val file = RuntimeEnvironment.getApplication().getDatabasePath("gym-log.db")
        checkNotNull(file.parentFile).mkdirs()
        val database = openDatabase(file)
        val writes = WriteQueue()
        val clock = TestClock()
        val workouts = WorkoutStore(database, writes, clock)
        val squat = newExercise("Air squat", ExerciseType.Reps, WeightUnit.Kg)
        CatalogStore(database, writes).save(squat).getOrThrow()
        val today = LocalDate.now(PhoneClock)
        listOf(today.minusDays(3) to true, today to false).forEach { (date, isTicked) ->
            clock.time = date.atStartOfDay()
            val set = WorkoutSet("Set of $date", listOf(PartValues(reps = 25)), isTicked)
            val entry = WorkoutEntry("Entry of $date", squat.id, listOf(set))
            workouts.edit(date) { Workout(date, listOf(entry)) }.getOrThrow()
        }
        database.close()
    }

    @Test
    fun `the question about backups comes only after the user has pressed Finish`() {
        activity.setup()
        waitFor(hasText(text(R.string.forgotten_finished)))
        waitFor(hasText(text(R.string.undo)))

        tap(hasContentDescription(text(R.string.logging_tick_of_set, 1)))
        val finish = hasText(text(R.string.finish))
        waitFor(finish)
        app.onNode(question).assertDoesNotExist()

        tap(finish)
        waitFor(question)
    }

    private val question by lazy { hasText(text(R.string.backup_offer)) }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        // A screen that has just changed ignores taps
        app.mainClock.advanceTimeBy(1_000)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any): String =
        activity.get().getString(id, *arguments)
}
