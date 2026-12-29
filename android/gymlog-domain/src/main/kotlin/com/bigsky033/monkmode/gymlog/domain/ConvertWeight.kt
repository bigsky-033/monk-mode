package com.bigsky033.monkmode.gymlog.domain

private const val KG_PER_LB = 0.45359237

/** The same weight in the unit [to]. It is not rounded, so that weights in different units can be compared. */
fun convert(weight: Double, from: WeightUnit, to: WeightUnit): Double = when {
    from == to -> weight
    to == WeightUnit.Kg -> weight * KG_PER_LB
    else -> weight / KG_PER_LB
}
