package com.bigsky033.monkmode.gymlog.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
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
        assertTrue(writes.run { error("The disk is full") }.isFailure)

        assertEquals(Result.success("saved"), writes.run { "saved" })
    }

    @Test
    fun `the app learns of a failed write, also when its screen was left`() = runTest {
        val mayWrite = CompletableDeferred<Unit>()
        val screen = launch(start = CoroutineStart.UNDISPATCHED) {
            writes.run {
                mayWrite.await()
                error("The disk is full")
            }
        }

        screen.cancelAndJoin()
        mayWrite.complete(Unit)

        assertEquals("The disk is full", writes.failure.first { it != null }?.message)
    }

    @Test
    fun `the app also learns of a write that ends itself like a cancelled one`() = runTest {
        writes.run { throw CancellationException("Too slow") }

        assertEquals("Too slow", writes.failure.value?.message)
    }

    @Test
    fun `a failure stays until the user knows of it`() = runTest {
        writes.run { error("The disk is full") }
        val first = assertNotNull(writes.failure.value)
        writes.run { }
        assertEquals(first, writes.failure.value)

        writes.run { error("The disk is still full") }
        writes.clear(first)
        val second = assertNotNull(writes.failure.value)
        assertEquals("The disk is still full", second.message)

        writes.clear(second)
        assertNull(writes.failure.value)
    }

    @Test
    fun `a write inside another write fails instead of waiting forever`() =
        runTest(timeout = 5.seconds) {
            val result = writes.run { writes.run { "never saved" } }

            assertEquals(
                "A write cannot start another write",
                result.exceptionOrNull()?.message
            )
        }

    @Test
    fun `a read waits for the writes before it, and the next write waits for the read`() = runTest {
        val mayEnd = CompletableDeferred<Unit>()
        val done = mutableListOf<String>()

        val all = listOf<suspend () -> Unit>(
            {
                writes.run {
                    mayEnd.await()
                    done += "write"
                }
            },
            { writes.read { done += "read" } },
            { writes.run { done += "next write" } }
        ).map { launch(start = CoroutineStart.UNDISPATCHED) { it() } }
        mayEnd.complete(Unit)
        all.forEach { it.join() }

        assertEquals(listOf("write", "read", "next write"), done)
    }

    @Test
    fun `a read inside a write fails instead of waiting forever`() = runTest(timeout = 5.seconds) {
        val result = writes.run { writes.read { "never read" } }

        assertEquals("A write cannot start another write", result.exceptionOrNull()?.message)
    }

    @Test
    fun `a read that fails is no failed write`() = runTest {
        assertFailsWith<IllegalStateException> { writes.read { error("Damaged") } }

        assertNull(writes.failure.value)
        assertEquals(Result.success("saved"), writes.run { "saved" })
    }
}
