package com.bigsky033.monkmode.app

import androidx.lifecycle.ViewModel
import com.bigsky033.monkmode.gymlog.data.ExportFailure
import com.bigsky033.monkmode.gymlog.data.ExportFiles
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class ExportFailedViewModel @Inject constructor(private val files: ExportFiles) : ViewModel() {
    val failure: StateFlow<ExportFailure?> = files.failure

    fun close(failure: ExportFailure) = files.clear(failure)
}
