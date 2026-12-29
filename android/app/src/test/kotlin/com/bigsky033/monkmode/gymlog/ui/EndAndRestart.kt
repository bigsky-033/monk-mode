package com.bigsky033.monkmode.gymlog.ui

import android.os.Bundle
import com.bigsky033.monkmode.app.MainActivity
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController

/**
 * Android can end the app while it is in the background, and later start it again with what it saved. The new Activity
 * gets only that, because the ViewModels of the old one are gone.
 */
fun ActivityController<MainActivity>.endAndRestart(): ActivityController<MainActivity> {
    val saved = Bundle()
    pause().stop().saveInstanceState(saved).destroy()
    return Robolectric.buildActivity(MainActivity::class.java).setup(saved)
}
