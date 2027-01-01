package com.bigsky033.monkmode.gymlog.ui.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Opens Android's share menu when the [export] has a file for it, and returns what opens the file dialog. Both also give
 * their answer to a screen that Android has created again. [onPlaceChosen] comes after the answer that starts a save.
 */
@Composable
fun rememberFileDialog(export: ExportByHand, onPlaceChosen: () -> Unit = {}): () -> Unit {
    val type = export.kind.mimeType
    val fileDialog = rememberLauncherForActivityResult(CreateDocument(type)) { place: Uri? ->
        export.save(place)
        if (place != null) onPlaceChosen()
    }
    val shareMenu = rememberLauncherForActivityResult(StartActivityForResult()) {
        export.shareMenuClosed()
    }
    val toShare by export.toShare.collectAsStateWithLifecycle()
    LaunchedEffect(toShare) {
        val file = toShare ?: return@LaunchedEffect
        shareMenu.launch(shareMenuFor(file, type))
        export.shareMenuOpened()
    }
    return {
        try {
            export.startSaving()?.let(fileDialog::launch)
        } catch (_: ActivityNotFoundException) {
            export.cannotChoosePlace()
        }
    }
}
