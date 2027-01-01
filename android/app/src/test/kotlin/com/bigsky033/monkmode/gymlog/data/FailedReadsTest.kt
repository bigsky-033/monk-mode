package com.bigsky033.monkmode.gymlog.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

/** A database that cannot answer for a moment. */
class FailedReadsTest {
    @Test
    fun `a read that fails is not one that finds nothing, and ends with whoever has asked`() =
        runTest {
            assertEquals(1, readOrNull { 1 })
            assertNull(readOrNull<Int> { error("Refused by the test") })
            assertFailsWith<CancellationException> {
                readOrNull<Int> { throw CancellationException("Ended by the test") }
            }
        }
}
