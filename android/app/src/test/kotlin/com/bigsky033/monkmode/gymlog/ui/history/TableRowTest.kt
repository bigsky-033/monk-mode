package com.bigsky033.monkmode.gymlog.ui.history

import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** On this screen, one dp is one pixel. */
@RunWith(RobolectricTestRunner::class)
class TableRowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val sideways = ScrollState(0)

    @Test
    fun `each cell has the width of its column, and the highest one makes the row as high`() {
        show(Alignment.Top)

        assertEquals(Rect(0f, 0f, 80f, 20f), place("first"))
        assertEquals(Rect(80f, 0f, 180f, 30f), place("second"))
        assertEquals(Rect(180f, 0f, 230f, 50f), place("third"))
    }

    @Test
    fun `lower cells can stand at the bottom, as the names of the columns do`() {
        show(Alignment.Bottom)

        assertEquals(Rect(0f, 30f, 80f, 50f), place("first"))
        assertEquals(Rect(80f, 20f, 180f, 50f), place("second"))
        assertEquals(Rect(180f, 0f, 230f, 50f), place("third"))
    }

    @Test
    fun `the first cell stays in place while the others move below it`() {
        show(Alignment.Top)

        app.runOnIdle { runBlocking { sideways.scrollTo(30) } }

        assertEquals(Rect(0f, 0f, 80f, 20f), place("first"))
        assertEquals(50f, place("second").left)
        assertEquals(150f, place("third").left)
    }

    private fun show(alignment: Alignment.Vertical) = app.runOnUiThread {
        app.activity.setContent {
            Box(Modifier.testTag("table").width(150.dp).horizontalScroll(sideways)) {
                TableRow(
                    widths = listOf(80, 100, 50),
                    sideways = sideways,
                    alignment = alignment,
                    first = { Cell("first", height = 20.dp, Modifier.width(80.dp)) }
                ) {
                    Cell("second", height = 30.dp)
                    Cell("third", height = 50.dp)
                }
            }
        }
    }

    @Composable
    private fun Cell(name: String, height: Dp, modifier: Modifier = Modifier) =
        Box(modifier.height(height).testTag(name))

    /** In the table, also the part that is not on screen. */
    private fun place(name: String): Rect {
        val table = app.onNodeWithTag("table").fetchSemanticsNode().positionInRoot
        val cell = app.onNodeWithTag(name).fetchSemanticsNode()
        return Rect(cell.positionInRoot - table, cell.size.toSize())
    }
}
