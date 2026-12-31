package com.bigsky033.monkmode.gymlog.data

import androidx.room3.PooledConnection
import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.room3.withWriteTransaction
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest

/** Without the [WaitingDriver], the first two would fail, and with a little bad luck they would crash the whole process. */
class WaitingDriverTest {
    private val database = inMemoryDatabase()

    @AfterTest
    fun close() = database.close()

    @Test
    fun `closing waits for a query, which still gets everything`() =
        closeDuring { goOn -> useReaderConnection { it.readTwoRows(goOn) } }

    @Test
    fun `closing waits for a transaction, also between two queries`() = closeDuring { goOn ->
        withWriteTransaction {
            readTwoRows()
            goOn()
            readTwoRows()
        }
    }

    @Test
    fun `closing fails when a query does not end`() = runTest {
        val database = Room.inMemoryDatabaseBuilder<GymLogDatabase>()
            .open(WaitingDriver(longestWait = 50.milliseconds))
        val hasBegun = CompletableDeferred<Unit>()
        val mayEnd = CompletableDeferred<Unit>()
        val reading = async(Dispatchers.IO) {
            database.useReaderConnection {
                it.readTwoRows {
                    hasBegun.complete(Unit)
                    mayEnd.await()
                }
            }
        }
        hasBegun.await()

        assertFailsWith<IllegalStateException> { database.close() }

        mayEnd.complete(Unit)
        assertEquals(listOf(1, 2), reading.await())
    }

    @Test
    fun `closing fails when two queries were in one connection at once`() {
        val connection = duringPrepare { prepareAndClose() }

        val failure = assertFailsWith<IllegalStateException> { connection.close() }
        listOf("first", "second").forEach { assertContains(failure.message.orEmpty(), it) }
    }

    @Test
    fun `Room may ask for a transaction during a query`() =
        duringPrepare { inTransaction() }.close()

    /** Returns a connection after its [second] use began while another thread was inside a call. */
    private fun duringPrepare(second: SQLiteConnection.() -> Unit): SQLiteConnection {
        val hasBegun = CountDownLatch(1)
        val mayEnd = CountDownLatch(1)
        val slowDriver = object : SQLiteDriver {
            override fun open(fileName: String): SQLiteConnection {
                val connection = BundledSQLiteDriver().open(fileName)
                return object : SQLiteConnection by connection {
                    override fun prepare(sql: String): SQLiteStatement {
                        hasBegun.countDown()
                        mayEnd.await()
                        return connection.prepare(sql)
                    }
                }
            }
        }
        val connection = WaitingDriver(driver = slowDriver).open(":memory:")
        val inside = thread(name = "first") { connection.prepareAndClose() }
        hasBegun.await()
        val waiting = thread(name = "second") { connection.second() }
        while (waiting.state != Thread.State.WAITING) Thread.sleep(1)
        mayEnd.countDown()
        inside.join()
        waiting.join()
        return connection
    }

    /** As Room does it. */
    private fun SQLiteConnection.prepareAndClose() = prepare("VALUES (1)").use {
        it.clearBindings()
    }

    /** Closes the database in the middle of [work], where that calls the function that it gets. */
    private fun closeDuring(work: suspend GymLogDatabase.(suspend () -> Unit) -> List<Int>) =
        runTest {
            val hasBegun = CompletableDeferred<Unit>()
            val mayGoOn = CompletableDeferred<Unit>()
            val working = async(Dispatchers.IO) {
                database.work {
                    hasBegun.complete(Unit)
                    mayGoOn.await()
                }
            }
            hasBegun.await()
            val closing = FutureTask { database.close() }
            thread { closing.run() }

            // Enough time for one that does not wait
            assertFailsWith<TimeoutException> { closing.get(200, TimeUnit.MILLISECONDS) }
            mayGoOn.complete(Unit)

            assertEquals(listOf(1, 2), working.await())
            closing.get()
            assertFails { database.useReaderConnection { it.readTwoRows() } }
        }

    private suspend fun PooledConnection.readTwoRows(between: suspend () -> Unit = {}) =
        usePrepared("VALUES (1), (2)") { row ->
            row.step()
            val first = row.getInt(0)
            between()
            row.step()
            listOf(first, row.getInt(0))
        }
}
