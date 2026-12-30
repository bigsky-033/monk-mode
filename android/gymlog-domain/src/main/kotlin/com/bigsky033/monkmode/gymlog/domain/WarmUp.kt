package com.bigsky033.monkmode.gymlog.domain

/** The number of each Set, in their order. Only those that are no Warm-up Sets are counted, and the others have null. */
val WorkoutEntry.setNumbers: List<Int?>
    get() {
        var last = 0
        return sets.map { if (it.warmUp) null else ++last }
    }

/** Marks the Set as a Warm-up Set, or takes the mark away. The Set can be performed already. */
fun Workout.markWarmUp(setId: String, warmUp: Boolean): Workout =
    changeSet(setId) { it.copy(warmUp = warmUp) }
