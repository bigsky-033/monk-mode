package com.bigsky033.monkmode.gymlog.ui.history

import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.ViewModelProvider
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.app.PhoneClock
import com.bigsky033.monkmode.gymlog.data.TestDocuments
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.SavedWorkout
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.encodeBackup
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.settings.BackupViewModel
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.BeforeTest
import kotlin.test.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reading a file takes a moment. The user can open a history meanwhile, before the question of the import comes. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "en-w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class HistoryAfterImportTest {
    @get:Rule
    val app = createEmptyComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var documents: TestDocuments
    private var activity = Robolectric.buildActivity(MainActivity::class.java)
    private val squat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val hipThrust = newExercise("Hip thrust", ExerciseType.WeightAndReps, WeightUnit.Kg)

    @BeforeTest
    fun `open a history that is sorted by weight`() {
        documents = TestDocuments.start(folder.root)
        activity.setup()
        import(squat, 45, 47, 46)
        tap(hasText("Exercises") and isSelectable())
        tap(hasText("Back squat"))
        tap(hasText("See history"))
        assertWeights("45 kg", "47 kg", "46 kg")
        tap(hasContentDescription("Weight"))
        assertWeights("47 kg", "46 kg", "45 kg")
    }

    @Test
    fun `an open history starts anew`() {
        import(squat, 50, 60)

        assertWeights("50 kg", "60 kg")
    }

    @Test
    fun `an open history closes when its Exercise is not there any more`() {
        import(hipThrust, 100)

        waitFor(hasText("Hip thrust"))
        app.onNode(hasText("Back squat")).assertDoesNotExist()
    }

    @Test
    fun `what Android has kept of a history does not come back`() {
        val kept = Bundle()
        activity.pause().stop().saveInstanceState(kept).destroy()
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        import(squat, 45, 47, 46)
        activity.pause().stop().destroy()

        activity = Robolectric.buildActivity(MainActivity::class.java).setup(kept)

        assertWeights("45 kg", "47 kg", "46 kg")
    }

    private fun import(exercise: Exercise, vararg weights: Int) {
        val file = backup(exercise, weights)
        app.runOnUiThread {
            ViewModelProvider(activity.get())[BackupViewModel::class.java].import(file)
        }
        val replace = hasText("Replace")
        waitFor(replace)
        // At first, a dialog does not react, because a double tap could still be going on
        app.mainClock.advanceTimeBy(1_000)
        app.onNode(replace).performClick()
        // The button goes earlier. The screens can still start anew then, and a tap on an old one is lost.
        app.waitUntilDoesNotExist(isDialog(), WAIT_LIMIT)
    }

    /** With one Workout that has a Set for each of the [weights]. */
    private fun backup(exercise: Exercise, weights: IntArray): Uri {
        val sets = weights.map {
            val values = PartValues(it * 100, WeightUnit.Kg, reps = 5)
            WorkoutSet("Set of $it", listOf(values), performed = true)
        }
        val entry = WorkoutEntry("entry", exercise.id, sets)
        val workout = Workout(LocalDate.now(PhoneClock), listOf(entry)).finish()
        val saved = SavedWorkout(workout, PhoneClock.instant())
        val backup = Backup(listOf(exercise), emptyList(), listOf(saved))
        val text = encodeBackup(backup, OffsetDateTime.now(PhoneClock))
        return documents.create("a.json").also { documents.file("a.json").writeText(text) }
    }

    private fun assertWeights(vararg expected: String) {
        val row = hasAnyAncestor(hasScrollToIndexAction())
        app.waitUntil(WAIT_LIMIT) {
            app.onAllNodes(row).fetchSemanticsNodes()
                .sortedBy { it.positionInRoot.y }
                // The date is drawn above the other cells, so it comes last
                .map { it.config[SemanticsProperties.Text].first().text } == expected.toList()
        }
    }

    private fun tap(matcher: SemanticsMatcher) {
        waitFor(matcher)
        // Otherwise it could be the second tap of a double tap
        app.mainClock.advanceTimeBy(1_000)
        app.onNode(matcher).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)
}
