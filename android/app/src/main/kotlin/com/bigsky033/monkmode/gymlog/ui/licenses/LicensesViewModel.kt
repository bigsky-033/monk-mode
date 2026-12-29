package com.bigsky033.monkmode.gymlog.ui.licenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.Library
import com.bigsky033.monkmode.gymlog.data.LibraryList
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class LicensesViewModel @Inject constructor(list: LibraryList) : ViewModel() {
    /** Null while they are read. */
    val libraries: StateFlow<List<Library>?> = flow { emit(list.read()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
}
