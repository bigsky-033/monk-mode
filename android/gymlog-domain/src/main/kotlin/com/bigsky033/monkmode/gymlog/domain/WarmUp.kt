package com.bigsky033.monkmode.gymlog.domain

/** The number of each Set, in their order. Warm-up Sets are counted apart, so that they do not change the others. */
val WorkoutEntry.setNumbers: List<Int>
    get() {
        var warmUps = 0
        var others = 0
        return sets.map { if (it.warmUp) ++warmUps else ++others }
    }

/** Marks the Set as a Warm-up Set, or takes the mark away. The Set can be performed already. */
fun Workout.markWarmUp(setId: String, warmUp: Boolean): Workout =
    changeSet(setId) { it.copy(warmUp = warmUp) }
