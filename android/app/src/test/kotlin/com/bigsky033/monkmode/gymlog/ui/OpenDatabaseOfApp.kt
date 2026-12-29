package com.bigsky033.monkmode.gymlog.ui

import android.app.Activity
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL

/**
 * A second connection to the database of the running app, to look into it or to make it refuse something.
 *
 * Room locks the database for every write, and right after it once more, to find out what has changed. The screen does
 * not show when that ends. The connections of Room wait 3 seconds for a lock, but a new one fails at once.
 */
fun Activity.openDatabaseOfApp(): SQLiteConnection =
    BundledSQLiteDriver().open(getDatabasePath("gym-log.db").path)
        .apply { execSQL("PRAGMA busy_timeout = 3000") }
