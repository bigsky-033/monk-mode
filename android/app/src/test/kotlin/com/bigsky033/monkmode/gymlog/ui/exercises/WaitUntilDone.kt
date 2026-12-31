package com.bigsky033.monkmode.gymlog.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.job

/**
 * Waits until everything has ended that this has started. That can be a moment after its state says so, and until then,
 * another tap would count as the other half of a double tap. Only for one that does not listen to the database.
 */
suspend fun ViewModel.waitUntilDone() =
    viewModelScope.coroutineContext.job.children.forEach { it.join() }
