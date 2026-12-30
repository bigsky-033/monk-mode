package com.bigsky033.monkmode.gymlog.ui.exercises

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.canShareWeight
import com.bigsky033.monkmode.gymlog.domain.isName
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.domain.repeatedName
import kotlinx.serialization.Serializable

/** What the user has entered for the Parts of a new Superset. */
@Serializable
data class NewSuperset(
    val parts: List<NewPart> = listOf(NewPart(1), NewPart(2)),
    /** It only counts as long as there [canShareWeight]. */
    val wantsSharedWeight: Boolean = true
) {
    /** Whether at least two Parts have a weight. */
    val canShareWeight: Boolean get() = canShareWeight(parts.map { it.type })

    val sharesWeight: Boolean get() = wantsSharedWeight && canShareWeight

    /** The Default Unit of the Shared Weight. */
    val sharedUnit: WeightUnit? get() = parts.find { it.type.hasWeight }?.unit

    val hasAllNames: Boolean get() = parts.all { isName(it.name) }

    /** The first Part with a name that a Part before it has already. */
    val partWithTakenName: NewPart? get() = repeatedName(parts.map { it.name })?.let(parts::get)

    /** Changes the Part with this [id]. */
    fun changePart(id: Int, change: (NewPart) -> NewPart): NewSuperset =
        copy(parts = parts.map { if (it.id == id) change(it) else it })

    fun changeSharedUnit(unit: WeightUnit): NewSuperset =
        copy(parts = parts.map { it.copy(unit = unit) })

    fun addPart(): NewSuperset = copy(parts = parts + NewPart(parts.maxOf { it.id } + 1))

    /** Two Parts always stay. */
    fun removePart(id: Int): NewSuperset =
        if (parts.size > 2) copy(parts = parts.filterNot { it.id == id }) else this

    fun toExercise(name: String): Exercise =
        newSuperset(name, parts.map { partOf(it.type, it.unit, it.name) }, sharesWeight)
}

@Serializable
data class NewPart(
    /** Stays the same when a Part before it is removed. */
    val id: Int,
    val name: String = "",
    val type: ExerciseType = ExerciseType.WeightAndReps,
    /** Also known while the [type] has no weight, so that it comes back with the weight. */
    val unit: WeightUnit = WeightUnit.Kg
)
