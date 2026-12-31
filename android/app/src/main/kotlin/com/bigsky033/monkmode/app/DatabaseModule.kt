package com.bigsky033.monkmode.app

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.bigsky033.monkmode.gymlog.data.GymLogDatabase
import com.bigsky033.monkmode.gymlog.data.open
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun gymLogDatabase(@ApplicationContext context: Context): GymLogDatabase =
        Room.databaseBuilder<GymLogDatabase>(context, "gym-log.db").open(BundledSQLiteDriver())
}
