package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Reps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Time
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Kg
import com.bigsky033.monkmode.gymlog.domain.WeightUnit.Lb
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shows a Workout that has only a Superset, and compares what is typed with what is saved for each Part. */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class LogSupersetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val catalog = CatalogStore(database, writes)
    private val workouts = WorkoutStore(database, writes, clock)
    private val today = LocalDate.now(clock)

    private val curls = newSuperset(
        "Preacher curl + Hammer curl",
        listOf(partOf(WeightAndReps, Kg, "Preacher"), partOf(WeightAndReps, Kg, "Hammer")),
        sharedWeight = true
    )

    @Test
    @Config(qualifiers = "+en")
    fun `9, 11 and 12 is a Shared Weight and the reps of two Parts, on one row, in English`() =
        logSharedWeight("Weight of set 1", "Preacher, Reps of set 1", "Hammer, Reps of set 1")

    @Test
    @Config(qualifiers = "+ko")
    fun `9, 11 and 12 is a Shared Weight and the reps of two Parts, on one row, in Korean`() =
        logSharedWeight("1세트 무게", "Preacher, 1세트 횟수", "Hammer, 1세트 횟수")

    private fun logSharedWeight(vararg labels: String) {
        show(curls)
        assertEquals(labels.toList(), shownFields().map { it.label })
        assertEquals(1, shownFields().map { it.place.top }.distinct().size)
        assertNames("kg", "Preacher", "Hammer")

        labels.zip(listOf("9", "11", "12")).forEach { (label, number) ->
            field(label).performClick()
            field(label).performTextInput(number)
        }
        tick().performClick()

        tick().assertIsOn()
        assertEquals(
            listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12)),
            savedSets().single().values
        )
    }

    @Test
    fun `10 and 8 are the reps of two Parts, typed only with the keyboard`() {
        val parts = listOf(partOf(Reps, Kg, "Box jump"), partOf(Reps, Kg, "Burpee"))
        show(newSuperset("Box jump + Burpee", parts))
        assertNames("Box jump", "Burpee")

        field(reps("Box jump")).performClick()
        field(reps("Box jump")).performTextInput("10")
        field(reps("Box jump")).performImeAction()
        field(reps("Burpee")).assertIsFocused().performTextInput("8")
        tick().assertIsOff()
        field(reps("Burpee")).performImeAction()

        tick().assertIsOn()
        assertEquals(
            listOf(PartValues(reps = 10), PartValues(reps = 8)),
            savedSets().single().values
        )
    }

    @Test
    fun `a weight that is not shared says its Part, and stays with it`() {
        val parts = listOf(partOf(Reps, Kg, "Air squat"), partOf(WeightAndReps, Lb, "Pullover"))
        show(newSuperset("Air squat + Pullover", parts))
        val weight = "Pullover, " + text(R.string.logging_weight_of_set, 1)
        assertEquals(
            listOf(reps("Air squat"), weight, reps("Pullover")),
            shownFields().map { it.label }
        )
        assertNames("Air squat", "lb", "Pullover")
        val weightUnit = hasContentDescription("Pullover, " + text(R.string.logging_weight_unit))
        app.onNode(weightUnit).assertHeightIsAtLeast(48.dp)

        field(reps("Air squat")).performTextInput("25")
        field(weight).performTextInput("75")
        field(reps("Pullover")).performTextInput("12")

        val values = listOf(PartValues(reps = 25), PartValues(7_500, Lb, reps = 12))
        assertEquals(values, savedSets().single().values)
    }

    @Test
    fun `a tick moves the cursor to the first Part without its required value`() {
        val parts = listOf(
            partOf(Reps, Kg, "Air squat"),
            partOf(Reps, Kg, "Burpee"),
            partOf(Time, Kg, "Wall sit")
        )
        show(newSuperset("Air squat + Burpee + Wall sit", parts))
        val wallSit = "Wall sit, " + text(R.string.logging_seconds_of_set, 1)
        field(reps("Air squat")).performTextInput("25")

        tick().performClick()
        field(reps("Burpee")).assertIsFocused().performTextInput("8")
        tick().performClick()
        field(wallSit).assertIsFocused().performTextInput("45")
        tick().assertIsOff().performClick()

        tick().assertIsOn()
        val values = listOf(PartValues(reps = 25), PartValues(reps = 8), PartValues(seconds = 45))
        assertEquals(values, savedSets().single().values)
    }

    @Test
    fun `another Set copies the values of all Parts, and a new unit is for all of them`() {
        show(curls)
        val weight = text(R.string.logging_weight_of_set, 1)
        field(weight).performTextInput("9")
        field(reps("Preacher")).performTextInput("11")
        field(reps("Hammer")).performTextInput("12")
        tick().performClick()
        app.onNode(hasText(text(R.string.logging_add_set))).performClick()

        app.onNode(unit).performClick()

        val done = listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12))
        val copied = done.map { it.copy(weight = 2_000, unit = Lb, originalWeight = 900) }
        assertEquals(listOf(done, copied), savedSets().map { it.values })
        // Below the number of the first Set, which has another unit now
        field(weight).assert(hasText("kg"))
        assertEquals(listOf("9", "11", "12", "20", "11", "12"), shownFields().map { it.number })
    }

    private class ShownField(val label: String, val number: String, val place: Rect)

    /** In the order of the screen: from the top to the bottom, and from left to right. */
    private fun shownFields(): List<ShownField> {
        app.waitForIdle()
        return app.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map {
            ShownField(
                it.config[SemanticsProperties.Text].first().text,
                it.config[SemanticsProperties.EditableText].text,
                it.boundsInRoot
            )
        }.sortedWith(compareBy({ it.place.center.y }, { it.place.left }))
    }

    /** Compares the texts between the name of the Superset and each field of the first Set. */
    private fun assertNames(vararg names: String) {
        val title = app.onAllNodes(isHeading()).fetchSemanticsNodes().last().boundsInRoot
        val isText = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        val texts = app.onAllNodes(isText, useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].single().text to it.boundsInRoot }
            .filter { (_, place) -> place.top >= title.bottom }
            .sortedBy { (_, place) -> place.top }
        val shown = shownFields().map { it.place }.map { field ->
            texts.filter { (_, place) ->
                place.bottom <= field.top && place.center.x in field.left..field.right
            }.joinToString(" ") { (text) -> text }
        }
        assertEquals(names.toList(), shown)
    }

    private fun show(superset: Exercise) {
        runBlocking {
            catalog.save(superset).getOrThrow()
            workouts.edit(today) { Workout(today).add(superset) }.getOrThrow()
        }
        val viewModel = CalendarViewModel(SavedStateHandle(), workouts, catalog, clock)
        app.runOnUiThread { app.activity.setContent { CalendarScreen(viewModel) } }
        app.waitUntilExactlyOneExists(hasText(superset.name), WAIT_LIMIT)
    }

    private fun savedSets(): List<WorkoutSet> {
        app.waitForIdle()
        return runBlocking {
            writes.run { }
            workouts.observe(today).first()!!.entries.single().sets
        }
    }

    private fun reps(part: String) = "$part, " + text(R.string.logging_reps_of_set, 1)

    private fun field(label: String) = app.onNode(hasSetTextAction() and hasText(label))

    private fun tick() = app.onNode(hasContentDescription(text(R.string.logging_tick_of_set, 1)))

    private val unit get() = hasContentDescription(text(R.string.logging_weight_unit))

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
