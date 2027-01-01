package com.bigsky033.monkmode.gymlog.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Something from the database while it is on screen, or that there is none. A change shows at once, and is saved right
 * behind. So the next change always starts from what the user sees, however long the database takes.
 *
 * Each save writes all of it as it is on screen. So a change that could not be saved is saved with the next one, also
 * when that one changes nothing.
 *
 * While it is on screen, the user changes it only through this, and that includes deleting it and bringing it back. A
 * write past it would be lost with the next save, or take back what the user sees. The reasons are in ADR 0005.
 *
 * For the main thread only.
 */
abstract class Shown<T : Any>(private val scope: CoroutineScope) {
    private val mutableContent = MutableStateFlow<T?>(null)

    /** Null while there is none. */
    protected val content: StateFlow<T?> = mutableContent.asStateFlow()

    /** The number of the last change, and of the last one that is saved. A save covers all changes before it. */
    private var lastChange = 0
    private var lastSaved = 0

    /** The number of the last load(), and of the last one whose answer is on screen. */
    private var lastLoad = 0
    private var lastShown = 0

    /** Saves what [change] makes of what is saved, and returns what was saved before. */
    protected abstract suspend fun edit(change: (T?) -> T?): Result<T?>

    /** What is saved, and again after each change. */
    protected abstract fun observe(): Flow<T?>

    /** Tells the store what is on screen but not saved yet. Null when there is none, or when everything is saved. */
    protected abstract fun setUnsaved(content: T?)

    /** Tells again and again when an Exercise was deleted. */
    protected abstract fun observeDeletedExercises(): Flow<*>

    /** What is left of a [content] from before when an Exercise was deleted meanwhile. Null when nothing is. */
    protected abstract fun withoutDeletedExercises(content: T): T?

    /** Returns what is on screen now. Null when there is none, and so nothing to change. */
    fun change(change: (T) -> T): T? {
        val before = content.value ?: return null
        replace(change(before))
        return content.value
    }

    /**
     * Shows and saves [new] instead of what is on screen. Null deletes it, and an earlier one brings it back, but never an
     * Exercise that was deleted meanwhile.
     */
    fun replace(new: T?) {
        val after = new?.let(::withoutDeletedExercises)
        if (after != content.value) {
            mutableContent.value = after
            lastChange++
            setUnsaved(after)
        }
        // Undispatched, so that it is in the queue before the app does anything else, even if the scope has just ended
        scope.launch(start = CoroutineStart.UNDISPATCHED) { save() }
    }

    /** Saves what is on screen, unless that has happened already. Returns whether everything is saved now. */
    suspend fun save(): Boolean {
        if (lastSaved < lastChange) {
            val number = lastChange
            val shown = content.value
            edit { shown }.onSuccess { lastSaved = maxOf(lastSaved, number) }
            if (lastSaved == lastChange) setUnsaved(null)
            // A load() that is not shown yet can have read what was there before this save. The new one takes its place.
            // This save does not wait for it, so it does not end with whoever has asked for this save.
            if (lastShown < lastLoad && lastSaved == lastChange) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) { load() }
            }
        }
        return lastSaved == lastChange
    }

    /**
     * Such as [save], but for whoever wants to leave this. A change that comes meanwhile is saved, too. So false always means
     * that a write has failed.
     */
    suspend fun saveAll(): Boolean {
        do {
            val number = lastChange
            if (save()) return true
        } while (lastSaved >= number)
        return false
    }

    /**
     * Reads what is saved. What is on screen stays when it is newer, or when it could not be saved. Then the next save
     * that succeeds reads it again.
     *
     * The answers can come in another order than they were asked for, so only the one to the last load() is shown. It has
     * every change that is saved, because save() asks again when an earlier one is not shown yet.
     *
     * False when it could not be read. Then nobody knows whether there is any.
     */
    suspend fun load(): Boolean {
        val number = ++lastLoad
        // Not a change, but it waits for its turn behind all changes so far
        return edit { it }.onSuccess { saved ->
            if (number == lastLoad && lastSaved == lastChange) {
                mutableContent.value = saved?.let(::withoutDeletedExercises)
                lastShown = number
            }
        }.isSuccess
    }

    /** Shows also what others change. It never ends by itself. */
    suspend fun follow() = coroutineScope {
        launch { observeDeletedExercises().collect { leaveOutDeletedExercises() } }
        observe().collect { saved ->
            // This can be older than the last change here. If so, load() waits for that one.
            if (saved != content.value) load()
        }
    }

    /**
     * Does not wait until it is read again, because that can take until the next change is saved. Meanwhile, a ticked Set
     * that nobody sees would count.
     *
     * After a merge, the screen does wait, and the store gives the entries to the Exercise that is left. If the screen did
     * that itself, it would save all that it has, also over something newer.
     */
    private fun leaveOutDeletedExercises() {
        val before = content.value ?: return
        if (withoutDeletedExercises(before) != before) replace(before)
    }
}
