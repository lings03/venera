package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.account
import com.lings.venera.generated.resources.back
import com.lings.venera.generated.resources.comic_source_not_found
import com.lings.venera.generated.resources.comic_source_settings
import com.lings.venera.generated.resources.cookies
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy_link
import com.lings.venera.generated.resources.create_account
import com.lings.venera.generated.resources.delete_comic_source_n
import com.lings.venera.generated.resources.input_does_not_match_the_required_format
import com.lings.venera.generated.resources.invalid_cookies
import com.lings.venera.generated.resources.javascript
import com.lings.venera.generated.resources.logging_in
import com.lings.venera.generated.resources.login
import com.lings.venera.generated.resources.login_is_not_supported
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.generated.resources.next
import com.lings.venera.generated.resources.open_in_browser
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.password
import com.lings.venera.generated.resources.preparing_browser
import com.lings.venera.generated.resources.reload
import com.lings.venera.generated.resources.restart_the_app_to_finish_browser_installation
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.save
import com.lings.venera.generated.resources.saved
import com.lings.venera.generated.resources.saved_failed
import com.lings.venera.generated.resources.source_binding_row
import com.lings.venera.generated.resources.source_binding_unbound
import com.lings.venera.generated.resources.source_check
import com.lings.venera.generated.resources.source_code_pending_changes
import com.lings.venera.generated.resources.source_code_unsaved_message
import com.lings.venera.generated.resources.source_discard
import com.lings.venera.generated.resources.source_edit_code
import com.lings.venera.generated.resources.source_enable
import com.lings.venera.generated.resources.source_pending_changes
import com.lings.venera.generated.resources.source_save_failed
import com.lings.venera.generated.resources.source_saving
import com.lings.venera.generated.resources.source_unsaved_message
import com.lings.venera.generated.resources.source_unsaved_title
import com.lings.venera.generated.resources.success
import com.lings.venera.generated.resources.uninstall
import com.lings.venera.generated.resources.update
import com.lings.venera.generated.resources.update_available
import com.lings.venera.generated.resources.updated_name
import com.lings.venera.generated.resources.updating
import com.lings.venera.generated.resources.username
import com.lings.venera.generated.resources.web_login_tab
import com.lings.venera.generated.resources.webview_is_not_available
import com.lings.venera.i18n.sourceTr
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.SourceSettingDefinition
import com.lings.venera.platform.WebViewRuntimeState
import com.lings.venera.ui.AppRoute
import com.lings.venera.ui.LocalNavigationPageVisible
import com.lings.venera.ui.components.AppActionTone
import com.lings.venera.ui.components.AppBackHandler
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppDropdownPreference
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.AppInlineAction
import com.lings.venera.ui.components.AppMenuButton
import com.lings.venera.ui.components.AppPasswordField
import com.lings.venera.ui.components.AppTabRow
import com.lings.venera.ui.components.LoadingState
import com.lings.venera.ui.components.MessageState
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SettingsInputCard
import com.lings.venera.ui.components.appMenuItem
import com.lings.venera.ui.vector
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.WebViewNavigator
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewState
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Tasks
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import com.lings.venera.ui.components.VeneraIconButton as IconButton
import com.multiplatform.webview.cookie.Cookie as WebViewCookie
import com.multiplatform.webview.web.LoadingState as WebViewLoadingState
import io.ktor.http.Cookie as KtorCookie

@Composable
internal fun SourceActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    primary: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    AppInlineAction(
        text = label,
        onClick = onClick,
        modifier = Modifier.widthIn(max = 220.dp),
        icon = icon,
        enabled = enabled,
        busy = busy,
        tone =
            when {
                destructive -> AppActionTone.Destructive
                primary -> AppActionTone.Primary
                else -> AppActionTone.Neutral
            },
    )
}

