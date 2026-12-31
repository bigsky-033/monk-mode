package com.bigsky033.monkmode.gymlog.ui.routines

import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.bigsky033.monkmode.app.MainActivity
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the whole app, with its real database. */
@Config(qualifiers = "w360dp-h640dp")
@RunWith(RobolectricTestRunner::class)
class RoutineScreenTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private val robot by lazy { RoutineRobot(app) }

    @Test
    fun `the page closes when there is no such Routine`() {
        var isClosed = false
        app.runOnUiThread {
            app.activity.setContent { RoutineScreen("1", onBack = { isClosed = true }) }
        }

        robot.waitUntil {
            app.waitForIdle()
            isClosed
        }
    }
}
