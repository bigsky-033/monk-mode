package com.bigsky033.monkmode.app

import androidx.lifecycle.ViewModel
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

@HiltViewModel
class NotReadViewModel @Inject constructor(writes: WriteQueue) : ViewModel() {
    private val isKnown = MutableStateFlow(false)

    /** Whether the user has to hear of it. Only once, however often and wherever it fails. */
    val isNews: Flow<Boolean> = combine(writes.hasReadFailed, isKnown) { hasFailed, isKnown ->
        hasFailed && !isKnown
    }

    fun close() {
        isKnown.value = true
    }
}
