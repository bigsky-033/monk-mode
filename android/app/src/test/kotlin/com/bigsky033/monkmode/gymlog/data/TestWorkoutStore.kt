package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Workout

/** For a test with only one screen. Each one has a store of its own, so the store can stand for it. */
fun WorkoutStore.setUnsaved(workout: Workout?) = setUnsaved(workout, screen = this)
