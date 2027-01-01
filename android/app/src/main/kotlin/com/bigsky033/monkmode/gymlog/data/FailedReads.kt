package com.bigsky033.monkmode.gymlog.data

import java.util.logging.Level
import java.util.logging.Logger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

/**
 * What [read] returns, or null when the database cannot read it. That is not the same as that there is nothing. So nobody
 * may save, delete or finish anything because of it.
 *
 * It is for whoever asks only once, and then decides what the user sees. A write does not need it. It reads inside itself,
 * and so it fails as a whole.
 */
suspend fun <T : Any> readOrNull(read: suspend () -> T): T? = try {
    read()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    logFailedRead(failure)
    null
}

/**
 * Every [Flow] that a store gets from the database goes through this.
 *
 * Asks the database again after a moment when it could not answer. Until then, whoever listens knows as much as before the
 * failure. So nothing ever looks empty because of it, and the app does not crash.
 *
 * Even when it answers then, Room may never tell of a change again, until the app is started anew. So the user has to know
 * of the failure in any case, through [writes].
 */
internal fun <T> Flow<T>.untilItCanBeRead(writes: WriteQueue): Flow<T> =
    retryWhen { failure, attempt ->
        val isFailedRead = failure is Exception && failure !is CancellationException
        if (isFailedRead) {
            logFailedRead(failure)
            writes.tellOfFailedRead()
            delay((attempt + 1).coerceAtMost(10).seconds)
        }
        isFailedRead
    }

/** Through Java, because Android's own Log throws in a plain unit test. On the phone, both end up in the same place. */
private fun logFailedRead(failure: Throwable) =
    Logger.getLogger("MonkMode").log(Level.WARNING, "The database could not be read", failure)
