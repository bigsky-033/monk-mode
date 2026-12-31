package com.bigsky033.monkmode.gymlog.ui

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.job

/**
 * A screen that is busy, and takes up its work only when the test says so. So it hears late what the database has
 * answered to anything that was asked in its [scope].
 */
class BusyScreen {
    private val work = Channel<Runnable>(UNLIMITED)

    val scope = CoroutineScope(
        Job() + object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                work.trySend(block)
            }
        }
    )

    /** Takes up its work, on the thread of the test, until everything in its [scope] has ended. */
    suspend fun catchUp() {
        while (scope.coroutineContext.job.children.any()) takeUpNext()
    }

    /** Waits for the next piece of work if there is none. */
    suspend fun takeUpNext() = work.receive().run()
}
