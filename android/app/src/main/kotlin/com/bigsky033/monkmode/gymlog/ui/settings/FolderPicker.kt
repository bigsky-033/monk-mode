package com.bigsky033.monkmode.gymlog.ui.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.runtime.Composable

/** Where the folder picker opens. Android refuses the top of the storage and the Download folder. */
private val Documents: Uri = DocumentsContract.buildDocumentUri(
    "com.android.externalstorage.documents",
    "primary:Documents"
)

/**
 * Returns what opens Android's folder picker. It has to be on screen all the time, and not only together with the button.
 * Otherwise, the answer is lost when Android has ended the app meanwhile.
 */
@Composable
fun rememberFolderPicker(viewModel: AutomaticBackupViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(OpenDocumentTree(), viewModel::choose)
    return {
        try {
            if (viewModel.startChoosing()) picker.launch(Documents)
        } catch (_: ActivityNotFoundException) {
            viewModel.cannotChoose()
        }
    }
}
