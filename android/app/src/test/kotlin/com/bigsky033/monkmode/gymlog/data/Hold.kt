package com.bigsky033.monkmode.gymlog.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Imitates a slow database: nothing that is asked for after this is read or written until the result is completed. So no
 * answer can be there before the test wants it.
 */
fun CoroutineScope.hold(writes: WriteQueue) = CompletableDeferred<Unit>().also {
    launch(start = CoroutineStart.UNDISPATCHED) { writes.run { it.await() } }
}
