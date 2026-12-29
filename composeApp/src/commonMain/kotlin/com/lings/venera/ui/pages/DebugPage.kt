package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy
import com.lings.venera.generated.resources.debug
import com.lings.venera.generated.resources.ignore_certificate_errors
import com.lings.venera.generated.resources.javascript
import com.lings.venera.generated.resources.js_evaluator
import com.lings.venera.generated.resources.no_result
import com.lings.venera.generated.resources.open_log
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.reload_all_installed_comic_sources
import com.lings.venera.generated.resources.reload_configs
import com.lings.venera.generated.resources.reloaded
import com.lings.venera.generated.resources.result
import com.lings.venera.generated.resources.run
import com.lings.venera.generated.resources.running
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SettingsInputCard
import com.lings.venera.ui.vector
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun DebugPage(
    container: AppContainer,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val code = remember { TextFieldState() }
    var evaluationResult by remember { mutableStateOf<AppResult<String>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    AppFeedbackEffect(message) { message = null }
    PageScaffold(
        title = stringResource(Res.string.debug),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = stringResource(Res.string.reload_configs),
                        summary = stringResource(Res.string.reload_all_installed_comic_sources),
                        enabled = !running,
                        endActions = {
                            if (running) InfiniteProgressIndicator(size = 20.dp)
                        },
                        onClick = {
                            if (!running) {
                                running = true
                                scope.launch {
                                    try {
                                        container.sourceService.reload()
                                        message = getString(Res.string.reloaded)
                                    } catch (throwable: Throwable) {
                                        currentCoroutineContext().ensureActive()
                                        AppLogger.warning("DebugPage", "Failed to reload sources", throwable)
                                        message = throwable.message ?: getString(Res.string.operation_failed)
                                    } finally {
                                        running = false
                                    }
                                }
                            }
                        },
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.open_log),
                        onClick = { navigate(AppRoute.Logs) },
                    )
                    SwitchPreference(
                        checked = settings.ignoreBadCertificate,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsStore.update { value ->
                                    value.copy(ignoreBadCertificate = enabled)
                                }
                            }
                        },
                        title = stringResource(Res.string.ignore_certificate_errors),
                    )
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsInputCard(
                        title = stringResource(Res.string.js_evaluator),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                        endActions = {
                            IconButton(
                                enabled = code.text.isNotBlank() && !running,
                                onClick = {
                                    if (!running) {
                                        running = true
                                        scope.launch {
                                            evaluationResult = null
                                            try {
                                                evaluationResult =
                                                    container.sourceService.evaluateJavaScript(code.text.toString())
                                            } catch (throwable: Throwable) {
                                                currentCoroutineContext().ensureActive()
                                                AppLogger.warning(
                                                    "DebugPage",
                                                    "JavaScript evaluation failed",
                                                    throwable,
                                                )
                                                message = throwable.message ?: getString(Res.string.operation_failed)
                                            } finally {
                                                running = false
                                            }
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    MiuixIcons.Symbol.Play.vector,
                                    contentDescription =
                                        if (running) {
                                            stringResource(Res.string.running)
                                        } else {
                                            stringResource(Res.string.run)
                                        },
                                )
                            }
                        },
                    ) {
                        TextField(
                            state = code,
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(Res.string.javascript),
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 5, maxHeightInLines = 12),
                            textStyle = MiuixTheme.textStyles.body2.copy(fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        )
                    }
                    evaluationResult?.let { evaluation ->
                        val output =
                            when (evaluation) {
                                is AppResult.Success -> evaluation.value
                                is AppResult.Failure -> evaluation.message
                            }
                        val outputColor =
                            if (evaluation is AppResult.Failure) {
                                MiuixTheme.colorScheme.error
                            } else {
                                MiuixTheme.colorScheme.onSurface
                            }
                        SettingsInputCard(
                            title = stringResource(Res.string.result),
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            endActions = {
                                if (output.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                container.platformServices.writeClipboardText(output)
                                                message = getString(Res.string.copied)
                                            }
                                        },
                                    ) {
                                        Icon(
                                            MiuixIcons.Symbol.Copy.vector,
                                            contentDescription = stringResource(Res.string.copy),
                                        )
                                    }
                                }
                            },
                        ) {
                            SelectionContainer {
                                Text(
                                    text = output.ifBlank { stringResource(Res.string.no_result) },
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                                    color = outputColor,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
