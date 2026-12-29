package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.domain.WeightUnit

/** For a screen reader, which would spell the letters of a [WeightUnit.symbol] on its own. */
@get:StringRes
val WeightUnit.spokenName: Int
    get() = when (this) {
        WeightUnit.Kg -> R.string.unit_kg
        WeightUnit.Lb -> R.string.unit_lb
    }
