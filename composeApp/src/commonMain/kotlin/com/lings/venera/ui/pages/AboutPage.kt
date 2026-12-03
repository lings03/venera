// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2025-2026 InstallerX Revived contributors

package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.data.APP_SOURCE_URL
import com.lings.venera.data.RELEASES_URL
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.about
import com.lings.venera.generated.resources.current_version_is_version
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.generated.resources.new_version_available_version
import com.lings.venera.generated.resources.no_new_version_available
import com.lings.venera.generated.resources.open_source_licenses
import com.lings.venera.generated.resources.open_the_issue_tracker
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.release_history
import com.lings.venera.generated.resources.report_an_issue
import com.lings.venera.generated.resources.source_code
import com.lings.venera.generated.resources.version_version
import com.lings.venera.generated.resources.view_open_source_library_licenses
import com.lings.venera.generated.resources.view_the_source_code_on_github
import com.lings.venera.i18n.localizedString
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SectionTitle
import com.lings.venera.ui.components.VeneraBrandMark
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AboutPage(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSourceLicenses: () -> Unit,
) {
    val availableUpdate by container.appUpdateService.availableUpdate.collectAsState()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    AppFeedbackEffect(message) { message = null }

    PageScaffold(
        title = stringResource(Res.string.about),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            item(key = "about-brand") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VeneraBrandMark(
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp),
                    )
                    Text(
                        text = "Venera",
                        style = MiuixTheme.textStyles.title1,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(Res.string.version_version, container.platformServices.versionName),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item(key = "about-information") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.source_code),
                        summary = stringResource(Res.string.view_the_source_code_on_github),
                        onClick = { container.platformServices.openUrl(APP_SOURCE_URL) },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.open_source_licenses),
                        summary = stringResource(Res.string.view_open_source_library_licenses),
                        onClick = onOpenSourceLicenses,
                    )
                    ArrowPreference(
                        title = localizedString(if (checking) "Checking updates" else "Check for updates"),
                        summary =
                            availableUpdate?.let { update ->
                                stringResource(Res.string.new_version_available_version, update.version)
                            } ?: stringResource(
                                Res.string.current_version_is_version,
                                container.platformServices.versionName,
                            ),
                        enabled = !checking,
                        endActions = {
                            if (checking) InfiniteProgressIndicator(size = 20.dp)
                        },
                        onClick = {
                            val update = availableUpdate
                            if (update != null) {
                                container.platformServices.openUrl(update.releaseUrl)
                            } else if (!checking) {
                                checking = true
                                scope.launch {
                                    try {
                                        message =
                                            when (val result = container.appUpdateService.check()) {
                                                is AppResult.Success -> {
                                                    result.value?.let { latest ->
                                                        container.platformServices.openUrl(latest.releaseUrl)
                                                        getString(
                                                            Res.string.new_version_available_version,
                                                            latest.version,
                                                        )
                                                    } ?: getString(Res.string.no_new_version_available)
                                                }

                                                is AppResult.Failure -> {
                                                    result.message
                                                }
                                            }
                                    } catch (throwable: Throwable) {
                                        currentCoroutineContext().ensureActive()
                                        AppLogger.warning("AboutPage", "Failed to check for updates", throwable)
                                        message = throwable.message ?: getString(Res.string.operation_failed)
                                    } finally {
                                        checking = false
                                    }
                                }
                            }
                        },
                    )
                }
            }
            item(key = "about-more-title") { SectionTitle(stringResource(Res.string.more_4bab2d)) }
            item(key = "about-more") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.report_an_issue),
                        summary = stringResource(Res.string.open_the_issue_tracker),
                        onClick = { container.platformServices.openUrl("$APP_SOURCE_URL/issues") },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.release_history),
                        onClick = { container.platformServices.openUrl(RELEASES_URL) },
                    )
                }
            }
        }
    }
}
