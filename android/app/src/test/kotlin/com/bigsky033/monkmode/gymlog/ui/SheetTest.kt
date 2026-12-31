package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.toSize
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.app.MainActivity
import com.bigsky033.monkmode.gymlog.ui.routines.RoutineRobot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Opens every sheet with a text field, in the whole app. */
@Config(qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class SheetTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    fun `the keyboard moves nothing in a sheet with a text field`() = assertNothingMoves()

    @Test
    @Config(fontScale = 2f)
    fun `the keyboard moves nothing with the largest text either`() = assertNothingMoves()

    private fun assertNothingMoves() = with(robot) {
        openTab()
        tap(R.string.routines_new_button)
        assertStays(R.string.routines_new, R.string.routine_name, R.string.routines_create)
        closeSheet()
        createRoutine("Squat day")
        tap(hasContentDescription(text(R.string.exercise_rename)))
        assertStays(R.string.exercise_rename, R.string.routine_name, R.string.exercise_save)
        closeSheet()
        goBack()

        openTab(R.string.tab_exercises)
        type(R.string.exercises_search, "Back squat")
        tap(hasText(text(R.string.exercises_create, "Back squat")))
        // Its button is further down
        assertStays(R.string.create_exercise, R.string.create_exercise_name)
        app.onNode(hasText(text(R.string.create_exercise_create))).performScrollTo()
        tap(R.string.create_exercise_create)
        waitUntilGone(titleOf(text(R.string.create_exercise)))

        tap(hasText("Back squat") and hasClickAction() and hasSetTextAction().not())
        tap(hasContentDescription(text(R.string.exercise_rename)))
        val name = R.string.create_exercise_name
        assertStays(R.string.exercise_rename, name, R.string.exercise_save)
        closeSheet()
        listOf(
            R.string.exercise_add_alias to R.string.exercise_alias,
            R.string.exercise_new_tag to R.string.exercise_tag
        ).forEach { (title, field) ->
            val button = hasText("+ " + text(title))
            waitFor(button)
            app.onNode(button).performScrollTo()
            tap(button)
            assertStays(title, field, R.string.exercise_add)
            closeSheet()
        }
    }

    /** The [button] is above the keyboard, too. */
    private fun RoutineRobot.assertStays(
        @StringRes title: Int,
        @StringRes field: Int,
        @StringRes button: Int? = null
    ) {
        val parts = listOfNotNull(
            titleOf(text(title)),
            hasSetTextAction() and hasText(text(field)),
            button?.let { hasText(text(it)) and hasClickAction() }
        )
        parts.forEach { waitFor(it) }
        app.waitForIdle()
        val sheet = ShadowDialog.getLatestDialog().window!!
        val before = parts.map { place(it) }

        app.setKeyboard(isOpen = true, sheet)
        app.waitForIdle()
        assertEquals(before, parts.map { place(it) })
        if (button != null) {
            val end = sheet.decorView.height - KEYBOARD_HEIGHT
            assertTrue(before.last().bottom <= end, "$before, but the keyboard is at $end")
        }

        app.setKeyboard(isOpen = false, sheet)
        app.waitForIdle()
        assertEquals(before, parts.map { place(it) })
    }

    /** Also of what is not in sight. */
    private fun place(matcher: SemanticsMatcher) =
        app.onNode(matcher).fetchSemanticsNode().run { Rect(positionInRoot, size.toSize()) }
}
