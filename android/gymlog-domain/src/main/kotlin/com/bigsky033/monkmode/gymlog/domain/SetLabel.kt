package com.bigsky033.monkmode.gymlog.domain

/** Two Set Labels are the same when they would be the same name. */
fun isSameLabel(one: String, other: String): Boolean = nameKey(one) == nameKey(other)

/** Each Set Label once, in the spelling that comes first. */
fun List<String>.distinctLabels(): List<String> = filter(::isName).distinctBy(::nameKey)

/** The labels that the Exercise has in this Workout, the last one first. The one of [exceptSetId] is left out. */
fun Workout.labelsOf(exerciseId: String, exceptSetId: String): List<String> =
    entries.filter { it.exerciseId == exerciseId }.flatMap { it.sets }
        .filter { it.id != exceptSetId }
        .map { it.label }.asReversed().distinctLabels()

/** Gives the Set a [label]. If it is one of the [used] ones, it gets their spelling. An empty one removes it. */
fun Workout.changeLabel(setId: String, label: String, used: List<String>): Workout =
    changeSet(setId) { set ->
        set.copy(label = used.find { isSameLabel(it, label) } ?: label.trim())
    }
