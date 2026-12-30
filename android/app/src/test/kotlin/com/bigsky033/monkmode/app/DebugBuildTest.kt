package com.bigsky033.monkmode.app

import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The tests run with the debug build. It can be on the same phone as the real app, which has the training log. */
@RunWith(RobolectricTestRunner::class)
class DebugBuildTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `is another app than the real one, so it can never take its place`() {
        assertEquals("com.bigsky033.monkmode.debug", app.packageName)
    }

    @Test
    @Config(qualifiers = "en")
    fun `has a name of its own in English`() = assertName("Test Monk Mode")

    @Test
    @Config(qualifiers = "ko")
    fun `has a name of its own in Korean`() = assertName("테스트 Monk Mode")

    private fun assertName(name: String) =
        assertEquals(name, app.applicationInfo.loadLabel(app.packageManager).toString())
}
