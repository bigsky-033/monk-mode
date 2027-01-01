package com.bigsky033.monkmode.gymlog.data

import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException

/**
 * What [read] returns, or null when the database cannot read it. That is not the same as that there is nothing. So nobody
 * may save, delete or finish anything because of it.
 */
suspend fun <T : Any> readOrNull(read: suspend () -> T): T? = try {
    read()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    logFailedRead(failure)
    null
}

/** Through Java, because Android's own Log throws in a plain unit test. On the phone, both end up in the same place. */
private fun logFailedRead(failure: Throwable) =
    Logger.getLogger("MonkMode").log(Level.WARNING, "The database could not be read", failure)
