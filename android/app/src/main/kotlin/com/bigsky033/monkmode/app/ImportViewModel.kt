package com.bigsky033.monkmode.app

import androidx.lifecycle.ViewModel
import com.bigsky033.monkmode.gymlog.data.BackupImports
import com.bigsky033.monkmode.gymlog.data.ImportFailure
import com.bigsky033.monkmode.gymlog.data.ImportStep
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class ImportViewModel @Inject constructor(private val imports: BackupImports) : ViewModel() {
    val step: StateFlow<ImportStep?> = imports.step
    val failure: StateFlow<ImportFailure?> = imports.failure

    fun replace(question: ImportStep.Asking) = imports.replace(question)

    fun cancel(step: ImportStep) = imports.cancel(step)

    fun close(failure: ImportFailure) = imports.clear(failure)
}