@Composable
fun SourceCodeEditorPage(
    container: AppContainer,
    sourceKey: String,
    onBack: () -> Unit,
) {
    val sources by container.sourceService.sources.collectAsState()
    val source = sources.firstOrNull { it.key == sourceKey }
    val scope = rememberCoroutineScope()
    val fallbackError = stringResource(Res.string.operation_failed)
    val state =
        remember(container, sourceKey, scope) {
            SourceCodeEditorState(
                scope = scope,
                readCode = { container.sourceService.sourceCode(sourceKey) },
                writeCode = { container.sourceService.saveSourceCode(sourceKey, it) },
                fallbackError = fallbackError,
            )
        }
    val requestBack = { state.requestBack(onBack) }
    AppBackHandler(enabled = state.hasChanges || state.saving, onBack = requestBack)
    AppConfirmDialog(
        show = state.confirmDiscard,
        title = stringResource(Res.string.source_unsaved_title),
        message = stringResource(Res.string.source_code_unsaved_message),
        confirmText = stringResource(Res.string.source_discard),
        destructive = true,
        onDismissRequest = state::cancelDiscard,
        onConfirm = { state.discardAndLeave(onBack) },
    )
    LaunchedEffect(state) { state.load() }
    PageScaffold(
        title = source?.name ?: sourceKey,
        onBack = requestBack,
        actions = {
            val saveLabel = stringResource(if (state.saving) Res.string.source_saving else Res.string.save)
            IconButton(
                enabled = state.canSave && source != null,
                onClick = state::save,
                modifier = Modifier.semantics { contentDescription = saveLabel },
            ) {
                if (state.saving) {
                    InfiniteProgressIndicator(
                        color = MiuixTheme.colorScheme.primary,
                        size = 22.dp,
                    )
                } else {
                    Icon(MiuixIcons.Symbol.Ok.vector, contentDescription = null)
                }
            }
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Card(modifier = Modifier.fillMaxSize()) {
                SettingsInputCard(
                    title = source?.fileName ?: sourceKey,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val status =
                        when {
                            state.saving -> {
                                stringResource(Res.string.source_saving)
                            }

                            state.saveError != null -> {
                                stringResource(Res.string.source_save_failed, state.saveError.orEmpty())
                            }

                            state.saved -> {
                                stringResource(Res.string.saved)
                            }

                            state.hasChanges -> {
                                stringResource(Res.string.source_code_pending_changes)
                            }

                            else -> {
                                null
                            }
                        }
                    if (status != null) {
                        Text(
                            text = status,
                            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                            color =
                                if (state.saveError != null) {
                                    MiuixTheme.colorScheme.error
                                } else {
                                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                                },
                            style = MiuixTheme.textStyles.body2,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    when {
                        state.loadError != null -> {
                            MessageState(
                                state.loadError.orEmpty(),
                                modifier = Modifier.weight(1f),
                            )
                            SourceActionButton(
                                icon = MiuixIcons.Symbol.Refresh.vector,
                                label = stringResource(Res.string.retry),
                                onClick = state::load,
                            )
                        }

                        !state.hasLoaded -> {
                            LoadingState(modifier = Modifier.weight(1f))
                        }

                        else -> {
                            TextField(
                                state = state.codeField,
                                enabled = !state.saving && !state.confirmDiscard,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                label = stringResource(Res.string.javascript),
                                textStyle = MiuixTheme.textStyles.body2.copy(fontFamily = FontFamily.Monospace),
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SourceSettingsPage(
    container: AppContainer,
    sourceKey: String,
    onBack: () -> Unit,
    navigate: (AppRoute) -> Unit,
) {
    val sources by container.sourceService.sources.collectAsState()
    val updates by container.sourceService.availableUpdates.collectAsState()
    val catalogs by container.sourceService.repositoryCatalogs.collectAsState()
    val bindings by container.sourceService.sourceBindings.collectAsState()
    var showBinding by remember(sourceKey) { mutableStateOf(false) }
    var showCheck by remember(sourceKey) { mutableStateOf(false) }
    val source = sources.firstOrNull { it.key == sourceKey }
    val accountState = rememberSourceAccountState(container, source)
    val pageVisible = LocalNavigationPageVisible.current
    var savedValues by remember(sourceKey) { mutableStateOf(JsonObject(emptyMap())) }
    var draft by remember(sourceKey) { mutableStateOf(JsonObject(emptyMap())) }
    var message by remember { mutableStateOf<String?>(null) }
    var saving by remember(sourceKey) { mutableStateOf(false) }
    var loading by remember(sourceKey) { mutableStateOf(true) }
    var loadError by remember(sourceKey) { mutableStateOf<String?>(null) }
    var loadAttempt by remember(sourceKey) { mutableIntStateOf(0) }
    var sourceBusy by remember(sourceKey) { mutableStateOf(false) }
    var sourceUpdating by remember(sourceKey) { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val definitions = source?.settings.orEmpty().distinctBy { it.key }
    val textFields =
        remember(sourceKey, definitions) {
            definitions.filter { it.isTextSetting() }.associate { it.key to TextFieldState(it.textValue(draft)) }
        }
    val values = JsonObject(draft + textFields.mapValues { JsonPrimitive(it.value.text.toString()) })
    val changedDefinitions = changedSourceSettings(definitions, savedValues, values)
    val hasChanges = !loading && loadError == null && changedDefinitions.isNotEmpty()
    val draftsAreValid = changedDefinitions.all { sourceSettingDraftIsValid(it, values) }
    val requestBack = {
        if (!saving && !sourceBusy) {
            if (hasChanges) confirmDiscard = true else onBack()
        }
    }

    if (showBinding && source != null) {
        SourceBindingDialog(
            container = container,
            sourceKey = sourceKey,
            sourceName = source.name,
            onDismissRequest = { showBinding = false },
        )
    }
    if (showCheck && source != null) {
        SourceCheckSheet(
            container = container,
            sourceKey = sourceKey,
            sourceName = source.name,
            onDismissRequest = { showCheck = false },
        )
    }
    AppFeedbackEffect(message) { message = null }
    AppBackHandler(enabled = hasChanges || saving || sourceBusy, onBack = requestBack)
    AppConfirmDialog(
        show = confirmDiscard,
        title = stringResource(Res.string.source_unsaved_title),
        message = stringResource(Res.string.source_unsaved_message),
        confirmText = stringResource(Res.string.source_discard),
        destructive = true,
        onDismissRequest = { confirmDiscard = false },
        onConfirm = {
            if (!saving && !sourceBusy) {
                confirmDiscard = false
                onBack()
            }
        },
    )

    fun sourceOperation(updating: Boolean = false, block: suspend () -> Unit) {
        if (sourceBusy || saving || confirmDiscard) return
        sourceBusy = true
        sourceUpdating = updating
        message = null
        scope.launch {
            try {
                block()
                currentCoroutineContext().ensureActive()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                AppLogger.warning("SourceSettingsPage", "Source operation failed", throwable)
                message = throwable.message ?: getString(Res.string.operation_failed)
            } finally {
                sourceBusy = false
                sourceUpdating = false
            }
        }
    }

    AppConfirmDialog(
        show = confirmRemove,
        title = stringResource(Res.string.uninstall),
        message = stringResource(Res.string.delete_comic_source_n, source?.name.orEmpty()),
        destructive = true,
        onDismissRequest = { confirmRemove = false },
        onConfirm = {
            confirmRemove = false
            sourceOperation {
                when (val result = container.sourceService.remove(sourceKey)) {
                    is AppResult.Success -> onBack()
                    is AppResult.Failure -> message = result.message
                }
            }
        },
    )
    LaunchedEffect(sourceKey, source?.version, loadAttempt, pageVisible) {
        if (!pageVisible || hasChanges) return@LaunchedEffect
        loading = true
        loadError = null
        try {
            when (val result = container.sourceService.sourceSettings(sourceKey)) {
                is AppResult.Success -> {
                    savedValues = result.value
                    draft = result.value
                    definitions.forEach { definition ->
                        textFields[definition.key]?.setTextAndPlaceCursorAtEnd(definition.textValue(draft))
                    }
                }

                is AppResult.Failure -> {
                    loadError = result.message
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            currentCoroutineContext().ensureActive()
            loadError = throwable.message ?: getString(Res.string.operation_failed)
        } finally {
            loading = false
        }
    }

    fun save() {
        if (!hasChanges || !draftsAreValid || saving || sourceBusy || confirmDiscard) return
        val pendingValues = values
        saving = true
        scope.launch {
            var updatedSavedValues = savedValues
            var failureMessage: String? = null
            try {
                for (definition in changedDefinitions) {
                    val value = sourceSettingValue(pendingValues, definition) ?: continue
                    when (val result = container.sourceService.updateSourceSetting(sourceKey, definition.key, value)) {
                        is AppResult.Success -> {
                            updatedSavedValues = JsonObject(updatedSavedValues + (definition.key to value))
                        }

                        is AppResult.Failure -> {
                            failureMessage = result.message
                            break
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                AppLogger.warning("SourceSettingsPage", "Failed to persist source settings", throwable)
                failureMessage = throwable.message ?: getString(Res.string.saved_failed)
            } finally {
                savedValues = updatedSavedValues
                saving = false
            }
            message = failureMessage ?: getString(Res.string.saved)
        }
    }

    PageScaffold(
        title = stringResource(Res.string.comic_source_settings),
        onBack = requestBack,
        isContentScrolled = listState.canScrollBackward,
        actions = {
            if (source != null) {
                IconButton(
                    enabled = !saving && !sourceBusy && !hasChanges,
                    onClick = { navigate(AppRoute.SourceCodeEditor(sourceKey)) },
                ) {
                    Icon(MiuixIcons.Symbol.Edit.vector, stringResource(Res.string.source_edit_code))
                }
                AppMenuButton(
                    enabled = !saving && !sourceBusy,
                    entries =
                        listOf(
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.source_check),
                                            icon = MiuixIcons.Symbol.Tasks.vector,
                                            enabled = source.enabled && !hasChanges,
                                            onClick = { showCheck = true },
                                        ),
                                    ),
                            ),
                            DropdownEntry(
                                items =
                                    listOf(
                                        appMenuItem(
                                            text = stringResource(Res.string.uninstall),
                                            icon = MiuixIcons.Symbol.Delete.vector,
                                            destructive = true,
                                            onClick = { confirmRemove = true },
                                        ),
                                    ),
                            ),
                        ),
                ) {
                    Icon(MiuixIcons.Symbol.More.vector, stringResource(Res.string.more_4bab2d))
                }
            }
        },
        bottomBar = {
            if (hasChanges) {
                Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                    Card(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(Res.string.source_pending_changes, changedDefinitions.size),
                                modifier = Modifier.weight(1f),
                                style = MiuixTheme.textStyles.body2,
                            )
                            SourceActionButton(
                                icon = MiuixIcons.Symbol.Ok.vector,
                                label = stringResource(if (saving) Res.string.source_saving else Res.string.save),
                                primary = true,
                                busy = saving,
                                enabled = draftsAreValid && !saving && !sourceBusy,
                                onClick = ::save,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (source == null) {
            MessageState(stringResource(Res.string.comic_source_not_found), modifier = Modifier.padding(padding))
            return@PageScaffold
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().imePadding(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        top = padding.calculateTopPadding() + 8.dp,
                        end = 16.dp,
                        bottom = padding.calculateBottomPadding() + 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "overview") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        BasicComponent(
                            title = source.name,
                            summary = source.version,
                            startAction = { SourceMonogram(source.name) },
                            endActions = {
                                val enableLabel = stringResource(Res.string.source_enable)
                                Switch(
                                    checked = source.enabled,
                                    enabled = !sourceBusy && !saving,
                                    modifier = Modifier.semantics { contentDescription = enableLabel },
                                    onCheckedChange = { enabled ->
                                        sourceOperation { container.sourceService.setEnabled(sourceKey, enabled) }
                                    },
                                )
                            },
                        )
                        source.description?.takeIf { it.isNotBlank() }?.let { description ->
                            Text(
                                sourceTr(description, source),
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        ArrowPreference(
                            title = stringResource(Res.string.source_binding_row),
                            summary =
                                sourceBindingNote(sourceKey, bindings[sourceKey], catalogs)
                                    ?: stringResource(Res.string.source_binding_unbound),
                            enabled = !sourceBusy && !saving && !hasChanges,
                            onClick = { showBinding = true },
                        )
                        if (updates.containsKey(sourceKey)) {
                            SourceActionLayout(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                content = {
                                    Text(
                                        stringResource(Res.string.update_available),
                                        style = MiuixTheme.textStyles.main,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                },
                                actions = {
                                    SourceActionButton(
                                        icon = MiuixIcons.Symbol.Update.vector,
                                        label =
                                            stringResource(
                                                if (sourceUpdating) Res.string.updating else Res.string.update,
                                            ),
                                        primary = true,
                                        busy = sourceUpdating,
                                        enabled = !sourceBusy && !saving && !hasChanges,
                                        onClick = {
                                            sourceOperation(updating = true) {
                                                when (val result = container.sourceService.update(sourceKey)) {
                                                    is AppResult.Success -> {
                                                        loadAttempt++
                                                        message =
                                                            getString(
                                                                Res.string.updated_name,
                                                                result.value.name,
                                                            )
                                                    }

                                                    is AppResult.Failure -> {
                                                        message = result.message
                                                    }
                                                }
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                if (source.hasAccount || definitions.isNotEmpty()) {
                    item(key = "configuration") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            if (source.hasAccount) {
                                SourceAccountRows(
                                    source,
                                    accountState,
                                    onLogin = { navigate(AppRoute.SourceLogin(sourceKey)) },
                                )
                            }
                            if (source.hasAccount && definitions.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                )
                            }
                            if (definitions.isNotEmpty()) {
                                when {
                                    loading -> {
                                        LoadingState(modifier = Modifier.fillMaxWidth().padding(24.dp))
                                    }

                                    loadError != null -> {
                                        BasicComponent(
                                            title = loadError,
                                            endActions = {
                                                AppInlineAction(
                                                    text = stringResource(Res.string.retry),
                                                    tone = AppActionTone.Primary,
                                                    onClick = { loadAttempt++ },
                                                )
                                            },
                                        )
                                    }

                                    else -> {
                                        SourceSettingsFields(
                                            source = source,
                                            values = values,
                                            textFields = textFields,
                                            enabled = !saving && !sourceBusy,
                                            onValueChange = { settingKey, value ->
                                                draft = JsonObject(draft + (settingKey to value))
                                            },
                                            onCallback = { definition ->
                                                sourceOperation {
                                                    val result =
                                                        container.sourceService.invokeSourceSettingCallback(
                                                            sourceKey,
                                                            definition.key,
                                                        )
                                                    message =
                                                        when (result) {
                                                            is AppResult.Success -> getString(Res.string.success)
                                                            is AppResult.Failure -> result.message
                                                        }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceSettingsFields(
    source: ComicSourceInfo,
    values: JsonObject,
    textFields: Map<String, TextFieldState>,
    enabled: Boolean,
    onValueChange: (String, JsonElement) -> Unit,
    onCallback: (SourceSettingDefinition) -> Unit,
) {
    source.settings.distinctBy { it.key }.forEach { definition ->
        key(definition.key) {
            val current = sourceSettingValue(values, definition)
            when (definition.type.lowercase()) {
                "switch", "boolean" -> {
                    SwitchPreference(
                        title = sourceTr(definition.title, source),
                        checked = (current as? JsonPrimitive)?.booleanOrNull == true,
                        enabled = enabled,
                        onCheckedChange = { onValueChange(definition.key, JsonPrimitive(it)) },
                    )
                }

                "select" -> {
                    val selected = (current as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (definition.options.isEmpty()) {
                        BasicComponent(title = sourceTr(definition.title, source), summary = selected)
                    } else {
                        AppDropdownPreference(
                            title = sourceTr(definition.title, source),
                            items = definition.options.map { sourceTr(it.label, source) },
                            selectedIndex = definition.options.indexOfFirst { it.value == selected }.coerceAtLeast(0),
                            enabled = enabled,
                            onSelectedIndexChange = { index ->
                                onValueChange(definition.key, JsonPrimitive(definition.options[index].value))
                            },
                        )
                    }
                }

                "callback", "button" -> {
                    ArrowPreference(
                        title = sourceTr(definition.title, source),
                        summary = sourceTr(definition.buttonText ?: "Click", source),
                        enabled = enabled,
                        onClick = { onCallback(definition) },
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(sourceTr(definition.title, source))
                        TextField(
                            state = textFields.getValue(definition.key),
                            modifier = Modifier.fillMaxWidth(),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            enabled = enabled,
                        )
                        if (!sourceSettingDraftIsValid(definition, values)) {
                            Text(
                                stringResource(Res.string.input_does_not_match_the_required_format),
                                color = MiuixTheme.colorScheme.error,
                                style = MiuixTheme.textStyles.footnote1,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun sourceSettingValue(
    values: JsonObject,
    definition: SourceSettingDefinition,
): JsonElement? = values[definition.key] ?: definition.defaultValue

internal fun changedSourceSettings(
    definitions: List<SourceSettingDefinition>,
    savedValues: JsonObject,
    draftValues: JsonObject,
): List<SourceSettingDefinition> =
    definitions.distinctBy { definition -> definition.key }.filter { definition ->
        val savedValue = sourceSettingValue(savedValues, definition)
        val draftValue = sourceSettingValue(draftValues, definition)
        when (definition.type.lowercase()) {
            "callback", "button" -> {
                false
            }

            "switch", "boolean" -> {
                ((savedValue as? JsonPrimitive)?.booleanOrNull == true) !=
                    ((draftValue as? JsonPrimitive)?.booleanOrNull == true)
            }

            else -> {
                (savedValue as? JsonPrimitive)?.contentOrNull.orEmpty() !=
                    (draftValue as? JsonPrimitive)?.contentOrNull.orEmpty()
            }
        }
    }

private fun SourceSettingDefinition.isTextSetting(): Boolean =
    type.lowercase() !in setOf("switch", "boolean", "select", "callback", "button")

private fun SourceSettingDefinition.textValue(values: JsonObject): String =
    (sourceSettingValue(values, this) as? JsonPrimitive)?.contentOrNull.orEmpty()

internal fun sourceSettingDraftIsValid(
    definition: SourceSettingDefinition,
    values: JsonObject,
): Boolean {
    if (!definition.isTextSetting()) return true
    val validator = definition.validator?.let { pattern -> runCatching { Regex(pattern) }.getOrNull() }
    return validator?.matches(definition.textValue(values)) != false
}

@Composable
fun SourceLoginPage(
    container: AppContainer,
    sourceKey: String,
    onBack: () -> Unit,
) {
    val sources by container.sourceService.sources.collectAsState()
    val source = sources.firstOrNull { it.key == sourceKey }
    val accountState = rememberSourceAccountState(container, source)
    val accountDefinition = source?.account
    val modes =
        buildList {
            if (accountDefinition?.supportsPasswordLogin == true) add(SourceLoginMode.Password)
            if (accountDefinition?.cookieFields?.isNotEmpty() == true) add(SourceLoginMode.Cookies)
            if (!accountDefinition?.loginWebsite.isNullOrBlank()) add(SourceLoginMode.Web)
        }
    val account = remember(sourceKey) { TextFieldState() }
    val password = remember(sourceKey) { TextFieldState() }
    val cookieFields = accountDefinition?.cookieFields.orEmpty()
    val cookieValues = remember(sourceKey, cookieFields) { cookieFields.associateWith { TextFieldState() } }
    var loading by remember { mutableStateOf(false) }
    var webChecking by remember(sourceKey) { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var mode by remember(sourceKey) { mutableStateOf(modes.firstOrNull() ?: SourceLoginMode.Password) }
    val scope = rememberCoroutineScope()
    val passwordListState = rememberLazyListState()
    val cookieListState = rememberLazyListState()
    val formListState = if (mode == SourceLoginMode.Cookies) cookieListState else passwordListState
    val invalidCookiesMessage = stringResource(Res.string.invalid_cookies)
    val operationFailed = stringResource(Res.string.operation_failed)

    fun openRegistration(url: String) {
        if (!container.platformServices.openUrl(url)) message = operationFailed
    }

    fun launchLoginOperation(block: suspend () -> Unit) {
        if (loading || webChecking) return
        loading = true
        scope.launch {
            try {
                block()
            } catch (throwable: Throwable) {
                currentCoroutineContext().ensureActive()
                AppLogger.warning("SourceLoginPage", "Account operation failed", throwable)
                message = throwable.message ?: getString(Res.string.operation_failed)
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(modes) {
        if (mode !in modes) mode = modes.firstOrNull() ?: SourceLoginMode.Password
    }
    AppFeedbackEffect(message) { message = null }
    PageScaffold(
        title = stringResource(if (accountState.loggedIn) Res.string.account else Res.string.login),
        subtitle = source?.let { sourceTr(it.name, it) }.orEmpty(),
        onBack = onBack,
        isContentScrolled = mode != SourceLoginMode.Web && formListState.canScrollBackward,
        bottomContent = {
            if (source != null && accountDefinition != null && modes.isNotEmpty()) {
                if (modes.size > 1 && !accountState.loggedIn) {
                    AppTabRow(
                        tabs = modes.map { availableMode -> stringResource(availableMode.title) },
                        minWidth = 96.dp,
                        selectedTabIndex = modes.indexOf(mode).coerceAtLeast(0),
                        onTabSelected = { index ->
                            if (!loading && !webChecking) {
                                modes.getOrNull(index)?.let { mode = it }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        },
    ) { padding ->
        if (source == null || accountDefinition == null || (modes.isEmpty() && !accountState.loggedIn)) {
            MessageState(
                title = stringResource(Res.string.login_is_not_supported),
                modifier = Modifier.padding(padding),
            )
            return@PageScaffold
        }

        if (accountState.loggedIn) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    item { SourceAccountCard(source, accountState, onLogin = {}) }
                }
            }
            return@PageScaffold
        }

        val formPadding =
            PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            )
        when (mode) {
            SourceLoginMode.Password -> {
                LoginForm(
                    listState = passwordListState,
                    contentPadding = formPadding,
                    loading = loading,
                    registerWebsite = accountDefinition.registerWebsite,
                    onRegister = ::openRegistration,
                ) {
                    TextField(
                        state = account,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(Res.string.username),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    )
                    AppPasswordField(
                        state = password,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(Res.string.password),
                    )
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        text =
                            if (loading) {
                                stringResource(
                                    Res.string.logging_in,
                                )
                            } else {
                                stringResource(Res.string.login)
                            },
                        enabled = account.text.isNotBlank() && password.text.isNotBlank() && !loading,
                        onClick = {
                            launchLoginOperation {
                                when (
                                    val result =
                                        container.sourceService.login(
                                            sourceKey,
                                            account.text.toString(),
                                            password.text.toString(),
                                        )
                                ) {
                                    is AppResult.Success -> onBack()
                                    is AppResult.Failure -> message = result.message
                                }
                            }
                        },
                    )
                }
            }

            SourceLoginMode.Cookies -> {
                LoginForm(
                    listState = cookieListState,
                    contentPadding = formPadding,
                    loading = loading,
                    registerWebsite = accountDefinition.registerWebsite,
                    onRegister = ::openRegistration,
                ) {
                    cookieFields.forEach { field ->
                        AppPasswordField(
                            state = cookieValues.getValue(field),
                            modifier = Modifier.fillMaxWidth(),
                            label = field,
                        )
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        text =
                            if (loading) {
                                stringResource(
                                    Res.string.logging_in,
                                )
                            } else {
                                stringResource(Res.string.login)
                            },
                        enabled = !loading && cookieValues.values.all { it.text.isNotBlank() },
                        onClick = {
                            launchLoginOperation {
                                val values = cookieFields.map { cookieValues.getValue(it).text.toString() }
                                when (
                                    val result =
                                        container.sourceService.validateLoginCookies(
                                            sourceKey,
                                            values,
                                        )
                                ) {
                                    is AppResult.Success -> {
                                        if (result.value) onBack() else message = invalidCookiesMessage
                                    }

                                    is AppResult.Failure -> {
                                        message = result.message
                                    }
                                }
                            }
                        },
                    )
                }
            }

            SourceLoginMode.Web -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    SourceWebLogin(
                        container = container,
                        sourceKey = sourceKey,
                        loginUrl = accountDefinition.loginWebsite.orEmpty(),
                        onSuccess = onBack,
                        onCheckingChanged = { webChecking = it },
                    )
                }
            }
        }
    }
}

private enum class SourceLoginMode(
    val title: StringResource,
) {
    Password(Res.string.password),
    Cookies(Res.string.cookies),
    Web(Res.string.web_login_tab),
}

@Composable
private fun LoginForm(
    listState: LazyListState,
    contentPadding: PaddingValues,
    loading: Boolean,
    registerWebsite: String?,
    onRegister: (String) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().imePadding(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
            }
            if (loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        InfiniteProgressIndicator(size = 24.dp)
                    }
                }
            }
            if (!registerWebsite.isNullOrBlank()) {
                item {
                    TextButton(
                        text = stringResource(Res.string.create_account),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onRegister(registerWebsite) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceWebLogin(
    container: AppContainer,
    sourceKey: String,
    loginUrl: String,
    onSuccess: () -> Unit,
    onCheckingChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val runtimeState by
        container.platformServices.webViewRuntimeState.collectAsState(initial = WebViewRuntimeState.Idle)
    val state = rememberWebViewState(loginUrl)
    val navigator = rememberWebViewNavigator()
    var cookiesPrepared by remember(loginUrl) { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    AppFeedbackEffect(message) { message = null }

    LaunchedEffect(loginUrl) { container.platformServices.prepareWebViewRuntime() }
    LaunchedEffect(runtimeState, loginUrl) {
        if (runtimeState != WebViewRuntimeState.Ready || cookiesPrepared) return@LaunchedEffect
        try {
            container.networkClient.getCookies(loginUrl).forEach { cookie ->
                state.cookieManager.setCookie(loginUrl, cookie.toWebViewCookie())
            }
        } catch (throwable: Throwable) {
            currentCoroutineContext().ensureActive()
            AppLogger.warning("SourceWebLogin", "Failed to prepare browser cookies", throwable)
        }
        cookiesPrepared = true
    }
    LaunchedEffect(state.lastLoadedUrl, state.pageTitle, state.loadingState) {
        val currentUrl = state.lastLoadedUrl ?: return@LaunchedEffect
        if (state.loadingState !is WebViewLoadingState.Finished || checking) return@LaunchedEffect
        checking = true
        onCheckingChanged(true)
        try {
            val cookies = state.cookieManager.getCookies(currentUrl)
            container.networkClient.setCookies(currentUrl, cookies.map(WebViewCookie::toKtorCookie))
            when (
                val status =
                    container.sourceService.checkWebLogin(
                        sourceKey,
                        currentUrl,
                        state.pageTitle.orEmpty(),
                    )
            ) {
                is AppResult.Success -> {
                    if (status.value) {
                        val localStorage = readLocalStorage(navigator)
                        when (val completed = container.sourceService.completeWebLogin(sourceKey, localStorage)) {
                            is AppResult.Success -> onSuccess()
                            is AppResult.Failure -> message = completed.message
                        }
                    }
                }

                is AppResult.Failure -> {
                    message = status.message
                }
            }
        } catch (throwable: Throwable) {
            currentCoroutineContext().ensureActive()
            AppLogger.warning("SourceWebLogin", "Failed to check browser login", throwable)
            message = throwable.message ?: getString(Res.string.operation_failed)
        } finally {
            checking = false
            onCheckingChanged(false)
        }
    }

    when (val currentRuntime = runtimeState) {
        WebViewRuntimeState.Idle -> {
            LoadingState(message = stringResource(Res.string.preparing_browser))
        }

        is WebViewRuntimeState.Preparing -> {
            val progress = currentRuntime.progress?.let { " ${it.toInt()}%" }.orEmpty()
            LoadingState(message = stringResource(Res.string.preparing_browser) + progress)
        }

        is WebViewRuntimeState.Failed -> {
            MessageState(
                title = stringResource(Res.string.webview_is_not_available),
                message =
                    if (currentRuntime.restartRequired) {
                        stringResource(Res.string.restart_the_app_to_finish_browser_installation)
                    } else {
                        currentRuntime.message
                    },
                action = {
                    AppInlineAction(
                        text = stringResource(Res.string.retry),
                        tone = AppActionTone.Primary,
                        onClick = {
                            scope.launch {
                                container.platformServices.prepareWebViewRuntime()
                            }
                        },
                    )
                },
            )
        }

        WebViewRuntimeState.Ready -> {
            if (!cookiesPrepared) {
                LoadingState(message = stringResource(Res.string.preparing_browser))
                return
            }
            Column(modifier = Modifier.fillMaxSize()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(onClick = navigator::navigateBack, enabled = navigator.canGoBack) {
                        Icon(MiuixIcons.Symbol.Back.vector, contentDescription = stringResource(Res.string.back))
                    }
                    IconButton(onClick = navigator::navigateForward, enabled = navigator.canGoForward) {
                        Icon(
                            MiuixIcons.Symbol.ChevronForward.vector,
                            contentDescription = stringResource(Res.string.next),
                        )
                    }
                    IconButton(onClick = navigator::reload) {
                        Icon(MiuixIcons.Symbol.Refresh.vector, contentDescription = stringResource(Res.string.reload))
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                try {
                                    container.platformServices.writeClipboardText(state.lastLoadedUrl ?: loginUrl)
                                    message = getString(Res.string.copied)
                                } catch (throwable: Throwable) {
                                    currentCoroutineContext().ensureActive()
                                    AppLogger.warning("SourceWebLogin", "Failed to copy login URL", throwable)
                                    message = getString(Res.string.operation_failed)
                                }
                            }
                        },
                    ) {
                        Icon(MiuixIcons.Symbol.Copy.vector, contentDescription = stringResource(Res.string.copy_link))
                    }
                    IconButton(
                        onClick = {
                            container.platformServices.openUrl(state.lastLoadedUrl ?: loginUrl)
                        },
                    ) {
                        Icon(
                            MiuixIcons.Symbol.Link.vector,
                            contentDescription = stringResource(Res.string.open_in_browser),
                        )
                    }
                }
                Box(modifier = Modifier.weight(1F).fillMaxWidth()) {
                    WebView(
                        state = state,
                        navigator = navigator,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (state.isLoading || checking) {
                        InfiniteProgressIndicator(
                            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                            size = 28.dp,
                        )
                    }
                }
            }
        }
    }
}

private suspend fun readLocalStorage(navigator: WebViewNavigator): Map<String, String> =
    withTimeoutOrNull(3_000.milliseconds) {
        suspendCancellableCoroutine { continuation ->
            navigator.evaluateJavaScript("JSON.stringify(window.localStorage);") { rawValue ->
                val first = runCatching { AppJson.parseToJsonElement(rawValue) }.getOrNull()
                val objectValue =
                    when (first) {
                        is JsonObject -> {
                            first
                        }

                        is JsonPrimitive -> {
                            first.contentOrNull
                                ?.let { value ->
                                    runCatching { AppJson.parseToJsonElement(value) as? JsonObject }.getOrNull()
                                }
                        }

                        else -> {
                            null
                        }
                    }
                val result =
                    objectValue
                        ?.mapValues { (_, value) ->
                            (value as? JsonPrimitive)?.contentOrNull.orEmpty()
                        }.orEmpty()
                if (continuation.isActive) continuation.resume(result)
            }
        }
    }.orEmpty()

private fun KtorCookie.toWebViewCookie(): WebViewCookie =
    WebViewCookie(
        name = name,
        value = value,
        domain = domain,
        path = path,
        expiresDate = expires?.timestamp,
        isSecure = secure,
        isHttpOnly = httpOnly,
        maxAge = maxAge?.toLong(),
    )

private fun WebViewCookie.toKtorCookie(): KtorCookie =
    KtorCookie(
        name = name,
        value = value,
        domain = domain,
        path = path ?: "/",
        expires = expiresDate?.let(::GMTDate),
        secure = isSecure == true,
        httpOnly = isHttpOnly == true,
        maxAge = maxAge?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt(),
    )
