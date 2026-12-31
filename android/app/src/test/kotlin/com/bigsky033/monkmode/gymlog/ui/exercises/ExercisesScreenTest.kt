package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.lifecycle.SavedStateHandle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseSearch
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Part
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ExercisesScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @BeforeTest
    fun openTab() {
        app.onNode(hasText(text(R.string.tab_exercises)) and isSelectable()).performClick()
        waitFor(text(R.string.exercises_empty))
    }

    @Test
    @Config(qualifiers = "en")
    fun `creates an Exercise and finds it with another spelling, in English`() {
        createAndFind("Leg Press", otherSpelling = "legpress", label = "Weight + reps")
    }

    @Test
    @Config(qualifiers = "ko")
    fun `creates an Exercise and finds it with another spelling, in Korean`() {
        createAndFind("레그프레스", otherSpelling = "레그 프레스", label = "무게 + 횟수")
    }

    private fun createAndFind(name: String, otherSpelling: String, label: String) {
        create(name)
        create("Plank")
        // The search is empty again, so it shows both
        waitFor(name)

        search(otherSpelling)

        waitUntilGone("Plank")
        app.onNodeWithText(name).assertIsDisplayed()
        app.onNodeWithText(label).assertIsDisplayed()
        app.onNodeWithText(text(R.string.exercises_create, otherSpelling)).assertDoesNotExist()
    }

    @Test
    fun `kg is chosen for a weight, and other Exercise Types have no Default Unit`() {
        startCreating("Plank")
        app.onNodeWithText("kg").assertIsSelected()

        app.onNodeWithText(text(R.string.exercise_type_time)).performClick()

        app.onNodeWithText("kg").assertDoesNotExist()
        finishCreating()
        waitFor(text(R.string.exercise_type_time))
    }

    @Test
    fun `says which Exercise has the name already`() {
        create("Leg Press")
        startCreating("Leg")
        changeName("leg press")

        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()

        waitFor(text(R.string.create_exercise_name_taken, "Leg Press"))
    }

    @Test
    fun `closes without creating, and starts again with the default choices`() {
        startCreating("Leg Press")
        app.onNodeWithText("lb").performClick()

        app.onNodeWithContentDescription(text(R.string.close)).performClick()
        waitUntilGone("lb")

        app.onNodeWithText(text(R.string.exercises_create, "Leg Press")).performClick()
        app.onNodeWithText("kg").assertIsSelected()
    }

    @Test
    fun `a new Exercise ends the search, also when its closing sheet is dragged`() {
        startCreating("Leg Press")
        val title = app.onNode(hasText(text(R.string.create_exercise)) and isHeading)
        val openAt = title.fetchSemanticsNode().positionInRoot.y
        app.mainClock.autoAdvance = false
        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()
        app.waitUntil(WAIT_LIMIT) {
            app.mainClock.advanceTimeByFrame()
            title.fetchSemanticsNode().positionInRoot.y > openAt
        }

        title.performTouchInput { swipeUp() }
        app.mainClock.autoAdvance = true

        waitUntilGone(text(R.string.create_exercise_create))
        app.onNode(hasSetTextAction()).assert(hasText("Leg Press").not())
    }

    @Test
    @Config(qualifiers = "en")
    fun `a Tag filters the list until another Exercise is created`() {
        create("Leg Press")
        create("Plank")
        app.onNodeWithText("Leg Press").performClick()
        waitFor("+ New tag")
        app.onNodeWithText("+ New tag").performScrollTo().performClick()
        waitFor("Tag")
        app.onNode(hasSetTextAction() and hasText("Tag")).performTextReplacement("Machine")
        app.onNodeWithText("Add").performClick()
        waitUntilGone("Add")
        app.onNodeWithContentDescription("Back").performClick()

        waitFor("Weight + reps · Machine")
        app.onNodeWithText("Machine").performClick()
        waitUntilGone("Plank")
        app.onNodeWithText("Leg Press").assertIsDisplayed()
        app.onNodeWithText("Machine").assertIsSelected()

        search("plan")
        waitFor("Search in all exercises")
        app.onNodeWithText("Search in all exercises").performClick()
        waitFor("Plank")

        app.onNodeWithText("Machine").performClick()
        create("Leg Curl")
        waitFor("Plank")
        app.onNodeWithText("All").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp-land")
    fun `a tap next to the sheet does not throw away the new Exercise`() {
        startCreating("Leg Press")
        val close = hasContentDescription(text(R.string.close))
        val sheet = app.onNode(isRoot() and hasAnyDescendant(close))

        sheet.performTouchInput { click(Offset(5f, height / 2f)) }
        sheet.performTouchInput { swipeDown() }

        finishCreating()
        waitFor("Leg Press")
    }

    @Test
    fun `the search field keeps its name while it has a text`() {
        search("Leg")

        app.onNode(hasSetTextAction() and hasText("Leg"))
            .assert(hasText(text(R.string.exercises_search)))
    }

    @Test
    @Config(qualifiers = "en")
    fun `a Superset is called one instead of its Exercise Types`() {
        val parts = listOf(
            Part(ExerciseType.Reps, null, "Pull-up"),
            Part(ExerciseType.Time, null, "Plank")
        )
        showOnly(Exercise("1", "Pull-up + Plank", parts))

        app.onNodeWithText("Superset").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun `an Exercise shows its Tags behind its type, in alphabetical order`() {
        val parts = listOf(Part(ExerciseType.Time, null))
        showOnly(Exercise("1", "Plank", parts, tags = setOf("Core", "bodyweight")))

        app.onNodeWithText("Time · bodyweight · Core").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun `an Exercise that cannot be chosen says why, and does not react to a tap`() {
        val names = listOf("Back squat", "Wall sit")
        val exercises = names.map { newExercise(it, ExerciseType.Time, WeightUnit.Kg) }
        val state = ExercisesState(search = ExerciseSearch(exercises, newName = null))
        val tapped = mutableListOf<String>()
        app.runOnUiThread {
            app.activity.setContent {
                ExerciseList(
                    state,
                    onSearch = {},
                    onTap = { tapped += it.name },
                    whyNot = { exercise -> "Not now".takeIf { exercise.name == "Wall sit" } }
                )
            }
        }
        waitFor("Not now")

        names.forEach { app.onNodeWithText(it).performClick() }

        app.onNodeWithText("Wall sit").assert(hasText("Not now")).assertIsNotEnabled()
        app.onNodeWithText("Back squat").assertIsEnabled()
        assertEquals(listOf("Back squat"), tapped)
    }

    @Test
    @Config(qualifiers = "en")
    fun `an empty list can have words of its own`() {
        app.runOnUiThread {
            app.activity.setContent {
                val state = ExercisesState(isCatalogEmpty = true)
                ExerciseList(state, onSearch = {}, onTap = {}, emptyText = "Nothing here")
            }
        }

        waitFor("Nothing here")
        app.onNodeWithText(text(R.string.exercises_empty)).assertDoesNotExist()
    }

    private fun showOnly(exercise: Exercise) {
        val catalog = CatalogStore(inMemoryDatabase(), WriteQueue())
        runBlocking { catalog.save(exercise).getOrThrow() }
        val viewModel = ExercisesViewModel(SavedStateHandle(), catalog)
        app.runOnUiThread { app.activity.setContent { ExercisesScreen(onOpen = {}, viewModel) } }
        waitFor(exercise.name)
    }

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun create(name: String) {
        startCreating(name)
        finishCreating()
        waitFor(name)
    }

    private fun startCreating(name: String) {
        search(name)
        waitFor(text(R.string.exercises_create, name))
        app.onNodeWithText(text(R.string.exercises_create, name)).performClick()
    }

    private fun finishCreating() {
        app.onNodeWithText(text(R.string.create_exercise_create)).performClick()
        waitUntilGone(text(R.string.create_exercise_create))
    }

    private fun search(name: String) {
        app.onNode(hasSetTextAction()).performTextReplacement(name)
    }

    private fun changeName(name: String) {
        app.onNode(hasSetTextAction() and hasText(text(R.string.create_exercise_name)))
            .performTextReplacement(name)
    }

    private fun waitFor(text: String) = app.waitUntilExactlyOneExists(hasText(text), WAIT_LIMIT)

    private fun waitUntilGone(text: String) = app.waitUntilDoesNotExist(hasText(text), WAIT_LIMIT)

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
