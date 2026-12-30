package com.bigsky033.monkmode.app

import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The tests run with the debug build. It can be on the same phone as the real app, which has the training log. */
@RunWith(RobolectricTestRunner::class)
class DebugBuildTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `is another app than the real one, so it can never take its place`() {
        assertEquals("com.bigsky033.monkmode.debug", app.packageName)
    }
}
