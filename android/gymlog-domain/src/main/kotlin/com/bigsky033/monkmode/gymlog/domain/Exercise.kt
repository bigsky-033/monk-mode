package com.bigsky033.monkmode.gymlog.domain

import java.util.UUID

/** One item in the catalog. */
data class Exercise(
    val id: String,
    val name: String,
    val parts: List<Part>,
    /** Whether all its Parts with a weight use the same one. Each of them still has it, together with its unit. */
    val sharedWeight: Boolean = false,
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
        if (isSuperset) {
            require(parts.all { isName(it.name) }) { "Each Part of a Superset needs a name" }
            require(repeatedName(parts.map { it.name }) == null) { "Two Parts have the same name" }
        }
        if (sharedWeight) {
            require(canShareWeight(parts.map { it.type })) { "There is no weight to share" }
            require(parts.mapNotNull { it.defaultUnit }.distinct().size == 1) { "It has one unit" }
        }
    }
}

val Exercise.isSuperset: Boolean get() = parts.size > 1

/**
 * The place of the first name that is there already, further ahead. Null when all are different. On screen, only the
 * name says which number is for which [Part].
 */
fun repeatedName(names: List<String>): Int? {
    val keys = names.map(::nameKey)
    return keys.indices.find { keys.indexOf(keys[it]) < it }
}

/** One movement inside an [Exercise]. */
data class Part(
    val type: ExerciseType,
    /** Null when the [type] has no weight. */
    val defaultUnit: WeightUnit?,
    /** Empty when it is the only one, because then the Exercise has the name. */
    val name: String = ""
)

/** What a [Part] is measured by. */
enum class ExerciseType(vararg values: ValueType) {
    WeightAndReps(ValueType.Weight, ValueType.Reps),
    Reps(ValueType.Reps),
    Time(ValueType.Seconds),
    Cardio(ValueType.Speed, ValueType.Minutes, ValueType.Incline),
    Done;

    /** In the order on screen. */
    val values: List<ValueType> = values.toList()

    val hasWeight: Boolean get() = ValueType.Weight in values

    /**
     * Whether a Part can change from this type to [other] while a Workout uses it. Its Sets have the values of this
     * type, so none of them may lose its place. A weight can still be added, and is empty in the old Sets.
     */
    fun canBecome(other: ExerciseType) = other == this || (this == Reps && other == WeightAndReps)
}

enum class WeightUnit(val symbol: String) {
    Kg("kg"),
    Lb("lb")
}

/** An Exercise that is not in the catalog yet. [unit] only matters for a [type] with a weight. */
fun newExercise(name: String, type: ExerciseType, unit: WeightUnit) = Exercise(
    id = UUID.randomUUID().toString(),
    name = name.trim(),
    parts = listOf(partOf(type, unit))
)

/**
 * A Superset that is not in the catalog yet. Each of its [parts] needs its own name. With a [sharedWeight], they all get
 * the Default Unit of the first one that has a weight.
 */
fun newSuperset(name: String, parts: List<Part>, sharedWeight: Boolean = false): Exercise {
    require(parts.size > 1) { "A Superset has two or more Parts" }
    val unit = parts.firstNotNullOfOrNull { it.defaultUnit }
    return Exercise(
        id = UUID.randomUUID().toString(),
        name = name.trim(),
        parts = if (sharedWeight) parts.map { it.withUnit(unit) } else parts,
        sharedWeight = sharedWeight
    )
}

private fun Part.withUnit(unit: WeightUnit?) =
    if (type.hasWeight) copy(defaultUnit = unit) else this

/** Whether Parts of these [types] have a weight that they can share. */
fun canShareWeight(types: List<ExerciseType>): Boolean = types.count { it.hasWeight } > 1

/** Gives the Exercise another [name], and forgets the old one. If the new name was an Alias, it is none any more. */
fun Exercise.rename(name: String): Exercise = copy(
    name = name.trim(),
    aliases = aliases.filterNot { nameKey(it) == nameKey(name) }
)

/** The Exercise must not have the name already. The catalog refuses it then, also when another one has it. */
fun Exercise.addAlias(alias: String): Exercise = copy(aliases = aliases + alias.trim())

/** Measures an Exercise with one Part by [type]. [unit] only matters for a [type] with a weight. */
fun Exercise.changeType(type: ExerciseType, unit: WeightUnit): Exercise {
    require(parts.size == 1) { "Each Part has its own type" }
    return copy(parts = listOf(partOf(type, unit)))
}

/** For the Sets of entries that are added from now on. The ones that are there keep their unit. */
fun Exercise.changeDefaultUnit(unit: WeightUnit): Exercise =
    copy(parts = parts.map { it.withUnit(unit) })

/** The [unit] only matters for a [type] with a weight, and the [name] only in a Superset. */
fun partOf(type: ExerciseType, unit: WeightUnit, name: String = "") =
    Part(type, unit.takeIf { type.hasWeight }, name.trim())
