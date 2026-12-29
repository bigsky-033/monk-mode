package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bigsky033.monkmode.gymlog.data.Language
import com.bigsky033.monkmode.gymlog.data.SettingsStore
import com.bigsky033.monkmode.gymlog.data.Theme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsState(
    /** Null while it is read. */
    val theme: Theme? = null,
    /** Null while it is read. */
    val language: Language? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: SettingsStore) : ViewModel() {
    private val language = MutableStateFlow(settings.language)

    val state: StateFlow<SettingsState> = combine(settings.theme, language, ::SettingsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    fun changeTheme(theme: Theme) {
        viewModelScope.launch { settings.saveTheme(theme) }
    }

    fun changeLanguage(language: Language) {
        settings.language = language
        readLanguage()
    }

    /** The language can also change in the settings of the phone, and nothing tells the app. */
    fun readLanguage() {
        language.value = settings.language
    }
}
