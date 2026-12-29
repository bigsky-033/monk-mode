package com.bigsky033.monkmode.app

import androidx.lifecycle.ViewModel
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class NotSavedViewModel @Inject constructor(private val writes: WriteQueue) : ViewModel() {
    val failure: StateFlow<Throwable?> = writes.failure

    fun close(failure: Throwable) = writes.clear(failure)
}
