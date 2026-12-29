package com.bigsky033.monkmode.gymlog.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs all writes of the app one after the other, in the order they were asked for. So an older value is never saved
 * after a newer one. Leaving a screen does not cancel a write, because the queue lives as long as the app.
 */
@Singleton
class WriteQueue @Inject constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val turn = Mutex()

    /** Waits for the writes before it, and returns what [write] returns. Fails inside another [write]. */
    suspend fun <T> run(write: suspend () -> T): T {
        // It would wait for the outer write, which waits for it
        check(currentCoroutineContext()[InsideWrite] == null) {
            "A write cannot start another write"
        }
        return scope
            // Undispatched, so that it takes its place in the queue before the caller goes on
            .async(InsideWrite, CoroutineStart.UNDISPATCHED) { turn.withLock { write() } }
            .await()
    }
}

/** Marks the coroutines that belong to a write. */
private object InsideWrite : CoroutineContext.Element, CoroutineContext.Key<InsideWrite> {
    override val key get() = this
}
