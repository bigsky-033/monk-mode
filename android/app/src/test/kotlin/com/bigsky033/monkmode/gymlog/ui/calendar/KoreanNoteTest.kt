package com.bigsky033.monkmode.gymlog.ui.calendar

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.annotation.StringRes
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilExactlyOneExists
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.PartValues
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.ui.WAIT_LIMIT
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.util.ReflectionHelpers.callInstanceMethod

/**
 * Types as a Korean keyboard does. It sends each syllable again and again until it is finished. A field that sets its
 * text in between, such as after saving it, would break the syllable.
 */
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class KoreanNoteTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val backSquat = newExercise("Back squat", ExerciseType.WeightAndReps, WeightUnit.Kg)
    private val calendar by lazy { CalendarOnScreen(app, backSquat) }

    /** A syllable is finished when the next one starts. */
    private val steps = listOf("ㅂ 베 벨", "ㅌ 트", "SPACE", "ㅇ 어 업 없", "ㅇ 이", "ENTER", "ㅊ 처 천")
    private val typed = "벨트 없이\n천"

    @Test
    fun `no syllable breaks in the note of a Set, of an entry and of the day`() {
        show()
        assertTyped(R.string.logging_note_of_day) { calendar.saved().note }

        openMenu(text(R.string.menu_of, text(R.string.logging_set_number, 1)))
        assertTyped(R.string.logging_note) { calendar.savedSets.single().note }
        app.onNode(hasContentDescription(text(R.string.close))).performClick()

        openMenu(text(R.string.menu_of, "Back squat"))
        assertTyped(R.string.logging_note) { calendar.saved().entries.single().note }
    }

    @Test
    fun `no syllable breaks in a label that starts like one with another spelling`() {
        show(label = "벨 트")
        openMenu(text(R.string.menu_of, text(R.string.logging_set_number, 1)))
        val keyboard = keyboardOf(R.string.logging_label)

        keyboard.type(steps.take(2), slowly = true)
        assertEquals("벨 트", calendar.savedSets.first().label)
        keyboard.type(steps.subList(2, 5), slowly = true)

        assertEquals("벨트 없이", shown(R.string.logging_label))
        assertEquals("벨트 없이", calendar.savedSets.first().label)
    }

    private fun show(label: String? = null) {
        val set = WorkoutSet("1", listOf(PartValues(6_250, WeightUnit.Kg, 5)))
        val other = label?.let { set.copy(id = "2", label = it) }
        calendar.show(WorkoutEntry("a", backSquat.id, listOfNotNull(set, other)))
    }

    /** Types once so slowly that everything is saved after each key, and then all at once. */
    private fun assertTyped(@StringRes label: Int, saved: () -> String) {
        val keyboard = keyboardOf(label)
        keyboard.type(steps, slowly = true)
        assertEquals(typed, shown(label))
        assertEquals(typed, saved())

        app.runOnIdle {
            keyboard.commitText("\n", 1)
            keyboard.type(steps, slowly = false)
        }
        assertEquals("$typed\n$typed", shown(label))
        assertEquals("$typed\n$typed", saved())
    }

    private fun InputConnection.type(steps: List<String>, slowly: Boolean) = steps.forEach { step ->
        val keys: List<() -> Any> = when (step) {
            "SPACE" -> listOf({ commitText(" ", 1) })

            "ENTER" -> listOf({ commitText("\n", 1) })

            else -> step.split(' ').map { { setComposingText(it, 1) } } +
                { finishComposingText() }
        }
        keys.forEach { key ->
            if (slowly) {
                app.runOnIdle { key() }
                calendar.saved()
            } else {
                key()
            }
        }
    }

    private fun field(@StringRes label: Int) =
        app.onNode(hasSetTextAction() and hasText(text(label)))

    /** The connection that Android asks for when the field gets the focus. A menu has a window of its own. */
    private fun keyboardOf(@StringRes label: Int): InputConnection {
        val view = (field(label).fetchSemanticsNode().root as ViewRootForTest).view
        // Android does this when a window opens. Without it, a field asks for no keyboard.
        app.runOnIdle {
            val focused = ClassParameter.from(Boolean::class.javaPrimitiveType, true)
            callInstanceMethod<Unit>(view.rootView.parent, "windowFocusChanged", focused)
        }
        field(label).performScrollTo().performClick()
        return app.runOnIdle { checkNotNull(view.onCreateInputConnection(EditorInfo())) }
    }

    private fun shown(@StringRes label: Int): String {
        app.waitForIdle()
        return field(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    }

    private fun openMenu(button: String) {
        app.onNode(hasContentDescription(button)).performClick()
        app.waitUntilExactlyOneExists(hasText(text(R.string.logging_note)), WAIT_LIMIT)
    }

    private fun text(@StringRes id: Int, vararg arguments: Any) =
        app.activity.getString(id, *arguments)
}
