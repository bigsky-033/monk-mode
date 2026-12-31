package com.bigsky033.monkmode.gymlog.domain

/** A reusable preset used to start a [Workout]. Several can have the same name. */
data class Routine(
    val id: String,
    val name: String,
    val entries: List<RoutineEntry> = emptyList()
) {
    init {
        require(isName(name)) { "A Routine needs a name" }
    }
}

/** One [Exercise] as it appears in one [Routine]. Its Target is a hint, and each half can be there without the other. */
data class RoutineEntry(
    val id: String,
    val exerciseId: String,
    /** From 1 to [MOST_TARGET_SETS]. Null when the Target does not say it. */
    val targetSets: Int? = null,
    /** What to reach in each Set, such as `8–12`. Empty when the Target does not say it. */
    val targetReps: String = "",
    val note: String = ""
) {
    init {
        require(targetSets == null || targetSets in 1..MOST_TARGET_SETS) {
            "A Target of $targetSets Sets"
        }
    }
}

internal const val MOST_TARGET_SETS = 99

private val TargetSets = Regex("([1-9][0-9]?)?")

/** Whether [text] is a number of Sets for a Target, or nothing at all. */
fun isTargetSetsInput(text: CharSequence): Boolean = TargetSets.matches(text)

/** A Routine that is not saved yet, without entries. */
fun newRoutine(name: String) = Routine(newId(), name.trim())

/** A new Routine with this [name] and the same entries. */
fun Routine.duplicate(name: String): Routine =
    Routine(newId(), name.trim(), entries.map { it.copy(id = newId()) })

fun Routine.rename(name: String): Routine = copy(name = name.trim())

/** Adds an entry with the [exercise] at the end, without a Target. */
fun Routine.add(exercise: Exercise): Routine =
    copy(entries = entries + RoutineEntry(newId(), exercise.id))

fun Routine.removeEntry(entryId: String): Routine =
    copy(entries = entries.filter { it.id != entryId })

/** Moves the entry one place up. The first one stays where it is. */
fun Routine.moveUp(entryId: String): Routine =
    copy(entries = entries.move(places = -1) { it.id == entryId })

/** Moves the entry one place down. The last one stays where it is. */
fun Routine.moveDown(entryId: String): Routine =
    copy(entries = entries.move(places = 1) { it.id == entryId })

/** Null when the Target does not say how many Sets. */
fun Routine.changeTargetSets(entryId: String, sets: Int?): Routine =
    changeEntry(entryId) { it.copy(targetSets = sets) }

fun Routine.changeTargetReps(entryId: String, reps: String): Routine =
    changeEntry(entryId) { it.copy(targetReps = reps.trim()) }

fun Routine.changeNoteOfEntry(entryId: String, note: String): Routine =
    changeEntry(entryId) { it.copy(note = note.trim()) }

private fun Routine.changeEntry(id: String, change: (RoutineEntry) -> RoutineEntry) =
    copy(entries = entries.map { if (it.id == id) change(it) else it })
