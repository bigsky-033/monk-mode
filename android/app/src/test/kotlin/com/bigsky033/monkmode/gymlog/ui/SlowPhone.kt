package com.bigsky033.monkmode.gymlog.ui

import com.bigsky033.monkmode.gymlog.data.WriteQueue
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/** What is on the screen of a [SlowPhone], with its real store behind it. */
interface OnSlowPhone<T : Any> {
    suspend fun edit(change: (T?) -> T?): Result<T?>
    suspend fun read(): T?
    fun setUnsaved(content: T?, screen: Any)
    fun withoutDeletedExercises(content: T): T?
}

/**
 * A phone on which anything can take long. The test says when the database does the next thing, when it tells of a change,
 * and which work the screen takes up next. So every order is possible, and also the same one again.
 *
 * It uses the real [WriteQueue], and is for one thread only.
 */
class SlowPhone<T : Any>(private val writes: WriteQueue, private val content: OnSlowPhone<T>) {
    /** What the screen still has to do. An answer of the database waits here until the screen hears it. */
    val work = mutableListOf<Runnable>()

    val screen = CoroutineScope(
        Job() + object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                work += block
            }
        }
    )

    /** What the database still has to do, in the order of the [WriteQueue]. */
    val turns = ArrayDeque<suspend () -> Unit>()

    private val background = CoroutineScope(Job())

    /** What is saved after the last [takeTurn]. */
    var inDatabase: T? = null
        private set
    private val news = Channel<T?>(UNLIMITED)

    /** Whether something has changed in the database that it has not told yet. */
    var hasNews = true
        private set

    /** Asks the [WriteQueue] now. When it is the turn of this [question], [answer] gets what it has returned. */
    fun <R> ask(question: suspend () -> R, answer: (R) -> Unit) {
        val mayBegin = CompletableDeferred<Unit>()
        background.launch(start = CoroutineStart.UNDISPATCHED) { writes.run { mayBegin.await() } }
        val asked = background.async(start = CoroutineStart.UNDISPATCHED) { question() }
        turns += {
            mayBegin.complete(Unit)
            answer(asked.await())
        }
    }

    suspend fun takeTurn() {
        turns.removeFirst().invoke()
        val now = content.read()
        if (now != inDatabase) hasNews = true
        inDatabase = now
    }

    /** Like Room, it leaves out what was there only for a short time. */
    fun tellNews() {
        hasNews = false
        news.trySend(inDatabase)
    }

    /** The next one takes its place when the user leaves it and comes back. */
    var shown = OnScreen()

    inner class OnScreen : Shown<T>(screen) {
        val now: T? get() = content.value

        override suspend fun edit(change: (T?) -> T?): Result<T?> =
            suspendCancellableCoroutine { waiting ->
                ask({ this@SlowPhone.content.edit(change) }) { waiting.resume(it) }
            }

        /** Like Room, it first tells what is there. */
        override fun observe() = news.receiveAsFlow().onStart { hasNews = true }

        override fun setUnsaved(content: T?) =
            this@SlowPhone.content.setUnsaved(content, screen = this)

        override fun observeDeletedExercises() = writes.observeDeletedExercises()

        override fun withoutDeletedExercises(content: T) =
            this@SlowPhone.content.withoutDeletedExercises(content)
    }
}
