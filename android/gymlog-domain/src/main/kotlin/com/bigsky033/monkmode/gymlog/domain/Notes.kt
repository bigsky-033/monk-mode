package com.bigsky033.monkmode.gymlog.domain

// Each note can have several lines. An empty one removes it, and so do spaces alone.

fun Workout.changeNoteOfSet(setId: String, note: String): Workout =
    changeSet(setId) { it.copy(note = note.trim()) }

fun Workout.changeNoteOfEntry(entryId: String, note: String): Workout =
    copy(entries = entries.map { if (it.id == entryId) it.copy(note = note.trim()) else it })

/** Changes the note about the whole day. */
fun Workout.changeNote(note: String): Workout = copy(note = note.trim())
