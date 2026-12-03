package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.authors
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy
import com.lings.venera.generated.resources.license
import com.lings.venera.generated.resources.license_data_unavailable
import com.lings.venera.generated.resources.license_not_declared
import com.lings.venera.generated.resources.license_text_unavailable
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.ok
import com.lings.venera.generated.resources.open_in_browser
import com.lings.venera.generated.resources.open_source_licenses
import com.lings.venera.generated.resources.search_libraries
import com.lings.venera.generated.resources.version
import com.lings.venera.generated.resources.version_version
import com.lings.venera.ui.components.AppDialog
import com.lings.venera.ui.components.AppSearchField
import com.lings.venera.ui.components.LoadingState
import com.lings.venera.ui.components.LocalAppFeedback
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.entity.Library
import com.mikepenz.aboutlibraries.entity.License
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun OpenSourceLicensesPage(
    container: AppContainer,
    onBack: () -> Unit,
) {
    var state by remember { mutableStateOf<LicenseDataState>(LicenseDataState.Loading) }
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var selectedLibrary by remember { mutableStateOf<Library?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        state =
            runCatching {
                val json = Res.readBytes("files/aboutlibraries.json").decodeToString()
                withContext(Dispatchers.Default) {
                    Libs
                        .Builder()
                        .withJson(json)
                        .build()
                        .libraries
                }
            }.fold(
                onSuccess = LicenseDataState::Ready,
                onFailure = { throwable ->
                    AppLogger.warning("Licenses", "Could not load open-source license information", throwable)
                    LicenseDataState.Failed
                },
            )
    }

    val libraries = (state as? LicenseDataState.Ready)?.libraries.orEmpty()
    val filtered =
        remember(libraries, query) {
            libraries.filter { library -> library.matchesLicenseQuery(query) }
        }
    LaunchedEffect(query) {
        if (filtered.isNotEmpty()) listState.scrollToItem(0)
    }

    selectedLibrary?.let { library ->
        LibraryDetailsDialog(
            container = container,
            library = library,
            onDismissRequest = { selectedLibrary = null },
        )
    }

    PageScaffold(
        title = stringResource(Res.string.open_source_licenses),
        subtitle = if (state is LicenseDataState.Ready) filtered.size.toString() else "",
        onBack = onBack,
        isContentScrolled = filtered.isNotEmpty() && listState.canScrollBackward,
        bottomContent = {
            AppSearchField(
                query = query,
                onQueryChange = { query = it },
                expanded = searchExpanded,
                onExpandedChange = { searchExpanded = it },
                onSearch = { focusManager.clearFocus() },
                label = stringResource(Res.string.search_libraries),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = 8.dp),
            )
        },
    ) { padding ->
        when (state) {
            LicenseDataState.Loading -> {
                LoadingState(modifier = Modifier.padding(padding))
            }

            LicenseDataState.Failed -> {
                MessageState(
                    title = stringResource(Res.string.license_data_unavailable),
                    modifier = Modifier.padding(padding),
                )
            }

            is LicenseDataState.Ready -> {
                if (filtered.isEmpty()) {
                    MessageState(
                        title = stringResource(Res.string.no_results),
                        modifier = Modifier.padding(padding),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().imePadding(),
                        contentPadding =
                            PaddingValues(
                                top = padding.calculateTopPadding() + 8.dp,
                                bottom = padding.calculateBottomPadding() + 16.dp,
                            ),
                    ) {
                        items(filtered) { library ->
                            LibraryCard(
                                library = library,
                                onClick = { selectedLibrary = library },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(
    library: Library,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
    ) {
        ArrowPreference(
            title = library.displayName(),
            summary =
                library.artifactVersion.orEmpty().takeIf(String::isNotBlank)?.let { version ->
                    stringResource(Res.string.version_version, version)
                },
            onClick = onClick,
            bottomAction = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (library.licenses.isEmpty()) {
                        LicenseTag(stringResource(Res.string.license_not_declared))
                    } else {
                        library.licenses.forEach { license ->
                            LicenseTag(license.displayName(stringResource(Res.string.license)))
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun LicenseTag(label: String) {
    Badge(
        containerColor = MiuixTheme.colorScheme.secondaryVariant,
        contentColor = MiuixTheme.colorScheme.onSecondaryVariant,
    ) {
        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LibraryDetailsDialog(
    container: AppContainer,
    library: Library,
    onDismissRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val versionLabel = stringResource(Res.string.version)
    val authorsLabel = stringResource(Res.string.authors)
    val licenseLabel = stringResource(Res.string.license)
    val unavailableText = stringResource(Res.string.license_text_unavailable)
    val copiedText = stringResource(Res.string.copied)
    val detailText =
        remember(library, versionLabel, authorsLabel, licenseLabel, unavailableText) {
            library.toLicenseDetailsText(versionLabel, authorsLabel, licenseLabel, unavailableText)
        }
    val browserUrl =
        library.website.orEmpty().takeIf(String::isNotBlank)
            ?: library.licenses.firstNotNullOfOrNull { license ->
                license.url.orEmpty().takeIf(String::isNotBlank)
            }

    AppDialog(
        show = true,
        title = library.displayName(),
        onDismissRequest = onDismissRequest,
        confirmText = stringResource(Res.string.ok),
        onConfirm = onDismissRequest,
        scrollable = false,
    ) {
        SelectionContainer(
            modifier = Modifier.weight(1F, fill = false).verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = detailText,
                color = MiuixTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            browserUrl?.let { url ->
                TextButton(
                    text = stringResource(Res.string.open_in_browser),
                    onClick = { container.platformServices.openUrl(url) },
                )
            }
            TextButton(
                text = stringResource(Res.string.copy),
                onClick = {
                    scope.launch {
                        container.platformServices.writeClipboardText(detailText)
                        feedback.show(copiedText)
                    }
                },
            )
        }
    }
}

private fun Library.matchesLicenseQuery(query: String): Boolean {
    if (query.isBlank()) return true
    val searchable =
        buildList {
            add(displayName())
            add(uniqueId)
            add(artifactVersion.orEmpty())
            add(description.orEmpty())
            developers.forEach { developer -> add(developer.name.orEmpty()) }
            licenses.forEach { license ->
                add(license.name)
                add(license.spdxId.orEmpty())
            }
        }
    return searchable.any { value -> value.contains(query, ignoreCase = true) }
}

private fun Library.displayName(): String = name.ifBlank { uniqueId }

private fun License.displayName(fallback: String): String =
    name.ifBlank { spdxId.orEmpty() }.ifBlank { fallback }

private fun Library.toLicenseDetailsText(
    versionLabel: String,
    authorsLabel: String,
    licenseLabel: String,
    unavailableText: String,
): String =
    buildString {
        append(displayName())
        uniqueId.takeIf(String::isNotBlank)?.let { id ->
            append("\n")
            append(id)
        }
        artifactVersion.orEmpty().takeIf(String::isNotBlank)?.let { version ->
            append("\n")
            append(versionLabel)
            append(": ")
            append(version)
        }
        val authorNames = developers.mapNotNull { it.name.orEmpty().takeIf(String::isNotBlank) }
        if (authorNames.isNotEmpty()) {
            append("\n")
            append(authorsLabel)
            append(": ")
            append(authorNames.joinToString())
        }
        description.orEmpty().takeIf(String::isNotBlank)?.let { description ->
            append("\n\n")
            append(description)
        }
        if (licenses.isEmpty()) {
            append("\n\n")
            append(licenseLabel)
            append(": ")
            append(unavailableText)
        } else {
            licenses.forEach { license ->
                append("\n\n")
                append(license.displayName(licenseLabel))
                license.url.orEmpty().takeIf(String::isNotBlank)?.let { url ->
                    append("\n")
                    append(url)
                }
                append("\n\n")
                append(license.licenseContent.orEmpty().ifBlank { unavailableText })
            }
        }
    }

private sealed interface LicenseDataState {
    data object Loading : LicenseDataState

    data object Failed : LicenseDataState

    data class Ready(
        val libraries: List<Library>,
    ) : LicenseDataState
}
