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
 * Asks the database again after a moment when it could not answer. Until then, whoever listens knows as much as before the
 * failure. So nothing ever looks empty because of it, and the app does not crash.
 */
internal fun <T> Flow<T>.untilItCanBeRead(): Flow<T> = retryWhen { failure, attempt ->
    val isFailedRead = failure is Exception && failure !is CancellationException
    if (isFailedRead) {
        logFailedRead(failure)
        delay((attempt + 1).coerceAtMost(10).seconds)
    }
    isFailedRead
}

/** Through Java, because Android's own Log throws in a plain unit test. On the phone, both end up in the same place. */
private fun logFailedRead(failure: Throwable) =
    Logger.getLogger("MonkMode").log(Level.WARNING, "The database could not be read", failure)
