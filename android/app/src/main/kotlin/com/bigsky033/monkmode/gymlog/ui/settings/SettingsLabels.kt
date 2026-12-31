package com.bigsky033.monkmode.gymlog.ui.settings

import androidx.annotation.StringRes
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.BackupTrouble
import com.bigsky033.monkmode.gymlog.data.Language
import com.bigsky033.monkmode.gymlog.data.Theme

@get:StringRes
val Language.label: Int
    get() = when (this) {
        Language.SameAsPhone -> R.string.settings_same_as_phone
        Language.Korean -> R.string.language_korean
        Language.English -> R.string.language_english
    }

@get:StringRes
val Theme.label: Int
    get() = when (this) {
        Theme.Light -> R.string.theme_light
        Theme.Dark -> R.string.theme_dark
        Theme.SameAsPhone -> R.string.settings_same_as_phone
    }

/** What is wrong, and what the user can do. */
@get:StringRes
val BackupTrouble.text: Int
    get() = when (this) {
        BackupTrouble.FolderLost -> R.string.backup_folder_lost
        BackupTrouble.NotSaved -> R.string.backup_not_saved
        BackupTrouble.NoFolderPicker -> R.string.backup_no_folder_picker
    }
