package com.bigsky033.monkmode.gymlog.data

import androidx.room3.Room

fun inMemoryDatabase(): GymLogDatabase = Room.inMemoryDatabaseBuilder<GymLogDatabase>().open()
