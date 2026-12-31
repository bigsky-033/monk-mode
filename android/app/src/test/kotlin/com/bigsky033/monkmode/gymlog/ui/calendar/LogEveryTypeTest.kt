package com.bigsky033.monkmode.gymlog.ui.calendar

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import com.bigsky033.monkmode.gymlog.ui.connectKeyboard
import com.bigsky033.monkmode.gymlog.ui.endAndRestart
import com.bigsky033.monkmode.gymlog.ui.exercises.label
import com.bigsky033.monkmode.gymlog.ui.isNumberField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs the whole app, with its real database. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class LogEveryTypeTest {
    @get:Rule
    val app = createEmptyComposeRule()

    private var activity = Robolectric.buildActivity(MainActivity::class.java)

    @Test
    @Config(qualifiers = "+en")
    fun `logs an Exercise of each type in one Workout, in English`() = logEveryType()

    @Test
    @Config(qualifiers = "+ko")
    fun `logs an Exercise of each type in one Workout, in Korean`() = logEveryType()

    private fun logEveryType() {
        startWith("Stretching", ExerciseType.Done)
        // It needs no number
        assertFields()
        tick.performClick()
        tick.assertIsOn()

        add("Elliptical", ExerciseType.Cardio)
        assertFields(speed to "", minutes to "", incline to "")
        field(speed).performTextInput("8,5")
        // The tick only moves the cursor to what is missing
        tick.performClick()
        tick.assertIsOff()
        field(minutes).assertIsFocused().performTextInput("12")
        field(incline).performTextInput("4")
        tick.performClick()
        tick.assertIsOn()

        add("Air squat", ExerciseType.Reps)
        assertFields(R.string.logging_reps_of_set to "")
        field(R.string.logging_reps_of_set).performTextInput("25")
        field(R.string.logging_reps_of_set).performImeAction()
        tick.assertIsOn()

        add("Wall sit", ExerciseType.Time)
        assertFields(R.string.logging_seconds_of_set to "")
        tick.performClick()
        tick.assertIsOff()
        field(R.string.logging_seconds_of_set).assertIsFocused().performTextInput("60")
        tick.performClick()
        tick.assertIsOn()

        add("Plank", ExerciseType.WeightAndTime)
        assertFields(R.string.logging_weight_of_set to "", R.string.logging_seconds_of_set to "")
        field(R.string.logging_weight_of_set).performTextInput("7.5")
        // It goes on to the time, and Done ticks the Set
        field(R.string.logging_weight_of_set).performImeAction()
        field(R.string.logging_seconds_of_set).assertIsFocused().performTextInput("45")
        tick.assertIsOff()
        field(R.string.logging_seconds_of_set).performImeAction()
        tick.assertIsOn()

        add("Bench press", ExerciseType.WeightAndReps)
        field(R.string.logging_reps_of_set).performTextInput("5")

        app.waitForIdle()
        activity = activity.endAndRestart()

        // The last one is still open, because its Set has no tick
        waitFor(hasSetTextAction() and hasText(text(R.string.logging_weight_of_set, 1)))
        assertFields(
            R.string.logging_weight_of_set to "",
            R.string.logging_reps_of_set to "5"
        )
        open("Elliptical")
        assertFields(speed to "8.5", minutes to "12", incline to "4")
        open("Air squat")
        assertFields(R.string.logging_reps_of_set to "25")
        open("Wall sit")
        assertFields(R.string.logging_seconds_of_set to "60")
        open("Plank")
        assertFields(
            R.string.logging_weight_of_set to "7.5",
            R.string.logging_seconds_of_set to "45"
        )
        open("Stretching")
        assertFields()
        tick.assertIsOn()
    }

    @Test
    fun `the keyboard goes through the fields of cardio, and Done ticks the Set`() {
        startWith("Elliptical", ExerciseType.Cardio)

        field(speed).performClick()
        listOf(speed to "6.5", minutes to "12.5", incline to "0").forEach { (label, number) ->
            field(label).assertIsFocused().performTextInput(number)
            tick.assertIsOff()
            field(label).performImeAction()
        }

        tick.assertIsOn()
        field(incline).assertIsNotFocused()
        assertFields(speed to "6.5", minutes to "12.5", incline to "0")
    }

    @Test
    fun `the keyboard has a decimal point only for a value with decimals`() {
        startWith("Bench press", ExerciseType.WeightAndReps)
        assertTrue(hasDecimalPoint(R.string.logging_weight_of_set))
        assertFalse(hasDecimalPoint(R.string.logging_reps_of_set))

        add("Elliptical", ExerciseType.Cardio)
        listOf(speed, minutes, incline).forEach { assertTrue(hasDecimalPoint(it), text(it, 1)) }

        add("Wall sit", ExerciseType.Time)
        assertFalse(hasDecimalPoint(R.string.logging_seconds_of_set))
    }

    private fun hasDecimalPoint(@StringRes label: Int): Boolean {
        // Android does this when the sheet before it closes. Without it, a field asks for no keyboard.
        app.runOnIdle { activity.windowFocusChanged(true) }
        field(label).requestFocus()
        val info = EditorInfo()
        app.runOnIdle { activity.get().connectKeyboard(info) }
        assertEquals(InputType.TYPE_CLASS_NUMBER, info.inputType and InputType.TYPE_MASK_CLASS)
        return info.inputType and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a time shows its minutes and seconds while it is typed, in English`() = assertTimes(
        minuteTime = "12 minutes 18 seconds",
        secondTimes = listOf("1 minute", "1 minute 1 second", "2 minutes 10 seconds")
    )

    @Test
    @Config(qualifiers = "+ko")
    fun `a time shows its minutes and seconds while it is typed, in Korean`() = assertTimes(
        minuteTime = "12분 18초",
        secondTimes = listOf("1분", "1분 1초", "2분 10초")
    )

    private fun assertTimes(minuteTime: String, secondTimes: List<String>) {
        startWith("Elliptical", ExerciseType.Cardio)
        field(speed).performTextInput("12.3")
        assertTime(speed, null)
        field(minutes).performTextInput("12")
        assertTime(minutes, null)
        // The last 0 is not accepted
        listOf(".", "3", "0").forEach { field(minutes).performTextInput(it) }
        assertNumber(minutes, "12.3")
        assertTime(minutes, "12:18", minuteTime)
        tick.performClick()
        tick.assertIsOn()
        assertTime(minutes, "12:18", minuteTime)
        // The Set still has the old number, but it is not on screen
        field(minutes).performTextReplacement("")
        assertTime(minutes, null)

        add("Wall sit", ExerciseType.Time)
        val seconds = R.string.logging_seconds_of_set
        field(seconds).performTextInput("45")
        assertTime(seconds, null)
        listOf("60" to "1:00", "61" to "1:01", "130" to "2:10").zip(secondTimes)
            .forEach { (typedAndShown, spoken) ->
                val (typed, shown) = typedAndShown
                field(seconds).performTextReplacement(typed)
                assertTime(seconds, shown, spoken)
            }
    }

    /** Below the number, a [shown] time that a screen reader calls [spoken]. */
    private fun assertTime(@StringRes label: Int, shown: String?, spoken: String? = null) {
        app.waitForIdle()
        val field = field(label).fetchSemanticsNode().config
        val texts = field[SemanticsProperties.Text].map { it.text }
        assertEquals(listOfNotNull(text(label, 1), shown), texts)
        val descriptions = field.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        assertEquals(listOfNotNull(spoken), descriptions)
    }

    @Test
    @Config(fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the longest time fits below its number with the largest text`() {
        startWith("Elliptical", ExerciseType.Cardio)
        listOf("12.3" to "12:18", "120.5" to "120:30", "9999.9" to "9999:54").forEach {
            val (typed, shown) = it
            field(minutes).performTextReplacement(typed)

            val time = app.onNode(hasText(shown), useUnmergedTree = true)
            val texts = mutableListOf<TextLayoutResult>()
            time.fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action?.invoke(texts)
            val field = field(minutes).fetchSemanticsNode().size.width
            val space = field - with(app.density) { 8.dp.toPx() }
            val needed = texts.single().multiParagraph.intrinsics.maxIntrinsicWidth
            assertTrue(needed <= space, "$shown needs $needed of $space")
            assertEquals(1, texts.single().lineCount)
        }
    }

    @Test
    fun `an empty optional value stays empty, also in the next Set`() {
        startWith("Elliptical", ExerciseType.Cardio)
        field(minutes).performTextInput("10")
        tick.performClick()

        app.onNode(hasText(text(R.string.logging_add_set))).performClick()

        assertFields(speed to "", minutes to "10", incline to "", set = 2)
        node(hasContentDescription(text(R.string.logging_tick_of_set, 2))).assertIsOff()
    }

    @Test
    fun `a number that the user has emptied does not come back with a new tick`() {
        val required = mapOf(
            ExerciseType.WeightAndReps to R.string.logging_reps_of_set,
            ExerciseType.Reps to R.string.logging_reps_of_set,
            ExerciseType.WeightAndTime to R.string.logging_seconds_of_set,
            ExerciseType.Time to R.string.logging_seconds_of_set,
            ExerciseType.Cardio to minutes
        )
        required.entries.forEachIndexed { index, (type, label) ->
            if (index == 0) startWith("Exercise 0", type) else add("Exercise $index", type)
            field(label).performTextInput("12")
            tick.performClick()
            tick.assertIsOn()

            field(label).performTextReplacement("")
            tick.performClick()
            tick.assertIsOff()
            assertNumber(label, "")
            tick.performClick()
            tick.assertIsOff()
            field(label).assertIsFocused()

            // Now the field shows what is stored
            leaveField()
            assertNumber(label, "")
        }
    }

    @Test
    fun `a ticked Set shows its old number again when the user types no new one`() {
        startWith("Air squat", ExerciseType.Reps)
        val reps = R.string.logging_reps_of_set
        field(reps).performTextInput("25")
        field(reps).performImeAction()

        field(reps).performTextReplacement("")
        // Done has nothing to tick here
        field(reps).performImeAction()
        field(reps).assertIsFocused()
        assertNumber(reps, "")

        leaveField()
        assertNumber(reps, "25")
        tick.assertIsOn()
    }

    @Test
    fun `removing a tick changes no number, also not the one before the unit was switched`() {
        startWith("Leg press", ExerciseType.WeightAndReps)
        val unit = hasContentDescription(text(R.string.logging_weight_unit))
        field(R.string.logging_weight_of_set).performTextInput("47.5")
        field(R.string.logging_reps_of_set).performTextInput("8")
        node(unit).performClick()
        assertNumber(R.string.logging_weight_of_set, "105")
        tick.performClick()

        field(R.string.logging_weight_of_set).performClick()
        tick.performClick()
        tick.assertIsOff()
        node(unit).performClick()

        assertNumber(R.string.logging_weight_of_set, "47.5")
        assertNumber(R.string.logging_reps_of_set, "8")
    }

    /** "Add set" takes the focus away. */
    private fun leaveField() {
        app.onNode(hasText(text(R.string.logging_add_set))).performScrollTo().performClick()
        app.waitForIdle()
    }

    private fun assertNumber(@StringRes label: Int, number: String) {
        app.waitForIdle()
        val shown = field(label).fetchSemanticsNode().config[SemanticsProperties.EditableText]
        assertEquals(number, shown.text, text(label, 1))
    }

    @Test
    fun `only a weight has a unit to switch, and what is just done has one Set`() {
        val found = ExerciseType.entries.associateWith {
            val name = "Exercise ${it.ordinal}"
            if (it.ordinal == 0) startWith(name, it) else add(name, it)
            val unit = hasContentDescription(text(R.string.logging_weight_unit))
            val addSet = hasText(text(R.string.logging_add_set))
            listOf(unit, addSet).map { app.onAllNodes(it).fetchSemanticsNodes().size }
        }

        val expected = mapOf(
            ExerciseType.WeightAndReps to listOf(1, 1),
            ExerciseType.Reps to listOf(0, 1),
            ExerciseType.WeightAndTime to listOf(1, 1),
            ExerciseType.Time to listOf(0, 1),
            ExerciseType.Cardio to listOf(0, 1),
            ExerciseType.Done to listOf(0, 0)
        )
        assertEquals(expected, found)
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a screen reader says the unit of a value in words`() {
        startWith("Elliptical", ExerciseType.Cardio)

        listOf(
            "Speed of set 1, kilometers per hour" to "Speed, kilometers per hour",
            "Time of set 1, minutes" to "Time, minutes",
            "Incline of set 1, percent" to "Incline, percent"
        ).forEach { (label, column) ->
            app.onNode(hasSetTextAction() and hasText(label)).assertExists()
            app.onNode(hasContentDescription(column)).assertExists()
        }

        add("Wall sit", ExerciseType.Time)
        app.onNode(hasSetTextAction() and hasText("Time of set 1, seconds")).assertExists()
        app.onNode(hasContentDescription("Time, seconds")).assertExists()
    }

    @Test
    @Config(fontScale = 2f)
    fun `a row of cardio is large enough to tap, also with the largest text`() {
        startWith("Elliptical", ExerciseType.Cardio)

        listOf(speed, minutes, incline).forEach {
            field(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        tick.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = "+en", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the column names of cardio do not touch with the largest text, in English`() =
        assertColumnNamesApart()

    @Test
    @Config(qualifiers = "+ko", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the column names of cardio do not touch with the largest text, in Korean`() =
        assertColumnNamesApart()

    private fun assertColumnNamesApart() {
        startWith("Elliptical", ExerciseType.Cardio)

        val names = listOf(
            R.string.logging_set,
            R.string.logging_speed,
            R.string.logging_minutes,
            R.string.logging_incline
        )
        // As wide as the text, also when that is wider than its column
        val places = names.map { app.onNode(hasText(text(it))).fetchSemanticsNode() }
            .map { it.positionInRoot.x to it.positionInRoot.x + it.size.width }
        places.zipWithNext { (_, end), (nextStart, _) ->
            assertTrue(end < nextStart, "$places")
        }
    }

    @Test
    fun `reps that were logged stay when their Exercise gets a weight`() {
        startWith("Air squat", ExerciseType.Reps)
        field(R.string.logging_reps_of_set).performTextInput("25")
        tick.performClick()

        tap(isSelectable() and hasText(text(R.string.tab_exercises)))
        tap(hasText("Air squat") and hasText(text(R.string.exercise_type_reps)))
        tap(isSelectable() and hasText(text(R.string.exercise_type_weight_and_reps)))
        tap(hasText("lb"))
        tap(hasText(text(R.string.exercise_change)))
        app.waitUntilDoesNotExist(hasText(text(R.string.exercise_change)), WAIT_LIMIT)
        tap(isSelectable() and hasText(text(R.string.tab_calendar)))

        waitFor(hasContentDescription(text(R.string.logging_weight_unit)) and hasText("lb"))
        assertFields(
            R.string.logging_weight_of_set to "",
            R.string.logging_reps_of_set to "25"
        )
        tick.assertIsOn()
        field(R.string.logging_weight_of_set).performTextInput("7.5")
        assertFields(
            R.string.logging_weight_of_set to "7.5",
            R.string.logging_reps_of_set to "25"
        )
    }

    @Test
    @Config(qualifiers = "+en")
    fun `a time stays when its Exercise gets a weight, which Edit can fill in, in English`() =
        assertWeightAdded("45 sec", "7.5 × 45 sec")

    @Test
    @Config(qualifiers = "+ko")
    fun `a time stays when its Exercise gets a weight, which Edit can fill in, in Korean`() =
        assertWeightAdded("45초", "7.5 × 45초")

    private fun assertWeightAdded(before: String, after: String) {
        startWith("Wall sit", ExerciseType.Time)
        field(R.string.logging_seconds_of_set).performTextInput("45")
        tick.performClick()
        tap(hasText(text(R.string.finish)))
        waitFor(hasText(before))

        tap(isSelectable() and hasText(text(R.string.tab_exercises)))
        tapLater(hasText("Wall sit") and hasText(text(R.string.exercise_type_time)))
        tap(isSelectable() and hasText(text(R.string.exercise_type_weight_and_time)))
        tap(hasText(text(R.string.exercise_change)))
        app.waitUntilDoesNotExist(hasText(text(R.string.exercise_change)), WAIT_LIMIT)
        tap(isSelectable() and hasText(text(R.string.tab_calendar)))
        waitFor(hasText(before))

        tap(hasText(text(R.string.workout_edit)))
        waitFor(hasContentDescription(text(R.string.logging_weight_unit)) and hasText("kg"))
        tick.assertIsOn()
        assertFields(R.string.logging_weight_of_set to "", R.string.logging_seconds_of_set to "45")
        field(R.string.logging_weight_of_set).performTextInput("7.5")
        tapLater(hasText(text(R.string.finish)))
        waitFor(hasText(after))
    }

    /** Longer after the last tap than a double tap, of which the app ignores the second one. */
    private fun tapLater(matcher: SemanticsMatcher) {
        app.mainClock.advanceTimeBy(1_000)
        tap(matcher)
    }

    private val speed = R.string.logging_speed_of_set
    private val minutes = R.string.logging_minutes_of_set
    private val incline = R.string.logging_incline_of_set

    /** Compares the fields of a [set] with their labels and their numbers, in the order on screen. */
    private fun assertFields(vararg expected: Pair<Int, String>, set: Int = 1) {
        val fields = app.onAllNodes(isNumberField()).fetchSemanticsNodes()
            // The middle, because a field with a time below its number can be higher than the others
            .sortedWith(
                compareBy({ it.positionInRoot.y + it.size.height / 2 }, { it.positionInRoot.x })
            )
            .map {
                it.config[SemanticsProperties.Text] to
                    it.config[SemanticsProperties.EditableText]
            }
            .map { (texts, number) -> texts.first().text to number.text }
        val inSet = fields.drop(fields.size - expected.size)
        assertEquals(expected.map { (label, number) -> text(label, set) to number }, inSet)
        if (set == 1) assertEquals(expected.size, fields.size)
    }

    private val tick get() = node(hasContentDescription(text(R.string.logging_tick_of_set, 1)))

    private fun field(@StringRes label: Int) =
        app.onNode(hasSetTextAction() and hasText(text(label, 1)))

    private fun startWith(name: String, type: ExerciseType) {
        activity.setup()
        tap(hasText(text(R.string.calendar_start_empty)))
        create(name, type)
    }

    private fun add(name: String, type: ExerciseType) {
        node(hasText(text(R.string.logging_add_exercise_button))).performScrollTo().performClick()
        create(name, type)
    }

    /** Creates an Exercise from the search, and with it a new entry, which is open. */
    private fun create(name: String, type: ExerciseType) {
        waitFor(hasText(text(R.string.exercises_search)))
        app.onNode(hasSetTextAction() and hasText(text(R.string.exercises_search)))
            .performTextReplacement(name)
        tap(hasText(text(R.string.exercises_create, name)))
        tap(isSelectable() and hasText(text(type.label)))
        tap(hasText(text(R.string.create_exercise_create)))
        app.waitUntilDoesNotExist(hasText(text(R.string.logging_add_exercise)), WAIT_LIMIT)
        waitFor(hasText(name))
    }

    private fun open(name: String) {
        app.onNode(hasText(name)).performScrollTo().performClick()
        app.waitForIdle()
    }

    private fun tap(matcher: SemanticsMatcher) {
        node(matcher).performClick()
    }

    private fun node(matcher: SemanticsMatcher) = waitFor(matcher).let { app.onNode(matcher) }

    private fun waitFor(matcher: SemanticsMatcher) =
        app.waitUntilExactlyOneExists(matcher, WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        activity.get().getString(id, *arguments)
}
