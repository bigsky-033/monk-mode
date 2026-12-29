package com.bigsky033.monkmode.gymlog.ui.licenses

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bigsky033.monkmode.R
import com.bigsky033.monkmode.gymlog.data.Library
import com.bigsky033.monkmode.gymlog.ui.ScreenTitle

/** What the license of one library asks to pass on. The text is English in every language of the app. */
@Composable
fun LicenseScreen(
    libraryName: String,
    onBack: () -> Unit,
    viewModel: LicensesViewModel = hiltViewModel()
) {
    val libraries by viewModel.libraries.collectAsStateWithLifecycle()
    val library = libraries?.find { it.name == libraryName }

    Column {
        ScreenTitle(stringResource(R.string.license), onBack)
        if (library != null) LicenseTexts(library)
    }
}

/** Each paragraph is a row of its own, so that only the visible ones are laid out. */
@Composable
private fun LicenseTexts(library: Library) {
    val texts = remember(library) { library.texts.map(::paragraphs) }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = library.name.withLineBreaks(),
                    modifier = Modifier.semantics { heading() },
                    fontWeight = FontWeight.SemiBold
                )
                VersionAndLicense(library)
            }
        }
        texts.forEach { paragraphs ->
            item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            items(paragraphs) {
                Text(
                    text = AnnotatedString(it, english),
                    modifier = Modifier.padding(vertical = 6.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/** So that a screen reader does not read the text with a Korean voice. */
private val english = SpanStyle(localeList = LocaleList("en"))
