package com.bigsky033.monkmode.gymlog.ui.calendar

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Cardio
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Done
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Reps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.Time
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndReps
import com.bigsky033.monkmode.gymlog.domain.ExerciseType.WeightAndTime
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
import com.bigsky033.monkmode.gymlog.ui.isNumberField
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Shows a Workout that has only a Superset, and compares what is typed with what is saved for each Part. */
@OptIn(ExperimentalTestApi::class)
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
        val labels = listOf(reps("Air squat"), weight("Pullover"), reps("Pullover"))
        assertEquals(labels, shownFields().map { it.label })
        // The weight says its Part too, so that it does not look like a Shared Weight
        assertNames("Air squat", "Pullover lb", "Pullover")
        app.onNode(unitOf("Pullover")).assertHeightIsAtLeast(48.dp)

        field(reps("Air squat")).performTextInput("25")
        field(weight("Pullover")).performTextInput("75")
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
        assertNames("Air squat", "Burpee", "Wall sit " + text(R.string.logging_seconds))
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

    private val shrugAndWallSit = newSuperset(
        "Shrug + Wall sit",
        listOf(partOf(WeightAndReps, Kg, "Shrug"), partOf(WeightAndTime, Kg, "Wall sit")),
        sharedWeight = true
    )

    @Test
    fun `a Shared Weight, reps and a time are on one row, and a tick needs the last two`() {
        show(shrugAndWallSit)
        val weight = text(R.string.logging_weight_of_set, 1)
        val seconds = "Wall sit, " + text(R.string.logging_seconds_of_set, 1)
        assertEquals(listOf(weight, reps("Shrug"), seconds), shownFields().map { it.label })
        assertEquals(1, shownFields().map { it.place.top }.distinct().size)
        assertNames("kg", "Shrug", "Wall sit " + text(R.string.logging_seconds))

        field(reps("Shrug")).performTextInput("15")
        tick().performClick()
        field(seconds).assertIsFocused().performTextInput("45")
        tick().assertIsOff().performClick()
        tick().assertIsOn()
        field(weight).performTextInput("22")

        assertEquals(
            listOf(PartValues(2_200, Kg, reps = 15), PartValues(2_200, Kg, seconds = 45)),
            savedSets().single().values
        )
    }

    @Test
    fun `a Part with a weight and a time of its own is on one row with the reps of another`() {
        val parts = listOf(partOf(WeightAndTime, Lb, "Wall sit"), partOf(Reps, Kg, "Air squat"))
        show(newSuperset("Wall sit + Air squat", parts))
        assertNames("Wall sit lb", "Wall sit " + text(R.string.logging_seconds), "Air squat")

        shownFields().zip(listOf("15", "45", "25")).forEach { (shown, number) ->
            field(shown.label).performTextInput(number)
        }

        val values = listOf(PartValues(1_500, Lb, seconds = 45), PartValues(reps = 25))
        assertEquals(values, savedSets().single().values)
    }

    @Test
    fun `after a failed write, the number of each Part is saved with the next one`() {
        show(curls)
        changeDatabase(
            "CREATE TRIGGER refuse BEFORE INSERT ON set_value " +
                "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
        )
        field(text(R.string.logging_weight_of_set, 1)).performTextInput("9")
        field(reps("Hammer")).performTextInput("12")
        val empty = PartValues(unit = Kg)
        assertEquals(listOf(empty, empty), savedSets().single().values)

        changeDatabase("DROP TRIGGER refuse")
        field(reps("Preacher")).performTextInput("11")

        assertEquals(
            listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12)),
            savedSets().single().values
        )
        assertEquals(listOf("9", "11", "12"), shownFields().map { it.number })
    }

    private fun changeDatabase(sql: String) = runBlocking {
        writes.run { }
        database.useWriterConnection { it.executeSQL(sql) }
    }

    @Test
    fun `another Set copies the values of all Parts, and a new unit is for all of them`() {
        show(curls)
        typeCurls()
        tick().performClick()
        app.onNode(hasText(text(R.string.logging_add_set))).performClick()

        app.onNode(unit).performClick()

        val done = listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 12))
        val copied = done.map { it.copy(weight = 2_000, unit = Lb, originalWeight = 900) }
        assertEquals(listOf(done, copied), savedSets().map { it.values })
        // Below the number of the first Set, which has another unit now
        field(text(R.string.logging_weight_of_set, 1)).assert(hasText("kg"))
        assertEquals(listOf("9", "11", "12", "20", "11", "12"), shownFields().map { it.number })
    }

    @Test
    fun `without its tick, a Set keeps the numbers that are on screen`() {
        show(curls)
        typeCurls()
        tick().performClick()

        field(reps("Preacher")).performTextReplacement("")
        // The first number comes back when the cursor leaves it, and only the second one stays empty
        field(reps("Hammer")).performTextReplacement("")
        assertEquals(listOf("9", "11", ""), shownFields().map { it.number })
        tick().performClick()

        tick().assertIsOff()
        assertEquals(listOf("9", "11", ""), shownFields().map { it.number })
        val values = listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg))
        assertEquals(values, savedSets().single().values)
    }

    @Test
    fun `without its tick, a Set loses every number that is not on screen`() {
        show(curls)
        typeCurls()
        tick().performClick()

        // As by voice, without the cursor that brings a number back when it leaves the field
        listOf("Preacher", "Hammer").forEach { part ->
            field(reps(part)).performSemanticsAction(SemanticsActions.SetText) {
                it(AnnotatedString(""))
            }
        }
        assertEquals(listOf("9", "", ""), shownFields().map { it.number })
        tick().performClick()

        tick().assertIsOff()
        val withoutReps = PartValues(900, Kg)
        assertEquals(listOf(withoutReps, withoutReps), savedSets().single().values)
    }

    private val squats = newSuperset(
        "Leg extension + Back squat",
        listOf(partOf(WeightAndReps, Lb, "Leg extension"), partOf(WeightAndReps, Kg, "Back squat"))
    )

    @Test
    fun `a Part in lb and one in kg have a line and a unit of their own`() {
        show(squats)
        val weightInLb = weight("Leg extension") + ", " + text(R.string.unit_lb)
        val weightInKg = weight("Back squat") + ", " + text(R.string.unit_kg)
        val labels = listOf(weightInLb, reps("Leg extension"), weightInKg, reps("Back squat"))
        assertEquals(labels, shownFields().map { it.label })
        assertEquals(listOf(0, 0, 1, 1), lineOfEachField())
        assertNameInFrontOf(weightInLb, "Leg extension")
        assertNameInFrontOf(weightInKg, "Back squat")
        assertUnits("lb", "kg")
        // Each weight has the unit above it, so none is repeated below
        app.onAllNodes(hasText("lb"), useUnmergedTree = true).assertCountEquals(1)
        app.onAllNodes(hasText("kg"), useUnmergedTree = true).assertCountEquals(1)

        labels.zip(listOf("65", "20", "62.5", "5")).forEach { (label, number) ->
            field(label).performTextInput(number)
        }
        val extension = PartValues(6_500, Lb, reps = 20)
        val squat = PartValues(6_250, Kg, reps = 5)
        assertEquals(listOf(extension, squat), savedSets().single().values)

        app.onNode(unitOf("Back squat")).assertHeightIsAtLeast(48.dp).performClick()

        assertUnits("lb", "lb")
        // With one unit, the one above is enough
        field(weight("Back squat")).assertExists()
        val inLb = squat.copy(weight = 13_800, unit = Lb, originalWeight = 6_250)
        assertEquals(listOf(extension, inLb), savedSets().single().values)
    }

    /** Compares the units above the Sets. */
    private fun assertUnits(legExtension: String, backSquat: String) {
        app.onNode(unitOf("Leg extension")).assert(hasText(legExtension))
        app.onNode(unitOf("Back squat")).assert(hasText(backSquat))
    }

    @Test
    fun `the keyboard goes from line to line, and Done ticks the Set`() {
        val parts = listOf(
            partOf(Cardio, Kg, "Elliptical"),
            partOf(Done, Kg, "Stretching"),
            partOf(Time, Kg, "Wall sit")
        )
        show(newSuperset("Elliptical + Stretching + Wall sit", parts))
        assertEquals(listOf(0, 0, 0, 1), lineOfEachField())
        val (incline, wallSit) = shownFields().takeLast(2).map { it.place }
        assertEquals(incline.left to incline.right, wallSit.left to wallSit.right)
        // Also the one without a value, above all Sets and in the first one
        app.onAllNodes(hasText("Stretching")).assertCountEquals(2)

        field(shownFields().first().label).performClick()
        val numbers = listOf("8.5", "12", "4", "45")
        shownFields().zip(numbers).forEach { (shown, number) ->
            tick().assertIsOff()
            field(shown.label).assertIsFocused().performTextInput(number)
            field(shown.label).performImeAction()
        }

        tick().assertIsOn()
        val run = PartValues(seconds = 720, speed = 850, incline = 400)
        val values = listOf(run, PartValues(), PartValues(seconds = 45))
        assertEquals(values, savedSets().single().values)
        assertEquals(numbers, shownFields().map { it.number })
    }

    @Test
    fun `a Shared Weight of three Parts has a line above them, and a tick finds what is missing`() {
        val names = listOf("Preacher", "Hammer", "Shrug")
        show(newSuperset("Curls", names.map { partOf(WeightAndReps, Lb, it) }, true))
        val weight = text(R.string.logging_weight_of_set, 1)
        assertEquals(listOf(weight) + names.map(::reps), shownFields().map { it.label })
        assertEquals(listOf(0, 1, 2, 3), lineOfEachField())
        assertNameInFrontOf(weight, text(R.string.logging_shared_weight))

        field(weight).performTextInput("9")
        field(reps("Preacher")).performTextInput("12")
        field(reps("Shrug")).performTextInput("10")
        tick().performClick()
        field(reps("Hammer")).assertIsFocused().performTextInput("11")
        tick().assertIsOff().performClick()

        tick().assertIsOn()
        val values = listOf(12, 11, 10).map { PartValues(900, Lb, reps = it) }
        assertEquals(values, savedSets().single().values)
    }

    @Test
    @Config(qualifiers = "+en", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `with the largest text, the names are above the fields and no word is broken`() {
        show(squats)

        val names = app.onAllNodes(hasText("Back squat")).fetchSemanticsNodes()
        assertEquals(2, names.size)
        names.forEach { name ->
            assertEquals(1, layoutOf(name).lineCount)
        }
        val field = shownFields().first { it.label.startsWith("Back squat") }
        assertTrue(names.last().boundsInRoot.bottom <= field.place.top)
        assertLargeEnoughToTap()
    }

    @Test
    @Config(qualifiers = "+en", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `long names of Parts are complete with the largest text, and the fields large enough`() {
        val names = listOf("Cable crossover, left arm", "Cable crossover, right arm")
        show(
            newSuperset(
                "Cable crossovers",
                names.map { partOf(WeightAndReps, Kg, it) },
                sharedWeight = true
            )
        )

        names.forEach { name ->
            val layout = layoutOf(app.onNode(hasText(name)).fetchSemanticsNode())
            assertFalse(layout.hasVisualOverflow, name)
            assertEquals(name.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
        }
        assertLargeEnoughToTap()
    }

    @Test
    @Config(qualifiers = "+en-w360dp", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a weight, reps and a time fit next to each other with the largest text, in English`() =
        assertTimeFits()

    @Test
    @Config(qualifiers = "+ko-w360dp", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a weight, reps and a time fit next to each other with the largest text, in Korean`() =
        assertTimeFits()

    private fun assertTimeFits() {
        show(shrugAndWallSit)
        val seconds = "Wall sit, " + text(R.string.logging_seconds_of_set, 1)
        field(text(R.string.logging_weight_of_set, 1)).performTextInput("62.5")
        field(reps("Shrug")).performTextInput("15")
        field(seconds).performTextInput("130")

        assertLargeEnoughToTap()
        // The one with the time below its number is higher
        val places = shownFields().map { it.place }.sortedBy { it.left }
        places.zipWithNext { left, right -> assertTrue(left.right <= right.left, "$places") }
        val time = app.onNode(hasText("2:10"), useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(1, layoutOf(time).lineCount)
        listOf("Shrug", "Wall sit").forEach { name ->
            val layout = layoutOf(app.onNode(hasText(name)).fetchSemanticsNode())
            assertFalse(layout.hasVisualOverflow, name)
        }
    }

    @Test
    fun `Finish waits for the number that is missing in the second Part`() {
        show(curls)
        typeCurls()
        tick().performClick()

        field(reps("Hammer")).performTextReplacement("")
        finish()

        app.waitUntilExactlyOneExists(hasText(text(R.string.finish_number_missing)), WAIT_LIMIT)
        field(reps("Hammer")).assertIsFocused().performTextInput("10")
        finish()
        app.waitUntilExactlyOneExists(hasText(text(R.string.workout_edit)), WAIT_LIMIT)
        val values = listOf(PartValues(900, Kg, reps = 11), PartValues(900, Kg, reps = 10))
        assertEquals(values, savedSets().single().values)
    }

    /** So low because of the keyboard. */
    @Test
    @Config(qualifiers = "+w360dp-h400dp", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `Finish scrolls to the Part with the missing number when the Set does not fit`() {
        val parts = listOf(
            partOf(Cardio, Kg, "Elliptical"),
            partOf(WeightAndReps, Kg, "Back squat"),
            partOf(Time, Kg, "Wall sit")
        )
        show(newSuperset("Elliptical + Back squat + Wall sit", parts))
        val minutes = "Elliptical, " + text(R.string.logging_minutes_of_set, 1)
        val seconds = "Wall sit, " + text(R.string.logging_seconds_of_set, 1)
        listOf(minutes to "12", reps("Back squat") to "5", seconds to "45").forEach {
            field(it.first).performScrollTo().performTextInput(it.second)
        }
        tick().performScrollTo().performClick()

        // With little room, the calendar and the Workout can scroll together, too
        val hasField = hasAnyDescendant(hasSetTextAction())
        val workout = app.onAllNodes(hasScrollAction() and hasField).onLast()
        listOf(seconds to swipeDown, minutes to swipeUp).forEach { (label, away) ->
            field(label).performScrollTo().performTextReplacement("")
            repeat(3) { workout.performTouchInput(away) }
            field(label).assertIsNotDisplayed()

            finish()

            val isMessage = SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)
            app.waitUntilExactlyOneExists(isMessage, WAIT_LIMIT)
            val message = app.onNode(isMessage).fetchSemanticsNode().boundsInRoot
            val place = field(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(place.height >= 48 && place.bottom <= message.top, "$place, $message")
            field(label).performTextInput("50")
        }
    }

    private val swipeDown: TouchInjectionScope.() -> Unit = { swipeDown() }
    private val swipeUp: TouchInjectionScope.() -> Unit = { swipeUp() }

    @Test
    fun `Undo after Finish brings back every number, unit and Original Weight`() {
        show(curls)
        typeCurls()
        tick().performClick()
        app.onNodeWithText(text(R.string.logging_add_set)).performClick()
        app.onNode(unit).performClick()
        val before = savedSets()
        val inLb = PartValues(2_000, Lb, reps = 11, originalWeight = 900)
        assertEquals(listOf(inLb, inLb.copy(reps = 12)), before.last().values)

        finish()
        app.waitUntilExactlyOneExists(hasText(text(R.string.undo)), WAIT_LIMIT)
        assertEquals(before.take(1), savedSets())
        app.onNodeWithText(text(R.string.undo)).performClick()

        app.waitUntilExactlyOneExists(unit, WAIT_LIMIT)
        assertEquals(before, savedSets())
        assertEquals(listOf("9", "11", "12", "20", "11", "12"), shownFields().map { it.number })
    }

    private fun typeCurls() {
        field(text(R.string.logging_weight_of_set, 1)).performTextInput("9")
        field(reps("Preacher")).performTextInput("11")
        field(reps("Hammer")).performTextInput("12")
    }

    private fun finish() = app.onNodeWithText(text(R.string.finish)).performClick()

    private fun layoutOf(text: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    private fun assertLargeEnoughToTap() {
        shownFields().forEach {
            field(it.label).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        val isUnit = hasContentDescription(text(R.string.logging_weight_unit), substring = true)
        val units = app.onAllNodes(isUnit)
        repeat(units.fetchSemanticsNodes().size) {
            units[it].assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
    }

    private class ShownField(val label: String, val number: String, val place: Rect)

    /** In the order of the screen: from the top to the bottom, and from left to right. */
    private fun shownFields(): List<ShownField> {
        app.waitForIdle()
        return app.onAllNodes(isNumberField()).fetchSemanticsNodes().map {
            ShownField(
                it.config[SemanticsProperties.Text].first().text,
                it.config[SemanticsProperties.EditableText].text,
                it.boundsInRoot
            )
        }.sortedWith(compareBy({ it.place.center.y }, { it.place.left }))
    }

    /** The fields of the first line have a 0. */
    private fun lineOfEachField(): List<Int> {
        val places = shownFields().map { it.place.center.y }
        return places.map { places.distinct().indexOf(it) }
    }

    private fun assertNameInFrontOf(label: String, name: String) {
        val field = shownFields().single { it.label == label }.place
        val names = app.onAllNodes(hasText(name)).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue(names.any { it.right <= field.left && it.center.y in field.top..field.bottom })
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
        val viewModel = newCalendarViewModel(database, writes, clock)
        app.runOnUiThread { app.activity.setContent { CalendarScreen(onHistory = {}, viewModel) } }
        app.waitUntilExactlyOneExists(hasText(superset.name), WAIT_LIMIT)
    }

    private fun savedSets(): List<WorkoutSet> {
        app.waitForIdle()
        return runBlocking {
            writes.run { }
            workouts.observe(today).first()!!.entries.single().sets
        }
    }

    private fun weight(part: String) = "$part, " + text(R.string.logging_weight_of_set, 1)

    private fun reps(part: String) = "$part, " + text(R.string.logging_reps_of_set, 1)

    private fun field(label: String) = app.onNode(hasSetTextAction() and hasText(label))

    private fun tick() = app.onNode(hasContentDescription(text(R.string.logging_tick_of_set, 1)))

    private fun unitOf(part: String) =
        hasContentDescription("$part, " + text(R.string.logging_weight_unit))

    private val unit get() = hasContentDescription(text(R.string.logging_weight_unit))

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
