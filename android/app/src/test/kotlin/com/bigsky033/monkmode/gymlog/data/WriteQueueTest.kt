package com.bigsky033.monkmode.gymlog.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class WriteQueueTest {
    private val writes = WriteQueue()

    @Test
    fun `runs writes in the order they were asked for`() = runTest {
        val firstMayEnd = CompletableDeferred<Unit>()
        val done = mutableListOf<Int>()

        val first = launch(start = CoroutineStart.UNDISPATCHED) {
            writes.run {
                firstMayEnd.await()
                done += 0
            }
        }
        val others = (1..20).map { number ->
            launch(start = CoroutineStart.UNDISPATCHED) { writes.run { done += number } }
        }
        firstMayEnd.complete(Unit)
        (others + first).forEach { it.join() }

        assertEquals((0..20).toList(), done)
    }

    @Test
    fun `a write goes on when the screen that asked for it is left`() = runTest {
        val mayWrite = CompletableDeferred<Unit>()
        val written = CompletableDeferred<Unit>()
        val screen = launch(start = CoroutineStart.UNDISPATCHED) {
            writes.run {
                mayWrite.await()
                written.complete(Unit)
            }
        }

        screen.cancelAndJoin()
        mayWrite.complete(Unit)

        written.await()
    }

    @Test
    fun `a failed write does not stop the next one`() = runTest {
        assertFailsWith<IllegalStateException> { writes.run { error("The disk is full") } }

        assertEquals("saved", writes.run { "saved" })
    }

    @Test
    fun `a write inside another write fails instead of waiting forever`() =
        runTest(timeout = 5.seconds) {
            val failure = assertFailsWith<IllegalStateException> {
                writes.run { writes.run { "never saved" } }
            }

            assertEquals("A write cannot start another write", failure.message)
        }
}
