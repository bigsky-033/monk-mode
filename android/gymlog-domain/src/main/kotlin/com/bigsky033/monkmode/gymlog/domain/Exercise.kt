package com.bigsky033.monkmode.gymlog.domain

import java.util.UUID

/** One item in the catalog. */
data class Exercise(
    val id: String,
    val name: String,
    val parts: List<Part>,
    /** Other names that find it, in the order they were added. */
    val aliases: List<String> = emptyList(),
    val tags: Set<String> = emptySet(),
    val fixedNote: String = "",
    /** Whether it is missing in the lists and in the search. The Workouts that use it still show it. */
    val hidden: Boolean = false
) {
    /** No other Exercise can have one of these. */
    val names: List<String> get() = listOf(name) + aliases

    init {
        require(names.all(::isName)) { "An Exercise needs a name, and an Alias is one" }
        require(tags.all(::isName)) { "A Tag needs a word" }
    }
}

/** One movement inside an [Exercise]. [defaultUnit] is null when its type has no weight. */
data class Part(val type: ExerciseType, val defaultUnit: WeightUnit?)

/** What a [Part] is measured by. */
enum class ExerciseType(val hasWeight: Boolean = false) {
    WeightAndReps(hasWeight = true),
    Reps,
    Time,
    Cardio,
    Done
}

enum class WeightUnit(val symbol: String) {
    Kg("kg"),
    Lb("lb")
}

/** An Exercise that is not in the catalog yet. [unit] only matters for a [type] with a weight. */
fun newExercise(name: String, type: ExerciseType, unit: WeightUnit) = Exercise(
    id = UUID.randomUUID().toString(),
    name = name.trim(),
    parts = listOf(Part(type, unit.takeIf { type.hasWeight }))
)
