package com.bigsky033.monkmode.gymlog.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The SQLite of the app, for a database that a test closes.
 *
 * A test can end while something in the background still reads or writes. Room closes the database anyway, and SQLite goes
 * on with memory that is already free. That crashes the whole process, in this test or in a later one. So here, closing
 * waits for the end of the query or the transaction, and only one thread at a time gets into a connection. Whatever comes
 * after that fails, as always when a database is closed.
 *
 * Two queries at once in one connection could crash, too. Room prevents that. If it happens anyway, the second one waits
 * here, and closing fails.
 *
 * The app does not need this, because it never closes its database.
 */
class WaitingDriver(
    private val longestWait: Duration = 10.seconds,
    private val driver: SQLiteDriver = BundledSQLiteDriver()
) : SQLiteDriver {
    override fun open(fileName: String): SQLiteConnection =
        WaitingConnection(driver.open(fileName), longestWait)
}

private class WaitingConnection(
    private val connection: SQLiteConnection,
    private val longestWait: Duration
) : SQLiteConnection {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()

    /** The last thread that was in here. */
    private var user: Thread? = null

    /** The one that is in here right now, but not to close something. */
    @Volatile private var caller: Thread? = null

    /** What went wrong when two threads were in here at once. */
    private var mistake: String? = null

    /** Those that are not done with their query. */
    private val running = mutableSetOf<SQLiteStatement>()
    private var isClosed = false

    private val isInUse get() = !isClosed && (running.isNotEmpty() || connection.inTransaction())

    private fun <T> enter(call: () -> T): T {
        val thread = Thread.currentThread()
        val other = if (lock.tryLock()) null else caller.also { lock.lock() }
        try {
            other?.let { mistake = "$thread used a connection while $it did. That can crash" }
            user = thread
            caller = thread
            return call()
        } finally {
            caller = null
            changed.signalAll()
            lock.unlock()
        }
    }

    private fun closeWhenFree(close: () -> Unit) = lock.withLock {
        // Room also closes a statement in the middle of its own work. There, it would wait for itself. This also means that
        // a transaction is cut off when the thread that closes was the last one in here. It fails then, but nothing crashes.
        while (user != Thread.currentThread() && isInUse) {
            check(changed.await(longestWait.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
                "A test closes its database, but a query or a transaction in $user does not end"
            }
        }
        close()
    }

    override fun prepare(sql: String): SQLiteStatement =
        enter { WaitingStatement(connection.prepare(sql)).also { running += it } }

    /**
     * Room asks this once more after its work. If it threw then, that work would fail, although it is done. It may also
     * ask it during a query, and that is no mistake.
     */
    override fun inTransaction() = lock.withLock { !isClosed && connection.inTransaction() }

    override fun close() = closeWhenFree {
        isClosed = true
        connection.close()
        mistake?.let { error(it) }
    }

    private inner class WaitingStatement(private val statement: SQLiteStatement) : SQLiteStatement {
        private fun <T> query(call: SQLiteStatement.() -> T): T = enter {
            running += this
            statement.call()
        }

        override fun step() = query { step() }

        /** The work with a query ends with [clearBindings], but Room leaves that out when this throws. */
        override fun reset() = runCatching { query { reset() } }
            .onFailure { enter { running -= this } }
            .getOrThrow()

        override fun clearBindings() = enter {
            running -= this
            statement.clearBindings()
        }

        override fun close() = closeWhenFree {
            running -= this
            statement.close()
        }

        override fun bindBlob(index: Int, value: ByteArray) = query { bindBlob(index, value) }

        override fun bindDouble(index: Int, value: Double) = query { bindDouble(index, value) }

        override fun bindLong(index: Int, value: Long) = query { bindLong(index, value) }

        override fun bindText(index: Int, value: String) = query { bindText(index, value) }

        override fun bindNull(index: Int) = query { bindNull(index) }

        override fun getBlob(index: Int) = query { getBlob(index) }

        override fun getDouble(index: Int) = query { getDouble(index) }

        override fun getLong(index: Int) = query { getLong(index) }

        override fun getText(index: Int) = query { getText(index) }

        override fun isNull(index: Int) = query { isNull(index) }

        override fun getColumnCount() = query { getColumnCount() }

        override fun getColumnName(index: Int) = query { getColumnName(index) }

        override fun getColumnType(index: Int) = query { getColumnType(index) }
    }
}
