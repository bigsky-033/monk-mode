package com.bigsky033.monkmode.gymlog.ui.settings

import android.content.ClipData
import android.content.Intent
import android.net.Uri

/** Android's share menu for a [file]. Only the app that the user picks there can read it, and nobody can change it. */
fun shareMenuFor(file: Uri, type: String): Intent {
    val share = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, file)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The permission is for what is in here
    share.clipData = ClipData.newRawUri(null, file)
    return Intent.createChooser(share, null)
}
