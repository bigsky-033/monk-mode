package com.bigsky033.monkmode.gymlog.ui.licenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.Library
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle

/** Every library in the app. Most licenses ask that their text is passed on with it. */
@Composable
fun LicensesScreen(
    onOpen: (library: String) -> Unit,
    onBack: () -> Unit,
    viewModel: LicensesViewModel = hiltViewModel()
) {
    val libraries by viewModel.libraries.collectAsStateWithLifecycle()

    Column {
        ScreenTitle(stringResource(R.string.licenses), onBack)
        // Not before it has its rows. An empty list would forget how far the user has scrolled.
        libraries?.let { all ->
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                items(all, key = Library::name) { library ->
                    // Not while the screen fades in. It lies above the last one already, and would take the second
                    // of two quick taps there.
                    LibraryRow(library, onClick = dropUnlessResumed { onOpen(library.name) })
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(library: Library, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(library.name.withLineBreaks(), fontWeight = FontWeight.SemiBold)
        VersionAndLicense(library)
    }
    HorizontalDivider()
}

@Composable
internal fun VersionAndLicense(library: Library) {
    Text(
        text = "${library.version} · ${library.license}",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium
    )
}
